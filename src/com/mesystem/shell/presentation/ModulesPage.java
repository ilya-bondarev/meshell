package com.mesystem.shell;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

final class ModulesPage extends LinearLayout {
    interface Work<T> { T run(OpenAiClient.Cancel cancel) throws Exception; }
    /** Routes besides module IDs: the catalogue, one catalogue entry and the publishing rules. */
    static final String STORE="@store",ITEM="@store:",RULES="@rules";
    final Activity activity;
    final boolean advanced;
    final ModuleHub hub;
    final Consumer<String> toChat;
    private final Runnable pickModule;
    private final Consumer<JSONObject> saveModule;
    private final FrameLayout stage;
    private final TextView title,subtitle;
    private final IconView back,add,reload,options;
    private final Button mine,catalog;
    private final LinearLayout tabs;
    private final MarketPage market;
    private final ExecutorService io=Executors.newFixedThreadPool(2);
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ArrayDeque<String> history=new ArrayDeque<>();
    private String current="";
    private MonitorPage monitor;
    private boolean active;
    private Runnable leave;
    private long screenEpoch;

    ModulesPage(Activity activity,ModuleHub hub,boolean advanced,Runnable pickModule,Consumer<String> toChat,Consumer<JSONObject> saveModule) {
        super(activity); this.advanced=advanced; this.activity=activity; this.hub=hub; this.pickModule=pickModule; this.toChat=toChat; this.saveModule=saveModule;
        setOrientation(VERTICAL); market=new MarketPage(this);
        LinearLayout heading=Ui.row(activity); Ui.pad(heading,8,10,8,6);
        back=new IconView(activity,IconView.BACK,Language.text(R.string.module_list),v -> back()); heading.addView(back,Ui.size(activity,48,48));
        LinearLayout labels=Ui.column(activity); Ui.pad(labels,12,0,0,0); title=Ui.pageTitle(activity,Language.text(R.string.modules)); title.setSingleLine(true);
        labels.addView(title); Ui.gap(labels,5);
        subtitle=Ui.text(activity,"",12,Ui.MUTED); subtitle.setSingleLine(true); subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(subtitle); heading.addView(labels,new LayoutParams(0,-2,1));
        reload=new IconView(activity,IconView.REFRESH,Language.text(R.string.refresh_catalog),v -> market.refresh()); heading.addView(reload,Ui.size(activity,48,48));
        add=new IconView(activity,IconView.PLUS,Language.text(R.string.add_module),v -> addModule()); heading.addView(add,Ui.size(activity,48,48));
        options=new IconView(activity,IconView.MORE,null,v -> { JSONObject item=module(current); if(item!=null) manage(item); });
        heading.addView(options,Ui.size(activity,48,48)); addView(heading);
        mine=Ui.button(activity,Language.text(R.string.my_modules),true,v -> open("")); catalog=Ui.button(activity,Language.text(R.string.catalog),false,v -> open(STORE));
        tabs=Ui.tabs(activity,mine,catalog); LayoutParams tl=Ui.size(activity,-1,46); tl.setMargins(Ui.dp(activity,16),0,Ui.dp(activity,16),Ui.dp(activity,6)); addView(tabs,tl);
        stage=new FrameLayout(activity); addView(stage,new LayoutParams(-1,0,1)); open("");
    }
    void active(boolean value) {
        boolean resumed=value && !active; active=value; if(monitor!=null) monitor.active(value); if(!value && leave!=null) leave.run();
        if(resumed && (current.equals("mascot") || current.equals(MathModule.ID))) show(current);
    }
    void dispose() { active(false); screenEpoch++; io.shutdown(); }
    String route() { return current; }
    boolean back() {
        if(leave!=null && current.equals("notes")) { show(current); return true; }
        if(current.isEmpty()) return false;
        show(!history.isEmpty()?history.pop():current.startsWith(ITEM) || current.equals(RULES)?STORE:""); return true;
    }
    private static boolean top(String id) { return id.isEmpty() || id.equals(STORE); }
    void open(String id) {
        // Reopening a screen that is already behind this one returns to it, so module ↔ catalogue page links do not loop.
        if(!advanced && RULES.equals(id)) id=STORE;
        if(top(id)) history.clear();
        else if(history.contains(id)) { while(!history.isEmpty() && !history.pop().equals(id)) { } }
        else if(!id.equals(current)) history.push(current);
        show(id);
    }
    private void show(String id) {
        if(leave!=null) { leave.run(); leave=null; }
        if(monitor!=null) { monitor.active(false); monitor=null; }
        current=id; screenEpoch++; stage.removeAllViews();
        if(activity instanceof MainActivity) ((MainActivity)activity).dockChanged();
        boolean root=top(id);
        options.setVisibility(GONE);
        back.setVisibility(root?GONE:VISIBLE); add.setVisibility(root && advanced?VISIBLE:GONE); reload.setVisibility(id.equals(STORE)?VISIBLE:GONE);
        tabs.setVisibility(root?VISIBLE:GONE); Ui.selected(mine,id.isEmpty()); Ui.selected(catalog,id.equals(STORE));
        ((View)title.getParent()).setPadding(Ui.dp(activity,root?12:4),0,0,0);
        if(id.isEmpty()) { heading(Language.text(R.string.modules),""); installed(); return; }
        if(id.equals(STORE)) { heading(Language.text(R.string.modules),Language.text(R.string.catalog_subtitle)); market.store(body()); return; }
        if(id.startsWith(ITEM)) { heading(Language.text(R.string.catalog),""); market.detail(body(),id.substring(ITEM.length())); return; }
        if(id.equals(RULES)) { heading(Language.text(R.string.rules_title),Language.text(R.string.catalog)); market.rules(body()); return; }
        JSONObject module=module(id);
        if(!advanced && module!=null) { options.setVisibility(VISIBLE); options.setContentDescription(activity.getString(R.string.module_options,module.optString("title"))); }
        heading(module==null?id:module.optString("title"),module==null?Language.text(R.string.meshell):byline(module));
        if(module==null || !hub.enabled(id)) {
            LinearLayout box=body(); status(box,Language.text(module==null?R.string.module_not_found:R.string.ws_disabled));
            if(module!=null) action(box,Language.text(R.string.enable),true,() -> { hub.enabled(id,true); show(id); }); return;
        }
        switch(id) {
            case MathModule.ID: MathPage.show(this,body()); break;
            case "notes": notes(); break;
            case "device": monitor=new MonitorPage(activity,hub,advanced); stage.addView(monitor); monitor.active(active); break;
            case "mascot": mascot(); break;
            case "github": github(); break;
            default: extension(id,module); break;
        }
    }
    void heading(String value,String note) { title.setText(value); subtitle.setText(note); }
    void subtitle(String note) { subtitle.setText(note); }
    private JSONObject module(String id) {
        try { JSONArray list=hub.list(); for(int i=0;i<list.length();i++) if(id.equals(list.getJSONObject(i).optString("id"))) return list.getJSONObject(i); } catch(Exception ignored) { }
        return null;
    }
    /** Who stands behind a module: MeShell, a catalogue author or the user. */
    private static String byline(JSONObject module) {
        switch(module.optString("source")) {
            case "builtin": return Language.text(R.string.meshell);
            case "catalog": return (module.optString("github").isEmpty()?module.optString("author"):"@"+module.optString("github"))+(module.optString("version").isEmpty()?"":" · v"+module.optString("version"));
            default: return Language.text(R.string.your_module);
        }
    }
    LinearLayout body() {
        ScrollView scroll=new ScrollView(activity); scroll.setFillViewport(true); scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=Ui.bounded(activity); Ui.pad(body,16,8,16,24); scroll.addView(body,Ui.centred(-2)); stage.addView(scroll); Ui.reveal(scroll); return body;
    }
    private TextView status(LinearLayout parent,String text) { TextView v=Ui.caption(activity,text); v.setTextSize(13); parent.addView(v); Ui.gap(parent,14); return v; }
    private Button action(LinearLayout parent,String label,boolean primary,Runnable run) {
        Button b=Ui.button(activity,label,primary,v -> run.run()); parent.addView(b,Ui.size(activity,-1,50)); Ui.gap(parent,10); return b;
    }
    private LinearLayout card(LinearLayout parent,String heading,String note,int icon,Runnable run) {
        return card(parent,heading,note,Ui.badge(activity,icon,Ui.ACCENT,21),run,null);
    }
    private LinearLayout card(LinearLayout parent,String heading,String note,View badge,Runnable run,Runnable options) {
        LinearLayout card=Ui.row(activity); Ui.pad(card,14,12,options==null?12:6,12);

        if(run!=null) { Ui.pressable(card,Ui.PANEL,18,0); card.setOnClickListener(v -> run.run()); card.setContentDescription(heading); }
        else card.setBackground(Ui.shape(activity,Ui.PANEL,18,0));
        card.addView(badge,Ui.size(activity,40,40));
        LinearLayout texts=Ui.column(activity); Ui.pad(texts,12,2,0,0);
        TextView name=Ui.bold(activity,heading,15,Ui.INK); name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END); texts.addView(name); Ui.gap(texts,5);
        TextView text=Ui.text(activity,note,12,Ui.MUTED); text.setMaxLines(options==null?4:2); text.setLineSpacing(Ui.dp(activity,2),1); text.setEllipsize(android.text.TextUtils.TruncateAt.END); texts.addView(text);
        card.addView(texts,new LayoutParams(0,-2,1));
        if(options!=null) { IconView more=new IconView(activity,IconView.MORE,activity.getString(R.string.module_options,heading),v -> options.run()); more.glyphSize(18); card.addView(more,Ui.size(activity,48,48)); }
        else if(run!=null) { IconView next=new IconView(activity,IconView.CHEVRON,null,null); next.color(Ui.FAINT); next.glyphSize(16); card.addView(next,Ui.size(activity,24,38)); }
        LayoutParams lp=Ui.size(activity,-1,-2); lp.bottomMargin=Ui.dp(activity,10); parent.addView(card,lp); return card;
    }
    /** Installed modules; catalogue updates and pending permission approvals show on the tile. */
    private void installed() {
        LinearLayout body=body();

        Map<String,JSONObject> listed=new HashMap<>();
        try { JSONArray tools=hub.market.tools(); for(int i=0;i<tools.length();i++) listed.put(tools.getJSONObject(i).getString("id"),tools.getJSONObject(i)); } catch(Exception ignored) { }
        try {
            JSONArray modules=hub.list(); subtitle(Language.quantity(R.plurals.module_count,modules.length()));
            boolean hasShortcuts=false,hasOthers=false;
            if(!advanced) for(int i=0;i<modules.length();i++) {
                JSONObject module=modules.getJSONObject(i); int hint=sampleHint(module); if(hint==0) continue;
                if(!hasShortcuts) { body.addView(Ui.section(activity,Language.text(R.string.mod_try))); hasShortcuts=true; }
                int tone=module.optString("id").equals("notes")?Ui.LAVENDER:module.optString("id").equals("device")?Ui.GOOD:Ui.ACCENT;
                installedTile(body,module,Language.text(hint),Ui.badge(activity,MarketPage.glyph(module),tone,21));
            }
            for(int i=0;i<modules.length();i++) {
                JSONObject module=modules.getJSONObject(i); String id=module.getString("id"); JSONObject tool=listed.get(id);
                if(hasShortcuts && sampleHint(module)!=0) continue;
                if(hasShortcuts && !hasOthers) { body.addView(Ui.section(activity,Language.text(R.string.mod_others))); hasOthers=true; }
                boolean enabled=module.optBoolean("enabled"),update=tool!=null && Marketplace.update(tool),waiting=module.optJSONArray("missing")!=null && module.optJSONArray("missing").length()>0;
                String description=module.optString("description");
                String note=!enabled?Language.text(R.string.disabled):update?Language.text(R.string.update_available):waiting?Language.text(R.string.needs_approval):description.isEmpty()?byline(module):description;
                int tone=!enabled?Ui.MUTED:waiting?Ui.WARN:module.has("category")?MarketPage.tint(module):id.equals("device")?Ui.GOOD:id.equals("notes") || id.equals("github")?Ui.LAVENDER:Ui.ACCENT;
                View badge=enabled && !waiting?MarketPage.badge(activity,module,tone,21):Ui.badge(activity,MarketPage.glyph(module),tone,21);
                installedTile(body,module,note,badge);
            }
        } catch(Exception e) { status(body,e.getMessage()); }
        Ui.gap(body,6);
        card(body,Language.text(R.string.catalog),listed.isEmpty()?Language.text(R.string.catalog_invite):Language.quantity(R.plurals.module_count,listed.size())+" · "+Language.text(R.string.catalog_invite),IconView.STORE,() -> open(STORE));
    }
    private int sampleHint(JSONObject module) {
        if(!module.optBoolean("enabled")) return 0;
        switch(module.optString("id")) { case MathModule.ID: return R.string.mod_try_math; case "notes": return R.string.mod_try_notes; case "device": return R.string.mod_try_device; default: return 0; }
    }
    private void installedTile(LinearLayout body,JSONObject module,String note,View badge) {
        String name=module.optString("title"),id=module.optString("id");
        LinearLayout tile=card(body,name,note,badge,() -> open(id),advanced?() -> manage(module):null);
        tile.setContentDescription(name+". "+note); tile.setOnLongClickListener(v -> { manage(module); return true; });
    }
    private void manage(JSONObject module) {
        String id=module.optString("id"); boolean enabled=hub.enabled(id),custom=!hub.builtin(id);
        ChoiceSheet sh=new ChoiceSheet(activity,module.optString("title"));
        sh.row(IconView.POWER,Language.text(enabled?R.string.disable:R.string.enable),false,() -> { hub.enabled(id,!enabled); show(current); });
        if(custom && advanced) {
            boolean listed="catalog".equals(module.optString("source"));
            sh.row(IconView.STORE,Language.text(listed?R.string.catalog_page:R.string.publish_to_catalog),false,() -> { if(listed) open(ITEM+id); else market.publish(id); });
            sh.row(IconView.SAVE,Language.text(R.string.export_module),false,() -> exportModule(id));
        }
        if(advanced) sh.danger(IconView.TRASH,Language.text(R.string.clear_module_data),() -> new ThemeDialog(activity).setTitle(Language.text(R.string.clear_data_for)+module.optString("title")+"»?")
            .setMessage(Language.text(R.string.local_module_data_will_be_deleted)).setNegativeButton(Language.text(R.string.cancel),null)
            .setPositiveButton(Language.text(R.string.clear),(d,w) -> { try { hub.clear(id); show(current); } catch(Exception e) { toast(e.getMessage()); } }).show());
        if(custom) sh.danger(IconView.TRASH,Language.text(R.string.remove_custom_module),() -> new ThemeDialog(activity).setTitle(Language.text(R.string.remove_custom_module)).setMessage(module.optString("title"))
            .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.delete_2),(d,w) -> { hub.remove(id); show(current); }).show()); sh.show();
    }
    /** Every way to get a module, from the catalogue first to raw JSON last. */
    private void addModule() {
        LinearLayout list=Ui.column(activity); Ui.pad(list,14,16,14,8);
        AlertDialog dialog=new ThemeDialog(activity).setTitle(Language.text(R.string.add_module)).setView(list).setNegativeButton(Language.text(R.string.cancel),null).create();
        Object[][] rows={
            {IconView.STORE,R.string.catalog,R.string.add_from_catalog,(Runnable)() -> open(STORE)},
            {IconView.CHAT,R.string.create_with_gpt,R.string.create_with_gpt_note,(Runnable)() -> toChat.accept(Language.text(R.string.create_a_meshell_module_for_me_ask_about_its_purpose_first_t))},
            {IconView.FOLDER,R.string.import_json_file,R.string.import_json_note,pickModule},
            {IconView.COPY,R.string.paste_json,R.string.paste_json_note,(Runnable)this::pasteModule},
            {IconView.SHIELD,R.string.publish_to_catalog,R.string.publish_rules_note,(Runnable)() -> open(RULES)}
        };
        for(Object[] row:rows) {
            LinearLayout item=Ui.row(activity); Ui.pad(item,10,10,10,10); Ui.pressable(item,0x00000000,16,0);
            item.addView(Ui.badge(activity,(Integer)row[0],Ui.ACCENT,20),Ui.size(activity,40,40));
            LinearLayout texts=Ui.column(activity); Ui.pad(texts,12,0,0,0);
            texts.addView(Ui.bold(activity,Language.text((Integer)row[1]),15,Ui.INK)); Ui.gap(texts,3); texts.addView(Ui.text(activity,Language.text((Integer)row[2]),12,Ui.MUTED));
            item.addView(texts,new LayoutParams(0,-2,1)); Runnable run=(Runnable)row[3];
            item.setOnClickListener(v -> { dialog.dismiss(); run.run(); }); list.addView(item,Ui.size(activity,-1,-2));
        }
        dialog.show();
    }
    private void pasteModule() {
        EditText text=edit("JSON: id, title, description, permissions, actions[{id,label,command}]",true); text.setMinLines(8);
        AlertDialog dialog=new ThemeDialog(activity).setTitle(Language.text(R.string.module_definition)).setView(text).setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.add),null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x -> { try { JSONObject value=hub.prepare(new JSONObject(text.getText().toString())); dialog.dismiss(); confirmModule(value); } catch(Exception e) { toast(e.getMessage()); } })); dialog.show();
    }
    void importModule(String text) { try { confirmModule(hub.prepare(new JSONObject(text))); } catch(Exception e) { toast(Language.text(R.string.module_not_added)+e.getMessage()); } }
    private ScrollView modulePreview(JSONObject value) throws Exception {
        TextView text=Ui.text(activity,value.toString(2),12,Ui.INK); text.setTypeface(android.graphics.Typeface.MONOSPACE); text.setTextIsSelectable(true); Ui.pad(text,20,12,20,12);
        ScrollView scroll=new ScrollView(activity); scroll.addView(text); return scroll;
    }
    void preview(String heading,JSONObject value) {
        try { new ThemeDialog(activity).setTitle(heading).setView(modulePreview(value)).setPositiveButton(Language.text(R.string.close),null).show(); } catch(Exception e) { toast(e.getMessage()); }
    }
    /** File and pasted imports show the same permission consent as catalogue installs, with the full JSON one tap away. */
    private void confirmModule(JSONObject value) throws Exception {
        market.consent(Language.text(R.string.import_replace_module),value.optString("title")+" · "+Language.text(R.string.your_module),Ui.badge(activity,IconView.TERMINAL,Ui.ACCENT,22),hub.permissions(value),value.optJSONArray("packages"),
            Language.text(R.string.add),() -> { try { hub.install(value,true); open(""); toast(Language.text(R.string.module_added)); } catch(Exception e) { toast(e.getMessage()); } },
            Language.text(R.string.show_json),() -> { try { new ThemeDialog(activity).setTitle(value.optString("title")).setView(modulePreview(value))
                .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.back),(d,w) -> { try { confirmModule(value); } catch(Exception e) { toast(e.getMessage()); } }).show(); } catch(Exception e) { toast(e.getMessage()); } });
    }
    private void exportModule(String id) {
        try { JSONObject value=hub.export(id);
            new ThemeDialog(activity).setTitle(Language.text(R.string.export_module)).setView(modulePreview(value))
                .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.save_file),(d,w) -> saveModule.accept(value))
                .setNeutralButton(Language.text(R.string.copy_text),(d,w) -> activity.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("module.json",value.toString()))).show();
        } catch(Exception e) { toast(e.getMessage()); }
    }
    private EditText edit(String hint,boolean multiline) {
        return Ui.input(activity,hint,multiline);
    }
    void job(TextView status,Work<JSONObject> work,Consumer<JSONObject> done) {
        status.setText(Language.text(R.string.loading));
        job(work,result -> { status.setText(""); done.accept(result); },status::setText);
    }
    private <T> void job(Work<T> work,Consumer<T> done,Consumer<String> failed) {
        long epoch=screenEpoch; OpenAiClient.Cancel cancel=new OpenAiClient.Cancel();
        io.execute(() -> {
            Runnable report;
            try { T value=work.run(cancel); report=() -> done.accept(value); }
            catch(Exception e) { report=() -> failed.accept(e.getMessage()); }
            Runnable deliver=report;
            main.post(() -> { if(epoch==screenEpoch && !activity.isDestroyed()) deliver.run(); });
        });
    }
    private void details(String title,String value) {
        // Command output keeps its columns: monospace, no wrapping, wide lines scroll sideways.
        TextView text=Ui.text(activity,value,12,Ui.INK); text.setTypeface(android.graphics.Typeface.MONOSPACE); text.setLineSpacing(Ui.dp(activity,2),1); Ui.pad(text,22,12,22,20); text.setTextIsSelectable(true);
        android.widget.HorizontalScrollView wide=new android.widget.HorizontalScrollView(activity); wide.addView(text);
        ScrollView scroll=new ScrollView(activity); scroll.addView(wide);
        new ThemeDialog(activity).setTitle(title).setView(scroll).setPositiveButton(Language.text(R.string.close),null).setNegativeButton(Language.text(R.string.copy_text),(d,w) -> activity.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(title,value))).setNeutralButton(Language.text(R.string.ws_to_draft),(d,w) -> toChat.accept(value)).show();
    }
    void toast(String text) { Toast.makeText(activity,text,Toast.LENGTH_LONG).show(); }
    void browse(String url) {
        try { activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); } catch(ActivityNotFoundException e) { toast(url); }
    }

    private void notes() {
        LinearLayout body=body(); action(body,Language.text(R.string.new_note),true,() -> noteEditor(0,"",""));
        try { JSONArray notes=hub.notes();
            if(notes.length()==0) status(body,Language.text(R.string.no_notes));
            if(notes.length()>0) {
                EditText search=edit(Language.text(R.string.ws_find_note),false); body.addView(Ui.searchBox(activity,search),Ui.size(activity,-1,48)); Ui.gap(body,10);
                LinearLayout rows=Ui.column(activity); body.addView(rows); List<String> haystack=new ArrayList<>();
                for(int i=0;i<notes.length();i++) { JSONObject n=notes.getJSONObject(i); String title=n.optString("title"),text=n.optString("body"); haystack.add((title+"\n"+text).toLowerCase(java.util.Locale.ROOT));
                    card(rows,title,text,IconView.NOTES,() -> noteEditor(n.optLong("id"),title,text)); }
                TextView empty=status(body,Language.text(R.string.no_results)); empty.setVisibility(GONE);
                search.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s,int a,int c,int n) {} public void afterTextChanged(Editable e) {}
                    public void onTextChanged(CharSequence s,int a,int b,int c) { String q=s.toString().trim().toLowerCase(java.util.Locale.ROOT); int matches=0;
                        for(int i=0;i<haystack.size();i++) { boolean show=haystack.get(i).contains(q); rows.getChildAt(i).setVisibility(show?VISIBLE:GONE); if(show) matches++; } empty.setVisibility(matches==0?VISIBLE:GONE); } });
            }
        } catch(Exception e) { status(body,e.getMessage()); }
    }
    private void noteEditor(long initialId,String initialTitle,String initialBody) {
        if(leave!=null) leave.run(); stage.removeAllViews(); screenEpoch++; options.setVisibility(GONE);
        LinearLayout body=Ui.column(activity); Ui.pad(body,16,8,16,14); stage.addView(body);
        EditText name=edit(Language.text(R.string.title),false); name.setText(initialTitle); body.addView(name,Ui.size(activity,-1,52)); Ui.gap(body,10);
        EditText text=edit(Language.text(R.string.write_a_note),true); text.setText(initialBody); text.setGravity(Gravity.TOP); text.setTextSize(17); text.setLineSpacing(Ui.dp(activity,5),1);
        body.addView(text,new LayoutParams(-1,0,1)); Ui.gap(body,10); long[] id={initialId}; boolean[] changed={false};
        TextView state=Ui.text(activity,Language.text(R.string.saved_on_this_phone),11,Ui.MUTED);
        Runnable save=() -> { if(changed[0] && (!name.getText().toString().trim().isEmpty() || !text.getText().toString().trim().isEmpty())) {
            id[0]=hub.saveNote(id[0],name.getText().toString(),text.getText().toString()); changed[0]=false; state.setText(Language.text(R.string.saved_locally));
        } };
        Runnable schedule=() -> { changed[0]=true; state.setText(Language.text(R.string.saving)); main.removeCallbacks(save); main.postDelayed(save,450); };
        TextWatcher watcher=new TextWatcher() { public void beforeTextChanged(CharSequence s,int a,int c,int n) {} public void onTextChanged(CharSequence s,int a,int b,int c) { schedule.run(); } public void afterTextChanged(Editable e) {} };
        name.addTextChangedListener(watcher); text.addTextChangedListener(watcher);
        LinearLayout actions=Ui.row(activity); actions.addView(state,new LayoutParams(0,-2,1));
        actions.addView(new IconView(activity,IconView.CHAT,Language.text(R.string.send_note_to_chat),v -> { save.run(); toChat.accept(text.getText().toString()); }),Ui.size(activity,48,48));
        actions.addView(new IconView(activity,IconView.TRASH,Language.text(R.string.delete_note),v -> new ThemeDialog(activity).setTitle(Language.text(R.string.delete_note_2))
            .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.delete_2),(d,w) -> { main.removeCallbacks(save); changed[0]=false; if(id[0]>0) hub.deleteNote(id[0]); open("notes"); }).show()),Ui.size(activity,48,48));
        body.addView(actions); leave=() -> { main.removeCallbacks(save); save.run(); };
    }
    private void mascot() {
        LinearLayout body=body(); status(body,Language.text(R.string.mascot_description));
        if(!Settings.canDrawOverlays(activity)) {
            status(body,Language.text(R.string.mascot_needs_overlay));
            action(body,Language.text(R.string.allow),true,() -> activity.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+activity.getPackageName()))));
            return;
        }
        boolean running=MascotService.running;
        action(body,Language.text(running?R.string.mascot_hide:R.string.mascot_show),true,() -> {
            try { hub.execute("mascot",running?"stop":"start",new JSONObject(),new OpenAiClient.Cancel()); } catch(Exception e) { toast(e.getMessage()); }
            main.postDelayed(() -> { if(current.equals("mascot")) open("mascot"); },400);
        });
    }
    private boolean offerTerminal(LinearLayout body) {
        if(LocalTerminal.adb(activity)) return false;
        int state=new LocalTerminal(activity).state;
        if(state==LocalTerminal.READY) return false;
        if(state==LocalTerminal.UNTRUSTED) { status(body,Language.text(R.string.terminal_untrusted)); return true; }
        status(body,Language.text(R.string.terminal_missing));
        action(body,Language.text(R.string.terminal_install),true,() -> ((MainActivity)activity).localTerminal());
        return true;
    }
    private void github() {
        LinearLayout body=body();
        if(offerTerminal(body)) return;
        if(!hub.github.connected()) {
            status(body,Language.text(R.string.github_connect_hint));
            action(body,Language.text(R.string.github_create_token),false,() -> activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(GitHubModule.TOKEN_PAGE))));
            action(body,Language.text(R.string.github_add_token),true,this::githubToken);
            return;
        }
        TextView status=status(body,"");
        job(status,c -> hub.execute("github","status",new JSONObject(),c),result -> {
            String output=GitHubModule.output(result);
            try { status.setText(result.optInt("exit_code")==0?Language.text(R.string.github_signed_in_as)+new JSONObject(output).optString("login"):output); } catch(Exception e) { status.setText(output); }
        });
        action(body,Language.text(R.string.github_repositories),false,() -> githubRun(status,"repos",null,Language.text(R.string.github_repositories)));
        EditText repo=edit("owner/repo",false); repo.setText(hub.prefs.getString("github-repo","")); body.addView(repo,Ui.size(activity,-1,52)); Ui.gap(body,10);
        repo.setHint("owner/repo · https://github.com/…");
        int[] labels={R.string.github_repository,R.string.github_issues,R.string.github_pull_requests,R.string.github_runs};
        String[] names={"repo","issues","prs","runs"};
        for(int i=0;i<names.length;i++) { String name=names[i],label=Language.text(labels[i]);
            action(body,label,false,() -> { String value=repo.getText().toString().trim(); hub.prefs.edit().putString("github-repo",value).apply(); githubRun(status,name,value,label); }); }
        action(body,Language.text(R.string.github_disconnect),false,() -> new ThemeDialog(activity).setTitle(Language.text(R.string.github_disconnect)+"?")
            .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.github_disconnect),(d,w) -> { try { hub.github.disconnect(); } catch(Exception e) { toast(e.getMessage()); } open("github"); }).show());
    }
    private void githubRun(TextView status,String action,String repo,String label) {
        job(status,c -> hub.execute("github",action,repo==null?new JSONObject():new JSONObject().put("repo",repo),c),result -> details(label,GitHubModule.output(result)));
    }
    private void githubToken() {
        EditText token=edit("github_pat_…",false); token.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AlertDialog dialog=new ThemeDialog(activity).setTitle(Language.text(R.string.github_add_token)).setView(token)
            .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.save),null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x -> {
            try { hub.github.connect(token.getText().toString()); dialog.dismiss(); open("github"); } catch(Exception e) { toast(e.getMessage()); }
        })); dialog.show();
    }
    private void mark(Button run,int symbol,ModuleArt art,boolean primary) {
        run.setSelected(primary);
        IconView.decorate(run,symbol,primary?IconView.PLAY:0,19,primary?Ui.BG:art.accent());
    }
    /** A custom module: pending approvals first, then its actions, its permissions and how it reached this phone. */
    private void extension(String id,JSONObject module) {
        LinearLayout body=body();
        ModuleArt art=ModuleArt.create(activity,module,true);
        String description=module.optString("description");
        if(art!=null) {
            LinearLayout hero=art.heading();
            TextView about=Ui.text(activity,description.isEmpty()?module.optString("title"):description,14,Ui.INK);
            Ui.pad(about,14,0,0,0); about.setLineSpacing(Ui.dp(activity,3),1);
            hero.addView(about,new LayoutParams(0,-2,1)); body.addView(hero,Ui.size(activity,-1,-2));
        }
        TextView status=status(body,"");
        if(art!=null) status.setVisibility(GONE);
        if(art==null && !description.isEmpty()) status(body,description);
        boolean needsTerminal=offerTerminal(body);
        if(!needsTerminal && !LocalTerminal.adb(activity)) status(body,Language.text(R.string.mod_helper));
        JSONArray missing=module.optJSONArray("missing"); boolean waiting=missing!=null && missing.length()>0;
        if(waiting) {
            LinearLayout box=Ui.column(activity); box.setBackground(Ui.shape(activity,Ui.wash(Ui.WARN,36),20,0)); Ui.pad(box,16,14,16,14);
            box.addView(Ui.bold(activity,Language.text(R.string.needs_approval),15,Ui.WARN)); Ui.gap(box,10);
            market.permissionRows(box,missing,module.optJSONArray("packages"));
            box.addView(Ui.button(activity,Language.text(R.string.allow),true,v -> { try { hub.grant(id); show(id); } catch(Exception e) { toast(e.getMessage()); } }),Ui.size(activity,-1,46));
            body.addView(box,Ui.size(activity,-1,-2)); Ui.gap(body,14);
        }
        try {
            JSONObject tool=hub.market.tool(id);
            if(tool!=null && Marketplace.update(tool)) { status.setVisibility(VISIBLE); action(body,Language.text(R.string.update_to)+tool.optString("version"),true,() -> market.install(tool,status)); }
        } catch(Exception ignored) { }
        ActionCard output=new ActionCard(activity,art);
        List<Button> buttons=new ArrayList<>();
        List<Integer> symbols=new ArrayList<>();
        JSONArray actions=module.optJSONArray("actions");
        for(int n=0;actions!=null && n<actions.length();n++) { JSONObject action=actions.optJSONObject(n); String name=action.optString("id"),label=action.optString("label",name);
            Button run=Ui.button(activity,label,n==0,null); run.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            int symbol=art==null?IconView.PLAY:ActionScene.symbol(id,name); symbols.add(symbol);
            if(art!=null) {
                run.setSingleLine(false); Ui.pad(run,16,12,16,12);
                mark(run,symbol,art,n==0);
            } else IconView.decorate(run,symbol,0,18,n==0?Ui.BG:Ui.ACCENT);
            run.setEnabled(!waiting && !needsTerminal); body.addView(run,Ui.size(activity,-1,-2)); run.setMinimumHeight(Ui.dp(activity,48)); Ui.gap(body,6);
            buttons.add(run); run.setOnClickListener(v -> {
                for(int i=0;i<buttons.size();i++) {
                    Button b=buttons.get(i); b.setEnabled(false);
                    if(art!=null && b.isSelected()!=(b==run)) {
                        Ui.buttonStyle(b,b==run); mark(b,symbols.get(i),art,b==run);
                    }
                }
                output.start(label,symbol);
                Consumer<ActionCard.Reply> finish=reply -> {
                    for(Button b:buttons) b.setEnabled(true);
                    output.finish(label,reply,() -> details(label,reply.value));
                };
                job(c -> new ActionCard.Reply(art!=null,id,name,hub.execute(id,name,new JSONObject(),c)),
                    finish,error -> finish.accept(new ActionCard.Reply(id,name,error)));
            });
        }
        body.addView(output.view,Ui.size(activity,-1,-2));
        Ui.gap(body,8); body.addView(Ui.section(activity,Language.text(R.string.permissions)));
        market.permissionRows(body,module.optJSONArray("permissions"),module.optJSONArray("packages"));
        if("catalog".equals(module.optString("source"))) {
            action(body,Language.text(R.string.rate_module),false,() -> { try { JSONObject tool=hub.market.tool(id); if(tool==null) open(ITEM+id); else market.rate(tool); } catch(Exception e) { toast(e.getMessage()); } });
            action(body,Language.text(R.string.catalog_page),false,() -> open(ITEM+id));
        }
        else if(advanced) action(body,Language.text(R.string.publish_to_catalog),false,() -> market.publish(id));
    }
}
