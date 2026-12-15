package com.mesystem.shell;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import org.json.*;
import static com.mesystem.shell.Language.text;

/** Ordered user layout. Routes are symbolic, never executable commands or arbitrary intents. */
final class WorkspaceLayout {
    static final String MODULE="module:",THREAD="thread:",SPACE="space:",HOME="home",CHATS="chats",MODULES="modules",SHELL="terminal",
        CLOUD="cloud",NEW="new",SETTINGS="settings",HERO="hero",TASK="task",QUOTA="quota";
    static final class Entry {
        final String key,label,note;
        final int icon,color,route;
        Entry(String key,String label,String note,int icon,int color,int route) {
            this.key=key; this.label=label; this.note=note; this.icon=icon; this.color=color; this.route=route;
        }
        boolean widget() { return key.equals(HERO) || key.equals(QUOTA) || key.equals(TASK); }
        String module() { return key.startsWith(MODULE)?key.substring(MODULE.length()):""; }
        String space() { return key.startsWith(SPACE)?key.substring(SPACE.length()):""; }
        long thread() { try { return key.startsWith(THREAD)?Long.parseLong(key.substring(THREAD.length())):0; } catch(NumberFormatException e) { return 0; } }
    }
    final LinkedHashMap<String,Entry> choices=new LinkedHashMap<>();
    final List<String> dock=new ArrayList<>(),home=new ArrayList<>();
    final boolean advanced;
    boolean captions;
    int columns;
    private final SharedPreferences prefs;
    private final ModuleHub hub;
    WorkspaceLayout(Context c,boolean advanced,ProjectStore projects) {
        this.advanced=advanced; prefs=c.getSharedPreferences(advanced?"layout-pro":"layout-basic",Context.MODE_PRIVATE);
        hub=((MeShellApp)c.getApplicationContext()).modules();
        if(advanced) entry(HOME,R.string.home,IconView.HOME,Ui.ACCENT,0);
        entry(CHATS,R.string.chats,IconView.CHAT,Ui.ACCENT,6);
        entry(MODULES,R.string.modules,IconView.GRID,Ui.LAVENDER,5);
        if(advanced) entry(SHELL,R.string.terminal,IconView.TERMINAL,Ui.GOOD,2);
        entry(CLOUD,R.string.cloud_name,IconView.CLOUD,Ui.LAVENDER,6);
        entry(NEW,R.string.new_chat,IconView.COMPOSE,Ui.ACCENT,1);
        entry(SETTINGS,R.string.settings,IconView.SETTINGS,Ui.MUTED,4);
        if(advanced) {
            entry(HERO,R.string.assistant_label,IconView.FOX,Ui.ACCENT,0);
            entry(TASK,R.string.agent_tasks,IconView.HISTORY,Ui.WARN,0);
            entry(QUOTA,R.string.subscription_limits,IconView.CHART,Ui.GOOD,0);
        }
        for(String[] row:hub.builtins()) put(new Entry(MODULE+row[0],row[1],row[2],Integer.parseInt(row[3]),tone(row[0]),5));
        for(ProjectStore.Space s:projects.list()) put(new Entry(SPACE+s.id,s.name,"",s.project?IconView.GRID:IconView.FOLDER,
            s.project?Ui.LAVENDER:Ui.WARN,6));
        defaults(); read("dock",dock); read("home",home);
        if(!dock.contains(CHATS)) dock.add(0,CHATS);
        columns=Math.max(1,Math.min(4,prefs.getInt("columns",columns)));
        captions=prefs.getBoolean("labels",captions);
    }
    private static int tone(String id) { return id.equals("device")?Ui.GOOD:id.equals("notes")?Ui.LAVENDER:Ui.ACCENT; }
    void modules() throws Exception {
        JSONArray installed=hub.list();
        for(int n=0;n<installed.length();n++) {
            JSONObject row=installed.getJSONObject(n); String id=row.getString("id");
            put(new Entry(MODULE+id,row.optString("title",id),row.optString("description"),MarketPage.glyph(row),tone(id),5));
        }
    }
    void bookmark(long thread,String title) {
        String label=title.trim().isEmpty()?text(R.string.ws_pinned_chat)+" "+thread:ChatStore.shortText(title,40);
        put(new Entry(THREAD+thread,label,"",IconView.STAR,Ui.WARN,1));
    }
    void defaults() {
        dock.clear(); home.clear();
        if(advanced) dock.add(HOME); Collections.addAll(dock,CHATS,MODULES); if(advanced) dock.add(SHELL);
        Collections.addAll(home,HERO,TASK,MODULE+"notes",MODULE+"device",MODULES,SHELL,QUOTA);
        columns=2; captions=true;
    }
    boolean removable(String key,boolean bar) { return !bar || !key.equals(CHATS); }
    private void entry(String key,int title,int icon,int color,int page) { put(new Entry(key,text(title),"",icon,color,page)); }
    private void put(Entry e) { choices.put(e.key,e); }
    private void read(String preference,List<String> list) {
        String json=prefs.getString(preference,null); if(json==null) return;
        try {
            JSONArray saved=new JSONArray(json); List<String> result=new ArrayList<>();
            for(int n=0;n<saved.length();n++) {
                JSONObject item=saved.getJSONObject(n); String key=item.getString("key");
                if(key.matches("thread:[1-9][0-9]{0,17}")) bookmark(Long.parseLong(key.substring(THREAD.length())),item.optString("label"));
                if(!choices.containsKey(key) && key.startsWith(MODULE))
                    put(new Entry(key,item.optString("label",text(R.string.modules)),"",item.optInt("icon",IconView.GRID),Ui.LAVENDER,5));
                Entry e=choices.get(key);
                if(e!=null && !(list==dock && e.widget()) && !result.contains(key)) result.add(key);
            }
            list.clear(); list.addAll(result);
        } catch(Exception ignored) { /* unmodified defaults */ }
    }
    private String write(List<String> list) throws JSONException {
        JSONArray result=new JSONArray();
        for(String key:list) {
            Entry e=choices.get(key); if(e==null) continue;
            JSONObject row=new JSONObject().put("key",key);
            if(key.startsWith(MODULE) || e.thread()>0) row.put("label",e.label).put("icon",e.icon);
            result.put(row);
        }
        return result.toString();
    }
    void save() throws JSONException {
        prefs.edit().putString("dock",write(dock)).putString("home",write(home)).putInt("columns",columns).putBoolean("labels",captions).apply();
    }
    String active(int page,boolean cloud,String space,String module,long thread) {
        if(page==6 && cloud && dock.contains(CLOUD)) return CLOUD;
        if(page==6 && !cloud && dock.contains(SPACE+space)) return SPACE+space;
        if(page==1 && dock.contains(THREAD+thread)) return THREAD+thread;
        if(page==5 && dock.contains(MODULE+module)) return MODULE+module;
        if(page==4 && dock.contains(SETTINGS)) return SETTINGS;
        return page==5?MODULES:page==1 || page==6?CHATS:page==2?SHELL:HOME;
    }
}
