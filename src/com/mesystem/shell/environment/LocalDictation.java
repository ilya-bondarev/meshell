package com.mesystem.shell;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;
import services.voice.SpeechPack;
import services.voice.VoiceRules;

/** A single worker and short-lived native process. No recording file, recognition service or network. */
final class LocalDictation implements Runnable {
    private static final int RATE=16000, BYTES_MS=RATE*2/1000;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final DictationPacks packs;
    private final VoiceSession session;
    private final String choice;
    private final VoiceFocus focus;
    private volatile boolean stop,cancel;
    private volatile Process child;

    LocalDictation(DictationPacks packs,String choice,VoiceSession session,VoiceFocus focus) {
        this.packs=packs; this.choice=choice; this.session=session; this.focus=focus;
    }
    void stop(boolean discard) {
        if(discard) cancel=true;
        stop=true;
        Process p=child;
        // Process.destroyForcibly can close a pipe while the worker holds its I/O lock.
        if(discard && p!=null && p.isAlive()) new Thread(p::destroyForcibly,"dictation-cancel").start();
    }
    static Process launch(File engine,File model,File vad,String code) throws IOException {
        return new ProcessBuilder(engine.getPath(),model.getPath(),vad.getPath(),code).start();
    }
    @Override public void run() {
        SpeechPack pack=SpeechPack.find(choice);
        try {
            if(cancel) return;
            if(pack==null || !packs.ready(pack)) throw new IOException();
            child=launch(packs.engine,packs.file(pack),packs.file(SpeechPack.VAD),SpeechPack.code(choice));
            if(cancel) return;
            int bytes;
            try(OutputStream pipe=child.getOutputStream()) { bytes=capture(pipe); }
            if(cancel) return;
            main.post(() -> { focus.release(); session.finalizing(); });
            if(bytes<VoiceRules.MIN_MS*BYTES_MS) { main.post(() -> session.fail(R.string.voice_short)); return; }
            String text=transcript(child,words -> main.post(() -> session.decoding(words)));
            if(!cancel) main.post(() -> session.recognized(text));
        } catch(SecurityException e) { main.post(() -> session.fail(R.string.voice_permission)); }
        catch(Exception e) { if(!cancel) main.post(() -> session.fail(R.string.dictation_error)); }
        finally {
            Process p=child; child=null;
            if(p!=null && p.isAlive()) p.destroyForcibly();
        }
    }
    private int capture(OutputStream pipe) throws IOException {
        int mono=AudioFormat.CHANNEL_IN_MONO,pcm=AudioFormat.ENCODING_PCM_16BIT;
        int min=AudioRecord.getMinBufferSize(RATE,mono,pcm);
        if(min<=0) throw new IOException();
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,RATE,mono,pcm,Math.max(min,2*RATE*2));
        try {
            if(cancel) return 0;
            mic.startRecording();
            if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IOException();
            main.post(session::listening);
            byte[] buf=new byte[80*BYTES_MS]; int bytes=0,limit=VoiceRules.MAX_MS*BYTES_MS;
            while(!stop && bytes<limit) {
                int n=mic.read(buf,0,Math.min(buf.length,limit-bytes));
                if(n<=0 || (n&1)!=0) throw new IOException();
                if(cancel) break;
                pipe.write(buf,0,n); bytes+=n;
                int peak=0;
                for(int i=1;i<n;i+=2) peak=Math.max(peak,Math.abs((buf[i]<<8)|(buf[i-1]&255)));
                float level=(float)Math.sqrt(peak/32768f); main.post(() -> session.level(level));
            }
            return bytes;
        } finally { mic.release(); }
    }
    /** Only a complete, successful decode is eligible to become a draft. */
    static String transcript(Process p,java.util.function.Consumer<String> preview) throws Exception {
        StringBuilder text=new StringBuilder();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8))) {
            String line;
            while((line=reader.readLine())!=null) {
                JSONArray words=new JSONArray(line);
                for(int i=0;i<words.length();i++) {
                    JSONObject word=words.getJSONObject(i);
                    if(text.length()>0 && !word.optBoolean("join")) text.append(' ');
                    text.append(word.getString("text"));
                }
                preview.accept(text.toString());
            }
        }
        if(p.waitFor()!=0) throw new IOException();
        return text.toString();
    }
}
