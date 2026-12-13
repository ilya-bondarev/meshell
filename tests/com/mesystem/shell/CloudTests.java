package com.mesystem.shell;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import static com.mesystem.shell.CloudClient.*;
import static com.mesystem.shell.CloudWire.*;
import static com.mesystem.shell.CloudSession.Access.*;

/** In-memory ThreadService fixture. No credentials, HTTP engine or real submissions. */
final class CloudTests {
    private static int checks;
    private static void check(boolean ok,String label) {
        if(!ok) throw new AssertionError("Cloud: "+label);
        checks++;
    }
    private interface Call { void run() throws Exception; }
    private static void fails(int code,Call call) throws Exception {
        try { call.run(); throw new AssertionError("Expected Cloud failure "+code); }
        catch(Failure f) { check(f.code==code,"failure code "+code); }
    }
    private static void wire() throws Exception {
        byte[] data=new Out().text(32,"Тест 🌥").number(7,300).toByteArray();
        ByteBuffer frame=frame(data); byte[] bytes=new byte[frame.remaining()]; frame.get(bytes);
        String mime="application/grpc";
        In reply=new In(response(200,mime+"+proto",null,"0",bytes));
        check(reply.text(32).equals("Тест 🌥") && reply.number(7,0)==300,"framing and multibyte tags, UTF-8 and varint");
        fails(16,() -> response(200,mime,"16",null,new byte[0]));
        fails(7,() -> response(200,mime,null,"7",bytes));
        fails(8,() -> response(429,null,null,null,bytes));
        fails(Failure.PROTOCOL,() -> response(200,mime,null,null,bytes));
        fails(Failure.PROTOCOL,() -> response(200,mime,"0",null,bytes));
        fails(Failure.PROTOCOL,() -> response(200,mime,"0","7",bytes));
        fails(Failure.PROTOCOL,() -> response(200,"text/html",null,"0",bytes));
        fails(Failure.PROTOCOL,() -> response(200,mime,null,"0",Arrays.copyOf(bytes,bytes.length+5)));
        bytes[0]=1;
        fails(Failure.PROTOCOL,() -> response(200,mime,null,"0",bytes));
        fails(Failure.PROTOCOL,() -> new In(new byte[]{10,3,1}));
        fails(Failure.PROTOCOL,() -> new In(new byte[]{8,(byte)128}));
        fails(Failure.PROTOCOL,() -> new In(new byte[]{10,1,(byte)255}).text(1));
        fails(Failure.PROTOCOL,() -> new In(new Out().text(1,"x").text(1,"y").toByteArray()).id(1));
    }
    private static Out page(Out rows,String cursor) { return new Out().message(1,rows).text(2,cursor); }
    private static Out thread(String id,boolean writable) {
        return new Out().text(14,id).number(3,writable?1:0).text(17,"Project").text(21,"Preview").text(15,"model").number(32,1800000000L);
    }
    private static Out turn(String id,int status) { return new Out().text(4,id).number(8,status); }
    private static Out item(String turn,int kind,Out body) { return new Out().text(1,turn).message(2,new Out().message(kind,body)); }
    private static Out user(String turn,String id,String text) {
        Out content=new Out().message(1,new Out().message(1,new Out().text(1,text))).message(1,new Out().message(2,new Out()));
        return item(turn,1,new Out().text(1,id).message(2,content).text(3,"u"));
    }
    static final class Server implements Rpc,CloudSession.Host {
        final ArrayDeque<CloudSession.Request> jobs=new ArrayDeque<>();
        final ArrayList<String> keys=new ArrayList<>();
        final CloudClient client=new CloudClient(this);
        final CloudSession session=new CloudSession(this);
        int prepares,resumes,status=1,outcome=1,turnReads;
        String echo="old",latest="turn",text="",destination="";
        Method fail;
        boolean mismatch,unnamed;
        public void execute(CloudSession.Request r) { jobs.add(r); }
        void step() throws Exception {
            CloudSession.Request r=jobs.remove();
            try { r.run(client); r.finish(0); } catch(Failure f) { r.finish(f.code); }
        }
        public byte[] unary(Method method,byte[] request) throws Exception {
            In req=new In(request);
            if(method==fail && method!=Method.AddUserMessage) throw new Failure(Failure.NETWORK);
            switch(method) {
                case ListThreads:
                    check(req.number(3,0)==2 && req.number(4,0)==2 && req.number(5,1)==0 && req.message(6).rows(1).isEmpty(),"all originators, unarchived, recent first");
                    if(!req.text(1).isEmpty()) {
                        check(req.text(1).equals("before"),"opaque list cursor");
                        return page(new Out().message(1,thread("read-only",false)),"").toByteArray();
                    }
                    return page(new Out().message(1,unnamed?new Out().text(14,"pc"):thread("pc",true)),"before").toByteArray();
                case SetThreadName:
                    check(req.id(1).equals("pc") && req.text(2).equals("My project"),"rename addresses only the selected thread");
                    return new byte[0];
                case ReadThread:
                    return new Out().message(1,new Out().text(14,req.id(1))).toByteArray();
                case ListTurns:
                    turnReads++;
                    check(req.number(3,0)==1 && req.number(4,0)==2,"latest status only");
                    return page(status==0?new Out():new Out().message(1,turn(latest,status)),"").toByteArray();
                case ListItems:
                    if(unnamed && req.number(5,0)==1) return page(new Out().message(1,user("turn","old","First request")),"").toByteArray();
                    check(req.number(5,0)==2 && req.text(2).isEmpty(),"whole thread, descending");
                    if(!req.text(3).isEmpty()) {
                        check(req.text(3).equals("prior"),"opaque history cursor");
                        return page(new Out().message(1,user("older","0","Older")),"").toByteArray();
                    }
                    Out rows=new Out().message(1,item("turn",3,new Out().text(2,"a").text(6,"**Answer**")))
                        .message(1,item("turn",9,new Out().text(1,"untrusted tool payload")))
                        .message(1,user("turn",echo,"Вопрос"));
                    return page(rows,"prior").toByteArray();
                case Prewarm:
                    prepares++;
                    check(req.message(10).message(1).message(1)!=null && req.message(28).text(1).equals("codex"),"managed environment");
                    return new Out().message(14,thread("new",true)).toByteArray();
                case Resume:
                    resumes++; destination=req.id(1);
                    check(req.number(2,0)==1,"resume waits for readiness");
                    return new byte[0];
                case AddUserMessage:
                    String id=req.id(4); keys.add(id); destination=req.id(23);
                    text=req.message(11).message(1).message(1).text(1);
                    check(req.number(30,0)==(status==4?1:3),"Steer or StartIfIdle");
                    if(method==fail) throw new Failure(Failure.NETWORK);
                    Out result=new Out().text(3,mismatch?"foreign":id).number(2,outcome);
                    if(outcome==4) result.message(5,new Out().text(1,"queued").text(3,id));
                    else if(outcome!=3) result.message(1,turn("turn",4));
                    return result.toByteArray();
                default: throw new AssertionError(method);
            }
        }
    }
    private static final Runnable observer=() -> {};
    private static Server connected() throws Exception {
        Server server=new Server(); CloudSession s=server.session;
        s.account(1,READY); check(server.jobs.isEmpty(),"no cloud traffic before opening tab");
        s.attach(observer); server.step(); return server;
    }
    private static void history() throws Exception {
        Server server=connected(); CloudSession s=server.session;
        Chat pc=s.chats.rows.get(0);
        check(pc.updated==1800000000000L && pc.writable && pc.id.equals("pc") && s.canCreate(),"thread metadata");
        s.more(); server.step(); s.open(pc); check(!s.inChat && s.older(),"stale row cannot open");
        s.open(s.chats.rows.get(0)); server.step(); s.draft="ignored"; s.send();
        check(!s.writable() && server.jobs.isEmpty(),"read-only chat");
        s.back(); server.step(); s.newest(); server.step();
        s.open(s.chats.rows.get(0)); server.step();
        Page<Message> first=s.items;
        check(first.rows.size()==2 && first.rows.get(0).user && first.rows.get(0).hasOther && first.rows.get(0).text.equals("Вопрос") &&
            !first.rows.get(1).user && first.rows.get(1).text.equals("**Answer**"),"chronological text, unsupported content marked, tools skipped");
        s.refresh(); server.step(); check(s.items==first,"unchanged page preserves rendered rows");
        int reads=server.turnReads;
        s.more(); server.step();
        check(server.turnReads==reads && s.older() && !s.canSend() && s.items.rows.get(0).text.equals("Older"),"older snapshot is not a send target");
        server.status=4; s.newest(); server.step(); s.draft="reply"; s.send();
        check(s.running() && s.sending(),"steer while running"); server.outcome=2; server.step(); server.step();
        check(server.resumes==0 && s.pending()!=null && s.shouldPoll(),"old turn alone cannot confirm steer");
        server.echo=server.keys.get(0); server.keys.clear(); s.poll(); server.step();
        check(s.pending()==null,"steer confirmed by exact client UUID"); s.draft="reply";
        server.status=1; s.poll(); server.step(); check(!s.shouldPoll() && s.sendable(),"terminal status stops polling");
        server.fail=Method.ListItems; s.refresh(); server.step();
        check(s.items!=null && s.error==Failure.NETWORK && !s.canSend() && !s.shouldPoll(),"failed refresh keeps snapshot without retry");
        server.fail=null; s.refresh(); server.step(); server.fail=Method.Resume; s.send(); server.step();
        check(s.pending()==null && server.keys.isEmpty() && s.draft.equals("reply"),"failed resume never submits or discards draft");
        fails(Failure.PROTOCOL,() -> new CloudClient((m,b) -> page(new Out(),"repeat").toByteArray()).list("repeat"));
    }
    private static void admission() throws Exception {
        Server server=connected(); CloudSession s=server.session;
        s.open(null); s.draft="   "; s.send();
        s.draft=String.join("",Collections.nCopies(ChatEngine.MESSAGE_LIMIT+1,"x")); s.send();
        check(server.jobs.isEmpty() && s.tooLong() && server.prepares==0,"opening and invalid drafts never prewarm");
        s.draft="Первый 🌥"; server.fail=Method.AddUserMessage;
        s.send(); s.send(); s.refresh(); s.back();
        check(s.sending() && s.inChat && server.jobs.size()==1,"one request despite double tap, refresh and Back");
        server.step(); CloudSession.Pending first=s.pending();
        check(s.unknown() && !s.canRetry() && s.draft.equals(server.text) && server.destination.equals("new") && server.prepares==1 && server.resumes==0,"lost response retains prepared identity and text");
        check(UUID.fromString(first.id).version()==4 && !s.shouldPoll(),"unique client id, no automatic retry");
        s.send(); s.retry(first); s.poll(); check(server.jobs.isEmpty(),"no retry before checking latest history");
        server.fail=null; s.refresh(); server.step(); check(s.canRetry(),"checked history permits confirmation");
        s.account(1,WAITING); s.retry(first); check(server.jobs.isEmpty() && !s.editable(),"pending login blocks cloud actions");
        s.account(1,READY); server.step(); check(s.canRetry() && s.pending()==first,"cancelled login preserves identity");
        server.mismatch=true; s.retry(first); server.step();
        check(s.unknown() && s.error==Failure.PROTOCOL && !s.canRetry(),"mismatched success is uncertain");
        server.mismatch=false; s.refresh(); server.step(); s.retry(first);
        check(server.jobs.isEmpty(),"confirmation bound to exact receipt");
        server.outcome=3; s.retry(s.pending()); server.step();
        check(!s.unknown() && s.pending()!=null && server.keys.equals(Arrays.asList(first.id,first.id,first.id)) && server.resumes==2 && server.prepares==1,"explicit retries reuse UUID and prepared thread");
        server.step(); check(s.shouldPoll() && !s.canSend(),"duplicate receipt without turn awaits history");
        server.echo=first.id; server.latest="prior"; s.poll(); server.step();
        check(s.pending()==null && s.shouldPoll() && !s.canSend(),"echo after status read rechecks status");
        server.latest="turn"; s.poll(); server.step(); check(s.canSend() && !s.shouldPoll(),"reconciled authoritative snapshot");
    }
    private static void lifecycle() throws Exception {
        Server server=connected(); CloudSession s=server.session;
        s.open(s.chats.rows.get(0)); server.step(); s.draft="Continue"; s.send(); s.detach(observer);
        server.step(); check(server.destination.equals("pc") && server.keys.size()==1 && s.pending()!=null && !s.loading() && !s.shouldPoll(),"detaching keeps submit, not polling");
        s.attach(observer); server.step(); check(s.pending()==null && server.keys.size()==1,"reattach reconciles by turn, never resends");
        server.outcome=4; s.draft="Next"; s.send(); server.step(); server.step();
        check(s.pending()!=null && !s.unknown() && s.shouldPoll(),"queue acceptance is not completion");
        for(int i=0;i<30 && s.shouldPoll();i++) { s.poll(); server.step(); }
        check(!s.shouldPoll() && !s.canSend() && server.keys.size()==2,"bounded waiting, no implicit requeue");
        s.refresh(); CloudSession.Request old=server.jobs.remove(); old.run(server.client);
        s.account(2,READY); old.finish(0);
        check(old.cancelled && s.items==null && s.chats==null && !s.inChat && s.draft.isEmpty() && s.loading(),"account change ignores stale callback and clears snapshots");
        server.step(); s.open(s.chats.rows.get(0)); server.step();
        check(s.pending()==null && s.canSend(),"same thread id cannot inherit another account receipt");
        s.refresh(); old=server.jobs.remove(); s.detach(observer); old.finish(7);
        check(old.cancelled && !s.loading() && s.error==0,"detaching cancels only reads");
        s.account(3,SIGN_IN); s.attach(observer); s.refresh(); s.open(null); s.account(3,UNSUPPORTED); s.refresh();
        check(server.jobs.isEmpty() && !s.canCreate(),"signed out or unsupported platforms are offline");
    }
    static int run() throws Exception {
        checks=0; wire(); history(); admission(); lifecycle();
        Server server=connected(); CloudSession session=server.session;
        server.unnamed=true; session.refresh(); server.step(); Chat blank=session.chats.rows.get(0);
        session.resolve(blank); session.resolve(blank); server.step();
        check(server.jobs.isEmpty() && session.displayName(blank).equals("First request"),"coalesced cloud title fallback to first user item");
        session.open(blank); server.status=4; server.step(); session.draft="adjust"; session.send();
        server.fail=Method.AddUserMessage; server.step(); server.status=1; session.refresh(); server.step();
        check(session.canRelease() && !session.canRetry(),"never resend a steer to a completed turn");
        session.release(session.pending());
        check(session.editable() && session.draft.equals("adjust") && server.keys.size()==1 && server.jobs.isEmpty(),"only explicit recovery returns a draft, not a submission");
        session.rename(blank,"  My project  ");
        check(session.sending() && !session.canSend(),"explicit rename takes the cloud write slot"); server.step();
        check(session.displayName(blank).equals("My project") && session.draft.equals("adjust") && server.keys.size()==1,"rename does not submit draft");
        server.fail=Method.SetThreadName; session.rename(blank,"not confirmed"); server.step();
        check(session.error!=0 && session.displayName(blank).equals("My project") && server.jobs.isEmpty(),"failed rename never shown as confirmed or retried");
        System.out.println("CLOUD_TESTS_OK "+checks); return checks;
    }
}
