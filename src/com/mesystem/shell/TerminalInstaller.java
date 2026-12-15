package com.mesystem.shell;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.provider.Settings;
import java.io.*;
import java.nio.file.Files;

/** Read-only, temporary URI grant for the one APK in assets, never an arbitrary path or release download. */
public final class TerminalInstaller extends ContentProvider {
    static final int PERMISSION=46,INSTALL=47;
    private static final String NAME="Terminal.apk";
    static final Uri URI=Uri.parse("content://com.mesystem.shell.terminal/"+NAME);
    private static File file(Context c) { return new File(c.getCacheDir(),NAME); }
    static Intent request(Activity a) {
        if(!a.getPackageManager().canRequestPackageInstalls())
            return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName()));
        return new Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(URI,AppRelease.APK_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(Intent.EXTRA_RETURN_RESULT,true);
    }
    static synchronized void stage(Context c) throws Exception {
        File tmp=File.createTempFile("terminal-",".apk",c.getCacheDir());
        try(InputStream in=c.getAssets().open(NAME)) {
            Files.copy(in,tmp.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            PackageManager pm=c.getPackageManager(); int flags=PackageManager.GET_SIGNING_CERTIFICATES;
            PackageInfo apk=pm.getPackageArchiveInfo(tmp.getPath(),flags);
            if(apk==null || !LocalTerminal.PACKAGE.equals(apk.packageName)) throw new IOException(Language.text(R.string.terminal_untrusted));
            AppRelease.verifySigner(pm.getPackageInfo(c.getPackageName(),flags),apk);
            if(!tmp.renameTo(file(c))) throw new IOException(Language.text(R.string.terminal_install_failed));
        } finally { tmp.delete(); }
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return URI.equals(uri)?AppRelease.APK_TYPE:null; }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if(!URI.equals(uri) || !"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] fields,String s,String[] a,String o) {
        if(!URI.equals(uri)) return null;
        if(fields==null) fields=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor result=new MatrixCursor(fields); MatrixCursor.RowBuilder row=result.newRow();
        for(String field:fields) row.add(OpenableColumns.DISPLAY_NAME.equals(field)?NAME:OpenableColumns.SIZE.equals(field)?file(getContext()).length():null);
        return result;
    }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
}
