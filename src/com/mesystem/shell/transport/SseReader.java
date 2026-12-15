package com.mesystem.shell;

import java.io.IOException;
import java.io.Reader;

final class SseReader {
    interface Event { boolean receive(String data) throws Exception; }
    // Completed image items can be larger than an ordinary text event. One shared buffer per event,
    // not a line buffer and another full copy. Drop oversized backing arrays after dispatch.
    // Allow the base64 of one full file plus JSON, escaping and completion metadata.
    private static final int LIMIT=MediaFiles.MAX_BYTES*4/3+1024*1024, RETAIN=65536;
    static void read(Reader source,Event event) throws Exception {
        char[] buffer=new char[8192]; StringBuilder data=new StringBuilder();
        boolean first=true; int start=0,n;
        while((n=source.read(buffer))!=-1) for(int i=0;i<n;i++) {
            char c=buffer[i];
            if(first) { first=false; if(c==0xfeff) continue; }
            if(c!='\n') {
                if(data.length()>=LIMIT) throw new IOException(Language.text(R.string.openai_event_too_large));
                data.append(c); continue;
            }
            int end=data.length(); if(end>start && data.charAt(end-1)=='\r') data.setLength(--end);
            if(end==start) {
                if(start>0) {
                    data.setLength(start-1);
                    String raw=data.toString();
                    if(data.capacity()>RETAIN) data=new StringBuilder(); else data.setLength(0);
                    if(!event.receive(raw)) return;
                }
            } else if(end-start>=5 && data.indexOf("data:",start)==start) {
                data.delete(start,start+(end-start>5 && data.charAt(start+5)==' '?6:5));
                data.append('\n');
            } else data.setLength(start);
            start=data.length();
        }
        throw new java.io.EOFException(Language.text(R.string.connection_ended_before_the_response_completed_you_can_retry));
    }
}
