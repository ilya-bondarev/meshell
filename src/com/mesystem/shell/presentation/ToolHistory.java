package com.mesystem.shell;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** A read-only inspector. Selection follows the message and action, never a position in the filtered list. */
final class ToolHistory extends Dialog {
    private final Context c;
    private final long scope;
    private final TextView title,empty;
    private final EditText search;
    private final LinearLayout browser;
    private final Button all,issues;
    private final ListView list;
    private final Calls adapter=new Calls();
    private final List<ActionLog.Entry> source=new ArrayList<>(),visible=new ArrayList<>();
    private final SimpleDateFormat clock=new SimpleDateFormat("d MMM · HH:mm:ss",Language.locale());
    private final Inspector inspector;
    private ActionLog.Entry selected;
    private boolean problems;

    private static String t(int key) { return Language.text(key); }
    private static String fmt(int key,Object... args) { return String.format(Language.locale(),t(key),args); }
    private static String label(ActionLog.Entry call) {
        switch(call.name) {
            case "agent_group": case "agent_spawn": return t(R.string.team_start);
            case "agent_join_all": case "agent_join": return t(R.string.team_join);
            case "agent_status": case "agent_list": return t(R.string.ag_team);
            case "agent_cancel": return t(R.string.stop_agent_task);
            case "run_shell": return t(R.string.tool_run);
            case "read_file": return t(R.string.tool_read);
            case TurnTools.ATTACHMENT: return t(R.string.tool_attachment);
            case TurnTools.MEDIA: return t(R.string.tool_media);
            case "write_file": return t(R.string.tool_write);
            case "replace_text": return t(R.string.tool_edit);
            case "list_dir": return t(R.string.tool_dir);
            case TurnTools.PLAN: return t(R.string.turn_plan);
            case TurnTools.ASK: return t(R.string.turn_question);
            case "read_tool_result": return t(R.string.tool_evidence);
            case "environment_info": return t(R.string.tool_env);
            case "device_screenshot": return t(R.string.tool_screen);
            case "device_ui": return t(R.string.tool_ui);
            case "module_run": return t(R.string.tool_module);
            case "": return t(R.string.tool_missing);
            default: return call.name;
        }
    }
    private static int status(ActionLog.Status state) {
        switch(state) {
            case ACTIVE: return R.string.tool_active;
            case DONE: return R.string.completed;
            case ERROR: return R.string.error_2;
            case STOPPED: return R.string.stopped;
            case DAMAGED: return R.string.tool_missing;
            default: return R.string.tool_unknown;
        }
    }
    private static int color(ActionLog.Status state) {
        switch(state) {
            case ACTIVE: return Ui.ACCENT;
            case DONE: return Ui.GOOD;
            case ERROR: case DAMAGED: return Ui.DANGER;
            default: return Ui.WARN;
        }
    }
    private static String timing(ActionLog.Entry call) {
        String value=t(status(call.status));
        if(call.elapsed>=0) value+=" · "+(call.elapsed<1000?fmt(R.string.tool_ms,call.elapsed):fmt(R.string.tool_s,String.format(Language.locale(),"%.1f",call.elapsed/1000.0)));
        return value;
    }
    static void summary(TextView row,ActionLog.Journal journal) {
        if(journal.calls.isEmpty()) { row.setVisibility(View.GONE); return; }
        ActionLog.Entry last=journal.calls.get(journal.calls.size()-1);
        boolean running=last.status==ActionLog.Status.ACTIVE;
        int tint=running?Ui.ACCENT:journal.issues>0?Ui.WARN:Ui.MUTED;
        String head=fmt(R.string.tool_calls,journal.calls.size());
        if(journal.issues>0) head+="  ·  "+fmt(R.string.tool_problems,journal.issues);
        String detail=label(last)+" · "+timing(last);
        if(running && !last.hint.isEmpty()) detail+="\n"+last.hint;
        android.text.SpannableString text=new android.text.SpannableString(head+"\n"+detail);
        text.setSpan(new android.text.style.ForegroundColorSpan(tint),0,head.length(),0);
        text.setSpan(new android.text.style.RelativeSizeSpan(.91f),head.length()+1,text.length(),0);
        row.setText(text); row.setVisibility(View.VISIBLE);
        IconView.decorate(row,running?IconView.PLAY:IconView.HISTORY,IconView.CHEVRON,18,tint);
    }

