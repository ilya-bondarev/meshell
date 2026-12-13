package com.mesystem.shell;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Every HTTPS URL is intercepted in this test process. No socket or real account is used. */
final class CompactTransportTests {
    private static int checks;
    private static void check(boolean ok,String label) { if(!ok) throw new AssertionError(label); checks++; }
    private static final Queue<Reply> replies=new ArrayDeque<>();
    private static final List<Connection> requests=new ArrayList<>();
    private static final class Reply {
        final String path,body; final int status;
        final CountDownLatch waiting=new CountDownLatch(1);
        Reply(String path,int status,String body) { this.path=path; this.status=status; this.body=body; }
    }
    private static final class Connection extends HttpsURLConnection {
        final Reply reply; final ByteArrayOutputStream sent=new ByteArrayOutputStream();
        final CountDownLatch disconnected=new CountDownLatch(1);
        Connection(URL url,Reply reply) { super(url); this.reply=reply; }
        public void disconnect() { disconnected.countDown(); }
        public boolean usingProxy() { return false; }
        public void connect() { }
        public String getCipherSuite() { return "offline"; }
        public Certificate[] getLocalCertificates() { return null; }
        public Certificate[] getServerCertificates() { return null; }
        public OutputStream getOutputStream() throws IOException { if(reply.status==-1) throw new UnknownHostException(); return sent; }
        public int getResponseCode() { return reply.status; }
        public InputStream getInputStream() {
            byte[] data=reply.body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if(!reply.body.endsWith(": hold")) return new ByteArrayInputStream(data);
            return new ByteArrayInputStream(data) {
                @Override public synchronized int read(byte[] b,int start,int len) {
                    if(available()>0) return super.read(b,start,len);
                    reply.waiting.countDown();
                    try { if(!disconnected.await(5,TimeUnit.SECONDS)) throw new AssertionError("stream was not redirected"); }
                    catch(InterruptedException e) { throw new AssertionError(e); }
                    return -1;
                }
            };
        }
        public InputStream getErrorStream() { return getInputStream(); }
        JSONObject body() throws Exception { return new JSONObject(new String(sent.toByteArray(),java.nio.charset.StandardCharsets.UTF_8)); }
    }
    private static String repeat(String value,int count) { StringBuilder text=new StringBuilder(); for(int i=0;i<count;i++) text.append(value); return text.toString(); }
    private static ChatStore.Message conversation(ChatStore db,long thread) throws Exception {
        for(int i=0;i<6;i++) {
            List<ChatStore.Message> pair=db.addTurn(thread,"turn-"+i+repeat("u",13000),"[]");
            pair.get(1).text=repeat("a",13000); pair.get(1).state="complete"; db.save(pair.get(1));
        }
        return db.addTurn(thread,"Current goal: preserve decisions, do not replay tools.","[]").get(1);
    }
    @SuppressWarnings("unchecked")
    private static void respond(ChatEngine engine,ChatStore.Message answer,AgentConfig config) throws Exception {
        java.lang.reflect.Field field=ChatEngine.class.getDeclaredField("executing"); field.setAccessible(true);
        ThreadLocal<AgentTask> executing=(ThreadLocal<AgentTask>)field.get(engine);
        executing.set(new AgentTask(answer,config,new OpenAiClient.Cancel(),"offline fixture"));
        java.lang.reflect.Method respond=ChatEngine.class.getDeclaredMethod("respond",ChatStore.Message.class,AgentConfig.class,OpenAiClient.Cancel.class); respond.setAccessible(true);
        try { respond.invoke(engine,answer,config,executing.get().token); } finally { executing.remove(); }
    }
    private static String call(String id,String name,String args) throws Exception {
        JSONObject call=new JSONObject().put("type","function_call").put("name",name).put("call_id",id).put("arguments",args);
        return "data: "+new JSONObject().put("type","response.completed").put("response",new JSONObject().put("output",new JSONArray().put(call)))+"\n\n";
    }
    private static void interaction(ChatEngine engine,ChatStore db,OpenAiClient client,AgentConfig config,String path,String answer) throws Exception {
        JSONObject info=new JSONObject().put("context_window",272000).put("max_context_window",872000);
        ContextBudget.Window window=new ContextBudget.Window(info,0);
        check(window.max==872000 && window.usable==828400 && window.trigger==784800 && window.parse("")==0,"catalogue maximum and effective allowance");
        check(new ContextBudget.Window(info,64000).usable==64000 && AgentConfig.legacy(64000,false)==0 && AgentConfig.legacy(64000,true)==64000,"manual caps survive migration");
        engine.autoTitle(false);
        long thread=db.create(); db.settings(thread,config.options(0,true),""); engine.selectThread(thread); ManagementTests.pumpUntil(() -> engine.ready);
        check(engine.planning(thread,true),"allow read-only mode between tasks");
        int before=requests.size();
        String plan="{plan:[{step:'Inspect',status:'completed'},{step:'Describe',status:'in_progress'}]}";
        replies.add(new Reply(path,200,call("step",TurnTools.PLAN,new JSONObject(plan).toString())));
        Reply partial=new Reply(path,200,"data: {\"type\":\"response.output_text.delta\",\"delta\":\"First part\"}\n\n: hold");
        replies.add(partial); replies.add(new Reply(path,200,answer)); replies.add(new Reply(path,200,answer));
        check(engine.send("First request"),"admit live fixture"); ManagementTests.pumpUntil(() -> partial.waiting.getCount()==0);
        synchronized(engine) {
            check(engine.send("Later",new JSONArray(),true) && engine.send("Direction A") && engine.send("Direction B"+repeat(".",180)+"END",new JSONArray(),true),"queue and steer a stalled SSE together");
            long queued=db.queued(thread).get(2).id;
            check(engine.steerQueued(engine.task(thread),queued) && !engine.steerQueued(engine.task(thread),queued),"promote a queued direction only once");
            check(db.queued(thread).size()==3 && !engine.planning(thread,false),"all inputs durable until worker commit, mode locked");
        }
        ManagementTests.pumpUntil(() -> !engine.busy);
        List<ChatStore.Message> history=db.messages(thread); ChatStore.Message live=history.get(1);
        JSONArray definitions=requests.get(before).body().getJSONArray("tools");
        check(TeamTools.contains(definitions,TurnTools.PLAN) && TeamTools.contains(definitions,"read_file") && !TeamTools.contains(definitions,"run_shell") && !TeamTools.contains(definitions,"agent_spawn"),"Plan mode is a capability limit");
        check(history.size()==4 && history.get(2).text.equals("Later") && db.queued(thread).isEmpty() && requests.size()==before+4,"only deferred input creates a second turn: messages="+history.size()+", requests="+(requests.size()-before)+", queue="+db.queued(thread).size());
        String request=requests.get(before+2).body().getJSONArray("input").toString();
        check(!request.contains("_steer") && !request.contains("Later") && request.contains("First part") && request.indexOf("Direction A")>request.indexOf("First part") && request.indexOf("Direction B")>request.indexOf("Direction A") && request.contains("...END"),"partial text and ordered user steering, no internal markers");
        ActionLog.Journal journal=new ActionLog.Journal(live.id,live.actions,false);
        check(journal.calls.size()==1 && journal.plan.done==1 && journal.plan.active==1 && live.text.equals("First part\n\nworking checkpoint"),"one plan call, preserved partial and final answer without replay");
        String future=ContextBudget.history(history,0,50000).toString();
        check(future.contains("Direction A") && future.indexOf("Direction B")<future.indexOf("working checkpoint") && !future.contains("_steer") && RetryPolicy.preserve(live),"future turns preserve directions as user input");
        String ask=new JSONObject("{questions:[{id:'mode',header:'Style',question:'Choose',options:[{label:'Short'},{label:'Long'}]}]}").toString();
        replies.add(new Reply(path,200,call("choice",TurnTools.ASK,ask))); replies.add(new Reply(path,200,answer));
        engine.send("Clarify"); ManagementTests.pumpUntil(() -> engine.task(thread)!=null && engine.task(thread).question!=null);
        TurnTools.Question q=engine.task(thread).question;
        check(engine.answer(thread,q,"Short") && !engine.answer(thread,q,"Long"),"one reply per live decision");
        ManagementTests.pumpUntil(() -> !engine.busy);
        check(requests.get(requests.size()-1).body().toString().contains("answers") && db.messages(thread).get(5).state.equals("complete"),"structured reply reaches same turn");
        replies.add(new Reply(path,200,call("next",TurnTools.ASK,ask))); engine.send("Cancel");
        ManagementTests.pumpUntil(() -> engine.task(thread)!=null && engine.task(thread).question!=null);
        synchronized(engine) {
            check(!engine.answer(thread,q,"Long") && engine.send("Keep me"),"old prompt cannot answer the next one"); engine.cancel();
        }
        ManagementTests.pumpUntil(() -> !engine.busy);
        check(db.queued(thread).size()==1 && db.messages(thread).get(7).state.equals("stopped"),"stopping before steering commit preserves the outbox");
        long fresh=db.create(),first=db.addTurn(fresh,"Name this chat","[]").get(1).id;
        long second=db.addTurn(fresh,"Already queued","[]").get(1).id;
        check(db.titleSeed(fresh,first).equals("Name this chat") && db.titleSeed(fresh,second).isEmpty(),"only first successful answer can schedule its original prompt");
        String quoted=JSONObject.quote(new JSONObject().put("title","UI polish").toString());
        replies.add(new Reply(path,200,answer.replace("working checkpoint",quoted.substring(1,quoted.length()-1))));
        String title=client.title(config.model,db.titleSeed(fresh,first),new OpenAiClient.Cancel());
        JSONObject metadata=requests.get(requests.size()-1).body();
        check(title.equals("UI polish") && !metadata.has("tools") && metadata.getJSONArray("input").length()==1 && metadata.has("text"),"bounded structured title sample, no tools");
        db.rename(fresh,"Mine");
        check(!db.generatedTitle(fresh,title) && db.titleSeed(fresh,first).isEmpty() && db.conversation(fresh).title.equals("Mine"),"user rename wins an in-flight title race");
    }
    static int run(Context isolated,ChatEngine engine,ChatStore db) throws Exception {
        URL.setURLStreamHandlerFactory(protocol -> !"https".equals(protocol)?null:new URLStreamHandler() {
            protected URLConnection openConnection(URL url) throws IOException {
                Reply reply=replies.poll();
                if(reply==null || !url.getPath().equals(reply.path)) throw new IOException("Unscheduled HTTPS request denied: "+url.getPath());
                Connection connection=new Connection(url,reply); requests.add(connection); return connection;
            }
        });
        Class.forName("android.security.keystore2.AndroidKeyStoreProvider").getMethod("install").invoke(null);
        String alias="meshell-offline-compact-test-"+android.os.Process.myPid();
        SecretStore store=new SecretStore(isolated,"offline-compact-test",alias);
        try {
            store.save(new JSONObject().put("access_token","offline-access-fixture").put("refresh_token","offline-refresh-fixture")
                .put("account_id","offline-account-fixture").put("expires",System.currentTimeMillis()/1000+3600));
            AccountStore accounts=new AccountStore(store); String old=accounts.entries().get(0).key;
            JSONObject legacy=accounts.load(); check(legacy.getString("access_token").equals("offline-access-fixture"),"single-account migration preserves access");
            JSONObject other=new JSONObject(legacy.toString()).put("email","second@example.invalid").put("access_token","other-fixture"); accounts.add(other);
            check(accounts.entries().size()==2 && accounts.load().getString("access_token").equals("other-fixture"),"two logins in a shared workspace have independent slots");
            boolean stale=false; try { accounts.refresh(legacy,legacy); } catch(IllegalStateException expected) { stale=true; }
            check(stale && accounts.load().getString("access_token").equals("other-fixture"),"late refresh cannot replace another login");
            accounts.add(other); check(accounts.entries().size()==2,"same account reconnect does not duplicate");
            accounts.removeActive(); check(accounts.load()==null && accounts.entries().size()==1,"removal does not automatically rotate credentials");
            accounts.select(old); check(new AccountStore(store).load().getString("access_token").equals(legacy.getString("access_token")),"explicit account selection persists");
            OpenAiClient client=new OpenAiClient(accounts); client.catalog=new JSONArray().put(new JSONObject().put("slug","model-test").put("supported_reasoning_levels",new JSONArray().put("low").put("high"))); int[] usage={0}; StringBuilder text=new StringBuilder();
            OpenAiClient.Output sink=new OpenAiClient.Output() {
                public void delta(String value) { text.append(value); }
                public void completed(String model,int tokens) { usage[0]+=tokens; }
            };
            JSONArray window=new JSONArray().put(ContextBudget.message("user","retained constraint"))
                .put(new JSONObject().put("type","compaction").put("encrypted_content","opaque-offline-fixture"));
            String response=new JSONObject().put("output",window).put("usage",new JSONObject().put("total_tokens",73)).toString();
            replies.add(new Reply("/backend-api/codex/responses/compact",200,response));
            JSONArray result=client.compact("model-test",new JSONArray().put(ContextBudget.message("user","goal")),"checkpoint rules",new OpenAiClient.Cancel(),sink);
            Connection first=requests.get(0);
            check(result.toString().equals(window.toString()) && usage[0]==73,"HTTP native canonical result and usage");
            check(first.getRequestMethod().equals("POST") && first.getRequestProperty("Accept").equals("application/json"),"native nonstream JSON protocol");
            check(first.body().length()==3 && !first.body().has("reasoning") && !first.body().has("store"),"Codex native request schema");
            check(first.disconnected.getCount()==0 && first.getReadTimeout()==90000,"native timeout configured and connection closed");
            int before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses/compact",401,"{\"error\":{\"message\":\"expired\"}}"));
            replies.add(new Reply("/oauth/token",200,"{\"access_token\":\"offline-renewed-fixture\",\"expires_in\":3600}"));
            replies.add(new Reply("/backend-api/codex/responses/compact",200,response));
            client.compact("model-test",new JSONArray(),"rules",new OpenAiClient.Cancel(),sink);
            check(requests.size()==before+3 && accounts.load().getString("access_token").equals("offline-renewed-fixture"),"401 refreshes credentials exactly once");
            check(requests.get(requests.size()-1).getRequestProperty("Authorization").equals("Bearer offline-renewed-fixture"),"retry uses refreshed credential");
            before=requests.size(); replies.add(new Reply("/backend-api/codex/responses/compact",429,"{\"error\":{\"code\":\"rate_limit_exceeded\",\"message\":\"quota\"}}"));
            boolean quota=false; try { client.compact("model-test",new JSONArray(),"rules",new OpenAiClient.Cancel(),sink); }
            catch(OpenAiClient.HttpFailure e) { quota=e.status==429 && e.code.equals("rate_limit_exceeded"); }
            check(quota && requests.size()==before+1,"429 not retried or classified unsupported");
            before=requests.size(); replies.add(new Reply("/backend-api/codex/responses/compact",404,"{\"error\":{\"message\":\"unsupported\"}}"));
            int unsupported=0;
            for(int i=0;i<2;i++) try { client.compact("unsupported-model",new JSONArray(),"rules",new OpenAiClient.Cancel(),sink); }
            catch(CompactContext.Unsupported e) { unsupported++; }
            check(unsupported==2 && requests.size()==before+1,"unsupported capability cached per model for session");
            JSONObject assistant=ContextBudget.message("assistant","working checkpoint").put("type","message");
            JSONObject completed=new JSONObject().put("type","response.completed").put("response",new JSONObject().put("model","model-test")
                .put("output",new JSONArray().put(assistant)).put("usage",new JSONObject().put("total_tokens",11)));
            replies.add(new Reply("/backend-api/codex/responses",200,"data: "+completed+"\n\n"));
            client.summarize("model-test","low",new JSONArray().put(ContextBudget.message("user","source")),"summary rules",new OpenAiClient.Cancel(),sink);
            JSONObject fallback=requests.get(requests.size()-1).body();
            check(fallback.getJSONObject("reasoning").getString("effort").equals("low") && !fallback.has("tools") && !fallback.getBoolean("store"),"fallback low effort with tools disabled and no server storage");
            check(text.toString().equals("working checkpoint") && usage[0]==157,"fallback completion output and native usage counted");
            OpenAiClient.Cancel stopped=new OpenAiClient.Cancel(); stopped.stop(); before=requests.size();
            boolean cancelled=false; try { client.compact("model-test",new JSONArray(),"rules",stopped,sink); } catch(IOException e) { cancelled=true; }
            check(cancelled && requests.size()==before,"cancelled request never opens transport");
            java.lang.reflect.Method deadline=OpenAiClient.class.getDeclaredMethod("deadline",HttpsURLConnection.class,int.class); deadline.setAccessible(true);
            Connection stalled=new Connection(new URL("https://offline.invalid"),new Reply("",200,""));
            deadline.invoke(null,stalled,20);
            check(stalled.disconnected.await(2,TimeUnit.SECONDS),"hard deadline disconnects stalled request");
            Connection finished=new Connection(new URL("https://offline.invalid"),new Reply("",200,""));
            ScheduledFuture<?> timer=(ScheduledFuture<?>)deadline.invoke(null,finished,100);
            java.lang.reflect.Method clear=OpenAiClient.class.getDeclaredMethod("clearDeadline",ScheduledFuture.class); clear.setAccessible(true); clear.invoke(null,timer);
            check(!finished.disconnected.await(150,TimeUnit.MILLISECONDS),"completed deadline cannot cancel next request");
            java.lang.reflect.Field clientField=ChatEngine.class.getDeclaredField("client"); clientField.setAccessible(true); clientField.set(engine,client);
            String sse="data: "+completed+"\n\n";
            // ~52k fixture: above the 90% trigger including overhead, below capacity.
            AgentConfig config=new AgentConfig("offline","model-test","high",59000,false,"");
            long basic=db.create(); engine.delegates(basic,true); ChatStore.Message basicAnswer=db.addTurn(basic,"Hi","[]").get(1);
            replies.add(new Reply("/backend-api/codex/responses",200,sse)); respond(engine,basicAnswer,new AgentConfig("saved dev profile","model-test","high",64000,true,""));
            check(basicAnswer.state.equals("complete") && !requests.get(requests.size()-1).body().has("tools"),"standard workspace omits phone and team tools even for an opted-in profile");
            check(engine.setAdvanced(true),"explicitly opt in for advanced-mode protocol tests");
            long thread=db.create(); ChatStore.Message answer=conversation(db,thread);
            int sourceCount=db.messages(thread).size(); before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses/compact",200,response));
            replies.add(new Reply("/backend-api/codex/responses",200,sse));
            respond(engine,answer,config);
            JSONObject persisted=new JSONObject(isolated.getSharedPreferences("chat-ui",Context.MODE_PRIVATE).getString("compact-"+thread,"{}"));
            check(answer.state.equals("complete") && requests.size()==before+2 && persisted.has("window"),"engine compacts history then completes answer");
            check(db.messages(thread).size()==sourceCount && db.messages(thread).get(0).text.contains("turn-0"),"engine compaction preserves source DB history");
            JSONObject sent=requests.get(requests.size()-1).body();
            check(sent.getJSONArray("input").toString().contains("opaque-offline-fixture") && !sent.getJSONArray("input").toString().contains("turn-0"),"engine chains canonical checkpoint instead of old source");
            check(sent.getJSONArray("input").toString().contains("turn-5") && sent.getJSONArray("input").toString().contains("Current goal"),"engine keeps latest two user turns outside checkpoint");
            long failureThread=db.create(); ChatStore.Message failureAnswer=conversation(db,failureThread); before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses/compact",429,"{\"error\":{\"code\":\"rate_limit_exceeded\",\"message\":\"quota\"}}"));
            replies.add(new Reply("/backend-api/codex/responses",200,sse));
            respond(engine,failureAnswer,config);
            check(failureAnswer.state.equals("complete") && requests.size()==before+2,"AutoCompact failure can continue when all original context fits");
            check(requests.get(requests.size()-1).body().getJSONArray("input").toString().contains("turn-0") && !isolated.getSharedPreferences("chat-ui",Context.MODE_PRIVATE).contains("compact-"+failureThread),"AutoCompact failure never hides old context or commits bogus checkpoint");
            long liveThread=db.create(); ChatStore.Message liveAnswer=db.addTurn(liveThread,"Continue the existing task, verify unknown outcomes.","[]").get(1);
            JSONArray raw=new JSONArray(); String largeOutput=repeat("v",4000);
            for(int i=0;i<10;i++) {
                raw.put(new JSONObject().put("type","function_call").put("call_id","engine-call-"+i).put("name","run_shell").put("arguments","{}"));
                raw.put(new JSONObject().put("type","function_call_output").put("call_id","engine-call-"+i).put("output",largeOutput));
            }
            liveAnswer.wire=raw.toString(); db.save(liveAnswer); before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses/compact",200,response));
            replies.add(new Reply("/backend-api/codex/responses",200,sse));
            respond(engine,liveAnswer,new AgentConfig("offline","model-test","high",16000,false,""));
            check(liveAnswer.state.equals("complete") && requests.size()==before+2,"engine compacts active tool chain, not just old turns");
            JSONArray savedJournal=new JSONArray(db.messages(liveThread).get(1).wire);
            check(savedJournal.getJSONObject(1).getString("output").equals(largeOutput) && savedJournal.toString().contains("_context_window"),"active checkpoint durable with original raw tool outputs");
            check(!requests.get(requests.size()-1).body().getJSONArray("input").toString().contains("_context_window"),"private journal metadata not sent by engine");
            long graphicsChat=db.create();
            ChatStore.Message huge=db.addTurn(graphicsChat,"graphics task","[]").get(1);
            huge.text=repeat("v",52000)+"END-CHECK"; huge.state="complete"; db.save(huge);
            ChatStore.Message retryAnswer=db.addTurn(graphicsChat,"Continue graphics","[]").get(1);
            before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses/compact",200,response));
            for(int i=0;i<3;i++) replies.add(new Reply("/backend-api/codex/responses",200,sse));
            respond(engine,retryAnswer,new AgentConfig("offline","model-test","high",16000,false,""));
            check(retryAnswer.state.equals("complete") && requests.size()==before+4,"resume after oversized previous answer through bounded summaries");
            check(requests.get(before+2).body().getJSONArray("input").toString().contains("END-CHECK") && db.messages(graphicsChat).get(1).text.equals(huge.text),"final fragment reaches summary; DB source untouched");
            String resumedInput=requests.get(before+3).body().getJSONArray("input").toString();
            check(resumedInput.contains("Continue graphics") && resumedInput.contains("working checkpoint"),"continuation receives checkpoint and current request");
            long overflowThread=db.create(); ChatStore.Message overflow=conversation(db,overflowThread); before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses/compact",429,"{\"error\":{\"message\":\"quota\"}}"));
            respond(engine,overflow,new AgentConfig("offline","model-test","high",40000,false,""));
            check(overflow.state.equals("error") && requests.size()==before+1,"AutoCompact failure stops rather than silently discard decisions when original cannot fit");
            check(db.messages(overflowThread).get(0).text.contains("turn-0"),"failed overflow leaves original history intact");
            long evidenceThread=db.create(); List<ChatStore.Message> evidencePair=db.addTurn(evidenceThread,"Earlier task","[]");
            ChatStore.Message evidence=evidencePair.get(1); String originalEvidence=repeat("z",5000)+"verified-middle-evidence"+repeat("q",5000);
            evidence.actions=new JSONArray().put(new JSONObject().put("name","write_file").put("arguments","{path:/original}").put("output",originalEvidence).put("state","done")).toString(); evidence.state="complete"; db.save(evidence);
            ChatStore.Message reader=db.addTurn(evidenceThread,"Inspect the earlier result without repeating the command.","[]").get(1);
            JSONObject readArgs=new JSONObject().put("message_id",evidence.id).put("action_index",0).put("start_char",5000).put("char_count",24);
            JSONObject readCall=new JSONObject().put("type","function_call").put("name","read_tool_result").put("call_id","read-evidence").put("arguments",readArgs.toString());
            JSONObject readCompletion=new JSONObject().put("type","response.completed").put("response",new JSONObject().put("output",new JSONArray().put(readCall)));
            before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses",200,"data: "+readCompletion+"\n\n"));
            replies.add(new Reply("/backend-api/codex/responses",200,sse));
            respond(engine,reader,new AgentConfig("offline","model-test","high",64000,true,""));
            check(reader.state.equals("complete") && requests.size()==before+2,"engine retrieves evidence through tool protocol without rerunning original tool");
            JSONObject fetched=new JSONObject(new JSONArray(reader.actions).getJSONObject(0).getString("output"));
            check(fetched.getString("output").equals(originalEvidence.substring(5000,5024)) && fetched.getLong("message_id")==evidence.id,"middle of stored output returned exactly");
            check(db.messages(evidenceThread).get(1).actions.equals(evidence.actions),"read-only evidence fetch leaves original journal unchanged");
            java.lang.reflect.Method scopedRead=ChatEngine.class.getDeclaredMethod("readToolResult",long.class,JSONObject.class); scopedRead.setAccessible(true);
            boolean denied=false; try { scopedRead.invoke(engine,liveThread,readArgs); } catch(java.lang.reflect.InvocationTargetException e) { denied=e.getCause() instanceof IllegalArgumentException; }
            check(denied,"saved evidence cannot cross chat boundaries");
            long onceThread=db.create(); ChatStore.Message once=conversation(db,onceThread);
            JSONObject inspectCall=new JSONObject().put("type","function_call").put("name","read_tool_result").put("call_id","inspect-once")
                .put("arguments",new JSONObject().put("message_id",once.id).toString());
            JSONObject inspectStep=new JSONObject().put("type","response.completed").put("response",new JSONObject().put("output",new JSONArray().put(inspectCall)));
            before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses/compact",429,"{\"error\":{\"message\":\"quota\"}}"));
            replies.add(new Reply("/backend-api/codex/responses",200,"data: "+inspectStep+"\n\n"));
            replies.add(new Reply("/backend-api/codex/responses",200,sse));
            respond(engine,once,new AgentConfig("offline","model-test","high",64000,true,""));
            check(once.state.equals("complete") && requests.size()==before+3,"AutoCompact failure is not retried between later tool steps when full context still fits");
            long growingThread=db.create(); ChatStore.Message growing=conversation(db,growingThread);
            inspectCall=new JSONObject(inspectCall.toString()).put("call_id","inspect-growing").put("arguments",new JSONObject().put("message_id",growing.id).toString());
            JSONObject lengthy=ContextBudget.message("assistant",repeat("context",6000)).put("type","message");
            JSONObject growingStep=new JSONObject().put("type","response.completed").put("response",new JSONObject().put("output",new JSONArray().put(lengthy).put(inspectCall)));
            before=requests.size();
            replies.add(new Reply("/backend-api/codex/responses/compact",429,"{\"error\":{\"message\":\"quota\"}}"));
            replies.add(new Reply("/backend-api/codex/responses",200,"data: "+growingStep+"\n\n"));
            respond(engine,growing,new AgentConfig("offline","model-test","high",64000,true,""));
            check(growing.state.equals("error") && requests.size()==before+2 && !new JSONArray(growing.actions).getJSONObject(0).optString("output").isEmpty(),"context growth after failed compaction stops without trimming or replay and keeps the completed tool result");
            final String path="/backend-api/codex/responses";
            long recovery=db.create(); ChatStore.Message interrupted=db.addTurn(recovery,"Use the saved work","[]").get(1);
            JSONArray doneLog=new JSONArray(),doneWire=new JSONArray();
            for(int n=0;n<15;n++) { String id="saved-"+n;
                doneLog.put(new JSONObject().put("name","write_file").put("state","done").put("output","ok"));
                doneWire.put(new JSONObject().put("type","function_call").put("name","write_file").put("call_id",id).put("arguments","{}"));
                doneWire.put(new JSONObject().put("type","function_call_output").put("call_id",id).put("output","ok")); }
            interrupted.actions=doneLog.toString(); interrupted.wire=doneWire.toString(); db.save(interrupted);
            String broken="data: {\"type\":\"response.output_text.delta\",\"delta\":\"partial fixture\"}\n\n";
            replies.add(new Reply(path,200,broken)); before=requests.size(); respond(engine,interrupted,config);
            check(requests.size()==before+1 && interrupted.state.equals("error") && interrupted.error.contains("EOFException") && interrupted.text.equals("partial fixture") && interrupted.actions.equals(doneLog.toString()),"lost response with 15 completed actions preserves text and journal; default makes no inference retry");
            ChatStore.Message live=db.addTurn(db.create(),"Reconnect once","[]").get(1); engine.reconnect(live.thread,true);
            live.actions=doneLog.toString(); live.wire=doneWire.toString();
            replies.add(new Reply(path,200,broken)); replies.add(new Reply(path,200,sse)); before=requests.size(); respond(engine,live,config);
            check(live.state.equals("complete") && live.text.contains("partial fixture") && live.actions.equals(doneLog.toString()) && requests.size()==before+2 && requests.get(before+1).body().getJSONArray("input").toString().contains("saved-14"),"opt-in resumes with settled tools and partial text, without rerunning actions");
            ChatStore.Message never=db.addTurn(db.create(),"Unknown outcome","[]").get(1); never.actions="[{\"name\":\"write_file\",\"state\":\"interrupted\"}]"; engine.reconnect(never.thread,true); before=requests.size(); replies.add(new Reply(path,200,broken)); respond(engine,never,config);
            check(never.state.equals("error") && requests.size()==before+1,"unknown local outcome blocks auto continuation");
            ChatStore.Message dup=db.addTurn(db.create(),"Do not repeat","[]").get(1); dup.actions=doneLog.toString(); dup.wire=doneWire.toString();
            JSONObject repeatCall=new JSONObject().put("type","response.completed").put("response",new JSONObject().put("output",new JSONArray().put(doneWire.getJSONObject(0))));
            replies.add(new Reply(path,200,"data: "+repeatCall+"\n\n")); respond(engine,dup,config);
            check(dup.state.equals("error") && dup.actions.equals(doneLog.toString()) && dup.wire.equals(doneWire.toString()),"duplicate call id rejected before logging or execution");
            ChatStore.Message nosend=db.addTurn(db.create(),"DNS first","[]").get(1); before=requests.size(); replies.add(new Reply(path,-1,"")); replies.add(new Reply(path,200,sse)); respond(engine,nosend,config);
            check(nosend.state.equals("complete") && requests.size()==before+2 && requests.get(before).sent.size()==0 && RetryPolicy.reconnectDelay(2)==0,"pre-upload reconnect is bounded and sends the body only once");
            ChatStore.Message capped=db.addTurn(db.create(),"Output cap","[]").get(1); before=requests.size(); engine.reconnect(capped.thread,true);
            replies.add(new Reply(path,200,"data: {\"type\":\"response.incomplete\",\"response\":{\"incomplete_details\":{\"reason\":\"max_output_tokens\"}}}\n\n")); respond(engine,capped,config);
            check(capped.error.contains("max_output_tokens") && requests.size()==before+1,"provider incomplete reason visible without retry");
            JSONObject capability=client.info("model-test"); capability.put("service_tiers",new JSONArray().put(new JSONObject().put("id","priority")));
            AgentConfig fast=new AgentConfig("fixture","model-test","not-advertised",64000,false,"",true); replies.add(new Reply(path,200,sse)); client.stream(fast,new JSONArray(),new JSONArray(),"fixture",new OpenAiClient.Cancel(),sink);
            JSONObject body=requests.get(requests.size()-1).body(); check(!body.has("reasoning") && body.getString("service_tier").equals("priority"),"tier and effort are independently gated by the live model record");
            capability.remove("service_tiers"); replies.add(new Reply(path,200,sse)); client.stream(fast,new JSONArray(),new JSONArray(),"fixture",new OpenAiClient.Cancel(),sink);
            check(!requests.get(requests.size()-1).body().has("service_tier"),"removed tier cannot be sent by stale profile");
            JSONObject speedRecord=new JSONObject().put("service_tiers",new JSONArray().put(new JSONObject().put("id","priority").put("description","1.5× fixture")));
            check(OpenAiClient.fastTier(speedRecord).contains("1.5×") && OpenAiClient.fastTier(new JSONObject())==null,"only catalogue metadata supplies a numeric speed claim");
            android.content.SharedPreferences prefs=isolated.getSharedPreferences("chat-ui",Context.MODE_PRIVATE);
            long stamp=System.currentTimeMillis(); String expired=RestartTicket.issue(prefs,recovery,null,"slot","",stamp-1000000);
            check(RestartTicket.take(prefs,expired,stamp)==null,"expired restart cannot start a request");
            java.lang.reflect.Field account=ChatEngine.class.getDeclaredField("accountKey"); account.setAccessible(true); account.set(engine,"fixture-slot");
            engine.authenticated=true;
            // Do not request account usage at the end of the fixture answer.
            java.lang.reflect.Field quotaGate=ChatEngine.class.getDeclaredField("quotaPending"); quotaGate.setAccessible(true);
            ((java.util.concurrent.atomic.AtomicBoolean)quotaGate.get(engine)).set(true);
            db.settings(recovery,config,""); db.enqueue(recovery,"unsent queue","[]"); db.draft(recovery,"unsent draft",null,null);
            String ticket=RestartTicket.issue(prefs,recovery,interrupted,"fixture-slot",db.field(recovery,"settings",""),stamp);
            engine.returnFromRestart(UUID.randomUUID().toString(),x -> { throw new AssertionError("forged ticket accepted"); });
            boolean[] opened={false}; replies.add(new Reply(path,200,sse)); before=requests.size();
            engine.returnFromRestart(ticket,x -> opened[0]=true); ManagementTests.pumpUntil(() -> opened[0] && !engine.busy);
            check(engine.threadId()==recovery && requests.size()==before+1 && db.messages(recovery).get(1).state.equals("complete") &&
            db.messages(recovery).get(1).actions.equals(doneLog.toString()) && requests.get(before).body().toString().contains("saved-14"),"one matching relaunch resumes exactly the selected journal with one new request");
            check(db.queued(recovery).size()==1 && db.field(recovery,"draft","").equals("unsent draft"),"relaunch never sends drafts or drains the outbox");
            engine.returnFromRestart(ticket,x -> { throw new AssertionError("replayed restart"); });
            check(RestartTicket.take(prefs,ticket,stamp)==null,"used restart ticket is removed durably");
            ChatStore.Message pending=db.addTurn(db.create(),"unknown","[]").get(1); pending.wire=new JSONArray().put(doneWire.getJSONObject(0)).toString(); pending.state="interrupted"; db.save(pending);
            check(!RetryPolicy.afterRestart(pending,0,false) && !RetryPolicy.afterRestart(never,0,false),"unpaired call or uncertain local result requires manual review");
            String mismatch=RestartTicket.issue(prefs,pending.thread,pending,"different-account","",stamp);
            final boolean[] manual={false}; engine.returnFromRestart(mismatch,x -> manual[0]=!x.isEmpty()); ManagementTests.pumpUntil(() -> manual[0]);
            check(engine.threadId()==pending.thread && requests.size()==before+1,"changed account or unresolved result only opens the chat");
            ChatStore.Message control=pending.copy(); control.wire="[]"; control.state="stopped"; control.attempt=2;
            check(RetryPolicy.afterRestart(control,2,true) && !RetryPolicy.afterRestart(control,1,true) && !RetryPolicy.afterRestart(control,2,false),"resume requires pinned attempt and an explicitly chosen stopped answer");
            control.state="complete"; check(!RetryPolicy.afterRestart(control,2,true),"restart does not regenerate a complete answer");
            control.actions=new JSONArray().put(new JSONObject().put("state","done").put("name","restart_self").put("output",new JSONObject().put("scheduled",true).toString())).toString();
            check(RetryPolicy.scheduledRestart(control),"continued answer cannot schedule the same restart again");
            interaction(engine,db,client,config,path,sse);
            account.set(engine,""); engine.authenticated=false;
            long parentThread=db.create(); ChatStore.Message boss=db.addTurn(parentThread,"private-parent-marker","[]").get(1); OpenAiClient.Cancel parentToken=new OpenAiClient.Cancel();
            java.lang.reflect.Method begin=ChatEngine.class.getDeclaredMethod("beginTask",ChatStore.Message.class,AgentConfig.class,OpenAiClient.Cancel.class),end=ChatEngine.class.getDeclaredMethod("endTask",OpenAiClient.Cancel.class,ChatStore.Message.class),analyst=ChatEngine.class.getDeclaredMethod("analyst",AgentTask.class,String.class,JSONObject.class);
            begin.setAccessible(true); end.setAccessible(true); analyst.setAccessible(true); engine.delegates(parentThread,true); check((Boolean)begin.invoke(engine,boss,config,parentToken),"parent task registered");
            AgentTask parent=engine.task(parentThread); replies.add(new Reply(path,200,sse));
            JSONObject child=(JSONObject)analyst.invoke(engine,parent,"agent_spawn",new JSONObject().put("task","own-child-prompt"));
            JSONObject report=(JSONObject)analyst.invoke(engine,parent,"agent_join",child); JSONObject sentChild=requests.get(requests.size()-1).body();
            check(!sentChild.has("tools") && !sentChild.toString().contains("private-parent-marker") && sentChild.toString().contains("own-child-prompt") && report.getString("state").equals("complete") && report.getString("report").equals("working checkpoint"),"parallel child returns report without parent history or tools");
            end.invoke(engine,parentToken,boss);
