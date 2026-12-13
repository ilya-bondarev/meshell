package com.mesystem.shell;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Common message surface. A local action is optional; remote Markdown never receives a terminal. */
final class MessageFrame extends LinearLayout {
    final LinearLayout body;
    MessageFrame(Context c,boolean user,String name,IconView action) {
        super(c); Ui.pad(this,18,0,14,0);
        if(user) {
            setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            if(action!=null) addView(action,Ui.size(c,48,48));
            body=Ui.column(c); Ui.pad(body,14,10,14,10);
            GradientDrawable shape=Ui.shape(c,Ui.HERO_GLOW,0,Themes.current.orbit?Ui.HERO_EDGE:0);
            float r=Ui.dp(c,Themes.current.corner(20)),tip=Ui.dp(c,Themes.current.corner(6));
            shape.setCornerRadii(new float[]{r,r,r,r,tip,tip,r,r}); body.setBackground(shape);
            addView(body,new LayoutParams(-2,-2));
        } else {
            setOrientation(VERTICAL); body=this;
            LinearLayout line=Ui.row(c); line.setMinimumHeight(Ui.dp(c,40));
            int icon=Themes.current.orbit?IconView.ORBIT:Themes.current.mascot==1?IconView.ROBOT:
                Themes.current.mascot==2?IconView.CHAT:IconView.FOX;
            IconView avatar=new IconView(c,icon,null,null); avatar.color(Ui.ACCENT); avatar.glyphSize(16);
            avatar.setBackground(Ui.shape(c,Ui.ACCENT_SOFT,999,0)); line.addView(avatar,Ui.size(c,26,26));
            TextView label=Ui.bold(c,name,13,Themes.current.orbit?Ui.ACCENT:Ui.INK); Ui.pad(label,8,0,0,0);
            line.addView(label,new LayoutParams(0,-2,1));
            if(action!=null) line.addView(action,Ui.size(c,48,48));
            addView(line); Ui.gap(this,4);
        }
    }
    static TextView plain(Context c,String value) {
        TextView text=Ui.text(c,value,15,Ui.INK); text.setTextIsSelectable(true); text.setLineSpacing(Ui.dp(c,4),1); return text;
    }
}
