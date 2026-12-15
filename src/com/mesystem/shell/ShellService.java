package com.mesystem.shell;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ShellService extends Service {
    public final class LocalBinder extends Binder { ShellService get() { return ShellService.this; } }
    public interface Listener { void changed(); }
    final TerminalModel terminal=new TerminalModel(30,80);
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AtomicBoolean updatePending=new AtomicBoolean();
    private final IBinder binder=new LocalBinder();
    private volatile Connection connection;
    private volatile Listener listener;
    volatile String status=Language.text(R.string.connecting);
    volatile boolean connected;
    volatile String packageNotice="";
    private int reconnectsRemaining;
    private ConnectivityManager connectivity;
    private final ConnectivityManager.NetworkCallback network=new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities caps) {
            if(Packages.eligible(caps)) main.post(ShellService.this::packages);
        }
    };
    void packages() {
        Connection active=connection;
        if(connected && active!=null && active.current()) Packages.automatic(this,active.shell,text -> main.post(() -> {
            // Reconnecting a PTY does not stop an ongoing installation on the same backend.
            Connection current=connection;
            if(current!=null && current.shell.paths.adb==active.shell.paths.adb && !packageNotice.equals(text)) {
                packageNotice=text; notifyChanged();
            }
        }));
    }

    @Override public void onCreate() {
        super.onCreate();
        new TaskNotices(this).ensure(TaskNotices.Channel.TERMINAL);
        Intent open=new Intent(this,MainActivity.class);
        PendingIntent pending=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification=new Notification.Builder(this,TaskNotices.Channel.TERMINAL.id)
            .setSmallIcon(com.mesystem.shell.R.drawable.notify).setContentTitle("MeShell")
            .setContentText(Language.text(R.string.nt_terminal_text))
            .setContentIntent(pending).setOngoing(true).setShowWhen(false).build();
        if(Build.VERSION.SDK_INT>=34) startForeground(1,notification,0x40000000);
        else startForeground(1,notification);
        try {
            connectivity=getSystemService(ConnectivityManager.class);
            connectivity.registerDefaultNetworkCallback(network);
        } catch(RuntimeException unavailable) { connectivity=null; }
        terminal.setReply(this::send);
        reconnect();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) { return START_NOT_STICKY; }
    @Override public IBinder onBind(Intent intent) { return binder; }
    @Override public void onDestroy() {
        Connection old=connection; connection=null;
        if(old!=null) old.close();
        if(connectivity!=null) connectivity.unregisterNetworkCallback(network);
        listener=null; main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    void observe(Listener value) {
        listener=value;
        if(value!=null && !connected && connection!=null && connection.closed) reconnect();
        notifyChanged();
    }
    private void notifyChanged() {
        if(updatePending.compareAndSet(false,true)) main.postDelayed(() -> {
            updatePending.set(false);
            Listener current=listener;
            if(current!=null) current.changed();
        },16);
    }
    boolean usingAdb() { Connection c=connection; return c!=null && c.shell.paths.adb; }
    synchronized void reconnect() {
        reconnectsRemaining=8; connect();
    }
    private synchronized void connect() {
        Connection old=connection;
        Connection next=new Connection(); connection=next;
        if(old!=null) {
            old.close();
            if(old.shell.paths.adb!=next.shell.paths.adb) { terminal.reset(); packageNotice=""; }
        }
        connected=false; status=Language.text(R.string.connecting); notifyChanged();
        new Thread(next,"meshell-reader").start();
    }
    boolean send(String value) { return send(value.getBytes(StandardCharsets.UTF_8)); }
    boolean send(byte[] data) {
        Connection current=connection;
        if(!connected || current==null) return false;
        if(data.length>32768) { status=Language.text(R.string.paste_is_limited_to_32_kib); notifyChanged(); return false; }
        return current.enqueue((byte)'D',data);
    }
    void resize(int rows,int columns) {
        terminal.resize(rows,columns);
        Connection current=connection;
        if(connected && current!=null) current.enqueue((byte)'R',new byte[]{
            (byte)(rows>>>8),(byte)rows,(byte)(columns>>>8),(byte)columns});
    }

    private static final class Packet {
        final byte type; final byte[] bytes;
        Packet(byte type,byte[] bytes) { this.type=type; this.bytes=bytes; }
    }
    private final class Connection implements Runnable {
        private final ShellBroker shell=new ShellBroker(ShellService.this);
        private final Socket socket=new Socket();
        private final ArrayBlockingQueue<Packet> writes=new ArrayBlockingQueue<>(64);
        private volatile boolean closed;
        private Thread writer;
        private boolean current() { return connection==this && !closed; }
        void close() {
            closed=true;
            try { socket.close(); } catch(IOException ignored) { }
            if(writer!=null) writer.interrupt();
            writes.clear();
        }
        boolean enqueue(byte type,byte[] data) {
            if(!current()) return false;
            if(writes.offer(new Packet(type,data))) return true;
            status=Language.text(R.string.input_queue_full_wait_for_the_command); notifyChanged(); return false;
        }
        @Override public void run() {
            try(ShellBroker.Session session=shell.new Session(socket,terminal.rows(),terminal.columns())) {
                DataInputStream in=session.in; DataOutputStream out=session.out;
                if(!current()) return;
                socket.setSoTimeout(0);
                writer=new Thread(() -> {
                    try {
                        while(current()) {
                            Packet packet=writes.take();
                            out.writeByte(packet.type); out.writeInt(packet.bytes.length); out.write(packet.bytes); out.flush();
                        }
                    } catch(Exception error) { try { socket.close(); } catch(IOException ignored) { } }
                },"meshell-writer");
                writer.start();
                byte[] buffer=new byte[65536];
                while(current()) {
                    int type=in.readUnsignedByte(), length=in.readInt();
                    if(length<0 || length>buffer.length) throw new IOException(Language.text(R.string.invalid_packet));
                    in.readFully(buffer,0,length);
                    synchronized(ShellService.this) {
                        if(!current()) break;
                        if(type=='D') terminal.feed(buffer,length);
                        else if(type=='S') {
                            status=new String(buffer,0,length,StandardCharsets.UTF_8); connected=true;
                            main.post(ShellService.this::packages);
                            // The keyboard/view can resize while the handshake is in flight.
                            resize(terminal.rows(),terminal.columns());
                        }
                        else if(type=='X') { status=Language.text(R.string.shell_exited_tap_to_reconnect); connected=false; notifyChanged(); break; }
                        else throw new IOException(Language.text(R.string.unknown_packet_type));
                        notifyChanged();
                    }
                }
            } catch(Exception error) {
                synchronized(ShellService.this) {
                    if(!current()) return;
                    connected=false;
                    status=Language.text(shell.paths.adb?R.string.adb_unavailable:R.string.terminal_unavailable);
                    android.util.Log.w("MeShell","Local broker: "+error.getClass().getSimpleName()+": "+error.getMessage());
                    notifyChanged();
                }
                if(!shell.paths.adb && new LocalTerminal(ShellService.this).state!=LocalTerminal.READY) return;
                main.postDelayed(() -> {
                    if(connection==this && !connected && listener!=null && reconnectsRemaining>0) {
                        reconnectsRemaining--; connect();
                    }
                },1000);
            } finally { close(); }
        }
    }
}
