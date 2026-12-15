package com.mesystem.shell;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class SettingsPage extends LinearLayout {
    private final ChatEngine chat;
    private final QuotaCard meters;
    private final TextView accountState,modelInfo,usage,limits,secretStatus,scope,packagesState;
    private long configuredThread=-1;
    private final LinearLayout secretRows;
    private final EditText contextSize;
    private final CheckBox agent;
    private final Switch fast;
    private final Button model,reset,codex;
    private int secretRevision=-1;
    private final TextView heading,empty;
    private final EditText search;
    private final ScrollView scroll;
    private final LinearLayout menu;
    private final List<Category> categories=new java.util.ArrayList<>();
    private final java.util.Map<String,LinearLayout> panels=new java.util.LinkedHashMap<>();
    private final java.util.Map<String,Integer> titles=new java.util.HashMap<>();
    private final NotificationPanel notifications;
    private final Ui.MenuRow noticesRow;
    private int menuTop;
    private String route="";
    private static String t(int id) { return Language.text(id); }
    SettingsPage(Context context,ChatEngine chat,Runnable account,Runnable back,Runnable importFile,Runnable themes) {
        super(context); this.chat=chat; setOrientation(VERTICAL); setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        LinearLayout header=Ui.row(context); Ui.pad(header,8,6,16,6);
        header.addView(new IconView(context,IconView.BACK,t(R.string.back),v -> { if(!back()) back.run(); }),Ui.size(context,48,48));
        heading=Ui.pageTitle(context,t(R.string.settings)); header.addView(heading,new LayoutParams(0,-2,1)); addView(header);
        scroll=new ScrollView(context); scroll.setVerticalScrollBarEnabled(false); scroll.setFillViewport(true);
        addView(scroll,new LayoutParams(-1,0,1));
        LinearLayout body=Ui.bounded(context); Ui.pad(body,16,4,16,24); scroll.addView(body,Ui.centred(-2));
        menu=Ui.column(context); body.addView(menu);
        search=Ui.input(context,t(R.string.set_search),false); search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        menu.addView(Ui.searchBox(context,search));
        Category profile=category(R.string.set_profile);
        accountState=row(profile,IconView.PERSON,Ui.ACCENT,R.string.chatgpt_account,t(R.string.not_connected),account).detail;
        accountState.setMaxLines(1); accountState.setEllipsize(TextUtils.TruncateAt.END);
        section(body,profile,"chat",IconView.CHAT,Ui.LAVENDER,R.string.set_chat,chat.advanced()?t(R.string.set_chat_hint):t(R.string.model),R.string.ag_fast,R.string.auto_title,R.string.ctx_auto);
        section(body,profile,"limits",IconView.CHART,Ui.GOOD,R.string.subscription_limits,"",R.string.reset_limit,R.string.chatgpt_limits);
        row(profile,IconView.NOTES,Ui.ACCENT,R.string.ps_personal,t(R.string.ps_personal_hint),() -> ProjectDialogs.memory(context,chat,null),R.string.ps_assign);
        Category general=category(R.string.set_general);
        row(general,IconView.GRID,Ui.ACCENT,R.string.ws_layout,t(chat.advanced()?R.string.ws_layout_note:R.string.ws_bar),() -> new LayoutEditor(context,chat).show(),R.string.home,R.string.modules,R.string.ws_bar);
        row(general,IconView.IMAGE,Ui.GOOD,R.string.ic_studio,t(R.string.ic_hint),() -> new IconStudio((MainActivity)context).show(),R.string.ic_custom);
        row(general,IconView.PALETTE,Ui.LAVENDER,R.string.th_title,Themes.current.label(),themes,R.string.th_orbit,R.string.th_preview);
        noticesRow=section(body,general,"notices",IconView.BELL,Ui.ACCENT,R.string.set_notices,t(R.string.nt_allowed),R.string.nt_channel_hint,R.string.nt_results,R.string.nt_names,R.string.nt_active,R.string.nt_done,R.string.nt_error,R.string.nt_test,R.string.nt_away);
        notifications=new NotificationPanel(context,panels.get("notices"),this::refreshNotices);
        row(general,IconView.LANGUAGE,Ui.MUTED,R.string.language,Language.locale().getDisplayLanguage(Language.locale()),() -> {
            ChoiceSheet sheet=new ChoiceSheet(context,t(R.string.language));
            String[] labels=context.getResources().getStringArray(R.array.languages),codes={"en","ru"};
            for(int i=0;i<labels.length;i++) { String code=codes[i]; sheet.row(IconView.LANGUAGE,labels[i],code.equals(Language.locale().getLanguage()),() -> {
                Language.select(context,code); chat.refreshLanguage(); ((android.app.Activity)context).recreate(); }); } sheet.show();
        });
        boolean adb=LocalTerminal.adb(context);
        LocalTerminal runtime=new LocalTerminal(context);
        boolean needsSetup=!adb && runtime.state!=LocalTerminal.READY;
        if(!chat.advanced())
            row(general,IconView.TERMINAL,Ui.ACCENT,R.string.terminal,t(adb?R.string.ws_title:R.string.terminal_shortcut),this::switchWorkspace,R.string.install_packages,R.string.terminal_setup);
        if(chat.advanced()) {
            Category developer=category(R.string.set_advanced);
            section(body,developer,"secrets",IconView.KEY,Ui.LAVENDER,R.string.secrets_and_connections,t(R.string.set_secret_hint),R.string.add_secret,R.string.import_key_file);
            section(body,developer,"tools",IconView.PACKAGE,Ui.ACCENT,R.string.set_tools,t(R.string.set_tools_hint),R.string.install_packages,R.string.terminal_mode,R.string.terminal_setup);
            section(body,developer,"build",IconView.TERMINAL,Ui.WARN,R.string.set_build,t(R.string.set_build_hint),R.string.rs_title,R.string.build_meshell_on_phone,R.string.install_built_meshell);
        }
        Category app=category(R.string.set_app);
        row(app,IconView.TUNE,Ui.ACCENT,R.string.set_mode,t(chat.advanced()?R.string.ws_title:R.string.set_standard),this::switchWorkspace,R.string.ws_title,R.string.ws_exit);
        row(app,IconView.REFRESH,Ui.GOOD,R.string.set_updates,"GitHub",() -> ReleaseDialog.check((android.app.Activity)context),R.string.release_check);
        row(app,IconView.PHONE,Ui.MUTED,R.string.set_android,t(R.string.set_android_hint),() -> {
            try { context.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+context.getPackageName()))); }
            catch(Exception e) { toast(t(R.string.open_meshell_battery_settings_manually)); }
        },R.string.background);
        empty=Ui.caption(context,t(R.string.no_results)); Ui.pad(empty,4,20,4,0); empty.setVisibility(GONE); menu.addView(empty);
        Ui.onQuery(search,this::filter);
        if(chat.advanced()) {
            LinearLayout packages=panels.get("tools");
            LinearLayout mode=group(packages); mode.addView(label(t(R.string.terminal_mode)));
            mode.addView(Ui.bold(context,adb?"ADB shell":t(needsSetup?R.string.terminal_setup:R.string.terminal_local),16,Ui.INK)); Ui.gap(mode,8);
            mode.addView(Ui.caption(context,t(adb?R.string.terminal_adb_confirm:runtime.state==LocalTerminal.UNTRUSTED?R.string.terminal_untrusted:needsSetup?R.string.terminal_missing:R.string.terminal_details))); Ui.gap(mode,10);
            if(runtime.state!=LocalTerminal.UNTRUSTED && (needsSetup || adb)) mode.addView(Ui.button(context,t(needsSetup?R.string.terminal_install:R.string.terminal_use_local),true,v -> ((MainActivity)context).localTerminal()),Ui.size(context,-1,-2));
            if(!adb) mode.addView(Ui.button(context,t(R.string.terminal_use_adb),false,v -> ((MainActivity)context).adbTerminal()),Ui.size(context,-1,-2));
            Ui.gap(packages,14);
            codex=Ui.button(context,"",false,v -> {
                v.setEnabled(false); toast(Language.text(R.string.checking_codex));
                chat.updateCodex(result -> { v.setEnabled(true); toast(result); refresh(); });
            }); packages.addView(codex,Ui.size(context,-1,48)); Ui.gap(packages,20);

            packages.addView(Ui.section(context,t(R.string.packages)));
            LinearLayout tools=group(packages);
            packagesState=Ui.text(context,Language.text(R.string.packages_checking),12,Ui.MUTED); packagesState.setLineSpacing(Ui.dp(context,3),1); tools.addView(packagesState); Ui.gap(tools,12);
            if(!needsSetup) tools.addView(Ui.button(context,Language.text(R.string.install_packages),false,v -> choosePackages()),Ui.size(context,-1,-2));
        } else { packagesState=null; codex=null; }
        LinearLayout thread=group(panels.get("chat"));
        scope=Ui.bold(context,"",14,Ui.ACCENT); scope.setMaxLines(2); scope.setEllipsize(TextUtils.TruncateAt.END); thread.addView(scope); Ui.gap(thread,12); thread.addView(label(Language.text(chat.advanced()?R.string.model_and_effort:R.string.model)));
        model=Ui.button(context,"",false,v -> chooseModel()); thread.addView(model,Ui.size(context,-1,48)); Ui.gap(thread,6);
        fast=Ui.toggle(context,Language.text(R.string.ag_fast),false); fast.setMinimumHeight(Ui.dp(context,48)); thread.addView(fast,Ui.size(context,-1,-2));
        fast.setOnClickListener(v -> { AgentConfig current=chat.configuration(); if(chat.ready && OpenAiClient.fast(chat.modelInfo(current.model))) chat.setConfiguration(chat.threadId(),current.speed(fast.isChecked()),chat.profileId); });
        if(chat.advanced()) {
            modelInfo=Ui.caption(context,""); thread.addView(modelInfo); Ui.gap(thread,16);
            thread.addView(label(Language.text(R.string.input_context_budget_estimated_tokens)));
            contextSize=Ui.input(context,Language.text(R.string.ctx_auto),false); contextSize.setInputType(InputType.TYPE_CLASS_NUMBER); contextSize.setText(chat.configuration().budgetText());
            thread.addView(contextSize,Ui.size(context,-1,48)); Ui.gap(thread,10);
            agent=new CheckBox(context); agent.setText(Language.text(R.string.agent_tools)); agent.setTextColor(Ui.INK); agent.setTextSize(14);
            agent.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT)); agent.setChecked(chat.agentEnabled); thread.addView(agent); Ui.gap(thread,10);
            thread.addView(Ui.button(context,Language.text(R.string.save_chat_settings),true,v -> {
                try { chat.configure(contextSize.getText().toString(),agent.isChecked());
                    contextSize.setText(chat.configuration().budgetText()); toast(Language.text(R.string.settings_saved)); }
                catch(Exception e) { toast(e instanceof NumberFormatException?Language.text(R.string.enter_a_context_number):e.getMessage()); }
        }),Ui.size(context,-1,48)); Ui.gap(thread,12);
        usage=Ui.caption(context,""); thread.addView(usage);

        } else { modelInfo=null; contextSize=null; agent=null; usage=null; }
        Ui.gap(thread,12);
        Switch titles=Ui.toggle(context,Language.text(R.string.auto_title),chat.autoTitle());
        titles.setOnCheckedChangeListener((v,on) -> chat.autoTitle(on)); thread.addView(titles,Ui.size(context,-1,-2));
        thread.addView(Ui.caption(context,Language.text(R.string.title_cost)));
        LinearLayout track=panels.get("limits"); meters=new QuotaCard(context,chat::refreshLimits); track.addView(meters);
        Ui.gap(track,14); LinearLayout quota=group(track);
        limits=Ui.bold(context,"",15,Ui.INK); limits.setLineSpacing(Ui.dp(context,6),1); limits.setTextIsSelectable(true);
        IconView.decorate(limits,IconView.STAR,0,18,Ui.WARN); quota.addView(limits); Ui.gap(quota,14);
        reset=Ui.button(context,Language.text(R.string.reset_limit),false,v -> redeem());
        reset.setTextColor(Ui.ACCENT); IconView.decorate(reset,IconView.REFRESH,0,18,Ui.ACCENT);
        Ui.pressable(reset,Ui.ACCENT_SOFT,14,Ui.HERO_EDGE); quota.addView(reset,Ui.size(context,-1,-2));

        if(chat.advanced()) {
            LinearLayout secrets=group(panels.get("secrets"));
            secretStatus=Ui.text(context,"",12,Ui.DANGER); secrets.addView(secretStatus);
            secretRows=Ui.column(context); secrets.addView(secretRows); Ui.gap(secrets,12);
            secrets.addView(Ui.button(context,Language.text(R.string.add_secret),false,v -> editSecret(null,null,null)),Ui.size(context,-1,-2)); Ui.gap(secrets,8);
            secrets.addView(Ui.button(context,Language.text(R.string.import_key_file),false,v -> importFile.run()),Ui.size(context,-1,-2)); Ui.gap(secrets,8);
            secrets.addView(Ui.button(context,Language.text(R.string.generate_random_secret),false,v -> {
                EditText name=entry(Language.text(R.string.secret_name),false);
                new ThemeDialog(context).setTitle(Language.text(R.string.new_random_secret)).setView(padded(name)).setNegativeButton(Language.text(R.string.cancel),null)
                    .setPositiveButton(Language.text(R.string.create),(d,w) -> { try { chat.tools.vault.generate(name.getText().toString().trim(),32); refreshSecrets(); toast(Language.text(R.string.secret_created)); }
                        catch(Exception e) { toast(e.getMessage()); } }).show();
        }),Ui.size(context,-1,-2));

        LinearLayout device=group(panels.get("build"));
        ShellPaths env=adb?ShellPaths.ADB:runtime.paths;
        String locations=adb?t(R.string.source)+env.source+t(R.string.compilers)+env.tools+t(R.string.build)+env.home+"/build/MeShell.apk":
            "HOME: "+env.home+"\nPREFIX: "+env.tools+"\n\n"+t(R.string.adb_only);
        TextView paths=Ui.text(context,locations,11,Ui.MUTED);
        paths.setTypeface(android.graphics.Typeface.MONOSPACE); paths.setLineSpacing(Ui.dp(context,3),1); paths.setTextIsSelectable(true); device.addView(paths); Ui.gap(device,14);
        device.addView(Ui.button(context,Language.text(R.string.check_environment_and_usb),false,v -> local("environment_info")),Ui.size(context,-1,-2)); Ui.gap(device,8);
        if(adb) {
            device.addView(Ui.button(context,Language.text(R.string.build_meshell_on_phone),false,v -> local("build_self")),Ui.size(context,-1,-2)); Ui.gap(device,8);
            device.addView(Ui.button(context,Language.text(R.string.install_built_meshell),false,v -> local("install_self")),Ui.size(context,-1,-2));
            Ui.gap(device,8); device.addView(Ui.button(context,Language.text(R.string.rs_title),false,v -> restartDialog()),Ui.size(context,-1,50));
        }
        } else { secretRows=null; secretStatus=null; }
        refresh();
    }
    void switchWorkspace() {
        boolean advanced=chat.advanced();
        new ThemeDialog(getContext()).setTitle(t(advanced?R.string.ws_exit:R.string.ws_title))
            .setMessage(advanced?t(R.string.ws_off_note):t(R.string.ws_on_note)+"\n\n"+t(R.string.terminal_download))
            .setNegativeButton(t(R.string.cancel),null).setPositiveButton(t(advanced?R.string.ws_exit:R.string.enable),
                (d,w) -> ((MainActivity)getContext()).switchWorkspace(!advanced)).show();
    }
    private final class Category {
        final LinearLayout block,card;
        final String title;
        final java.util.Map<Ui.MenuRow,String> keys=new java.util.LinkedHashMap<>();
        Category(int resource) {
            Context c=getContext(); block=Ui.column(c); Ui.pad(block,0,18,0,0); menu.addView(block);
            title=t(resource).toLowerCase(Language.locale());
            TextView label=Ui.bold(c,t(resource),13,Ui.MUTED); Ui.pad(label,6,0,0,8); label.setAccessibilityHeading(true); block.addView(label);
            card=Ui.card(c);
            Ui.pad(card,3,3,3,3); block.addView(card);
        }
        boolean filter(String query) {
            boolean all=title.contains(query),matches=false;
            for(Ui.MenuRow item:keys.keySet()) {
                boolean found=all || keys.get(item).contains(query) || item.detail.getText().toString().toLowerCase(Language.locale()).contains(query);
                item.setVisibility(found?VISIBLE:GONE); matches|=found;
            }
            block.setVisibility(matches?VISIBLE:GONE); return matches;
        }
    }
    private Category category(int title) { Category group=new Category(title); categories.add(group); return group; }
    private Ui.MenuRow row(Category group,int icon,int color,int title,String subtitle,Runnable open,int... words) {
        Ui.MenuRow view=new Ui.MenuRow(getContext(),icon,color,t(title),subtitle,open); group.card.addView(view);
        StringBuilder keys=new StringBuilder(t(title));
        for(int word:words) keys.append(' ').append(t(word));
        group.keys.put(view,keys.toString().toLowerCase(Language.locale())); return view;
    }
    private Ui.MenuRow section(LinearLayout body,Category group,String key,int icon,int color,int title,String subtitle,int... words) {
        LinearLayout panel=Ui.column(getContext()); panels.put(key,panel); titles.put(key,title); panel.setVisibility(GONE); body.addView(panel);
        return row(group,icon,color,title,subtitle,() -> open(key),words);
    }
    private void filter() {
        String query=search.getText().toString().toLowerCase(Language.locale()).trim(); boolean any=false;
        for(Category category:categories) any|=category.filter(query);
        empty.setVisibility(any?GONE:VISIBLE);
    }
    String route() { return route; }
    void open(String key) {
        if(!key.isEmpty() && !panels.containsKey(key)) return;
        if(route.equals(key)) return;
        if(route.isEmpty()) menuTop=scroll.getScrollY();
        android.view.View focus=findFocus();
        if(focus!=null) {
            getContext().getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(),0); focus.clearFocus();
        }
        route=key; heading.setText(t(key.isEmpty()?R.string.settings:titles.get(key)));
        menu.setVisibility(key.isEmpty()?VISIBLE:GONE);
        for(String name:panels.keySet()) panels.get(name).setVisibility(name.equals(key)?VISIBLE:GONE);
        if(key.equals("tools")) loadPackages();
        if(key.equals("notices")) notifications.open();
        refresh(); refreshNotices(); Ui.reveal(key.isEmpty()?menu:panels.get(key));
        scroll.post(() -> { if(key.equals(route)) scroll.scrollTo(0,key.isEmpty()?menuTop:0); });
    }
    boolean back() {
        if(!route.isEmpty()) { open(""); return true; }
        if(search.length()>0) { search.setText(""); return true; }
        return false;
    }
    void refreshNotices() { noticesRow.detail.setText(t(notifications.refresh(route.equals("notices")))); }
    private LinearLayout group(LinearLayout body) { LinearLayout card=Ui.card(getContext()); body.addView(card); return card; }
    private TextView label(String text) { TextView v=Ui.bold(getContext(),text,12,Ui.MUTED); Ui.pad(v,2,0,0,8); return v; }
    private LinearLayout padded(android.view.View view) { LinearLayout box=Ui.column(getContext()); Ui.pad(box,22,10,22,4); box.addView(view); return box; }
    private EditText entry(String hint,boolean secret) {
        EditText input=new EditText(getContext()); input.setHint(hint); input.setHintTextColor(Ui.FAINT); input.setTextColor(Ui.INK); input.setTextSize(14);
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
        Ui.cursor(input); return input;
    }
    private void toast(String value) { Toast.makeText(getContext(),value,Toast.LENGTH_LONG).show(); }
    private void chooseModel() {
        ChoiceSheet sheet=new ChoiceSheet(getContext(),Language.text(R.string.model));
        for(String selected:chat.modelChoices()) sheet.row(IconView.CHAT,selected,selected.equals(chat.model),() -> {
            if(!chat.advanced()) { if(!selected.equals(chat.model)) chat.selectModel(selected,"auto"); refresh(); return; }
            ChoiceSheet effort=new ChoiceSheet(getContext(),Language.text(R.string.reasoning_effort)+" · "+selected);
            List<String> levels=chat.effortsFor(selected); levels.add(0,"auto");
            for(String level:levels) effort.row(IconView.TUNE,"auto".equals(level)?Language.text(R.string.ag_auto):level,selected.equals(chat.model) && level.equals(chat.effort),() -> { chat.selectModel(selected,level); refresh(); }); effort.show();
        });
        sheet.row(IconView.REFRESH,Language.text(R.string.refresh_list),false,() -> { toast(Language.text(R.string.loading_model_catalog)); chat.reloadModels(failure -> {
            if(((android.app.Activity)getContext()).isDestroyed()) return; if(!failure.isEmpty()) toast(failure); else chooseModel(); }); }); sheet.show();
    }
    private void redeem() {
        long generation=chat.accountGeneration; JSONArray entries=chat.resetCredits.optJSONArray("credits");
        if(entries==null) entries=chat.resetCredits.optJSONArray("items");
        final JSONArray list=entries;
        if(list!=null && list.length()>0) {
            String[] labels=new String[list.length()];
            for(int i=0;i<labels.length;i++) {
                JSONObject item=list.optJSONObject(i); String expiry=item==null?"":item.optString("expires_at","");
                try { expiry=new SimpleDateFormat("dd.MM HH:mm",Language.locale()).format(Date.from(java.time.Instant.parse(expiry))); } catch(Exception ignored) { }
                labels[i]=Language.text(R.string.reset_2)+(i+1)+(expiry.isEmpty()?"":Language.text(R.string.until)+expiry);
            }
            new ThemeDialog(getContext()).setTitle(Language.text(R.string.available_resets)).setItems(labels,(d,index) -> {
                JSONObject entry=list.optJSONObject(index); confirmReset(generation,entry==null?null:entry.optString("credit_id",entry.optString("id")));
            }).show();
        } else confirmReset(generation,null);
    }
    private void confirmReset(long generation,String id) {
        new ThemeDialog(getContext()).setTitle(Language.text(R.string.use_one_reset))
            .setMessage(Language.text(R.string.one_quota_reset_will_be_used))
            .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.use),(d,w) -> chat.redeemCredit(id,generation)).show();
    }
    void imported(String name,String value) { editSecret(name,null,value); }
    private void editSecret(String existing,String existingKind,String imported) {
        Context c=getContext(); LinearLayout form=Ui.column(c); Ui.pad(form,22,8,22,8);
        EditText name=entry(Language.text(R.string.secret_name),false); if(existing!=null) name.setText(existing); form.addView(name);
        String[] kinds={"secret","json"}; Spinner type=new Spinner(c);
        type.setAdapter(new ArrayAdapter<>(c,android.R.layout.simple_spinner_dropdown_item,kinds));
        for(int i=0;i<kinds.length;i++) if(kinds[i].equals(existingKind)) type.setSelection(i); form.addView(type);
        EditText value=entry(Language.text(R.string.new_value_or_json),true); value.setMinLines(4); value.setMaxLines(9);
        if(imported!=null) value.setText(imported); form.addView(value);
        AlertDialog dialog=new ThemeDialog(c).setTitle(existingKind==null?Language.text(R.string.add_secret):Language.text(R.string.replace_secret))
            .setView(form).setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.save),null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                String key=name.getText().toString().trim(),kind=kinds[type.getSelectedItemPosition()],text=value.getText().toString();
                if(text.isEmpty()) throw new IllegalArgumentException(Language.text(R.string.enter_a_value));
                Object data=kind.equals("secret")?text:new JSONObject(text);
                chat.tools.vault.put(key,kind,data); refreshSecrets(); dialog.dismiss();
            } catch(Exception e) { toast(Language.text(R.string.not_saved)+e.getMessage()); }
        })); dialog.show();
    }
    private void refreshSecrets() {
        try {
            JSONArray names=chat.tools.vault.list(); secretRows.removeAllViews(); secretRevision=chat.tools.vault.revision;
            if(names.length()>0) Ui.gap(secretRows,10);
            for(int i=0;i<names.length();i++) {
                JSONObject item=names.getJSONObject(i); String name=item.getString("name"),kind=item.getString("kind");
                LinearLayout row=Ui.row(getContext()); Ui.pad(row,12,0,8,0); Ui.pressable(row,Ui.PANEL2,14,0);
                IconView key=new IconView(getContext(),IconView.KEY,null,null); key.color(Ui.LAVENDER); key.glyphSize(18); row.addView(key,Ui.size(getContext(),24,44));
                TextView title=Ui.text(getContext(),name,13,Ui.INK); title.setSingleLine(true); title.setEllipsize(TextUtils.TruncateAt.MIDDLE); Ui.pad(title,10,0,8,0);
                row.addView(title,new LinearLayout.LayoutParams(0,-2,1)); row.addView(Ui.chip(getContext(),kind,Ui.MUTED,Ui.PANEL3));
                row.setContentDescription(Language.text(R.string.secret)+name+" · "+kind);
                row.setOnClickListener(v -> new ThemeDialog(getContext()).setTitle(name)
                    .setItems(new String[]{Language.text(R.string.replace_value),Language.text(R.string.delete_2)},(d,which) -> {
                        if(which==0) editSecret(name,kind,null);
                        else new ThemeDialog(getContext()).setTitle(Language.text(R.string.delete_3)+name+"?").setNegativeButton(Language.text(R.string.cancel),null)
                            .setPositiveButton(Language.text(R.string.delete_2),(x,y) -> { try { chat.tools.vault.remove(name); refreshSecrets(); } catch(Exception e) { toast(e.getMessage()); } }).show();
                    }).show());
                LinearLayout.LayoutParams lp=Ui.size(getContext(),-1,48); lp.bottomMargin=Ui.dp(getContext(),6); secretRows.addView(row,lp);
            }
        } catch(Exception e) { secretStatus.setText(Language.text(R.string.vault_error)+e.getMessage()); }
    }
    private void loadPackages() {
        Context c=getContext();
        if(!LocalTerminal.adb(c) && new LocalTerminal(c).state!=LocalTerminal.READY) { packagesState.setText(t(R.string.terminal_missing)); return; }
        new Thread(() -> {
            String text;
            try {
                JSONObject installed=new Packages(c).installed(new OpenAiClient.Cancel()); String codex=Packages.version(installed,"codex");
                text=installed.length()==0?Language.text(R.string.packages_missing)
                    :String.format(Language.locale(),Language.text(R.string.packages_state),codex.isEmpty()?"—":codex,installed.length());
            } catch(Exception e) { text=Language.text(R.string.packages_unavailable); }
            String result=text; post(() -> packagesState.setText(result));
        },"meshell-packages-state").start();
    }
    private void choosePackages() {
        Context c=getContext(); LinearLayout form=Ui.column(c); Ui.pad(form,22,10,22,4);
        TextView about=Ui.text(c,Language.text(R.string.packages_source)+"\n\n"+t(R.string.terminal_download),13,Ui.MUTED); about.setLineSpacing(Ui.dp(c,3),1); form.addView(about); Ui.gap(form,10);
        CheckBox build=new CheckBox(c); build.setText(Language.text(R.string.include_build_tools)); build.setTextColor(Ui.INK); build.setTextSize(14);
        build.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT)); form.addView(build);
        ScrollView scroll=new ScrollView(c); scroll.addView(form);
        new ThemeDialog(c).setTitle(Language.text(R.string.packages)).setView(scroll).setNegativeButton(Language.text(R.string.cancel),null)
            .setPositiveButton(Language.text(R.string.install),(d,w) -> installPackages(build.isChecked())).show();
    }
    private void installPackages(boolean build) {
        OpenAiClient.Cancel cancel=new OpenAiClient.Cancel(); TextView output=Ui.text(getContext(),Language.text(R.string.reading_package_index),13,Ui.INK);
        Context c=getContext(); LinearLayout box=Ui.column(c); Ui.pad(box,22,8,22,12);
        ProgressBar progress=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true); progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        box.addView(progress,Ui.size(c,-1,10)); Ui.gap(box,12);
        output.setTextIsSelectable(true); output.setMinLines(2); output.setLineSpacing(Ui.dp(c,4),1); box.addView(output);
        ScrollView scroll=new ScrollView(c); scroll.addView(box);
        AlertDialog dialog=new ThemeDialog(c).setTitle(Language.text(R.string.packages)).setView(scroll)
            .setNegativeButton(Language.text(R.string.stop),(d,w) -> cancel.stop()).create();
        dialog.setOnCancelListener(d -> cancel.stop()); dialog.show();
        List<String> names=new java.util.ArrayList<>(java.util.Arrays.asList(Packages.CORE));
        if(build) names.addAll(java.util.Arrays.asList(Packages.BUILD));
        new Thread(() -> {
            String result;
            try {
                JSONObject value=new Packages(getContext()).install(names,true,new Packages.Progress() {
                    public void update(String text) { post(() -> output.setText(text)); }
                    public void item(int index,int count,String text) { post(() -> {
                        progress.setIndeterminate(false); progress.setMax(count); progress.setProgress(index,Ui.motion()); output.setText(text);
                    }); }
                },cancel);
                result=value.optBoolean("up_to_date")?Language.text(R.string.packages_up_to_date)
                    :String.format(Language.locale(),Language.text(R.string.packages_changed),value.getJSONArray("changed").length())+"\n\n"+Language.text(R.string.codex_cli_ready);
            } catch(Exception e) { result=cancel.stopped?Language.text(R.string.stopped):Language.text(R.string.package_installation_failed)+Packages.message(e); }
            String finalResult=result;
            post(() -> {
                loadPackages();
                ((MainActivity)getContext()).packagesChanged();
                progress.setVisibility(GONE);
                if(dialog.isShowing()) { output.setText(finalResult); dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText(Language.text(R.string.close)); }
            });
        },"meshell-packages").start();
    }
    private void restartDialog() {
        if(!chat.ready || chat.loggingIn) { toast(Language.text(R.string.finish_or_stop_tasks_before_building_installing)); return; }
        chat.history(list -> chat.history("",true,archive -> {
            if(!isAttachedToWindow() || !chat.ready) return;
            list.addAll(archive);
            long current=chat.threadId(); java.util.ArrayList<Long> ids=new java.util.ArrayList<>(); java.util.ArrayList<String> labels=new java.util.ArrayList<>();
            ids.add(current); labels.add(chat.threadTitle);
            for(ChatStore.Conversation c:list) if(c.id!=current) { ids.add(c.id); labels.add(c.title); }
            LinearLayout form=Ui.column(getContext()); Ui.pad(form,22,12,22,8);
            form.addView(label(Language.text(R.string.rs_chat))); Spinner target=new Spinner(getContext());
            target.setAdapter(new ArrayAdapter<>(getContext(),android.R.layout.simple_spinner_dropdown_item,labels)); form.addView(target,Ui.size(getContext(),-1,48));
            Switch rebuild=Ui.toggle(getContext(),Language.text(R.string.rs_rebuild),false), resume=Ui.toggle(getContext(),Language.text(R.string.rs_resume),false);
            form.addView(rebuild); form.addView(resume); Ui.gap(form,8); form.addView(Ui.caption(getContext(),Language.text(R.string.rs_explain)));
            new ThemeDialog(getContext()).setTitle(Language.text(R.string.rs_title)).setView(form).setNegativeButton(Language.text(R.string.cancel),null)
            .setPositiveButton(Language.text(R.string.rs_go),(d,w) -> { try {
                    local("restart_self",new JSONObject().put("rebuild",rebuild.isChecked()).put("continue_chat",resume.isChecked()),ids.get(target.getSelectedItemPosition()));
                } catch(Exception e) { toast(e.toString()); } }).show();
        }));
    }
    private void local(String name) { local(name,new JSONObject(),chat.threadId()); }
    private void local(String name,JSONObject args,long target) {
        if((chat.busy || chat.loggingIn) && !"environment_info".equals(name) && !"restart_self".equals(name)) { toast(Language.text(R.string.finish_or_stop_tasks_before_building_installing)); return; }
        OpenAiClient.Cancel cancel=new OpenAiClient.Cancel(); TextView output=Ui.text(getContext(),Language.text(R.string.running_2)+name,12,Ui.INK);
        output.setTypeface(android.graphics.Typeface.MONOSPACE);
        Ui.pad(output,22,12,22,12); output.setTextIsSelectable(true); ScrollView scroll=new ScrollView(getContext()); scroll.addView(output);
        AlertDialog dialog=new ThemeDialog(getContext()).setTitle(name).setView(scroll).setNegativeButton(Language.text(R.string.stop),(d,w) -> cancel.stop()).create();
        dialog.setOnCancelListener(d -> cancel.stop()); dialog.show();
        new Thread(() -> {
            String result;
            try { JSONObject value=chat.localTool(name,args,cancel,target); value.remove("_image");
                result=value.optBoolean("scheduled")?Language.text(R.string.rs_waiting):value.has("output")?"Exit: "+value.optInt("exit_code")+"\n"+value.optString("output"):value.toString(2); }
            catch(Exception e) { result=cancel.stopped?Language.text(R.string.stopped):e.toString(); }
            String finalResult=result;
            post(() -> { if(dialog.isShowing()) { output.setText(finalResult); dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText(Language.text(R.string.close)); } });
        },"meshell-local-tool").start();
    }
    void refresh() {
        if(contextSize!=null && chat.ready && configuredThread!=chat.threadId()) {
            configuredThread=chat.threadId(); contextSize.setText(chat.configuration().budgetText()); agent.setChecked(chat.agentEnabled);
        }
        accountState.setText(chat.authenticated?chat.authLabel:Language.text(R.string.not_connected));
        if(codex!=null) codex.setText(String.format(Language.locale(),Language.text(R.string.update_codex),chat.codexVersion()));
        scope.setText(chat.threadTitle+(codex!=null?" · "+chat.configuration().name:""));
        model.setText(chat.model+(codex==null?"":" / "+(chat.effortsFor(chat.model).contains(chat.effort)?chat.effort:Language.text(R.string.ag_auto)))+"  ⌄");
        AgentDialogs.showSpeed(fast,chat,chat.model,chat.configuration().fast);
        if(modelInfo!=null) {
            ContextBudget.Window w=chat.window(chat.configuration());
            modelInfo.setText(AgentDialogs.windowInfo(w)+"\n"+Language.text(R.string.ctx_help));
            usage.setVisibility(chat.taskThread==chat.threadId() && chat.contextEstimate>0?VISIBLE:GONE);
            usage.setText(Language.text(R.string.context_2)+chat.contextEstimate+Language.text(R.string.input)+chat.lastInputTokens);
        }
        if(route.equals("limits")) {
            meters.refresh(chat); JSONObject credits=chat.limits.optJSONObject("credits");
            String balance=credits!=null && credits.has("balance")?t(R.string.credits)+credits.optString("balance"):"";
            limits.setText((balance+"\n"+t(R.string.available_resets_2)+chat.availableResets()).trim().replace("\n\n","\n"));
        }
        reset.setEnabled(chat.canResetLimits()); reset.setAlpha(reset.isEnabled()?1:.45f);
        if(route.equals("secrets") && secretRows!=null && secretRevision!=chat.tools.vault.revision) refreshSecrets();
    }
}
