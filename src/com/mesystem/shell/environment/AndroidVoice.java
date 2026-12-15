package com.mesystem.shell;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.ArrayList;
import java.util.Locale;
import services.voice.VoiceRules;

/** Per-session platform adapters. A late callback never owns the next utterance or recognition. */
final class AndroidVoice implements VoiceSession.Audio {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Context app;
    private final VoiceSession session;
    private final VoiceFocus focus;
    private final Locale locale;
    private SpeechRecognizer recognizer;
    private VoiceCapture recorder;
    private LocalDictation local;
    private TextToSpeech speaker;
    private int sequence;
    private String speaking;

    AndroidVoice(Context c,VoiceSession session) {
        app=c.getApplicationContext(); this.session=session; focus=new VoiceFocus(app);
        locale="ru".equals(Language.locale().getLanguage())?Locale.forLanguageTag("ru-RU"):Locale.US;
    }
    private boolean focus() {
        if(focus.take(() -> session.fail(R.string.voice_focus_lost))) return true;
        session.fail(R.string.voice_busy); return false;
    }
    @Override public void record() {
        if(!focus()) return;
        recorder=new VoiceCapture(app,session); new Thread(recorder,"voice-note").start();
    }
    @Override public void prepare() {
        try { speaker=new TextToSpeech(app,status -> main.post(() -> ready(status))); }
        catch(RuntimeException e) { session.fail(R.string.voice_no_tts); }
    }
    private void ready(int status) {
        if(speaker==null) return;
        try {
            if(status!=TextToSpeech.SUCCESS || speaker.setLanguage(locale)<0) { session.fail(R.string.voice_no_tts); return; }
            speaker.setAudioAttributes(VoiceFocus.SPEECH);
            speaker.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                public void onStart(String id) { }
                public void onDone(String id) { result(id,true); }
                public void onError(String id) { result(id,false); }
                @Override public void onStop(String id,boolean interrupted) { result(id,false); }
                private void result(String id,boolean ok) {
                    main.post(() -> {
                        if(id==null || !id.equals(speaking)) return;
                        speaking=null; focus.release();
                        if(ok) session.spoken(); else session.fail(R.string.voice_no_tts);
                    });
                }
            });
            session.prepared();
        } catch(RuntimeException e) { session.fail(R.string.voice_no_tts); }
    }
    @Override public void speak(String text) {
        if(!focus()) return;
        speaking="reply-"+(++sequence);
        try { if(speaker.speak(text,TextToSpeech.QUEUE_FLUSH,null,speaking)==TextToSpeech.SUCCESS) return; }
        catch(RuntimeException e) { }
        session.fail(R.string.voice_no_tts);
    }
    @Override public void listen() {
        if(session.mode==VoiceSession.Mode.LOCAL) {
            if(!focus()) return;
            DictationPacks packs=new DictationPacks(app);
            local=new LocalDictation(packs,packs.selected(),session,focus);
            new Thread(local,"voice-dictation").start(); return;
        }
        try {
            if(!SpeechRecognizer.isRecognitionAvailable(app)) { session.fail(R.string.voice_no_recognizer); return; }
            // The recognition service owns its microphone and prompt audio focus.
            SpeechRecognizer source=SpeechRecognizer.createSpeechRecognizer(app); recognizer=source;
            source.setRecognitionListener(new RecognitionListener() {
                private String best(Bundle results) {
                    ArrayList<String> values=results==null?null:results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    return values==null || values.isEmpty() || values.get(0)==null?"":values.get(0).trim();
                }
                public void onReadyForSpeech(Bundle params) { if(recognizer==source) session.listening(); }
                public void onBeginningOfSpeech() { if(recognizer==source) session.listening(); }
                public void onBufferReceived(byte[] buffer) { }
                public void onEvent(int type,Bundle params) { }
                public void onRmsChanged(float rms) { if(recognizer==source) session.level(VoiceRules.level(rms)); }
                public void onEndOfSpeech() { if(recognizer==source) session.finalizing(); }
                public void onPartialResults(Bundle part) { if(recognizer==source) session.partial(best(part)); }
                public void onResults(Bundle finalResult) {
                    if(recognizer!=source) return;
                    silence(); session.recognized(best(finalResult));
                }
                public void onError(int error) {
                    if(recognizer!=source) return;
                    silence();
                    switch(error) {
                        case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: case SpeechRecognizer.ERROR_NO_MATCH: session.quiet(); break;
                        case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: session.fail(R.string.voice_permission); break;
                        case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED: case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                            session.fail(R.string.voice_no_recognizer); break;
                        case SpeechRecognizer.ERROR_AUDIO: case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: session.fail(R.string.voice_busy); break;
                        default: session.fail(R.string.voice_recognition_error);
                    }
                }
            });
            source.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,locale.toLanguageTag())
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1));
        } catch(RuntimeException e) { session.fail(R.string.voice_no_recognizer); }
    }
    @Override public void finish() {
        if(local!=null) local.stop(false);
        if(recorder!=null) recorder.stop(false);
        if(recognizer!=null) try { recognizer.stopListening(); } catch(RuntimeException e) { session.fail(R.string.voice_recognition_error); }
    }
    @Override public void silence() {
        SpeechRecognizer old=recognizer; recognizer=null; speaking=null;
        if(old!=null) try { old.cancel(); } catch(RuntimeException ignored) { }
        if(old!=null) try { old.destroy(); } catch(RuntimeException ignored) { }
        if(local!=null) { local.stop(true); local=null; }
        if(recorder!=null) { recorder.stop(true); recorder=null; }
        if(speaker!=null) try { speaker.stop(); } catch(RuntimeException ignored) { }
        focus.release();
    }
    @Override public void close() {
        silence();
        if(speaker!=null) try { speaker.shutdown(); } catch(RuntimeException ignored) { }
        speaker=null;
    }
}
