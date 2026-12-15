package com.mesystem.shell;

import android.content.Context;
import android.media.MediaPlayer;
import android.text.format.DateUtils;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import org.json.JSONObject;

/** Same compact player for draft and sent notes. The entire page shares one decoder. */
final class VoiceClip extends LinearLayout {
    static final class Playback {
        private final Runnable before;
        Playback(Runnable before) { this.before=before; }
        private VoiceClip current;
        private MediaPlayer player;
        private VoiceFocus focus;
        private boolean prepared;
        void stop() {
            if(current==null) return;
            VoiceClip clip=current; current=null; prepared=false;
            clip.playing(false); clip.removeCallbacks(progress);
            MediaPlayer old=player; player=null;
            if(old!=null) old.release();
            focus.release(); focus=null;
        }
        void toggle(VoiceClip clip) {
            boolean same=clip==current; stop(); if(same) return;
            before.run(); current=clip; focus=new VoiceFocus(clip.getContext());
            try {
                if(!focus.take(this::stop)) { failed(); return; }
                MediaPlayer p=new MediaPlayer(); player=p;
                p.setAudioAttributes(VoiceFocus.SPEECH);
                p.setOnErrorListener((source,what,extra) -> { if(player==source) failed(); return true; });
                p.setOnCompletionListener(source -> {
                    if(source==player) { clip.seek.setProgress(0); stop(); }
                });
                p.setOnPreparedListener(source -> {
                    if(source!=player) return;
                    try {
                        prepared=true; clip.seek.setMax(source.getDuration());
                        if(clip.seek.getProgress()>0) source.seekTo(clip.seek.getProgress());
                        source.start(); clip.postDelayed(progress,250);
                    } catch(RuntimeException e) { failed(); }
                });
                p.setDataSource(Attachments.file(clip.item).getPath()); p.prepareAsync(); clip.playing(true);
            } catch(Exception e) { failed(); }
        }
        private final Runnable progress=new Runnable() {
            @Override public void run() {
                if(!prepared) return;
                try {
                    if(!current.dragging) current.seek.setProgress(player.getCurrentPosition());
                    current.postDelayed(this,250);
                } catch(RuntimeException e) { failed(); }
            }
        };
        private void failed() {
            AgentDialogs.toast(current.getContext(),Language.text(Attachments.voice(current.item)?R.string.voice_play_error:R.string.media_audio_error)); stop();
        }
    }
    private final Playback playback;
    private final IconView toggle;
    private final SeekBar seek;
    private final JSONObject item;
    private boolean dragging;
    VoiceClip(Context c,Playback playback,JSONObject item,Runnable remove) {
        super(c); this.playback=playback; this.item=item;
        setGravity(android.view.Gravity.CENTER_VERTICAL); setMinimumWidth(Ui.dp(c,196));
        toggle=new IconView(c,IconView.PLAY,null,v -> playback.toggle(this)); toggle.color(Ui.ACCENT);
        playing(false); addView(toggle,Ui.size(c,48,48));
        seek=new SeekBar(c); seek.setMax(item.optInt("ms")); seek.setContentDescription(Language.text(R.string.voice_seek));
        android.content.res.ColorStateList tint=android.content.res.ColorStateList.valueOf(Ui.ACCENT);
        seek.setProgressTintList(tint); seek.setThumbTintList(tint); seek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.wash(Ui.MUTED,80)));
        addView(seek,new LayoutParams(0,Ui.dp(c,48),1));
        TextView clock=Ui.bold(c,"",12,Ui.MUTED); Ui.pad(clock,0,0,6,0); addView(clock);
        clock.setText(DateUtils.formatElapsedTime((seek.getMax()+999L)/1000));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            long shown=-1;
            public void onProgressChanged(SeekBar bar,int value,boolean user) {
                if(user && !dragging) apply();
                long seconds=value==0?(bar.getMax()+999L)/1000:value/1000;
                if(shown!=seconds) { shown=seconds; clock.setText(DateUtils.formatElapsedTime(seconds)); }
            }
            public void onStartTrackingTouch(SeekBar bar) { dragging=true; }
            public void onStopTrackingTouch(SeekBar bar) { dragging=false; apply(); }
            private void apply() {
                if(playback.current!=VoiceClip.this || !playback.prepared) return;
                try { playback.player.seekTo(seek.getProgress()); } catch(RuntimeException e) { playback.failed(); }
            }
        });
        if(remove!=null) {
            IconView trash=new IconView(c,IconView.TRASH,Language.text(R.string.voice_remove),v -> { playback.stop(); remove.run(); });
            trash.color(Ui.DANGER); addView(trash,Ui.size(c,48,48));
        }
    }
    private void playing(boolean on) {
        toggle.icon(on?IconView.PAUSE:IconView.PLAY);
        toggle.setContentDescription(Language.text(on?R.string.voice_pause:Attachments.voice(item)?R.string.voice_play:R.string.media_listen));
    }
    @Override protected void onDetachedFromWindow() {
        if(playback.current==this) playback.stop(); super.onDetachedFromWindow();
    }
}
