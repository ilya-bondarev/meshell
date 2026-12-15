package com.mesystem.shell;

import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import services.voice.VoiceRules;

/** One foreground interaction on the main thread. Only a final result can cross into chat. */
final class VoiceSession {
    enum Mode { NOTE, DICTATE, LOCAL, CALL }
    private enum Delivery { HELD, LOCKED, DRAFT, SEND }
    enum Phase { STARTING, ARMING, RECORDING, LISTENING, FINISHING, REVIEW, EDITING, WAITING, SPEAKING, PAUSED, OFF }
    interface Audio {
        void prepare();
        void record();
        void listen();
        void finish();
        void speak(String text);
        void silence();
        void close();
    }
    interface Host {
        boolean current();
        void render();
        void level(float value);
        AgentTask submit(AgentTask expected,String text);
        void ended(String draft,JSONObject clip,boolean send,int notice);
    }
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Host host;
    final Mode mode;
    final boolean auto;
    private Audio audio;
    private AgentTask target;
    private Delivery delivery;
    boolean muted;
    String caption="";
    Phase phase=Phase.STARTING;

    VoiceSession(Host host,Mode mode,boolean held,boolean auto) {
        this.host=host; this.mode=mode; this.auto=mode==Mode.CALL && auto;
        delivery=mode==Mode.CALL?Delivery.DRAFT:held?Delivery.HELD:Delivery.LOCKED;
    }
    boolean dictating() { return mode==Mode.DICTATE || mode==Mode.LOCAL; }
    boolean held() { return delivery==Delivery.HELD; }
    boolean locked() { return delivery==Delivery.LOCKED; }
    void start(Audio io,AgentTask running) {
        audio=io; target=running;
        move(Phase.STARTING); timeout(VoiceRules.RESPONSE_MS);
        if(mode==Mode.CALL) audio.prepare();
        else if(mode==Mode.NOTE) audio.record();
        else listen();
    }
    private void move(Phase next) {
        main.removeCallbacksAndMessages(null); phase=next; host.render();
    }
    private void timeout(int ms) { main.postDelayed(() -> fail(R.string.voice_timeout),ms); }
    void prepared() {
        if(phase!=Phase.STARTING) return;
        if(mode==Mode.NOTE) { move(Phase.RECORDING); timeout(VoiceRules.MAX_MS+VoiceRules.RESPONSE_MS); }
        else if(target!=null) move(Phase.WAITING);
        else listen();
    }
    private void listen() {
        caption=""; muted=false;
        move(Phase.ARMING); timeout(VoiceRules.RESPONSE_MS); audio.listen();
    }
    void listening() {
        if(phase!=Phase.ARMING) return;
        move(Phase.LISTENING);
        main.postDelayed(this::finishInput,mode==Mode.LOCAL?VoiceRules.MAX_MS:VoiceRules.RECOGNITION_MS);
    }
    void level(float value) {
        if(phase==Phase.LISTENING || phase==Phase.RECORDING) host.level(value);
    }
    void partial(String words) {
        if(phase==Phase.ARMING) listening();
        if(phase==Phase.LISTENING && !words.isEmpty() && !caption.equals(words)) { caption=words; host.render(); }
    }
    void finalizing() {
        if(phase!=Phase.ARMING && phase!=Phase.LISTENING && phase!=Phase.RECORDING) return;
        if(mode==Mode.LOCAL) delivery=Delivery.DRAFT;
        move(Phase.FINISHING); timeout(mode==Mode.LOCAL?VoiceRules.DECODE_MS:VoiceRules.RESPONSE_MS);
    }
    void decoding(String text) {
        if(phase==Phase.FINISHING && mode==Mode.LOCAL) { caption=text; host.render(); }
    }
    private void finishInput() {
        if(phase!=Phase.RECORDING && phase!=Phase.LISTENING) return;
        finalizing(); audio.finish();
    }
    void recorded(JSONObject item) {
        if(phase==Phase.RECORDING || phase==Phase.FINISHING) end("",item,delivery==Delivery.SEND,0);
        else Attachments.remove(item);
    }
    void recognized(String words) {
        if(phase!=Phase.ARMING && phase!=Phase.LISTENING && phase!=Phase.FINISHING) return;
        caption=words.trim();
        if(caption.isEmpty()) { quiet(); return; }
        if(dictating() && !held() && !locked()) { end(caption,null,false,0); return; }
        move(Phase.REVIEW);
        if(auto) main.postDelayed(this::submit,VoiceRules.UNDO_MS);
    }
    void quiet() {
        if(phase!=Phase.ARMING && phase!=Phase.LISTENING && phase!=Phase.FINISHING) return;
        if(mode!=Mode.CALL) { fail(R.string.voice_silence); return; }
        // Do not keep restarting a service that hears nothing.
        caption=Language.text(R.string.voice_silence); muted=true;
        move(target==null?Phase.PAUSED:Phase.WAITING);
    }
    /** A lock only changes who can finish input. Never restart the recorder or its timeout. */
    void lock() {
        if(!held() || phase==Phase.OFF) return;
        delivery=Delivery.LOCKED; host.render();
    }
    void release() { if(held()) finishNote(Delivery.SEND); }
    void preview() { if(locked()) finishNote(Delivery.DRAFT); }
    private void finishNote(Delivery choice) {
        if(phase==Phase.OFF) return;
        if(phase==Phase.STARTING || phase==Phase.ARMING) {
            if(held()) fail(R.string.voice_short);
            return;
        }
        delivery=dictating()?Delivery.DRAFT:choice;
        // Android can deliver the final transcript before, during or after the gesture.
        if(phase==Phase.REVIEW) end(caption,null,false,0);
        else if(phase==Phase.FINISHING) host.render();
        else finishInput();
    }
    void action() {
        if(locked()) { finishNote(Delivery.SEND); return; }
        if(mode!=Mode.CALL) return;
        switch(phase) {
            case LISTENING: finishInput(); break;
            case REVIEW: submit(); break;
            case SPEAKING: audio.silence(); listen(); break;
            case PAUSED: case WAITING: listen(); break;
            default: break;
        }
    }
    void edit() {
        if(phase!=Phase.REVIEW) return;
        if(mode==Mode.CALL) move(Phase.EDITING);
        else preview();
    }
    void correct(String text) {
        if(phase!=Phase.EDITING || text.trim().isEmpty()) return;
        caption=text.trim(); submit();
    }
    void mute() {
        if(mode!=Mode.CALL || phase==Phase.OFF || phase==Phase.STARTING) return;
        muted=!muted;
        if(phase==Phase.WAITING || phase==Phase.SPEAKING) { host.render(); return; }
        if(!muted) { listen(); return; }
        audio.silence(); caption=""; move(target==null?Phase.PAUSED:Phase.WAITING);
    }
    private void submit() {
        if((phase!=Phase.REVIEW && phase!=Phase.EDITING) || mode!=Mode.CALL || !host.current()) { cancel(); return; }
        target=host.submit(target,caption);
        if(target==null) { end(caption,null,false,R.string.voice_not_sent); return; }
        caption=""; move(Phase.WAITING);
    }
    /** Called by the existing chat observer, never by a poll or an independent inference. */
    void update(AgentTask live,ChatStore.Message last) {
        if(phase==Phase.OFF || mode!=Mode.CALL) return;
        if(live!=null && live.question!=null) { fail(R.string.voice_decision); return; }
        if(live==target || phase==Phase.STARTING) return;
        if(target==null || live!=null || last==null || last.id!=target.answer.id || last.attempt!=target.answer.attempt) {
            fail(R.string.voice_changed); return;
        }
        if(phase!=Phase.WAITING) return; // admission will reject a correction if its target has settled
        // The task may have settled between the UI snapshot and the live registry lookup.
        if("streaming".equals(last.state)) return;
        int from=target.sampleStart;
        target=null;
        if(!"complete".equals(last.state)) { fail(R.string.voice_interrupted); return; }
        caption=VoiceRules.spoken(last.text,from,Language.text(R.string.voice_more));
        move(Phase.SPEAKING); timeout(300_000); audio.speak(caption);
    }
    void spoken() {
        if(phase!=Phase.SPEAKING) return;
        caption="";
        if(muted) move(Phase.PAUSED);
        else { move(Phase.STARTING); main.postDelayed(this::listen,350); }
    }
    void cancel() { fail(0); }
    void fail(int message) { end("",null,false,message); }
    private void end(String draft,JSONObject clip,boolean send,int notice) {
        if(phase==Phase.OFF) return;
        phase=Phase.OFF; main.removeCallbacksAndMessages(null); target=null;
        audio.close(); caption="";
        host.ended(draft,clip,send,notice);
    }
}
