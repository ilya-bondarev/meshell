package com.mesystem.shell;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.UUID;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Untrusted Markdown: only a tap can start a bounded, unauthenticated image request. */
final class MediaFetch {
    static void cleanup(Context c) {
        File[] files=c.getCacheDir().listFiles((dir,name) -> name.startsWith("media-preview-") && name.endsWith(".tmp"));
        if(files!=null) for(File f:files) f.delete();
    }
    static String host(String url) {
        if(url==null || url.length()>8192 || !url.regionMatches(true,0,"https://",0,8)) return null;
        try {
            URI uri=new URI(url); String host=uri.getHost();
            if(host==null || host.indexOf('.')<1 || host.indexOf(':')!=-1 || uri.getRawUserInfo()!=null ||
                    (uri.getPort()!=-1 && uri.getPort()!=443) || host.matches("[0-9.]+")) return null;
            String lower=host.toLowerCase(java.util.Locale.ROOT);
            if(lower.endsWith(".") || lower.endsWith(".localhost") || lower.endsWith(".local")) return null;
            return host;
        } catch(URISyntaxException invalid) { return null; }
    }
    static File load(Context c,String url,JSONObject meta,OpenAiClient.Cancel cancel) throws Exception {
        String host=host(url); if(host==null) throw new IOException();
        for(InetAddress address:InetAddress.getAllByName(host)) {
            byte[] bytes=address.getAddress();
            if(address.isLoopbackAddress() || address.isAnyLocalAddress() || address.isSiteLocalAddress() ||
                address.isLinkLocalAddress() || address.isMulticastAddress() || (bytes.length==16 && (bytes[0]&0xfe)==0xfc) ||
                (bytes.length==4 && (bytes[0]==0 || (bytes[0]==100 && (bytes[1]&0xc0)==64)))) throw new IOException();
        }
        cancel.check(); HttpsURLConnection conn=(HttpsURLConnection)new URL(url).openConnection();
        conn.setUseCaches(false); conn.setInstanceFollowRedirects(false); conn.setConnectTimeout(12000); conn.setReadTimeout(18000);
        conn.setRequestProperty("Accept","image/*"); conn.setRequestProperty("User-Agent","MeShell-media");
        conn.setRequestProperty("Cookie",""); conn.setRequestProperty("Authorization","");
        cancel.attach(conn); File tmp=null; boolean success=false;
        try {
            if(conn.getResponseCode()!=200 || conn.getContentLengthLong()>MediaFiles.MAX_BYTES) throw new IOException();
            tmp=File.createTempFile("media-preview-",".tmp",c.getCacheDir());
            try(InputStream in=conn.getInputStream(); OutputStream out=new FileOutputStream(tmp)) { MediaFiles.copy(in,out,cancel); }
            meta.put("id",UUID.randomUUID().toString()); MediaFiles.inspect(tmp,meta,true); cancel.check();
            success=true; return tmp;
        } finally {
            cancel.detach(conn); conn.disconnect(); if(tmp!=null && !success) tmp.delete();
        }
    }
}
