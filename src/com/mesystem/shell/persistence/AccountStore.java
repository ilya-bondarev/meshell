package com.mesystem.shell;

import org.json.JSONObject;
import java.util.*;

/** One atomic, Keystore-sealed account book. Legacy single-token records become its first slot. */
final class AccountStore {
    static final String LEGACY_SLOT="first";
    private final SecretStore sealed;
    AccountStore(SecretStore sealed) { this.sealed=sealed; }
    static final class Entry {
        final String key,label; final boolean active;
        Entry(String k,JSONObject v,boolean active) {
            key=k; this.active=active; String email=v.optString("email"),id=v.optString("account_id");
            label=(email.isEmpty()?"ChatGPT …"+id.substring(Math.max(0,id.length()-6)):email)+" · "+v.optString("plan","ChatGPT");
        }
    }
    private JSONObject book() throws Exception {
        JSONObject raw=sealed.load(); if(raw!=null && raw.has("slots")) return raw;
        JSONObject slots=new JSONObject(),b=new JSONObject().put("slots",slots).put("active","");
        if(raw!=null) { raw.getString("account_id"); slots.put(LEGACY_SLOT,raw); b.put("active",LEGACY_SLOT); sealed.save(b); } return b;
    }
    synchronized List<Entry> entries() throws Exception {
        JSONObject b=book(),slots=b.getJSONObject("slots"); List<Entry> out=new ArrayList<>();
        for(Iterator<String> it=slots.keys();it.hasNext();) { String k=it.next(); out.add(new Entry(k,slots.getJSONObject(k),k.equals(b.getString("active")))); }
        return Collections.unmodifiableList(out);
    }
    synchronized JSONObject load() throws Exception { JSONObject b=book(); return b.getJSONObject("slots").optJSONObject(b.getString("active")); }
    synchronized void add(JSONObject value) throws Exception {
        JSONObject b=book(),slots=b.getJSONObject("slots"); String key=UUID.randomUUID().toString();
        for(Iterator<String> it=slots.keys();it.hasNext();) { String k=it.next(); JSONObject v=slots.getJSONObject(k);
            if(v.getString("account_id").equals(value.getString("account_id")) && v.optString("email").equalsIgnoreCase(value.optString("email"))) { key=k; break; } }
        slots.put(key,value); sealed.save(b.put("active",key));
    }
    synchronized void refresh(JSONObject previous,JSONObject updated) throws Exception {
        JSONObject b=book(),slots=b.getJSONObject("slots"),v=slots.optJSONObject(b.getString("active"));
        if(v==null || !v.getString("access_token").equals(previous.getString("access_token")) || !v.getString("account_id").equals(updated.getString("account_id"))) throw new IllegalStateException("Account changed");
        slots.put(b.getString("active"),updated); sealed.save(b);
    }
    synchronized void select(String key) throws Exception {
        JSONObject b=book(); b.getJSONObject("slots").getJSONObject(key); sealed.save(b.put("active",key));
    }
    synchronized void removeActive() throws Exception {
        JSONObject b=book(); b.getJSONObject("slots").remove(b.getString("active")); sealed.save(b.put("active",""));
    }
}
