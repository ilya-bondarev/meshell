package com.mesystem.shell;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.widget.Button;

/** UI contracts: labels stay readable on their surfaces and icon decoration preserves control semantics. */
final class AppearanceTests {
    private static void readable(int text,int background) {
        float a=Color.luminance(text),b=Color.luminance(background);
        if((Math.max(a,b)+.05f)/(Math.min(a,b)+.05f)<4.5f) throw new AssertionError("Low text contrast");
    }
    static int run(Context c) {
        int checks=0;
        for(int surface:new int[]{Ui.BG,Ui.PANEL,Ui.PANEL2,Ui.PANEL3}) for(int text:new int[]{Ui.INK,Ui.MUTED,Ui.FAINT,Ui.ACCENT}) { readable(text,surface); checks++; }
        readable(Ui.BG,Ui.ACCENT); checks++;
        Button action=Ui.button(c,"Options",false,v -> v.setSelected(true));
        IconView.decorate(action,IconView.TUNE,IconView.CHEVRON,18,Ui.INK);
        Drawable[] icons=action.getCompoundDrawablesRelative();
        if(icons[0]==null || icons[2]==null || icons[0].getBounds().width()!=Ui.dp(c,18) || !action.performClick() || !action.isSelected()) throw new AssertionError("Decorated action");
        Ui.selected(action,false); if(action.isSelected()) throw new AssertionError("Tab deselection");
        Ui.selected(action,true); if(!action.isSelected()) throw new AssertionError("Tab selection");
        for(Themes.Spec template:Themes.presets()) {
            if(!Themes.legible(template.accent,template.bg,template.panel)) throw new AssertionError("Preset contrast");
            Themes.Spec own=template.copy(); own.fork("Sample"); own.opacity=0; own.radius=0; own.mascot=2; own.motion=false; own.photo="content://example/wall"; own.wall=3;
            Themes.Spec read=Themes.Spec.read(own.json());
            if(template.custom() || !read.custom() || !read.id.equals(own.id) || !read.name.equals("Sample") || read.motion || read.fill(-1)!=0x00ffffff || read.corner(14)!=0 || read.corner(999)!=999 || read.mascot!=2 || !read.photo.equals(own.photo) || read.wall!=3 || template.opacity==0) throw new AssertionError("Independent named theme round trip"); checks+=2;
        }
        System.out.println("APPEARANCE_TESTS_OK "+(checks+3)); return checks+3;
    }
}