long marathonThread=db.create(); ChatStore.Message marathon=db.addTurn(marathonThread,"Count offline steps","[]").get(1);
JSONObject args=new JSONObject().put("message_id",marathon.id).put("action_index",0).put("char_count",1);
for(int i=0;i<105;i++) {
    JSONObject call=new JSONObject().put("type","function_call").put("name","read_tool_result").put("arguments",args.toString()).put("call_id","step-"+i);
    JSONObject event=new JSONObject().put("type","response.completed").put("response",new JSONObject().put("output",new JSONArray().put(call)));
    replies.add(new Reply("/backend-api/codex/responses",200,"data: "+event+"\n\n"));
}
before=requests.size(); replies.add(new Reply("/backend-api/codex/responses",200,sse));
respond(engine,marathon,new AgentConfig("offline","model-test","low",128000,true,""));
JSONArray journal=new JSONArray(marathon.actions);
check(marathon.state.equals("complete") && requests.size()==before+106 && journal.length()==105 && journal.getJSONObject(104).getString("state").equals("done"),"105 consecutive tool rounds complete without a step limit");
check(replies.isEmpty(),"all protocol fixtures consumed without any live HTTPS request");
        } finally {
            store.clear(); KeyStore keys=KeyStore.getInstance("AndroidKeyStore"); keys.load(null); if(keys.containsAlias(alias)) keys.deleteEntry(alias);
        }
        System.out.println("COMPACT_TRANSPORT_TESTS_OK "+checks); return checks;
    }
}
