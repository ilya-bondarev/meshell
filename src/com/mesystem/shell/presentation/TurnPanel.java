package com.mesystem.shell;

import android.content.Context;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.TextView;

/** Compact live controls; the plan is a projection of the saved journal, not separate UI state. */
final class TurnPanel {
    static void plan(TextView row,TurnTools.Plan plan) {
        row.setVisibility(plan==null?TextView.GONE:TextView.VISIBLE);
        if(plan==null) { row.setOnClickListener(null); return; }
        Context c=row.getContext();
        String title=Language.text(R.string.turn_plan)+"   "+plan.done+" / "+plan.steps.length;
        row.setText(title+(plan.active<0?"":"   "+plan.steps[plan.active]));
        row.setOnClickListener(v -> {
            ChoiceSheet sheet=new ChoiceSheet(c,title);
            if(!plan.reason.isEmpty()) sheet.body.addView(Ui.text(c,plan.reason,14,Ui.MUTED));
            for(int i=0;i<plan.steps.length;i++) {
                TextView step=i==plan.active?Ui.bold(c,plan.steps[i],16,Ui.ACCENT):Ui.text(c,plan.steps[i],15,Ui.INK);
                Ui.pad(step,4,10,4,10); step.setTextIsSelectable(true); sheet.body.addView(step);
            }
            sheet.show();
        });
    }
    static TextView bar(Context c,int icon) {
        TextView row=Ui.bold(c,"",14,Ui.ACCENT); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setMaxLines(2); row.setEllipsize(TextUtils.TruncateAt.END); row.setMinimumHeight(Ui.dp(c,48));
        Ui.pad(row,14,10,12,10); Ui.pressable(row,Ui.ACCENT_SOFT,16,0); row.setVisibility(TextView.GONE);
        IconView.decorate(row,icon,IconView.CHEVRON,18,Ui.ACCENT); return row;
    }
    static void ask(Context c,ChatEngine engine,long thread,TurnTools.Question q) {
        ChoiceSheet sheet=new ChoiceSheet(c,q.header);
        TextView prompt=Ui.text(c,q.prompt,16,Ui.INK); Ui.pad(prompt,6,4,6,12); sheet.body.addView(prompt);
        java.util.function.Consumer<String> reply=value -> {
            if(!engine.answer(thread,q,value)) AgentDialogs.toast(c,Language.text(R.string.turn_stale));
        };
        for(int i=0;i<q.labels.length;i++) {
            String label=q.labels[i];
            sheet.row(IconView.CHEVRON,label+(q.details[i].isEmpty()?"":"\n"+q.details[i]),false,() -> reply.accept(label));
        }
        sheet.row(IconView.COMPOSE,Language.text(R.string.turn_custom),false,() -> {
            EditText input=Ui.input(c,"",true); input.setMaxLines(6);
            new ThemeDialog(c).setTitle(q.header).setMessage(q.prompt).setView(input).setNegativeButton(R.string.cancel,null)
                .setPositiveButton(R.string.send_message,(d,n) -> {
                    String body=input.getText().toString().trim();
                    if(!body.isEmpty() && body.length()<=ChatEngine.MESSAGE_LIMIT) reply.accept(body);
                    else if(!body.isEmpty()) AgentDialogs.toast(c,Language.text(R.string.a_message_is_limited_to_60_000_characters));
                }).show();
        });
        sheet.row(IconView.CLEAR,Language.text(R.string.turn_skip),false,() -> reply.accept("")); sheet.show();
    }
}
