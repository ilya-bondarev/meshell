package com.mesystem.shell;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import java.util.List;

/** Channel identities are stable across upgrades. Android, not the app, controls sound and importance. */
final class TaskNotices {
    enum Channel {
        ACTIVE("agent",R.string.nt_active), DONE("replies",R.string.nt_done), ERROR("interruptions",R.string.nt_error),
        TERMINAL("terminal",R.string.nt_terminal), MASCOT("mascot",R.string.mascot_title);
        final String id; final int title;
        Channel(String id,int title) { this.id=id; this.title=title; }
    }
    enum Option {
        DONE(true,R.string.nt_done), ERROR(true,R.string.nt_error), STOP(false,R.string.nt_stop),
        AWAY(true,R.string.nt_away), NAMES(false,R.string.nt_names);
        final boolean initial; final int title;
        Option(boolean initial,int title) { this.initial=initial; this.title=title; }
    }
    static final int PROGRESS_ID=2;
    private static final int TEST_ID=74,RESULT_ID=75,FLAGS=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
    private final Context context;
    private final NotificationManager manager;
    private final SharedPreferences prefs;
    TaskNotices(Context context) {
        this.context=context; manager=context.getSystemService(NotificationManager.class);
        prefs=context.getSharedPreferences("task-notices",Context.MODE_PRIVATE);
    }
    boolean enabled(Option key) { return prefs.getBoolean(key.name(),key.initial); }
    void set(Option key,boolean on) {
        prefs.edit().putBoolean(key.name(),on).apply();
        if(key==Option.NAMES && !on) {
            // Clear existing title-bearing results, even those from previous app processes.
            for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications())
                if(n.getId()==RESULT_ID && n.getTag()!=null) manager.cancel(n.getTag(),n.getId());
        }
    }
    boolean allowed() { return manager.areNotificationsEnabled(); }
    boolean canPrompt() {
        return Build.VERSION.SDK_INT>=33 && !allowed() && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED
            && !prefs.getBoolean("asked",false);
    }
    void request(Activity host) {
        if(!canPrompt()) return;
        prefs.edit().putBoolean("asked",true).apply();
        host.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
    }
    int channelStatus(Channel key) {
        NotificationChannel c=channel(key);
        if(c==null || c.getImportance()==NotificationManager.IMPORTANCE_NONE) return R.string.nt_off;
        return c.getImportance()>=NotificationManager.IMPORTANCE_DEFAULT && c.getSound()!=null?R.string.nt_sound:R.string.nt_silent;
    }
    private NotificationChannel channel(Channel key) { return manager.getNotificationChannel(key.id); }
    boolean blocked(Channel key) { NotificationChannel c=channel(key); return c!=null && c.getImportance()==NotificationManager.IMPORTANCE_NONE; }
    void ensure(Channel key) {
        NotificationChannel existing=channel(key);
        String title=Language.text(key.title);
        if(existing!=null) {
            if(!title.contentEquals(existing.getName())) { existing.setName(title); manager.createNotificationChannel(existing); }
            return;
        }
        // Splitting results out of a previously disabled agent channel must not unmute it.
        boolean quiet=(key==Channel.DONE || key==Channel.ERROR) && blocked(Channel.ACTIVE);
        manager.createNotificationChannel(new NotificationChannel(key.id,title,quiet?NotificationManager.IMPORTANCE_NONE:NotificationManager.IMPORTANCE_LOW));
    }
    int status() {
        if(!allowed()) return R.string.nt_blocked;
        boolean success=enabled(Option.DONE) || enabled(Option.STOP),failure=enabled(Option.ERROR);
        if(!success && !failure) return R.string.nt_none;
        if(blocked(Channel.ACTIVE) || success && blocked(Channel.DONE) || failure && blocked(Channel.ERROR)) return R.string.nt_partial;
        return R.string.nt_allowed;
    }
    static Option outcome(boolean stopped,String state,String error) {
        if(stopped || "stopped".equals(state)) return Option.STOP;
        return "complete".equals(state) && error.isEmpty()?Option.DONE:Option.ERROR;
    }
    boolean deliver(Option choice,long thread,long reading) {
        return enabled(choice) && !(thread==reading && enabled(Option.AWAY));
    }
    private static Uri identity(AgentTask task) {
        return Uri.parse("meshell://task/"+task.thread+"/"+task.started+"/"+task.notificationId);
    }
    private PendingIntent open(AgentTask task) {
        Intent intent=new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if(task!=null) intent.setData(identity(task)).putExtra("open-chat",true).putExtra("open-thread",task.thread);
        else intent.setData(Uri.parse("meshell://tasks")).putExtra("open-tasks",true);
        return PendingIntent.getActivity(context,task!=null?task.notificationId:PROGRESS_ID,intent,FLAGS);
    }
    private Notification.Builder base(Channel key,AgentTask task,String text) {
        boolean names=task!=null && enabled(Option.NAMES) && task.title!=null && !task.title.trim().isEmpty();
        Notification.Builder b=new Notification.Builder(context,key.id).setSmallIcon(R.drawable.notify)
            .setContentTitle(names?task.title:"MeShell").setContentText(text).setContentIntent(open(task))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true);
        if(names) b.setPublicVersion(new Notification.Builder(context,key.id).setSmallIcon(R.drawable.notify)
            .setContentTitle("MeShell").setContentText(text).build());
        return b;
    }
    Notification progress(List<AgentTask> tasks) {
        AgentTask task=tasks.size()==1?tasks.get(0):null;
        String text=task!=null?Language.text(task.answer.id<0?R.string.compacting_context:R.string.nt_progress):tasks.isEmpty()?Language.text(R.string.starting_tasks):String.format(Language.locale(),Language.text(R.string.nt_parallel),tasks.size());
        Notification.Builder b=base(Channel.ACTIVE,task,text).setCategory(Notification.CATEGORY_PROGRESS).setOngoing(true).setShowWhen(task!=null);
        if(Build.VERSION.SDK_INT>=31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if(task!=null) {
            b.setWhen(task.started).setUsesChronometer(true);
            Intent stop=new Intent(context,AgentService.class).setData(identity(task)).setAction("stop")
                .putExtra("task-thread",task.thread).putExtra("task-identity",task.notificationId).putExtra("task-started",task.started);
            b.addAction(new Notification.Action.Builder(null,Language.text(R.string.stop),PendingIntent.getService(context,task.notificationId,stop,FLAGS)).build());
        } else if(!tasks.isEmpty()) b.addAction(new Notification.Action.Builder(null,Language.text(R.string.nt_manage),open(null)).build());
        return b.build();
    }
    static void result(Context context,AgentTask task,Option outcome,long reading) {
        try {
            TaskNotices n=new TaskNotices(context);
            if(!n.deliver(outcome,task.thread,reading) || !n.allowed()) return;
            Channel key=outcome==Option.ERROR?Channel.ERROR:Channel.DONE;
            n.ensure(key); if(n.blocked(key)) return;
            String text=Language.text(outcome==Option.ERROR?R.string.nt_failure:outcome==Option.STOP?R.string.stopped:task.answer.id<0?R.string.nt_compact:R.string.nt_reply);
            Notification result=n.base(key,task,text).setCategory(Notification.CATEGORY_STATUS).setAutoCancel(true).setOnlyAlertOnce(false).build();
            n.manager.notify("thread:"+task.thread,RESULT_ID,result);
        } catch(RuntimeException ignored) { /* An unavailable notification service must never lose a reply. */ }
    }
    void test() {
        manager.cancel(TEST_ID);
        manager.notify(TEST_ID,new Notification.Builder(context,Channel.DONE.id).setSmallIcon(R.drawable.notify).setContentTitle("MeShell")
            .setContentText(Language.text(R.string.nt_test_hint)).setTimeoutAfter(30000).setAutoCancel(true).build());
    }
}
