package com.mesystem.shell;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.view.Gravity;
import android.widget.*;
import static com.mesystem.shell.LauncherIcons.Preset;
import static com.mesystem.shell.Language.text;

/** Preview and manage icons without installing anything or retaining a photo URI. */
final class IconStudio {
    static final int PHOTO=47;
    private static final int SIDE=192;
    private final MainActivity screen;
    private final LauncherIcons store;
    private int color=0xff5c45c7,symbol=IconView.ORBIT;
    IconStudio(MainActivity screen) { this.screen=screen; store=new LauncherIcons(screen); }
    private boolean alive() { return !screen.isDestroyed() && !screen.isFinishing(); }
    private void fail() { if(alive()) AgentDialogs.toast(screen,text(R.string.ic_failed)); }
    void show() {
        if(!alive()) return;
        ChoiceSheet sh=new ChoiceSheet(screen,text(R.string.ic_studio)); sh.body.addView(Ui.caption(screen,text(R.string.ic_help))); Ui.gap(sh.body,12);
        Ui.Grid grid=new Ui.Grid(screen,74,6,4); sh.body.addView(grid,Ui.size(screen,-1,-2));
        Preset active=store.current();
        for(Preset item:Preset.values()) {
            LinearLayout tile=Ui.column(screen); tile.setGravity(Gravity.CENTER); Ui.pad(tile,2,8,2,8);
            Ui.pressable(tile,item==active?Ui.ACCENT_SOFT:Ui.PANEL2,16,item==active?Ui.ACCENT:0); tile.setSelected(item==active);
            ImageView icon=new ImageView(screen); icon.setImageResource(item.image); tile.addView(icon,Ui.size(screen,50,50));
            Ui.gap(tile,6); tile.addView(Ui.bold(screen,text(item.label),12,item==active?Ui.ACCENT:Ui.INK)); grid.addView(tile);
            tile.setOnClickListener(v -> {
                if(item==active) return;
                new ThemeDialog(screen).setTitle(item.label).setIcon(item.image).setMessage(R.string.ic_help)
                    .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.ic_select,(d,n) -> {
                        ChatEngine engine=((MeShellApp)screen.getApplication()).chat();
                        if(engine.busy || engine.cloud().sending()) { AgentDialogs.toast(screen,text(R.string.ic_busy)); return; }
                        try { store.apply(item); sh.dialog.dismiss(); show(); } catch(RuntimeException e) { fail(); }
                    }).show();
            });
        }
        Ui.gap(sh.body,20); sh.body.addView(Ui.section(screen,text(R.string.ic_custom))); sh.body.addView(Ui.caption(screen,text(R.string.ic_shortcuts)));
        sh.row(IconView.PALETTE,text(R.string.ic_create),false,() -> design(null));
        sh.row(IconView.IMAGE,text(R.string.ic_photo),false,() -> screen.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PHOTO));
        for(String id:store.designs()) {
            LinearLayout row=Ui.row(screen); Ui.pressable(row,0,12,0); Ui.pad(row,8,5,8,5);
            ImageView preview=preview(row,40); TextView title=Ui.bold(screen,store.title(id),14,Ui.INK); Ui.pad(title,10,0,4,0);
            row.addView(title,new LinearLayout.LayoutParams(0,-2,1)); sh.body.addView(row);
            row.addView(new IconView(screen,IconView.CHEVRON,null,null),Ui.size(screen,24,40));
            row.setOnClickListener(v -> load(id,art -> { sh.dialog.dismiss(); manage(id,art); }));
            load(id,art -> { if(sh.dialog.isShowing()) preview.setImageBitmap(art); });
        }
        sh.show();
    }
    private void load(String id,java.util.function.Consumer<Bitmap> ready) {
        LauncherIcons.io.execute(() -> {
            try { Bitmap b=store.read(id); screen.runOnUiThread(() -> { if(alive()) ready.accept(b); }); }
            catch(Exception failure) { screen.runOnUiThread(this::fail); }
        });
    }
    private ImageView preview(LinearLayout parent,int size) {
        ImageView image=new ImageView(screen); image.setBackground(Ui.shape(screen,Ui.PANEL2,18,0)); image.setClipToOutline(true);
        LinearLayout.LayoutParams params=Ui.size(screen,size,size); params.gravity=Gravity.CENTER; parent.addView(image,params); return image;
    }
    private void manage(String id,Bitmap art) {
        ChoiceSheet sh=new ChoiceSheet(screen,store.title(id)); preview(sh.body,96).setImageBitmap(art);
        sh.row(IconView.PLUS,text(R.string.ic_pin),false,() -> {
            try { if(!store.pin(id,art)) AgentDialogs.toast(screen,text(R.string.ic_pin_error)); } catch(RuntimeException e) { fail(); }
        });
        sh.row(IconView.COMPOSE,text(R.string.rename),false,() -> AgentDialogs.rename(screen,R.string.rename,store.title(id),name -> {
            store.rename(id,ChatStore.checkedTitle(name),art); show();
        }));
        sh.danger(IconView.TRASH,text(R.string.delete),() -> new ThemeDialog(screen).setTitle(store.title(id)).setMessage(R.string.ic_disable)
            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.delete,(d,n) -> {
                try { store.remove(id); show(); } catch(RuntimeException e) { fail(); }
            }).show()); sh.show();
    }
    void importPhoto(Uri uri) {
        LauncherIcons.io.execute(() -> {
            try {
                Bitmap src=ImageDecoder.decodeBitmap(ImageDecoder.createSource(screen.getContentResolver(),uri),(decoder,info,source) -> {
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setTargetSampleSize(Math.max(1,Math.max(Math.max(w,h)/768,Math.min(w,h)/SIDE)));
                });
                int x=src.getWidth()/2,y=src.getHeight()/2,r=Math.min(x,y); if(r<1) throw new IllegalArgumentException();
                Bitmap icon=Bitmap.createBitmap(SIDE,SIDE,Bitmap.Config.ARGB_8888); Canvas canvas=new Canvas(icon); canvas.drawColor(Ui.BG);
                canvas.drawBitmap(src,new Rect(x-r,y-r,x+r,y+r),new Rect(0,0,SIDE,SIDE),new Paint(Paint.FILTER_BITMAP_FLAG)); src.recycle();
                screen.runOnUiThread(() -> { if(alive()) design(icon); });
            } catch(Exception e) { screen.runOnUiThread(this::fail); }
        });
    }
    private Bitmap paint() {
        Bitmap b=Bitmap.createBitmap(SIDE,SIDE,Bitmap.Config.ARGB_8888); Canvas canvas=new Canvas(b);
        canvas.drawColor(color); canvas.translate(SIDE*.25f,SIDE*.25f); canvas.scale(SIDE/48f,SIDE/48f);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(Themes.light(color)?0xff132438:Color.WHITE);
        IconView.drawGlyph(canvas,symbol,p,new Path()); return b;
    }
    private void chosen(IconView chip,boolean selected,boolean colors,int value) {
        chip.setSelected(selected);
        chip.color(colors?(selected?(Themes.light(value)?0xff132438:Color.WHITE):value):(selected?Ui.ACCENT:Ui.INK));
        chip.setBackground(Ui.ripple(screen,Ui.shape(screen,colors?value:selected?Ui.ACCENT_SOFT:Ui.PANEL2,14,selected?Ui.ACCENT:0),14));
    }
    private void design(Bitmap photo) {
        ChoiceSheet sh=new ChoiceSheet(screen,text(R.string.ic_create)); ImageView image=preview(sh.body,100);
        image.setImageBitmap(photo==null?paint():photo); Ui.gap(sh.body,14);
        if(photo==null) {
            int[] palette={0xff5c45c7,0xff5cdac1,0xff14324b,0xffffb27d,0xffac2861,0xfff3dc8a};
            int[] shapes={IconView.ORBIT,IconView.FOX,IconView.TERMINAL,IconView.ROBOT,IconView.CHAT,IconView.STAR};
            for(boolean colors:new boolean[]{true,false}) {
                Ui.Grid grid=new Ui.Grid(screen,46,5,6); sh.body.addView(grid,Ui.size(screen,-1,-2));
                for(int value:colors?palette:shapes) {
                    IconView chip=new IconView(screen,colors?IconView.CHECK:value,text(colors?R.string.ic_color:R.string.ic_shape)+" "+(grid.getChildCount()+1),v -> {
                        if(colors) color=value; else symbol=value; image.setImageBitmap(paint());
                        for(int i=0;i<grid.getChildCount();i++) {
                            IconView chipAt=(IconView)grid.getChildAt(i);
                            chosen(chipAt,v==chipAt,colors,(Integer)chipAt.getTag());
                        }
                    });
                    chip.setTag(value); chosen(chip,colors?value==color:value==symbol,colors,value);
                    chip.setMinimumHeight(Ui.dp(screen,48)); grid.addView(chip);
                }
                Ui.gap(sh.body,10);
            }
        }
        EditText title=AgentDialogs.entry(screen,"MeShell",text(R.string.name),android.text.InputType.TYPE_CLASS_TEXT); sh.body.addView(title); Ui.gap(sh.body,14);
        sh.body.addView(Ui.button(screen,text(R.string.save),true,v -> {
            String name;
            try { name=ChatStore.checkedTitle(title.getText().toString()); } catch(Exception e) { title.setError(e.getMessage()); return; }
            Bitmap result=photo==null?paint():photo; sh.dialog.dismiss();
            LauncherIcons.io.execute(() -> {
                try { store.create(name,result); screen.runOnUiThread(this::show); }
                catch(Exception e) { screen.runOnUiThread(this::fail); }
            });
        }),Ui.size(screen,-1,50)); sh.show();
    }
}
