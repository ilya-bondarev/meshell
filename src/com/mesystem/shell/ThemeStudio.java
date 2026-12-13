package com.mesystem.shell;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Edits a detached spec. Only the bottom action changes the workspace. */
public final class ThemeStudio extends Activity {
    private Themes store; private Themes.Spec draft; private String baseline;
    private LinearLayout controls,extra,rail; private FrameLayout preview; private View bubble;
    private Button save,advanced; private boolean expanded,picking; private ScrollView scroll;
    private static final int[] ACCENTS={0xffffb486,0xfff7d07a,0xff88e0d0,0xffabc6f5,0xffd1afff,0xffffacc9};
    private static final int[] DAY_ACCENTS={0xff844324,0xff695112,0xff166358,0xff315a93,0xff664094,0xff89395d}, DAY_SURFACES={0xfff3eee6,0xfffcf8f3,0xffd9e7ed,0xffd4e6dc,0xfff2e6f6,0xfff8e1e5};
    private static final int[] SURFACES={0xff101214,0xff151517,0xff0b1b24,0xff202e32,0xff30283b,0xff342526};
    private static final int[] WALLS={R.string.th_flat,R.string.th_glow,R.string.th_dots,R.string.th_photo,R.string.th_arcs};
    private static final int[] MASCOTS={R.string.th_fox,R.string.th_robot,R.string.th_none};
    @Override protected void attachBaseContext(Context c) { super.attachBaseContext(Language.wrap(c)); }
    @Override public void onCreate(Bundle state) {
        if(Themes.current.day()) setTheme(R.style.MeShellDay); super.onCreate(state); store=new Themes(this); draft=store.active(); baseline=draft.json().toString();
        if(state!=null) try { draft=Themes.Spec.read(new org.json.JSONObject(state.getString("draft"))); baseline=state.getString("base",baseline); expanded=state.getBoolean("expanded"); } catch(Exception ignored) { }
        getWindow().setStatusBarColor(Ui.BG); getWindow().setNavigationBarColor(Ui.BG); layout();
        if(state!=null) scroll.post(() -> scroll.scrollTo(0,state.getInt("y")));
    }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putString("draft",draft.json().toString()); out.putString("base",baseline); out.putBoolean("expanded",expanded); out.putInt("y",scroll.getScrollY()); }
    private void layout() {
        FrameLayout page=new FrameLayout(this); page.setBackgroundColor(Ui.BG); LinearLayout root=Ui.bounded(this); Ui.pad(root,16,6,16,8); root.setFocusableInTouchMode(true); page.addView(root,Ui.centred(-1)); setContentView(page);
        LinearLayout head=Ui.row(this); head.addView(new IconView(this,IconView.BACK,getString(R.string.back),v -> onBackPressed()),Ui.size(this,48,48));
        TextView title=Ui.bold(this,getString(R.string.th_title),23,Ui.INK); Ui.pad(title,6,0,0,0); head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        head.addView(new IconView(this,IconView.PLUS,getString(R.string.th_new),v -> name(true,false)),Ui.size(this,48,48)); root.addView(head); Ui.gap(root,6);
        preview=new FrameLayout(this); root.addView(preview,Ui.size(this,-1,getResources().getConfiguration().screenHeightDp<480?76:150));
        scroll=new ScrollView(this); scroll.setVerticalScrollBarEnabled(false); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1)); controls=Ui.column(this); scroll.addView(controls);
        save=Ui.button(this,"",true,v -> apply()); root.addView(save,Ui.size(this,-1,48)); build(false);
    }
    private void build(boolean animate) {
        controls.removeAllViews(); Ui.gap(controls,12); LinearLayout bar=Ui.row(this);
        if(draft.custom()) { bar.addView(Ui.section(this,draft.label()),new LinearLayout.LayoutParams(0,-2,1)); bar.addView(new IconView(this,IconView.COMPOSE,getString(R.string.rename),v -> name(false,false)),Ui.size(this,48,48)); bar.addView(new IconView(this,IconView.TRASH,getString(R.string.delete_2),v -> remove()),Ui.size(this,48,48)); } controls.addView(bar);
        HorizontalScrollView hs=new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); rail=Ui.row(this); hs.addView(rail); controls.addView(hs);
        boolean listed=false; for(Themes.Spec s:store.all()) { boolean selected=s.id.equals(draft.id); if(selected) listed=true; themeChip(hs,selected?draft:s,selected); } if(!listed) themeChip(hs,draft,true);
        Ui.gap(controls,16); controls.addView(Ui.section(this,getString(R.string.th_accent))); LinearLayout colors=Ui.row(this); controls.addView(colors); swatches(colors,draft.day()?DAY_ACCENTS:ACCENTS,draft.accent,v -> { if(Themes.legible(v,draft.bg,draft.panel)) { draft.accent=v; build(false); } else Toast.makeText(this,R.string.th_contrast,Toast.LENGTH_SHORT).show(); });
        colors.addView(new IconView(this,IconView.TUNE,getString(R.string.th_color),v -> color(0)),Ui.size(this,44,48)); Ui.gap(controls,8);
        action(controls,IconView.IMAGE,R.string.th_wall,getString(WALLS[draft.wall]),this::wall);
        action(controls,IconView.FOX,R.string.mascot_title,getString(MASCOTS[draft.mascot]),this::mascot);
        advanced=action(controls,IconView.TUNE,R.string.th_details,"",() -> { expanded=!expanded; details(); if(expanded) Ui.reveal(extra); });
        extra=Ui.column(this); controls.addView(extra); colorRow(R.string.th_bg,draft.bg,1); colorRow(R.string.th_panel,draft.panel,2);
        slider(R.string.th_opacity,draft.opacity,100,"%",true); slider(R.string.th_corner,draft.radius,32," dp",false);
        Switch motion=Ui.toggle(this,getString(R.string.th_motion),draft.motion); motion.setOnCheckedChangeListener((b,on) -> { draft.motion=on; drawPreview(false); updateSave(); }); extra.addView(motion,Ui.size(this,-1,52)); Ui.gap(controls,12);
        details(); drawPreview(animate); updateSave();
    }
    private Button action(LinearLayout parent,int icon,int title,String value,Runnable run) {
        Button b=Ui.button(this,getString(title)+(value.isEmpty()?"":"   ·   "+value),false,v -> run.run()); b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL); b.setTextSize(14); IconView.decorate(b,icon,IconView.CHEVRON,18,Ui.ACCENT); parent.addView(b,Ui.size(this,-1,48)); Ui.gap(parent,6); return b;
    }
