package com.mesystem.shell;

import android.content.Context;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.function.Consumer;
import static com.mesystem.shell.WorkspaceLayout.*;

/** All user destinations retain a full touch target. Extra positions scroll rather than shrinking. */
final class WorkspaceDock extends HorizontalScrollView {
    private final WorkspaceLayout layout;
    private final LinearLayout strip;
    private boolean keyboard,shown;
    private String selected="";
    private int width=-1;
    WorkspaceDock(Context c,WorkspaceLayout layout,Consumer<Entry> open) {
        super(c); this.layout=layout; setHorizontalScrollBarEnabled(false); setFillViewport(true);
        strip=Ui.row(c); strip.setGravity(Gravity.CENTER); Ui.pad(strip,5,5,5,5); addView(strip,new LayoutParams(-2,-2));
        setBackground(Ui.shape(c,Ui.PANEL,26,Ui.wash(Ui.ACCENT,45))); setElevation(Ui.dp(c,3));
        for(String key:layout.dock) {
            Entry item=layout.choices.get(key);
            LinearLayout tab=Ui.column(c); tab.setGravity(Gravity.CENTER); tab.setTag(key);
            tab.setContentDescription(item.label); tab.setFocusable(true); tab.setOnClickListener(v -> open.accept(item));
            IconView glyph=new IconView(c,item.icon,null,null); glyph.glyphSize(20); tab.addView(glyph,Ui.size(c,26,25));
            if(layout.captions) {
                TextView label=Ui.bold(c,item.label,11,Ui.INK); label.setSingleLine(); label.setEllipsize(TextUtils.TruncateAt.END);
                label.setGravity(Gravity.CENTER); label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                Ui.pad(label,3,1,3,2); tab.addView(label,Ui.size(c,-1,-2));
            }
            tab.setMinimumHeight(Ui.dp(c,48)); strip.addView(tab,Ui.size(c,64,-2));
        }
    }
    @Override protected void onMeasure(int w,int h) {
        int pixels=MeasureSpec.getSize(w);
        if(width!=pixels) {
            width=pixels; int cell=Math.max(Ui.dp(getContext(),layout.captions?64:48),(pixels-strip.getPaddingLeft()-strip.getPaddingRight())/strip.getChildCount());
            for(int n=0;n<strip.getChildCount();n++) strip.getChildAt(n).getLayoutParams().width=cell;
            strip.forceLayout();
        }
        super.onMeasure(w,h);
    }
    void select(int page,boolean cloud,String space,String module,long thread) {
        shown=layout.advanced || page==5 || page==6; setVisibility(shown && !keyboard?VISIBLE:GONE);
        String active=layout.active(page,cloud,space,module,thread); if(active.equals(selected)) return; selected=active;
        for(int i=0;i<strip.getChildCount();i++) {
            LinearLayout tab=(LinearLayout)strip.getChildAt(i); boolean on=active.equals(tab.getTag());
            if(tab.getBackground()!=null && on==tab.isSelected()) continue;
            tab.setSelected(on); tab.setBackground(Ui.ripple(getContext(),Ui.shape(getContext(),on?Ui.ACCENT:0,20,0),20));
            int color=on?Ui.BG:Ui.MUTED; ((IconView)tab.getChildAt(0)).color(color);
            if(layout.captions) ((TextView)tab.getChildAt(1)).setTextColor(color);
            if(on) post(() -> { if(tab.isSelected()) scrollTo(Math.max(0,tab.getLeft()-(getWidth()-tab.getWidth())/2),0); });
        }
    }
    void insets(WindowInsets insets) {
        if(android.os.Build.VERSION.SDK_INT>=30) {
            keyboard=insets.isVisible(WindowInsets.Type.ime()); setVisibility(shown && !keyboard?VISIBLE:GONE);
        }
    }
}
