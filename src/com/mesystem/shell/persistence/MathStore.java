package com.mesystem.shell;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;
import services.mathematics.MathRules;

/** Persists one paper queue. A replacement and its cursor commit together. */
final class MathStore extends SQLiteOpenHelper {
    MathStore(Context context) { super(context,"mathematics.db",null,1); setWriteAheadLoggingEnabled(true); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks(ordinal INTEGER PRIMARY KEY,title TEXT NOT NULL,statement TEXT NOT NULL)");
        db.execSQL("CREATE TABLE session(id INTEGER PRIMARY KEY CHECK(id=1),position INTEGER NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int version) { throw new IllegalStateException("Unknown mathematics migration"); }
    synchronized MathRules.Sheet load() {
        SQLiteDatabase db=getReadableDatabase(); List<MathRules.Problem> tasks=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT title,statement FROM tasks ORDER BY ordinal",null)) {
            while(c.moveToNext()) tasks.add(new MathRules.Problem(c.getString(0),c.getString(1)));
        }
        if(tasks.isEmpty()) return null;
        try(Cursor c=db.rawQuery("SELECT position FROM session WHERE id=1",null)) {
            if(!c.moveToFirst()) throw new IllegalStateException("Missing mathematics session");
            return new MathRules.Sheet(tasks,c.getInt(0));
        }
    }
    synchronized void save(MathRules.Sheet sheet) {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            db.delete("tasks",null,null);
            for(int i=0;i<sheet.tasks.size();i++) {
                MathRules.Problem task=sheet.tasks.get(i); ContentValues v=new ContentValues();
                v.put("ordinal",i); v.put("title",task.title); v.put("statement",task.statement); db.insertOrThrow("tasks",null,v);
            }
            ContentValues state=new ContentValues(); state.put("id",1); state.put("position",sheet.position);
            db.insertWithOnConflict("session",null,state,SQLiteDatabase.CONFLICT_REPLACE); db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    synchronized void clear() {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try { db.delete("tasks",null,null); db.delete("session",null,null); db.setTransactionSuccessful(); }
        finally { db.endTransaction(); }
    }
}
