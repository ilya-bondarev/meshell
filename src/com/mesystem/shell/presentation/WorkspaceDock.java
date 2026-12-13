package com.mesystem.shell;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** The workspace keeps its routes. Only the selected destination expands on narrow screens. */
final class WorkspaceDock extends LinearLayout {
    private final boolean advanced,wide;
    private boolean keyboard,shown;
    WorkspaceDock(Context c,boolean advanced,IntConsumer open) {
        super(c); this.advanced=advanced; wide=c.getResources().getConfiguration().screenWidthDp>=580;
        setGravity(Gravity.CENTER); Ui.pad(this,5,5,5,5);
        setBackground(Ui.shape(c,Ui.PANEL,27,Ui.wash(Ui.MUTED,35))); setElevation(Ui.dp(c,3));
        if(advanced) add(0,IconView.HOME,R.string.home,open);
        add(6,IconView.CHAT,R.string.chats,open);
        add(5,IconView.GRID,R.string.modules,open);
        if(advanced) add(2,IconView.TERMINAL,R.string.terminal,open);
    }
    private void add(int route,int icon,int text,IntConsumer open) {
        Context c=getContext(); String label=Language.text(text);
        LinearLayout tab=Ui.row(c); tab.setGravity(Gravity.CENTER); tab.setTag(route);
        tab.setContentDescription(label); tab.setFocusable(true);
        tab.setOnClickListener(v -> open.accept(route));
        IconView glyph=new IconView(c,icon,null,null); glyph.glyphSize(22); tab.addView(glyph,Ui.size(c,26,40));
        TextView caption=Ui.bold(c,label,13,Ui.INK); Ui.pad(caption,6,0,2,0); caption.setSingleLine();
        caption.setEllipsize(TextUtils.TruncateAt.END); caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tab.addView(caption,new LayoutParams(-2,-2)); tab.setMinimumHeight(Ui.dp(c,48));
        addView(tab,new LayoutParams(0,-2,1));
    }
    void select(int page) {
        shown=advanced || page==5 || page==6; setVisibility(shown && !keyboard?VISIBLE:GONE);
        for(int i=0;i<getChildCount();i++) {
            LinearLayout tab=(LinearLayout)getChildAt(i); int route=(int)tab.getTag();
            boolean on=page==route || route==6 && page==1 || route==0 && (page==3 || page==4);
            if(tab.getBackground()!=null && on==tab.isSelected()) continue;
            tab.setSelected(on); LayoutParams p=(LayoutParams)tab.getLayoutParams();
            p.weight=advanced && !wide && on?2.15f:1f; tab.setLayoutParams(p);
            tab.setBackground(Ui.ripple(getContext(),Ui.shape(getContext(),on?Ui.ACCENT:0,22,0),22));
            int color=on?Ui.BG:Ui.MUTED;
            ((IconView)tab.getChildAt(0)).color(color);
            TextView caption=(TextView)tab.getChildAt(1); caption.setTextColor(color);
            caption.setVisibility(on || wide || !advanced?VISIBLE:GONE);
            if(on && isShown() && Ui.motion()) Ui.reveal(caption);
        }
    }
    void insets(WindowInsets insets) {
        if(android.os.Build.VERSION.SDK_INT>=30) {
            keyboard=insets.isVisible(WindowInsets.Type.ime()); setVisibility(shown && !keyboard?VISIBLE:GONE);
        }
    }
}