    ToolHistory(Context context,long message) {
        super(context,Themes.current.day()?R.style.MeShellDay:R.style.MeShellTheme);
        c=context; scope=message;
        getWindow().setStatusBarColor(Ui.BG); getWindow().setNavigationBarColor(Ui.BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        FrameLayout root=new FrameLayout(c); root.setBackgroundColor(Ui.BG);
        LinearLayout body=Ui.bounded(c); root.addView(body,Ui.centred(-1)); Ui.pad(body,12,4,12,8);
        LinearLayout header=Ui.row(c);
        header.addView(new IconView(c,IconView.BACK,t(R.string.back),v -> onBackPressed()),Ui.size(c,48,48));
        title=Ui.bold(c,heading(),20,Ui.INK); title.setAccessibilityHeading(true); title.setSingleLine(); title.setEllipsize(TextUtils.TruncateAt.END);
        Ui.pad(title,6,0,4,0); header.addView(title,new LinearLayout.LayoutParams(0,-2,1)); body.addView(header);
        browser=Ui.column(c); body.addView(browser,new LinearLayout.LayoutParams(-1,0,1));
        Ui.gap(browser,6); search=Ui.input(c,t(R.string.tool_search),false); search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        browser.addView(Ui.searchBox(c,search)); Ui.gap(browser,8);
        all=Ui.button(c,"",false,v -> filter(false)); issues=Ui.button(c,"",false,v -> filter(true)); all.setTextSize(13); issues.setTextSize(13);
        browser.addView(Ui.tabs(c,all,issues),Ui.size(c,-1,48)); Ui.gap(browser,8);
        FrameLayout area=new FrameLayout(c); browser.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        empty=Ui.text(c,"",14,Ui.MUTED); empty.setGravity(Gravity.CENTER); area.addView(empty);
        list=new ListView(c); list.setDivider(null); list.setDividerHeight(Ui.dp(c,8)); list.setAdapter(adapter); list.setEmptyView(empty);
        list.setSelector(new android.graphics.drawable.ColorDrawable(0)); list.setOnItemClickListener((a,v,index,id) -> inspect(visible.get(index)));
        area.addView(list); Ui.onQuery(search,() -> filter(problems));
        inspector=new Inspector(); body.addView(inspector.panel,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root); getWindow().setLayout(-1,-1);
    }
    private String heading() { return t(scope==0?R.string.tool_history:R.string.tool_current); }
    private void filter(boolean onlyIssues) { problems=onlyIssues; render(); list.setSelection(0); }
    private void render() {
        String query=search.getText().toString().trim().toLowerCase(Language.locale()); visible.clear(); int count=0,bad=0;
        for(ActionLog.Entry entry:source) {
            if(!entry.matches(query) && !label(entry).toLowerCase(Language.locale()).contains(query)) continue;
            count++; if(entry.issue()) bad++;
            if(!problems || entry.issue()) visible.add(entry);
        }
        all.setText(t(R.string.tool_all)+" · "+count); issues.setText(t(R.string.tool_issues)+" · "+bad);
        Ui.selected(all,!problems); Ui.selected(issues,problems);
        empty.setText(t(source.isEmpty()?R.string.tool_empty:R.string.no_results)); adapter.notifyDataSetChanged();
    }
    void update(List<ActionLog.Journal> journals) {
        ActionLog.Entry keep=null; source.clear();
        for(int i=journals.size()-1;i>=0;i--) {
            ActionLog.Journal journal=journals.get(i); if(scope!=0 && journal.message!=scope) continue;
            for(int j=journal.calls.size()-1;j>=0;j--) {
                ActionLog.Entry call=journal.calls.get(j); source.add(call);
                if(selected!=null && selected.journal.message==journal.message && selected.index==call.index) keep=call;
            }
        }
        render();
        if(selected!=null && keep==null) onBackPressed();
        else if(keep!=null && selected!=keep) {
            selected=keep; title.setText(label(keep)); inspector.bind(keep,false);
        }
    }
    private void inspect(ActionLog.Entry entry) {
        c.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0); search.clearFocus();
        selected=entry; title.setText(label(entry)); browser.setVisibility(View.GONE);
        inspector.panel.setVisibility(View.VISIBLE); inspector.bind(entry,true);
    }
    @Override public void onBackPressed() {
        if(selected==null) { dismiss(); return; }
        selected=null; title.setText(heading()); inspector.clear(); browser.setVisibility(View.VISIBLE);
    }
    private final class Calls extends BaseAdapter {
        @Override public int getCount() { return visible.size(); }
        @Override public ActionLog.Entry getItem(int position) { return visible.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public View getView(int position,View recycled,ViewGroup parent) {
            Row row=recycled==null?new Row():(Row)recycled.getTag(); row.bind(getItem(position)); return row.box;
        }
    }
    private String stamp(ActionLog.Entry call) { return call.started>0?clock.format(new Date(call.started)):""; }
    private final class Row {
        final LinearLayout box=Ui.column(c);
        final TextView name=Ui.bold(c,"",15,Ui.INK),hint=Ui.text(c,"",13,Ui.MUTED),info=Ui.caption(c,""),number=Ui.caption(c,"");
        Row() {
            box.setTag(this); Ui.pad(box,14,12,14,12); box.setBackground(Ui.ripple(c,Ui.shape(c,Ui.PANEL,16,0),16));
            number.setTextColor(Ui.FAINT); box.addView(number); Ui.gap(box,6);
            name.setSingleLine(true); name.setEllipsize(TextUtils.TruncateAt.END); box.addView(name);
            hint.setTypeface(Typeface.MONOSPACE); hint.setMaxLines(2); hint.setEllipsize(TextUtils.TruncateAt.END); Ui.pad(hint,0,6,0,0); box.addView(hint);
            Ui.gap(box,8); box.addView(info);
        }
        void bind(ActionLog.Entry call) {
            number.setText(fmt(R.string.tool_number,call.journal.message,call.index+1)+(call.started>0?"  ·  "+stamp(call):""));
            name.setText(label(call)); IconView.decorate(name,0,IconView.CHEVRON,16,Ui.FAINT);
            hint.setText(call.hint); hint.setVisibility(call.hint.isEmpty()?View.GONE:View.VISIBLE);
            info.setText(timing(call)); info.setTextColor(color(call.status));
        }
    }
    private final class Inspector {
        final LinearLayout panel=Ui.column(c),paging=Ui.row(c);
        final ScrollView scroll=new ScrollView(c);
        final TextView info=Ui.caption(c,""),state=Ui.bold(c,"",13,Ui.ACCENT),content=Ui.text(c,"",13,Ui.INK),count=Ui.caption(c,"");
        final Button result=Ui.button(c,t(R.string.tool_result),false,v -> part(0)),args=Ui.button(c,t(R.string.tool_args),false,v -> part(1)),raw=Ui.button(c,t(R.string.tool_raw),false,v -> part(2));
        final IconView before,after,copy;
        ActionLog.Detail detail;
        List<String> pages;
        int part,page;
        Inspector() {
            panel.setVisibility(View.GONE); Ui.pad(info,6,6,6,0); panel.addView(info); Ui.pad(state,6,6,6,12); panel.addView(state);
            result.setTextSize(13); args.setTextSize(13); raw.setTextSize(13); panel.addView(Ui.tabs(c,result,args,raw),Ui.size(c,-1,48)); Ui.gap(panel,8);
            content.setTypeface(Typeface.MONOSPACE); content.setTextIsSelectable(true); content.setLineSpacing(Ui.dp(c,3),1); Ui.pad(content,12,12,12,12);
            scroll.setBackground(Ui.shape(c,Ui.PANEL,14,0)); scroll.addView(content); panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            before=new IconView(c,IconView.LEFT,t(R.string.tool_older),v -> showPage(page-1)); after=new IconView(c,IconView.RIGHT,t(R.string.tool_newer),v -> showPage(page+1));
            count.setGravity(Gravity.CENTER); paging.addView(before,Ui.size(c,48,48)); paging.addView(count,new LinearLayout.LayoutParams(0,-2,1)); paging.addView(after,Ui.size(c,48,48));
            copy=new IconView(c,IconView.COPY,t(R.string.tool_copy_part),v -> {
                c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("MeShell",pages.get(page)));
                AgentDialogs.toast(c,t(R.string.copied));
            }); paging.addView(copy,Ui.size(c,48,48)); panel.addView(paging);
        }
        void clear() { panel.setVisibility(View.GONE); detail=null; pages=null; content.setText(""); }
        void bind(ActionLog.Entry call,boolean reset) {
            String previous=reset?null:value(part);
            detail=call.detail(); info.setText(call.name+(call.started>0?" · "+stamp(call):""));
            String text=timing(call);
            if(detail.exit!=null) text+=" · "+fmt(R.string.tool_exit,detail.exit);
            if(detail.timedOut) text+=" · "+t(R.string.tool_timeout);
            if(detail.truncated) text+="\n"+t(R.string.tool_truncated);
            state.setText(text); state.setTextColor(color(call.status));
            // A new call appended to this answer must not reset the page of a previous call.
            if(reset || previous.isEmpty() || !previous.equals(value(part))) part(reset?0:part);
        }
        private String value(int which) { return which==0?detail.result:which==1?detail.arguments:detail.raw; }
        void part(int which) {
            part=which; Ui.selected(result,which==0); Ui.selected(args,which==1); Ui.selected(raw,which==2);
            pages=ActionLog.Detail.pages(value(which)); showPage(0);
        }
        void showPage(int index) {
            if(index<0 || index>=pages.size()) return;
            page=index; String data=pages.get(page); copy.setEnabled(!data.isEmpty()); copy.setAlpha(copy.isEnabled()?1:.4f);
            content.setText(data.isEmpty()?t(part!=1 && selected.status==ActionLog.Status.ACTIVE?R.string.tool_no_result:R.string.no_details):data);
            count.setText((page+1)+" / "+pages.size()); before.setEnabled(page>0); after.setEnabled(page+1<pages.size());
            before.setAlpha(before.isEnabled()?1:.4f); after.setAlpha(after.isEnabled()?1:.4f); scroll.scrollTo(0,0);
        }
    }
}
