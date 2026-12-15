package com.mesystem.shell;

import android.app.*;
import android.content.*;
import android.widget.*;

final class ReleaseDialog {
    private final Activity activity;
    private final OpenAiClient.Cancel token=new OpenAiClient.Cancel();
    private AlertDialog dialog;
    private ReleaseDialog(Activity a) { activity=a; }
    static void check(Activity a) { new ReleaseDialog(a).start(null); }
    private boolean live() { return !token.stopped && !activity.isFinishing() && !activity.isDestroyed() && dialog.isShowing(); }
    static Intent openApk(android.net.Uri uri) {
        if(!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()) || !android.provider.MediaStore.AUTHORITY.equals(uri.getAuthority()))
            throw new IllegalArgumentException("Expected a MediaStore download");
        return new Intent(Intent.ACTION_VIEW).setDataAndType(uri,AppRelease.APK_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
    private void downloaded(AppRelease.Download file) {
        if(!live()) return;
        boolean foreground=dialog.getWindow().getDecorView().hasWindowFocus();
        dialog.dismiss();
        // Let Android handle unknown-source permission and the final Install/Update tap.
        // Never launch from the background or relaunch automatically after a cancellation.
        if(foreground) try {
            activity.startActivity(openApk(file.uri)); return;
        } catch(ActivityNotFoundException | SecurityException | IllegalArgumentException ignored) { }
        new ThemeDialog(activity).setTitle(R.string.release_saved)
            .setMessage(activity.getString(R.string.release_open_manually)+"\n\nDownload/MeShell/"+file.name)
            .setNegativeButton(R.string.close,null).setPositiveButton(R.string.release_downloads,(d,w) -> {
                try { activity.startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); }
                catch(ActivityNotFoundException | SecurityException ignored) { }
            }).show();
    }
    private void start(AppRelease release) {
        ProgressBar bar=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal); bar.setIndeterminate(release==null); Ui.pad(bar,24,14,24,14);
        dialog=new ThemeDialog(activity).setTitle(release==null?R.string.release_checking:R.string.release_downloading).setView(bar)
            .setNegativeButton(R.string.cancel,(d,w) -> token.stop()).create(); dialog.setOnCancelListener(d -> token.stop()); dialog.show();
        new Thread(() -> {
            try {
                if(release==null) { AppRelease found=AppRelease.latest(activity,token); activity.runOnUiThread(() -> {
                    if(!live()) return; dialog.dismiss(); if(found==null) { Toast.makeText(activity,R.string.release_current,Toast.LENGTH_LONG).show(); return; }
                    new ThemeDialog(activity).setTitle("MeShell "+found.version).setMessage(android.text.format.Formatter.formatFileSize(activity,found.size)+"  ·  GitHub")
                        .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.release_download,(d,w) -> start(found)).show();
                }); } else {
                    AppRelease.Download file=release.download(activity.getApplicationContext(),token,n -> activity.runOnUiThread(() -> bar.setProgress(n)));
                    activity.runOnUiThread(() -> downloaded(file));
                }
            } catch(Exception e) { activity.runOnUiThread(() -> { if(live()) { dialog.dismiss(); new ThemeDialog(activity).setTitle(R.string.error_2).setMessage(e.getLocalizedMessage()).setPositiveButton(R.string.close,null).show(); } }); }
        },"meshell-release").start();
    }
}
