package com.mesystem.shell;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.*;

final class ConversationsPage extends LinearLayout {
    private final ChatEngine chat;
    private final Runnable opened,settings,terminal;
    private final EditText search;
    private final Button chats,agents,cloudTab,filter;
    private final LinearLayout header,tabs,local;
    private final IconView compose;
    private final CloudPage cloud;
    private boolean isCloud;
    private final LinearLayout rows;
    private final ScrollView scroll;
    private final TextView summary,task,loadError;
    private final LinearLayout taskRow;
    private final IconView stop;
    private boolean visible,agentTab,archive,loading;
    private int generation;
    private ProjectStore.Space space;
    private final Button spaces;
    private void scope(ProjectStore.Space next) {
        space=next; generation++; query.run();
        if(getContext() instanceof MainActivity) ((MainActivity)getContext()).dockChanged();
    }
    private final ListView list; private final ChatRows adapter=new ChatRows();
    private ThreadRow.Dates dates;
    private long rendered=-1;
    private boolean debounce;
    private final Runnable query=this::runQuery;
    private void runQuery() { debounce=false; rendered=-1; if(adapter.getCount()>0) list.setSelection(0); scroll.scrollTo(0,0); refresh(); }
    ConversationsPage(Context c,ChatEngine engine,Runnable opened,Runnable settings,Runnable terminal) {
        super(c); chat=engine; this.opened=opened; this.settings=settings; this.terminal=terminal; setOrientation(VERTICAL);
        header=Ui.row(c); Ui.pad(header,20,10,8,8);
        if(Themes.current.orbit) {
            IconView mark=new IconView(c,IconView.ORBIT,null,null); mark.color(Ui.ACCENT); mark.glyphSize(30);
            header.addView(mark,Ui.size(c,32,48)); Ui.pad(header,16,14,12,12);
        }
        TextView heading=Ui.pageTitle(c,Language.text(R.string.chats));
        if(Themes.current.orbit) Ui.pad(heading,10,0,0,0);
        header.addView(heading,new LayoutParams(0,-2,1));
        header.addView(new IconView(c,IconView.SETTINGS,Language.text(R.string.settings),v -> settings.run()),Ui.size(c,48,48));
        compose=new IconView(c,IconView.COMPOSE,Language.text(chat.advanced()?R.string.create_chat_or_agent_profile:R.string.new_chat),v -> add());
        compose.color(Ui.BG); compose.glyphSize(20);
        compose.setBackground(new android.graphics.drawable.InsetDrawable(Ui.ripple(c,Ui.shape(c,Ui.ACCENT,15,0),15),Ui.dp(c,4)));
        header.addView(compose,Ui.size(c,48,48)); addView(header);
        chats=Ui.button(c,Language.text(R.string.chats),true,v -> tab(false,false));
        agents=Ui.button(c,Language.text(R.string.agents),false,v -> tab(true,false));
        cloudTab=Ui.button(c,Language.text(R.string.cloud_tab),false,v -> openCloud());
        tabs=chat.advanced()?Ui.tabs(c,chats,agents,cloudTab):Ui.tabs(c,chats,cloudTab);
        LayoutParams tl=Ui.size(c,-1,50); tl.setMargins(Ui.dp(c,16),0,Ui.dp(c,16),Ui.dp(c,10)); addView(tabs,tl);
        local=Ui.column(c); addView(local,new LayoutParams(-1,0,1));
        taskRow=Ui.row(c); Ui.pressable(taskRow,Ui.ACCENT_SOFT,16,0); taskRow.setOnClickListener(v -> AgentDialogs.tasks(c,chat,opened));
        task=Ui.bold(c,"",13,Ui.ACCENT); IconView.decorate(task,IconView.HISTORY,0,18,Ui.ACCENT); task.setLineSpacing(Ui.dp(c,3),1); Ui.pad(task,14,10,8,10); taskRow.addView(task,new LayoutParams(0,-2,1));
        stop=new IconView(c,IconView.STOP,Language.text(R.string.stop_running_task),v -> AgentDialogs.tasks(c,chat,opened)); stop.color(Ui.DANGER); taskRow.addView(stop,Ui.size(c,48,48));
        LayoutParams trp=Ui.size(c,-1,-2); trp.setMargins(Ui.dp(c,16),0,Ui.dp(c,16),Ui.dp(c,10)); local.addView(taskRow,trp);
        search=AgentDialogs.entry(c,"",Language.text(R.string.search_titles_and_messages),InputType.TYPE_CLASS_TEXT);
        LinearLayout searchBox=Ui.searchBox(c,search);
        LayoutParams sp=Ui.size(c,-1,48); sp.setMargins(Ui.dp(c,16),0,Ui.dp(c,16),0); local.addView(searchBox,sp);
        Ui.onQuery(search,() -> { generation++; debounce=true; rendered=-1; removeCallbacks(query); postDelayed(query,180); });
        LinearLayout controls=Ui.row(c); Ui.pad(controls,20,2,14,0);
        summary=Ui.text(c,"",12,Ui.MUTED); summary.setSingleLine(); summary.setEllipsize(android.text.TextUtils.TruncateAt.END); controls.addView(summary,new LayoutParams(0,-2,1));
        spaces=Ui.button(c,"",false,v -> ProjectDialogs.browse(c,chat,space,this::scope));
        spaces.setTextSize(13); spaces.setMaxWidth(Ui.dp(c,Math.max(88,c.getResources().getConfiguration().screenWidthDp/3))); spaces.setSingleLine();
        spaces.setEllipsize(android.text.TextUtils.TruncateAt.END); spaces.setMinimumWidth(0); Ui.pad(spaces,10,0,10,0);
        controls.addView(spaces,Ui.size(c,-2,48));
        filter=Ui.button(c,Language.text(R.string.archive),false,v -> { archive=!archive; generation++; query.run(); }); filter.setTextSize(13); filter.setBackground(Ui.ripple(c,null,16)); IconView.decorate(filter,IconView.ARCHIVE,0,16,Ui.MUTED); Ui.pad(filter,14,0,14,0);
        controls.addView(filter,Ui.size(c,-2,48)); local.addView(controls);
        loadError=Ui.text(c,"",13,Ui.DANGER); loadError.setBackground(Ui.shape(c,Ui.DANGER_SOFT,14,0)); Ui.pad(loadError,14,10,14,10); loadError.setVisibility(GONE);
        LayoutParams lp=Ui.size(c,-1,-2); lp.setMargins(Ui.dp(c,16),0,Ui.dp(c,16),Ui.dp(c,8)); local.addView(loadError,lp);
        scroll=new ScrollView(c); scroll.setVerticalScrollBarEnabled(false); rows=Ui.bounded(c); Ui.pad(rows,16,0,16,18); scroll.addView(rows,Ui.centred(-2)); local.addView(scroll,new LayoutParams(-1,0,1));
        list=new ListView(c); list.setDivider(null); list.setVerticalScrollBarEnabled(false); list.setSelector(android.R.color.transparent);
        list.setAdapter(adapter); list.setVisibility(GONE); local.addView(list,new LayoutParams(-1,0,1));
        cloud=new CloudPage(c,chat.cloud(),() -> chat.authLabel,settings,this::expanded);
        cloud.setVisibility(GONE); addView(cloud,new LayoutParams(-1,0,1));
    }
    void active(boolean value) {
        if(visible==value) return;
        visible=value;
        if(value) refresh();
        else { cancelQuery(); cloud.active(false); }
    }
    private void cancelQuery() { generation++; debounce=false; removeCallbacks(query); }
    private void expanded(boolean on) { header.setVisibility(on?GONE:VISIBLE); tabs.setVisibility(on?GONE:VISIBLE); }
    boolean back() { return isCloud && cloud.back(); }
    boolean isCloud() { return isCloud; }
    void openCloud() { tab(false,true); }
    String spaceId() { return agentTab || space==null?"":space.id; }
    void openInbox(ProjectStore.Space next) {
        boolean switched=agentTab || isCloud;
        if(next!=null || space!=null) {
            archive=false; if(search.length()!=0) search.setText("");
            cancelQuery(); space=next;
            if(!switched) scope(next);
        }
        tab(false,false);
    }
    private void tab(boolean agent,boolean remote) {
        if(agentTab==agent && isCloud==remote) return;
        if(search.hasFocus()) {
            getContext().getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
            search.clearFocus();
        }
        cancelQuery(); rendered=-1; agentTab=agent; isCloud=remote;
        if(!remote) { cloud.active(false); expanded(false); }
        compose.setVisibility(remote?GONE:VISIBLE); local.setVisibility(remote?GONE:VISIBLE); cloud.setVisibility(remote?VISIBLE:GONE);
        if(remote) refresh(); else query.run();
        if(getContext() instanceof MainActivity) ((MainActivity)getContext()).dockChanged();
    }
    private void add() {
        if(!chat.ready) return;
        if(!chat.advanced()) { chat.newThread(null,space,opened); return; }
        if(agentTab) AgentDialogs.edit(getContext(),chat,Language.text(R.string.new_agent),chat.configuration(),a -> chat.saveProfile(UUID.randomUUID().toString(),a));
        else {
            ChoiceSheet sh=new ChoiceSheet(getContext(),Language.text(R.string.new_chat));
            sh.row(IconView.COMPOSE,Language.text(R.string.default_agent),false,() -> chat.newThread(null,space,opened));
            sh.row(IconView.PERSON,Language.text(R.string.choose_agent),false,() -> AgentDialogs.choose(getContext(),chat,"",p -> chat.newThread(p.id,space,opened))); sh.show();
        }
    }
    void refresh() {
        if(!visible) return;
        Ui.selected(chats,!isCloud && !agentTab); Ui.selected(agents,agentTab); Ui.selected(cloudTab,isCloud);
        if(isCloud) { chat.cloud(); cloud.active(true); return; }
        loadError.setText(chat.error); loadError.setVisibility(chat.error.isEmpty()?GONE:VISIBLE);
        taskRow.setVisibility(chat.busy?VISIBLE:GONE); stop.setEnabled(!chat.stopping()); task.setText(Language.text(chat.advanced()?R.string.active_tasks_2:R.string.ws_replying)+chat.activeTasks().size());
        filter.setText(archive?Language.text(R.string.all_chats):Language.text(R.string.archive)); filter.setVisibility(agentTab?GONE:VISIBLE); filter.setSelected(archive); ((View)search.getParent()).setVisibility(agentTab?GONE:VISIBLE);
        long revision=chat.managementRevision(); if(!chat.ready || debounce || revision==rendered) return;
        spaces.setVisibility(agentTab?GONE:VISIBLE);
        if(agentTab) { rendered=revision; showAgents(); return; }
        if(space!=null) space=chat.projects.get(space.id);
        spaces.setText(space==null?Language.text(R.string.ps_title):space.name);
        spaces.setTextColor(space==null?Ui.MUTED:Ui.ACCENT); Ui.pressable(spaces,space==null?0:Ui.ACCENT_SOFT,14,0);
        IconView.decorate(spaces,space!=null && space.project?IconView.GRID:IconView.FOLDER,0,17,Ui.ACCENT);
        if(loading) return; loading=true;
        final int ticket=generation; final String text=search.getText().toString();
        chat.history(text,archive,space,history -> {
            loading=false; if(!visible || isCloud || agentTab || ticket!=generation) { if(visible) refresh(); return; }
            rendered=revision; showChats(history);
            if(chat.managementRevision()!=revision) post(this::refresh);
        });
    }
    private void card(View v) { LayoutParams lp=Ui.size(getContext(),-1,-2); lp.bottomMargin=Ui.dp(getContext(),10); rows.addView(v,lp); }
    private void showChats(List<ChatStore.Conversation> history) {
        Context c=getContext(); rows.removeAllViews(); summary.setText((archive?Language.text(R.string.archive_2):"")+history.size()+" "+Language.chats(history.size()));
        dates=new ThreadRow.Dates(); adapter.items=history; adapter.notifyDataSetChanged(); list.setVisibility(history.isEmpty()?GONE:VISIBLE); scroll.setVisibility(history.isEmpty()?VISIBLE:GONE);
        if(history.isEmpty()) {
            FoxView fox=new FoxView(c,false); fox.mood(search.length()>0?FoxView.THINKING:FoxView.IDLE); rows.addView(fox,Ui.size(c,-1,120)); Ui.gap(rows,12);
            TextView title=Ui.bold(c,search.length()>0?Language.text(R.string.no_results):archive?Language.text(R.string.archive_empty):Language.text(R.string.chat_welcome),20,Ui.INK); title.setGravity(android.view.Gravity.CENTER); rows.addView(title,Ui.size(c,-1,-2)); Ui.gap(rows,10);
            if(search.length()==0 && !archive) {
                Button start=Ui.button(c,Language.text(R.string.new_chat),true,v -> add()); rows.addView(start,Ui.size(c,-1,48));
                if(!chat.advanced()) {
                    Ui.gap(rows,8);
                    Button setup=Ui.button(c,Language.text(R.string.terminal_setup),false,v -> terminal.run());
                    IconView.decorate(setup,IconView.TERMINAL,0,18,Ui.ACCENT); rows.addView(setup,Ui.size(c,-1,48));
                }
            } else if(search.length()>0) rows.addView(Ui.button(c,Language.text(R.string.ws_clear_search),false,v -> search.setText("")),Ui.size(c,-1,48));
            return;
        }
    }
    private final class ChatRows extends android.widget.BaseAdapter {
        List<ChatStore.Conversation> items=Collections.emptyList();
        public int getCount() { return items.size(); } public ChatStore.Conversation getItem(int n) { return items.get(n); }
        public long getItemId(int n) { return n>=0 && n<getCount()?getItem(n).id:AdapterView.INVALID_ROW_ID; } public boolean hasStableIds() { return true; }
        public View getView(int n,View recycled,android.view.ViewGroup parent) {
            ThreadRow row=recycled==null?new ThreadRow(getContext(),true):(ThreadRow)recycled;
            ChatStore.Conversation t=getItem(n); boolean running=chat.running(t.id);
            int status=running?R.string.running_3:!t.draft.isEmpty()?R.string.draft:t.unread?R.string.new_result:
                "interrupted".equals(t.state)?R.string.interrupted:"stopped".equals(t.state)?R.string.stopped:"error".equals(t.state)?R.string.error_2:0;
            int color=running || t.unread?Ui.ACCENT:status==R.string.error_2 || status==R.string.interrupted?Ui.DANGER:Ui.MUTED;
            int group=dates.group(t.updated,t.pinned);
            if(n>0 && group==dates.group(getItem(n-1).updated,getItem(n-1).pinned)) group=0;
            row.bind(t.title,plain(t.draft.isEmpty()?t.preview:t.draft),group,dates.stamp(t.updated),t.id==chat.threadId(),running || t.unread,status,color);
            row.content.setOnClickListener(v -> chat.selectThread(t.id,opened));
            row.content.setOnLongClickListener(v -> { menu(t); return true; });
            row.action.setContentDescription(Language.text(R.string.chat_actions)+t.title+"»");
            row.action.setOnClickListener(v -> menu(t)); return row;
        }
    }
    static String plain(String text) {
        return text.replaceAll("```[a-zA-Z0-9]*","").replaceAll("\\*\\*|__|`|~~","")
            .replaceAll("(?m)^\\s{0,3}(#{1,6}|>|[-*+]|\\d+[.)])\\s+","").replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)","$1").replaceAll("\\s*\\|\\s*"," ").replaceAll("\\s+"," ").trim();
    }
    private void menu(ChatStore.Conversation t) {
        Context c=getContext(); ChoiceSheet sh=new ChoiceSheet(c,t.title);
        sh.row(IconView.FOLDER,Language.text(R.string.ps_assign),false,() -> ProjectDialogs.assign(c,chat,t.id));
        sh.row(IconView.COMPOSE,Language.text(R.string.rename),false,() -> rename(t,t.title));
        if(t.count>0 && chat.canSend()) sh.row(IconView.ORBIT,Language.text(R.string.chat_suggest),false,() -> {
            AgentDialogs.toast(c,Language.text(R.string.title_loading));
            chat.suggestTitle(t.id,AgentConfig.decode(t.settings,chat.configuration()).model,name -> {
                if(!isAttachedToWindow() || !visible || isCloud || agentTab) return;
                if(name.isEmpty()) AgentDialogs.toast(c,Language.text(R.string.title_failed)); else rename(t,name);
            });
        });
        sh.row(IconView.STAR,Language.text(t.pinned?R.string.unpin:R.string.pin),false,() -> chat.pinThread(t.id,!t.pinned));
        sh.row(IconView.ARCHIVE,Language.text(t.archived?R.string.unarchive:R.string.archive),false,() -> { try { chat.archiveThread(t.id,!t.archived); } catch(IllegalStateException ex) { AgentDialogs.toast(c,ex.getMessage()); } });
        sh.danger(IconView.TRASH,Language.text(R.string.delete),() -> new ThemeDialog(c).setTitle(Language.text(R.string.delete_chat)).setMessage("«"+t.title+Language.text(R.string.messages_response_versions_drafts_and_local_attachments_will))
            .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.delete_2),(x,w) -> {
                try { chat.deleteThread(t.id); refresh(); } catch(Exception e) { AgentDialogs.toast(c,e.getMessage()); }
            }).show()); sh.show();
    }
    private void rename(ChatStore.Conversation t,String suggestion) {
        AgentDialogs.rename(getContext(),R.string.chat_title,suggestion,name -> { chat.renameThread(t.id,name); refresh(); });
    }
    private void showAgents() {
        list.setVisibility(GONE); scroll.setVisibility(VISIBLE); Context c=getContext(); rows.removeAllViews(); List<ChatStore.Profile> list=chat.profiles(); summary.setText(list.size()+Language.text(R.string.profiles));
        for(ChatStore.Profile p:list) {
            AgentConfig a=p.config; LinearLayout card=Ui.card(c);
            LinearLayout top=Ui.row(c); IconView glyph=new IconView(c,IconView.FOX,null,null); glyph.color(a.tools?Ui.ACCENT:Ui.LAVENDER);
            glyph.setBackground(Ui.shape(c,a.tools?Ui.ACCENT_SOFT:Ui.LAVENDER_SOFT,12,0)); top.addView(glyph,Ui.size(c,40,40));
            TextView name=Ui.bold(c,a.name,17,Ui.INK); Ui.pad(name,12,0,8,0); top.addView(name,new LayoutParams(0,-2,1));
            if(p.id.equals(chat.defaultProfile())) top.addView(Ui.chip(c,Language.text(R.string.default_profile),Ui.ACCENT,Ui.ACCENT_SOFT));
            card.addView(top); Ui.gap(card,12);
            card.addView(Ui.caption(c,a.model+" · "+a.effort+"\n"+(a.tools?Language.text(R.string.tools_enabled):Language.text(R.string.chat_only))+Language.text(R.string.context)+chat.window(a).usable)); Ui.gap(card,14);
            LinearLayout actions=Ui.row(c); Button start=Ui.button(c,Language.text(R.string.new_chat),true,v -> chat.newThread(p.id,opened)); start.setTextSize(13); actions.addView(start,new LayoutParams(0,Ui.dp(c,42),1));
            Button edit=Ui.button(c,Language.text(R.string.edit_2),false,v -> AgentDialogs.edit(c,chat,Language.text(R.string.agent_profile),a,next -> chat.saveProfile(p.id,next))); edit.setTextSize(13);
            LayoutParams ep=new LayoutParams(0,Ui.dp(c,42),1); ep.leftMargin=Ui.dp(c,8); actions.addView(edit,ep);
            actions.addView(new IconView(c,IconView.MORE,Language.text(R.string.agent_actions)+a.name+"»",v -> {
                ChoiceSheet sh=new ChoiceSheet(c,a.name);
                sh.row(IconView.STAR,Language.text(R.string.set_as_default),p.id.equals(chat.defaultProfile()),() -> chat.defaultProfile(p.id));
                sh.row(IconView.COPY,Language.text(R.string.duplicate),false,() -> AgentDialogs.edit(c,chat,Language.text(R.string.profile_copy),a,next -> chat.saveProfile(UUID.randomUUID().toString(),next)));
                sh.danger(IconView.TRASH,Language.text(R.string.delete_profile),() -> new ThemeDialog(c).setTitle(Language.text(R.string.delete_profile_2)+a.name+"»?").setMessage(Language.text(R.string.chats_and_their_settings_are_kept))
                    .setNegativeButton(Language.text(R.string.cancel),null).setPositiveButton(Language.text(R.string.delete_2),(x,w) -> chat.deleteProfile(p.id)).show()); sh.show();
            }),Ui.size(c,48,48)); card.addView(actions); card(card);
        }
        Button add=Ui.button(c,Language.text(R.string.create_agent),false,v -> add()); LayoutParams ap=Ui.size(c,-1,50); ap.bottomMargin=Ui.dp(c,10); rows.addView(add,ap);
    }
}
