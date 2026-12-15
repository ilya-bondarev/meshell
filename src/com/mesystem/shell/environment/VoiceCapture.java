package com.mesystem.shell;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.File;
import org.json.JSONObject;
import services.voice.VoiceRules;

/** A single short-lived worker owns prepare, sampling and stop. Never buffer a PCM copy. */
final class VoiceCapture implements Runnable {
    private static final java.util.concurrent.atomic.AtomicBoolean busy=new java.util.concurrent.atomic.AtomicBoolean();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final File stage;
    private final VoiceSession session;
    private volatile boolean finish,cancel;
    private static File staging(Context app) { return new File(app.getCacheDir(),"voice-pending.m4a"); }
    static void cleanup(Context app) {
        if(!busy.compareAndSet(false,true)) return;
        try { staging(app).delete(); } catch(RuntimeException ignored) { } finally { busy.set(false); }
    }
    VoiceCapture(Context app,VoiceSession session) {
        this.session=session; stage=staging(app);
    }
    synchronized void stop(boolean discard) { cancel|=discard; finish=true; notifyAll(); }
    @Override public void run() {
        if(!busy.compareAndSet(false,true)) { main.post(() -> session.fail(R.string.voice_busy)); return; }
        try {
            if(cancel) return;
            long ms=capture();
            if(cancel) return;
            if(ms<VoiceRules.MIN_MS) { main.post(() -> session.fail(R.string.voice_short)); return; }
            JSONObject item=Attachments.saveVoice(stage,ms);
            main.post(() -> session.recorded(item));
        } catch(Exception failure) { main.post(() -> session.fail(R.string.voice_capture_error)); }
        finally { stage.delete(); busy.set(false); }
    }
    @SuppressWarnings("deprecation")
    private long capture() throws Exception {
        MediaRecorder recorder=new MediaRecorder();
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioChannels(1); recorder.setAudioSamplingRate(16000);
            recorder.setAudioEncodingBitRate(VoiceRules.BIT_RATE);
            recorder.setMaxFileSize(VoiceRules.MAX_BYTES); recorder.setMaxDuration(VoiceRules.MAX_MS+1000);
            recorder.setOutputFile(stage.getPath()); recorder.prepare();
            if(cancel) return 0;
            recorder.start(); long start=SystemClock.elapsedRealtime(); main.post(session::prepared);
            long ms;
            while(!finish && (ms=SystemClock.elapsedRealtime()-start)<VoiceRules.MAX_MS) {
                float level=(float)Math.sqrt(recorder.getMaxAmplitude()/32768f);
                main.post(() -> session.level(level));
                synchronized(this) { if(!finish) wait(Math.min(80,VoiceRules.MAX_MS-ms)); }
            }
            ms=SystemClock.elapsedRealtime()-start;
            if(cancel || ms<VoiceRules.MIN_MS) return 0;
            recorder.stop(); return ms;
        } finally { recorder.release(); }
    }
}
