package com.mesystem.shell;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.text.style.ClickableSpan;
import android.view.*;
import android.webkit.MimeTypeMap;
import android.widget.*;
import java.io.*;
import java.util.Locale;
import org.json.JSONObject;
import static com.mesystem.shell.Language.text;

/** A Markdown destination is data, never an Android file URI or a shell command. */
final class FileLinkSpan extends ClickableSpan {
    private final String link;
    FileLinkSpan(String link) { this.link=link; }
    public void onClick(View source) {
        Context c=source.getContext(); if(!(c instanceof Activity)) return;
        CloudPage cloud=null; boolean local=false;
        for(ViewParent p=source.getParent();p!=null;p=p.getParent()) {
            if(p instanceof CloudPage) { cloud=(CloudPage)p; break; }
            if(p instanceof ChatPage) { local=true; break; }
        }
        Uri uri=Uri.parse(link); String path=uri.getPath(); if(path==null) return;
        if(path.startsWith("/storage/emulated/0/")) path="/sdcard/"+path.substring("/storage/emulated/0/".length());
        JSONObject item=null;
        if(local && link.startsWith("meshell://attachment/")) item=((MeShellApp)c.getApplicationContext()).chat().linkedAttachment(link);
        String name=item==null?new File(path).getName():item.optString("name");
        ChoiceSheet sheet=new ChoiceSheet(c,name.isEmpty()?text(R.string.file):name);
        TextView detail=Ui.caption(c,link); detail.setTextIsSelectable(true); Ui.pad(detail,6,0,6,10); sheet.body.addView(detail);
        if(cloud!=null) {
            CloudPage page=cloud; String remote=page.sourceThread();
            sheet.body.addView(Ui.caption(c,text(R.string.link_remote)));
            if(!remote.isEmpty()) {
                if(page.canDraftFile() && !name.isEmpty())
                    sheet.row(IconView.COMPOSE,text(R.string.link_request),false,() -> page.draftFile(remote,name));
                Uri codex=Uri.parse("codex://threads").buildUpon().appendPath(remote).build();
                sheet.row(IconView.CLOUD,text(R.string.link_codex),false,() -> view(c,codex,null));
            }
            sheet.row(IconView.ORBIT,text(R.string.link_web),false,() -> view(c,Uri.parse("https://chatgpt.com/codex"),null));
        } else if(local && (item!=null || !link.startsWith("meshell:") && (uri.getAuthority()==null || uri.getAuthority().isEmpty()) && WorkspaceFile.allowed(c,path))) {
            actions(sheet,path,item,name);
        } else sheet.body.addView(Ui.caption(c,text(R.string.link_unavailable)));
        sheet.row(IconView.COPY,text(R.string.link_copy),false,() -> {
            c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(name,link));
            AgentDialogs.toast(c,text(R.string.copied));
        }); sheet.show();
    }
    static void attachment(Context c,JSONObject item) {
        String name=item.optString("name"); ChoiceSheet sheet=new ChoiceSheet(c,name);
        actions(sheet,"",item,name); sheet.show();
    }
    private static void actions(ChoiceSheet sh,String path,JSONObject item,String name) {
        String clean=name.replaceAll("[/\\\\\\p{Cntrl}\\p{Cf}]","_");
        String ext=clean.substring(clean.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        String mime=item!=null?item.optString("mime"):MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        String type=mime==null?"application/octet-stream":mime;
        if(item!=null && "image/jpeg".equals(type) && !ext.equals("jpg") && !ext.equals("jpeg")) clean+=".jpg";
        String target=clean;
        sh.row(IconView.DOWNLOAD,text(R.string.link_save),false,() -> save(sh.c,path,item,target,type,false));
        sh.row(IconView.UP,text(R.string.link_view),false,() -> save(sh.c,path,item,target,type,true));
    }
    private static void view(Context c,Uri uri,String mime) {
        Intent intent=new Intent(Intent.ACTION_VIEW,uri);
        if(mime!=null) intent.setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { c.startActivity(intent); } catch(RuntimeException ignored) { AgentDialogs.toast(c,text(R.string.link_no_app)); }
    }
    private static void save(Context c,String path,JSONObject item,String name,String mime,boolean open) {
        Activity screen=(Activity)c; Context app=c.getApplicationContext(); OpenAiClient.Cancel cancel=new OpenAiClient.Cancel();
        ProgressBar bar=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal); bar.setIndeterminate(true); Ui.pad(bar,24,18,24,12);
        AlertDialog dialog=new ThemeDialog(c).setTitle(text(R.string.link_progress)).setView(bar)
            .setNegativeButton(text(R.string.cancel),(d,w) -> cancel.stop()).show();
        dialog.setOnCancelListener(d -> cancel.stop());
        new Thread(() -> {
            try {
                Uri saved=item!=null?DownloadFiles.save(app,Attachments.file(item),name,mime,cancel):
                    DownloadFiles.publish(app,name,mime,cancel,out -> {
                        try { WorkspaceFile.copy(app,path,WorkspaceFile.EXPORT_LIMIT,cancel,out,p -> bar.post(() -> {
                            bar.setIndeterminate(false); bar.setProgress(p);
                        })); } catch(Exception e) { throw new IOException(e); }
                    });
                screen.runOnUiThread(() -> {
                    if(screen.isDestroyed()) return; dialog.dismiss(); AgentDialogs.toast(c,text(R.string.media_saved));
                    if(open && !cancel.stopped && screen.hasWindowFocus()) view(c,saved,mime);
                    else if(open && !cancel.stopped && !screen.isFinishing() && screen.getWindow().getDecorView().isShown()) view(c,saved,mime);
                });
            } catch(Exception e) { screen.runOnUiThread(() -> {
                if(screen.isDestroyed()) return; dialog.dismiss(); if(!cancel.stopped) AgentDialogs.toast(c,text(R.string.link_unavailable));
            }); }
        },"meshell-save-link").start();
    }
}
