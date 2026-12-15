package com.mesystem.shell;

import android.content.*;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.*;
import java.nio.file.Files;

/** Publish a finished file to the user's Downloads only after copying succeeds. */
final class DownloadFiles {
    static Uri save(Context c,File file,String name,String mime,OpenAiClient.Cancel cancel) throws IOException {
        return publish(c,name,mime,cancel,out -> Files.copy(file.toPath(),out));
    }
    interface Source { void write(OutputStream stream) throws IOException; }
    static Uri publish(Context c,String name,String mime,OpenAiClient.Cancel cancel,Source source) throws IOException {
        ContentValues values=new ContentValues(); values.put(MediaStore.Downloads.DISPLAY_NAME,name); values.put(MediaStore.Downloads.MIME_TYPE,mime);
        values.put(MediaStore.Downloads.RELATIVE_PATH,android.os.Environment.DIRECTORY_DOWNLOADS+"/MeShell"); values.put(MediaStore.Downloads.IS_PENDING,1);
        ContentResolver resolver=c.getContentResolver(); Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        if(uri==null) throw new IOException(Language.text(R.string.media_save_error));
        try {
            try(OutputStream out=resolver.openOutputStream(uri)) { if(out==null) throw new IOException(Language.text(R.string.media_save_error)); source.write(out); }
            cancel.check(); values.clear(); values.put(MediaStore.Downloads.IS_PENDING,0);
            if(resolver.update(uri,values,null,null)!=1) throw new IOException(Language.text(R.string.media_save_error));
            return uri;
        } catch(IOException | RuntimeException e) { resolver.delete(uri,null,null); throw e; }
    }
}
