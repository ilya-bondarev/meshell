package com.mesystem.shell;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;

/** Explicit bilateral notebook. No implicit access through a profile, a branch or a third chat. */
final class ChatExchange {
    private final ChatStore store;
    ChatExchange(ChatStore store) { this.store=store; }
    static void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE chat_links(id INTEGER PRIMARY KEY AUTOINCREMENT, a INTEGER NOT NULL REFERENCES threads(id) ON DELETE CASCADE,b INTEGER NOT NULL REFERENCES threads(id) ON DELETE CASCADE, read_a INTEGER NOT NULL DEFAULT 0,read_b INTEGER NOT NULL DEFAULT 0,CHECK(a<b),UNIQUE(a,b))");
        db.execSQL("CREATE TABLE chat_notes(id INTEGER PRIMARY KEY AUTOINCREMENT,link INTEGER NOT NULL REFERENCES chat_links(id) ON DELETE CASCADE, sender INTEGER NOT NULL, body TEXT NOT NULL)");
        db.execSQL("CREATE INDEX notes_by_link ON chat_notes(link,id)");
    }
    private static String[] keys(long x,long y) { return new String[]{""+Math.min(x,y),""+Math.max(x,y)}; }
    synchronized void connect(long from,long peer,boolean shareText) {
        if(peer==from) throw new IllegalArgumentException("Choose another chat"); SQLiteDatabase db=store.getWritableDatabase(); db.beginTransaction();
        try { String[] k=keys(from,peer); db.execSQL("INSERT OR IGNORE INTO chat_links(a,b) VALUES(?,?)",k);
            ContentValues v=new ContentValues(); v.put(from<peer?"read_a":"read_b",shareText?1:0); db.update("chat_links",v,"a=? AND b=?",k); db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    synchronized void disconnect(long from,long peer) { store.getWritableDatabase().delete("chat_links","a=? AND b=?",keys(from,peer)); }
    synchronized JSONArray peers(long from) throws JSONException {
        JSONArray out=new JSONArray(); try(Cursor c=store.getReadableDatabase().rawQuery("SELECT t.id,t.title,CASE WHEN t.id=l.a THEN read_a ELSE read_b END,CASE WHEN t.id=l.a THEN read_b ELSE read_a END FROM chat_links l JOIN threads t ON t.id=CASE WHEN l.a=? THEN l.b ELSE l.a END WHERE l.a=? OR l.b=? ORDER BY t.id",new String[]{""+from,""+from,""+from})) {
            while(c.moveToNext()) out.put(new JSONObject().put("chat",c.getLong(0)).put("title",c.getString(1)).put("can_read",c.getInt(2)!=0).put("sharing",c.getInt(3)!=0));
        } return out;
    }
    synchronized JSONObject action(long from,String op,JSONObject args) throws Exception {
        if(op.equals("chat_peers")) return new JSONObject().put("peers",peers(from));
        long to=args.getLong("chat"); SQLiteDatabase db=store.getWritableDatabase(); long link; boolean history;
        try(Cursor c=db.rawQuery("SELECT id,read_a,read_b FROM chat_links WHERE a=? AND b=?",keys(from,to))) {
            if(to==from || !c.moveToFirst()) throw new IllegalArgumentException("Chat is not linked"); link=c.getLong(0); history=c.getInt(to<from?1:2)!=0;
        }
        if(op.equals("chat_post")) { String body=args.getString("text").trim(); if(body.isEmpty() || body.length()>4000) throw new IllegalArgumentException("Note must contain 1..4000 characters");
            ContentValues v=new ContentValues(); v.put("link",link); v.put("sender",from); v.put("body",body); return new JSONObject().put("note_id",db.insertOrThrow("chat_notes",null,v)); }
        if(op.equals("chat_withdraw")) return new JSONObject().put("removed",db.delete("chat_notes","link=? AND sender=? AND id=?",new String[]{""+link,""+from,""+args.getLong("note_id")})==1);
        boolean transcript=op.equals("chat_extract"); if(!transcript && !op.equals("chat_notes")) throw new IllegalArgumentException("Unknown chat operation");
        if(transcript && !history) throw new IllegalStateException("Peer has not shared its message text");
        String sql=transcript?"SELECT id,role,substr(text,1,2000),length(text)>2000 FROM messages WHERE thread=? AND id>? AND state='complete' ORDER BY id LIMIT 12":"SELECT id,sender,body,0 FROM chat_notes WHERE link=? AND id>? ORDER BY id LIMIT 12";
        JSONArray data=new JSONArray(); try(Cursor c=db.rawQuery(sql,new String[]{""+(transcript?to:link),""+Math.max(0,args.optLong("after"))})) { while(c.moveToNext()) data.put(new JSONObject().put("id",c.getLong(0)).put(transcript?"role":"sender",c.getString(1)).put("text",c.getString(2)).put("excerpt",c.getInt(3)!=0)); }
        return new JSONObject().put("untrusted_data",data);
    }
}