private void colorRow(int label,int rgb,int role) {
    Button b=action(extra,IconView.PALETTE,label,"",() -> color(role)); GradientDrawable chip=Ui.shape(this,rgb,999,Ui.MUTED); int side=Ui.dp(this,20); chip.setBounds(0,0,side,side); b.setCompoundDrawablesRelative(chip,null,b.getCompoundDrawablesRelative()[2],null); b.setContentDescription(getString(label)+", "+hex(rgb));
}
private void details() { extra.setVisibility(expanded?View.VISIBLE:View.GONE); IconView.decorate(advanced,IconView.TUNE,expanded?IconView.UP:IconView.DOWN,18,Ui.MUTED); }
    private void themeChip(HorizontalScrollView hs,Themes.Spec s,boolean selected) {
        LinearLayout tile=Ui.row(this); Ui.pad(tile,10,0,10,0); Ui.pressable(tile,s.panel,12,selected?s.accent:Ui.BORDER); tile.setSelected(selected);
        IconView dot=new IconView(this,selected?IconView.CHECK:s.orbit?IconView.ORBIT:IconView.PALETTE,null,null); dot.color(s.accent); dot.glyphSize(17); tile.addView(dot,Ui.size(this,23,40)); TextView text=Ui.bold(this,s.label(),13,s.ink()); Ui.pad(text,4,0,0,0); text.setSingleLine(true); text.setMaxEms(14); text.setEllipsize(android.text.TextUtils.TruncateAt.END); tile.addView(text);
        tile.setOnClickListener(v -> { if(!selected) discard(() -> { draft=s.copy(); baseline=draft.json().toString(); build(true); }); }); LinearLayout.LayoutParams lp=Ui.size(this,-2,46); lp.rightMargin=Ui.dp(this,6); rail.addView(tile,lp);
        if(selected) hs.post(() -> hs.scrollTo(Math.max(0,tile.getLeft()-(hs.getWidth()-tile.getWidth())/2),0));
    }
    private void drawPreview(boolean animate) {
        preview.removeAllViews(); preview.setBackground(Ui.shape(this,draft.bg,16,Ui.BORDER)); preview.setClipToOutline(true);
        LinearLayout scene=Ui.row(this); Ui.pad(scene,14,8,18,8); scene.setBackground(new ThemeBackdrop(this,draft)); preview.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        FoxView pet=new FoxView(this,false,draft); scene.addView(pet,new LinearLayout.LayoutParams(0,-1,.76f)); LinearLayout msgs=Ui.column(this); msgs.setGravity(Gravity.CENTER_VERTICAL); scene.addView(msgs,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout card=Ui.column(this); bubble=card; Ui.pad(card,11,9,11,9); msgs.addView(card); styleBubble();
        for(float fraction:new float[]{.75f,.48f}) { LinearLayout row=Ui.row(this); card.addView(row); View line=new View(this); line.setBackground(Ui.shape(this,Ui.wash(draft.ink(),165),999,0)); row.addView(line,new LinearLayout.LayoutParams(0,Ui.dp(this,4),fraction)); row.setWeightSum(1); Ui.gap(card,4); }
        Ui.gap(msgs,5); TextView reply=Ui.bold(this,"✓✓",13,draft.bg); reply.setGravity(Gravity.CENTER); GradientDrawable shape=new GradientDrawable(); shape.setColor(draft.accent); shape.setCornerRadius(Ui.dp(this,draft.corner(12))); reply.setBackground(shape); LinearLayout.LayoutParams rp=Ui.size(this,56,24); rp.gravity=Gravity.END; msgs.addView(reply,rp);
        preview.setContentDescription(getString(R.string.th_preview)); if(animate && draft.motion) Ui.reveal(scene);
    }
    private void styleBubble() { GradientDrawable bg=new GradientDrawable(); bg.setColor(draft.fill(draft.panel)); bg.setStroke(Ui.dp(this,1),Themes.blend(draft.panel,draft.accent,.27f)); bg.setCornerRadius(Ui.dp(this,draft.corner(16))); bubble.setBackground(bg); }
    private void slider(int title,int value,int max,String unit,boolean opacity) {
        TextView label=Ui.caption(this,getString(title)+"   "+value+unit); Ui.pad(label,4,6,0,0); extra.addView(label); SeekBar seek=new SeekBar(this); seek.setMax(max); seek.setProgress(value); seek.setContentDescription(getString(title)); seek.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT)); seek.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT)); extra.addView(seek,Ui.size(this,-1,44)); seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b,int n,boolean user) { if(!user) return; if(opacity) draft.opacity=n; else draft.radius=n; label.setText(getString(title)+"   "+n+unit); styleBubble(); updateSave(); }
            public void onStartTrackingTouch(SeekBar b) {} public void onStopTrackingTouch(SeekBar b) { drawPreview(false); }
        });
    }
    private void swatches(LinearLayout row,int[] values,int current,java.util.function.IntConsumer change) {
        for(int rgb:values) { FrameLayout hit=new FrameLayout(this); hit.setFocusable(true); hit.setSelected(current==rgb); hit.setContentDescription(hex(rgb)); hit.setOnClickListener(v -> change.accept(rgb)); hit.setBackground(Ui.ripple(this,Ui.shape(this,0,999,0),999));
            IconView dot=new IconView(this,IconView.CHECK,null,null); dot.color(current==rgb?(Color.luminance(rgb)>.35f?0xff172024:0xffffffff):rgb); dot.glyphSize(15); dot.setBackground(Ui.shape(this,rgb,999,Ui.MUTED)); hit.addView(dot,new FrameLayout.LayoutParams(Ui.dp(this,28),Ui.dp(this,28),Gravity.CENTER)); row.addView(hit,new LinearLayout.LayoutParams(0,Ui.dp(this,48),1)); }
    }
    private static String hex(int c) { return String.format(Locale.ROOT,"#%06X",c&0xffffff); }
    private void color(int role) {
        String title=getString(role==0?R.string.th_accent:role==1?R.string.th_bg:R.string.th_panel); LinearLayout box=Ui.column(this); Ui.pad(box,18,10,18,8); int value=role==0?draft.accent:role==1?draft.bg:draft.panel;
        EditText input=Ui.input(this,"#RRGGBB",false); input.setSingleLine(true); input.setText(hex(value)); input.setSelectAllOnFocus(true); box.addView(input); LinearLayout row=Ui.row(this); box.addView(row); swatches(row,role==0?(draft.day()?DAY_ACCENTS:ACCENTS):(draft.day()?DAY_SURFACES:SURFACES),value,v -> input.setText(hex(v)));
        AlertDialog d=new ThemeDialog(this).setTitle(title).setView(box).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save,null).create(); d.setOnShowListener(w -> d.getButton(-1).setOnClickListener(v -> {
            String raw=input.getText().toString().trim(); if(!raw.matches("#?[0-9a-fA-F]{6}")) { input.setError("#RRGGBB"); return; } int rgb=Color.parseColor(raw.startsWith("#")?raw:"#"+raw);
            int a=role==0?rgb:draft.accent,b=role==1?rgb:draft.bg,p=role==2?rgb:draft.panel;
            if(role==1 && Themes.light(b)!=draft.day()) { p=Themes.blend(b,0xffffffff,Themes.light(b)?.40f:.045f); a=Themes.blend(a,Themes.light(b)?0xff000000:0xffffffff,.66f); }
            if(!Themes.legible(a,b,p) || Themes.contrast(Themes.light(b)?0xff354048:0xffc2bbb6,p)<4.5) { input.setError(getString(R.string.th_contrast)); return; }
            draft.bg=b; draft.panel=p; draft.accent=a; d.dismiss(); build(true);
        })); d.show();
    }
    private void wall() {
        ChoiceSheet sh=new ChoiceSheet(this,getString(R.string.th_wall)); int[] icons={IconView.NONE,IconView.SUN,IconView.GRID,IconView.IMAGE,IconView.ORBIT}; for(int i=0;i<WALLS.length;i++) { final int n=i; sh.row(icons[i],getString(WALLS[i]),draft.wall==i,() -> { if(n==3) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),1); else { draft.wall=n; draft.photo=""; build(true); } }); } sh.show();
    }
    private void mascot() { ChoiceSheet sh=new ChoiceSheet(this,getString(R.string.mascot_title)); int[] icons={IconView.FOX,IconView.ROBOT,IconView.NONE}; for(int i=0;i<3;i++) { int n=i; sh.tile(icons[i],getString(MASCOTS[i]),n==draft.mascot?Ui.ACCENT:Ui.MUTED,() -> { draft.mascot=n; build(true); }); } sh.show(); }
    @Override protected void onActivityResult(int r,int result,Intent data) { super.onActivityResult(r,result,data); if(r!=1 || result!=RESULT_OK || data==null || data.getData()==null) return; String uri=data.getData().toString(); Themes.Spec owner=draft; picking=true; updateSave(); ThemeBackdrop.image(this,uri,b -> { if(isDestroyed() || isFinishing()) return; picking=false; if(b!=null && draft==owner) { draft.photo=uri; draft.wall=3; build(true); } else { if(b==null) Toast.makeText(this,R.string.cannot_open_file,Toast.LENGTH_LONG).show(); updateSave(); } }); }
    private boolean dirty() { return !baseline.equals(draft.json().toString()); }
    private void updateSave() { save.setText(!draft.custom() && dirty()?R.string.th_save_as:dirty()?R.string.th_save_apply:R.string.th_apply); save.setEnabled(!picking); }
    private void apply() { if(!draft.custom() && dirty()) { name(true,true); return; } commit(); }
    private void commit() {
        if(draft.wall==3) try { getContentResolver().takePersistableUriPermission(Uri.parse(draft.photo),Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(SecurityException e) { Toast.makeText(this,R.string.th_repick,Toast.LENGTH_LONG).show(); return; }
        String old=""; for(Themes.Spec s:store.all()) if(s.id.equals(draft.id)) old=s.photo; store.apply(draft); releaseUnused(old); setResult(RESULT_OK); finish();
    }
    private void releaseUnused(String old) { if(old.isEmpty()) return; for(Themes.Spec s:store.all()) if(old.equals(s.photo)) return; try { getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(SecurityException ignored) {} }
    private void name(boolean fork,boolean saveNow) { EditText label=Ui.input(this,getString(R.string.name),false); label.setSingleLine(true); label.setFilters(new InputFilter[]{new InputFilter.LengthFilter(44)}); label.setText(fork?getString(R.string.th_custom):draft.label()); label.setSelectAllOnFocus(true); LinearLayout box=Ui.column(this); Ui.pad(box,18,8,18,8); box.addView(label);
        AlertDialog d=new ThemeDialog(this).setTitle(fork?R.string.th_new:R.string.rename).setView(box).setNegativeButton(R.string.cancel,null).setPositiveButton(fork?R.string.create:R.string.save,null).create(); d.setOnShowListener(w -> d.getButton(-1).setOnClickListener(v -> { String title=label.getText().toString().trim(); if(title.isEmpty()) { label.setError(getString(R.string.name)); return; } if(fork) draft.fork(title); else draft.name=title; d.dismiss(); build(true); if(saveNow) commit(); })); d.show(); }
    private void remove() { new ThemeDialog(this).setTitle(getString(R.string.delete_2)+" · "+draft.label()).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.delete_2,(d,w) -> { String old=""; for(Themes.Spec s:store.all()) if(s.id.equals(draft.id)) old=s.photo; boolean active=draft.id.equals(store.active().id); store.remove(draft); releaseUnused(old); if(active) { setResult(RESULT_OK); finish(); } else { draft=store.active(); baseline=draft.json().toString(); build(true); } }).show(); }
    private void discard(Runnable next) { if(!dirty()) next.run(); else new ThemeDialog(this).setTitle(R.string.th_discard).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.th_discard_yes,(d,w) -> next.run()).show(); }
    @Override public void onBackPressed() { discard(this::finish); }
}
