package com.mesystem.shell;

import java.util.HashMap;
import java.util.UUID;
import static com.mesystem.shell.CloudClient.*;

/** Main-thread, in-memory Cloud workspace for one selected account. Never a local task/outbox. */
final class CloudSession {
    enum Access { WAITING, SIGN_IN, UNSUPPORTED, READY }
    interface Host { void execute(Request request); }
    private final Host host;
    private Runnable observer;
    private long generation=-1;
    private volatile Request current;
    private String cursor="",listCursor="";
    private int polls;
    private boolean checked,catchingUp;
    private final HashMap<String,Pending> receipts=new HashMap<>();
    // Resolve missing metadata only for rows actually bound by the list. One read at a time.
    private final java.util.LinkedHashSet<Chat> unnamed=new java.util.LinkedHashSet<>();
    private final HashMap<String,String> names=new HashMap<>();
    private Request resolving;
    String displayName(Chat row) {
        String resolved=names.get(row.id);
        if(resolved!=null && !resolved.isEmpty()) return resolved;
        return row.name.trim().isEmpty()?row.preview:row.name;
    }
    void resolve(Chat row) {
        if(observer==null || !browsing() || !chats.rows.contains(row) || !row.name.trim().isEmpty() || names.containsKey(row.id)) return;
        unnamed.add(row); nextName();
    }
    private void nextName() {
        if(resolving!=null || unnamed.isEmpty() || observer==null || !browsing()) return;
        Chat row=unnamed.iterator().next(); unnamed.remove(row);
        resolving=new Request("",null); resolving.lookup=row; host.execute(resolving);
    }
    private void cancelNames() {
        if(resolving!=null) resolving.cancelled=true;
        resolving=null; unnamed.clear();
    }
    Access access=Access.WAITING;
    Page<Chat> chats;
    Page<Message> items;
    Chat thread;
    Turn latest;
    boolean inChat;
    String draft="";
    int error;
    static final int POLL_MS=3500,UPDATING=-5;

