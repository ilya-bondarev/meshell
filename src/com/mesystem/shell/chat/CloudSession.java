package com.mesystem.shell;

import java.util.HashMap;
import java.util.UUID;
import java.util.List;
import java.util.EnumMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import static com.mesystem.shell.CloudCatalog.*;
import static com.mesystem.shell.CloudClient.*;

/** Main-thread, in-memory Cloud workspace for one selected account. Never a local task/outbox. */
final class CloudSession {
    enum Access { WAITING, SIGN_IN, UNSUPPORTED, READY }
    interface Host { void execute(Request request); }
    private final Host host;
    private final Executor main;
    private Runnable observer;
    private long generation=-1;
    private volatile Request current;
    private String cursor="",listCursor="";
    private int polls;
    private boolean preview;
    private final java.util.LinkedHashMap<String,Page<Message>> recent=new java.util.LinkedHashMap<>(8,.75f,true);
    private void remember() {
        if(thread==null || items==null || !cursor.isEmpty() || preview) return;
        recent.put(thread.id,items);
        int chars=0;
        for(Page<Message> list:recent.values()) for(Message m:list.rows) chars+=m.text.length();
        while(recent.size()>6 || chars>750000) {
            for(Message m:recent.remove(recent.keySet().iterator().next()).rows) chars-=m.text.length();
        }
    }
    // An in-progress poll need not make the send button flash or drop a tap.
    boolean backgroundRead() { return current!=null && current.quiet; }
    private boolean occupied() { return loading() && !backgroundRead(); }
    boolean preview() { return preview; }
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
        if(observer==null || !browsing() || !chats.rows.contains(row) || !row.name.trim().isEmpty() || !row.preview.trim().isEmpty() || names.containsKey(row.id)) return;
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
    static final int POLL_MS=1900,UPDATING=-5;

