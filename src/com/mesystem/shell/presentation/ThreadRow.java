package com.mesystem.shell;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/** Shared local/cloud inbox. A section belongs to its first row, never a selectable fake chat. */
final class ThreadRow extends LinearLayout {
    final LinearLayout content;
    final IconView action;
    private final TextView section,title,preview,time,state;
    private final IconView badge;
    private int tint;
    private final boolean localThread;
    ThreadRow(Context c,boolean local) {
        super(c); localThread=local; setOrientation(VERTICAL); setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        LinearLayout body=Ui.bounded(c); Ui.pad(body,12,0,12,7); addView(body);
        section=Ui.bold(c,"",12,Ui.LAVENDER); section.setAccessibilityHeading(true); Ui.pad(section,10,12,0,9); body.addView(section);
        content=Ui.row(c); Ui.pad(content,10,11,2,11); body.addView(content);
        badge=Ui.badge(c,local?IconView.CHAT:IconView.CLOUD,Ui.MUTED,17);
        badge.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        content.addView(badge,Ui.size(c,32,32));
        LinearLayout lines=Ui.column(c); Ui.pad(lines,9,0,0,0); content.addView(lines,new LayoutParams(0,-2,1));
        LinearLayout top=Ui.row(c); lines.addView(top);
        title=Ui.bold(c,"",16,Ui.INK); title.setMaxLines(2); title.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(title,new LayoutParams(0,-2,1));
        time=Ui.text(c,"",12,Ui.FAINT); Ui.pad(time,8,0,0,0); top.addView(time);
        LinearLayout bottom=Ui.row(c); Ui.pad(bottom,0,5,0,0); lines.addView(bottom);
        state=Ui.bold(c,"",12,Ui.ACCENT); Ui.pad(state,0,0,7,0); bottom.addView(state);
        preview=Ui.text(c,"",13,Ui.MUTED); preview.setSingleLine(); preview.setEllipsize(TextUtils.TruncateAt.END);
        bottom.addView(preview,new LayoutParams(0,-2,1));
        action=new IconView(c,local?IconView.MORE:IconView.CHEVRON,null,null);
        action.glyphSize(18); action.color(Ui.FAINT); content.addView(action,Ui.size(c,local?48:32,48));
        if(local) action.setBackground(Ui.ripple(c,null,20));
    }
    static final class Dates {
        private final SimpleDateFormat hour=new SimpleDateFormat("HH:mm",Language.locale()),date=new SimpleDateFormat("d MMM",Language.locale());
        private final long today,yesterday,week;
        Dates() {
            Calendar c=Calendar.getInstance(); c.set(Calendar.HOUR_OF_DAY,0); c.set(Calendar.MINUTE,0); c.set(Calendar.SECOND,0); c.set(Calendar.MILLISECOND,0);
            today=c.getTimeInMillis(); c.add(Calendar.DATE,-1); yesterday=c.getTimeInMillis(); c.add(Calendar.DATE,-5); week=c.getTimeInMillis();
        }
        int group(long time,boolean pinned) {
            return pinned?R.string.inbox_pinned:time>=today?R.string.inbox_today:time>=yesterday?R.string.inbox_yesterday:
                time>=week?R.string.inbox_week:R.string.inbox_older;
        }
        String stamp(long time) { return time<=0?"":(time>=today?hour:date).format(new Date(time)); }
    }
    void bind(String heading,String detail,int group,String stamp,boolean selected,boolean unread,int status,int color) {
        section.setVisibility(group==0?GONE:VISIBLE); if(group!=0) section.setText(Language.text(group));
        title.setText(heading); title.setTextColor(selected?Ui.ACCENT:Ui.INK); time.setText(stamp);
        preview.setText(detail); preview.setVisibility(detail.isEmpty()?GONE:VISIBLE);
        state.setVisibility(status==0?GONE:VISIBLE);
        if(status!=0) { state.setText(Language.text(status)); state.setTextColor(color); }
        int accent=unread || status==R.string.error_2 || status==R.string.interrupted?color:
            selected?Ui.ACCENT:!localThread?Ui.LAVENDER:Ui.MUTED;
        if(accent!=tint) {
            tint=accent; badge.color(accent); badge.setBackground(Ui.shape(getContext(),Ui.wash(accent,32),12,0));
        }
        badge.icon(status==R.string.running_3?IconView.ORBIT:status==R.string.draft?IconView.COMPOSE:
            status==R.string.new_result?IconView.BELL:localThread?IconView.CHAT:IconView.CLOUD);
        if(content.getBackground()==null || selected!=content.isSelected()) {
            content.setSelected(selected); content.setBackground(Ui.ripple(getContext(),Ui.shape(getContext(),selected?Ui.HERO_GLOW:Ui.PANEL,16,selected?Ui.HERO_EDGE:0),16));
        }
    }
}
