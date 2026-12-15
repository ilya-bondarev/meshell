package com.mesystem.shell;

import android.content.Context;
import android.util.Base64;
import java.io.*;
import java.security.MessageDigest;
import java.util.function.IntConsumer;

/** Checked, bounded, digest-verified snapshot of one file in the selected workspace. */
final class WorkspaceFile {
    static final long EXPORT_LIMIT=2L*1024*1024*1024;
    static boolean allowed(Context c,String path) {
        return valid(new ShellBroker(c).paths.workspace,path);
    }
    static boolean valid(String root,String path) {
        if(path==null || !path.startsWith(root+"/") || path.contains("/../") || path.endsWith("/..")) return false;
        for(int i=0;i<path.length();i++) if(Character.isISOControl(path.charAt(i)) || Character.getType(path.charAt(i))==Character.FORMAT) return false;
        return true;
    }
    private static IOException invalid() { return new IOException(Language.text(R.string.link_unavailable)); }
    static void copy(Context context,String path,long limit,OpenAiClient.Cancel cancel,OutputStream out,IntConsumer progress) throws Exception {
        ShellBroker broker=new ShellBroker(context);
        String root=broker.paths.workspace;
        if(!valid(root,path)) throw invalid();
        String check="set -e; dir=$(realpath "+ShellBroker.quote(root)+"); f=$(realpath "+ShellBroker.quote(path)+"); "+
            "case \"$f\" in \"$dir\"/*) ;; *) exit 1;; esac; test -f \"$f\"; exec 3<\"$f\"; " +
            "test \"$(readlink /proc/self/fd/0 <&3)\" = \"$f\"; ";
        ShellBroker.Result stat=broker.run(check+"n=$(stat -c %s \"$f\"); test \"$n\" -le "+limit+"; echo \"$n\"; sha256sum <&3",60000,cancel);
        String[] header=stat.output.trim().split("\\s+");
        if(stat.exitCode!=0 || stat.timedOut || stat.truncated || header.length<2 || !header[1].matches("[a-f0-9]{64}")) throw invalid();
        long length=Long.parseLong(header[0]); if(length<0 || length>limit) throw invalid();
        MessageDigest digest=MessageDigest.getInstance("SHA-256"); final int block=336*1024;
        int reported=-1;
        for(long offset=0;offset<length;offset+=block) {
            cancel.check();
            String cmd=check+"dd bs="+block+" skip="+(offset/block)+" count=1 <&3 2>/dev/null | base64";
            ShellBroker.Result chunk=broker.run(cmd,15000,cancel);
            if(chunk.exitCode!=0 || chunk.timedOut || chunk.truncated) throw invalid();
            byte[] bytes=Base64.decode(chunk.output,Base64.DEFAULT);
            if(bytes.length!=Math.min(block,length-offset)) throw invalid();
            out.write(bytes); digest.update(bytes);
            int percent=(int)((offset+bytes.length)*100/length);
            if(progress!=null && percent!=reported) { reported=percent; progress.accept(percent); }
        }
        byte[] expected=new byte[32];
        for(int i=0;i<expected.length;i++) expected[i]=(byte)Integer.parseInt(header[1].substring(2*i,2*i+2),16);
        if(!MessageDigest.isEqual(digest.digest(),expected)) throw invalid();
    }
}
