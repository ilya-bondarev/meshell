package com.mesystem.shell;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.IBinder;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class MainActivity extends Activity {
    @Override protected void attachBaseContext(Context base) {
        Context localized=Language.wrap(base); super.attachBaseContext(localized); Language.initialize(localized.getResources());
    }
    private ShellService service;
    private ChatEngine chat;
    private TerminalView terminal;
    private TextView status;
    private HomePage home;
    private ChatPage conversation;
    private ConversationsPage conversations;
    private long pendingAttachmentThread,requestedThread;
    private String pendingProject="";
    private String restartNonce;
    private String pendingModuleExport="";
    private AuthPage auth;
    private SettingsPage settings;
    private ModulesPage modules;
    private FrameLayout stage;
    private View terminalPage;
    private Button setupButton;
    private boolean adb,installing,changingTerminal;
    private int terminalState;
    private WorkspaceDock dock;
    private int page,accountReturn;
    private boolean bound,control,advanced,resumed,requestedTasks;
    private int settingsReturn;
    private Button ctrlKey;
    private final ServiceConnection binding=new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name,IBinder binder) {
            service=((ShellService.LocalBinder)binder).get();
            if(service.usingAdb()!=adb) service.reconnect();
            terminal.attach(service);
            service.observe(() -> {
                status.setText(service.status);
                String notice=service.packageNotice;
                if(!service.connected) notice=adb?getString(R.string.terminal_use_local):"";
                if(!notice.contentEquals(setupButton.getText())) setupButton.setText(notice);
                setupButton.setVisibility(notice.isEmpty()?View.GONE:View.VISIBLE);
                if(resumed) { terminal.refreshed(); if(page==0) refresh(); }
            });
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            service=null; status.setText(Language.text(R.string.service_stopped_reopen_the_app)); refresh();
        }
    };
    @Override public void onCreate(Bundle saved) {
        if(Themes.current.day()) setTheme(R.style.MeShellDay); super.onCreate(saved);
        getWindow().setStatusBarColor(Ui.BG); getWindow().setNavigationBarColor(Ui.BG);
        chat=((MeShellApp)getApplication()).chat();
        LinearLayout root=Ui.column(this); root.setBackground(new ThemeBackdrop(this,Themes.current)); root.setFocusableInTouchMode(true); root.requestFocus();
        stage=new FrameLayout(this); root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        advanced=chat.advanced(); adb=LocalTerminal.adb(this); terminalState=new LocalTerminal(this).state;
        WorkspaceLayout layout=new WorkspaceLayout(this,advanced,chat.projects);
        if(advanced) terminalPage=buildTerminal();
        if(advanced) home=new HomePage(this,chat,() -> show(chat.authenticated?1:3),() -> chat.newThread(null,() -> show(1)),
            () -> show(3),() -> show(4),layout,this::destination);
        conversation=new ChatPage(this,chat,advanced?() -> show(2):null,() -> show(3),this::attachMenu,() -> show(6));
        conversations=new ConversationsPage(this,chat,() -> show(1),() -> show(4),() -> settings.switchWorkspace());
        if(saved!=null) {
            conversations.openInbox(chat.projects.get(saved.getString("inbox-space","")));
            if(saved.getBoolean("cloud-tab")) conversations.openCloud();
        }
        pendingModuleExport=saved==null?"":saved.getString("module-export","");
        pendingProject=saved==null?"":saved.getString("project-import","");
        pendingAttachmentThread=saved==null?0:saved.getLong("attachment-thread",0);
        restartNonce=saved==null?getIntent().getStringExtra("restart-ticket"):saved.getString("restart-ticket");
        requestedThread=saved==null?getIntent().getLongExtra("open-thread",0):saved.getLong("open-thread",0);
        requestedTasks=saved==null?getIntent().getBooleanExtra("open-tasks",false):saved.getBoolean("open-tasks");
        settingsReturn=saved!=null?saved.getInt("settings-return",0):0;
        accountReturn=saved==null?0:saved.getInt("account-return",0);
        auth=new AuthPage(this,chat,() -> show(1),() -> show(accountReturn));
        settings=new SettingsPage(this,chat,() -> show(3),() -> show(settingsReturn),() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),41),() -> startActivityForResult(new Intent(this,ThemeStudio.class),45));
        if(saved!=null) settings.open(saved.getString("settings-route",""));
        if(advanced) stage.addView(home); stage.addView(conversation); stage.addView(conversations); if(advanced) stage.addView(terminalPage); stage.addView(auth); stage.addView(settings);
        dock=new WorkspaceDock(this,layout,this::destination);
        LinearLayout.LayoutParams position=new LinearLayout.LayoutParams(-1,-2);
        int side=Ui.dp(this,Math.max(12,(getResources().getConfiguration().screenWidthDp-Ui.MAX_CONTENT)/2));
        position.setMargins(side,Ui.dp(this,4),side,Ui.dp(this,10)); root.addView(dock,position);
        root.setOnApplyWindowInsetsListener((v,insets) -> { dock.insets(insets); return v.onApplyWindowInsets(insets); });
        setContentView(root); page=-1;
        show(saved!=null?saved.getInt("page",0):getIntent().getBooleanExtra("open-chat",false)?1:0);
        if(page==5 && saved!=null && !saved.getString("module-route","").isEmpty()) modules.open(saved.getString("module-route"));
        if(!advanced || (!adb && terminalState!=LocalTerminal.READY)) return;
        Intent intent=new Intent(this,ShellService.class); startForegroundService(intent);
        bound=bindService(intent,binding,Context.BIND_AUTO_CREATE);
    }
    void localTerminal() {
        LocalTerminal runtime=new LocalTerminal(this);
        if(runtime.state==LocalTerminal.UNTRUSTED) { toast(getString(R.string.terminal_untrusted)); return; }
        if(runtime.state==LocalTerminal.READY && !adb) {
            if(terminalState!=runtime.state) chooseTerminal(false);
            else if(advanced) show(2); else toast(getString(R.string.terminal_activated));
            return;
        }
        boolean install=runtime.state==LocalTerminal.MISSING;
        String message=getString(install?R.string.terminal_intro:R.string.terminal_details);
        if(advanced) message+="\n\n"+getString(R.string.terminal_download);
        new ThemeDialog(this).setTitle(getString(install?R.string.terminal_install:R.string.terminal_use_local))
            .setMessage(message).setNegativeButton(getString(R.string.cancel),null)
            .setPositiveButton(getString(install?R.string.install:R.string.terminal_use_local),(d,w) -> {
                if(install) requestTerminal(); else chooseTerminal(false);
            }).show();
    }
    void adbTerminal() {
        new ThemeDialog(this).setTitle(getString(R.string.terminal_use_adb)).setMessage(getString(R.string.terminal_adb_confirm))
            .setNegativeButton(getString(R.string.cancel),null).setPositiveButton(getString(R.string.terminal_use_adb),(d,w) -> chooseTerminal(true)).show();
    }
    private void chooseTerminal(boolean useAdb) {
        if(adb!=useAdb && !chat.selectTerminal(useAdb)) { toast(getString(R.string.ws_busy)); return; }
        changingTerminal=true;
        if(advanced && page==4) page=2;
        conversation.saveDraftNow();
        if(service!=null && service.usingAdb()!=useAdb) service.reconnect();
        recreate();
    }
    private void requestTerminal() {
        if(installing) return;
        installing=true;
        new Thread(() -> {
            try {
                Intent request=TerminalInstaller.request(this);
                boolean permission=android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES.equals(request.getAction());
                if(!permission) TerminalInstaller.stage(this);
                runOnUiThread(() -> {
                    if(isFinishing() || isDestroyed()) return;
                    try { startActivityForResult(request,permission?TerminalInstaller.PERMISSION:TerminalInstaller.INSTALL); }
                    catch(RuntimeException error) { installFailed(); }
                });
            } catch(Exception error) { runOnUiThread(this::installFailed); }
        },"meshell-terminal-setup").start();
    }
    private void installFailed() {
        installing=false;
        if(!isFinishing() && !isDestroyed()) toast(getString(R.string.terminal_install_failed));
    }
    void switchWorkspace(boolean on) {
        if(!chat.setAdvanced(on)) { toast(Language.text(R.string.ws_busy)); return; }
        conversation.saveDraftNow();
        if(on) page=2; else stopService(new Intent(this,ShellService.class));
        recreate();
    }
    private void show(int target) {
        if(!advanced && (target==0 || target==2)) target=6;
        View focused=getCurrentFocus();
        if(focused!=null) { getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focused.getWindowToken(),0); focused.clearFocus(); }
        if(target==3 && page!=3 && page>=0) accountReturn=page;
        if(target==4 && page!=4) {
            if(page!=3 && page>=0) { settingsReturn=page; settings.open(""); }
            settings.refreshNotices();
        }
        if(target==5) ensureModules();
        conversation.active(target==1); conversations.active(target==6); boolean moved=page!=target; page=target;
        if(home!=null) home.setVisibility(page==0?View.VISIBLE:View.GONE);
        conversation.setVisibility(page==1?View.VISIBLE:View.GONE);
        conversations.setVisibility(page==6?View.VISIBLE:View.GONE);
        if(terminalPage!=null) terminalPage.setVisibility(page==2?View.VISIBLE:View.GONE);
        auth.setVisibility(page==3?View.VISIBLE:View.GONE);
        settings.setVisibility(page==4?View.VISIBLE:View.GONE);
        if(modules!=null) { modules.setVisibility(page==5?View.VISIBLE:View.GONE); modules.active(page==5); }
        dockChanged();
        if(moved) { View shown=current(); if(shown!=null) Ui.reveal(shown); }
        refresh();
    }
    private View current() {
        switch(page) { case 0: return home; case 1: return conversation; case 2: return terminalPage; case 3: return auth;
            case 4: return settings; case 5: return modules; case 6: return conversations; default: return null; }
    }
    private void ensureModules() {
        if(modules!=null) return;
        modules=new ModulesPage(this,((MeShellApp)getApplication()).modules(),advanced,
            () -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE),42),
            text -> { if(!chat.ready) { toast(Language.text(R.string.loading)); return; } show(1); if(!text.isEmpty()) conversation.insertText(text); },this::saveModule);
        stage.addView(modules);
    }
    void dockChanged() {
        if(dock!=null && conversations!=null) dock.select(page,conversations.isCloud(),conversations.spaceId(),modules==null?"":modules.route(),chat.threadId());
    }
    private void destination(WorkspaceLayout.Entry item) {
        if(item.route==5) { show(5); modules.open(item.module()); }
        else if(item.route==6) {
            if(item.key.equals(WorkspaceLayout.CLOUD)) conversations.openCloud();
            else {
                ProjectStore.Space next=chat.projects.get(item.space());
                if(next==null && !item.space().isEmpty()) { toast(getString(R.string.live_stale)); return; }
                conversations.openInbox(next);
            }
            show(6);
        } else if(item.route==1) {
            if(!chat.ready) { toast(getString(R.string.loading)); return; }
            if(item.thread()!=0) chat.selectThread(item.thread(),() -> show(1)); else chat.newThread(null,() -> show(1));
        } else show(item.route);
    }
    private void refresh() {
        if(conversations==null || settings==null) return;
        if(page==1) dockChanged();
        chat.reading(resumed && page==1 && chat.ready?chat.threadId():0);
        if(requestedTasks && resumed && chat.ready) {
            requestedTasks=false; AgentDialogs.tasks(this,chat,() -> show(1));
        }
        if(page==0) home.refresh(chat,service!=null && service.connected);
        if(restartNonce!=null && chat.ready) { String nonce=restartNonce; restartNonce=null; chat.returnFromRestart(nonce,note -> { if(!isDestroyed()) { show(1); if(!note.isEmpty()) toast(note); } }); }
        if(requestedThread>0 && chat.ready) { long id=requestedThread; requestedThread=0; chat.selectThread(id,() -> show(1)); }
        if(page==1) conversation.refresh(); if(page==6) conversations.refresh(); if(page==3) auth.refresh(); if(page==4) settings.refresh();
    }
    private View buildTerminal() {
        LinearLayout root=Ui.column(this); root.setBackgroundColor(Ui.BG);
        LinearLayout heading=Ui.row(this); Ui.pad(heading,20,10,8,6);
        LinearLayout names=Ui.column(this); names.addView(Ui.bold(this,Language.text(R.string.terminal),24,Ui.INK)); Ui.gap(names,5);
        status=Ui.text(this,Language.text(R.string.connecting),12,Ui.MUTED); status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END); names.addView(status);
        heading.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        heading.addView(new IconView(this,IconView.REFRESH,Language.text(R.string.reconnect_terminal),v -> { if(service!=null) service.reconnect(); else localTerminal(); }),Ui.size(this,48,48));
        heading.addView(new IconView(this,IconView.MORE,Language.text(R.string.actions_and_permissions),v -> terminalMenu()),Ui.size(this,48,48)); root.addView(heading);
        boolean missing=!adb && terminalState!=LocalTerminal.READY;
        setupButton=Ui.button(this,getString(R.string.terminal_install),missing,v -> {
            if(missing) requestTerminal();
            else if(service==null || !service.connected) localTerminal();
            else openTools();
        });
        if(missing) {
            status.setText(getString(R.string.terminal_setup));
            android.widget.ScrollView scroller=new android.widget.ScrollView(this); root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
            LinearLayout card=Ui.card(this); scroller.addView(card); Ui.pad(card,24,24,24,24);
            card.addView(Ui.text(this,getString(terminalState==LocalTerminal.UNTRUSTED?R.string.terminal_untrusted:R.string.terminal_intro),16,Ui.INK)); Ui.gap(card,18);
            if(terminalState==LocalTerminal.MISSING) {
                card.addView(Ui.caption(this,getString(R.string.terminal_download))); Ui.gap(card,16);
                card.addView(setupButton,Ui.size(this,-1,-2));
            }
            Ui.gap(card,8); card.addView(Ui.button(this,getString(R.string.terminal_use_adb),false,v -> adbTerminal()),Ui.size(this,-1,-2));
            return root;
        }
        setupButton.setVisibility(View.GONE); root.addView(setupButton,Ui.size(this,-1,-2));
        FrameLayout screen=new FrameLayout(this); screen.setBackground(Ui.shape(this,TerminalModel.DEFAULT_BG,18,Ui.BORDER));
        screen.setClipToOutline(true); Ui.pad(screen,4,6,4,6);
        terminal=new TerminalView(this); screen.addView(terminal,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,0,1); sp.setMargins(Ui.dp(this,12),Ui.dp(this,4),Ui.dp(this,12),Ui.dp(this,8)); root.addView(screen,sp);
        HorizontalScrollView bar=new HorizontalScrollView(this); bar.setHorizontalScrollBarEnabled(false);
        LinearLayout keys=Ui.row(this); Ui.pad(keys,10,0,10,0);
        ctrlKey=addKey(keys,"Ctrl",Language.text(R.string.toggle_control),v -> { control=!control; terminal.setControl(control); keycap(ctrlKey,control); });
        addKey(keys,"Esc","Escape",v -> terminal.send("\033")); addKey(keys,"Tab",Language.text(R.string.autocomplete),v -> terminal.send("\t"));
        addKey(keys,"^C",Language.text(R.string.interrupt_command),v -> terminal.send("\u0003"));
        addKey(keys,"↑",Language.text(R.string.previous_command),v -> terminal.send(terminal.arrow('A')));
        addKey(keys,"↓",Language.text(R.string.next_command),v -> terminal.send(terminal.arrow('B')));
        addKey(keys,"←",Language.text(R.string.cursor_left),v -> terminal.send(terminal.arrow('D')));
        addKey(keys,"→",Language.text(R.string.cursor_right),v -> terminal.send(terminal.arrow('C')));
        addKey(keys,"/",Language.text(R.string.slash),v -> terminal.send("/")); addKey(keys,"|",Language.text(R.string.pipe),v -> terminal.send("|"));
        addKey(keys,"~",Language.text(R.string.home_directory),v -> terminal.send("~"));
        bar.addView(keys); root.addView(bar,Ui.size(this,-1,48)); Ui.gap(root,6); return root;
    }
    private void keycap(Button key,boolean on) {
        key.setTextColor(on?Ui.BG:Ui.INK); key.setBackground(Ui.ripple(this,Ui.shape(this,on?Ui.ACCENT:Ui.PANEL2,12,on?0:Ui.BORDER),12));
    }
    private Button addKey(LinearLayout parent,String label,String description,View.OnClickListener listener) {
        Button key=Ui.button(this,label,false,listener); key.setTextSize(14); key.setContentDescription(description);
        key.setPadding(0,0,0,0); key.setTypeface(android.graphics.Typeface.MONOSPACE); keycap(key,false);
        LinearLayout.LayoutParams kp=Ui.size(this,label.length()>2?54:44,40); kp.rightMargin=Ui.dp(this,6); parent.addView(key,kp); return key;
    }
    void packagesChanged() { if(service!=null) service.packages(); }
    private void openTools() { show(4); settings.open("tools"); }
    private void terminalMenu() {
        if(terminal==null) { localTerminal(); return; }
        new ThemeDialog(this).setTitle(Language.text(R.string.terminal)).setItems(new String[]{
            Language.text(R.string.paste), Language.text(R.string.copy_screen), Language.text(R.string.discuss_screen_with_gpt), Language.text(R.string.check_permissions), Language.text(R.string.help_directories), Language.text(R.string.keyboard), Language.text(R.string.set_tools), Language.text(R.string.about)
        },(dialog,which) -> {
            ClipboardManager clipboard=getSystemService(ClipboardManager.class);
            switch(which) {
                case 0: ClipData clip=clipboard.getPrimaryClip();
                    if(clip!=null && clip.getItemCount()>0) terminal.paste(clip.getItemAt(0).coerceToText(this).toString()); break;
                case 1: clipboard.setPrimaryClip(ClipData.newPlainText("MeShell",terminal.visibleText())); toast(Language.text(R.string.screen_copied)); break;
                case 2: attachTerminal(); break;
                case 3: terminal.send("\u0015device-info\r"); break;
                case 4: terminal.send("\u0015help\r"); break;
                case 5: terminal.showKeyboard(); break;
                case 6: openTools(); break;
                case 7: about(); break;
                default: break;
            }
        }).show();
    }
    private void saveModule(org.json.JSONObject value) {
        try {
            pendingModuleExport=value.toString(2)+"\n";
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_TITLE,value.getString("id")+".json"),44);
        } catch(Exception e) { pendingModuleExport=""; toast(e.getMessage()); }
    }
    private void attachMenu() {
        ChoiceSheet sheet=new ChoiceSheet(this,Language.text(R.string.add_attachment));
        sheet.tile(IconView.IMAGE,getString(R.string.th_photo),Ui.LAVENDER,() -> pickAttachment("image/*"));
        sheet.tile(IconView.FOLDER,getString(R.string.th_file),Ui.ACCENT,() -> pickAttachment("*/*"));
        if(advanced) sheet.tile(IconView.TERMINAL,getString(R.string.terminal),Ui.GOOD,this::attachTerminal); sheet.show();
    }
    void pickProjectFiles(String id) {
        pendingProject=id; startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),46);
    }
    private void pickAttachment(String type) {
        conversation.saveDraftNow(); pendingAttachmentThread=chat.threadId(); startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),40);
    }
    private void attachTerminal() {
        if(service==null || !service.connected) { toast(Language.text(R.string.connect_the_terminal_first)); return; }
        String screen=terminal.visibleText(); show(1); conversation.attach(Language.text(R.string.android_terminal_screen),screen);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==IconStudio.PHOTO) {
            if(result==RESULT_OK && data!=null && data.getData()!=null) new IconStudio(this).importPhoto(data.getData());
            else new IconStudio(this).show();
            return;
        }
        if(request==TerminalInstaller.PERMISSION) {
            installing=false;
            if(getPackageManager().canRequestPackageInstalls()) requestTerminal(); else installFailed();
            return;
        }
        if(request==TerminalInstaller.INSTALL) {
            installing=false;
            if(new LocalTerminal(this).state==LocalTerminal.READY) {
                Packages.localInstalled(this);
                if(!advanced) toast(getString(R.string.terminal_activated));
                chooseTerminal(false);
            } else installFailed();
            return;
        }
        if(!advanced && (request==41 || request==42 || request==44)) return;
        if(request==45) { if(result==RESULT_OK) { Themes.load(this); recreate(); } return; }
        if(request==44) {
            String text=pendingModuleExport; pendingModuleExport="";
            if(result==RESULT_OK && data!=null && data.getData()!=null && !text.isEmpty()) {
                android.net.Uri destination=data.getData();
                new Thread(() -> {
                    try(java.io.OutputStream output=getContentResolver().openOutputStream(destination,"wt")) {
                        if(output==null) throw new java.io.IOException(Language.text(R.string.cannot_open_file));
                        output.write(text.getBytes(StandardCharsets.UTF_8));
                        runOnUiThread(() -> toast(Language.text(R.string.module_exported)));
                    } catch(Exception e) { runOnUiThread(() -> toast(e.getMessage())); }
                },"meshell-module-export").start();
            } return;
        }
        String project=request==46?pendingProject:"";
        if(request==46) { pendingProject=""; if(project.isEmpty()) return; }
        if((request<40 || request>42 && request!=46) || result!=RESULT_OK || data==null) return;
        if(request==40 || request==46) {
            java.util.ArrayList<android.net.Uri> selected=new java.util.ArrayList<>();
            if(data.getClipData()!=null) for(int i=0;i<data.getClipData().getItemCount();i++) selected.add(data.getClipData().getItemAt(i).getUri());
            else if(data.getData()!=null) selected.add(data.getData());
            final long thread=pendingAttachmentThread>0?pendingAttachmentThread:chat.threadId(); pendingAttachmentThread=0;
            if(selected.isEmpty()) return;
            toast(Language.text(R.string.preparing_attachments));
            new Thread(() -> {
                // Decode one at a time, then commit the entire selection to the original draft in one update.
                org.json.JSONArray batch=new org.json.JSONArray(); String failure="";
                for(android.net.Uri picked:selected) try { batch.put(Attachments.importUri(this,picked)); }
                catch(Exception e) { if(failure.isEmpty()) failure=Language.text(R.string.cannot_attach)+e.getMessage(); }
                final String error=failure;
                if(!project.isEmpty()) {
                    boolean kept=chat.projects.add(project,batch);
                    if(!kept) for(int n=0;n<batch.length();n++) Attachments.remove(batch.optJSONObject(n));
                    runOnUiThread(() -> {
                        if(isFinishing() || isDestroyed()) return;
                        if(!kept) toast(getString(R.string.live_stale));
                        else {
                            if(!error.isEmpty()) toast(error);
                            ProjectStore.Space dest=chat.projects.get(project);
                            if(dest!=null) ProjectDialogs.files(this,chat,dest);
                        }
                    }); return;
                }
                runOnUiThread(() -> {
                    boolean added=batch.length()==0 || chat.addDraftAttachments(thread,batch);
                    if(isFinishing() || isDestroyed()) return;
                    if(!added) toast(Language.text(R.string.attachment_unavailable));
                    else {
                        if(!error.isEmpty()) toast(error);
                        if(batch.length()==0) return;
                        if(chat.threadId()!=thread || page!=1) toast(Language.text(R.string.attachment_saved_in_the_original_chat));
                        else conversation.refresh();
                    }
                });
            },"meshell-import").start(); return;
        }
        if(data.getData()==null) return;
        android.net.Uri uri=data.getData();
        new Thread(() -> {
            try {
                String name=Language.text(R.string.text_file);
                try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
                    if(cursor!=null && cursor.moveToFirst()) name=cursor.getString(0);
                }
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try(InputStream in=getContentResolver().openInputStream(uri)) {
                    if(in==null) throw new java.io.IOException(Language.text(R.string.cannot_open_file));
                    byte[] buffer=new byte[4096]; int n;
                    while((n=in.read(buffer))!=-1) {
                        if(bytes.size()+n>(request==41?256000:request==42?((MeShellApp)getApplication()).modules().importLimitBytes():48000)) throw new java.io.IOException(Language.text(R.string.file_exceeds_the_size_limit));
                        bytes.write(buffer,0,n);
                    }
                }
                String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
                if(text.indexOf('\0')>=0) throw new java.io.IOException(Language.text(R.string.not_a_utf_8_text_file));
                final String title=name;
                runOnUiThread(() -> { if(!isFinishing() && !isDestroyed()) {
                    if(request==42) { show(5); modules.importModule(text); }
                    else if(request==41) { show(4); String safe=title.replaceAll("[^A-Za-z0-9_.-]","_"); settings.imported(safe.substring(0,Math.min(64,safe.length())),text); }
                    else { show(1); conversation.attach(title,text); }
                } });
            } catch(Exception e) { runOnUiThread(() -> toast(Language.text(R.string.cannot_attach_file)+e.getMessage())); }
        },"meshell-attachment").start();
    }
    private void toast(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
    private void about() {
        String version="";
        try { version=" · "+getPackageManager().getPackageInfo(getPackageName(),0).versionName; } catch(PackageManager.NameNotFoundException ignored) { }
        ShellPaths paths=new ShellBroker(this).paths;
        new ThemeDialog(this).setTitle("MeShell"+version)
            .setMessage((adb?"ADB shell":getString(R.string.terminal_local))+"\n"+paths.home+"\n"+paths.tools)
            .setPositiveButton(Language.text(R.string.ok),null).show();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==1 && settings!=null) settings.refreshNotices();
        if(request==VoicePanel.PERMISSION && conversation!=null)
            conversation.microphone(grants.length==1 && grants[0]==PackageManager.PERMISSION_GRANTED);
    }
    @Override public void onBackPressed() { if(page==1 && conversation.endVoice()) return; if(page==4) { if(!settings.back()) show(settingsReturn); return; } if(page==3) { show(accountReturn); return; } if(page==5 && modules!=null && modules.back()) return; if(page==6 && conversations.back()) return; if(!advanced && page==6) { super.onBackPressed(); return; } if(page==1) show(6); else if(page!=0) show(0); else super.onBackPressed(); }
    private final ChatEngine.Listener updates=this::refresh;
    @Override protected void onStart() {
        super.onStart();
        if(chat!=null) chat.observe(updates);
    }
    @Override protected void onResume() {
        super.onResume();
        if(!changingTerminal && !installing && (LocalTerminal.adb(this)!=adb || (!adb && new LocalTerminal(this).state!=terminalState))) {
            changingTerminal=true;
            if(!adb) stopService(new Intent(this,ShellService.class));
            recreate(); return;
        }
        resumed=true; if(page==4) settings.refreshNotices(); if(chat!=null) chat.refreshLimits(); if(terminal!=null) terminal.refreshed(); if(modules!=null) modules.active(page==5); if(conversation!=null) conversation.active(page==1); if(conversations!=null) conversations.active(page==6); refresh(); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); requestedTasks=intent.getBooleanExtra("open-tasks",false); restartNonce=intent.getStringExtra("restart-ticket"); requestedThread=intent.getLongExtra("open-thread",0); if(intent.getBooleanExtra("open-chat",false)) show(1); refresh(); }
    @Override protected void onPause() { resumed=false; if(chat!=null) chat.reading(0); if(modules!=null) modules.active(false); if(conversation!=null) conversation.active(false); if(conversations!=null) conversations.active(false); super.onPause(); }
    @Override protected void onStop() {
        if(chat!=null) chat.unobserve(updates);
        if(conversation!=null) conversation.forgetVoice();
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("project-import",pendingProject);
        state.putString("inbox-space",conversations.spaceId());
        state.putString("settings-route",settings.route()); state.putInt("settings-return",settingsReturn);
        state.putLong("open-thread",requestedThread); state.putBoolean("open-tasks",requestedTasks);
        state.putInt("page",page); state.putBoolean("cloud-tab",conversations.isCloud()); if(page==5 && modules!=null) state.putString("module-route",modules.route()); state.putInt("account-return",accountReturn); state.putString("restart-ticket",restartNonce); state.putLong("attachment-thread",pendingAttachmentThread); state.putString("module-export",pendingModuleExport); conversation.saveDraftNow(); super.onSaveInstanceState(state); }
    @Override protected void onDestroy() {
        if(service!=null) service.observe(null);
        if(modules!=null) modules.dispose();
        if(bound) unbindService(binding); super.onDestroy();
    }
}
