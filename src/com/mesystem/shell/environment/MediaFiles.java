package com.mesystem.shell;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.util.Base64;
import android.util.Base64InputStream;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONObject;

/** Validated assistant media. Only a locally generated id can name a private file. */
final class MediaFiles {
    static final int MAX_BYTES=Attachments.MAX_IMAGE_BYTES;
    private static IOException invalid() { return new IOException(Language.text(R.string.media_invalid)); }
    private interface Source { void write(OutputStream out) throws Exception; }
    static void copy(InputStream in,OutputStream out,OpenAiClient.Cancel cancel) throws IOException {
        byte[] buffer=new byte[32768]; int n,total=0;
        while((n=in.read(buffer))!=-1) {
            cancel.check(); total+=n; if(total>MAX_BYTES) throw invalid(); out.write(buffer,0,n);
        }
    }
    static JSONObject decode(String data,OpenAiClient.Cancel cancel) throws Exception {
        int start=data.startsWith("data:")?data.indexOf(",")+1:0;
        if(data.isEmpty() || data.length()>MAX_BYTES*4/3+128 || (data.startsWith("data:") &&
            (start<9 || start>128 || !data.regionMatches(true,start-8,";base64,",0,8)))) throw invalid();
        return store(out -> {
            byte[] bytes=data.getBytes(StandardCharsets.US_ASCII);
            try(InputStream in=new Base64InputStream(new ByteArrayInputStream(bytes,start,bytes.length-start),Base64.DEFAULT)) {
                copy(in,out,cancel);
            }
        },cancel);
    }
    // Explicit agent tool only.
    static JSONObject workspace(Context context,String path,OpenAiClient.Cancel cancel) throws Exception {
        return store(out -> WorkspaceFile.copy(context,path,MAX_BYTES,cancel,out,null),cancel);
    }
    private static JSONObject store(Source source,OpenAiClient.Cancel cancel) throws Exception {
        JSONObject item=new JSONObject().put("id",UUID.randomUUID().toString());
        File file=Attachments.file(item); boolean keep=false;
        try {
            try(OutputStream out=new FileOutputStream(file)) { source.write(out); }
            cancel.check(); inspect(file,item,false); cancel.check(); keep=true; return item;
        } finally { if(!keep) file.delete(); }
    }
    static void inspect(File file,JSONObject item,boolean imagesOnly) throws Exception {
        if(file.length()<=0 || file.length()>MAX_BYTES) throw invalid();
        BitmapFactory.Options b=new BitmapFactory.Options(); b.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getPath(),b);
        String mime=b.outMimeType,kind="image",extension;
        if(mime!=null && b.outWidth>0 && b.outHeight>0) {
            if((long)b.outWidth*b.outHeight>Attachments.MAX_PIXELS) throw invalid();
            switch(mime) {
                case "image/png": extension="png"; break;
                case "image/jpeg": extension="jpg"; break;
                case "image/gif": extension="gif"; break;
                case "image/webp": extension="webp"; break;
                case "image/heif": extension="heic"; break;
                case "image/avif": extension="avif"; break;
                default: throw invalid();
            }
            item.put("width",b.outWidth).put("height",b.outHeight);
        } else {
            if(imagesOnly) throw invalid();
            MediaMetadataRetriever probe=new MediaMetadataRetriever();
            try(FileInputStream in=new FileInputStream(file)) {
                probe.setDataSource(in.getFD());
                mime=probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
                if(mime==null) throw invalid();
                boolean video="yes".equals(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO));
                if(video) {
                    int w=Integer.parseInt(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                    int h=Integer.parseInt(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    if(w<=0 || h<=0 || (long)w*h>Attachments.MAX_PIXELS) throw invalid();
                    String rotation=probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                    boolean swap="90".equals(rotation) || "270".equals(rotation);
                    item.put("width",swap?h:w).put("height",swap?w:h);
                } else if(!"yes".equals(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))) throw invalid();
                kind=video?"video":"audio";
                long duration=Long.parseLong(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                if(duration<=0 || duration>Integer.MAX_VALUE) throw invalid(); item.put("ms",duration);
                switch(mime) {
                    case "audio/mpeg": extension="mp3"; break;
                    case "audio/x-wav": case "audio/wav": extension="wav"; break;
                    case "audio/ogg": case "application/ogg": extension="ogg"; break;
                    case "audio/flac": extension="flac"; break;
                    case "audio/aac": extension="aac"; break;
                    case "audio/mp4": case "video/mp4": extension=video?"mp4":"m4a"; mime=kind+"/mp4"; break;
                    case "video/webm": extension="webm"; break;
                    case "video/x-matroska": extension="mkv"; break;
                    default: throw invalid();
                }
            } finally { probe.release(); }
        }
        item.put("kind",kind).put("mime",mime).put("bytes",file.length())
            .put("name","MeShell-"+item.getString("id").substring(0,8)+"."+extension);
    }
}
