package com.mesystem.shell;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import org.json.*;
import java.util.*;

/** Local appearance library. Built-ins are templates, never mutable storage slots. */
final class Themes {
    static final class Spec {
        String id="ember",name="",photo="";
        int bg=0xff151517,panel=0xff202023,accent=0xffffb486,radius=16,opacity=100,wall=0,mascot=0;
        boolean motion=true,orbit;
        JSONObject json() {
            try { return new JSONObject().put("id",id).put("name",name).put("bg",bg).put("panel",panel).put("accent",accent).put("radius",radius).put("opacity",opacity).put("wall",wall).put("photo",photo).put("mascot",mascot).put("motion",motion).put("orbit",orbit); }
            catch(JSONException impossible) { throw new IllegalStateException(impossible); }
        }
        static Spec read(JSONObject j) {
            Spec s=new Spec(); s.id=j.optString("id",s.id); s.name=j.optString("name"); s.bg=j.optInt("bg",s.bg)|0xff000000; s.accent=j.optInt("accent",s.accent)|0xff000000; s.panel=j.optInt("panel",s.panel)|0xff000000;
            s.radius=clamp(j.optInt("radius",16),0,32); s.opacity=clamp(j.optInt("opacity",100),0,100); s.wall=clamp(j.optInt("wall"),0,4); s.photo=j.optString("photo");
            s.mascot=clamp(j.optInt("mascot"),0,2); s.motion=j.optBoolean("motion",true); s.orbit=j.optBoolean("orbit"); return s;
        }
        Spec copy() { return read(json()); }
        boolean day() { return light(bg); }
        int ink() { return day()?0xff1b232a:orbit?0xfff2f7ff:0xfff6f2ec; }
        String label() { if(!name.isEmpty()) return name; return Language.text(id.equals("orbit")?R.string.th_orbit:id.equals("linen")?R.string.th_linen:id.equals("lagoon")?R.string.th_lagoon:id.equals("iris")?R.string.th_iris:R.string.th_ember); }
        int fill(int rgb) { return Ui.wash(rgb,Math.round(opacity*2.55f)); }
        float corner(float r) { return r>=100?r:r*radius/16f; }
        boolean custom() { return id.startsWith("u-"); }
        void fork(String title) { id="u-"+UUID.randomUUID(); name=title; }
    }
    static int clamp(int n,int min,int max) { return Math.min(max,Math.max(min,n)); }
    static boolean light(int rgb) { return Color.luminance(rgb)>.36f; }
    static double contrast(int a,int b) { double x=Color.luminance(a)+.05,y=Color.luminance(b)+.05; return Math.max(x,y)/Math.min(x,y); }
    private static int raised(int bg,int panel,float amount) { return blend(panel,light(bg)?0xff000000:0xffffffff,amount); }
    static boolean legible(int accent,int bg,int panel) {
        int top=raised(bg,panel,.095f); return light(bg)==light(panel) && contrast(accent,bg)>=4.5 && contrast(accent,panel)>=4.5 && contrast(accent,top)>=4.5;
    }
    static int blend(int a,int b,float f) { return Color.rgb(Math.round(Color.red(a)*(1-f)+Color.red(b)*f),Math.round(Color.green(a)*(1-f)+Color.green(b)*f),Math.round(Color.blue(a)*(1-f)+Color.blue(b)*f)); }
    static List<Spec> presets() {
        Spec a=new Spec(),b=a.copy(),c=a.copy(); b.id="lagoon"; b.bg=0xff0b1b24; b.panel=0xff1a3440; b.accent=0xff88e0d0; b.wall=1; b.opacity=80; b.radius=23; b.mascot=1;
        c.id="iris"; c.bg=0xff191624; c.panel=0xff30283b; c.accent=0xffd1afff; c.wall=2; c.opacity=76; c.radius=10; Spec d=a.copy(); d.id="linen"; d.bg=0xfff3eee6; d.panel=0xfffcf8f3; d.accent=0xff844324; d.wall=2; d.radius=20;
        Spec e=a.copy(); e.id="orbit"; e.orbit=true; e.bg=0xff090f1b; e.panel=0xff172337; e.accent=0xff77ead3;
        e.wall=4; e.opacity=94; e.radius=19; e.mascot=1;
        return new ArrayList<>(Arrays.asList(a,e,b,c,d));
    }
    private final SharedPreferences prefs;
    Themes(Context c) { prefs=c.getSharedPreferences("theme-library",Context.MODE_PRIVATE); }
    List<Spec> all() {
        List<Spec> list=presets(); try { JSONArray arr=new JSONArray(prefs.getString("custom","[]")); for(int i=0;i<arr.length();i++) { Spec s=Spec.read(arr.getJSONObject(i)); if(s.custom()) list.add(s); } } catch(JSONException ignored) { } return list;
    }
    Spec active() { List<Spec> list=all(); String id=prefs.getString("active","ember"); for(Spec s:list) if(s.id.equals(id)) return s; return list.get(0); }
    void apply(Spec s) { write(s,false); }
    void remove(Spec s) { if(s.custom()) write(s,true); }
    private void write(Spec s,boolean remove) {
        JSONArray custom=new JSONArray(); for(Spec p:all()) if(p.custom()) { if(!p.id.equals(s.id)) custom.put(p.json()); }
        if(!remove && s.custom()) custom.put(s.json());
        String active=prefs.getString("active","ember"); prefs.edit().putString("custom",custom.toString()).putString("active",remove?(active.equals(s.id)?"ember":active):s.id).apply();
    }
    static Spec current=new Spec();
    static void load(Context c) {
        activate(new Themes(c).active());
    }
    static void activate(Spec s) {
        current=s; Ui.BG=s.bg; Ui.PANEL=s.fill(s.panel); Ui.PANEL2=s.fill(raised(s.bg,s.panel,.05f)); Ui.PANEL3=s.fill(raised(s.bg,s.panel,.095f));
        boolean day=s.day(); Ui.INK=s.ink(); Ui.MUTED=day?0xff49525b:0xffc2bbb6; Ui.FAINT=day?0xff515860:0xffa39b97;
        Ui.LAVENDER=day?0xff385b87:0xffabc6f5; Ui.DANGER=day?0xff982f30:0xffffb1a6; Ui.WARN=day?0xff78521a:0xfff7d07a; Ui.GOOD=day?0xff276849:0xffa4d8b4;
        if(s.orbit && !day) { Ui.MUTED=0xffb7c7df; Ui.FAINT=0xff9caeca; Ui.LAVENDER=0xffc1b5ff; Ui.GOOD=0xff89e6ac; Ui.DANGER=0xffffa3ae; }
        Ui.LAVENDER_SOFT=Ui.wash(Ui.LAVENDER,36); Ui.DANGER_SOFT=Ui.wash(Ui.DANGER,36);

        Ui.BORDER=blend(s.panel,Ui.MUTED,.12f); Ui.ACCENT=s.accent; Ui.ACCENT_SOFT=Ui.wash(s.accent,36); Ui.HERO_GLOW=s.fill(blend(s.panel,s.accent,.12f)); Ui.HERO_EDGE=blend(s.panel,s.accent,.23f);
    }
}
