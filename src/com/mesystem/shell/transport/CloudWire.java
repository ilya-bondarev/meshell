package com.mesystem.shell;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Uncompressed, single-message gRPC and the protobuf subset used by ThreadService. */
final class CloudWire {
    static final int MAX=8*1024*1024, REQUEST_MS=30000;
    static final class Failure extends IOException {
        static final int PROTOCOL=-1,SIZE=-2,NETWORK=-3,PLATFORM=-4;
        final int code; // Nonnegative codes are gRPC status codes. No server text or headers.
        Failure(int code) { this.code=code; }
    }
    static Failure invalid() { return new Failure(Failure.PROTOCOL); }
    static ByteBuffer frame(byte[] body) throws Failure {
        if(body.length>MAX) throw new Failure(Failure.SIZE);
        ByteBuffer data=ByteBuffer.allocateDirect(5+body.length);
        data.put((byte)0).putInt(body.length).put(body); data.flip(); return data;
    }
    static Failure httpFailure(int http) { return new Failure(http==401?16:http==403?7:http==429?8:http==404?12:14); }
    static byte[] response(int http,String type,String initial,String trailer,byte[] data) throws Failure {
        if(http!=200) throw httpFailure(http);
        if(type==null || !type.matches("(?i)application/grpc(\\+proto)?(;.*)?")) throw invalid();
        // Trailers-only errors may arrive as headers. Initial OK never acknowledges a mutation.
        String status=initial!=null?initial:trailer;
        if(status==null || !status.matches("[0-9]|1[0-6]") || (initial!=null && trailer!=null)) throw invalid();
        if(!status.equals("0")) throw new Failure(Integer.parseInt(status));
        if(initial!=null || data.length<5 || data.length>MAX+5 || data[0]!=0 || ByteBuffer.wrap(data).getInt(1)!=data.length-5) throw invalid();
        return Arrays.copyOfRange(data,5,data.length);
    }

    static final class Out extends ByteArrayOutputStream {
        private void varint(long n) {
            while((n & ~127L)!=0) { write((int)n|128); n>>>=7; }
            write((int)n);
        }
        Out number(int tag,long value) { varint(tag<<3); varint(value); return this; }
        Out text(int tag,String value) { return bytes(tag,value.getBytes(StandardCharsets.UTF_8)); }
        Out message(int tag,Out value) { return bytes(tag,value.toByteArray()); }
        private Out bytes(int tag,byte[] value) {
            varint((tag<<3)|2); varint(value.length); write(value,0,value.length); return this;
        }
    }

    /** Decode only requested submessages, so opaque tool output never becomes text. */
    static final class In {
        private final List<Field> fields=new ArrayList<>();
        private static final class Field {
            int tag; long value; ByteBuffer bytes;
        }
        In(byte[] data) throws Failure { this(ByteBuffer.wrap(data)); }
        private In(ByteBuffer data) throws Failure {
            if(data.remaining()>MAX) throw new Failure(Failure.SIZE);
            while(data.hasRemaining()) {
                long key=varint(data);
                if(key<8 || key>0xffffffffL || fields.size()>=4096) throw invalid();
                Field field=new Field(); field.tag=(int)(key>>>3);
                int wire=(int)key&7;
                if(wire==0) field.value=varint(data);
                else {
                    if(wire!=1 && wire!=2 && wire!=5) throw invalid();
                    long length=wire==1?8:wire==5?4:varint(data);
                    if(length<0 || length>data.remaining()) throw invalid();
                    if(wire==2) { field.bytes=data.slice(); field.bytes.limit((int)length); }
                    data.position(data.position()+(int)length);
                    if(wire!=2) continue;
                }
                fields.add(field);
            }
        }
        private static long varint(ByteBuffer data) throws Failure {
            long value=0;
            for(int shift=0;shift<64;shift+=7) {
                if(!data.hasRemaining()) throw invalid();
                int b=data.get()&255; if(shift==63 && b>1) throw invalid();
                value|=(long)(b&127)<<shift;
                if(b<128) return value;
            }
            throw invalid();
        }
        private Field one(int tag,boolean bytes) throws Failure {
            Field result=null;
            for(Field f:fields) if(f.tag==tag) {
                if(result!=null || (f.bytes!=null)!=bytes) throw invalid();
                result=f;
            }
            return result;
        }
        long number(int tag,long fallback) throws Failure { Field f=one(tag,false); return f==null?fallback:f.value; }
        String text(int tag) throws Failure {
            Field f=one(tag,true); if(f==null) return "";
            try { return StandardCharsets.UTF_8.newDecoder().decode(f.bytes.duplicate()).toString(); }
            catch(java.nio.charset.CharacterCodingException e) { throw invalid(); }
        }
        String id(int tag) throws Failure { String id=text(tag); if(id.trim().isEmpty()) throw invalid(); return id; }
        In optional(int tag) throws Failure { Field f=one(tag,true); return f==null?null:new In(f.bytes.duplicate()); }
        In message(int tag) throws Failure { In value=optional(tag); if(value==null) throw invalid(); return value; }
        List<In> rows(int tag) throws Failure {
            List<In> rows=new ArrayList<>();
            for(Field f:fields) if(f.tag==tag) {
                if(f.bytes==null || rows.size()>=512) throw invalid();
                rows.add(new In(f.bytes.duplicate()));
            }
            return rows;
        }
    }
}
