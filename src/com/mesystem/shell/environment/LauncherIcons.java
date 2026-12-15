package com.mesystem.shell;

import android.content.*;
import android.content.pm.*;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Android can switch installed launcher aliases; custom imagery belongs to pinned shortcuts. */
final class LauncherIcons {
    enum Preset {
        FOX("Fox",R.drawable.icon,R.string.th_fox), ORBIT("Orbit",R.drawable.launch_orbit,R.string.th_orbit),
        PEAK("Peak",R.drawable.launch_peak,R.string.ic_peak), PROMPT("Prompt",R.drawable.launch_prompt,R.string.terminal);
        final String alias; final int image,label;
        Preset(String name,int image,int label) { alias=".Launcher"+name; this.image=image; this.label=label; }
        ComponentName component(Context c) { return new ComponentName(c,c.getPackageName()+alias); }
    }
    static final Executor io=Executors.newSingleThreadExecutor();
    private final Context app;
    private final PackageManager pm;
    private final SharedPreferences labels;
    private final ShortcutManager pins;
    LauncherIcons(Context c) {
        app=c.getApplicationContext(); pm=app.getPackageManager(); labels=app.getSharedPreferences("launcher-art",Context.MODE_PRIVATE);
        pins=app.getSystemService(ShortcutManager.class);
    }
    Preset current() {
        for(Preset item:Preset.values()) if(pm.getComponentEnabledSetting(item.component(app))==PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return item;
        return Preset.FOX;
    }
    void apply(Preset next) {
        if(Build.VERSION.SDK_INT>=33) Api33.switchTo(app,pm,next);
        else {
            pm.setComponentEnabledSetting(next.component(app),PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP);
            for(Preset item:Preset.values()) if(item!=next)
                pm.setComponentEnabledSetting(item.component(app),PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
        }
    }
    private static final class Api33 {
        static void switchTo(Context c,PackageManager pm,Preset next) {
            List<PackageManager.ComponentEnabledSetting> batch=new ArrayList<>();
            for(Preset item:Preset.values()) batch.add(new PackageManager.ComponentEnabledSetting(item.component(c),
                item==next?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP));
            pm.setComponentEnabledSettings(batch);
        }
    }
    List<String> designs() {
        List<String> list=new ArrayList<>(labels.getAll().keySet()); list.sort(Comparator.comparing(this::title)); return list;
    }
    String title(String id) { return labels.getString(id,"MeShell"); }
    private AtomicFile file(String id) { return new AtomicFile(new File(app.getFilesDir(),"launcher-"+UUID.fromString(id)+".png")); }
    Bitmap read(String id) throws IOException {
        try(InputStream in=file(id).openRead()) {
            Bitmap result=android.graphics.BitmapFactory.decodeStream(in);
            if(result==null) throw new IOException(); return result;
        }
    }
    void create(String name,Bitmap bitmap) throws IOException {
        String id=UUID.randomUUID().toString(); AtomicFile target=file(id); FileOutputStream out=target.startWrite();
        try { if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out)) throw new IOException(); target.finishWrite(out); }
        catch(IOException | RuntimeException e) { target.failWrite(out); throw e; }
        labels.edit().putString(id,name).apply();
    }
    void remove(String id) {
        if(pins!=null) pins.disableShortcuts(Collections.singletonList(id));
        labels.edit().remove(id).apply(); file(id).delete();
    }
    private ShortcutInfo info(String id,String name,Bitmap art) {
        Intent intent=new Intent(app,MainActivity.class).setAction(Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return new ShortcutInfo.Builder(app,id).setIntent(intent).setShortLabel(name).setIcon(Icon.createWithAdaptiveBitmap(art)).build();
    }
    void rename(String id,String name,Bitmap art) {
        if(pins!=null) for(ShortcutInfo item:pins.getPinnedShortcuts()) if(id.equals(item.getId())) {
            if(!pins.updateShortcuts(Collections.singletonList(info(id,name,art)))) throw new IllegalStateException(); break;
        }
        labels.edit().putString(id,name).apply();
    }
    boolean pin(String id,Bitmap bitmap) {
        return pins!=null && pins.isRequestPinShortcutSupported() && pins.requestPinShortcut(info(id,title(id),bitmap),null);
    }
}
