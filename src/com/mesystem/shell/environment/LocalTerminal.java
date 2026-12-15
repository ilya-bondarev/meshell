package com.mesystem.shell;

import android.content.ContentProviderClient;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.os.Bundle;
import java.io.File;
import java.io.IOException;

/** Resolves only the signed, bundled runtime. Backend selection never changes on a failed command. */
final class LocalTerminal {
    static final String PACKAGE="me.sh.term";
    static final int MISSING=0,READY=1,UNTRUSTED=2;
    private final Context context;
    final int state;
    final ShellPaths paths;
    static synchronized boolean adb(Context c) {
        SharedPreferences prefs=c.getSharedPreferences("broker",Context.MODE_PRIVATE);
        // An upgrade keeps the old, paired shell. New installs never require the bootstrap provider.
        if(!prefs.contains("use-adb")) prefs.edit().putBoolean("use-adb",prefs.contains("token")).apply();
        return prefs.getBoolean("use-adb",false);
    }
    static synchronized void select(Context c,boolean adb) {
        c.getSharedPreferences("broker",Context.MODE_PRIVATE).edit().putBoolean("use-adb",adb).apply();
    }
    LocalTerminal(Context context) {
        this.context=context;
        ProviderInfo info=context.getPackageManager().resolveContentProvider(PACKAGE+".connect",0);
        if(info==null) {
            int found;
            try { context.getPackageManager().getPackageInfo(PACKAGE,0); found=UNTRUSTED; }
            catch(PackageManager.NameNotFoundException e) { found=MISSING; }
            state=found;
        } else state=trusted(info)?READY:UNTRUSTED;
        File directory=state==READY?new File(info.applicationInfo.dataDir):new File(context.getDataDir().getParentFile(),PACKAGE);
        paths=ShellPaths.local(directory);
    }
    private boolean trusted(ProviderInfo info) {
        return info!=null && PACKAGE.equals(info.packageName) && info.applicationInfo.uid!=android.os.Process.myUid() &&
            context.getPackageManager().checkSignatures(context.getPackageName(),PACKAGE)==PackageManager.SIGNATURE_MATCH;
    }
    ContentProviderClient acquire() throws IOException {
        if(state!=READY) throw new IOException(Language.text(state==MISSING?R.string.terminal_missing:R.string.terminal_untrusted));
        ContentProviderClient client=context.getContentResolver().acquireUnstableContentProviderClient(PACKAGE+".connect");
        if(client==null) throw new IOException(Language.text(R.string.terminal_unavailable));
        return client;
    }
    int endpoint(ContentProviderClient client,byte[] key) throws Exception {
        Bundle reply=client.call("connect",null,null);
        ProviderInfo info=context.getPackageManager().resolveContentProvider(PACKAGE+".connect",0);
        if(!trusted(info) || !paths.root.equals(info.applicationInfo.dataDir)) throw new IOException(Language.text(R.string.terminal_untrusted));
        byte[] bytes=reply==null?null:reply.getByteArray("key");
        if(bytes==null || bytes.length!=key.length || reply.getInt("port")<=0 || reply.getInt("port")>65535)
            throw new IOException(Language.text(R.string.terminal_unavailable));
        System.arraycopy(bytes,0,key,0,key.length); java.util.Arrays.fill(bytes,(byte)0);
        return reply.getInt("port");
    }
}
