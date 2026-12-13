package com.mesystem.shell;

import android.app.Activity;
import android.app.Instrumentation;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.ListView;
import java.lang.reflect.Field;
import java.util.concurrent.FutureTask;

/** Exercise ListView through its public UI in the disposable Android fixture, not app_process. */
final class WorkspaceChecks {
    private static Object field(Object page,String key) throws Exception {
        Field f=page.getClass().getDeclaredField(key); f.setAccessible(true); return f.get(page);
    }
    private static android.view.View visible(android.view.View root,int label) {
        if(root.getVisibility()!=android.view.View.VISIBLE) return null;
        String text=Language.text(label);
        if(android.text.TextUtils.equals(text,root.getContentDescription()) || (root instanceof android.widget.TextView && android.text.TextUtils.equals(text,((android.widget.TextView)root).getText()))) return root;
        if(root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group=(android.view.ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++) { android.view.View hit=visible(group.getChildAt(i),label); if(hit!=null) return hit; }
        }
        return null;
    }
    static void standardModules(Instrumentation runner,Activity activity) throws Exception {
        FutureTask<Void> check=new FutureTask<>(() -> {
            ModuleHub hub=((MeShellApp)activity.getApplication()).modules();
            ModulesPage p=new ModulesPage(activity,hub,false,() -> {},text -> {},definition -> {});
            activity.setContentView(p);
            try {
                if(visible(p,R.string.mod_try)==null || visible(p,R.string.catalog)==null || visible(p,R.string.add_module)!=null)
                    throw new AssertionError("Standard module library must show examples and catalogue, not authoring");
                p.open("notes"); visible(p,R.string.new_note).performClick();
                if(!p.back() || visible(p,R.string.new_note)==null || !p.route().equals("notes")) throw new AssertionError("Back from note editor should return to notes");
                hub.enabled(MathModule.ID,false); p.open(MathModule.ID);
                if(hub.enabled(MathModule.ID) || visible(p,R.string.enable)==null || visible(p,R.string.math_show_demo)!=null) throw new AssertionError("Disabled example must not run or enable itself");
                visible(p,R.string.enable).performClick();
                if(visible(p,R.string.math_show_demo)==null || visible(p,R.string.mod_tutor_button)==null) throw new AssertionError("Standard mode needs offline math examples and chat handoff");
            } finally { hub.enabled(MathModule.ID,true); p.dispose(); }
            return null;
        });
        runner.runOnMainSync(check); check.get();
    }
    static void emptyArchive(Instrumentation runner,Activity activity) throws Exception {
        FutureTask<Void> check=new FutureTask<>(() -> {
            ChatEngine engine=((MeShellApp)activity.getApplication()).chat();
            ConversationsPage page=new ConversationsPage(activity,engine,() -> {},() -> {});
            activity.setContentView(page);
            Button archive=(Button)field(page,"filter"); ListView list=(ListView)field(page,"list");
            archive.performClick(); archive.performClick();
            if(list.getAdapter().getCount()!=0 || list.getAdapter().getItemId(0)!=AdapterView.INVALID_ROW_ID)
                throw new AssertionError("Empty archive must not select a nonexistent row");
            return null;
        });
        runner.runOnMainSync(check); check.get();
    }
    static void workspace(Instrumentation runner,Activity activity) throws Exception {
        FutureTask<Void> check=new FutureTask<>(() -> {
            ChatEngine engine=((MeShellApp)activity.getApplication()).chat();
            Themes themes=new Themes(activity); Themes.Spec original=themes.active();
            for(Themes.Spec preset:Themes.presets()) if(preset.orbit) themes.apply(preset);
            Themes.load(activity);
            try {
                if(!Themes.current.orbit) throw new AssertionError("Missing Orbit in theme library");
                SettingsPage page=new SettingsPage(activity,engine,() -> {},() -> {},() -> {},() -> {});
                activity.setContentView(page);
                page.open("build");
                if(!page.route().isEmpty() || visible(page,R.string.set_build)!=null || visible(page,R.string.set_notices)==null) throw new AssertionError("Standard settings must hide developer-only routes");
                android.widget.EditText search=(android.widget.EditText)field(page,"search");
                search.setText("no-matching-setting-123");
                if(visible(page,R.string.no_results)==null || visible(page,R.string.set_notices)!=null) throw new AssertionError("Settings empty search");
                search.setText(Language.text(R.string.nt_test));
                if(visible(page,R.string.set_notices)==null || visible(page,R.string.set_updates)!=null) throw new AssertionError("Search should find nested notification controls");
                ((Ui.MenuRow)field(page,"noticesRow")).performClick();
                if(!page.route().equals("notices") || visible(page,R.string.nt_channels)==null) throw new AssertionError("Missing notification panel");
                TaskNotices notices=new TaskNotices(activity);
                android.widget.Switch names=(android.widget.Switch)visible(page,R.string.nt_names);
                ChatStore.Message answer=new ChatStore.Message(1,23,"assistant","private reply","streaming","");
                AgentTask task=new AgentTask(answer,engine.configuration(),new OpenAiClient.Cancel(),"private title");
                java.util.List<AgentTask> single=java.util.Collections.singletonList(task);
                android.app.Notification one=notices.progress(single);
                if(names.isChecked() || !"MeShell".equals(one.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)) || one.actions.length!=1 || !one.actions[0].title.equals(Language.text(R.string.stop))) throw new AssertionError("Private single progress notification with stop");
                names.performClick(); one=notices.progress(single);
                if(!task.title.equals(one.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)) || one.publicVersion==null || !"MeShell".equals(one.publicVersion.extras.getCharSequence(android.app.Notification.EXTRA_TITLE))) throw new AssertionError("Title opt-in needs public redaction");
                android.app.Notification group=notices.progress(java.util.Arrays.asList(task,new AgentTask(new ChatStore.Message(2,24,"assistant","","streaming",""),engine.configuration(),new OpenAiClient.Cancel(),"private peer")));
                if(!"MeShell".equals(group.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)) || group.actions.length!=1 || !group.actions[0].title.equals(Language.text(R.string.nt_manage))) throw new AssertionError("Multiple jobs share one manager action, not stop-all");
                names.performClick();
                if(notices.enabled(TaskNotices.Option.NAMES) || !page.back() || !page.route().isEmpty() || search.length()==0 || !page.back() || search.length()!=0 || page.back()) throw new AssertionError("Settings Back: panel, query, host");
                page.open("chat"); if(visible(page,R.string.model)==null || !page.back()) throw new AssertionError("Chat preferences isolated in their own panel");
                // Android 14 reads system settings even while measuring a detached TextView.
                try {
                    for(String locale:new String[]{"en","ru"}) {
                        android.content.res.Configuration config=new android.content.res.Configuration(activity.getResources().getConfiguration());
                        config.setLocale(java.util.Locale.forLanguageTag(locale));
                        android.content.Context localized=activity.createConfigurationContext(config);
                        Language.initialize(localized.getResources());
                        MarkdownTests.views(localized);
                        AppearanceTests.workspace(localized);
                    }
                } finally { Language.initialize(activity.getResources()); }
                inspectTools(activity);
            } finally { themes.apply(original); Themes.load(activity); }
            return null;
        });
        runner.runOnMainSync(check); check.get();
    }
    private static void inspectTools(Activity activity) throws Exception {
        org.json.JSONObject record=new org.json.JSONObject().put("name","run_shell").put("arguments","{\"command\":\"echo fixture\"}").put("state","running");
        org.json.JSONArray calls=new org.json.JSONArray().put(record);
        ActionLog.Journal failed=new ActionLog.Journal(3,"[{\"name\":\"read_file\",\"state\":\"error\"}]",false);
        ActionLog.Journal live=new ActionLog.Journal(4,calls.toString(),true);
        ToolHistory history=new ToolHistory(activity,0);
        history.update(java.util.Arrays.asList(failed,live)); history.show();
        try {
            ListView list=(ListView)field(history,"list");
            if(list.getCount()!=2 || ((ActionLog.Entry)list.getItemAtPosition(0)).journal.message!=4) throw new AssertionError("Newest tool call comes first");
            ((Button)field(history,"issues")).performClick();
            if(list.getCount()!=1 || ((ActionLog.Entry)list.getItemAtPosition(0)).status!=ActionLog.Status.ERROR) throw new AssertionError("Issues filter");
            ((Button)field(history,"all")).performClick();
            ((android.widget.EditText)field(history,"search")).setText("FIXTURE");
            if(list.getCount()!=1) throw new AssertionError("Command search");
            list.performItemClick(list.getAdapter().getView(0,null,list),0,0);
            Object inspector=field(history,"inspector"); android.widget.TextView content=(android.widget.TextView)field(inspector,"content");
            if(!Language.text(R.string.tool_no_result).contentEquals(content.getText())) throw new AssertionError("Running call has no result yet");
            record.put("state","done").put("output","{\"output\":\"final\",\"exit_code\":0}");
            history.update(java.util.Arrays.asList(failed,new ActionLog.Journal(4,calls.toString(),false)));
            if(!"final".contentEquals(content.getText())) throw new AssertionError("Live result did not update");
            ((Button)field(inspector,"args")).performClick();
            record.put("arguments","{\"command\":\"echo revised\"}");
            history.update(java.util.Arrays.asList(failed,new ActionLog.Journal(4,calls.toString(),false)));
            if(!content.getText().toString().contains("revised")) throw new AssertionError("Stale inspector arguments");
            ((Button)field(inspector,"raw")).performClick();
            if(!record.getString("output").contentEquals(content.getText())) throw new AssertionError("Raw record changed");
            history.onBackPressed();
            if(!history.isShowing() || list.getCount()!=0) throw new AssertionError("Back must preserve active search");
        } finally { history.dismiss(); }
        ToolHistory scoped=new ToolHistory(activity,3);
        scoped.update(java.util.Arrays.asList(failed,live));
        if(((ListView)field(scoped,"list")).getCount()!=1) throw new AssertionError("Answer-scoped tool list leaked another message");
    }
}
