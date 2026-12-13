package com.mesystem.shell;

import android.content.*;
import android.database.sqlite.*;
import android.os.*;
import android.view.ContextThemeWrapper;
import java.io.*;
import java.util.*;
import org.json.*;

/** Run via app_process under shell, with isolated files/database; no account or network access. */
public final class FeatureTests {
    static int checks;
    static void check(boolean ok,String label) { if(!ok) throw new AssertionError(label); checks++; }
    static class Sandbox extends ContextWrapper {
        final File dir;
        Sandbox(Context c,File d) { super(c); dir=d; dir.mkdirs(); }
        @Override public File getFilesDir() { return dir; }
        @Override public File getDatabasePath(String name) { return new File(dir,name); }
        @Override public SQLiteDatabase openOrCreateDatabase(String name,int mode,SQLiteDatabase.CursorFactory factory) { return SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name),factory); }
        @Override public SQLiteDatabase openOrCreateDatabase(String name,int mode,SQLiteDatabase.CursorFactory factory,android.database.DatabaseErrorHandler handler) { return SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name).getPath(),factory,handler); }
    }
    interface Extra { void run(Context c,File root,android.content.res.Resources resources) throws Exception; }
    public static void main(String[] args) { run(args,null); }
    static void run(String[] args,Extra extra) {
        try {
            Looper.prepareMainLooper();
            java.lang.reflect.Method fonts=android.graphics.Typeface.class.getDeclaredMethod("loadPreinstalledSystemFontMap"); fonts.setAccessible(true); fonts.invoke(null);
            Class<?> at=Class.forName("android.app.ActivityThread"); Object thread=at.getMethod("systemMain").invoke(null);
            Context system=(Context)at.getMethod("getSystemContext").invoke(thread);
            for(String field:new String[]{"mBasePackageName","mOpPackageName"}) { java.lang.reflect.Field f=system.getClass().getDeclaredField(field); f.setAccessible(true); f.set(system,"com.android.shell"); }
            java.lang.reflect.Field attribution=system.getClass().getDeclaredField("mAttributionSource"); attribution.setAccessible(true);
            attribution.set(system,new AttributionSource.Builder(android.os.Process.myUid()).setPackageName("com.android.shell").build());
            Context base=system.createPackageContext("com.android.shell",Context.CONTEXT_IGNORE_SECURITY);
            android.app.Application application=new android.app.Application();
            java.lang.reflect.Method attach=android.app.Application.class.getDeclaredMethod("attach",Context.class); attach.setAccessible(true); attach.invoke(application,base);
            java.lang.reflect.Field initial=at.getDeclaredField("mInitialApplication"); initial.setAccessible(true); initial.set(thread,application);
            java.lang.reflect.Field source=ContentResolver.class.getDeclaredField("mPackageName"); source.setAccessible(true); source.set(base.getContentResolver(),"com.android.shell");
            File root=new File(args[0]); Sandbox c=new Sandbox(new ContextThemeWrapper(base,android.R.style.Theme_Material),root);
            checks+=LanguageTests.run(base,args[1]);
            android.content.res.Resources english=LanguageTests.load(base,args[1],"en");
            checks+=ModuleTests.run(english);
            Language.initialize(LanguageTests.load(base,args[1],args.length>2?args[2]:"en"));
            String rootUrl="https://github.com/"+AppRelease.REPO+"/releases/download/v1.10.0/";
            JSONArray assets=new JSONArray(); for(String n:new String[]{"MeShell.apk","SHA256SUMS"}) assets.put(new JSONObject().put("name",n).put("size",4000).put("browser_download_url",rootUrl+n));
            JSONObject release=new JSONObject().put("tag_name","v1.10.0").put("assets",assets);
            check(AppRelease.parse(release,"1.9.0").version.equals("1.10.0") && AppRelease.parse(release,"1.11.0")==null,"only newer stable app releases are offered");
            assets.getJSONObject(0).put("browser_download_url","https://example.invalid/fake.apk");
            boolean wrong=false; try { AppRelease.parse(release,"1.0.0"); } catch(IOException expected) { wrong=true; } check(wrong,"reject foreign release assets");
            String hash=String.join("",Collections.nCopies(64,"a")); check(AppRelease.checksum(hash+"  MeShell.apk\n").equals(hash),"release SHA manifest");
            wrong=false; try { AppRelease.checksum(hash+"  MeShell.apk\n"+hash+"  MeShell.apk"); } catch(IOException expected) { wrong=true; } check(wrong,"reject ambiguous APK checksums");
            java.lang.reflect.Method wal=Class.forName("android.database.sqlite.SQLiteCompatibilityWalFlags").getDeclaredMethod("init",String.class); wal.setAccessible(true); wal.invoke(null,"");
            ChatStore db=new ChatStore(c); long id=db.create();
            db.add(id,"assistant","interrupted","streaming"); db.recover();
            check("interrupted".equals(db.messages(id).get(0).state),"recover interrupted chat without replay");
            db.delete(id); db.close();
            OpenAiClient.Cancel cancel=new OpenAiClient.Cancel(); java.net.Socket socket=new java.net.Socket(); cancel.attachSocket(socket); cancel.stop();
            boolean stopped=false; try { cancel.check(); } catch(IOException e) { stopped=true; } check(stopped && socket.isClosed(),"stop closes socket and prevents next action");
            for(String name:new String[]{"api_key","private_key","Authorization"})
                check(SecretFields.sensitive(name),"secret field classified: "+name);
            check(!SecretFields.sensitive("public_key"),"public key remains visible");
            if(extra!=null) extra.run(c,root,english);
            System.out.println("FEATURE_TESTS_OK "+checks); System.exit(0);
        } catch(Throwable e) { e.printStackTrace(); System.exit(1); }
    }
}
