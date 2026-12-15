package com.mesystem.shell;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class ChatPage extends LinearLayout {
    private final ChatEngine chat;
    private final Runnable terminal,account,attach,manage;
    private final ChatScroll scroll;
    private final LinearLayout content;
    private final EditText input;
    private final TextView title,status,error,attachment,taskBanner;
    private final Button jump;
    private final Composer composer;
    private final TextView decision;
    private final IconView send,stop,mic,call;
    private final VoicePanel voice;
    private final VoiceClip.Playback playback;
    private final FrameLayout draftClip;
    private final Button queue;
    private ToolHistory history;
    private final List<Bubble> bubbles=new ArrayList<>();
    private long displayedThread=-1,lastRead=-1,draftRevision=-1;
    private int lastReadAttempt=-1;
    private String attached="",attachedTitle="",composerSaved="";
    private boolean settingDraft,visible;
    private FoxView emptyFox;
    private IconView sourceButton;
    private TextView emptyHint;
    private Button emptyAction;
    private JSONArray files=new JSONArray();
    private final Runnable saveDraft;
    private static final class Bubble {
        final long id; final LinearLayout card,body; final TextView meta,actionsRow,plan; final Button retry,previous;
        String text="\u0000",state="",actions="[]",attachments="[]";
        boolean live; ActionLog.Journal journal;
        String wire; int offset; LinearLayout tail,media;
        void render(Context c,ChatStore.Message m,Runnable terminal) {
            if(wire!=m.wire) {
                wire=m.wire;
                if(tail!=null) { body.removeAllViews(); tail=null; offset=0; }
                if(ContextBudget.directed(m)) {
                    body.removeAllViews();
                    offset=ContextBudget.prefix(m,(user,part) -> {
                        if(user) {
                            TextView note=Ui.text(c,Language.text(R.string.live_note)+"  ·  "+part,14,Ui.INK);
                            note.setTextIsSelectable(true); note.setBackground(Ui.shape(c,Ui.ACCENT_SOFT,16,0));
                            Ui.pad(note,14,10,14,10); Ui.gap(body,10); body.addView(note); Ui.gap(body,8);
                        } else {
                            LinearLayout segment=Ui.column(c); body.addView(segment);
                            MarkdownView.update(segment,part,terminal,false);
                        }
                    });
                    // Stream into the last segment rather than reparsing the journal on each token.
                    tail=Ui.column(c); body.addView(tail);
                }
            }
            MarkdownView.update(tail==null?body:tail,m.text.substring(offset),terminal,"streaming".equals(m.state));
        }
        Bubble(long id,LinearLayout card,LinearLayout body,TextView meta,TextView actionsRow,TextView plan,Button retry,Button previous) {
            this.id=id; this.card=card; this.plan=plan; this.body=body; this.meta=meta; this.actionsRow=actionsRow; this.retry=retry; this.previous=previous;
        }
    }
    ChatPage(Context c,ChatEngine engine,Runnable terminal,Runnable account,Runnable attach,Runnable manage) {
        super(c); this.chat=engine; this.manage=manage; this.attach=attach; this.terminal=terminal; this.account=account; setOrientation(VERTICAL);
        saveDraft=this::saveDraftNow;
        voice=new VoicePanel(c,this,chat); playback=new VoiceClip.Playback(voice::cancel);
        LinearLayout header=Ui.row(c); Ui.pad(header,6,6,8,6);
        header.addView(new IconView(c,IconView.BACK,Language.text(chat.advanced()?R.string.chats_and_agents:R.string.chats),v -> inbox()),Ui.size(c,48,48));
        LinearLayout labels=Ui.column(c); Ui.pad(labels,6,0,4,0); title=Ui.bold(c,Language.text(R.string.new_chat),18,Ui.INK); title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END); labels.addView(title); Ui.gap(labels,5);
        status=Ui.text(c,"",11,Ui.MUTED); status.setSingleLine(true); status.setEllipsize(android.text.TextUtils.TruncateAt.END); labels.addView(status); header.addView(labels,new LayoutParams(0,-2,1));
        labels.setOnClickListener(v -> rename()); labels.setMinimumHeight(Ui.dp(c,48)); labels.setGravity(Gravity.CENTER_VERTICAL);
        title.setAccessibilityHeading(true); labels.setBackground(Ui.ripple(c,null,12));
        call=new IconView(c,IconView.CALL,Language.text(R.string.voice_call),v -> voice.request(true,false));
        call.color(Ui.ACCENT); header.addView(call,Ui.size(c,48,48));
        if(chat.advanced()) header.addView(new IconView(c,IconView.MORE,Language.text(R.string.agent_and_chat_settings),v -> shortcuts()),Ui.size(c,48,48));
        if(!chat.advanced()) {
            IconView source=new IconView(c,IconView.BRANCH,Language.text(R.string.ag_origin),v -> origin());
            source.setVisibility(GONE); sourceButton=source; header.addView(source,Ui.size(c,48,48));
        }
        header.addView(new IconView(c,IconView.COMPOSE,Language.text(R.string.new_chat),v -> fresh()),Ui.size(c,48,48)); addView(header);
        taskBanner=Ui.text(c,"",12,Ui.ACCENT); taskBanner.setLineSpacing(Ui.dp(c,3),1); Ui.pad(taskBanner,14,10,14,10); Ui.pressable(taskBanner,Ui.ACCENT_SOFT,14,0);
        taskBanner.setOnClickListener(v -> { saveDraftNow(); savePosition(); AgentDialogs.tasks(getContext(),chat,() -> refresh()); });
        LayoutParams bp=Ui.size(c,-1,-2); bp.setMargins(Ui.dp(c,16),0,Ui.dp(c,16),Ui.dp(c,6)); addView(taskBanner,bp);
        Ui.divider(this);
        FrameLayout viewport=new FrameLayout(c); scroll=new ChatScroll(c); content=Ui.bounded(c); Ui.pad(content,0,14,0,12); scroll.addView(content,Ui.centred(-2));
        viewport.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        jump=Ui.button(c,Language.text(R.string.latest),false,v -> scroll.jumpToEnd()); jump.setTextSize(12); Ui.pressable(jump,Ui.PANEL3,999,Ui.BORDER); jump.setElevation(Ui.dp(c,6));
        FrameLayout.LayoutParams jp=new FrameLayout.LayoutParams(-2,Ui.dp(c,40),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL); jp.setMargins(Ui.dp(c,16),0,Ui.dp(c,16),Ui.dp(c,10)); viewport.addView(jump,jp);
        scroll.changed=this::positionChanged; addView(viewport,new LayoutParams(-1,0,1));
        FrameLayout dockFrame=new FrameLayout(c); LinearLayout dock=Ui.bounded(c); dockFrame.addView(dock,Ui.centred(-2)); addView(dockFrame);
        error=Ui.text(c,"",12,Ui.DANGER); error.setLineSpacing(Ui.dp(c,3),1); Ui.pad(error,14,10,14,10); error.setBackground(Ui.shape(c,Ui.DANGER_SOFT,14,0));
        error.setOnClickListener(v -> { if(!chat.canSend()) account.run(); else chat.clearError(); });
        LayoutParams ep=Ui.size(c,-1,-2); ep.setMargins(Ui.dp(c,14),Ui.dp(c,6),Ui.dp(c,14),0); dock.addView(error,ep);
        attachment=Ui.bold(c,"",12,Ui.ACCENT); attachment.setSingleLine(true); attachment.setEllipsize(android.text.TextUtils.TruncateAt.END);
        IconView.decorate(attachment,IconView.CLIP,IconView.CHEVRON,16,Ui.ACCENT); Ui.pad(attachment,14,9,14,9); Ui.pressable(attachment,Ui.ACCENT_SOFT,999,0); attachment.setOnClickListener(v -> manageAttachments());
        LayoutParams ap=Ui.size(c,-2,-2); ap.setMargins(Ui.dp(c,14),Ui.dp(c,8),Ui.dp(c,14),0); dock.addView(attachment,ap);
        draftClip=new FrameLayout(c); draftClip.setVisibility(GONE); draftClip.setBackground(Ui.shape(c,Ui.ACCENT_SOFT,18,0));
        LayoutParams clipLayout=new LayoutParams(ap); clipLayout.width=LayoutParams.MATCH_PARENT;
        dock.addView(draftClip,clipLayout);
        queue=Ui.button(c,"",false,v -> TeamDialogs.queue(c,chat,displayedThread)); IconView.decorate(queue,IconView.HISTORY,IconView.CHEVRON,16,Ui.ACCENT); queue.setVisibility(GONE); dock.addView(queue,Ui.size(c,-1,48));
        decision=TurnPanel.bar(c,IconView.CHAT); decision.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        LayoutParams dp=Ui.size(c,-1,-2); dp.setMargins(Ui.dp(c,12),Ui.dp(c,6),Ui.dp(c,12),0); dock.addView(decision,dp);
        IconView clip=new IconView(c,IconView.PLUS,Language.text(chat.advanced()?R.string.attach_file_or_terminal_screen:R.string.add_attachment),v -> { if(chat.ready) attach.run(); });
        stop=new IconView(c,IconView.STOP,Language.text(R.string.stop_this_chat_s_task),v -> chat.cancel()); stop.color(Ui.DANGER); stop.glyphSize(18);
        input=Composer.editor(c); composer=new Composer(input,clip,stop,() -> send(false)); send=composer.send;
        send.setOnLongClickListener(v -> { if(!chat.busyHere()) return false; send(true); return true; });
        mic=new IconView(c,IconView.MIC,Language.text(R.string.voice_note),v -> voice.request(false,false));
        composer.addMic(mic); voice.bind(mic);
        LayoutParams vp=Ui.size(c,-1,-2); vp.setMargins(Ui.dp(c,12),Ui.dp(c,4),Ui.dp(c,12),Ui.dp(c,8));
        dock.addView(voice,vp); dock.addView(composer);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) { }
            public void onTextChanged(CharSequence s,int start,int before,int count) { removeCallbacks(saveDraft); if(!settingDraft) postDelayed(saveDraft,350); updateComposer(); }
            public void afterTextChanged(Editable e) { }
        }); refresh();
    }
    void active(boolean value) {
        if(visible && !value) { saveDraftNow(); savePosition(); scroll.inactive(); }
        visible=value;
        if(value) { refresh(); voice.resume(); if(scroll.policy.following) scroll.scheduleFollow(); }
        else { voice.cancel(); stopPlayback(); }
    }
    boolean voiceVisible(long thread) {
        return visible && isShown() && chat.ready && thread==displayedThread && thread==chat.threadId();
    }
    void connect() { account.run(); }
    void stopPlayback() { playback.stop(); }
    void latest() { scroll.jumpToEnd(); }
    void checkVoice() { refresh(); }
    void voiceControls(boolean hide) {
        composer.setVisibility(hide?GONE:VISIBLE); call.setEnabled(!hide);
        if(!hide) updateComposer();
    }
    void receiveVoice(String words,JSONObject clip,boolean auto) {
        if(draftRevision!=chat.managementRevision()) refresh();
        boolean empty=input.length()==0 && files.length()==0 && attached.isEmpty();
        if(clip!=null) {
            if(!chat.addDraftAttachments(displayedThread,new JSONArray().put(clip))) { toast(Language.text(R.string.voice_capture_error)); return; }
            refresh();
        } else {
            // A failed call correction or an edited transcript must not replace selected draft text.
            input.setSelection(input.length()); insertText(words); saveDraftNow();
        }
        if(auto && clip!=null && empty && !words.startsWith("/")) send(false);
    }
    void typeInstead() {
        input.requestFocus(); input.post(() -> {
            if(input.isShown() && input.hasFocus()) getContext().getSystemService(android.view.inputmethod.InputMethodManager.class)
                .showSoftInput(input,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
    }
    void microphone(boolean granted) { voice.permission(granted); }
    boolean endVoice() { return voice.cancel(); }
    void forgetVoice() { voice.forget(); stopPlayback(); }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        // Before Android splits the second pointer off to a different button.
        if(event.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN && voice.cancelPress()) return true;
        return super.dispatchTouchEvent(event);
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if(focus) voice.resume(); else { voice.cancel(); stopPlayback(); }
    }
    private void toast(String value) { AgentDialogs.toast(getContext(),value); }
    private void updateComposer() {
        boolean here=chat.busyHere(),has=!input.getText().toString().trim().isEmpty() || !attached.isEmpty() || files.length()>0;
        stop.setVisibility(here?VISIBLE:GONE); stop.setEnabled(!chat.stopping());
        boolean steer=here && files.length()==0 && attached.isEmpty() && chat.canSteer(displayedThread);
        send.icon(!chat.canSend()?IconView.KEY:IconView.SEND); send.setContentDescription(Language.text(!chat.canSend()?R.string.connect_chatgpt:steer?R.string.live_send:here?R.string.ag_enqueue:R.string.send_message));
        boolean showMic=!has && chat.ready && !chat.loggingIn && !chat.stopping() && chat.canSend();
        mic.setVisibility(showMic?VISIBLE:GONE); send.setVisibility(showMic?GONE:VISIBLE);
        if(showMic) mic.setContentDescription(Language.text(chat.acceptsVoice()?R.string.voice_note:R.string.voice_dictate));
        composer.ready(chat.ready && !chat.loggingIn && !chat.stopping() && (has || !chat.canSend()));
        composer.hint(steer?R.string.live_hint:here?R.string.ag_after:R.string.message);
        input.setEnabled(chat.ready);
    }
    private void inbox() { saveDraftNow(); savePosition(); manage.run(); }
    private void fresh() { saveDraftNow(); savePosition(); chat.newThread(); }
    private void rename() {
        long thread=displayedThread;
        if(chat.ready && thread==chat.threadId()) AgentDialogs.rename(getContext(),R.string.chat_title,chat.threadTitle,name -> chat.renameThread(thread,name));
    }
    // One catalogue for the sheet and typed commands. Only an exact token is intercepted.
    private enum Shortcut {
        CONFIG("/config",IconView.TUNE,R.string.agent_and_chat_settings,p -> AgentDialogs.chat(p.getContext(),p.chat,p::origin)),
        MODEL("/model",IconView.CHAT,R.string.model,ChatPage::model),
        PLAN("/plan",IconView.NOTES,R.string.turn_read_only,p -> AgentDialogs.togglePlan(p.getContext(),p.chat,p.displayedThread)),
        AGENTS("/agents",IconView.BRANCH,R.string.ag_team,p -> TeamDialogs.show(p.getContext(),p.chat,p.displayedThread)),
        PROJECT("/project",IconView.FOLDER,R.string.ps_assign,p -> ProjectDialogs.assign(p.getContext(),p.chat,p.displayedThread)),
        HISTORY("/history",IconView.HISTORY,R.string.tool_history,p -> p.showActions(0)),
        STATUS("/status",IconView.CHART,R.string.chat_context,p -> AgentDialogs.context(p.getContext(),p.chat,p.displayedThread)),
        COMPACT("/compact",IconView.ARCHIVE,R.string.compact_context,p -> AgentDialogs.confirmCompact(p.getContext(),p.chat,p.displayedThread)),
        FORK("/fork",IconView.BRANCH,R.string.ag_branch,ChatPage::fork),
        RENAME("/rename",IconView.COMPOSE,R.string.rename,ChatPage::rename),
        RESUME("/resume",IconView.CHAT,R.string.chats,ChatPage::inbox),
        NEW("/new",IconView.PLUS,R.string.new_chat,ChatPage::fresh);
        final String token;
        final int icon,label;
        final java.util.function.Consumer<ChatPage> action;
        Shortcut(String token,int icon,int label,java.util.function.Consumer<ChatPage> action) {
            this.token=token; this.icon=icon; this.label=label; this.action=action;
        }
    }
    private void shortcuts() {
        long thread=displayedThread;
        if(!chat.ready || thread!=chat.threadId()) return;
        ChoiceSheet sheet=new ChoiceSheet(getContext(),chat.model);
        for(Shortcut item:Shortcut.values()) {
            if(item==Shortcut.PLAN && !chat.configuration().tools) continue;
            sheet.row(item.icon,Language.text(item.label)+"   "+item.token, item == Shortcut.PLAN && chat.planOnly(thread),() -> {
                if(thread==displayedThread && thread==chat.threadId()) item.action.accept(this);
            });
        }
        sheet.show();
    }
    private void model() {
        long thread=displayedThread;
        AgentDialogs.edit(getContext(),chat,Language.text(R.string.chat_settings),chat.configuration(),a -> chat.setConfiguration(thread,a,""));
    }
    private void fork() {
        long thread=displayedThread;
        new ThemeDialog(getContext()).setTitle(Language.text(R.string.ag_branch)).setMessage(Language.text(R.string.fork_info))
            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.ag_branch,(d,n) -> {
                saveDraftNow(); savePosition();
                if(!chat.forkLatest(thread,() -> { refresh(); scroll.jumpToEnd(); input.requestFocus(); })) toast(Language.text(R.string.fork_unavailable));
            }).show();
    }
    private boolean shortcut(String prompt) {
        if(!prompt.startsWith("/")) return false;
        if(prompt.equals("/")) { input.setText(""); saveDraftNow(); shortcuts(); return true; }
        for(Shortcut item:Shortcut.values()) if(item.token.equals(prompt)) {
            input.setText(""); saveDraftNow(); item.action.accept(this); return true;
        }
        return false;
    }
    private void send(boolean defer) {
        if(displayedThread!=chat.threadId()) return;
        String prompt=input.getText().toString().trim(); if(prompt.isEmpty() && attached.isEmpty() && files.length()==0) { if(!chat.canSend()) account.run(); return; }
        if(chat.advanced() && attached.isEmpty() && files.length()==0 && !defer && shortcut(prompt)) return;
        if(!chat.canSend()) { account.run(); return; }
        if(!attached.isEmpty()) prompt+=(prompt.isEmpty()?Language.text(R.string.analyze_the_attached_text):"")+Language.text(R.string.attachment_2)+attachedTitle+"]\n"+attached+Language.text(R.string.end_of_attachment);
        removeCallbacks(saveDraft);
        if(chat.send(prompt,files,defer || !attached.isEmpty())) {
            settingDraft=true; input.setText(""); settingDraft=false; composerSaved=""; attached=""; attachedTitle=""; files=new JSONArray(); draftRevision=-1;
            scroll.jumpToEnd(); refresh();
        } else saveDraftNow();
    }
    void attach(String title,String text) {
        attachedTitle=title; attached=text; chat.saveExtra(displayedThread,title,text); refresh(); input.requestFocus();
    }
    private java.util.BitSet linked(JSONArray items) {
        return new Attachments.Inline(chat.modelInfo(chat.model)).linked(items);
    }
    private String linkCount(int count) { return getContext().getString(R.string.linked_attachments,count); }
    private void manageAttachments() {
        final long thread=displayedThread; List<String> names=new ArrayList<>();
        java.util.BitSet links=linked(files);
        for(int i=0;i<files.length();i++) { JSONObject item=files.optJSONObject(i); if(item!=null) names.add((links.get(i)?"🔗 ":"")+item.optString("name")+Language.text(R.string.remove)); }
        if(!attached.isEmpty()) names.add(attachedTitle+Language.text(R.string.remove));
        new ThemeDialog(getContext()).setTitle(Language.text(R.string.next_message_attachments)).setItems(names.toArray(new String[0]),(d,index) -> {
            if(thread!=displayedThread) return;
            if(index<files.length()) removeAttachment(index);
            else { attached=""; attachedTitle=""; chat.saveExtra(thread,"",""); } refresh();
        }).setNegativeButton(Language.text(R.string.close),null).show();
    }
    private void userContent(LinearLayout parent,ChatStore.Message message) {
        parent.removeAllViews();
        TextView text=MessageFrame.plain(getContext(),message.text);
        parent.addView(text);
        if("[]".equals(message.attachments)) return;
        try {
            JSONArray items=new JSONArray(message.attachments);
            if(Language.text(R.string.voice_prompt).equals(message.text) && Attachments.voice(items)!=null) text.setVisibility(GONE);
            java.util.BitSet links=linked(items);
            List<String> linkedNames=new ArrayList<>(); List<JSONObject> overflow=new ArrayList<>();
            for(int i=0;i<items.length();i++) {
                JSONObject item=items.getJSONObject(i);
                if(links.get(i)) { linkedNames.add(item.optString("name")); overflow.add(item); continue; }
                if(Attachments.voice(item)) { parent.addView(new VoiceClip(getContext(),playback,item,null),Ui.size(getContext(),-1,48)); continue; }
                if("image".equals(item.optString("kind"))) MediaView.add(parent,item,playback,true);
                else {
                    TextView label=Ui.text(getContext(),item.optString("name"),13,Ui.ACCENT);
                    IconView.decorate(label,IconView.CLIP,IconView.DOWNLOAD,17,Ui.ACCENT);
                    Ui.pad(label,2,10,2,10); label.setMinimumHeight(Ui.dp(getContext(),48)); label.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    label.setOnClickListener(v -> FileLinkSpan.attachment(getContext(),item)); parent.addView(label);
                }
            }
            if(!linkedNames.isEmpty()) {
                String title=linkCount(linkedNames.size());
                TextView label=Ui.bold(getContext(),title,13,Ui.ACCENT);
                IconView.decorate(label,IconView.CLIP,IconView.CHEVRON,15,Ui.ACCENT); Ui.pad(label,0,10,0,10);
                label.setOnClickListener(v -> new ThemeDialog(getContext()).setTitle(title).setItems(linkedNames.toArray(new String[0]),(d,n) -> FileLinkSpan.attachment(getContext(),overflow.get(n)))
                    .setNegativeButton(Language.text(R.string.close),null).show());
                parent.addView(label);
            }
        } catch(Exception e) { parent.addView(Ui.text(getContext(),Language.text(R.string.attachment_unavailable),12,Ui.MUTED)); }
    }
    void insertText(String text) {
        int start=Math.max(0,input.getSelectionStart()),end=Math.max(start,input.getSelectionEnd());
        input.getText().replace(start,end,(start>0 && !Character.isWhitespace(input.getText().charAt(start-1))?" ":"")+text); input.requestFocus();
    }
    void saveDraftNow() {
        removeCallbacks(saveDraft); String text=input.getText().toString();
        if(displayedThread>0 && !settingDraft && !text.equals(composerSaved)) { chat.saveDraft(displayedThread,text); composerSaved=text; }
    }
    private void savePosition() { if(displayedThread>0) chat.scrollPosition(displayedThread,scroll.getScrollY(),scroll.policy.following); }
    private void origin() {
        long source=chat.origin(displayedThread),pivot=chat.pivot(displayedThread); if(source==0) return; saveDraftNow(); savePosition(); chat.selectThread(source,() -> { refresh(); scroll.post(() -> { if(displayedThread==source) for(Bubble b:bubbles) if(b.id==pivot) { scroll.restorePosition(b.card.getTop(),false); break; } }); });
    }
    private void edit(ChatStore.Message m) {
        new ThemeDialog(getContext()).setTitle(Language.text(R.string.ag_edit)).setMessage(Language.text(R.string.ag_edit_hint)).setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.ag_branch),(d,n) -> { saveDraftNow(); savePosition(); chat.editBranch(m.thread,m.id,() -> { refresh(); scroll.jumpToEnd(); input.requestFocus(); }); }).show();
    }
    private Bubble addBubble(ChatStore.Message message) {
        Context c=getContext(); boolean user="user".equals(message.role); long id=message.id,thread=message.thread;
        IconView action=user?new IconView(c,IconView.COMPOSE,Language.text(R.string.ag_edit),v -> edit(message)):
            new IconView(c,IconView.COPY,Language.text(R.string.copy_message),v -> {
                for(ChatStore.Message current:chat.snapshot()) if(current.id==id) {
                    c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("MeShell",current.text));
                    toast(Language.text(R.string.copied)); break;
                }
            });
        action.color(Ui.FAINT); action.glyphSize(user?16:18);
        MessageFrame card=new MessageFrame(c,user,"ChatGPT",action); LinearLayout inner=card.body;
        LayoutParams cp=Ui.size(c,-1,-2); cp.bottomMargin=Ui.dp(c,user?14:20); content.addView(card,cp);
        if(user) return new Bubble(id,card,inner,null,null,null,null,null);
        TextView plan=TurnPanel.bar(c,IconView.NOTES); LayoutParams pp=Ui.size(c,-1,-2); pp.bottomMargin=Ui.dp(c,6); inner.addView(plan,pp);
        TextView actions=Ui.bold(c,"",13,Ui.MUTED); actions.setGravity(Gravity.CENTER_VERTICAL); actions.setVisibility(GONE);
        Ui.pad(actions,12,10,12,10); actions.setLineSpacing(Ui.dp(c,3),1); actions.setMaxLines(3); actions.setEllipsize(android.text.TextUtils.TruncateAt.END);
        Ui.pressable(actions,Ui.PANEL,16,0); LayoutParams acp=Ui.size(c,-1,-2); actions.setMinimumHeight(Ui.dp(c,48)); acp.bottomMargin=Ui.dp(c,10); inner.addView(actions,acp);
        LinearLayout body=Ui.column(c); inner.addView(body);
        LinearLayout media=Ui.column(c); inner.addView(media); TextView meta=Ui.text(c,"",12,Ui.MUTED); Ui.pad(meta,0,4,0,4); inner.addView(meta);
        LinearLayout controls=Ui.row(c); Button retry=Ui.button(c,"",false,v -> retry(id)); retry.setTextSize(12); controls.addView(retry,new LayoutParams(0,Ui.dp(c,48),1));
        Button previous=Ui.button(c,Language.text(R.string.previous_responses),false,v -> versions(id,thread)); previous.setTextSize(12);
        LayoutParams vp=new LayoutParams(0,Ui.dp(c,48),1); vp.leftMargin=Ui.dp(c,8); controls.addView(previous,vp); inner.addView(controls);
        retry.setVisibility(GONE); previous.setVisibility(GONE);
        Bubble bubble=new Bubble(message.id,card,body,meta,actions,plan,retry,previous); bubble.media=media; actions.setOnClickListener(v -> showActions(bubble.id)); return bubble;
    }
    private void retry(long id) {
        if(chat.busyHere()) return; ChatStore.Message message=null; List<ChatStore.Message> history=chat.snapshot();
        if(!RetryPolicy.eligible(history,id)) { toast(Language.text(R.string.only_the_latest_response_can_be_retried)); return; }
        message=history.get(history.size()-1); final long thread=displayedThread;
        Runnable go=() -> { if(thread==chat.threadId() && chat.retry(id)) { scroll.jumpToEnd(); refresh(); } };
        if(RetryPolicy.hasActions(message)) new ThemeDialog(getContext()).setTitle(Language.text(R.string.check_and_continue_2))
            .setMessage(Language.text(R.string.existing_actions_are_kept_verify_unfinished_commands_before))
            .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.continue_action),(d,w) -> go.run()).show();
        else go.run();
    }
    private void versions(long id,long thread) {
        LinearLayout list=Ui.column(getContext()); Ui.pad(list,18,12,18,18); List<ChatStore.Message> attempts=chat.versions(id,thread);
        for(int i=0;i<attempts.size();i++) { ChatStore.Message m=attempts.get(i); list.addView(Ui.bold(getContext(),Language.text(R.string.attempt)+(attempts.size()-i)+" · "+m.state,12,Ui.MUTED)); Ui.gap(list,8);
            TextView text=Ui.text(getContext(),m.text.isEmpty()?Language.text(R.string.no_text):m.text,14,Ui.INK); text.setTextIsSelectable(true); list.addView(text);
            if(!m.error.isEmpty()) list.addView(Ui.text(getContext(),m.error,12,Ui.DANGER)); Ui.gap(list,20); }
        ScrollView view=new ScrollView(getContext()); view.addView(list); new ThemeDialog(getContext()).setTitle(Language.text(R.string.previous_attempts)).setView(view).setPositiveButton(Language.text(R.string.close),null).show();
    }
    private void showActions(long message) {
        if(history!=null || !chat.advanced()) return;
        ToolHistory view=new ToolHistory(getContext(),message); history=view;
        view.setOnDismissListener(d -> { if(history==view) history=null; });
        updateHistory(); view.show();
    }
    private void updateHistory() {
        if(history==null) return;
        List<ActionLog.Journal> journals=new ArrayList<>();
        for(Bubble bubble:bubbles) if(bubble.journal!=null) journals.add(bubble.journal);
        history.update(journals);
    }
    private void closeHistory() { if(history!=null) { history.dismiss(); history=null; } }
    @Override protected void onDetachedFromWindow() { forgetVoice(); closeHistory(); super.onDetachedFromWindow(); }
    private void positionChanged() {
        jump.setVisibility(!scroll.policy.following && scroll.distance()>Ui.dp(getContext(),40)?VISIBLE:GONE);
        if(visible && chat.ready && scroll.policy.following && scroll.distance()<Ui.dp(getContext(),48) && !chat.busyHere()) {
            List<ChatStore.Message> history=chat.snapshot(); if(!history.isEmpty()) { ChatStore.Message last=history.get(history.size()-1);
                if((last.id!=lastRead || last.attempt!=lastReadAttempt) && "assistant".equals(last.role) && !"streaming".equals(last.state)) {
                    lastRead=last.id; lastReadAttempt=last.attempt; chat.markRead(displayedThread,last.id,last.attempt);
                }
            }
        }
    }
    void refresh() {
        if(!chat.ready) { forgetVoice(); updateComposer(); status.setText(Language.text(R.string.loading_chat)); return; }
        long thread=chat.threadId(); boolean switched=thread!=displayedThread;
        if(switched) {
            forgetVoice(); saveDraftNow(); savePosition(); removeCallbacks(saveDraft); scroll.inactive();
            closeHistory(); displayedThread=thread; lastRead=-1; lastReadAttempt=-1;
            bubbles.clear(); content.removeAllViews(); content.setTag(null); draftRevision=-1;
            settingDraft=true; input.setText(chat.draft()); input.setSelection(input.length()); settingDraft=false; composerSaved=input.getText().toString();
            scroll.policy.restore(chat.follows(thread));
        }
        if(draftRevision!=chat.managementRevision()) {
            if(sourceButton!=null) sourceButton.setVisibility(chat.origin(thread)>0?VISIBLE:GONE);
            int waiting=0; for(ChatStore.Message pending:chat.queued(thread)) if(!chat.steering(thread,pending.id)) waiting++; queue.setVisibility(waiting>0?VISIBLE:GONE); queue.setText(Language.text(R.string.ag_queue)+" · "+waiting);
            String persisted=chat.draft();
            if(input.getText().toString().equals(composerSaved) && !persisted.equals(composerSaved)) {
                int start=input.getSelectionStart(),end=input.getSelectionEnd(); boolean atEnd=start==input.length();
                settingDraft=true; input.setText(persisted); input.setSelection(atEnd?input.length():Math.max(0,Math.min(start,input.length())),atEnd?input.length():Math.max(0,Math.min(end,input.length()))); settingDraft=false; composerSaved=persisted;
            }
            files=chat.draftAttachments(); bindDraftClip(); JSONObject extra=chat.draftExtra(); attached=extra.optString("text"); attachedTitle=extra.optString("title"); draftRevision=chat.managementRevision();
        }
        int y=scroll.getScrollY(),offset=0; Bubble anchor=null;
        if(!switched && !scroll.policy.following) for(Bubble b:bubbles) { if(b.card.getTop()<=y) { anchor=b; offset=y-b.card.getTop(); } else break; }
        boolean contentChanged=false,historyChanged=false; List<ChatStore.Message> messages=chat.snapshot();
        if(messages.isEmpty()) {
            if(!"empty".equals(content.getTag())) { historyChanged=true; content.removeAllViews(); bubbles.clear(); content.setTag("empty"); Ui.pad(content,20,0,20,12);
                Context c=getContext(); content.setGravity(Gravity.CENTER);
                emptyFox=new FoxView(c,true); content.addView(emptyFox,Ui.size(c,-1,120)); Ui.gap(content,12);
                TextView hello=Ui.bold(c,Language.text(R.string.chat_welcome),24,Ui.INK); hello.setGravity(Gravity.CENTER); content.addView(hello); Ui.gap(content,6);
                emptyHint=Ui.text(c,"",14,Ui.MUTED); emptyHint.setGravity(Gravity.CENTER); Ui.pad(emptyHint,12,0,12,0); content.addView(emptyHint); Ui.gap(content,18);
                emptyAction=Ui.button(c,"",false,v -> { if(chat.canSend()) attach.run(); else account.run(); }); content.addView(emptyAction,Ui.size(c,-2,48));
                contentChanged=true;
            }
            boolean signed=chat.canSend();
            if(!Boolean.valueOf(signed).equals(emptyAction.getTag())) {
                emptyAction.setTag(signed); emptyHint.setText(Language.text(!signed?R.string.chat_login_hint:chat.advanced()?R.string.turn_shortcuts:R.string.chat_welcome_hint));
                emptyAction.setText(Language.text(signed?R.string.attach_document:R.string.connect_chatgpt));
                IconView.decorate(emptyAction,signed?IconView.CLIP:IconView.KEY,0,17,Ui.ACCENT);
            }
            if(emptyFox!=null) emptyFox.mood(!chat.canSend()?FoxView.SLEEPING:chat.busyHere()?FoxView.THINKING:FoxView.IDLE);
        } else {
            content.setGravity(Gravity.TOP); Ui.pad(content,0,14,0,12); emptyFox=null; emptyHint=null; emptyAction=null;
            if("empty".equals(content.getTag()) || bubbles.size()>messages.size() || (!bubbles.isEmpty() && bubbles.get(0).id!=messages.get(0).id)) { historyChanged=true; content.removeAllViews(); bubbles.clear(); content.setTag(null); contentChanged=true; }
            for(int i=0;i<messages.size();i++) {
                ChatStore.Message m=messages.get(i); if(i>=bubbles.size()) { Bubble added=addBubble(m); bubbles.add(added); if(!switched && visible && isShown() && scroll.policy.following && i==messages.size()-1) Ui.reveal(added.card); contentChanged=true; }
                Bubble b=bubbles.get(i);
                if(b.wire!=m.wire || !b.text.equals(m.text) || !b.state.equals(m.state) || !b.attachments.equals(m.attachments)) {
                    if("user".equals(m.role)) { b.wire=m.wire; userContent(b.body,m); b.body.setVisibility(m.text.isEmpty() && "[]".equals(m.attachments)?GONE:VISIBLE); }
                    else {
                        b.render(getContext(),m,terminal);
                        if(!b.attachments.equals(m.attachments)) {
                            try {
                                JSONArray delivered=new JSONArray(m.attachments);
                                if(b.media.getChildCount()>delivered.length()) b.media.removeAllViews();
                                for(int n=b.media.getChildCount();n<delivered.length();n++)
                                    MediaView.add(b.media,delivered.getJSONObject(n),playback,false);
                            } catch(org.json.JSONException invalid) { b.media.removeAllViews(); }
                        }
                    }
                    b.text=m.text; b.state=m.state; b.attachments=m.attachments; contentChanged=true;
                }
                if("user".equals(m.role)) continue;
                boolean live="streaming".equals(m.state);
                if(chat.advanced() && (!java.util.Objects.equals(b.actions,m.actions) || b.journal!=null && b.live!=live)) {
                    b.actions=m.actions; b.live=live; b.journal=new ActionLog.Journal(m.id,m.actions,live);
                    TurnPanel.plan(b.plan,b.journal.plan); ToolHistory.summary(b.actionsRow,b.journal); historyChanged=true; contentChanged=true;
                }
                String meta="streaming".equals(m.state)?(chat.advanced()?chat.phase:""):Language.text(R.string.request_failed).equals(m.error)?Language.text(R.string.ag_unknown_saved):m.error;
                if(!android.text.TextUtils.equals(b.meta.getText(),meta)) { contentChanged=true; b.meta.setText(meta); }
                 b.meta.setVisibility(meta.isEmpty()?GONE:VISIBLE); b.meta.setTextColor(!m.error.isEmpty()?Ui.DANGER:"streaming".equals(m.state)?Ui.ACCENT:Ui.MUTED);
                boolean latest=RetryPolicy.eligible(messages,m.id);
                int retryVisibility=latest?VISIBLE:GONE,previousVisibility=m.versions>0?VISIBLE:GONE;
                if(b.retry.getVisibility()!=retryVisibility || b.previous.getVisibility()!=previousVisibility) contentChanged=true;
                b.retry.setVisibility(retryVisibility); if(latest) b.retry.setText(Language.retryLabel(m)); b.retry.setEnabled(chat.canSend() && !chat.busyHere() && !chat.loggingIn);
                b.previous.setVisibility(previousVisibility); b.previous.setText(Language.text(R.string.previous)+m.versions+")");
            }
        }
        if(historyChanged) updateHistory();
        AgentTask task=chat.task(thread); TurnTools.Question q=task==null?null:task.question;
        if(q!=decision.getTag()) {
            decision.setTag(q); decision.setVisibility(q==null?GONE:VISIBLE);
            decision.setText(q==null?"":q.prompt); decision.setOnClickListener(q==null?null:v -> TurnPanel.ask(getContext(),chat,thread,q));
        }
        title.setText(chat.threadTitle);
        status.setText(chat.busyHere()?(chat.advanced()?chat.phase:Language.text(R.string.responding)):!chat.canSend()?Language.text(R.string.sign_in_to_chatgpt):(chat.advanced() && chat.configuration().tools && chat.planOnly(thread)?Language.text(R.string.turn_plan_mode):chat.configuration().name)+" · "+chat.model);
        status.setVisibility(chat.advanced() || !chat.canSend() || chat.busyHere()?VISIBLE:GONE);
        status.setTextColor(chat.busyHere()?Ui.ACCENT:Ui.MUTED);
        int count=chat.activeTasks().size(); taskBanner.setVisibility(count>1 || (count==1 && !chat.busyHere())?VISIBLE:GONE); taskBanner.setText(!chat.advanced()?Language.text(R.string.ws_replying)+count:count>1?Language.text(R.string.active_tasks)+count:"●  "+chat.taskLabel()+"\n"+chat.phase+Language.text(R.string.open_running_chat));
        error.setText(chat.error); error.setVisibility(chat.error.isEmpty()?GONE:VISIBLE);
        StringBuilder summary=new StringBuilder();
        if(files.length()>0) {
            int links=linked(files).cardinality();
            if(files.length()>1 || links>0) {
                summary.append(getContext().getString(R.string.attachment_count,files.length()));
                if(links>0) summary.append(" · ").append(linkCount(links));
            }
            else for(int i=0;i<files.length();i++) {
                JSONObject item=files.optJSONObject(i); if(item==null || Attachments.voice(item)) continue;
                if(summary.length()>0) summary.append(" · "); summary.append(item.optString("name"));
            }
        }
        if(!attached.isEmpty()) { if(summary.length()>0) summary.append(" · "); summary.append(attachedTitle); }
        attachment.setText(summary+Language.text(R.string.edit)); attachment.setVisibility(summary.length()==0?GONE:VISIBLE); updateComposer();
        if(switched) scroll.restorePosition(chat.scrollPosition(thread),chat.follows(thread));
        else if(contentChanged && visible) {
            if(scroll.policy.following) scroll.scheduleFollow();
            else if(anchor!=null && !scroll.touching) { final Bubble a=anchor; final int dy=offset,ticket=scroll.policy.generation;
                scroll.post(() -> { if(visible && displayedThread==thread && ticket==scroll.policy.generation && !scroll.policy.following && !scroll.touching) scroll.scrollTo(0,a.card.getTop()+dy); });
            }
        }
        positionChanged();
        voice.update(task,messages.isEmpty()?null:messages.get(messages.size()-1));
    }
    private void bindDraftClip() {
        JSONObject clip=Attachments.voice(files); String key=clip==null?null:clip.optString("id");
        if(java.util.Objects.equals(key,draftClip.getTag())) return;
        draftClip.setTag(key); draftClip.removeAllViews(); draftClip.setVisibility(clip==null?GONE:VISIBLE);
        if(clip==null) return;
        draftClip.addView(new VoiceClip(getContext(),playback,clip,() -> {
            for(int i=0;i<files.length();i++) if(key.equals(files.optJSONObject(i).optString("id"))) {
                removeAttachment(i); refresh(); break;
            }
        }),new FrameLayout.LayoutParams(-1,-2));
    }
    private void removeAttachment(int index) {
        Attachments.remove(files.optJSONObject(index)); files.remove(index); chat.saveAttachments(displayedThread,files);
    }
}
