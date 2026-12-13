package com.mesystem.shell;

import android.app.AlertDialog;
import android.content.Context;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import static com.mesystem.shell.CloudClient.*;
import static com.mesystem.shell.Language.text;

/** Remote snapshots have their own navigation and composer, never a local ChatStore id. */
final class CloudPage extends LinearLayout {
    private final CloudSession session;
    private final Consumer<Boolean> expanded;
    private final Supplier<String> account;
    private final Runnable observer=this::render,poll;
    private final IconView back,refresh,create,rename,send;
    private final TextView title,subtitle,note,status;
    private final Button first,more,retry,settings;
    private final EditText input;
    private final Composer composer;
    private final ListView list;
    private final Rows rows=new Rows();
    private ThreadRow.Dates dates=new ThreadRow.Dates();
    private boolean active,binding;
    private String position="";
    private AlertDialog confirmation;

    CloudPage(Context c,CloudSession session,Supplier<String> account,Runnable openSettings,Consumer<Boolean> expanded) {
        super(c); this.session=session; this.account=account; this.expanded=expanded; poll=session::poll;
        setOrientation(VERTICAL);
        LinearLayout bar=Ui.row(c); Ui.pad(bar,8,0,8,4); addView(bar);
        back=new IconView(c,IconView.BACK,text(R.string.back),v -> back()); bar.addView(back,Ui.size(c,48,48));
        LinearLayout names=Ui.column(c); Ui.pad(names,8,4,6,4); bar.addView(names,new LayoutParams(0,-2,1));
        title=Ui.bold(c,"",17,Ui.INK); subtitle=Ui.caption(c,"");
        for(TextView line:new TextView[]{title,subtitle}) { line.setSingleLine(); line.setEllipsize(TextUtils.TruncateAt.END); names.addView(line); }
        rename=new IconView(c,IconView.COMPOSE,text(R.string.cloud_rename),v -> {
            Chat selected=session.thread;
            if(session.canRename()) confirmation=AgentDialogs.rename(c,R.string.cloud_rename,name(selected),s -> session.rename(selected,s));
        });
        bar.addView(rename,Ui.size(c,48,48));
        refresh=new IconView(c,IconView.REFRESH,text(R.string.refresh),v -> session.refresh()); bar.addView(refresh,Ui.size(c,48,48));
        create=new IconView(c,IconView.COMPOSE,text(R.string.new_chat),v -> session.open(null)); create.color(Ui.ACCENT); bar.addView(create,Ui.size(c,48,48));
        note=Ui.caption(c,""); Ui.pad(note,16,2,16,8); addView(note);
        settings=Ui.button(c,text(R.string.settings),false,v -> openSettings.run()); addView(settings,inset(c,44));
        LinearLayout pages=Ui.row(c); Ui.pad(pages,12,0,12,0); addView(pages);
        first=Ui.button(c,"",false,v -> session.newest()); more=Ui.button(c,"",false,v -> session.more());
        for(Button b:new Button[]{first,more}) { b.setTextSize(13); Ui.pad(b,6,0,6,0); pages.addView(b,new LayoutParams(0,Ui.dp(c,40),1)); }
        list=new ListView(c); list.setDivider(null); list.setSelector(android.R.color.transparent); list.setAdapter(rows);
        addView(list,new LayoutParams(-1,0,1));
        status=Ui.text(c,"",13,Ui.MUTED); Ui.pad(status,16,6,16,6); addView(status);
        retry=Ui.button(c,text(R.string.retry),false,v -> confirmRetry()); addView(retry,inset(c,44));
        input=Composer.editor(c); composer=new Composer(input,null,null,() -> { hideKeyboard(); session.send(); }); addView(composer);
        send=composer.send;
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) { }
            public void onTextChanged(CharSequence s,int start,int before,int count) { }
            public void afterTextChanged(Editable e) {
                if(!binding && active && session.editable()) { session.draft=e.toString(); sendState(); }
            }
        });
    }
    private static LayoutParams inset(Context c,int height) {
        LayoutParams p=Ui.size(c,-1,height); p.setMargins(Ui.dp(c,16),0,Ui.dp(c,16),Ui.dp(c,6)); return p;
    }
    void active(boolean on) {
        if(active==on) return;
        active=on;
        if(on) session.attach(observer);
        else {
            session.detach(observer); removeCallbacks(poll); dismiss();
            // Don't leave data from one account in a hidden view while switching accounts.
            rows.page=null; rows.notifyDataSetInvalidated(); input.setText(""); title.setText(""); subtitle.setText("");
        }
    }
    private void hideKeyboard() {
        getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        input.clearFocus();
    }
    private void dismiss() { if(confirmation!=null) { confirmation.dismiss(); confirmation=null; } }
    boolean back() {
        if(!active || session.access!=CloudSession.Access.READY || !session.inChat) return false;
        hideKeyboard();
        if(!session.sending() && session.pending()==null && !session.draft.trim().isEmpty()) {
            confirmation=new ThemeDialog(getContext()).setTitle(text(R.string.cloud_discard))
                .setNegativeButton(text(R.string.cancel),null).setPositiveButton(text(R.string.th_discard_yes),(d,w) -> session.back()).show();
            return true;
        }
        return session.back();
    }
    private void confirmRetry() {
        CloudSession.Pending pending=session.pending();
        if(session.canRelease()) {
            confirmation=new ThemeDialog(getContext()).setTitle(text(R.string.turn_recover)).setMessage(text(R.string.turn_recover_note))
                .setNegativeButton(text(R.string.cancel),null).setPositiveButton(text(R.string.turn_recover),(d,w) -> session.release(pending)).show();
            return;
        }
        confirmation=new ThemeDialog(getContext()).setTitle(text(R.string.retry)).setMessage(text(R.string.cloud_retry_confirm))
            .setNegativeButton(text(R.string.cancel),null).setPositiveButton(text(R.string.retry),(d,w) -> session.retry(pending)).show();
    }
    private static void enable(View view,boolean on) { view.setEnabled(on); view.setAlpha(on?1f:.45f); }
    private void sendState() {
        composer.ready(session.sendable());
        input.setHint(text(session.steering()?R.string.live_send:R.string.message));
        send.setContentDescription(text(session.steering()?R.string.live_send:R.string.send_message));
        if(session.editable() && session.tooLong()) input.setError(text(R.string.a_message_is_limited_to_60_000_characters));
        else if(input.getError()!=null) input.setError(null);
    }
    private void render() {
        if(!active) return;
        removeCallbacks(poll);
        boolean ready=session.access==CloudSession.Access.READY,chat=ready && session.inChat;
        if(!chat) dismiss();
        expanded.accept(chat);
        back.setVisibility(chat?VISIBLE:GONE); enable(back,!session.sending());
        create.setVisibility(session.canCreate()?VISIBLE:GONE);
        rename.setVisibility(session.canRename()?VISIBLE:GONE);
        refresh.setVisibility(ready && (!chat || session.thread!=null)?VISIBLE:GONE); enable(refresh,!session.loading());
        title.setText(!chat?text(R.string.cloud_name):session.thread==null?text(R.string.new_chat):name(session.thread));
        subtitle.setText(!ready?"":(chat?text(R.string.cloud_name)+" · ":"")+account.get());
        subtitle.setVisibility(ready?VISIBLE:GONE);
        int hint=hint(); note.setVisibility(hint==0?GONE:VISIBLE); note.setText(hint==0?"":text(hint));
        settings.setVisibility(session.access==CloudSession.Access.SIGN_IN || ready && session.error==16?VISIBLE:GONE);
        first.setVisibility(ready && session.older()?VISIBLE:GONE); first.setText(text(chat?R.string.latest:R.string.cloud_first));
        more.setVisibility(ready && !session.next().isEmpty()?VISIBLE:GONE); more.setText(text(chat?R.string.cloud_earlier:R.string.ag_more));
        enable(more,!session.loading()); enable(first,!session.loading());
        showPage(!ready?null:chat?session.items:session.chats);
        String info=ready?state():""; status.setText(info); status.setVisibility(info.isEmpty()?GONE:VISIBLE);
        status.setTextColor(session.error!=0 || session.unknown()?Ui.DANGER:Ui.MUTED);
        retry.setVisibility(session.canRetry() || session.canRelease()?VISIBLE:GONE);
        retry.setText(text(session.canRelease()?R.string.turn_recover:R.string.retry));
        binding=true;
        String draft=chat?session.draft:"";
        if(!TextUtils.equals(input.getText(),draft)) { input.setText(draft); input.setSelection(input.length()); }
        input.setEnabled(session.editable()); binding=false;
        composer.setVisibility(session.writable() && !session.older()?VISIBLE:GONE); sendState();
        if(session.shouldPoll()) postDelayed(poll,CloudSession.POLL_MS);
    }
    private int hint() {
        switch(session.access) {
            case UNSUPPORTED: return R.string.cloud_platform;
            case SIGN_IN: return R.string.connect_chatgpt_first;
            case WAITING: return R.string.loading;
            default: break;
        }
        if(!session.inChat) return session.chats!=null && session.chats.rows.isEmpty()?R.string.cloud_empty:R.string.cloud_intro;
        if(session.thread==null) return R.string.cloud_new_note;
        if(!session.writable()) return R.string.cloud_read_only;
        if(session.items!=null && session.items.rows.isEmpty()) return R.string.cloud_no_text;
        return 0;
    }
    private String state() {
        if(session.sending()) return text(R.string.sending);
        String fault=session.error==0?"":text(error(session.error))+(session.error>0?" ("+session.error+")":"");
        if(session.unknown()) return (fault.isEmpty()?"":fault+"\n")+text(session.canRetry()?R.string.cloud_check:R.string.cloud_unknown);
        if(!fault.isEmpty()) return fault;
        if(session.running() && !session.older()) return text(R.string.running_3);
        if(session.pending()!=null) return text(session.shouldPoll() || session.loading()?R.string.cloud_admitted:R.string.cloud_wait);
        if(session.loading()) return text(R.string.loading);
        if(session.latest!=null && !session.older()) {
            if(session.latest.interrupted) return text(R.string.interrupted);
            if(session.latest.failed) return text(R.string.error_2);
        }
        return "";
    }
    private static int error(int code) {
        switch(code) {
            case CloudSession.UPDATING: return R.string.wait_for_the_app_build_update_to_finish;
            case CloudWire.Failure.PLATFORM: return R.string.cloud_platform;
            case CloudWire.Failure.SIZE: return R.string.cloud_large;
            case CloudWire.Failure.PROTOCOL: return R.string.cloud_format;
            case CloudWire.Failure.NETWORK: case 4: case 14: return R.string.cloud_error;
            case 7: case 12: return R.string.cloud_unavailable;
            case 8: return R.string.cloud_limit;
            case 5: return R.string.cloud_missing;
            case 16: return R.string.sign_in_expired_reconnect_chatgpt;
            default: return R.string.cloud_rpc;
        }
    }
    private String name(Chat chat) {
        String name=ConversationsPage.plain(ChatStore.shortText(session.displayName(chat),96));
        if(!name.isEmpty()) return name;
        return text(R.string.cloud_name)+" · "+chat.id.substring(Math.max(0,chat.id.length()-6));
    }
    private static String preview(Chat chat) {
        return ConversationsPage.plain(chat.preview.substring(0,Math.min(chat.preview.length(),480)));
    }
    private void showPage(Page<?> page) {
        if(rows.page==page) { if(page!=null && !session.inChat) rows.notifyDataSetChanged(); return; }
        boolean follow=rows.page==null || !list.canScrollVertically(1);
        boolean moved=rows.page==null || page==null || !position.equals(session.position());
        position=session.position();
        if(!session.inChat) dates=new ThreadRow.Dates();
        rows.page=page; rows.notifyDataSetChanged();
        if(rows.getCount()>0 && (moved || follow && session.inChat)) list.setSelection(session.inChat?rows.getCount()-1:0);
    }
    private final class Rows extends BaseAdapter {
        Page<?> page;
        public int getCount() { return page==null?0:page.rows.size(); }
        public Object getItem(int n) { return page.rows.get(n); }
        public long getItemId(int n) { return n>=0 && n<getCount()?n:AdapterView.INVALID_ROW_ID; }
        public View getView(int n,View recycled,ViewGroup parent) {
            Object row=getItem(n);
            if(recycled!=null && recycled.getTag()==row && row instanceof Message) return recycled;
            Context c=getContext();
            if(row instanceof Chat) {
                Chat chat=(Chat)row; session.resolve(chat);
                ThreadRow view=recycled instanceof ThreadRow?(ThreadRow)recycled:new ThreadRow(c,false);
                int group=dates.group(chat.updated,false);
                if(n>0 && dates.group(((Chat)getItem(n-1)).updated,false)==group) group=0;
                String detail=chat.name.isEmpty() || chat.preview.isEmpty()?chat.model:preview(chat);
                view.bind(name(chat),detail,group,dates.stamp(chat.updated),false,false,0,Ui.MUTED);
                view.content.setOnClickListener(v -> session.open(chat)); return view;
            }
            LinearLayout frame=Ui.column(c); frame.setGravity(Gravity.CENTER_HORIZONTAL); frame.setTag(row);
            LinearLayout body=Ui.bounded(c); Ui.pad(body,0,6,0,8); frame.addView(body);
            Message m=(Message)row;
            MessageFrame surface=new MessageFrame(c,m.user,text(R.string.cloud_name),null); body.addView(surface);
            if(m.user) surface.setContentDescription(text(R.string.cloud_you));
            LinearLayout card=surface.body;
            if(!m.user && m.text.length()<=TEXT_CHUNK) {
                LinearLayout markdown=Ui.column(c); card.addView(markdown); MarkdownView.update(markdown,m.text,null,false);
            } else plain(card,m.text,0);
            if(m.hasOther) card.addView(Ui.caption(c,text(R.string.cloud_other)));
            return frame;
        }
    }
    // Bound layout and Markdown work for unusually long history items. Don't silently trim text.
    private static final int TEXT_CHUNK=12000;
    private static void plain(LinearLayout card,String source,int start) {
        Context c=card.getContext(); int end=Math.min(source.length(),start+TEXT_CHUNK);
        if(end<source.length() && Character.isLowSurrogate(source.charAt(end))) end--;
        card.addView(MessageFrame.plain(c,source.substring(start,end)));
        if(end<source.length()) {
            int next=end;
            card.addView(Ui.button(c,text(R.string.cloud_expand),false,v -> { card.removeView(v); plain(card,source,next); }),Ui.size(c,-1,48));
        }
    }
}
