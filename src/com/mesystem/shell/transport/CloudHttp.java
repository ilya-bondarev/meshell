package com.mesystem.shell;

import android.content.Context;
import android.net.http.BidirectionalStream;
import android.net.http.HeaderBlock;
import android.net.http.HttpEngine;
import android.net.http.HttpException;
import android.net.http.UrlResponseInfo;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import com.mesystem.shell.CloudWire.Failure;

/** Android 14+. The stream API exposes gRPC trailers and does not follow redirects. */
final class CloudHttp implements BidirectionalStream.Callback {
    private static final String ORIGIN="https://codex-cloud-backend.chatgpt.com";
    private static final String SERVICE=ORIGIN+"/oaiproto.codex_app_server_backend.ThreadService/";
    private static final Executor callbacks=Executors.newSingleThreadExecutor();
    private static HttpEngine engine;
    private static synchronized HttpEngine engine(Context app) {
        if(engine==null) engine=new HttpEngine.Builder(app).setEnableQuic(false).setEnableHttp2(true).build();
        return engine;
    }
    private final CountDownLatch complete=new CountDownLatch(1);
    private final ByteArrayOutputStream received=new ByteArrayOutputStream();
    private final ByteBuffer upload;
    private int http;
    private String type,initial,trailer;
    private Failure failure;
    private CloudHttp(byte[] request) throws Failure { upload=CloudWire.frame(request); }

    // One bounded read budget for the entire picker, including all pages and scopes.
    static CloudCatalog.Get catalog(String token,String account,BooleanSupplier cancelled) {
        long deadline=SystemClock.elapsedRealtime()+10000;
        return path -> {
            if(cancelled.getAsBoolean()) throw new Failure(1);
            int remaining=(int)(deadline-SystemClock.elapsedRealtime());
            if(remaining<=0) throw new Failure(4);
            HttpsURLConnection connection=(HttpsURLConnection)new URL(ORIGIN+path).openConnection();
            try {
                connection.setInstanceFollowRedirects(false); connection.setUseCaches(false);
                connection.setConnectTimeout(remaining); connection.setReadTimeout(remaining);
                connection.setRequestProperty("Authorization","Bearer "+token);
                connection.setRequestProperty("chatgpt-account-id",account);
                if(path.startsWith("/v2/environment-configs?")) connection.setRequestProperty("x-openai-product-sku","codex");
                int status=connection.getResponseCode();
                if(status!=200) throw CloudWire.httpFailure(status);
                try(InputStream in=connection.getInputStream()) {
                    ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] b=new byte[16384];
                    for(int n;(n=in.read(b))!=-1;) {
                        if(cancelled.getAsBoolean()) throw new Failure(1);
                        if(SystemClock.elapsedRealtime()>=deadline) throw new Failure(4);
                        if(out.size()+n>1024*1024) throw new Failure(Failure.SIZE);
                        out.write(b,0,n);
                    }
                    return out.toByteArray();
                }
            } finally { connection.disconnect(); }
        };
    }
    static byte[] unary(Context app,String token,String account,CloudClient.Method method,byte[] request,BooleanSupplier cancelled) throws Exception {
        CloudHttp call=new CloudHttp(request);
        BidirectionalStream stream=engine(app).newBidirectionalStreamBuilder(SERVICE+method.name(),callbacks,call)
            .setHttpMethod("POST").addHeader("content-type","application/grpc").addHeader("te","trailers")
            .addHeader("authorization","Bearer "+token).addHeader("chatgpt-account-id",account).build();
        if(cancelled.getAsBoolean()) throw new Failure(1);
        long end=SystemClock.elapsedRealtime()+CloudWire.REQUEST_MS;
        stream.start();
        try {
            while(!call.complete.await(250,TimeUnit.MILLISECONDS)) {
                if(cancelled.getAsBoolean()) throw new Failure(1);
                if(SystemClock.elapsedRealtime()>=end) throw new Failure(4);
            }
        } finally { if(!stream.isDone()) stream.cancel(); }
        if(call.failure!=null) throw call.failure;
        return CloudWire.response(call.http,call.type,call.initial,call.trailer,call.received.toByteArray());
    }
    private static String header(HeaderBlock headers,String key) {
        String value=null;
        for(Map.Entry<String,String> entry:headers.getAsList()) if(key.equalsIgnoreCase(entry.getKey())) {
            if(value!=null) return ""; // ambiguous metadata
            value=entry.getValue();
        }
        return value;
    }
    public void onStreamReady(BidirectionalStream stream) { stream.write(upload,true); stream.flush(); }
    public void onWriteCompleted(BidirectionalStream stream,UrlResponseInfo info,ByteBuffer buffer,boolean end) { }
    public void onResponseHeadersReceived(BidirectionalStream stream,UrlResponseInfo info) {
        http=info.getHttpStatusCode(); type=header(info.getHeaders(),"content-type"); initial=header(info.getHeaders(),"grpc-status");
        stream.read(ByteBuffer.allocateDirect(32768));
    }
    public void onReadCompleted(BidirectionalStream stream,UrlResponseInfo info,ByteBuffer buffer,boolean end) {
        buffer.flip();
        if(received.size()+buffer.remaining()>CloudWire.MAX+5) { failure=new Failure(Failure.SIZE); stream.cancel(); return; }
        byte[] part=new byte[buffer.remaining()]; buffer.get(part); received.write(part,0,part.length);
        if(!end) { buffer.clear(); stream.read(buffer); }
    }
    public void onResponseTrailersReceived(BidirectionalStream stream,UrlResponseInfo info,HeaderBlock headers) {
        trailer=header(headers,"grpc-status");
    }
    public void onSucceeded(BidirectionalStream stream,UrlResponseInfo info) { complete.countDown(); }
    public void onFailed(BidirectionalStream stream,UrlResponseInfo info,HttpException error) {
        failure=new Failure(Failure.NETWORK); complete.countDown();
    }
    public void onCanceled(BidirectionalStream stream,UrlResponseInfo info) {
        if(failure==null) failure=new Failure(1); complete.countDown();
    }
}
