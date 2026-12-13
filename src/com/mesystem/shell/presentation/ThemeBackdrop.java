package com.mesystem.shell;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Same backdrop renderer for the workspace and the editable miniature. */
final class ThemeBackdrop extends Drawable {
    private final Themes.Spec s;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF dest=new RectF(); private Shader glow; private Bitmap photo;
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    private static final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<>(2);
    static void image(Context c,String uri,java.util.function.Consumer<Bitmap> callback) {
        Bitmap known=cache.get(uri); if(known!=null) { callback.accept(known); return; }
        Context app=c.getApplicationContext(); io.execute(() -> { Bitmap b=cache.get(uri); if(b==null) try {
            b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.getContentResolver(),Uri.parse(uri)),(d,info,src) -> {
                int w=info.getSize().getWidth(),h=info.getSize().getHeight(); double scale=Math.min(1,1440.0/Math.max(w,h)); d.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale))); d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            }); cache.put(uri,b);
        } catch(Exception ignored) { } Bitmap result=b; new Handler(Looper.getMainLooper()).post(() -> callback.accept(result)); });
    }
    ThemeBackdrop(Context c,Themes.Spec spec) { s=spec.copy(); if(s.wall==3 && !s.photo.isEmpty()) image(c,s.photo,b -> { photo=b; invalidateSelf(); }); }
    @Override protected void onBoundsChange(Rect r) { if(!r.isEmpty() && s.wall==4) {
            glow=new RadialGradient(r.right,r.top,Math.min(r.width(),r.height())*1.16f,
                new int[]{Themes.blend(s.bg,s.accent,.16f),Themes.blend(s.bg,s.accent,.055f),s.bg},null,Shader.TileMode.CLAMP);
        } else if(!r.isEmpty() && (s.wall==1 || s.wall==2)) glow=new LinearGradient(r.left,r.top,r.right,r.bottom,new int[]{Themes.blend(s.bg,s.accent,.16f),s.bg,Themes.blend(s.bg,s.accent,.07f)},null,Shader.TileMode.CLAMP); }
    @Override public void draw(Canvas c) {
        Rect r=getBounds(); if(r.isEmpty()) return; p.setShader(glow); p.setColor(s.bg); c.drawRect(r,p); p.setShader(null);
        if(s.wall==4) {
            float unit=Math.min(r.width(),r.height()),x=r.right+unit*.05f,y=r.top-unit*.11f;
            c.save(); c.clipRect(r); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f,unit*.0014f));
            for(int i=0;i<3;i++) {
                p.setColor(Ui.wash(s.accent,34-i*9)); c.drawCircle(x,y,unit*(.42f+i*.21f),p);
            }
            p.setStyle(Paint.Style.FILL); p.setColor(Ui.wash(s.accent,110));
            c.drawCircle(x-unit*.378f,y+unit*.504f,unit*.006f,p); c.restore();
        }
        if(s.wall==2) { float gap=Math.max(16,r.width()/18f); p.setColor(Ui.wash(s.accent,46)); for(float x=r.left+gap/2;x<r.right;x+=gap) for(float y=r.top+gap/2;y<r.bottom;y+=gap) c.drawCircle(x,y,gap*.041f,p); }
        if(s.wall==3 && photo!=null) { float k=Math.max(r.width()/(float)photo.getWidth(),r.height()/(float)photo.getHeight()); dest.set(0,0,photo.getWidth()*k,photo.getHeight()*k); dest.offset(r.exactCenterX()-dest.width()/2,r.exactCenterY()-dest.height()/2); c.save(); c.clipRect(r); p.setColor(-1); c.drawBitmap(photo,null,dest,p); p.setColor(Ui.wash(s.bg,198)); c.drawRect(r,p); c.restore(); }
    }
    @Override public void setAlpha(int a) { } @Override public void setColorFilter(ColorFilter f) { } @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
