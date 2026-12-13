package com.mesystem.shell;

import android.app.*;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

/** Compact modal tray: icon tiles for a few peer actions, rows for longer collections. */
final class ChoiceSheet {
    final Context c; final Dialog dialog; final LinearLayout body; private LinearLayout tiles;
    ChoiceSheet(Context c,String title) {
        this.c=c; dialog=new Dialog(c); dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout frame=Ui.column(c); Ui.pad(frame,16,8,16,16); frame.setBackground(Ui.shape(c,Themes.current.panel,22,Ui.BORDER));
        View handle=new View(c); handle.setBackground(Ui.shape(c,Ui.BORDER,999,0)); LinearLayout.LayoutParams hp=Ui.size(c,36,4); hp.gravity=Gravity.CENTER; frame.addView(handle,hp); Ui.gap(frame,16);
        TextView heading=Ui.section(c,title); heading.setMaxLines(2); heading.setEllipsize(android.text.TextUtils.TruncateAt.END); Ui.pad(heading,4,0,4,12); frame.addView(heading);
        ScrollView scroll=new ScrollView(c); scroll.setVerticalScrollBarEnabled(false); body=Ui.column(c); scroll.addView(body); frame.addView(scroll);
        dialog.setContentView(frame); dialog.setCanceledOnTouchOutside(true);
    }
    private void bind(View v,String label,Runnable action) { v.setContentDescription(label); v.setOnClickListener(w -> { dialog.dismiss(); action.run(); }); }
    void tile(int icon,String label,int tint,Runnable action) {
        if(tiles==null) { tiles=Ui.row(c); body.addView(tiles); }
        LinearLayout item=Ui.column(c); item.setGravity(Gravity.CENTER); Ui.pad(item,2,10,2,10); Ui.pressable(item,Ui.PANEL2,14,Ui.BORDER);
        item.addView(Ui.badge(c,icon,tint,23),Ui.size(c,42,42)); Ui.gap(item,7); TextView name=Ui.bold(c,label,13,Ui.INK); name.setGravity(Gravity.CENTER); item.addView(name);
        bind(item,label,action); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1); if(tiles.getChildCount()>0) lp.leftMargin=Ui.dp(c,7); tiles.addView(item,lp);
    }
    void row(int icon,String label,boolean selected,Runnable action) {
        line(icon,label,selected,false,action);
    }
    void danger(int icon,String label,Runnable action) { line(icon,label,false,true,action); }
    private void line(int icon,String label,boolean selected,boolean danger,Runnable action) {
        Button b=Ui.button(c,label,false,v -> {}); b.setSelected(selected); b.setTextColor(danger?Ui.DANGER:selected?Ui.ACCENT:Ui.INK); Ui.pressable(b,selected?Ui.ACCENT_SOFT:0,12,0); b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        IconView.decorate(b,icon,selected?IconView.CHECK:0,19,danger?Ui.DANGER:selected?Ui.ACCENT:Ui.MUTED); b.setMinimumHeight(Ui.dp(c,50)); bind(b,label,action); body.addView(b,Ui.size(c,-1,-2));
    }
    void show() {
        if(c instanceof Activity) { View focus=((Activity)c).getCurrentFocus(); if(focus!=null) c.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(),0); }
        Window win=dialog.getWindow(); win.setBackgroundDrawable(new ColorDrawable(0)); win.setNavigationBarColor(Themes.current.bg); if(Themes.current.day()) win.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR); win.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL); win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        win.setLayout(Math.min(c.getResources().getDisplayMetrics().widthPixels-Ui.dp(c,16),Ui.dp(c,540)),-2); WindowManager.LayoutParams lp=win.getAttributes(); lp.y=Ui.dp(c,8); lp.dimAmount=.46f; win.setAttributes(lp);
        dialog.show(); Ui.reveal(body);
    }
}
