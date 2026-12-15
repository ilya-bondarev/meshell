package com.mesystem.shell;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import services.market.MarketRules;

/** Read-only GitHub release client. No account token, remote command, or unattended installation. */
final class AppRelease {
    static final String REPO="ilya-bondarev/meshell", AGENT="MeShell-updates";
    static final String APK_TYPE="application/vnd.android.package-archive";
    static final class Download {
        final Uri uri;
        final String name;
        private Download(Uri uri,String name) { this.uri=uri; this.name=name; }
    }
    private static final long MAX=128L*1024*1024;
    final String version,base; final long size;
    private AppRelease(String tag,long size) {
        this.version=tag.startsWith("v")?tag.substring(1):tag; this.size=size;
        base="https://github.com/"+REPO+"/releases/download/"+tag+"/";
    }
    static AppRelease parse(JSONObject release,String installed) throws Exception {
        String tag=release.getString("tag_name"); AppRelease r=new AppRelease(tag,0);
        if(release.optBoolean("draft") || release.optBoolean("prerelease") || !MarketRules.version(r.version)) throw invalid();
        if(!MarketRules.newer(r.version,installed)) return null;
        long bytes=0; boolean sums=false; JSONArray assets=release.getJSONArray("assets");
        for(int i=0;i<assets.length();i++) { JSONObject a=assets.getJSONObject(i); String n=a.getString("name");
            if(!(r.base+n).equals(a.optString("browser_download_url"))) continue;
            if(n.equals("MeShell.apk")) bytes=a.getLong("size"); if(n.equals("SHA256SUMS")) sums=true;
        }
        if(!sums || bytes<=0 || bytes>MAX) throw invalid(); return new AppRelease(tag,bytes);
    }
    static AppRelease latest(Context c,OpenAiClient.Cancel cancel) throws Exception {
        String installed=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
        byte[] json=Http.get("https://api.github.com/repos/"+REPO+"/releases/latest",AGENT,512*1024,cancel);
        return parse(new JSONObject(new String(json,StandardCharsets.UTF_8)),installed);
    }
    private static IOException invalid() { return new IOException(Language.text(R.string.release_invalid)); }
    static String checksum(String manifest) throws IOException {
        Matcher m=Pattern.compile("(?m)^([0-9a-fA-F]{64})[ \\t]+\\*?MeShell\\.apk\\r?$").matcher(manifest);
        if(!m.find()) throw invalid(); String value=m.group(1); if(m.find()) throw invalid(); return value;
    }
    private void verify(Context c,File tmp) throws Exception {
        PackageManager pm=c.getPackageManager(); int flags=PackageManager.GET_SIGNING_CERTIFICATES;
        PackageInfo own=pm.getPackageInfo(c.getPackageName(),flags),apk=pm.getPackageArchiveInfo(tmp.getPath(),flags);
        if(apk==null || !own.packageName.equals(apk.packageName) || !version.equals(apk.versionName) || apk.getLongVersionCode()<=own.getLongVersionCode()) throw invalid();
        verifySigner(own,apk);
    }
    static void verifySigner(PackageInfo own,PackageInfo apk) throws IOException {
        if(apk.signingInfo==null || own.signingInfo==null || apk.signingInfo.getApkContentsSigners().length==0 ||
            !new HashSet<>(Arrays.asList(apk.signingInfo.getApkContentsSigners())).equals(new HashSet<>(Arrays.asList(own.signingInfo.getApkContentsSigners())))) throw new IOException(Language.text(R.string.release_signer));
    }
    Download download(Context c,OpenAiClient.Cancel cancel,IntConsumer progress) throws Exception {
        String expected=checksum(new String(Http.get(base+"SHA256SUMS",AGENT,65536,cancel),StandardCharsets.US_ASCII));
        File tmp=File.createTempFile("release-",".apk",c.getCacheDir());
        try {
            MessageDigest hash=MessageDigest.getInstance("SHA-256"); long total=0; int shown=-1;
            HttpsURLConnection conn=Http.open(base+"MeShell.apk",AGENT,cancel);
            try(InputStream in=conn.getInputStream(); OutputStream out=new FileOutputStream(tmp)) {
                byte[] buf=new byte[65536]; int n;
                while((n=in.read(buf))!=-1) { cancel.check(); total+=n; if(total>size) throw invalid(); hash.update(buf,0,n); out.write(buf,0,n);
                    int percent=(int)(100*total/size); if(percent!=shown) { progress.accept(percent); shown=percent; } }
            } finally { cancel.detach(conn); conn.disconnect(); }
            if(total!=size || !new java.math.BigInteger(expected,16).equals(new java.math.BigInteger(1,hash.digest()))) throw invalid();
            verify(c,tmp); cancel.check(); String filename="MeShell-"+version+".apk";
            Uri uri=DownloadFiles.save(c,tmp,filename,APK_TYPE,cancel); ContentResolver resolver=c.getContentResolver();
            try(android.database.Cursor row=resolver.query(uri,new String[]{MediaStore.Downloads.DISPLAY_NAME},null,null,null)) { if(row!=null && row.moveToFirst()) filename=row.getString(0); } catch(RuntimeException ignored) { }
            return new Download(uri,filename);
        } finally { tmp.delete(); }
    }
}
