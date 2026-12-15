package com.mesystem.shell;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.format.Formatter;
import android.widget.*;
import java.util.Locale;
import services.voice.SpeechPack;

/** One sheet: choosing or downloading data is never consent to open the microphone. */
final class DictationSheet {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Context c;
    private final DictationPacks packs;
    private final ChoiceSheet sheet;
    private final Runnable start,type;
    private SpeechPack pack;
    private String code;
    private OpenAiClient.Cancel pending;

    DictationSheet(Context c,DictationPacks packs,Runnable start,Runnable type) {
        this.c=c; this.packs=packs; this.start=start; this.type=type;
        sheet=new ChoiceSheet(c,Language.text(R.string.voice_dictate));
        String selected=packs.selected(); pack=SpeechPack.find(selected);
        if(pack==null) {
            pack=SpeechPack.ALL.get(0);
            for(SpeechPack p:SpeechPack.ALL) if(packs.ready(p)) { pack=p; break; }
            code=pack.preferred(Language.locale().getLanguage());
        } else code=SpeechPack.code(selected);
    }
    void show(Runnable closed) {
        sheet.dialog.setOnDismissListener(d -> { cancel(); closed.run(); });
        overview(0); sheet.show();
    }
    void close() { cancel(); sheet.dialog.dismiss(); }
    private void cancel() {
        OpenAiClient.Cancel job=pending; pending=null;
        if(job!=null) job.stop();
    }
    private void clear() {
        sheet.body.removeAllViews(); ((ScrollView)sheet.body.getParent()).scrollTo(0,0);
        Ui.reveal(sheet.body);
    }
    private static String language(String code) {
        Locale lang=Locale.forLanguageTag(code.replace('_','-'));
        String name=lang.getDisplayName(Language.locale());
        return name.substring(0,1).toUpperCase(Language.locale())+name.substring(1);
    }
    private String names(SpeechPack model) {
        StringBuilder list=new StringBuilder();
        for(String lang:model.languages) {
            if(list.length()>0) list.append(" · ");
            list.append(language(lang));
        }
        return list.toString();
    }
    private String size(int bytes) { return Formatter.formatShortFileSize(c,bytes); }
    private void hint(String message,int tone) {
        TextView label=Ui.caption(c,message); label.setTextColor(tone); Ui.pad(label,6,3,6,10); sheet.body.addView(label);
    }
    private void button(int icon,String title,Runnable click) {
        Button button=Ui.button(c,title,true,v -> click.run());
        IconView.decorate(button,icon,0,18,Ui.BG); sheet.body.addView(button,Ui.size(c,-1,-2));
    }
    private void choose(String choice) {
        packs.select(choice); close(); start.run();
    }
    private void overview(int notice) {
        clear(); boolean installed=packs.ready(pack);
        hint(Language.text(R.string.voice_text_notice),Ui.MUTED);
        if(notice!=0) hint(Language.text(notice),notice==R.string.dictation_ready?Ui.ACCENT:Ui.DANGER);
        Ui.MenuRow row=new Ui.MenuRow(c,IconView.LANGUAGE,Ui.ACCENT,language(code),
            c.getString(R.string.dictation_package,names(pack)),this::languages);
        Ui.pressable(row,Ui.PANEL2,16,0); sheet.body.addView(row); Ui.gap(sheet.body,10);
        hint(c.getString(installed?R.string.dictation_installed:R.string.dictation_source,size(pack.installedBytes())),Ui.MUTED);
        if(installed) {
            button(IconView.MIC,Language.text(R.string.dictation_start),() -> choose(pack.choice(code)));
            Button del=Ui.button(c,Language.text(R.string.dictation_delete),false,v -> confirmDelete());
            del.setTextColor(Ui.DANGER); Ui.gap(sheet.body,6); sheet.body.addView(del,Ui.size(c,-1,-2));
        } else button(IconView.DOWNLOAD,c.getString(R.string.dictation_download,size(packs.downloadSize(pack))),this::download);
        Ui.gap(sheet.body,10); Ui.divider(sheet.body);
        sheet.row(IconView.COMPOSE,Language.text(R.string.dictation_type),false,type);
        sheet.row(IconView.MIC,Language.text(R.string.dictation_android),DictationPacks.ANDROID.equals(packs.selected()),
            () -> choose(DictationPacks.ANDROID));
        hint(Language.text(R.string.dictation_network),Ui.MUTED);
    }
    private void languages() {
        clear();
        sheet.body.addView(Ui.button(c,Language.text(R.string.back),false,v -> overview(0)));
        for(SpeechPack p:SpeechPack.ALL) {
            Ui.gap(sheet.body,12);
            hint(packs.ready(p)?Language.text(R.string.dictation_offline):c.getString(R.string.dictation_download,size(packs.downloadSize(p))),Ui.ACCENT);
            for(String lang:p.languages) {
                boolean current=p==pack && lang.equals(code);
                String nativeName=Locale.forLanguageTag(lang.replace('_','-')).getDisplayName(Locale.forLanguageTag(lang.replace('_','-')));
                String title=language(lang);
                Ui.MenuRow row=new Ui.MenuRow(c,current?IconView.CHECK:IconView.LANGUAGE,current?Ui.ACCENT:Ui.MUTED,
                    title,title.equalsIgnoreCase(nativeName)?"":nativeName,() -> { pack=p; code=lang; overview(0); });
                sheet.body.addView(row);
            }
            Ui.divider(sheet.body);
        }
    }
    private void confirmDelete() {
        clear(); hint(c.getString(R.string.dictation_confirm,names(pack)),Ui.INK);
        button(IconView.TRASH,Language.text(R.string.dictation_delete),() -> overview(packs.remove(pack)?0:R.string.dictation_delete_failed));
        sheet.body.addView(Ui.button(c,Language.text(R.string.cancel),false,v -> overview(0)));
    }
    private void download() {
        if(pending!=null) return;
        clear(); hint(names(pack),Ui.INK);
        ProgressBar bar=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal); bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT)); sheet.body.addView(bar,Ui.size(c,-1,12));
        TextView status=Ui.caption(c,Language.text(R.string.dictation_loading)); Ui.pad(status,6,8,6,16); sheet.body.addView(status);
        OpenAiClient.Cancel job=new OpenAiClient.Cancel(); pending=job;
        sheet.body.addView(Ui.button(c,Language.text(R.string.cancel),false,v -> { cancel(); overview(0); }));
        SpeechPack target=pack;
        new Thread(() -> {
            try {
                int[] last={-1};
                packs.install(target,job,n -> {
                    if(n==last[0]) return;
                    last[0]=n;
                    main.post(() -> {
                        if(pending!=job) return;
                        bar.setProgress(n,Ui.motion()); status.setText(c.getString(R.string.dictation_progress,n));
                    });
                });
                main.post(() -> {
                    if(pending!=job) return;
                    pending=null; packs.select(target.choice(code)); overview(R.string.dictation_ready);
                });
            } catch(Exception failure) {
                main.post(() -> { if(pending==job) { pending=null; overview(R.string.dictation_failed); } });
            }
        },"dictation-pack").start();
    }
}
