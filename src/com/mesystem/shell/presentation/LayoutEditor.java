package com.mesystem.shell;

import android.content.Context;
import android.view.*;
import android.widget.*;
import java.util.*;
import static com.mesystem.shell.Language.text;
import static com.mesystem.shell.WorkspaceLayout.*;

/** A detached layout draft: explore, reorder or restore defaults without changing live navigation. */
final class LayoutEditor {
    private final MainActivity screen;
    private final WorkspaceLayout draft;
    private final ChatEngine chat;
    private ChoiceSheet sheet;
    private boolean bar=true;
    private List<String> list() { return bar?draft.dock:draft.home; }
    LayoutEditor(Context c,ChatEngine engine) {
        screen=(MainActivity)c; chat=engine; draft=new WorkspaceLayout(c,chat.advanced(),chat.projects);
    }
    void show() {
        if(screen.isFinishing() || screen.isDestroyed()) return;
        sheet=new ChoiceSheet(screen,text(R.string.ws_layout)); render(); sheet.show();
    }
    private void render() {
        LinearLayout body=sheet.body; body.removeAllViews();
        if(draft.advanced) {
            Button nav=Ui.button(screen,text(R.string.ws_bar),false,v -> { bar=true; render(); });
            Button widgets=Ui.button(screen,text(R.string.home),false,v -> { bar=false; render(); });
            Ui.selected(nav,bar); Ui.selected(widgets,!bar); body.addView(Ui.tabs(screen,nav,widgets),Ui.size(screen,-1,52));
        }
        Ui.gap(body,10);
        if(bar) {
            Switch labels=Ui.toggle(screen,text(R.string.ws_labels),draft.captions); Ui.pad(labels,8,6,8,6);
            labels.setOnCheckedChangeListener((v,checked) -> draft.captions=checked); body.addView(labels);
        } else sheet.row(IconView.GRID,screen.getString(R.string.ws_columns,draft.columns),false,this::columns);
        for(String id:list()) row(body,draft.choices.get(id));
        sheet.row(IconView.PLUS,text(R.string.ws_add),false,this::add);
        sheet.row(IconView.REFRESH,text(R.string.ws_defaults),false,() -> { draft.defaults(); show(); });
        Button save=Ui.button(screen,text(R.string.save),true,v -> {
            try { draft.save(); sheet.dialog.dismiss(); screen.recreate(); }
            catch(Exception e) { AgentDialogs.toast(screen,text(R.string.cannot_save)); }
        }); body.addView(save,Ui.size(screen,-1,50));
    }
    private void columns() {
        ChoiceSheet sizes=new ChoiceSheet(screen,text(R.string.ws_grid));
        for(int n=1;n<=4;n++) { int count=n; sizes.row(IconView.GRID,screen.getString(R.string.ws_columns,n),n==draft.columns,() -> { draft.columns=count; show(); }); }
        sizes.show();
    }
    private void row(LinearLayout body,Entry item) {
        LinearLayout line=Ui.row(screen); String key=item.key;
        TextView name=Ui.bold(screen,item.label,14,Ui.INK); IconView.decorate(name,item.icon,0,18,item.color); Ui.pad(name,6,8,0,8);
        name.setMaxLines(2); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(item.thread()>0) {
            name.setMinHeight(Ui.dp(screen,48)); name.setGravity(Gravity.CENTER_VERTICAL); name.setTextColor(Ui.ACCENT);
            name.setContentDescription(text(R.string.rename)+" · "+item.label);
            name.setOnClickListener(v -> AgentDialogs.rename(screen,R.string.ws_pin,item.label,label -> {
                draft.bookmark(item.thread(),ChatStore.checkedTitle(label)); render();
            }));
        }
        line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        int index=list().indexOf(key);
        action(line,IconView.UP,R.string.ws_up,item,index>0,() -> Collections.swap(list(),index,index-1));
        action(line,IconView.DOWN,R.string.ws_down,item,index+1<list().size(),() -> Collections.swap(list(),index,index+1));
        action(line,IconView.CLEAR,R.string.ws_hide,item,draft.removable(key,bar),() -> list().remove(key));
        body.addView(line);
    }
    private void action(LinearLayout line,int icon,int label,Entry item,boolean on,Runnable run) {
        IconView action=new IconView(screen,icon,text(label)+" · "+item.label,v -> { run.run(); render(); });
        action.setEnabled(on); action.setAlpha(on?1f:.2f); action.color(icon==IconView.CLEAR?Ui.DANGER:Ui.MUTED);
        action.glyphSize(17); line.addView(action,Ui.size(screen,48,48));
    }
    private void add() {
        ChoiceSheet picker=new ChoiceSheet(screen,text(R.string.ws_add));
        picker.row(IconView.BACK,text(R.string.back),false,this::show);
        picker.row(IconView.STAR,text(R.string.ws_pin),false,() -> chat.history(history -> {
            if(screen.isDestroyed() || screen.isFinishing()) return;
            ChoiceSheet threads=new ChoiceSheet(screen,text(R.string.ws_pin));
            threads.row(IconView.BACK,text(R.string.back),false,this::show);
            for(ChatStore.Conversation row:history) if(!list().contains(THREAD+row.id))
                threads.row(IconView.CHAT,row.title,false,() -> { if(!draft.choices.containsKey(THREAD+row.id)) draft.bookmark(row.id,row.title);
                    list().add(THREAD+row.id); show(); });
            threads.show();
        }));
        List<Entry> spaces=new ArrayList<>();
        for(Entry item:draft.choices.values()) if(!item.space().isEmpty() && !list().contains(item.key)) spaces.add(item);
        if(!spaces.isEmpty()) picker.row(IconView.FOLDER,text(R.string.ws_pin_space),false,() -> {
            ChoiceSheet choose=new ChoiceSheet(screen,text(R.string.ws_pin_space));
            choose.row(IconView.BACK,text(R.string.back),false,this::show);
            for(Entry item:spaces) choose.row(item.icon,item.label,false,() -> { list().add(item.key); show(); });
            choose.show();
        });
        try { draft.modules(); } catch(Exception failure) { AgentDialogs.toast(screen,text(R.string.module_not_found)); }
        for(Entry item:draft.choices.values()) {
            if(!item.space().isEmpty() || bar && item.widget() || list().contains(item.key) || item.thread()>0 || !bar && item.key.equals(HOME)) continue;
            picker.row(item.icon,item.label,false,() -> { list().add(item.key); show(); });
        }
        picker.show();
    }
}
