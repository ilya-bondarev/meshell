package com.mesystem.shell;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;

/** Keep other media out of the microphone; ducking and permanent loss both interrupt voice. */
final class VoiceFocus {
    static final AudioAttributes SPEECH=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private final AudioManager manager;
    private AudioFocusRequest request;
    private int generation;
    VoiceFocus(Context c) { manager=c.getSystemService(AudioManager.class); }
    boolean take(Runnable lost) {
        release();
        try {
            int ticket=generation;
            AudioManager.OnAudioFocusChangeListener listener=change -> {
                if(change<0 && request!=null && generation==ticket) lost.run();
            };
            request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(SPEECH)
                .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(listener).build();
            if(manager.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return true;
        } catch(RuntimeException unavailable) { }
        request=null; return false;
    }
    void release() {
        AudioFocusRequest old=request; request=null; generation++;
        if(old!=null) try { manager.abandonAudioFocusRequest(old); } catch(RuntimeException ignored) { }
    }
}
