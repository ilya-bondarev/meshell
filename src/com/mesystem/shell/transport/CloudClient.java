package com.mesystem.shell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static com.mesystem.shell.CloudWire.*;

/** Native Codex cloud-client ThreadService schema. Reads are snapshots, not a replay stream. */
final class CloudClient {
    enum Method { ListThreads, ReadThread, SetThreadName, ListItems, ListTurns, Prewarm, Resume, AddUserMessage }
    interface Rpc { byte[] unary(Method method,byte[] request) throws Exception; }
    private final Rpc rpc;
    private final CloudCatalog.Get get;
    CloudClient(Rpc rpc,CloudCatalog.Get get) { this.rpc=rpc; this.get=get; }
    List<CloudCatalog.Option> choices(CloudCatalog.Kind kind) throws Exception { return CloudCatalog.read(get,kind); }
    private In call(Method method,Out request) throws Exception { return new In(rpc.unary(method,request.toByteArray())); }
    private static Out cursor(Out request,int tag,String cursor) { return cursor.isEmpty()?request:request.text(tag,cursor); }
    static final class Page<T> {
        final List<T> rows=new ArrayList<>();
        final String next;
        Page(In page,String cursor) throws Failure {
            next=page.text(2);
            if(!next.isEmpty() && next.equals(cursor)) throw invalid();
        }
    }
    static final class Chat {
        final String id,name,preview,model;
        final boolean writable;
        final long updated;
        Chat(In row) throws Failure { this(row,""); }
        Chat(In row,String resolved) throws Failure {
            id=row.id(14); name=row.text(17); preview=row.text(21); model=resolved.isEmpty()?row.text(15):resolved;
            writable=row.number(3,1)==1; updated=row.number(32,0)*1000L;
        }
    }
    void rename(String id,String title) throws Exception {
        call(Method.SetThreadName,new Out().text(1,id).text(2,title));
    }
    String title(String id) throws Exception {
        Chat header=new Chat(call(Method.ReadThread,new Out().text(1,id)).message(1));
        if(!id.equals(header.id)) throw invalid();
        if(!header.name.trim().isEmpty()) return header.name;
        if(!header.preview.trim().isEmpty()) return header.preview;
        // Older clients may have persisted no metadata at all. Read only a small ascending page.
        In page=call(Method.ListItems,new Out().text(1,id).number(4,8).number(5,1));
        for(In row:page.message(1).rows(1)) {
            In user=row.message(2).optional(1); if(user==null) continue;
            String text=new Message(row.id(1),user,true).text.trim();
            if(!text.isEmpty()) return text;
        }
        return "";
    }
    Page<Chat> list(String cursor) throws Exception {
        // Descending updated_at, unarchived, explicitly include all originators.
        In page=call(Method.ListThreads,cursor(new Out(),1,cursor).number(2,30).number(3,2).number(4,2).number(5,0).message(6,new Out()));
        Page<Chat> result=new Page<>(page,cursor);
        for(In row:page.message(1).rows(1)) result.rows.add(new Chat(row));
        return result;
    }
    static final class Message {
        final String turn,id,clientId,text;
        final boolean user,hasOther,finalAnswer;
        boolean same(Message other) {
            return user==other.user && finalAnswer==other.finalAnswer && hasOther==other.hasOther && id.equals(other.id) && turn.equals(other.turn)
                && clientId.equals(other.clientId) && text.equals(other.text);
        }
        Message(String turn,In item,boolean user) throws Failure {
            this.turn=turn; this.user=user;
            id=item.text(user?3:2); clientId=user?item.text(1):"";
            In phase=user?null:item.optional(4);
            finalAnswer=phase!=null && phase.number(2,-1)>=0;
            if(user) {
                StringBuilder body=new StringBuilder(); boolean other=false;
                for(In part:item.message(2).rows(1)) {
                    In value=part.optional(1);
                    if(value==null) other=true; else body.append(value.text(1));
                }
                text=body.toString(); hasOther=other || text.isEmpty();
            } else { text=item.text(6); hasOther=item.optional(5)!=null || text.isEmpty(); }
        }
    }
    Page<Message> items(String thread,String cursor) throws Exception {
        In page=call(Method.ListItems,cursor(new Out().text(1,thread),3,cursor).number(4,50).number(5,2));
        Page<Message> result=new Page<>(page,cursor);
        for(In row:page.message(1).rows(1)) {
            In item=row.message(2),user=item.optional(1),agent=item.optional(3);
            if(user!=null && agent!=null) throw invalid();
            if(user!=null || agent!=null) result.rows.add(new Message(row.id(1),user!=null?user:agent,user!=null));
        }
        Collections.reverse(result.rows);
        return result;
    }
    static final class Turn {
        final String id;
        final boolean running,failed,interrupted;
        Turn(In row) throws Failure {
            id=row.id(4); long status=row.number(8,0);
            if(status<1 || status>4) throw invalid();
            running=status==4; failed=status==3; interrupted=status==2;
        }
    }
    Turn latest(String thread) throws Exception {
        In page=call(Method.ListTurns,new Out().text(1,thread).number(3,1).number(4,2));
        List<In> turns=page.message(1).rows(1);
        return turns.isEmpty()?null:new Turn(turns.get(0));
    }
    Chat prepare(CloudCatalog.Selection options) throws Exception {
        Out managed=new Out(),request=new Out();
        if(options.environment!=null) {
            managed.text(1,options.environment.id); request.number(29,1); // deferred_environment
        }
        if(options.model!=null) request.text(15,options.model.id);
        request.message(10,new Out().message(1,new Out().message(1,managed)))
            .text(24,"codex_cloud").message(28,new Out().text(1,"codex"));
        In reply=call(Method.Prewarm,request);
        return new Chat(reply.message(14),reply.text(7));
    }
    // wait=false: request admission, not a fully provisioned executor.
    void resume(String thread) throws Exception { call(Method.Resume,new Out().text(1,thread).number(2,0)); }
    /** Admission only. A duplicate's synthesized status is not authoritative. */
    String submit(String thread,String clientId,String text,boolean steer,CloudCatalog.Selection options) throws Exception {
        Out part=new Out().message(1,new Out().text(1,text));
        Out request=new Out().text(4,clientId).message(11,new Out().message(1,part)).text(23,thread).number(30,steer?1:3);
        if(!steer) {
            request.text(25,"user");
            if(options.model!=null) request.text(12,options.model.id);
            if(!options.effort.isEmpty()) request.text(9,options.effort);
        }
        In reply=call(Method.AddUserMessage,request);
        if(!clientId.equals(reply.id(3))) throw invalid();
        long outcome=reply.number(2,0);
        if(outcome==1 || outcome==2) return new Turn(reply.message(1)).id;
        if(outcome==3) { In turn=reply.optional(1); return turn==null?"":turn.id(4); }
        if(outcome==4) {
            In queued=reply.message(5); queued.id(1);
            if(clientId.equals(queued.id(3))) return "";
        }
        throw invalid();
    }
}
