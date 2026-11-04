package com.mesystem.shell;

import android.app.AlertDialog;
import android.content.Intent;
import android.widget.LinearLayout;
import android.widget.TextView;
import services.mathematics.MathRules;

/** Mode selection and the mathematics tutor entry point, not a second chat UI. */
final class MathPage {
    static void show(ModulesPage page,LinearLayout body) {
        MathModule module=page.hub.mathematics; MathRules.Sheet sheet=module.sheet();
        body.addView(Ui.text(page.activity,Language.text(R.string.math_description),15,Ui.MUTED)); Ui.gap(body,20);
        if(sheet!=null) {
            TextView count=Ui.text(page.activity,Language.text(R.string.math_queue)+" "+(sheet.position+1)+" / "+sheet.tasks.size(),14,Ui.INK); body.addView(count); Ui.gap(body,12);
        }
        add(page,body,R.string.math_paper,() -> {
            if(module.sheet()==null) { page.toast(Language.text(R.string.math_empty)); return; }
            page.activity.startActivity(new Intent(page.activity,MathPaperActivity.class));
        });
        add(page,body,R.string.math_phone,() -> new AlertDialog.Builder(page.activity).setTitle(Language.text(R.string.math_phone))
            .setMessage(Language.text(R.string.math_phone_later)).setPositiveButton(Language.text(R.string.ok),null).show());
        Ui.gap(body,12); body.addView(Ui.text(page.activity,Language.text(R.string.math_tutor_note),14,Ui.MUTED)); Ui.gap(body,10);
        add(page,body,R.string.math_tutor,() -> {
            ChatEngine chat=((MeShellApp)page.activity.getApplication()).chat();
            if(!chat.ready) { page.toast(Language.text(R.string.loading)); return; }
            chat.openTutor(MathModule.ID,Language.text(R.string.math_tutor),Language.text(R.string.math_tutor_instructions),
                () -> page.toChat.accept(""));
        });
        add(page,body,R.string.math_show_demo,() -> {
            Runnable show=() -> { module.demo(); page.open(MathModule.ID); page.activity.startActivity(new Intent(page.activity,MathPaperActivity.class)); };
            if(module.sheet()==null) show.run();
            else new AlertDialog.Builder(page.activity).setTitle(Language.text(R.string.math_replace_demo)).setNegativeButton(Language.text(R.string.cancel),null)
                .setPositiveButton(Language.text(R.string.ok),(d,w) -> show.run()).show();
        });
    }
    private static void add(ModulesPage page,LinearLayout body,int label,Runnable run) {
        body.addView(Ui.button(page.activity,Language.text(label),false,v -> run.run()),Ui.size(page.activity,-1,52)); Ui.gap(body,10);
    }
}
