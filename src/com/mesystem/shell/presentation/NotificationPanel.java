package com.mesystem.shell;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import java.util.EnumMap;

/** The app decides which events to send; channel behavior always belongs to Android. */
final class NotificationPanel {
    private final Context c;
    private final TaskNotices notices;
    private final LinearLayout body;
    private final Runnable changed;
    private final EnumMap<TaskNotices.Channel,Ui.MenuRow> rows=new EnumMap<>(TaskNotices.Channel.class);
    private TextView state,explain;
    private Button system,test;
    private static String t(int key) { return Language.text(key); }
    NotificationPanel(Context context,LinearLayout panel,Runnable changed) {
        c=context; body=panel; notices=new TaskNotices(c); this.changed=changed;
    }
    void open() {
        for(TaskNotices.Channel key:TaskNotices.Channel.values()) notices.ensure(key);
        if(state!=null) return;
        LinearLayout card=Ui.card(c); body.addView(card);
        LinearLayout title=Ui.row(c); title.addView(Ui.badge(c,IconView.BELL,Ui.ACCENT,20),Ui.size(c,38,38));
        state=Ui.bold(c,"",16,Ui.INK); Ui.pad(state,12,0,0,0); title.addView(state); card.addView(title);
        explain=Ui.caption(c,t(R.string.nt_permission_hint)); Ui.pad(explain,0,10,0,0); card.addView(explain);
        Ui.gap(card,12);
        system=button(card,"",v -> {
            if(notices.canPrompt()) notices.request((Activity)c); else settings(null);
        });
        test=button(card,t(R.string.nt_test),v -> {
            if(notices.blocked(TaskNotices.Channel.DONE)) { settings(TaskNotices.Channel.DONE); return; }
            try { notices.test(); Toast.makeText(c,R.string.nt_test_sent,Toast.LENGTH_SHORT).show(); }
            catch(RuntimeException e) { changed.run(); settings(null); }
        });
        Ui.gap(body,20); body.addView(Ui.section(c,t(R.string.nt_results)));
        LinearLayout results=Ui.card(c); body.addView(results); results.addView(Ui.caption(c,t(R.string.nt_service_note)));
        option(results,TaskNotices.Option.DONE,0); Ui.divider(results);
        option(results,TaskNotices.Option.ERROR,0); Ui.divider(results);
        option(results,TaskNotices.Option.STOP,R.string.nt_stop_hint);
        Ui.gap(body,20); body.addView(Ui.section(c,t(R.string.nt_prefs)));
        LinearLayout privacy=Ui.card(c); body.addView(privacy);
        option(privacy,TaskNotices.Option.AWAY,R.string.nt_away_note); Ui.gap(privacy,12); Ui.divider(privacy);
        option(privacy,TaskNotices.Option.NAMES,R.string.nt_names_note);
        Ui.gap(body,20); body.addView(Ui.section(c,t(R.string.nt_channels)));
        body.addView(Ui.caption(c,t(R.string.nt_channel_hint))); Ui.gap(body,10);
        LinearLayout channels=Ui.column(c); channels.setBackground(Ui.shape(c,Ui.PANEL,16,Ui.BORDER)); body.addView(channels);
        for(TaskNotices.Channel key:TaskNotices.Channel.values()) {
            int icon;
            switch(key) {
                case ACTIVE: icon=IconView.HISTORY; break;
                case TERMINAL: icon=IconView.TERMINAL; break;
                case MASCOT: icon=IconView.FOX; break;
                case DONE: icon=IconView.CHECK; break;
                default: icon=IconView.STOP;
            }
            Ui.MenuRow row=new Ui.MenuRow(c,icon,Ui.MUTED,t(key.title),t(R.string.nt_silent),() -> settings(key));
            rows.put(key,row); channels.addView(row);
        }
    }
    private Button button(LinearLayout card,String label,View.OnClickListener action) {
        Button b=Ui.button(c,label,false,action); b.setMinimumHeight(Ui.dp(c,48)); Ui.pad(b,10,8,10,8);
        LinearLayout.LayoutParams lp=Ui.size(c,-1,-2); lp.topMargin=Ui.dp(c,6); card.addView(b,lp); return b;
    }
    private void option(LinearLayout group,TaskNotices.Option key,int hint) {
        Switch toggle=Ui.toggle(c,t(key.title),notices.enabled(key)); toggle.setMinimumHeight(Ui.dp(c,50)); toggle.setSwitchPadding(Ui.dp(c,10));
        toggle.setOnCheckedChangeListener((button,on) -> { notices.set(key,on); changed.run(); });
        group.addView(toggle,Ui.size(c,-1,-2)); if(hint!=0) group.addView(Ui.caption(c,t(hint)));
    }
    private void settings(TaskNotices.Channel key) {
        Intent intent=new Intent(key==null?Settings.ACTION_APP_NOTIFICATION_SETTINGS:Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName());
        if(key!=null) intent.putExtra(Settings.EXTRA_CHANNEL_ID,key.id);
        try { c.startActivity(intent); }
        catch(RuntimeException e) { if(key!=null) settings(null); else Toast.makeText(c,R.string.nt_missing,Toast.LENGTH_LONG).show(); }
    }
    int refresh(boolean visible) {
        int status=notices.status(); if(!visible || state==null) return status;
        boolean allowed=notices.allowed();
        state.setText(t(status)); state.setTextColor(status==R.string.nt_allowed?Ui.GOOD:Ui.WARN);
        explain.setVisibility(allowed?View.GONE:View.VISIBLE);
        system.setText(t(notices.canPrompt()?R.string.nt_enable:R.string.nt_system));
        test.setVisibility(allowed?View.VISIBLE:View.GONE);
        test.setText(t(notices.blocked(TaskNotices.Channel.DONE)?R.string.nt_fix_test:R.string.nt_test));
        for(TaskNotices.Channel key:rows.keySet()) {
            TextView detail=rows.get(key).detail; int label=notices.channelStatus(key);
            detail.setText(t(label)); detail.setTextColor(label==R.string.nt_off?Ui.WARN:Ui.MUTED);
        }
        return status;
    }
}