    CloudSession(Host host,Executor main) { this.host=host; this.main=main; }
    // Catalog reads are optional. They never take the history or submission slot.
    private final EnumMap<Kind,List<Option>> catalogs=new EnumMap<>(Kind.class);
    private Request picker;
    private Selection selection=new Selection(null,"",BASE);
    int pickerError;
    boolean notSent;
    Selection selection() { return selection; }
    List<Option> choices(Kind kind) { return catalogs.get(kind); }
    boolean picking() { return picker!=null; }
    boolean configurable() { return observer!=null && editable() && !running(); }
    boolean configurable(Kind kind) { return configurable() && (kind==Kind.MODELS || thread==null); }
    void cancelPicker() {
        if(picker!=null) { picker.cancelled=true; picker=null; }
        pickerError=0;
    }
    void loadChoices(Kind kind,boolean refresh) {
        if(!configurable(kind)) return;
        cancelPicker();
        if(refresh || !catalogs.containsKey(kind)) {
            picker=new Request("",null); picker.kind=kind; host.execute(picker);
        }
    }
    void select(Kind kind,Option option,String effort) {
        if(!configurable(kind)) return;
        if(option!=null && !(kind==Kind.ENVIRONMENTS && option==BASE) &&
            (choices(kind)==null || !choices(kind).contains(option))) return;
        if(kind==Kind.MODELS) {
            if(!effort.isEmpty() && (option==null || !option.efforts.contains(effort))) return;
            selection=new Selection(option,effort,selection.environment);
        } else selection=new Selection(selection.model,selection.effort,option);
        cancelPicker(); changed();
    }
    boolean submitting() { return current!=null && current.input!=null; }
    boolean preparing() { return submitting() && !current.attempted; }
    // Cancellation and crossing the AddUserMessage boundary are mutually exclusive.
    // Once crossed, stopping the wait does NOT undo admission: require a history check.
    void stopWaiting() {
        if(submitting()) current.stop(false);
    }
    static final class Pending {
        final String id,text;
        // null: uncertain; empty: admitted without an assigned turn (e.g. queued).
        final String turn;
        final String steerTurn;
        final Selection options;
        Pending(String id,String text,String turn,String steerTurn,Selection options) {
            this.id=id; this.text=text; this.turn=turn; this.steerTurn=steerTurn; this.options=options;
        }
    }
    Pending pending() { return thread==null?null:receipts.get(thread.id); }
    boolean unknown() { return pending()!=null && pending().turn==null; }
    boolean loading() { return current!=null; }
    boolean sending() { Request r=current; return r!=null && r.writes(); }
    String position() { return inChat?cursor:listCursor; }
    boolean older() { return !position().isEmpty(); }
    boolean running() { return catchingUp || latest!=null && latest.running; }
    private boolean browsing() { return !inChat && access==Access.READY && chats!=null; }
    boolean canCreate() { return observer!=null && !inChat && access==Access.READY; }
    boolean writable() { return access==Access.READY && inChat && (thread==null || thread.writable); }
    private boolean idle() {
        return observer!=null && access==Access.READY && !loading() && !older() && writable() && !running();
    }
    boolean steering() { return latest!=null && latest.running && !catchingUp; }
    boolean canSend() { return !preview && (idle() || steering() && observer!=null && !occupied() && !older() && writable()) && pending()==null && (thread==null || items!=null && error==0); }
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
        return observer!=null && access==Access.READY && inChat && !older() && !loading() && error==0 && !unknown() &&
            (running() || pending()!=null && polls<18);
    }
    void account(long epoch,Access next) {
        if(generation==epoch && access==next) return;
        cancelNames(); cancelPicker();
        if(current!=null) { current.cancelled=true; current=null; }
        // A cancelled sign-in leaves the selected account unchanged. Keep its draft
        // and admission identities, but hide them until the transition settles.
        if(generation!=epoch || next==Access.SIGN_IN || next==Access.UNSUPPORTED) {
            chats=null; recent.clear(); listCursor=""; receipts.clear(); names.clear(); catalogs.clear(); resetChat();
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
        observer=null; cancelRead(); cancelPicker();
    }
    private void cancelRead() {
        cancelNames();
        if(current!=null && !sending()) { current.cancelled=true; current=null; }
    }
    private void changed() { if(observer!=null) observer.run(); }
    private void resetChat() {
        inChat=false; preview=false; thread=null; items=null; latest=null; draft=""; cursor="";
        error=0; checked=false; catchingUp=false; polls=0; notSent=false;
        cancelPicker(); selection=new Selection(null,"",BASE);
    }
    void open(Chat selected) {
        if(observer==null || inChat) return;
        if(selected==null?!canCreate():!browsing() || !chats.rows.contains(selected)) return;
        cancelRead(); resetChat(); inChat=true; thread=selected;
        if(selected!=null) selection=new Selection(null,"",null);
        if(unknown()) { draft=pending().text; selection=pending().options; }
        if(thread==null) changed();
        else { items=recent.get(thread.id); preview=items!=null; refresh(); }
    }
    boolean back() {
        if(!inChat || access!=Access.READY) return false;
        if(submitting()) stopWaiting();
        else if(!sending()) { remember(); cancelRead(); resetChat(); refresh(); }
        return true;
    }
    String next() {
        Page<?> page=inChat?items:chats;
        return page==null?"":page.next;
    }
    void refresh() { polls=0; read(position()); }
    void newest() { polls=0; read(""); }
    void more() { if(!next().isEmpty()) read(next()); }
    void poll() {
        if(!shouldPoll()) return;
        polls++; Request poll=new Request("",null); poll.quiet=true; start(poll);
    }
    private void read(String target) {
        if(observer==null || access!=Access.READY || loading() || inChat && thread==null) return;
        cancelNames(); start(new Request(target,null));
    }
    boolean canRename() { return !preview && thread!=null && idle() && items!=null && pending()==null && error==0; }
    void rename(Chat expected,String title) {
        if(thread!=expected || !canRename()) throw new IllegalStateException(Language.text(R.string.live_stale));
        Request request=new Request("",null);
        request.rename=ChatStore.checkedTitle(title); start(request);
    }
    void send() {
        if(!sendable()) return;
        if(backgroundRead()) cancelRead();
        start(new Request("",new Pending(UUID.randomUUID().toString(),draft,null,steering()?latest.id:null,selection)));
    }
    /** Explicit confirmation applies only to this identity, after a successful latest-page check. */
    void retry(Pending expected) {
        if(canRetry() && expected==pending()) start(new Request("",expected));
    }
    private void start(Request request) {
        if(request.writes()) cancelPicker();
        current=request; error=0; notSent=false;
        if(!request.quiet) { checked=false; changed(); }
        host.execute(request);
    }
    /** Inputs captured on the main thread; the worker writes only this request's results. */
    final class Request {
        final long epoch=generation;
        final String target;
        final Pending input;
        final Chat selected=thread;
        volatile boolean cancelled;
        private boolean quiet;
        private Chat prepared,lookup;
        private String found="",rename;
        boolean writes() { return input!=null || rename!=null; }
        private Page<Chat> list;
        private Page<Message> page;
        private Turn turn;
        private volatile boolean attempted;
        // A request can wait for a credential refresh or other metadata before its RPC starts.
        // Never let that queue submit an expired draft later, or drop an in-flight receipt.
        void expirePreparation() { stop(true); }
        private void stop(boolean timeout) {
            if(current!=this || input==null) return;
            synchronized(this) {
                if(timeout && attempted) return;
                cancelled=true;
            }
            current=null;
            if(attempted) record(null);
            else notSent=true;
            if(timeout) error=4;
            changed();
        }
        private Kind kind;
        private List<Option> options;
        private String admitted;
        private final boolean cold;
        Request(String target,Pending input) {
            this.target=target; this.input=input;
            cold=selected!=null && target.isEmpty() && items==null && pending()==null && input==null;
        }
        // On first open, fetch a readable page and turn status concurrently over HTTP/2.
        // Polls and receipt checks remain ordered. Never authorize a write from a preview.
        private void firstPage(CloudClient client,ExecutorService workers) throws Exception {
            Future<Turn> status=workers.submit(() -> client.latest(selected.id));
            try {
                Page<Message> first=client.items(selected.id,"");
                if(!status.isDone()) main.execute(() -> {
                    if(!cancelled && current==this && epoch==generation && observer!=null) {
                        items=first; preview=true; changed();
                    }
                });
                turn=status.get(); page=first;
                if(turn==null || turn.running || cancelled) return;
                for(Message m:first.rows) if(m.turn.equals(turn.id) && m.finalAnswer) return;
                // A terminal status may have raced the final item. Only this case needs another read.
                page=client.items(selected.id,"");
            } catch(ExecutionException failure) {
                if(failure.getCause() instanceof Exception) throw (Exception)failure.getCause();
                throw failure;
            } finally { if(!status.isDone()) status.cancel(true); }
        }
        void run(CloudClient client,ExecutorService workers) throws Exception {
            if(cancelled) return;
            if(kind!=null) { options=client.choices(kind); return; }
            if(rename!=null) { client.rename(selected.id,rename); return; }
            if(lookup!=null) { found=ChatStore.shortText(client.title(lookup.id),80); return; }
            if(input!=null) {
                if(selected==null) prepared=client.prepare(input.options);
                else if(input.steerTurn==null) client.resume(selected.id);
                else {
                    Turn live=client.latest(selected.id);
                    if(live==null || !live.running || !input.steerTurn.equals(live.id)) throw new CloudWire.Failure(9);
                }
                Chat destination=selected==null?prepared:selected;
                if(!destination.writable) throw new CloudWire.Failure(7);
                synchronized(this) {
                    if(cancelled) return;
                    attempted=true;
                }
                main.execute(() -> { if(current==this) changed(); });
                admitted=client.submit(destination.id,input.id,input.text,input.steerTurn!=null,input.options);
            } else if(selected==null) list=client.list(target);
            else if(cold) firstPage(client,workers);
            else {
                // Read status first so a final status cannot stop polling with a pre-final page.
                if(target.isEmpty()) turn=client.latest(selected.id);
                page=client.items(selected.id,target);
            }
        }
        private void record(String turnId) {
            if(prepared!=null) { thread=prepared; listCursor=""; }
            receipts.put(thread.id,new Pending(input.id,input.text,turnId,input.steerTurn,input.options));
        }
        void finish(int code) {
            if(cancelled || epoch!=generation) return;
            if(kind!=null) {
                if(picker!=this) return;
                picker=null; pickerError=code;
                if(code==0) catalogs.put(kind,options);
                changed(); return;
            }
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
                if(!attempted) notSent=true;
                else {
                    record(admitted);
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
                    reuseRows(page);
                    if(!target.equals(cursor) || !sameHistory(page)) items=page;
                    preview=false;
                    cursor=target;
                    if(cursor.isEmpty()) { latest=turn; catchingUp=false; }
                    reconcile();
                }
            }
            changed();
        }
    }
    private void reuseRows(Page<Message> page) {
        if(items==null) return;
        for(int i=0;i<page.rows.size();i++) {
            Message next=page.rows.get(i);
            for(Message old:items.rows) if(old.same(next)) { page.rows.set(i,old); break; }
        }
    }
    // Keep rendered rows (including expanded text and selection) on an unchanged poll.
    private boolean sameHistory(Page<Message> page) {
        if(items==null || !items.next.equals(page.next) || items.rows.size()!=page.rows.size()) return false;
        for(int i=0;i<page.rows.size();i++) {
            Message a=items.rows.get(i),b=page.rows.get(i);
            if(a!=b) return false;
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
