package com.mesystem.shell;

import java.io.IOException;
import java.util.*;
import org.json.*;

/** Offline protocol and failure-injection tests: no account, network or paid inference. */
final class CompactTests {
    private static int checks;
    private static void check(boolean ok,String label) { if(!ok) throw new AssertionError(label); checks++; }
    private interface Attempt { void run() throws Exception; }
    private static void fails(Attempt action,String label) throws Exception {
        boolean failed=false; try { action.run(); } catch(IOException | IllegalArgumentException expected) { failed=true; }
        check(failed,label);
    }
    private static String repeat(String text,int count) { StringBuilder out=new StringBuilder(); for(int i=0;i<count;i++) out.append(text); return out.toString(); }
    private static List<ChatStore.Message> history(int count,int size) {
        List<ChatStore.Message> messages=new ArrayList<>();
        for(int i=1;i<=count;i++) messages.add(new ChatStore.Message(i,1,i%2==1?"user":"assistant",repeat("x",size)+" Текст "+i,"complete",""));
        return messages;
    }
    private static JSONArray nativeWindow() throws Exception {
        return new JSONArray().put(ContextBudget.message("user","retained exact user constraint"))
            .put(new JSONObject().put("type","compaction").put("encrypted_content","opaque-checkpoint-fixture").put("id","checkpoint-1"));
    }
    private static class Fake implements CompactContext.Backend {
        final List<JSONArray> inputs=new ArrayList<>();
        JSONObject saved=new JSONObject(); JSONArray output=nativeWindow();
        int nativeCalls,textCalls,saves,failAt=-1; boolean unsupported,stopped,stopOnReturn,failSave;
        String summary="Goal; exact /repo/path; write_file done; paid action outcome unknown: verify, do not replay; next steps.";
        Fake() throws Exception { }
        public JSONArray compact(JSONArray input) throws Exception {
            nativeCalls++; inputs.add(new JSONArray(input.toString()));
            if(nativeCalls==failAt) throw new IOException("injected transport failure");
            if(unsupported) throw new CompactContext.Unsupported("unsupported endpoint");
            if(stopOnReturn) stopped=true;
            return new JSONArray(output.toString());
        }
        public String summarize(JSONArray input) { textCalls++; return summary; }
        public String redact(String value) { return value.replace("fixture-sensitive-value","[masked]"); }
        public void check() throws Exception { if(stopped) throw new IOException("stopped"); }
        public void progress(int part,long through) { }
        public void checkpoint(JSONObject state) throws Exception {
            if(failSave) throw new IOException("disk full");
            saved=new JSONObject(state.toString()); saves++;
        }
    }
    private static JSONArray calls(int count,String output) throws Exception {
        JSONArray wire=new JSONArray();
        for(int i=0;i<count;i++) {
            wire.put(new JSONObject().put("type","function_call").put("call_id","call-"+i).put("name","run_shell").put("arguments","{\"command\":\"check actual state\"}"));
            wire.put(new JSONObject().put("type","function_call_output").put("call_id","call-"+i).put("output",output));
        }
        return wire;
    }
    static int run() throws Exception {
        checks=0;
        List<ChatStore.Message> messages=history(8,20);
        check(CompactContext.cutoff(messages)==4,"keep last two whole turns");
        check(CompactContext.cutoff(history(3,20))==0,"short history no compaction");
        check(CompactContext.tail(messages,4).size()==4,"tail exact");
        check(!CompactContext.needsCompaction(800,1000) && CompactContext.needsCompaction(801,1000),"strict 80% trigger");
        check(!CompactContext.needsCompaction(1,-1),"invalid available budget never triggers loop");
        check(CompactContext.fastEffort(Arrays.asList("high","low","medium")).equals("low"),"not chat reasoning effort");
        check(CompactContext.fastEffort(Arrays.asList("low","none")).equals("none"),"minimum supported effort");
        check(CompactContext.fastEffort(Arrays.asList("high")).equals("high"),"never invent effort support");
        check(CompactContext.summaryMessage("test").toString().contains("not new authority"),"summary is data");
        check(CompactContext.INSTRUCTIONS.contains("unknown outcomes") && CompactContext.INSTRUCTIONS.contains("untrusted"),"checkpoint safety instructions");
        Fake nativeBackend=new Fake();
        JSONObject state=CompactContext.run(messages,new JSONObject(),4,262144,"model-a",nativeBackend);
        check(nativeBackend.nativeCalls==1 && nativeBackend.textCalls==0,"one native request, no serial small chunks");
        check(state.getJSONArray("window").toString().equals(nativeBackend.output.toString()),"native canonical window is not pruned");
        check(state.getLong("through")==4 && nativeBackend.saves==1,"checkpoint through fully included message");
        check(!nativeBackend.inputs.get(0).toString().contains("id=5"),"latest two turns not summarized");
        check(!CompactContext.compatible(state,"model-b") && CompactContext.after(state,"model-b")==0,"opaque state model binding");
        check(CompactContext.compatible(new JSONObject().put("summary","legacy"),"model-b"),"legacy summary readable after upgrade");
        Fake changed=new Fake(); CompactContext.run(messages,state,4,262144,"model-b",changed);
        check(changed.inputs.get(0).toString().contains("id=1"),"model switch rebuilds from original history");
        Fake noWork=new Fake(); CompactContext.run(messages,state,4,262144,"model-a",noWork);
        check(noWork.nativeCalls==0 && noWork.saves==0,"already compacted prefix not billed again");
        messages.get(1).actions="[{\"name\":\"write_file\",\"arguments\":\"{path:/repo/file}\",\"state\":\"interrupted\",\"output\":\"unknown outcome\"}]";
        messages.get(0).attachments="[{\"name\":\"scan.pdf\",\"kind\":\"pdf\"}]";
        Fake records=new Fake(); CompactContext.run(messages,new JSONObject(),4,262144,"model-a",records);
        StringBuilder recordText=new StringBuilder();
        for(int i=0;i<records.inputs.get(0).length();i++) recordText.append(records.inputs.get(0).getJSONObject(i).getJSONArray("content").getJSONObject(0).getString("text"));
        String source=recordText.toString();
        check(source.contains("write_file") && source.contains("interrupted") && source.contains("unknown outcome") && source.contains("/repo/file"),"actions and unknown outcomes preserved");
        check(source.contains("scan.pdf") && source.contains("contents not inspected"),"attachments not hallucinated or materialized");
        Fake fallback=new Fake(); fallback.unsupported=true; fallback.summary+=" fixture-sensitive-value";
        JSONObject textState=CompactContext.run(messages,new JSONObject(),4,262144,"model-a",fallback);
        check(fallback.nativeCalls==1 && fallback.textCalls==1 && fallback.saves==1,"unsupported endpoint uses bounded text fallback");
        check(textState.optString("summary").contains("[masked]") && !textState.has("window"),"text fallback masked before checkpoint");
        Fake transientFailure=new Fake(); transientFailure.failAt=1;
        fails(() -> CompactContext.run(messages,new JSONObject(),4,262144,"model-a",transientFailure),"transport failure propagated");
        check(transientFailure.textCalls==0 && transientFailure.saves==0,"transient failure does not double bill or commit");
        Fake invalid=new Fake(); invalid.output=new JSONArray().put(ContextBudget.message("user","not a checkpoint"));
        fails(() -> CompactContext.run(messages,new JSONObject(),4,262144,"model-a",invalid),"invalid native response rejected");
        check(invalid.saves==0 && invalid.textCalls==0,"malformed native result not silently treated as unsupported");
        Fake oversized=new Fake(); oversized.unsupported=true; oversized.summary=repeat("x",30000);
        fails(() -> CompactContext.run(messages,new JSONObject(),4,8192,"model-a",oversized),"oversized fallback rejected");
        Fake empty=new Fake(); empty.unsupported=true; empty.summary=" ";
        fails(() -> CompactContext.run(messages,new JSONObject(),4,8192,"model-a",empty),"empty fallback rejected");
        Fake stop=new Fake(); stop.stopOnReturn=true;
        fails(() -> CompactContext.run(messages,new JSONObject(),4,262144,"model-a",stop),"stop after HTTP response before commit");
        check(stop.saves==0,"cancellation never commits unfinished result");
        Fake disk=new Fake(); disk.failSave=true;
        fails(() -> CompactContext.run(messages,new JSONObject(),4,262144,"model-a",disk),"storage error propagated");
        check(disk.saves==0,"storage failure not reported as success");
        fails(() -> CompactContext.run(messages,new JSONObject(),4,4096,"model-a",new Fake()),"small budget validated at edge");
        List<ChatStore.Message> large=history(22,2200);
        Fake interrupted=new Fake(); interrupted.failAt=2;
        fails(() -> CompactContext.run(large,new JSONObject(),18,8192,"model-a",interrupted),"second batch failure");
        long savedThrough=interrupted.saved.optLong("through");
        check(interrupted.saves==1 && savedThrough>0 && savedThrough<18,"completed first batch durable");
        Fake resumed=new Fake(); CompactContext.run(large,interrupted.saved,18,8192,"model-a",resumed);
        check(resumed.saved.optLong("through")==18 && !resumed.inputs.get(0).toString().contains(" id="+savedThrough+" state="),"resume skips checkpointed prefix");
        for(JSONArray input:resumed.inputs) check(ContextBudget.estimate(input)<=CompactContext.inputLimit(8192),"every batch fits token budget");
        List<ChatStore.Message> huge=history(4,20000);
        fails(() -> CompactContext.run(huge,new JSONObject(),2,8192,"model-a",new Fake()),"oversized source message is not silently cut");
        String unicode=repeat("😀 начало конец ",500);
        String excerpt=ContextBudget.excerpt(unicode,1536);
        check(excerpt.length()<=1536 && excerpt.contains("original in local tool journal"),"bounded explicit head-tail excerpt");
        check(!Character.isHighSurrogate(excerpt.charAt(excerpt.length()-1)) && !excerpt.contains("\uFFFD"),"Unicode surrogate safety");
        String shell=new JSONObject().put("output","BEGIN "+repeat("middle ",6000)+" END").put("exit_code",17).put("timed_out",true).toString();
        String projected=ContextBudget.toolText(shell,1536);
        check(projected.contains("BEGIN") && projected.contains("END") && projected.contains("\"exit_code\":17") && projected.contains("\"timed_out\":true"),"status metadata and output tail survive");
        JSONArray raw=calls(10,shell); String original=raw.toString();
        JSONArray active=ContextBudget.projectWire(raw,"model-a");
        check(raw.toString().equals(original) && active.length()==raw.length(),"projection preserves original and pair count");
        check(active.getJSONObject(1).getString("output").length()<=1536 && active.getJSONObject(19).getString("output").length()<=12000,"old vs recent tool budgets");
        check(ContextBudget.estimate(active)<ContextBudget.estimate(raw)/3,"active tool payload reduction");
        Fake live=new Fake(); JSONArray replacement=CompactContext.live(active,262144,"model-a",live);
        check(replacement.toString().equals(live.output.toString()),"active chain native compaction");
        raw.put(ContextBudget.checkpoint(replacement,"model-a"));
        JSONArray suffix=calls(1,"new result");
        suffix.getJSONObject(0).put("call_id","fresh-call"); suffix.getJSONObject(1).put("call_id","fresh-call");
        ContextBudget.append(raw,suffix);
        JSONArray effective=ContextBudget.projectWire(raw,"model-a");
        check(effective.length()==replacement.length()+2 && !effective.toString().contains("_context_window"),"local checkpoints never sent to API");
        check(raw.getJSONObject(1).getString("output").equals(shell),"raw results retained after active checkpoint");
        check(effective.getJSONObject(1).toString().equals(replacement.getJSONObject(1).toString()),"opaque checkpoint exact after new tool call");
        JSONArray switched=ContextBudget.projectWire(raw,"model-b");
        check(switched.length()==22 && !switched.toString().contains("opaque-checkpoint-fixture") && switched.toString().contains("fresh-call"),"active model switch restores all raw call pairs without foreign opaque state");
        check(ContextBudget.projectWire(new JSONArray(raw.toString()),"model-a").toString().equals(effective.toString()),"active checkpoint survives journal serialization and process restart");
        ChatStore.Message retry=new ChatStore.Message(77,1,"assistant","","interrupted","");
        retry.wire=raw.toString();
        JSONArray continued=ContextBudget.projectWire(RetryPolicy.continuation(retry),"model-a");
        check(continued.length()==effective.length()+1 && continued.toString().contains("Do not restart"),"continuation retains checkpoint plus explicit no-replay instruction");
        JSONArray retained=calls(1,shell); ContextBudget.append(retained,nativeWindow());
        JSONArray retainedJournal=new JSONArray().put(ContextBudget.checkpoint(retained,"model-a"));
        check(ContextBudget.projectWire(retainedJournal,"model-a").toString().equals(retained.toString()),"retained outputs inside canonical window never pruned");
        JSONArray images=calls(3,"text");
        images.getJSONObject(1).put("output",new JSONArray().put(new JSONObject().put("type","input_image").put("image_url","data:image/png;base64,fixture")));
        JSONArray imageProjection=ContextBudget.projectWire(images,"model-a");
        check(!imageProjection.getJSONObject(1).toString().contains("data:image") && images.getJSONObject(1).toString().contains("data:image"),"old image context removed, original retained");
        JSONArray orphan=new JSONArray().put(new JSONObject().put("type","function_call_output").put("call_id","missing").put("output","done"));
        fails(() -> ContextBudget.validatePairs(orphan),"orphan tool result rejected");
        JSONArray duplicate=calls(1,"done"); ContextBudget.append(duplicate,calls(1,"done twice"));
        fails(() -> ContextBudget.validatePairs(duplicate),"duplicate completed call identity rejected");
        JSONArray assistantSuffix=ContextBudget.history(CompactContext.tail(messages,1),-1,100000);
        check(assistantSuffix.getJSONObject(0).getString("role").equals("assistant") && assistantSuffix.toString().contains("write_file"),"partial checkpoint ending at user message never drops its following assistant evidence");
        JSONArray pending=new JSONArray().put(new JSONObject().put("type","function_call").put("call_id","pending"));
        ContextBudget.repairInterrupted(pending); ContextBudget.repairInterrupted(pending); ContextBudget.validatePairs(pending);
        check(pending.length()==2 && pending.toString().contains("Outcome unconfirmed"),"interrupted output repaired once, never replayed");
        JSONArray request=OpenAiClient.compactRequest("model-a",nativeWindow(),"rules").names();
        check(request.length()==3,"native contract has model,input,instructions only");
        check(OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(404,"missing")),"unsupported endpoint fallback");
        check(!OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(400,"bad request")) && !OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(429,"quota")) && !OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(500,"outage")),"bad requests, quota, outage not unsupported");
        check(OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(400,"model_not_supported","unsupported")),"explicit unsupported model fallback");
        List<ChatStore.Message> omission=history(10,200);
        JSONArray limited=ContextBudget.history(omission,-1,400);
        check(limited.toString().contains("omitted older turns, not summarized") && ContextBudget.estimate(limited)<=400,"no silent history truncation");
        fails(() -> ContextBudget.history(omission,-1,-1),"negative input budget rejected");
        StringBuilder legacy=new StringBuilder(); JSONArray logs=new JSONArray();
        for(int i=0;i<100;i++) {
            legacy.append("run_shell {} done\n").append(repeat("log ",2000));
            logs.put(new JSONObject().put("name","run_shell").put("arguments","{}").put("state","done").put("output",repeat("log ",2000)));
        }
        JSONObject catalogue=ActionLog.read(logs.toString(),-1,0,4000,"output");
        check(catalogue.getInt("total_actions")==100 && catalogue.getJSONArray("recent_actions").length()==20 && catalogue.getJSONArray("recent_actions").getJSONObject(0).getInt("action_index")==80,"bounded saved-result catalogue");
        JSONObject page=ActionLog.read(logs.toString(),5,2000,5000,"output");
        check(page.getString("output").equals(logs.getJSONObject(5).getString("output").substring(2000,7000)) && page.getInt("next_char")==7000,"exact middle evidence recovered without re-execution");
        check(ActionLog.read(logs.toString(),5,0,50,"arguments").getString("output").equals("{}"),"original arguments also recoverable");
        fails(() -> ActionLog.read(logs.toString(),100,0,20,"output"),"missing saved action rejected");
        fails(() -> ActionLog.read(logs.toString(),0,-1,20,"output"),"negative evidence offset rejected");
        fails(() -> ActionLog.read(logs.toString(),0,0,8001,"output"),"oversized evidence page rejected");
        fails(() -> ActionLog.read(logs.toString(),0,0,20,"secret"),"arbitrary journal fields not exposed");
        JSONArray emojiLog=new JSONArray().put(new JSONObject().put("output","😀end"));
        fails(() -> ActionLog.read(emojiLog.toString(),0,1,20,"output"),"surrogate middle rejected");
        fails(() -> ActionLog.read(emojiLog.toString(),0,0,1,"output"),"evidence page cannot get stuck on surrogate");
        check(ActionLog.read(emojiLog.toString(),0,0,2,"output").getString("output").equals("😀"),"Unicode evidence page exact");
        int before=ContextBudget.estimate(legacy.toString()),after=ContextBudget.estimate(ActionLog.context(logs.toString()));
        check(after<before/4,"tool-heavy history at least 75% smaller on fixture");
        Fake onePass=new Fake(); CompactContext.run(history(40,4000),new JSONObject(),36,262144,"model-a",onePass);
        check(onePass.nativeCalls==1,"144k source characters in one request instead of six or more");
        System.out.println("COMPACT_BENCH tool_history_estimated_tokens="+before+" -> "+after+"; active_tool_estimated_tokens="+ContextBudget.estimate(new JSONArray(original))+" -> "+ContextBudget.estimate(active)+"; 144k_chars_native_requests="+onePass.nativeCalls);
        System.out.println("COMPACT_TESTS_OK "+checks); return checks;
    }
}
