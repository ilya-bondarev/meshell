package com.mesystem.shell;

import android.content.Context;
import android.widget.*;
import org.json.*;
import java.util.*;

final class TeamDialogs {
    private static String text(int id) { return Language.text(id); }
    static void show(Context c,ChatEngine engine,long from) {
        ChoiceSheet sh=new ChoiceSheet(c,text(R.string.ag_team)); Switch delegate=Ui.toggle(c,text(R.string.ag_delegate),engine.delegates(from)); Ui.pad(delegate,8,4,4,4); sh.body.addView(delegate,Ui.size(c,-1,-2));
        delegate.setOnCheckedChangeListener((b,on) -> engine.delegates(from,on));
        AgentTask live=engine.task(from);
        if(live!=null && live.parent!=null) {
            AgentDialogs.toast(c,text(R.string.team_child)); return;
        }
        String selected=engine.teamProfile(from),label=text(R.string.team_inherit);
        if(!selected.isEmpty()) for(ChatStore.Profile p:engine.profiles()) if(p.id.equals(selected)) label=p.config.name;
        sh.row(IconView.GRID,c.getString(R.string.team_size,engine.teamSize(from)),false,() -> {
            ChoiceSheet sizes=new ChoiceSheet(c,text(R.string.team_next));
            for(int n=1;n<=TeamTools.MAX_SIZE;n++) {
                int count=n; sizes.row(IconView.PERSON,c.getString(R.string.team_size,count),engine.teamSize(from)==n,() -> {
                    engine.teamSize(from,count); show(c,engine,from);
                });
            }
            sizes.show();
        });
        sh.row(IconView.PERSON,text(R.string.team_style)+" · "+label,false,() -> {
            ChoiceSheet profiles=new ChoiceSheet(c,text(R.string.team_style));
            profiles.row(IconView.BRANCH,text(R.string.team_inherit),selected.isEmpty(),() -> { engine.teamProfile(from,""); show(c,engine,from); });
            for(ChatStore.Profile p:engine.profiles()) profiles.row(IconView.PERSON,p.config.name+" · "+p.config.model,selected.equals(p.id),() -> { engine.teamProfile(from,p.id); show(c,engine,from); });
            profiles.show();
        });
        if(engine.projects.of(from,true)!=null) {
            Switch share=Ui.toggle(c,text(R.string.team_project),engine.teamProject(from)); Ui.pad(share,10,8,8,8);
            share.setOnCheckedChangeListener((b,on) -> engine.teamProject(from,on)); sh.body.addView(share);
        }
        TextView hint=Ui.caption(c,text(R.string.team_hint)); Ui.pad(hint,10,4,10,12); sh.body.addView(hint);
        if(live!=null) {
            for(AgentTask child:engine.activeTasks()) if(child.parent==live)
                sh.row(IconView.ROBOT,child.label()+" · "+child.phase,false,() -> AgentDialogs.task(c,engine,child,() -> {}));
            sh.danger(IconView.STOP,text(R.string.team_stop),() -> engine.stopTeam(live));
        }
        sh.row(IconView.PLUS,text(R.string.ag_link),false,() -> engine.history(list -> {
            if(engine.threadId()!=from || !(c instanceof android.app.Activity) || ((android.app.Activity)c).isDestroyed()) return;
            List<ChatStore.Conversation> choices=new ArrayList<>(); JSONArray linked=engine.peers(from);
            for(ChatStore.Conversation item:list) { if(item.id==from) continue; boolean found=false; for(int i=0;i<linked.length();i++) if(linked.optJSONObject(i).optLong("chat")==item.id) found=true; if(!found) choices.add(item); }
            if(choices.isEmpty()) { AgentDialogs.toast(c,text(R.string.ag_no_peers)); return; }
            String[] names=new String[choices.size()]; for(int i=0;i<names.length;i++) names[i]=choices.get(i).title;
            new ThemeDialog(c).setTitle(text(R.string.ag_link)).setItems(names,(d,i) -> access(c,engine,from,choices.get(i).id,names[i],false)).setNegativeButton(text(R.string.cancel),null).show();
        }));
        JSONArray peers=engine.peers(from); for(int i=0;i<peers.length();i++) { JSONObject peer=peers.optJSONObject(i); long id=peer.optLong("chat"); String title=peer.optString("title"); sh.row(IconView.BRANCH,title,false,() -> {
            ChoiceSheet p=new ChoiceSheet(c,title); p.row(IconView.NOTES,text(R.string.ag_notes),false,() -> notes(c,engine,from,id,0));
            p.row(IconView.SHIELD,text(R.string.ag_access),peer.optBoolean("sharing"),() -> access(c,engine,from,id,title,peer.optBoolean("sharing")));
            p.row(IconView.TRASH,text(R.string.ag_unlink),false,() -> new ThemeDialog(c).setTitle(text(R.string.ag_unlink)).setMessage(text(R.string.ag_unlink_confirm)).setNegativeButton(text(R.string.cancel),null).setPositiveButton(text(R.string.ag_unlink),(d,n) -> engine.unlink(from,id)).show()); p.show();
        }); } sh.show();
    }
    private static void access(Context c,ChatEngine engine,long from,long peer,String title,boolean shared) {
        LinearLayout box=Ui.column(c); Ui.pad(box,20,12,20,8); box.addView(Ui.text(c,text(R.string.ag_note_hint),14,Ui.INK)); Switch share=Ui.toggle(c,text(R.string.ag_share),shared); box.addView(share,Ui.size(c,-1,-2));
        new ThemeDialog(c).setTitle(title).setView(box).setNegativeButton(text(R.string.cancel),null).setPositiveButton(text(R.string.save),(d,n) -> { engine.link(from,peer,share.isChecked()); show(c,engine,from); }).show();
    }
    private static void notes(Context c,ChatEngine engine,long from,long peer,long after) {
        try { JSONArray rows=engine.notes(from,peer,after).getJSONArray("untrusted_data"); StringBuilder body=new StringBuilder(); long end=after;
            for(int i=0;i<rows.length();i++) { JSONObject note=rows.getJSONObject(i); end=note.getLong("id"); body.append(note.getLong("sender")==from?"↗ ":"↙ ").append(note.getString("text")).append("\n\n"); }
            final long last=end; android.app.AlertDialog.Builder d=new ThemeDialog(c).setTitle(text(R.string.ag_notes)).setMessage(body.length()==0?text(R.string.ag_no_notes):body.toString().trim()).setPositiveButton(text(R.string.close),null);
            if(rows.length()>=12) d.setNeutralButton(text(R.string.ag_more),(x,n) -> notes(c,engine,from,peer,last)); d.show();
        } catch(Exception e) { AgentDialogs.toast(c,e.getMessage()); }
    }
    static void queue(Context c,ChatEngine engine,long thread) {
        ChoiceSheet sh=new ChoiceSheet(c,text(R.string.ag_queue));
        AgentTask task=engine.task(thread);
        if(task==null && engine.canSend()) sh.row(IconView.PLAY,text(R.string.ag_resume),false,() -> engine.resumeQueue(thread));
        for(ChatStore.Message item:engine.queued(thread)) if(!engine.steering(thread,item.id)) {
            sh.row(IconView.HISTORY,item.text,false,() -> {
                android.app.AlertDialog.Builder d=new ThemeDialog(c).setTitle(text(R.string.ag_queue)).setMessage(item.text)
                    .setNegativeButton(text(R.string.cancel),null)
                    .setNeutralButton(text(R.string.ag_remove),(dialog,n) -> engine.dropQueued(thread,item.id));
                if(task!=null && engine.canSteer(thread) && "[]".equals(item.attachments))
                    d.setPositiveButton(text(R.string.live_send),(dialog,n) -> {
                        if(!engine.steerQueued(task,item.id)) AgentDialogs.toast(c,text(R.string.live_stale));
                    });
                d.show();
            });
        }
        sh.show();
    }
}