    CloudSession(Host host) { this.host=host; }
    static final class Pending {
        final String id,text;
        // null: uncertain; empty: admitted without an assigned turn (e.g. queued).
        final String turn;
        final String steerTurn;
        Pending(String id,String text,String turn,String steerTurn) { this.id=id; this.text=text; this.turn=turn; this.steerTurn=steerTurn; }
    }
    Pending pending() { return thread==null?null:receipts.get(thread.id); }
    boolean unknown() { return pending()!=null && pending().turn==null; }
    boolean loading() { return current!=null; }
    boolean sending() { Request r=current; return r!=null && r.writes(); }
    String position() { return inChat?cursor:listCursor; }
    boolean older() { return !position().isEmpty(); }
    boolean running() { return catchingUp || latest!=null && latest.running; }
    private boolean browsing() { return !inChat && access==Access.READY && chats!=null; }
    boolean canCreate() { return browsing() && error==0; }
    boolean writable() { return access==Access.READY && inChat && (thread==null || thread.writable); }
    private boolean idle() {
        return observer!=null && access==Access.READY && !loading() && !older() && writable() && !running();
    }
    boolean steering() { return latest!=null && latest.running && !catchingUp; }
    boolean canSend() { return (idle() || steering() && observer!=null && !loading() && !older() && writable()) && pending()==null && (thread==null || items!=null && error==0); }
    boolean editable() { return writable() && !older() && !sending() && pending()==null; }
    boolean tooLong() { return draft.length()>ChatEngine.MESSAGE_LIMIT; }
    boolean sendable() { return canSend() && !tooLong() && !draft.trim().isEmpty(); }
    boolean canRetry() {
        return checked && unknown() && error==0 && (pending().steerTurn==null?idle():
            steering() && pending().steerTurn.equals(latest.id) && writable() && !older() && !loading() && observer!=null);
    }
    boolean canRelease() {
        Pending p=pending();
        return checked && p!=null && p.steerTurn!=null && idle() && error==0;
    }
    // A finished turn can no longer be steered. Keep the message as a draft, never submit it as a new turn.
    void release(Pending expected) {
        if(expected!=pending() || !canRelease()) return;
        receipts.remove(thread.id); draft=expected.text; changed();
    }
    boolean shouldPoll() {
        return observer!=null && access==Access.READY && inChat && !older() && !loading() && error==0 &&
            (running() || pending()!=null && !unknown() && polls<18);
    }
    void account(long epoch,Access next) {
        if(generation==epoch && access==next) return;
        cancelNames();
        if(current!=null) { current.cancelled=true; current=null; }
        // A cancelled sign-in leaves the selected account unchanged. Keep its draft
        // and admission identities, but hide them until the transition settles.
        if(generation!=epoch || next==Access.SIGN_IN || next==Access.UNSUPPORTED) {
            chats=null; listCursor=""; receipts.clear(); names.clear(); resetChat();
        }
        generation=epoch; access=next;
        if(observer!=null && next==Access.READY && (!inChat || thread!=null)) refresh(); else changed();
    }
    void attach(Runnable listener) {
        observer=listener;
        if(access==Access.READY && !loading() && (!inChat || thread!=null)) refresh();
        else changed();
    }
    void detach(Runnable listener) {
        if(observer!=listener) return;
        observer=null; cancelRead();
    }
    private void cancelRead() {
        cancelNames();
        if(current!=null && !sending()) { current.cancelled=true; current=null; }
    }
    private void changed() { if(observer!=null) observer.run(); }
    private void resetChat() {
        inChat=false; thread=null; items=null; latest=null; draft=""; cursor="";
        error=0; checked=false; catchingUp=false; polls=0;
    }
    void open(Chat selected) {
        if(observer==null || !browsing() || (selected==null?!canCreate():!chats.rows.contains(selected))) return;
        cancelRead(); resetChat(); inChat=true; thread=selected;
        if(unknown()) draft=pending().text;
        if(thread==null) changed(); else refresh();
    }
    boolean back() {
        if(!inChat || access!=Access.READY) return false;
        if(!sending()) { cancelRead(); resetChat(); refresh(); }
        return true;
    }
    String next() {
        Page<?> page=inChat?items:chats;
        return page==null?"":page.next;
    }
    void refresh() { polls=0; read(position()); }
    void newest() { polls=0; read(""); }
    void more() { if(!next().isEmpty()) read(next()); }
    void poll() { if(shouldPoll()) { polls++; read(""); } }
    private void read(String target) {
        if(observer==null || access!=Access.READY || loading() || inChat && thread==null) return;
        cancelNames(); start(new Request(target,null));
    }
    boolean canRename() { return thread!=null && idle() && items!=null && pending()==null && error==0; }
    void rename(Chat expected,String title) {
        if(thread!=expected || !canRename()) throw new IllegalStateException(Language.text(R.string.live_stale));
        Request request=new Request("",null);
        request.rename=ChatStore.checkedTitle(title); start(request);
    }
    void send() {
        if(!sendable()) return;
        start(new Request("",new Pending(UUID.randomUUID().toString(),draft,null,steering()?latest.id:null)));
    }
    /** Explicit confirmation applies only to this identity, after a successful latest-page check. */
    void retry(Pending expected) {
        if(canRetry() && expected==pending()) start(new Request("",expected));
    }
    private void start(Request request) {
        current=request; error=0; checked=false; changed(); host.execute(request);
    }
    /** Inputs captured on the main thread; the worker writes only this request's results. */
    final class Request {
        final long epoch=generation;
        final String target;
        final Pending input;
        final Chat selected=thread;
        volatile boolean cancelled;
        private Chat prepared,lookup;
        private String found="",rename;
        boolean writes() { return input!=null || rename!=null; }
        private Page<Chat> list;
        private Page<Message> page;
        private Turn turn;
        private boolean attempted;
        private String admitted;
        Request(String target,Pending input) { this.target=target; this.input=input; }
        void run(CloudClient client) throws Exception {
            if(cancelled) return;
            if(rename!=null) { client.rename(selected.id,rename); return; }
            if(lookup!=null) { found=ChatStore.shortText(client.title(lookup.id),80); return; }
            if(input!=null) {
                if(selected==null) prepared=client.prepare();
                else if(input.steerTurn==null) client.resume(selected.id);
                else {
                    Turn live=client.latest(selected.id);
                    if(live==null || !live.running || !input.steerTurn.equals(live.id)) throw new CloudWire.Failure(9);
                }
                Chat destination=selected==null?prepared:selected;
                if(!destination.writable) throw new CloudWire.Failure(7);
                if(cancelled) return;
                attempted=true;
                admitted=client.submit(destination.id,input.id,input.text,input.steerTurn!=null);
            } else if(selected==null) list=client.list(target);
            else {
                // Read status first so a final status cannot stop polling with a pre-final page.
                if(target.isEmpty()) turn=client.latest(selected.id);
                page=client.items(selected.id,target);
            }
        }
        void finish(int code) {
            if(cancelled || epoch!=generation) return;
            if(lookup!=null) {
                if(resolving!=this) return;
                resolving=null; names.put(lookup.id,found); unnamed.remove(lookup);
                changed(); nextName(); return;
            }
            if(current!=this) return;
            current=null; error=code;
            if(rename!=null) {
                if(code==0) names.put(selected.id,rename);
            } else if(input!=null) {
                if(prepared!=null) { thread=prepared; listCursor=""; }
                if(attempted) {
                    receipts.put(thread.id,new Pending(input.id,input.text,admitted,input.steerTurn));
                    if(admitted!=null) {
                        draft="";
                        if(observer!=null) { newest(); return; }
                    }
                }
            } else if(code==0) {
                if(selected==null) {
                    chats=list; listCursor=target;
                    // Allow retry on refresh, but never spin a failed name lookup on rebind.
                    for(Chat row:list.rows) if("".equals(names.get(row.id)) || !row.name.isEmpty()) names.remove(row.id);
                }
                else {
                    if(displayName(selected).isEmpty()) for(Message m:page.rows) if(m.user && !m.text.trim().isEmpty()) {
                        names.put(selected.id,ChatStore.shortText(m.text,80)); break;
                    }
                    if(!target.equals(cursor) || !sameHistory(page)) items=page;
                    cursor=target;
                    if(cursor.isEmpty()) { latest=turn; catchingUp=false; }
                    reconcile();
                }
            }
            changed();
        }
    }
    // Keep rendered rows (including expanded text and selection) on an unchanged poll.
    private boolean sameHistory(Page<Message> page) {
        if(items==null || !items.next.equals(page.next) || items.rows.size()!=page.rows.size()) return false;
        for(int i=0;i<page.rows.size();i++) {
            Message a=items.rows.get(i),b=page.rows.get(i);
            if(a.user!=b.user || a.hasOther!=b.hasOther || !a.turn.equals(b.turn) || !a.id.equals(b.id) ||
                !a.clientId.equals(b.clientId) || !a.text.equals(b.text)) return false;
        }
        return true;
    }
    private void reconcile() {
        Pending receipt=pending(); if(receipt==null) return;
        checked=cursor.isEmpty();
        boolean seen=receipt.steerTurn==null && latest!=null && latest.id.equals(receipt.turn);
        for(Message message:items.rows) if(message.user && receipt.id.equals(message.clientId)) {
            // An echo can appear between ListTurns and ListItems. Recheck status once.
            catchingUp=checked && (latest==null || !latest.id.equals(message.turn));
            seen=true; break;
        }
        if(seen) { receipts.remove(thread.id); draft=""; }
    }
}
