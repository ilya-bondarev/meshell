package com.mesystem.shell;

import android.util.JsonWriter;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import org.json.JSONArray;
import org.json.JSONObject;

/** Fixed-length upload without a second giant JSON string and several growing full-size arrays. */
final class ResponseBody extends OutputStream {
    private final ArrayList<byte[]> blocks=new ArrayList<>();
    private int size;
    private static final int BLOCK=32768;
    ResponseBody(JSONObject request) throws IOException {
        // Android's JsonWriter can emit ordinary string contents one character at a time.
        // Batch them before UTF-8 conversion, in particular for long base64 image URLs.
        Writer utf8=new OutputStreamWriter(this,StandardCharsets.UTF_8);
        try(JsonWriter out=new JsonWriter(new BufferedWriter(utf8,16384))) { emit(out,request); }
    }
    private static void emit(JsonWriter out,Object value) throws IOException {
        if(value instanceof JSONObject) {
            JSONObject item=(JSONObject)value; out.beginObject();
            for(Iterator<String> it=item.keys();it.hasNext();) {
                String key=it.next(); out.name(key); emit(out,item.opt(key));
            }
            out.endObject();
        } else if(value instanceof JSONArray) {
            JSONArray items=(JSONArray)value; out.beginArray();
            for(int i=0;i<items.length();i++) emit(out,items.opt(i));
            out.endArray();
        } else if(value==null || value==JSONObject.NULL) out.nullValue();
        else if(value instanceof Number) out.value((Number)value);
        else if(value instanceof Boolean) out.value((boolean)value);
        else out.value((String)value);
    }
    @Override public void write(int b) {
        if(size%BLOCK==0) blocks.add(new byte[BLOCK]);
        blocks.get(size/BLOCK)[size%BLOCK]=(byte)b; size++;
    }
    @Override public void write(byte[] b,int off,int len) {
        while(len>0) {
            if(size%BLOCK==0) blocks.add(new byte[BLOCK]);
            int n=Math.min(len,BLOCK-size%BLOCK);
            System.arraycopy(b,off,blocks.get(size/BLOCK),size%BLOCK,n);
            off+=n; size+=n; len-=n;
        }
    }
    int length() { return size; }
    void send(OutputStream stream,OpenAiClient.Cancel cancel) throws IOException {
        int left=size;
        for(byte[] block:blocks) { cancel.check(); stream.write(block,0,Math.min(left,BLOCK)); left-=BLOCK; }
    }
}
