package com.mesystem.shell;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Calendar;
import java.util.function.Consumer;

final class HomePage extends ScrollView {
    private final FoxView fox;
    private final TextView greeting,presenceLabel,mood,moodDetail,resumeTitle,taskTitle,taskState;
    private TextView terminalCaption;
    private final View presenceDot;
    private final Button primary;
    private final LinearLayout resume,task;
    private final QuotaCard quota;
    private final IconView taskIcon,stop;
    private IconView terminalIcon;
    private long revision=-1; private boolean hasThread,failed;
    private boolean wasBusy;

    HomePage(Context c,ChatEngine engine,Runnable openChat,Runnable newChat,Runnable account,Runnable settings,WorkspaceLayout layout,Consumer<WorkspaceLayout.Entry> open) {
        super(c); setFillViewport(true); setVerticalScrollBarEnabled(false);
        LinearLayout body=Ui.bounded(c); Ui.pad(body,18,16,18,24); addView(body,Ui.centred(-2));

        LinearLayout header=Ui.row(c); LinearLayout names=Ui.column(c);
        greeting=Ui.text(c,"",12,Ui.MUTED); names.addView(greeting); Ui.gap(names,4);
        names.addView(Ui.pageTitle(c,"MeShell")); header.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout presence=Ui.row(c); Ui.pad(presence,10,0,12,0); Ui.pressable(presence,Ui.PANEL,999,0);
        presenceDot=new View(c); presence.addView(presenceDot,Ui.size(c,8,8));
        presenceLabel=Ui.bold(c,"",12,Ui.INK); Ui.pad(presenceLabel,7,0,0,0); presence.addView(presenceLabel);
        presence.setOnClickListener(v -> account.run()); header.addView(presence,Ui.size(c,-2,48));
        IconView gear=new IconView(c,IconView.SETTINGS,Language.text(R.string.settings),v -> settings.run()); gear.color(Ui.MUTED);
        LinearLayout.LayoutParams gp=Ui.size(c,48,48); gp.leftMargin=Ui.dp(c,4); header.addView(gear,gp); body.addView(header); Ui.gap(body,16);

        LinearLayout hero=Ui.card(c); Ui.pad(hero,18,12,18,12);
        android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TR_BL,new int[]{Ui.HERO_GLOW,Ui.PANEL,Ui.PANEL});
        surface.setCornerRadius(Ui.dp(c,Themes.current.corner(24))); hero.setBackground(surface);
        LinearLayout scene=Ui.row(c),summary=Ui.column(c);
        TextView eyebrow=Ui.bold(c,Language.text(R.string.assistant_label).toUpperCase(Language.locale()),11,Ui.ACCENT);
        eyebrow.setLetterSpacing(.09f); summary.addView(eyebrow); Ui.gap(summary,6);
        mood=Ui.bold(c,"",24,Ui.INK); summary.addView(mood);
        moodDetail=Ui.caption(c,""); moodDetail.setMaxLines(2); moodDetail.setEllipsize(TextUtils.TruncateAt.END); Ui.pad(moodDetail,0,5,0,0); summary.addView(moodDetail);
        scene.addView(summary,new LinearLayout.LayoutParams(0,-2,1)); fox=new FoxView(c,true);
        boolean narrow=c.getResources().getConfiguration().screenWidthDp<380 || c.getResources().getConfiguration().fontScale>1.15f;
        scene.addView(fox,narrow?Ui.size(c,80,88):new LinearLayout.LayoutParams(0,Ui.dp(c,106),.92f)); hero.addView(scene); Ui.gap(hero,6);
        primary=Ui.button(c,"",true,v -> { if(engine.authenticated) newChat.run(); else account.run(); });
        primary.setGravity(Gravity.START|Gravity.CENTER_VERTICAL); IconView.decorate(primary,IconView.CHAT,IconView.CHEVRON,18,Ui.BG);
        Ui.pad(primary,16,10,16,10); hero.addView(primary,Ui.size(c,-1,-2));
        resume=Ui.row(c); Ui.pad(resume,8,0,0,0); Ui.pressable(resume,0x00000000,12,0);
        IconView chatGlyph=new IconView(c,IconView.CHAT,null,null); chatGlyph.color(Ui.ACCENT); resume.addView(chatGlyph,Ui.size(c,22,44));
        LinearLayout resumeText=Ui.column(c); Ui.pad(resumeText,10,0,6,0);
        resumeText.addView(Ui.text(c,Language.text(R.string.continue_chat),11,Ui.MUTED)); Ui.gap(resumeText,4);
        resumeTitle=Ui.bold(c,"",15,Ui.INK); resumeTitle.setSingleLine(true); resumeTitle.setEllipsize(TextUtils.TruncateAt.END); resumeText.addView(resumeTitle);
        resume.addView(resumeText,new LinearLayout.LayoutParams(0,-2,1));
        IconView next=new IconView(c,IconView.CHEVRON,null,null); next.color(Ui.FAINT); next.glyphSize(18); resume.addView(next,Ui.size(c,22,44));
        resume.setOnClickListener(v -> openChat.run());
        LinearLayout.LayoutParams rp=Ui.size(c,-1,-2); resume.setMinimumHeight(Ui.dp(c,52)); rp.topMargin=Ui.dp(c,4); hero.addView(resume,rp);


