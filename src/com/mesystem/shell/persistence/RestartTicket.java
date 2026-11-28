package com.mesystem.shell;

import android.content.SharedPreferences;
import java.util.UUID;
import org.json.JSONObject;

/** Private, short-lived return address. Intent extras alone never authorize inference. */
final class RestartTicket {
    private static final String KEY="planned-relaunch";
    private static final long TTL=15*60*1000L;
    static synchronized String issue(SharedPreferences prefs,long thread,ChatStore.Message target,String account,String settings,long now) throws Exception {
        String nonce=UUID.randomUUID().toString();
        JSONObject t=new JSONObject().put("token",nonce).put("thread",thread).put("answer",target==null?0:target.id)
            .put("stopped",target!=null && "stopped".equals(target.state)).put("attempt",target==null?0:target.attempt).put("account",account).put("settings",settings).put("created",now);
        if(!prefs.edit().putString(KEY,t.toString()).commit()) throw new java.io.IOException("Cannot save restart selection");
        return nonce;
    }
    static synchronized JSONObject take(SharedPreferences prefs,String nonce,long now) {
        if(nonce==null || nonce.length()!=36) return null;
        try {
            JSONObject t=new JSONObject(prefs.getString(KEY,""));
            if(!nonce.equals(t.getString("token")) || !prefs.edit().remove(KEY).commit()) return null;
            long created=t.getLong("created"); return now>=created && now-created<=TTL?t:null;
        } catch(Exception invalid) { return null; }
    }
}
