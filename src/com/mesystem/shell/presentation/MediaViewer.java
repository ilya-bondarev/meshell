package com.mesystem.shell;

import android.app.Dialog;
import android.content.Context;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.File;
import org.json.JSONObject;

/** Full size only on demand; keep large frames and any animation out of the chat scroll. */
final class MediaViewer {
    static ImageDecoder.OnHeaderDecodedListener scaled(int edge) {
        return (decoder,info,source) -> {
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            if(w<1 || h<1 || (long)w*h>Attachments.MAX_PIXELS) throw new IllegalArgumentException();
            double scale=Math.min(1,edge/(double)Math.max(w,h));
            decoder.setTargetSize(Math.max(1,(int)Math.round(w*scale)),Math.max(1,(int)Math.round(h*scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        };
    }
    static android.graphics.Bitmap preview(File file,boolean movie,int edge) throws Exception {
        if(!movie) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file),scaled(edge));
        android.media.MediaMetadataRetriever video=new android.media.MediaMetadataRetriever();
        try(java.io.FileInputStream input=new java.io.FileInputStream(file)) {
            video.setDataSource(input.getFD());
            return video.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,edge,edge);
        } finally { video.release(); }
    }
    static void show(Context c,File file,JSONObject item) {
        boolean movie="video".equals(item.optString("kind"));
        LinearLayout root=Ui.column(c); root.setBackgroundColor(0xff101013);
        VideoView video=movie?new VideoView(c):null;
        Zoom photo=movie?null:new Zoom(c);
        Dialog dialog=new Dialog(c,android.R.style.Theme_Material_NoActionBar) {
            @Override public void onWindowFocusChanged(boolean focused) {
                super.onWindowFocusChanged(focused);
                if(!focused) {
                    if(video!=null && video.isPlaying()) video.pause();
                    if(photo!=null) photo.motion(false);
                } else if(photo!=null) photo.motion(true);
            }
        };
        LinearLayout top=Ui.row(c); Ui.pad(top,6,4,6,4); root.addView(top);
        IconView back=new IconView(c,IconView.BACK,Language.text(R.string.close),v -> dialog.dismiss());
        back.color(0xffffffff); top.addView(back,Ui.size(c,48,48));
        TextView name=Ui.bold(c,item.optString("name"),14,0xffeeeeee); name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE); top.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        IconView save=MediaView.save(c,file,item); save.color(0xffffffff); top.addView(save,Ui.size(c,48,48));
        FrameLayout stage=new FrameLayout(c); root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        ProgressBar loading=new ProgressBar(c); stage.addView(loading,new FrameLayout.LayoutParams(Ui.dp(c,36),Ui.dp(c,36),Gravity.CENTER));
        Runnable failure=() -> { if(dialog.isShowing()) { dialog.dismiss(); AgentDialogs.toast(c,Language.text(R.string.media_invalid)); } };
        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> {
            if(video!=null) video.stopPlayback();
            if(photo!=null) { photo.motion(false); photo.setImageDrawable(null); }
        });
        dialog.show(); dialog.getWindow().setLayout(-1,-1);
        if(movie) {
            stage.addView(video,0,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
            MediaController controls=new MediaController(c); controls.setAnchorView(video); video.setMediaController(controls);
            video.setOnErrorListener((p,what,extra) -> { failure.run(); return true; });
            video.setOnPreparedListener(p -> {
                loading.setVisibility(View.GONE);
                if(dialog.isShowing() && root.hasWindowFocus()) video.start();
            });
            video.setVideoURI(Uri.fromFile(file));
        } else {
            stage.addView(photo,new FrameLayout.LayoutParams(-1,-1));
            MediaView.io.execute(() -> {
                try {
                    Drawable frame=ImageDecoder.decodeDrawable(ImageDecoder.createSource(file),scaled("image/gif".equals(item.optString("mime"))?1440:2560));
                    MediaView.main.post(() -> {
                        if(!dialog.isShowing()) return;
                        loading.setVisibility(View.GONE); photo.setImageDrawable(frame); photo.fit();
                        if(frame instanceof AnimatedImageDrawable) photo.controls(top);
                        photo.motion(root.hasWindowFocus());
                    });
                } catch(Exception invalid) { MediaView.main.post(failure); }
            });
        }
    }
    private static final class Zoom extends ImageView {
        private final Matrix matrix=new Matrix();
        private final ScaleGestureDetector pinch;
        private final GestureDetector gestures;
        private float minimum=1,scale=1,x,y;
        Zoom(Context c) {
            super(c); setScaleType(ScaleType.MATRIX); setContentDescription(Language.text(R.string.photo_image));
            pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    zoom(scale*d.getScaleFactor(),d.getFocusX(),d.getFocusY()); return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
            gestures=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if(scale>minimum*1.05f) fit(); else zoom(3*minimum,e.getX(),e.getY()); return true;
                }
                @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy) {
                    if(!pinch.isInProgress()) { x-=dx; y-=dy; apply(); } return true;
                }
            });
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) { super.onSizeChanged(w,h,oldW,oldH); fit(); }
        @Override public boolean onTouchEvent(MotionEvent e) { pinch.onTouchEvent(e); gestures.onTouchEvent(e); return true; }
        private boolean playAnimation=Ui.motion();
        private IconView toggle;
        void controls(LinearLayout top) {
            toggle=new IconView(getContext(),IconView.PLAY,null,v -> {
                playAnimation=!((AnimatedImageDrawable)getDrawable()).isRunning(); motion(hasWindowFocus());
            });
            toggle.color(0xffffffff); top.addView(toggle,top.getChildCount()-1,Ui.size(getContext(),48,48));
        }
        void motion(boolean focused) {
            if(!(getDrawable() instanceof AnimatedImageDrawable)) return;
            AnimatedImageDrawable gif=(AnimatedImageDrawable)getDrawable();
            boolean start=focused && playAnimation;
            if(start) gif.start(); else gif.stop();
            if(toggle!=null) {
                toggle.icon(start?IconView.PAUSE:IconView.PLAY);
                toggle.setContentDescription(Language.text(start?R.string.voice_pause:R.string.media_motion));
            }
        }
        void fit() {
            Drawable d=getDrawable(); if(d==null || getWidth()==0 || getHeight()==0) return;
            minimum=scale=Math.min(getWidth()/(float)d.getIntrinsicWidth(),getHeight()/(float)d.getIntrinsicHeight()); x=y=0; apply();
        }
        void zoom(float next,float fx,float fy) {
            if(getDrawable()==null) return;
            next=Math.max(minimum,Math.min(minimum*8,next)); x=fx+(x-fx)*next/scale; y=fy+(y-fy)*next/scale; scale=next; apply();
        }
        private float limit(float current,float space) { return space>=0?space/2:Math.min(0,Math.max(space,current)); }
        private void apply() {
            Drawable d=getDrawable(); if(d==null) return;
            x=limit(x,getWidth()-d.getIntrinsicWidth()*scale); y=limit(y,getHeight()-d.getIntrinsicHeight()*scale);
            matrix.setScale(scale,scale); matrix.postTranslate(x,y); setImageMatrix(matrix);
        }
    }
}