        task=Ui.row(c); Ui.pad(task,14,8,6,8); Ui.pressable(task,Ui.PANEL,18,0);
        taskIcon=new IconView(c,IconView.HISTORY,null,null); task.addView(taskIcon,Ui.size(c,28,40));
        LinearLayout taskText=Ui.column(c); Ui.pad(taskText,10,0,6,0);
        taskTitle=Ui.bold(c,"",14,Ui.INK); taskTitle.setSingleLine(true); taskTitle.setEllipsize(TextUtils.TruncateAt.END); taskText.addView(taskTitle); Ui.gap(taskText,4);
        taskState=Ui.text(c,"",12,Ui.MUTED); taskState.setMaxLines(2); taskState.setEllipsize(TextUtils.TruncateAt.END); taskText.addView(taskState);
        task.addView(taskText,new LinearLayout.LayoutParams(0,-2,1));
        stop=new IconView(c,IconView.STOP,Language.text(R.string.stop_agent_task),v -> AgentDialogs.tasks(c,engine,openChat)); stop.color(Ui.DANGER); task.addView(stop,Ui.size(c,48,48));
        task.setOnClickListener(v -> { if(engine.busy) AgentDialogs.tasks(c,engine,openChat); else if(engine.taskThread>0) engine.openTask(openChat); });
        quota=layout.home.contains(WorkspaceLayout.QUOTA)?new QuotaCard(c,engine::refreshLimits):null;
        Ui.Grid grid=null;
        for(String key:layout.home) {
            WorkspaceLayout.Entry item=layout.choices.get(key);
            if(item.widget()) {
                grid=null;
                View widget=key.equals(WorkspaceLayout.HERO)?hero:key.equals(WorkspaceLayout.TASK)?task:quota;
                LinearLayout.LayoutParams lp=Ui.size(c,-1,-2); lp.bottomMargin=Ui.dp(c,12); body.addView(widget,lp);
                continue;
            }
            if(grid==null) {
                grid=new Ui.Grid(c,115,9,layout.columns);
                LinearLayout.LayoutParams lp=Ui.size(c,-1,-2); lp.bottomMargin=Ui.dp(c,12); body.addView(grid,lp);
            }
            String note=item.note;
            if(item.key.equals(WorkspaceLayout.MODULES)) note=Language.text(R.string.tools_2);
            LinearLayout tile=tile(grid,item.icon,item.color,item.label,note,() -> open.accept(item));
            TextView caption=(TextView)tile.getChildAt(tile.getChildCount()-1);
            if(item.key.equals(WorkspaceLayout.SHELL)) {
                terminalIcon=(IconView)((LinearLayout)tile.getChildAt(0)).getChildAt(0); terminalCaption=caption;
            } else if(note.isEmpty()) caption.setVisibility(GONE);
        }
        if(layout.home.isEmpty()) body.addView(Ui.button(c,Language.text(R.string.ws_layout),true,v -> new LayoutEditor(c,engine).show()));
    }

    private LinearLayout tile(Ui.Grid grid,int icon,int color,String label,String note,Runnable action) {
        Context c=getContext(); LinearLayout tile=Ui.column(c); Ui.pad(tile,14,13,14,14); Ui.pressable(tile,Themes.blend(Themes.current.panel,color,.075f),19,Ui.wash(color,42));
        LinearLayout top=Ui.row(c); top.addView(Ui.badge(c,icon,color,18),Ui.size(c,30,30));
        top.addView(new View(c),new LinearLayout.LayoutParams(0,1,1));
        IconView arrow=new IconView(c,IconView.CHEVRON,null,null); arrow.glyphSize(13); arrow.color(Ui.FAINT); top.addView(arrow,Ui.size(c,16,20));
        tile.addView(top); Ui.gap(tile,9);
        tile.addView(Ui.bold(c,label,15,Ui.INK)); Ui.gap(tile,5);
        TextView caption=Ui.text(c,note,12,Ui.MUTED); caption.setMaxLines(2); tile.addView(caption);
        tile.setContentDescription(label); tile.setOnClickListener(v -> action.run()); grid.addView(tile); return tile;
    }

    private static String greeting() {
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return hour>=5 && hour<12?Language.text(R.string.good_morning):hour>=12 && hour<17?Language.text(R.string.good_afternoon):hour>=17 && hour<23?Language.text(R.string.good_evening):Language.text(R.string.good_night);
    }

    void refresh(ChatEngine chat,boolean shell) {
        greeting.setText(greeting());
        presenceDot.setBackground(Ui.shape(getContext(),chat.authenticated?Ui.GOOD:Ui.WARN,10,0));
        presenceLabel.setText(chat.authenticated?"ChatGPT":Language.text(R.string.sign_in));
        ((View)presenceLabel.getParent()).setContentDescription(chat.authenticated?Language.text(R.string.chatgpt_connected_account):Language.text(R.string.sign_in_to_chatgpt));
        int state=!chat.authenticated?FoxView.SLEEPING:chat.busy?FoxView.THINKING:!chat.error.isEmpty()?FoxView.ALERT:FoxView.IDLE;
        fox.mood(state); if(wasBusy && !chat.busy) fox.cheer(); wasBusy=chat.busy;
        switch(state) {
            case FoxView.SLEEPING: mood.setText(Language.text(R.string.not_signed_in)); moodDetail.setText(""); break;
            case FoxView.THINKING: mood.setText(chat.activeTasks().size()>1?Language.text(R.string.tasks_running):Language.text(R.string.task_running)); moodDetail.setText(chat.phase); break;
            case FoxView.ALERT: mood.setText(Language.text(R.string.something_went_wrong)); moodDetail.setText(chat.error); break;
            default: mood.setText(Language.text(R.string.ready)); moodDetail.setText("");
        }
        moodDetail.setVisibility(moodDetail.length()==0?GONE:VISIBLE);
        moodDetail.setOnClickListener(state==FoxView.ALERT?v -> new ThemeDialog(getContext()).setTitle(Language.text(R.string.error_2)).setMessage(chat.error)
            .setPositiveButton(Language.text(R.string.ok),(d,w) -> chat.clearError()).show():null);
        primary.setText(chat.authenticated?Language.text(R.string.new_chat):Language.text(R.string.connect_chatgpt));
        primary.setContentDescription(chat.authenticated?Language.text(R.string.start_chat):Language.text(R.string.connect_chatgpt));
        if(chat.managementRevision()!=revision) {
            revision=chat.managementRevision(); hasThread=chat.hasConversation(); failed=chat.lastTaskFailed();
        }
        resume.setVisibility(hasThread?VISIBLE:GONE); resumeTitle.setText(chat.threadTitle);

        // A finished task in the open conversation is already covered by the resume action.
        boolean duplicate=hasThread && !failed && chat.taskThread==chat.threadId();
        boolean showTask=chat.busy || (!chat.taskTitle.isEmpty() && !duplicate); task.setVisibility(showTask?VISIBLE:GONE);
        if(chat.busy) {
            int count=chat.activeTasks().size();
            taskTitle.setText(count>1?Language.text(R.string.active_tasks)+count:chat.taskTitle.isEmpty()?Language.text(R.string.agent_running):chat.taskTitle);
            taskState.setText(count>1?Language.text(R.string.select_chat_or_stop):chat.phase);
            taskIcon.icon(IconView.FOX); taskIcon.color(Ui.ACCENT);
        } else {
            taskTitle.setText(chat.taskTitle); taskState.setText(chat.taskState);
            taskIcon.icon(failed?IconView.STOP:IconView.HISTORY); taskIcon.color(failed?Ui.WARN:Ui.MUTED);
        }
        stop.setVisibility(chat.busy?VISIBLE:GONE);
        task.setContentDescription(chat.busy?Language.text(R.string.active_agent_tasks):Language.text(R.string.last_task)+chat.taskTitle);
        if(quota!=null) quota.refresh(chat);
        if(terminalIcon==null) return;
        terminalIcon.color(shell?Ui.ACCENT:Ui.MUTED); terminalCaption.setText(shell?Language.text(R.string.shell_connected):Language.text(R.string.terminal_setup));
        terminalCaption.setTextColor(shell?Ui.MUTED:Ui.WARN);
    }
}
