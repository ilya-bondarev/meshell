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
                    String file=release.download(activity.getApplicationContext(),token,n -> activity.runOnUiThread(() -> bar.setProgress(n)));
                    activity.runOnUiThread(() -> { if(!live()) return; dialog.dismiss(); new ThemeDialog(activity).setTitle(R.string.release_saved)
                        .setMessage("Download/MeShell/"+file).setNegativeButton(R.string.close,null).setPositiveButton(R.string.release_downloads,(d,w) -> {
                            try { activity.startActivity(new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)); } catch(ActivityNotFoundException ignored) { }
                        }).show(); });
                }
            } catch(Exception e) { activity.runOnUiThread(() -> { if(live()) { dialog.dismiss(); new ThemeDialog(activity).setTitle(R.string.error_2).setMessage(e.getLocalizedMessage()).setPositiveButton(R.string.close,null).show(); } }); }
        },"meshell-release").start();
    }
}
