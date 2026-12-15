package com.mesystem.shell;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;
import services.voice.SpeechPack;

/** Public, pinned data only. No account, workspace, executable or model-supplied path. */
final class DictationPacks {
    static final String ANDROID="android";
    private static final AtomicBoolean writing=new AtomicBoolean();
    private final SharedPreferences prefs;
    private final File root;
    final File engine;
    private static File directory(Context c) { return new File(c.getFilesDir(),"dictation"); }
    DictationPacks(Context c) {
        root=directory(c);
        engine=new File(c.getApplicationInfo().nativeLibraryDir,"libdictate.so");
        prefs=c.getSharedPreferences("voice",Context.MODE_PRIVATE);
    }
    File file(SpeechPack pack) { return new File(root,pack.blob); }
    private File stage() { return new File(root,"incoming.part"); }
    private boolean present(SpeechPack pack) { return file(pack).length()==pack.bytes; }
    boolean ready(SpeechPack pack) { return present(pack) && present(SpeechPack.VAD); }
    int downloadSize(SpeechPack pack) { return pack.downloadBytes(present(SpeechPack.VAD)); }
    String selected() {
        String choice=prefs.getString("dictation","");
        if(ANDROID.equals(choice)) return choice;
        SpeechPack pack=SpeechPack.find(choice);
        return pack!=null && ready(pack)?choice:"";
    }
    void select(String choice) { prefs.edit().putString("dictation",choice).apply(); }
    boolean remove(SpeechPack pack) {
        if(!writing.compareAndSet(false,true)) return false;
        try {
            if(!file(pack).delete()) return false;
            if(pack==SpeechPack.find(prefs.getString("dictation",""))) select("");
            prune(); return true;
        } finally { writing.set(false); }
    }
    private void prune() {
        stage().delete();
        for(SpeechPack pack:SpeechPack.ALL) if(present(pack)) return;
        file(SpeechPack.VAD).delete();
    }
    static void cleanup(Context c) {
        if(!directory(c).isDirectory() || !writing.compareAndSet(false,true)) return;
        try { new DictationPacks(c).prune(); } finally { writing.set(false); }
    }
    void install(SpeechPack pack,OpenAiClient.Cancel cancel,IntConsumer progress) throws Exception {
        if(!writing.compareAndSet(false,true)) throw new IOException();
        try {
            if(ready(pack)) return;
            if(!root.isDirectory() && !root.mkdirs()) throw new IOException();
            int total=downloadSize(pack);
            if(!present(SpeechPack.VAD)) fetch(SpeechPack.VAD,cancel,n -> progress.accept(n*100/total));
            fetch(pack,cancel,n -> progress.accept((int)((total-pack.compressed+n)*100L/total)));
        } finally { try { prune(); } finally { writing.set(false); } }
    }
    private void fetch(SpeechPack pack,OpenAiClient.Cancel cancel,IntConsumer progress) throws Exception {
        cancel.check();
        HttpsURLConnection conn=Http.open(SpeechPack.SOURCE+pack.file+".gz","MeShell-dictation",cancel);
        try(InputStream in=conn.getInputStream(); FileOutputStream out=new FileOutputStream(stage())) {
            unpack(pack,in,out,cancel,progress); out.getFD().sync();
        } finally { cancel.detach(conn); conn.disconnect(); }
        cancel.check();
        Files.move(stage().toPath(),file(pack).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    /** Hash the Git blob (header and exact compressed bytes), not a server-provided checksum. */
    static void unpack(SpeechPack pack,InputStream in,OutputStream out,OpenAiClient.Cancel cancel,IntConsumer progress) throws Exception {
        MessageDigest hash=MessageDigest.getInstance("SHA-1");
        hash.update(("blob "+pack.compressed+'\0').getBytes(StandardCharsets.US_ASCII));
        class Download extends DigestInputStream {
            int count;
            Download(InputStream source) { super(source,hash); }
            @Override public int read(byte[] b,int off,int len) throws IOException {
                cancel.check(); int n=super.read(b,off,len);
                if(n>0) { count+=n; if(count>pack.compressed) throw new IOException(); progress.accept(count); }
                return n;
            }
            @Override public int read() throws IOException {
                cancel.check(); int value=super.read(); if(value>=0 && ++count>pack.compressed) throw new IOException(); return value;
            }
        }
        Download data=new Download(in);
        try(GZIPInputStream gzip=new GZIPInputStream(data,65536)) {
            byte[] buf=new byte[65536]; int n,size=0;
            while((n=gzip.read(buf))!=-1) {
                cancel.check(); size+=n; if(size>pack.bytes) throw new IOException(); out.write(buf,0,n);
            }
            if(size!=pack.bytes || data.count!=pack.compressed || data.read()!=-1 ||
                !new BigInteger(pack.blob,16).equals(new BigInteger(1,hash.digest()))) throw new IOException();
        }
    }
}
