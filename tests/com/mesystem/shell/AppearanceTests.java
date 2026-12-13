package com.mesystem.shell;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.widget.Button;
import org.json.JSONObject;

/** UI contracts: labels stay readable on their surfaces and icon decoration preserves control semantics. */
final class AppearanceTests {
    private static void readable(int text,int background) {
        float a=Color.luminance(text),b=Color.luminance(background);
        if((Math.max(a,b)+.05f)/(Math.min(a,b)+.05f)<4.5f) throw new AssertionError("Low text contrast");
    }
    private static int artwork(Context c) throws Exception {
        // Loading an illustration compiles the entire resource. Exercise the motion contract once.
        JSONObject item=new JSONObject().put("github","ilya-bondarev").put("id","dice");
        ModuleArt badge=ModuleArt.create(c,item,false),hero=ModuleArt.create(c,item.put("source","catalog"),true);
        if(badge==null || hero==null || ModuleArt.create(c,item.put("source","local"),true)!=null ||
            ModuleArt.create(c,item.put("source","catalog").put("github","another"),true)!=null)
            throw new AssertionError("Artwork must be limited to its catalogue author");
        Bitmap still=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888),frame=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);
        boolean motion=Themes.current.motion;
        try {
            Themes.current.motion=false;
            badge.layout(0,0,128,128); hero.layout(0,0,128,128);
            badge.draw(new Canvas(still)); hero.onVisibilityAggregated(true); hero.draw(new Canvas(frame));
            if(!still.sameAs(frame)) throw new AssertionError("Reduced motion must show the settled badge");
            hero.frame(0); frame.eraseColor(0); hero.draw(new Canvas(frame));
            if(still.sameAs(frame)) throw new AssertionError("Missing motion");
            return 3;
        } finally { Themes.current.motion=motion; still.recycle(); frame.recycle(); }
    }
    private static void layout(android.view.View view,int width,int maxHeight) {
        int w=Ui.dp(view.getContext(),width),h=Ui.dp(view.getContext(),maxHeight);
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h,android.view.View.MeasureSpec.AT_MOST));
        view.layout(0,0,w,view.getMeasuredHeight());
        if(view.getHeight()<=0 || view.getHeight()>=h) throw new AssertionError("Clipped "+view.getClass().getSimpleName());
        Bitmap target=Bitmap.createBitmap(w,view.getHeight(),Bitmap.Config.ARGB_8888);
        try { view.draw(new Canvas(target)); } finally { target.recycle(); }
    }
    private static void workspace(Context base) {
        Themes.Spec saved=Themes.current;
        try {
            for(Themes.Spec theme:Themes.presets()) for(int width:new int[]{320,640}) {
                android.content.res.Configuration config=new android.content.res.Configuration(base.getResources().getConfiguration());
                config.screenWidthDp=width; config.fontScale=width==320?1.3f:1f;
                Context c=new android.view.ContextThemeWrapper(base.createConfigurationContext(config),android.R.style.Theme_Material);
                Themes.activate(theme);
                int[] target={-1}; WorkspaceDock dock=new WorkspaceDock(c,true,x -> target[0]=x);
                dock.select(1); layout(dock,width-24,100);
                if(!dock.getChildAt(1).isSelected() || !dock.getChildAt(2).performClick() || target[0]!=5) throw new AssertionError("Dock route");
                ThreadRow row=new ThreadRow(c,true);
                row.bind("A long title that wraps onto two lines", "Preview",R.string.inbox_today,"23:59",true,true,R.string.running_3,Ui.ACCENT);
                layout(row,width,220);
                row.bind("Short", "",0,"",false,false,0,Ui.MUTED); layout(row,width,120);
                if(row.content.isSelected() || row.action.getWidth()<Ui.dp(c,48)) throw new AssertionError("Recycled thread row");
                // app_process has no system text classifier: use non-selectable content in the actual frames.
                for(boolean user:new boolean[]{true,false}) {
                    IconView menu=new IconView(c,IconView.MORE,null,null);
                    MessageFrame message=new MessageFrame(c,user,"Codex",menu);
                    android.widget.TextView body=Ui.text(c,"Проверка сообщения с длинной строкой текста на узком экране",15,Ui.INK);
                    message.body.addView(body); layout(message,width,320);
                    if(body.getWidth()<Ui.dp(c,140) || menu.getWidth()!=Ui.dp(c,48) ||
                       user && message.body.getRight()>message.getWidth()-message.getPaddingRight())
                        throw new AssertionError("Message overflow or missing action");
                }
                android.widget.TextView entry=new android.widget.TextView(c);
                Composer field=new Composer(entry,new IconView(c,IconView.PLUS,null,null),new IconView(c,IconView.STOP,null,null),() -> {});
                entry.setText("Draft"); field.ready(true); layout(field,width,120);
                if(entry.getWidth()<Ui.dp(c,112) || !field.send.isEnabled()) throw new AssertionError("Collapsed input");
            }
        } finally { Themes.activate(saved); }
    }
    static int run(Context c,Resources resources) throws Exception {
        int checks=artwork(new ContextWrapper(c) {
            @Override public Resources getResources() { return resources; }
        });
        for(int surface:new int[]{Ui.BG,Ui.PANEL,Ui.PANEL2,Ui.PANEL3}) for(int text:new int[]{Ui.INK,Ui.MUTED,Ui.FAINT,Ui.ACCENT}) { readable(text,surface); checks++; }
        readable(Ui.BG,Ui.ACCENT); checks++;
        Button action=Ui.button(c,"Options",false,v -> v.setSelected(true));
        IconView.decorate(action,IconView.TUNE,IconView.CHEVRON,18,Ui.INK);
        Drawable[] icons=action.getCompoundDrawablesRelative();
        if(icons[0]==null || icons[2]==null || icons[0].getBounds().width()!=Ui.dp(c,18) || !action.performClick() || !action.isSelected()) throw new AssertionError("Decorated action");
        checks++;
        if(!"ember".equals(Themes.presets().get(0).id) || Themes.Spec.read(new org.json.JSONObject()).orbit) throw new AssertionError("Do not opt legacy themes into Orbit"); checks++;
        boolean orbit=false;
        for(Themes.Spec template:Themes.presets()) {
            if(!Themes.legible(template.accent,template.bg,template.panel)) throw new AssertionError("Preset contrast");
            Themes.Spec own=template.copy(); own.fork("Sample");
            if("orbit".equals(template.id)) {
                orbit=true;
                if(!own.orbit || own.wall!=4 || !Themes.Spec.read(own.json()).orbit || own.id.equals(template.id)) throw new AssertionError("Orbit layout and arcs survive customization");
                readable(own.ink(),own.panel); readable(own.accent,own.bg); checks+=3;
            } else if(own.orbit) throw new AssertionError("Unrelated style changed");
            own.opacity=0; own.radius=0; own.mascot=2; own.motion=false; own.photo="content://example/wall"; own.wall=3;
            Themes.Spec read=Themes.Spec.read(own.json());
            if(template.custom() || !read.custom() || !read.id.equals(own.id) || !read.name.equals("Sample") || read.motion || read.fill(-1)!=0x00ffffff || read.corner(14)!=0 || read.corner(999)!=999 || read.mascot!=2 || !read.photo.equals(own.photo) || read.wall!=3 || template.opacity==0) throw new AssertionError("Independent named theme round trip"); checks+=2;
        }
        if(!orbit) throw new AssertionError("Missing Orbit preset");
        workspace(c); checks++;
        System.out.println("APPEARANCE_TESTS_OK "+checks); return checks;
    }
}
