package com.mesystem.shell;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.os.*;
import java.util.*;

public final class AgentService extends Service {
    private final Handler main=new Handler(Looper.getMainLooper());
    private ChatEngine chat;
    private PowerManager.WakeLock wake;
    private long renewed;
    private int lastStartId;
    private boolean stopping;
    private List<AgentTask> observed=new ArrayList<>();
    private TaskNotices notices;
    private String displayed;
    private void foreground(boolean start) {
        if(start) observed=chat.activeTasks();
        AgentTask single=observed.size()==1?observed.get(0):null;
        String key=single==null?"count:"+observed.size():single.notificationId+":"+(notices.enabled(TaskNotices.Option.NAMES)?single.title:"");
        key+=":"+Language.locale().getLanguage();
        if(!start && key.equals(displayed)) return;
        Notification n=notices.progress(observed); displayed=key;
        if(Build.VERSION.SDK_INT>=34) startForeground(TaskNotices.PROGRESS_ID,n,0x40000000);
        else startForeground(TaskNotices.PROGRESS_ID,n);
    }
    private final Runnable pulse=new Runnable() { public void run() {
        observed=chat.activeTasks();
        if(observed.isEmpty()) {
            stopping=true; stopForeground(STOP_FOREGROUND_REMOVE); stopSelfResult(lastStartId); return;
        }
        long now=SystemClock.elapsedRealtime();
        if(wake!=null && now-renewed>300000) try { if(wake.isHeld()) wake.release(); wake.acquire(600000); renewed=now; } catch(Exception ignored) { wake=null; }
        foreground(false);
        main.postDelayed(this,1000);
    }};
    @Override public void onCreate() {
        super.onCreate();
        notices=new TaskNotices(this); notices.ensure(TaskNotices.Channel.ACTIVE);
        chat=((MeShellApp)getApplication()).chat(); foreground(true);
        try { wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"MeShell:Agent"); wake.setReferenceCounted(false); wake.acquire(600000); renewed=SystemClock.elapsedRealtime(); }
        catch(Exception ignored) { wake=null; }
    }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        lastStartId=id;
        if(intent!=null && "stop".equals(intent.getAction())) {
            AgentTask target=chat.task(intent.getLongExtra("task-thread",-1));
            if(target!=null && target.started==intent.getLongExtra("task-started",-1)) chat.cancel(target.thread,intent.getIntExtra("task-identity",-1));
        }
        stopping=false; foreground(true);
        main.removeCallbacks(pulse); main.post(pulse); return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        main.removeCallbacksAndMessages(null); if(wake!=null && wake.isHeld()) wake.release();
        if(!stopping && chat!=null) for(AgentTask task:observed) chat.cancel(task.thread,task.notificationId);
        super.onDestroy();
    }
}
