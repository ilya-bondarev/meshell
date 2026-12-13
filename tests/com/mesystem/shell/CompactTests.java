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
        int nativeCalls,textCalls,saves,failAt=-1; boolean unsupported,stopped,stopOnReturn;
        String summary="Goal; exact /repo/path; write_file done; paid action outcome unknown: verify, do not replay; next steps.";
        Fake() throws Exception { }
        public JSONArray compact(JSONArray input) throws Exception {
            nativeCalls++; inputs.add(new JSONArray(input.toString()));
            if(nativeCalls==failAt) throw new IOException("injected transport failure");
            if(unsupported) throw new CompactContext.Unsupported("unsupported endpoint");
            if(stopOnReturn) stopped=true;
            return new JSONArray(output.toString());
        }
        public String summarize(JSONArray input) { if(!unsupported) inputs.add(input); textCalls++; return summary; }
        public String redact(String value) { return value.replace("fixture-sensitive-value","[masked]"); }
        public void check() throws Exception { if(stopped) throw new IOException("stopped"); }
        public void progress(int part,long through) { }
        public void checkpoint(JSONObject state) throws Exception {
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
    private static void journals() throws Exception {
        JSONObject args=new JSONObject().put("command","echo   Проба").put("cwd","/project");
        JSONObject result=new JSONObject().put("output","hello").put("exit_code",17).put("timed_out",true).put("truncated",true);
        JSONObject record=new JSONObject().put("name","run_shell").put("arguments",args.toString()).put("output",result.toString()).put("started",71).put("elapsed_ms",404).put("state","done");
        JSONArray calls=new JSONArray().put(record).put(new JSONObject().put("name","read_file").put("state","running"))
            .put(new JSONObject().put("name","legacy").put("state","done").put("output","old plain text"))
            .put(new JSONObject().put("name","x").put("state","interrupted")).put(new JSONObject().put("name","y").put("state","stopped")).put(JSONObject.NULL);
        ActionLog.Journal journal=new ActionLog.Journal(61,calls.toString(),true);
        check(journal.calls.size()==6 && journal.issues==4 && journal.message==61,"active and successful calls are not issues");
        ActionLog.Entry shell=journal.calls.get(0);
        check(shell.status==ActionLog.Status.ERROR && shell.index==0 && shell.elapsed==404 && shell.started==71,"nonzero tool exit wins over legacy done flag");
        check(shell.matches("ПРОБА") && shell.matches("PROJECT") && shell.matches("Run_shell") && !shell.matches("hello") && shell.hint.equals("echo Проба"),"search by tool, command and directory, not arbitrary results");
        ActionLog.Detail detail=shell.detail();
        check(detail.arguments.contains("Проба") && detail.raw.equals(result.toString()) && detail.result.equals("hello") && detail.timedOut && detail.truncated && detail.exit==17,"display projection keeps exact recorded output separately");
        check(journal.calls.get(1).status==ActionLog.Status.ACTIVE && new ActionLog.Journal(61,calls.toString(),false).calls.get(1).status==ActionLog.Status.UNKNOWN,"orphaned running call is never shown as active");
        check(journal.calls.get(2).status==ActionLog.Status.DONE && journal.calls.get(2).detail().result.equals("old plain text"),"migrated plain text remains readable");
        check(journal.calls.get(3).status==ActionLog.Status.UNKNOWN && journal.calls.get(4).status==ActionLog.Status.STOPPED && journal.calls.get(5).status==ActionLog.Status.DAMAGED,"interrupt, explicit stop and damage are distinct");
        check(new ActionLog.Journal(2,"[]",false).calls.isEmpty() && new ActionLog.Journal(2,null,false).issues==1 && new ActionLog.Journal(2,"broken",false).calls.get(0).detail().raw.equals("broken"),"corrupt journal is inspectable, not silently empty");
        record.put("output","not JSON");
        check(new ActionLog.Journal(2,calls.toString(),false).calls.get(0).status==ActionLog.Status.DAMAGED,"malformed modern result cannot claim success");
        check(ActionLog.failed(new JSONObject().put("timed_out",true)) && ActionLog.failed(new JSONObject().put("exit_code",1)) && !ActionLog.failed(new JSONObject().put("exit_code",0)),"live and saved failure classification agree");
        String data=repeat("a",ContextBudget.RESULT_PAGE_CHARS-1)+"😀"+"tail";
        List<String> pages=ActionLog.Detail.pages(data);
        check(pages.size()==2 && pages.get(1).startsWith("😀") && data.equals(pages.get(0)+pages.get(1)) && ActionLog.Detail.pages("").size()==1,"inspection pages round trip without splitting a Unicode pair");
    }
    static int run() throws Exception {
        checks=0;
        List<ChatStore.Message> messages=history(8,20);
        journals();
        check(CompactContext.cutoff(messages)==4,"keep last two whole turns");
        check(CompactContext.cutoff(history(3,20))==0,"short history no compaction");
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
        Fake split=new Fake(); huge.get(0).text=repeat("😀Текст",5000);
        CompactContext.run(huge,new JSONObject(),2,8192,"model-a",split);
        check(split.saves==2 && split.saved.optLong("through")==2 && split.textCalls>2,"oversized messages checkpoint only after their final fragment");
        StringBuilder rebuilt=new StringBuilder();
        for(JSONArray batch:split.inputs) {
            check(ContextBudget.estimate(batch)<=CompactContext.inputLimit(8192),"fragment fits");
            String fragment=batch.getJSONObject(batch.length()-1).getJSONArray("content").getJSONObject(0).getString("text");
            if(fragment.startsWith("[Fragment of user")) rebuilt.append(fragment.substring(fragment.indexOf('\n')+1));
        }
        check(rebuilt.toString().endsWith(huge.get(0).text),"fragment boundaries preserve complete Unicode source");
        Fake partial=new Fake() {
            public String summarize(JSONArray input) { return textCalls++==0?summary:""; }
        };
        fails(() -> CompactContext.run(huge,new JSONObject(),2,8192,"model-a",partial),"failure in middle of fragmented source");
        check(partial.saves==0,"partial message never advances checkpoint");
        Fake bulky=new Fake(); bulky.output.put(ContextBudget.message("user",repeat("x",30000)));
        CompactContext.run(messages,new JSONObject(),4,8192,"model-a",bulky);
        check(bulky.textCalls==1 && bulky.saved.has("summary") && !bulky.saved.has("window"),"valid oversized native result replaced with bounded summary");
        Fake multi=new Fake(); JSONArray big=calls(20,repeat("q",3000));
        CompactContext.live(big,8192,"model-a",multi);
        int covered=0;
        for(JSONArray batch:multi.inputs) {
            ContextBudget.validatePairs(batch);
            check(ContextBudget.estimate(batch)<=CompactContext.inputLimit(8192),"live batch fits");
            for(int j=0;j<batch.length();j++) if("function_call".equals(batch.getJSONObject(j).optString("type"))) covered++;
        }
        check(covered==20 && multi.textCalls>1,"oversized active journal covers all call groups");
        Fake rebuild=new Fake(); JSONObject old=new JSONObject(state.toString());
        old.getJSONArray("window").put(ContextBudget.message("user",repeat("z",30000)));
        CompactContext.run(messages,old,4,8192,"model-a",rebuild);
        check(rebuild.textCalls==1 && rebuild.saved.optLong("through")==4 && !rebuild.inputs.get(0).toString().contains("opaque-checkpoint"),"rebuild crowded window from source even without a new prefix");
        String unicode=repeat("😀 начало конец ",500);
        String excerpt=ContextBudget.excerpt(unicode,1536);
        check(excerpt.length()<=1536 && excerpt.contains("original in local tool journal"),"bounded explicit head-tail excerpt");
        check(!Character.isHighSurrogate(excerpt.charAt(excerpt.length()-1)) && !excerpt.contains("\uFFFD"),"Unicode surrogate safety");
        String shell=new JSONObject().put("output","BEGIN "+repeat("middle ",6000)+" END").put("exit_code",17).put("timed_out",true).toString();
        String projected=ContextBudget.toolText(shell,1536);
        check(projected.contains("BEGIN") && projected.contains("END") && projected.contains("\"exit_code\":17") && projected.contains("\"timed_out\":true"),"status metadata and output tail survive");
        JSONArray raw=calls(10,shell); String original=raw.toString();
        check(ContextBudget.projectWire(raw,"model-a",262144).toString().equals(original),"ample budget preserves all tool evidence regardless of age");
        JSONArray active=ContextBudget.projectWire(raw,"model-a",20000);
        check(raw.toString().equals(original) && active.length()==raw.length(),"projection preserves original and pair count");
        check(ContextBudget.estimate(active)<=20000 && active.getJSONObject(19).getString("output").equals(shell),"pressure shortens oldest text and leaves newest evidence intact");
        Fake live=new Fake(); JSONArray replacement=CompactContext.live(active,262144,"model-a",live);
        check(replacement.toString().equals(live.output.toString()),"active chain native compaction");
        raw.put(ContextBudget.checkpoint(replacement,"model-a"));
        JSONArray suffix=calls(1,"new result");
        suffix.getJSONObject(0).put("call_id","fresh-call"); suffix.getJSONObject(1).put("call_id","fresh-call");
        ContextBudget.append(raw,suffix);
        JSONArray effective=ContextBudget.projectWire(raw,"model-a",262144);
        check(effective.length()==replacement.length()+2 && !effective.toString().contains("_context_window"),"local checkpoints never sent to API");
        check(raw.getJSONObject(1).getString("output").equals(shell),"raw results retained after active checkpoint");
        check(effective.getJSONObject(1).toString().equals(replacement.getJSONObject(1).toString()),"opaque checkpoint exact after new tool call");
        JSONArray switched=ContextBudget.projectWire(raw,"model-b",262144);
        check(switched.length()==22 && !switched.toString().contains("opaque-checkpoint-fixture") && switched.toString().contains("fresh-call"),"active model switch restores all raw call pairs without foreign opaque state");
        check(ContextBudget.projectWire(new JSONArray(raw.toString()),"model-a",262144).toString().equals(effective.toString()),"active checkpoint survives journal serialization and process restart");
        ChatStore.Message retry=new ChatStore.Message(77,1,"assistant","","interrupted","");
        retry.wire=raw.toString();
        JSONArray continued=ContextBudget.projectWire(RetryPolicy.continuation(retry),"model-a",262144);
        check(continued.length()==effective.length()+1 && continued.toString().contains("Do not restart"),"continuation retains checkpoint plus explicit no-replay instruction");
        JSONArray retained=calls(1,shell); ContextBudget.append(retained,nativeWindow());
        JSONArray retainedJournal=new JSONArray().put(ContextBudget.checkpoint(retained,"model-a"));
        check(ContextBudget.projectWire(retainedJournal,"model-a",1).toString().equals(retained.toString()),"retained outputs inside canonical window never pruned");
        JSONArray images=calls(3,"text");
        images.getJSONObject(1).put("output",new JSONArray().put(new JSONObject().put("type","input_image").put("image_url","data:image/png;base64,fixture")));
        JSONArray imageProjection=ContextBudget.projectWire(images,"model-a",1);
        check(imageProjection.getJSONObject(1).toString().equals(images.getJSONObject(1).toString()),"projection preserves original images even under pressure");
        JSONArray orphan=new JSONArray().put(new JSONObject().put("type","function_call_output").put("call_id","missing").put("output","done"));
        fails(() -> ContextBudget.validatePairs(orphan),"orphan tool result rejected");
        JSONArray duplicate=calls(1,"done"); ContextBudget.append(duplicate,calls(1,"done twice"));
        fails(() -> ContextBudget.validatePairs(duplicate),"duplicate completed call identity rejected");
        JSONArray assistantSuffix=ContextBudget.history(CompactContext.tail(messages,1),-1,100000);
        check(assistantSuffix.getJSONObject(0).getString("role").equals("assistant") && assistantSuffix.toString().contains("write_file"),"partial checkpoint ending at user message never drops its following assistant evidence");
        JSONArray pending=new JSONArray().put(new JSONObject().put("type","function_call").put("call_id","pending"));
        ContextBudget.repairInterrupted(pending); ContextBudget.repairInterrupted(pending); ContextBudget.validatePairs(pending);
        check(pending.length()==2 && pending.toString().contains("Outcome unconfirmed"),"interrupted output repaired once, never replayed");
        check(OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(404,"missing")),"unsupported endpoint fallback");
        check(!OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(400,"bad request")) && !OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(429,"quota")) && !OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(500,"outage")),"bad requests, quota, outage not unsupported");
        check(OpenAiClient.unsupportedCompaction(new OpenAiClient.HttpFailure(400,"model_not_supported","unsupported")),"explicit unsupported model fallback");
        List<ChatStore.Message> omission=history(10,200);
        JSONArray limited=ContextBudget.history(omission,-1,400);
        check(limited.toString().contains("omitted older turns, not summarized") && ContextBudget.estimate(limited)<=400,"no silent history truncation");
        fails(() -> ContextBudget.history(omission,-1,-1),"negative input budget rejected");
        JSONArray logs=new JSONArray();
        for(int i=0;i<100;i++) {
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
        Fake onePass=new Fake(); CompactContext.run(history(40,4000),new JSONObject(),36,262144,"model-a",onePass);
        check(onePass.nativeCalls==1,"144k source characters in one request instead of six or more");
        System.out.println("COMPACT_TESTS_OK "+checks); return checks;
    }
}
