package com.mesystem.shell;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.SecureRandom;

/** Runs in the terminal APK's own UID. Only a verified MeShell process can get a session. */
public final class TerminalProvider extends ContentProvider {
    private Process process;
    private byte[] key;
    private int port;
    @Override public boolean onCreate() { return true; }
    @Override public synchronized Bundle call(String method,String arg,Bundle extras) {
        String caller=getCallingPackage();
        if(!"connect".equals(method) || !"com.mesystem.shell".equals(caller) ||
            getContext().getPackageManager().checkSignatures(Binder.getCallingUid(),android.os.Process.myUid())!=PackageManager.SIGNATURE_MATCH)
            throw new SecurityException("MeShell only");
        long identity=Binder.clearCallingIdentity();
        try {
            if(process==null || !process.isAlive()) start();
            Bundle reply=new Bundle(); reply.putByteArray("key",key.clone()); reply.putInt("port",port); return reply;
        } catch(Exception e) { throw new IllegalStateException("Cannot start MeShell Terminal: "+e.getMessage(),e); }
        finally { Binder.restoreCallingIdentity(identity); }
    }
    private void start() throws Exception {
        ShellPaths paths=ShellPaths.local(getContext().getDataDir());
        for(String name:new String[]{paths.home+"/tmp",paths.home+"/bin",paths.workspace,paths.tools}) {
            File dir=new File(name); if(!dir.isDirectory() && !dir.mkdirs()) throw new IOException(name);
        }
        File profile=new File(paths.home,".mkshrc");
        if(!profile.exists()) try(InputStream in=getContext().getAssets().open("mkshrc")) {
            File next=File.createTempFile("profile",".tmp",profile.getParentFile());
            try {
                Files.copy(in,next.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                if(!next.renameTo(profile)) throw new IOException("profile");
            } finally { next.delete(); }
        }
        // No persistent token, no privileged port and no command line secret. EOF on stdin ends the broker.
        byte[] secret=new byte[32]; new SecureRandom().nextBytes(secret);
        Process child=new ProcessBuilder(getContext().getApplicationInfo().nativeLibraryDir+"/libmeshell.so",
            "--local",paths.home,paths.tools,paths.workspace).directory(new File(paths.home))
            .redirectError(new File("/dev/null")).start();
        try {
            child.getOutputStream().write(secret); child.getOutputStream().flush();
            DataInputStream in=new DataInputStream(child.getInputStream());
            long end=android.os.SystemClock.elapsedRealtime()+4000;
            while(in.available()<2 && child.isAlive() && android.os.SystemClock.elapsedRealtime()<end) Thread.sleep(10);
            if(in.available()<2) throw new IOException("broker did not start");
            port=in.readUnsignedShort(); key=secret; process=child;
        } finally { if(child!=process) child.destroyForcibly(); }
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
}
