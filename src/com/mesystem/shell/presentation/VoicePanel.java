package com.mesystem.shell;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONObject;
import services.voice.VoiceRules;
import com.mesystem.shell.VoiceSession.Mode;
import com.mesystem.shell.VoiceSession.Phase;

/** Local chat only. Inflate the active strip on first use, never for each streamed token. */
final class VoicePanel extends LinearLayout implements VoiceSession.Host {
    static final int PERMISSION=73;
    private final ChatPage page;
    private final ChatEngine chat;
    private VoiceSession session;
    private DictationSheet picker;
    private Phase shown;
    private boolean lastMute,lastHeld,lastLocked,automatic,asking;
    private Mode pending;
    private long thread,epoch;
    private int joining;
    private Press press;
    private Chronometer timer;
    private TextView status,caption;
    private VoiceWave wave;
    private Button action;
    private EditText editor;
    private IconView mute,end,preview,lock;
    private LinearLayout controls;

    VoicePanel(Context c,ChatPage page,ChatEngine chat) {
        super(c); this.page=page; this.chat=chat; setVisibility(GONE);
    }
    void bind(IconView mic) { press=new Press(mic); }

    /** Own the entire pointer stream, including movement outside the button and an early flick. */
    private final class Press implements OnTouchListener,Runnable {
        final IconView mic;
        final float density;
        boolean down;
        float x,y;
        Press(IconView mic) {
            this.mic=mic; density=getResources().getDisplayMetrics().density;
            mic.setOnTouchListener(this); // keyboard and accessibility clicks still use the hands-free action
        }
        @Override public void run() {
            if(!down) return;
            if(mic.isShown() && page.hasWindowFocus() && session==null) request(false,true);
            if(session==null || !session.held()) reset();
        }
        @Override public boolean onTouch(android.view.View v,MotionEvent event) {
            int kind=event.getActionMasked();
            if(kind==MotionEvent.ACTION_DOWN) {
                if(session!=null || pending!=null || asking) return true;
                down=true; x=event.getRawX(); y=event.getRawY(); mic.setPressed(true);
                mic.getParent().requestDisallowInterceptTouchEvent(true);
                mic.postDelayed(this,VoiceRules.HOLD_MS); return true;
            }
            if(!down) return true;
            if(kind==MotionEvent.ACTION_CANCEL || event.getPointerCount()!=1 || (event.getFlags()&MotionEvent.FLAG_CANCELED)!=0) {
                cancel(); return true;
            }
            float drag=VoiceRules.drag((x-event.getRawX())/density,(y-event.getRawY())/density);
            if(drag<=-1) { cancel(); return true; }
            if(drag>=1) {
                if(session==null) run(); // crossed the lock before the hold delay
                reset();
                if(session!=null && session.held()) {
                    session.lock(); performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                }
            } else if(kind==MotionEvent.ACTION_UP) {
                reset();
                if(session!=null) session.release();
                else if(chat.acceptsVoice()) notice(R.string.voice_tip);
                else request(false,false);
            } else if(session!=null && session.held() && Ui.motion()) slide(drag);
            return true;
        }
        private void slide(float drag) {
            float lift=Math.max(0,drag),left=Math.min(0,drag);
            mic.setTranslationX(left*density*24); caption.setTranslationX(left*density*12);
            lock.setScaleX(1+lift*.16f); lock.setScaleY(1+lift*.16f);
            lock.setTranslationY(-lift*density*4); lock.setAlpha(.64f+lift*.36f);
        }
        void reset() {
            if(!down) return;
            down=false; mic.removeCallbacks(this); mic.setPressed(false);
            if(mic.getParent()!=null) mic.getParent().requestDisallowInterceptTouchEvent(false);
            if(lock!=null) slide(0);
        }
    }
    private void build() {
        Context c=getContext(); setOrientation(VERTICAL); setBackground(Ui.shape(c,Ui.PANEL,23,Ui.BORDER)); Ui.pad(this,10,10,10,9);
        LinearLayout heading=Ui.row(c); wave=new VoiceWave(c); heading.addView(wave,Ui.size(c,50,28));
        status=Ui.bold(c,"",15,Ui.INK); status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.pad(status,10,2,6,2); heading.addView(status,new LayoutParams(0,-2,1));
        timer=new Chronometer(c); timer.setTextColor(Ui.MUTED); timer.setTextSize(13); timer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Ui.pad(timer,0,0,6,0); heading.addView(timer);
        lock=Ui.badge(c,IconView.UNLOCK,Ui.ACCENT,18); lock.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        heading.setClipChildren(false); heading.addView(lock,Ui.size(c,34,34)); addView(heading);
        caption=Ui.caption(c,""); caption.setMaxLines(3); caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        Ui.pad(caption,6,7,6,8); caption.setOnClickListener(v -> { if(session!=null) session.edit(); }); addView(caption);
        controls=Ui.row(c); addView(controls);
        mute=new IconView(c,IconView.MIC,null,v -> { if(session!=null) session.mute(); });
        controls.addView(mute,Ui.size(c,48,48));
        preview=new IconView(c,IconView.STOP,null,v -> { if(session!=null) session.preview(); });
        preview.glyphSize(17); preview.color(Ui.INK); Ui.pressable(preview,Ui.PANEL3,24,0);
        LayoutParams pp=Ui.size(c,48,48); pp.setMarginStart(Ui.dp(c,6)); controls.addView(preview,pp);
        action=Ui.button(c,"",true,v -> {
            if(session==null) return;
            if(session.phase==Phase.EDITING) session.correct(editor.getText().toString());
            else session.action();
        });
        action.setTextSize(14);
        LayoutParams lp=new LayoutParams(0,-2,1); lp.setMargins(Ui.dp(c,6),0,Ui.dp(c,8),0); controls.addView(action,lp);
        end=new IconView(c,IconView.CLEAR,null,v -> cancel()); end.color(Ui.DANGER); Ui.pressable(end,Ui.DANGER_SOFT,24,0);
        end.setLayoutParams(Ui.size(c,48,48));
    }
    private void editing(boolean edit) {
        caption.setVisibility(edit?GONE:VISIBLE);
        if(!edit) {
            if(editor!=null && editor.getVisibility()==VISIBLE) {
                getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
                editor.setVisibility(GONE); editor.setText("");
            }
            return;
        }
        if(editor==null) {
            editor=Composer.editor(getContext()); editor.setMaxLines(4); editor.setTextSize(16);
            editor.setSaveEnabled(false); editor.setTextColor(Ui.INK);
            editor.setHint(R.string.voice_edit); editor.setHintTextColor(Ui.MUTED);
            addView(editor,indexOfChild(controls),new LayoutParams(-1,-2));
            Ui.onQuery(editor,() -> {
                if(editor.getVisibility()==VISIBLE) enableAction(!editor.getText().toString().trim().isEmpty());
            });
        }
        editor.setVisibility(VISIBLE); editor.setText(session.caption); editor.setSelection(editor.length());
        editor.requestFocus(); getContext().getSystemService(InputMethodManager.class).showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT);
    }
    private void enableAction(boolean enabled) { action.setEnabled(enabled); action.setAlpha(enabled?1:.45f); }
    @Override public boolean current() {
        return page.voiceVisible(thread) && epoch==chat.accountGeneration && chat.canSend() && !chat.loggingIn;
    }
    private void dictate(boolean held) {
        DictationPacks packs=new DictationPacks(getContext());
        String choice=packs.selected();
        if(held && !choice.isEmpty()) { permit(dictationMode(choice),true); return; }
        picker=new DictationSheet(getContext(),packs,() -> {
            String selected=packs.selected();
            if(current() && !selected.isEmpty()) permit(dictationMode(selected),false);
        },() -> { if(current()) page.typeInstead(); });
        picker.show(() -> picker=null);
    }
    private Mode dictationMode(String choice) { return DictationPacks.ANDROID.equals(choice)?Mode.DICTATE:Mode.LOCAL; }
    private void tip() { notice(chat.acceptsVoice()?R.string.voice_tip:R.string.dictation_tip); }
    void request(boolean call,boolean held) {
        if(session!=null || picker!=null || asking || pending!=null || !chat.ready) return;
        if(!chat.canSend()) { page.connect(); return; }
        thread=chat.threadId(); epoch=chat.accountGeneration;
        if(!current()) return;
        if(!call && !chat.acceptsVoice()) { dictate(held); return; }
        Mode mode=call?Mode.CALL:Mode.NOTE;
        Context c=getContext(); SharedPreferences prefs=c.getSharedPreferences("voice",Context.MODE_PRIVATE);
        boolean tools=chat.advanced();
        joining=taskId(chat.task(thread));
        String key="notice-"+mode.name();
        if(!call && prefs.getBoolean(key,false)) { permit(mode,held); return; }
        ThemeDialog dialog=new ThemeDialog(c);
        dialog.setTitle(call?R.string.voice_call:R.string.voice_note);
        dialog.setNegativeButton(R.string.cancel,null);
        if(call) {
            if(!chat.canCall(thread)) { notice(R.string.voice_pending); return; }
            LinearLayout content=Ui.column(c); Ui.pad(content,22,12,22,0);
            content.addView(Ui.caption(c,Language.text(R.string.voice_call_notice)+(tools?"\n\n"+Language.text(R.string.voice_tools):"")));
            CheckBox check=new CheckBox(c); check.setText(R.string.voice_auto); check.setChecked(!tools);
            check.setTextColor(Ui.INK); check.setMinimumHeight(Ui.dp(c,48)); content.addView(check); dialog.setView(content);
            dialog.setPositiveButton(R.string.voice_start,(d,n) -> { automatic=check.isChecked(); permit(mode,false); });
        } else {
            dialog.setMessage(R.string.voice_note_notice);
            dialog.setPositiveButton(R.string.continue_action,(d,n) -> { prefs.edit().putBoolean(key,true).apply(); permit(mode,held); });
        }
        dialog.show();
    }
    private static int taskId(AgentTask task) { return task==null?0:task.notificationId; }
    private void permit(Mode mode,boolean held) {
        if(!current()) return;
        Activity activity=(Activity)getContext();
        // A permission sheet consumes the original finger. Require a new hold, never a stale release.
        pending=held?null:mode;
        if(activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            asking=true;
            try { activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},PERMISSION); }
            catch(RuntimeException error) { asking=false; pending=null; notice(R.string.voice_permission); }
        } else if(held) {
            if(press.down && page.hasWindowFocus()) start(mode,true); else tip();
        } else resume();
    }
    void permission(boolean granted) {
        if(!asking) return;
        asking=false;
        if(granted) { if(pending==null) tip(); else resume(); return; }
        pending=null; Activity activity=(Activity)getContext();
        if(activity.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) { notice(R.string.voice_permission); return; }
        new ThemeDialog(activity).setMessage(R.string.voice_permission).setNegativeButton(R.string.cancel,null)
            .setPositiveButton(R.string.settings,(dialog,n) -> {
                try { activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+activity.getPackageName()))); }
                catch(RuntimeException e) { notice(R.string.voice_permission); }
            }).show();
    }
    void resume() { if(!asking && pending!=null && page.hasWindowFocus() && current()) start(pending,false); }
    private void start(Mode mode,boolean held) {
        pending=null; if(!current()) return;
        AgentTask task=chat.task(thread);
        if(mode==Mode.CALL && (!chat.canCall(thread) || taskId(task)!=joining)) { notice(R.string.voice_changed); return; }
        if(mode==Mode.NOTE && !chat.acceptsVoice()) { notice(R.string.voice_unsupported); return; }
        if(wave==null) build();
        page.stopPlayback(); page.saveDraftNow();
        session=new VoiceSession(this,mode,held,automatic);
        timer.setBase(SystemClock.elapsedRealtime()); if(mode==Mode.CALL) timer.start();
        setVisibility(VISIBLE); Ui.reveal(this);
        session.start(new AndroidVoice(getContext(),session),mode==Mode.CALL?task:null);
    }
    boolean cancelPress() { return press.down && cancel(); }
    boolean cancel() {
        boolean down=press.down; press.reset();
        if(session==null) return down;
        session.cancel(); return true;
    }
    void forget() { pending=null; asking=false; if(picker!=null) picker.close(); cancel(); }
    void update(AgentTask live,ChatStore.Message last) {
        if(session==null) return;
        if(!current()) { cancel(); return; }
        session.update(live,last);
    }
    @Override public void level(float value) { wave.level(value); }
    @Override public AgentTask submit(AgentTask expected,String text) {
        if(!current() || !page.hasWindowFocus()) return null;
        AgentTask sent=chat.callTurn(thread,epoch,expected,text);
        if(sent!=null) page.latest(); return sent;
    }
    @Override public void ended(String draft,JSONObject item,boolean send,int message) {
        press.reset(); session=null; shown=null; timer.stop(); setKeepScreenOn(false); animate().cancel(); setVisibility(GONE);
        editing(false); caption.setText(""); caption.setContentDescription(null); page.voiceControls(false);
        if(item!=null || !draft.isEmpty()) {
            if(current()) page.receiveVoice(draft,item,send && taskId(chat.task(thread))==joining);
            else if(item!=null) Attachments.remove(item);
        }
        if(message!=0) notice(message);
    }
    private void notice(int message) { AgentDialogs.toast(getContext(),Language.text(message)); }
    private void configure(Mode mode) {
        boolean call=mode==Mode.CALL;
        // Keep Send, never Delete, under the original microphone position.
        controls.removeView(end); controls.addView(end,call?-1:0);
        end.icon(call?IconView.HANG_UP:IconView.TRASH);
        end.setContentDescription(Language.text(call?R.string.voice_end:R.string.cancel));
        mute.setVisibility(call?VISIBLE:GONE);
        preview.setContentDescription(Language.text(R.string.voice_preview));
    }
    @Override public void render() {
        VoiceSession s=session; boolean held=s.held(),locked=s.locked(); Phase phase=s.phase;
        if(shown==phase && lastMute==s.muted && lastHeld==held && lastLocked==locked) {
            if(!held && !s.caption.isEmpty()) caption.setText(s.caption);
            return;
        }
        if(shown==null) configure(s.mode);
        boolean justLocked=lastHeld && locked && shown!=null;
        // Do not hide the keyboard and move the microphone during a hold.
        if(!held && (shown==null || justLocked))
            getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
        if(s.mode!=Mode.CALL && shown!=phase) {
            if(phase==Phase.RECORDING || phase==Phase.LISTENING) { timer.setBase(SystemClock.elapsedRealtime()); timer.start(); }
            else if(phase==Phase.FINISHING || phase==Phase.REVIEW) timer.stop();
        }
        shown=phase; lastMute=s.muted; lastHeld=held; lastLocked=locked;
        int title,button=R.string.stop,hint=R.string.voice_say,icon=IconView.STOP;
        switch(phase) {
            case RECORDING: title=R.string.voice_recording; hint=R.string.voice_record_hint; break;
            case LISTENING: title=R.string.voice_listen; button=R.string.voice_done; icon=IconView.CHECK; break;
            case FINISHING: title=R.string.voice_finishing; hint=R.string.voice_wait; break;
            case REVIEW: title=s.auto?R.string.voice_sending:R.string.voice_check; button=R.string.send; icon=IconView.SEND; break;
            case EDITING: title=R.string.voice_edit; button=R.string.send; icon=IconView.SEND; break;
            case WAITING: title=R.string.responding; hint=s.muted?R.string.voice_muted:R.string.voice_wait_hint; button=R.string.voice_add; icon=IconView.MIC; break;
            case SPEAKING: title=R.string.voice_speaking; button=R.string.voice_interrupt; icon=IconView.MIC; break;
            case PAUSED: title=R.string.voice_muted; hint=R.string.voice_paused; button=R.string.voice_resume; icon=IconView.MIC; break;
            default: title=R.string.voice_starting; hint=R.string.voice_wait;
        }
        if(s.dictating()) {
            if(phase==Phase.LISTENING) hint=R.string.dictation_hint;
            if(phase==Phase.FINISHING && s.mode==Mode.LOCAL) title=R.string.dictation_decoding;
            if(locked) { button=R.string.voice_to_draft; icon=IconView.COMPOSE; }
        } else if(locked) { button=R.string.send; icon=IconView.SEND; }
        boolean input=phase==Phase.RECORDING || phase==Phase.LISTENING;
        setKeepScreenOn(input || phase==Phase.SPEAKING || (s.mode==Mode.LOCAL && phase==Phase.FINISHING)); page.voiceControls(!held);
        boolean countdown=phase==Phase.REVIEW && s.auto;
        int tone=phase==Phase.SPEAKING?Ui.LAVENDER:input || countdown?Ui.ACCENT:Ui.MUTED;
        if(!justLocked) {
            wave.state(input,phase==Phase.SPEAKING,tone,countdown?VoiceRules.UNDO_MS:0);
            status.setTextColor(tone); status.setText(Language.text(title)); Ui.reveal(status);
        }
        lock.setVisibility(held || locked?VISIBLE:GONE); lock.icon(locked?IconView.LOCK:IconView.UNLOCK);
        lock.setAlpha(locked?1f:.64f);
        boolean edit=phase==Phase.REVIEW && !held;
        caption.setClickable(edit); caption.setFocusable(edit); caption.setTextColor(edit?Ui.INK:Ui.MUTED);
        caption.setContentDescription(edit?Language.text(R.string.voice_edit)+": "+s.caption:null);
        IconView.decorate(caption,0,edit?IconView.COMPOSE:0,17,Ui.ACCENT);
        caption.setText(held?Language.text(s.dictating()?R.string.dictation_hold:R.string.voice_hold):!s.caption.isEmpty()?s.caption:Language.text(hint));
        controls.setVisibility(held?GONE:VISIBLE);
        if(justLocked) Ui.reveal(controls);
        preview.setVisibility(locked && s.mode==Mode.NOTE?VISIBLE:GONE);
        mute.icon(s.muted?IconView.MUTED:IconView.MIC); mute.color(s.muted?Ui.WARN:Ui.INK);
        mute.setContentDescription(Language.text(s.muted?R.string.voice_resume:(phase==Phase.REVIEW || phase==Phase.EDITING)?R.string.voice_discard:R.string.voice_mute));
        mute.setEnabled(phase!=Phase.STARTING);
        enableAction(phase!=Phase.STARTING && phase!=Phase.ARMING && (phase!=Phase.FINISHING || locked));
        preview.setEnabled(action.isEnabled());
        editing(phase==Phase.EDITING);
        action.setText(Language.text(action.isEnabled()?button:R.string.voice_wait));
        IconView.decorate(action,action.isEnabled()?icon:0,0,17,Ui.BG);
        if(phase==Phase.WAITING) post(() -> { if(session==s && s.phase==Phase.WAITING) page.checkVoice(); });
    }
}
