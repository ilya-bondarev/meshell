package com.mesystem.shell;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.TextView;
import org.json.JSONObject;
import services.modules.ActionResult;
import services.modules.ActionResult.Scene;

/** The single replaceable result slot below a module's actions. Only explicit taps open raw text. */
final class ActionCard {
    /** Built on the job thread from the already redacted broker answer. */
    static final class Reply {
        final String value;
        final ActionResult data;
        final boolean sensitive,failed,truncated,timeout;
        final int exit;
        Reply(boolean bundled,String id,String action,JSONObject answer) {
            value=answer.optString("output",answer.optString("error","")).trim();
            timeout=answer.optBoolean("timed_out"); truncated=answer.optBoolean("truncated");
            exit=answer.optInt("exit_code"); failed=timeout || exit!=0 || answer.has("error");
            sensitive=ActionResult.sensitive(id,action);
            data=bundled && !failed && !truncated?ActionResult.parse(id,action,value):null;
        }
        Reply(String id,String action,String error) {
            value=error==null?"":error; failed=true; exit=0; sensitive=ActionResult.sensitive(id,action); truncated=timeout=false; data=null;
        }
    }
    final LinearLayout view;
    private final Context c;
    private final int accent;
    private final boolean bundled;
    ActionCard(Context context,ModuleArt art) {
        c=context; bundled=art!=null;
        accent=bundled?art.accent():Ui.ACCENT;
        view=Ui.card(c); if(bundled) view.setBackground(art.panel());
        Ui.pad(view,14,12,14,10); view.setVisibility(View.GONE);
        view.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }
    void start(String label,int symbol) {
        view.removeAllViews(); view.setVisibility(View.VISIBLE);
        LinearLayout head=Ui.row(c); head.addView(new ActionScene(c,accent,symbol,null),Ui.size(c,48,48));
        LinearLayout lines=Ui.column(c); Ui.pad(lines,12,0,0,0);
        lines.addView(Ui.bold(c,label,15,Ui.INK)); Ui.gap(lines,4);
        lines.addView(Ui.text(c,Language.text(R.string.ar_work),13,accent));
        head.addView(lines,new LayoutParams(0,-2,1)); view.addView(head); showTop(head);
    }
    void finish(String label,Reply reply,Runnable details) {
        view.removeAllViews();
        if(reply.data!=null) render(label,reply.data);
        else fallback(label,reply);
        if(!reply.value.isEmpty()) {
            Ui.gap(view,10);
            int title=reply.sensitive?R.string.ar_secret:reply.data==null?R.string.ws_full:R.string.ar_data;
            TextView raw=Ui.bold(c,Language.text(title),14,Ui.INK);
            raw.setGravity(Gravity.CENTER_VERTICAL); Ui.pad(raw,12,8,12,8); raw.setMinimumHeight(Ui.dp(c,44));
            IconView.decorate(raw,reply.sensitive?IconView.KEY:IconView.TERMINAL,IconView.CHEVRON,17,accent);
            Ui.pressable(raw,Ui.wash(accent,21),13,0); raw.setOnClickListener(v -> details.run());
            view.addView(raw,Ui.size(c,-1,-2));
        }
        showTop(view.getChildAt(0));
    }
    private void showTop(View head) {
        // Wait for the new header to have real bounds. Do not scroll a tall list straight to the footer.
        head.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob) {
                v.removeOnLayoutChangeListener(this);
                v.post(() -> {
                    if(v.getParent()!=view || !view.isShown()) return;
                    view.requestRectangleOnScreen(new Rect(0,0,view.getWidth(),Math.min(view.getHeight(),Ui.dp(c,300))),!Ui.motion());
                });
            }
        });
    }
    private void fallback(String label,Reply reply) {
        int color=reply.failed?Ui.DANGER:reply.truncated?Ui.WARN:accent;
        TextView title=Ui.bold(c,label,16,color);
        IconView.decorate(title,reply.failed?IconView.STOP:reply.truncated?IconView.MORE:IconView.CHECK,0,18,color);
        view.addView(title); Ui.gap(view,8);
        if(reply.failed || reply.truncated) {
            String state=Language.text(reply.timeout?R.string.tool_timeout:reply.failed?R.string.request_failed:R.string.tool_truncated);
            if(!reply.timeout && reply.exit!=0) state+=" · "+ActionText.format(R.string.tool_exit,reply.exit);
            view.addView(Ui.bold(c,state,14,color)); Ui.gap(view,6);
        }
        if(!reply.value.isEmpty()) {
            String plain=reply.sensitive?"•••• ••••":reply.value.substring(0,Math.min(2400,reply.value.length()));
            TextView preview=Ui.text(c,plain,13,Ui.INK); preview.setTypeface(Typeface.MONOSPACE);
            preview.setTextIsSelectable(!reply.sensitive); preview.setMaxLines(6); preview.setEllipsize(TextUtils.TruncateAt.END);
            view.addView(preview);
        } else if(!reply.failed) view.addView(Ui.text(c,Language.text(bundled?R.string.ar_empty:R.string.ws_no_output),14,Ui.MUTED));
        Ui.reveal(title);
    }
    private void render(String label,ActionResult r) {
        ActionScene scene=new ActionScene(c,accent,0,r);
        LinearLayout head=Ui.row(c); boolean score=r.scene==Scene.COIN || r.scene==Scene.DIE || r.scene==Scene.D20 || r.scene==Scene.BALL;
        float font=c.getResources().getConfiguration().fontScale;
        int side=score?(font>1.15f?84:108):r.headline.isEmpty()?58:82;
        head.addView(scene,Ui.size(c,side,side));
        LinearLayout lines=Ui.column(c); Ui.pad(lines,12,0,0,0);
        lines.addView(Ui.bold(c,label,14,r.headline.isEmpty()?Ui.INK:accent));
        LinearLayout answer=Ui.column(c);
        String main=ActionText.headline(r),note=ActionText.note(r);
        if(!main.isEmpty()) {
            Ui.gap(answer,3);
            int size=main.length()>17?17:main.length()>9?21:main.length()>5?25:score?38:32;
            TextView value=Ui.bold(c,main,size,Ui.INK);
            if(!score && r.scene!=Scene.SIGNAL) { value.setMaxLines(4); value.setEllipsize(TextUtils.TruncateAt.END); }
            answer.addView(value);
        }
        if(!note.isEmpty()) { Ui.gap(answer,3); answer.addView(Ui.text(c,note,13,Ui.MUTED)); }
        lines.addView(answer); scene.reveal(answer);
        head.addView(lines,new LayoutParams(0,-2,1)); view.addView(head);
        Ui.Grid tiles=null;
        if(r.scene==Scene.BATTERY && !r.rows.isEmpty() || r.scene==Scene.APPS && !r.headline.isEmpty() && !r.rows.isEmpty() && r.rows.get(0).field) {
            float fontScale=c.getResources().getConfiguration().fontScale;
            tiles=new Ui.Grid(c,Math.round(116*Math.max(1,fontScale)),7,2); Ui.gap(view,9); view.addView(tiles,Ui.size(c,-1,-2));
        }
        int i=0;
        for(ActionResult.Row row:r.rows) {
            String name=row.field?ActionText.word(row.label):row.label;
            String value=ActionText.value(r,row);
            if(tiles!=null && !row.label.equals("Technology") && !row.label.equals("Remaining charge") && !row.label.equals("Cycles")) {
                LinearLayout tile=Ui.column(c); Ui.pad(tile,11,9,11,9); tile.setBackground(Ui.shape(c,Ui.wash(accent,21),13,0));
                tile.addView(Ui.caption(c,name)); Ui.gap(tile,4); tile.addView(Ui.bold(c,value,16,Ui.INK)); tiles.addView(tile);
            } else {
                Ui.gap(view,9);
                if(row.fraction<0 && i>0) { Ui.divider(view); Ui.gap(view,9); }
                boolean stack=value.length()>18 && !value.contains("\n") || font>1.2f && value.length()>8;
                LinearLayout line=stack?Ui.column(c):Ui.row(c);
                TextView key=Ui.text(c,name,14,row.field?Ui.MUTED:Ui.INK);
                key.setMaxLines(2); key.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                line.addView(key,stack?new LayoutParams(-1,-2):new LayoutParams(0,-2,1));
                if(!value.isEmpty()) {
                    TextView number=Ui.bold(c,value,14,Ui.INK);
                    if(stack) Ui.pad(number,0,4,0,0);
                    else { Ui.pad(number,10,0,0,0); number.setGravity(Gravity.END); number.setMaxEms(11); }
                    line.addView(number,new LayoutParams(-2,-2));
                }
                view.addView(line,Ui.size(c,-1,-2));
                if(row.fraction>=0) track(scene,row.fraction,i);
            }
            i++;
        }
        if(r.total>i) { Ui.gap(view,8); view.addView(Ui.caption(c,ActionText.format(R.string.ar_rows,i,r.total))); }
    }
    private void track(ActionScene scene,float fraction,int index) {
        Ui.gap(view,5);
        LinearLayout rail=Ui.row(c); rail.setWeightSum(1); rail.setBackground(Ui.shape(c,Ui.wash(accent,35),6,0));
        if(fraction>0) {
            View fill=new View(c);
            int color=Themes.blend(accent,Ui.ACCENT,(index%4)*.16f);
            fill.setBackground(Ui.shape(c,color,6,0)); rail.addView(fill,new LayoutParams(0,-1,fraction)); scene.grow(fill);
        }
        view.addView(rail,Ui.size(c,-1,6));
    }
}
