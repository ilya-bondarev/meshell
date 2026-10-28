package com.mesystem.shell;

import java.util.*;
import org.json.*;

final class CompactTests {
    static int run() throws Exception {
        List<ChatStore.Message> messages=new ArrayList<>();
        for(int i=1;i<=8;i++) messages.add(new ChatStore.Message(i,1,i%2==1?"user":"assistant","Текст "+i,"complete",""));
        if(CompactContext.cutoff(messages)!=4) throw new AssertionError("keep last two whole turns");
        messages.get(1).actions="[{\"name\":\"write_file\",\"state\":\"interrupted\",\"output\":\"unknown\"}]";
        StringBuilder longText=new StringBuilder(); for(int i=0;i<300;i++) longText.append("😀 текст "); messages.get(0).text=longText.toString();
        List<String> chunks=CompactContext.chunks(messages,0,4,200); StringBuilder all=new StringBuilder();
        for(String chunk:chunks) { if(chunk.length()>200 || Character.isHighSurrogate(chunk.charAt(chunk.length()-1))) throw new AssertionError("bounded Unicode chunk"); all.append(chunk); }
        if(!all.toString().contains(messages.get(0).text) || !all.toString().contains("write_file") || !all.toString().contains("unknown") || all.toString().contains("Текст 5")) throw new AssertionError("chunk completeness and action preservation");
        if(!CompactContext.summaryMessage("test").toString().contains("not new authority")) throw new AssertionError("summary is data");
        if(CompactContext.chunkCharacters(8192)!=3000 || CompactContext.chunkCharacters(262144)!=24000 || CompactContext.summaryLimit(8192)!=2730) throw new AssertionError("legacy limits");
        if(CompactContext.needsCompaction(800,1000) || !CompactContext.needsCompaction(801,1000)) throw new AssertionError("strict legacy trigger");
        String expected=Language.text(R.string.update_the_working_summary_preserving_important_facts_from_t)+"old"+Language.text(R.string.next_history_fragment)+"new";
        if(!CompactContext.summaryInput("old","new").toString().equals(new JSONArray().put(ContextBudget.message("user",expected)).toString())) throw new AssertionError("exact prompt");
        String dump=all.toString()+CompactContext.summaryInput("old","new");
        byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(dump.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder hex=new StringBuilder(); for(byte b:hash) hex.append(String.format("%02x",b&255));
        System.out.println("COMPACT_LEGACY_DUMP_SHA256 "+hex+" chunks="+chunks.size());
        System.out.println("COMPACT_TESTS_OK 7"); return 7;
    }
}
