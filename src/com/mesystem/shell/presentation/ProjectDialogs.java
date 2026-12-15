package com.mesystem.shell;

import android.app.*;
import android.content.Context;
import android.text.InputFilter;
import android.widget.*;
import java.util.function.Consumer;
import org.json.*;
import com.mesystem.shell.ProjectStore.Space;
import static com.mesystem.shell.Language.text;

/** The inbox keeps a single filter. Access, note editing and file management are secondary sheets. */
final class ProjectDialogs {
    private static boolean alive(Context c) { return c instanceof MainActivity && !((Activity)c).isDestroyed() && !((Activity)c).isFinishing(); }
    private static void hint(ChoiceSheet sh,int res) {
        TextView t=Ui.caption(sh.c,text(res)); Ui.pad(t,8,4,8,10); sh.body.addView(t);
    }
    private static void create(ChoiceSheet sh,ProjectStore store,Consumer<Space> done) {
        for(boolean project:new boolean[]{true,false}) {
            int title=project?R.string.ps_create:R.string.ps_add_folder;
            sh.row(IconView.PLUS,text(title),false,() -> AgentDialogs.rename(sh.c,title,"",value -> done.accept(store.put("",project,value))));
        }
    }
    static void browse(Context c,ChatEngine engine,Space selected,Consumer<Space> choose) {
        ProjectStore store=engine.projects;
        ChoiceSheet sh=new ChoiceSheet(c,text(R.string.ps_assign)); hint(sh,R.string.ps_general);
        sh.row(IconView.CHAT,text(R.string.all_chats),selected==null,() -> choose.accept(null));
        if(selected!=null) sh.row(IconView.TUNE,text(R.string.ps_manage)+" · "+selected.name,false,() -> manage(c,engine,selected,choose));
        for(Space s:store.list()) sh.row(s.project?IconView.GRID:IconView.FOLDER,s.name,selected!=null && selected.id.equals(s.id),() -> choose.accept(s));
        create(sh,store,s -> { choose.accept(s); manage(c,engine,s,choose); }); sh.show();
    }
    static void assign(Context c,ChatEngine engine,long thread) {
        ChoiceSheet sh=new ChoiceSheet(c,text(R.string.ps_assign)); ProjectStore store=engine.projects;
        for(boolean project:new boolean[]{true,false}) {
            Space current=store.of(thread,project); int title=project?R.string.ps_project:R.string.ps_folder;
            sh.row(project?IconView.GRID:IconView.FOLDER,text(title)+" · "+(current==null?text(R.string.ps_none):current.name),false,() -> {
                ChoiceSheet pick=new ChoiceSheet(c,text(title));
                Consumer<Space> commit=s -> { store.assign(thread,project,s); assign(c,engine,thread); };
                pick.row(IconView.CLEAR,text(R.string.ps_none),current==null,() -> commit.accept(null));
                for(Space s:store.list()) if(s.project==project) pick.row(project?IconView.GRID:IconView.FOLDER,s.name,store.contains(thread,s),() -> commit.accept(s));
                int name=project?R.string.ps_create:R.string.ps_add_folder;
                pick.row(IconView.PLUS,text(name),false,() -> AgentDialogs.rename(c,name,"",value -> commit.accept(store.put("",project,value)))); pick.show();
            });
            if(project && current!=null) sh.row(IconView.TUNE,text(R.string.ps_manage)+" · "+current.name,false,() -> manage(c,engine,current,s -> {}));
        }
        sh.row(IconView.NOTES,text(R.string.ps_personal),false,() -> memory(c,engine,null));
        Switch mute=Ui.toggle(c,text(R.string.ps_mute),store.muted(thread)); Ui.pad(mute,12,10,10,10);
        mute.setOnCheckedChangeListener((button,on) -> store.mute(thread,on)); sh.body.addView(mute); sh.show();
    }
    private static void manage(Context c,ChatEngine engine,Space space,Consumer<Space> choose) {
        ChoiceSheet sh=new ChoiceSheet(c,space.name);
        if(space.project) {
            sh.row(IconView.NOTES,text(R.string.ps_memory),engine.projects.enabled(space,engine.memoryAccount()),() -> memory(c,engine,space));
            sh.row(IconView.CLIP,text(R.string.ps_files)+" · "+engine.projects.files(space).length(),false,() -> files(c,engine,space));
        }
        sh.row(IconView.COMPOSE,text(R.string.rename),false,() -> AgentDialogs.rename(c,R.string.rename,space.name,s -> choose.accept(engine.projects.put(space.id,space.project,s))));
        sh.danger(IconView.TRASH,text(R.string.delete),() -> new ThemeDialog(c).setTitle(space.name).setMessage(R.string.ps_delete)
            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.delete,(d,n) -> engine.removeProjectFile(space,null,() -> { if(alive(c)) choose.accept(null); })).show()); sh.show();
    }
    static void files(Context c,ChatEngine engine,Space space) {
        if(!alive(c) || engine.projects.get(space.id)==null) return;
        ChoiceSheet sh=new ChoiceSheet(c,space.name); hint(sh,R.string.ps_file_hint);
        sh.row(IconView.NOTES,text(R.string.ps_memory),engine.projects.enabled(space,engine.memoryAccount()),() -> memory(c,engine,space));
        sh.row(IconView.PLUS,text(R.string.add_attachment),false,() -> ((MainActivity)c).pickProjectFiles(space.id));
        JSONArray files=engine.projects.files(space);
        for(int i=0;i<files.length();i++) {
            JSONObject item=files.optJSONObject(i); if(item==null) continue;
            String name=item.optString("name"); sh.row(IconView.CLIP,name,false,() -> {
                ChoiceSheet one=new ChoiceSheet(c,name);
                one.row(IconView.DOWNLOAD,text(R.string.link_save),false,() -> FileLinkSpan.attachment(c,item));
                one.danger(IconView.TRASH,text(R.string.delete),() -> new ThemeDialog(c).setTitle(name).setMessage(R.string.ps_delete_file)
                    .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.delete,(d,n) -> engine.removeProjectFile(space,item.optString("id"),() -> files(c,engine,space))).show()); one.show();
            });
        }
        sh.show();
    }
    static void memory(Context c,ChatEngine engine,Space space) {
        String account=engine.memoryAccount();
        if(account.isEmpty()) { AgentDialogs.toast(c,text(R.string.connect_chatgpt_first)); return; }
        ProjectStore store=engine.projects; LinearLayout box=Ui.column(c); Ui.pad(box,18,8,18,6);
        ScrollView scroll=new ScrollView(c); scroll.addView(box);
        box.addView(Ui.caption(c,text(space==null?R.string.ps_personal_info:R.string.ps_project_info)));
        Switch share=Ui.toggle(c,text(R.string.ps_enable),store.enabled(space,account)); box.addView(share); Ui.gap(box,8);
        EditText note=Ui.input(c,text(R.string.ps_write),true); note.setMinLines(3); note.setMaxLines(9);
        note.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ProjectStore.NOTE_LIMIT)}); note.setText(store.note(space,account)); box.addView(note);
        AlertDialog dialog=new ThemeDialog(c).setTitle(space==null?text(R.string.ps_personal):space.name).setView(scroll)
            .setNeutralButton(R.string.ps_clear,null).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save,(d,n) -> {
                if(account.equals(engine.memoryAccount())) store.memory(space,account,note.getText().toString(),share.isChecked());
            }).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> { note.setText(""); share.setChecked(false); });
    }
}
