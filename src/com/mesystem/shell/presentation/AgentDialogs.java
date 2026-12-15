package com.mesystem.shell;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;
import org.json.JSONObject;
import java.util.function.Consumer;

final class AgentDialogs {
    static void toast(Context c,String text) { Toast.makeText(c,text,Toast.LENGTH_LONG).show(); }
    static EditText entry(Context c,String value,String hint,int type) {
        EditText e=new EditText(c); e.setTextColor(Ui.INK); e.setHintTextColor(Ui.MUTED); e.setTextSize(14);
        e.setInputType(type); e.setText(value); e.setHint(hint); return e;
    }
    static AlertDialog rename(Context c,int heading,String suggestion,Consumer<String> save) {
        EditText name=entry(c,suggestion,Language.text(R.string.title),InputType.TYPE_CLASS_TEXT); name.setSelectAllOnFocus(true);
        AlertDialog dialog=new ThemeDialog(c).setTitle(heading).setView(name).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save,null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try { save.accept(name.getText().toString()); dialog.dismiss(); }
            catch(IllegalArgumentException | IllegalStateException e) { name.setError(e.getMessage()); }
        })); dialog.show(); return dialog;
    }
    static void showSpeed(Switch control,ChatEngine chat,String model,boolean chosen) {
        JSONObject info=chat.modelInfo(model); String tier=OpenAiClient.fastTier(info);
        control.setEnabled(tier!=null); control.setChecked(tier!=null && chosen);
        String label=Language.text(tier!=null?R.string.ag_fast:!chat.authenticated?R.string.rs_speed_login:info.length()==0?R.string.rs_speed_unknown:R.string.rs_speed_no);
        control.setText(tier!=null && !tier.isEmpty()?label+"\n"+tier:label);
    }
    static void edit(Context c,ChatEngine chat,String title,AgentConfig value,Consumer<AgentConfig> save) {
        LinearLayout form=Ui.column(c); form.setFocusableInTouchMode(true); Ui.pad(form,20,12,20,18);
        form.addView(Ui.text(c,Language.text(R.string.agent_name),12,Ui.MUTED));
        EditText name=entry(c,value.name,Language.text(R.string.name),InputType.TYPE_CLASS_TEXT); name.setBackground(Ui.shape(c,Ui.PANEL2,12,Ui.BORDER)); Ui.pad(name,12,10,12,10); form.addView(name); Ui.gap(form,10);
        form.addView(Ui.text(c,Language.text(R.string.model),12,Ui.MUTED)); Spinner model=new Spinner(c);
        List<String> models=new ArrayList<>(chat.modelChoices()); if(!models.contains(value.model)) models.add(value.model);
        model.setAdapter(new ArrayAdapter<>(c,android.R.layout.simple_spinner_dropdown_item,models.toArray(new String[0])));
        model.setSelection(models.indexOf(value.model)); form.addView(model,Ui.size(c,-1,48));
        form.addView(Ui.text(c,Language.text(R.string.reasoning_effort),12,Ui.MUTED)); Spinner effort=new Spinner(c); form.addView(effort,Ui.size(c,-1,48));
        Switch fast=Ui.toggle(c,Language.text(R.string.ag_fast),value.fast); fast.setMinimumHeight(Ui.dp(c,48)); form.addView(fast,Ui.size(c,-1,-2));
        Runnable levels=() -> { String selected=models.get(model.getSelectedItemPosition()); List<String> list=chat.effortsFor(selected);
            list.add(0,Language.text(R.string.ag_auto));
            showSpeed(fast,chat,selected,selected.equals(value.model) && value.fast);
            effort.setAdapter(new ArrayAdapter<>(c,android.R.layout.simple_spinner_dropdown_item,list));
            effort.setSelection(Math.max(0,list.indexOf(value.effort))); };
        model.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p,View v,int n,long id) { levels.run(); }
            public void onNothingSelected(AdapterView<?> p) { }
        }); levels.run();
        Switch tools=Ui.toggle(c,Language.text(R.string.phone_tools),value.tools); form.addView(tools,Ui.size(c,-1,50));
        LinearLayout details=Ui.column(c); details.setVisibility(View.GONE); Button more=Ui.button(c,Language.text(R.string.th_details),false,v -> { boolean open=details.getVisibility()!=View.VISIBLE; details.setVisibility(open?View.VISIBLE:View.GONE); IconView.decorate((Button)v,IconView.TUNE,open?IconView.UP:IconView.DOWN,17,Ui.MUTED); if(open) Ui.reveal(details); });
        IconView.decorate(more,IconView.TUNE,IconView.DOWN,17,Ui.MUTED); form.addView(more,Ui.size(c,-1,46)); form.addView(details); Ui.gap(details,12);
        details.addView(Ui.text(c,Language.text(R.string.context_budget_estimated_tokens),12,Ui.MUTED)); EditText budget=Ui.input(c,Language.text(R.string.ctx_auto),false); budget.setInputType(InputType.TYPE_CLASS_NUMBER); budget.setText(value.budgetText()); details.addView(budget); Ui.gap(details,12);
        details.addView(Ui.text(c,Language.text(R.string.agent_instructions),12,Ui.MUTED)); EditText instructions=Ui.input(c,Language.text(R.string.instructions),true); instructions.setText(value.instructions); instructions.setMinLines(2); instructions.setMaxLines(6); details.addView(instructions);
        ScrollView scroll=new ScrollView(c); scroll.addView(form);
        AlertDialog dialog=new ThemeDialog(c).setTitle(title).setView(scroll).setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.save),null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                if(name.getText().toString().trim().isEmpty()) throw new IllegalArgumentException(Language.text(R.string.enter_an_agent_name));
                String selected=models.get(model.getSelectedItemPosition());
                int tokens=chat.window(value.model(selected,"auto")).parse(budget.getText().toString());
                AgentConfig config=new AgentConfig(name.getText().toString(),selected,effort.getSelectedItemPosition()==0?"auto":effort.getSelectedItem().toString(),tokens,tools.isChecked(),instructions.getText().toString(),fast.isEnabled() && fast.isChecked());
                save.accept(config); dialog.dismiss();
            } catch(Exception e) { toast(c,e.getMessage()==null?Language.text(R.string.cannot_save):e.getMessage()); }
        })); dialog.show();
    }
    static void choose(Context c,ChatEngine chat,String current,Consumer<ChatStore.Profile> selected) {
        List<ChatStore.Profile> profiles=chat.profiles();
        if(profiles.isEmpty()) { toast(c,Language.text(R.string.no_agent_profiles)); return; }
        ChoiceSheet sh=new ChoiceSheet(c,Language.text(R.string.agent_profile));
        for(ChatStore.Profile profile:profiles) sh.row(profile.config.tools?IconView.TERMINAL:IconView.CHAT,profile.config.name,profile.id.equals(current),() -> selected.accept(profile)); sh.show();
    }
    static void tasks(Context c,ChatEngine chat,Runnable opened) {
        List<AgentTask> tasks=chat.activeTasks(); if(tasks.isEmpty()) return;
        ChoiceSheet sh=new ChoiceSheet(c,Language.text(chat.advanced()?R.string.active_tasks:R.string.ws_replying)+tasks.size());
        for(AgentTask task:tasks) sh.row(task.parent==null?IconView.CHAT:IconView.BRANCH,
            chat.advanced()?(task.parent==null?"":"↳ "+task.parent.config.name+" / ")+task.label()+" · "+task.phase:task.title,
            false,() -> task(c,chat,task,opened));
        if(tasks.size()>1) sh.danger(IconView.STOP,Language.text(R.string.stop_all),() -> new ThemeDialog(c).setTitle(Language.text(R.string.stop_all_tasks))
            .setMessage(Language.text(chat.advanced()?R.string.commands_may_have_run_stopping_does_not_undo_changes:R.string.ws_stop_note)).setPositiveButton(Language.text(R.string.stop),(x,n) -> chat.cancelAll()).setNegativeButton(Language.text(R.string.cancel),null).show()); sh.show();
    }
    static void task(Context c,ChatEngine chat,AgentTask task,Runnable opened) {
        ChoiceSheet one=new ChoiceSheet(c,task.title);
        one.row(IconView.CHAT,Language.text(R.string.open_chat),false,() -> chat.selectThread(task.thread,opened));
        if(task.parent!=null) {
            one.row(IconView.BRANCH,Language.text(R.string.team_parent),false,() -> chat.selectThread(task.parent.thread,opened));
            one.row(IconView.COMPOSE,Language.text(R.string.live_send),false,() -> {
                EditText input=Ui.input(c,Language.text(R.string.live_hint),true);
                new ThemeDialog(c).setTitle(task.title).setView(input).setNegativeButton(R.string.cancel,null)
                    .setPositiveButton(R.string.live_send,(d,n) -> {
                        if(!chat.redirectAgent(task,input.getText().toString())) toast(c,Language.text(R.string.live_stale));
                    }).show();
            });
        } else if(task.teamLimit>0) one.danger(IconView.BRANCH,Language.text(R.string.team_stop),() -> chat.stopTeam(task));
        one.danger(IconView.STOP,Language.text(R.string.stop_task),() -> chat.cancel(task.thread,task.notificationId)); one.show();
    }
    static void chat(Context c,ChatEngine chat,Runnable origin) {
        if(!chat.ready) return; long thread=chat.threadId(); AgentConfig current=chat.configuration(); ChoiceSheet sh=new ChoiceSheet(c,current.name+" · "+current.model);
        sh.tile(IconView.PERSON,Language.text(R.string.th_profile),Ui.LAVENDER,() -> choose(c,chat,chat.profileId,p -> { chat.setConfiguration(thread,p.config,p.id); toast(c,Language.text(R.string.profile_applied_to_this_chat)); }));
        sh.tile(IconView.TUNE,Language.text(R.string.settings),Ui.ACCENT,() -> edit(c,chat,Language.text(R.string.chat_settings),current,a -> chat.setConfiguration(thread,a,"")));
        sh.tile(IconView.SAVE,Language.text(R.string.th_copy),Ui.GOOD,() -> edit(c,chat,Language.text(R.string.new_profile),current,a -> { chat.saveProfile(UUID.randomUUID().toString(),a); toast(c,Language.text(R.string.profile_saved)); }));
        if(chat.origin(thread)!=0) sh.row(IconView.BACK,Language.text(R.string.ag_origin),false,origin);
        sh.show();
    }
    static void togglePlan(Context c,ChatEngine chat,long thread) {
        boolean next=!chat.planOnly(thread);
        toast(c,Language.text(!chat.planning(thread,next)?R.string.turn_unavailable:next?R.string.turn_safe:R.string.turn_execute));
    }
    static String windowInfo(ContextBudget.Window w) {
        return w.known?String.format(Language.locale(),Language.text(R.string.ctx_info),w.max,w.usable):Language.text(R.string.model_context_limit_unavailable);
    }
    static void context(Context c,ChatEngine chat,long thread) {
        ChoiceSheet sh=new ChoiceSheet(c,Language.text(R.string.chat_context));
        ContextBudget.Window window=chat.window(chat.configuration());
        String info=windowInfo(window);
        if(chat.contextEstimate>0 && chat.taskThread==thread) info+="\n"+String.format(Language.locale(),Language.text(R.string.turn_usage),chat.contextEstimate);
        TextView usage=Ui.text(c,info,14,Ui.MUTED); Ui.pad(usage,12,4,12,12); sh.body.addView(usage);
        sh.row(IconView.ARCHIVE,Language.text(R.string.compact_context),false,() -> confirmCompact(c,chat,thread));
        auto(c,chat,thread,sh);
    }
    static void confirmCompact(Context c,ChatEngine chat,long thread) {
        new ThemeDialog(c).setTitle(Language.text(R.string.compact)).setMessage(Language.text(R.string.compact_old_messages_history_is_kept_uses_chatgpt_quota))
            .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.compact),(x,w) -> chat.compact(thread,text -> toast(c,text))).show();
    }
    private static void auto(Context c,ChatEngine chat,long thread,ChoiceSheet sh) {
        Switch auto=Ui.toggle(c,"AutoCompact",chat.autoCompact(thread)); Ui.pad(auto,14,0,12,0); sh.body.addView(auto,Ui.size(c,-1,52)); auto.setOnCheckedChangeListener((b,on) -> { chat.autoCompact(thread,on); if(on) toast(c,Language.text(R.string.ctx_auto_notice)); });
        Switch reconnect=Ui.toggle(c,Language.text(R.string.ag_auto_resume),chat.reconnect(thread)); Ui.pad(reconnect,14,6,12,6); sh.body.addView(reconnect,Ui.size(c,-1,-2)); reconnect.setOnCheckedChangeListener((b,on) -> chat.reconnect(thread,on));
        sh.row(IconView.NOTES,Language.text(R.string.context_summary_reset),false,() -> new ThemeDialog(c).setTitle(Language.text(R.string.chat_context)).setMessage(chat.compactStatus(thread))
            .setNegativeButton(Language.text(R.string.close),null).setPositiveButton(Language.text(R.string.reset_summary),(x,w) -> { if(chat.busyHere()) toast(c,Language.text(R.string.stop_this_chat_s_task_first)); else { chat.resetCompact(thread); toast(c,Language.text(R.string.next_request_uses_original_history)); } }).show()); sh.show();
    }
}
