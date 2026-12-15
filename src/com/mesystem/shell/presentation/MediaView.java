package com.mesystem.shell;

import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.concurrent.*;
import org.json.JSONObject;

/** One surface for local results, selected photos and explicitly requested Markdown previews. */
final class MediaView extends LinearLayout {
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final Handler main=new Handler(Looper.getMainLooper());
    private static final ExecutorService downloads=Executors.newFixedThreadPool(2);
    private OpenAiClient.Cancel pending;
    private String url,title;
    private File temporary;
    MediaView(Context c) {
        super(c); setOrientation(VERTICAL); setBackground(Ui.shape(c,Ui.PANEL2,17,Ui.wash(Ui.BORDER,140))); setClipToOutline(true);
    }
    static void add(LinearLayout parent,JSONObject item,VoiceClip.Playback playback,boolean user) {
        Context c=parent.getContext(); MediaView view=new MediaView(c);
        try { view.render(Attachments.file(item),item,item.getString("name"),playback,user); }
        catch(Exception failed) { view.addView(Ui.text(c,Language.text(R.string.attachment_unavailable),13,Ui.MUTED)); }
        LinearLayout.LayoutParams params=Ui.size(c,-1,-2); params.topMargin=Ui.dp(c,8); parent.addView(view,params);
    }
    static IconView save(Context c,File file,JSONObject item) {
        IconView save=new IconView(c,IconView.DOWNLOAD,Language.text(R.string.save_file),v -> {
            v.setEnabled(false); Context app=c.getApplicationContext();
            io.execute(() -> {
                boolean ok=false;
                try {
                    DownloadFiles.save(app,file,item.getString("name"),item.getString("mime"),new OpenAiClient.Cancel()); ok=true;
                } catch(Exception ignored) { }
                int result=ok?R.string.media_saved:R.string.media_save_error;
                main.post(() -> { v.setEnabled(true); AgentDialogs.toast(app,Language.text(result)); });
            });
        }); save.color(Ui.ACCENT); return save;
    }
    private void render(File file,JSONObject item,String name,VoiceClip.Playback playback,boolean user) {
        removeAllViews(); Context c=getContext();
        String kind=item.optString("kind"); boolean image="image".equals(kind),film="video".equals(kind);
        View.OnClickListener show=v -> MediaViewer.show(c,file,item);
        boolean gif="image/gif".equals(item.optString("mime"));
        if(image || film) {
            FrameLayout stage=new FrameLayout(c); stage.setOnClickListener(show);
            stage.setContentDescription(name+" · "+Language.text(film?R.string.media_film:gif?R.string.media_motion:R.string.media_zoom));
            Thumbnail preview=new Thumbnail(c,file,film,user,item.optInt("width"),item.optInt("height"));
            stage.addView(preview,new FrameLayout.LayoutParams(-1,-2));
            if(film) {
                IconView button=new IconView(c,IconView.PLAY,null,null); button.color(Color.WHITE);
                button.setBackground(Ui.shape(c,0xa0101013,26,0));
                int size=Ui.dp(c,52); stage.addView(button,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
            }
            if(gif || film) {
                String badge=gif?"GIF":android.text.format.DateUtils.formatElapsedTime((item.optLong("ms")+999)/1000);
                TextView stamp=Ui.bold(c,badge,12,Color.WHITE); Ui.pad(stamp,8,4,8,4);
                stamp.setBackground(Ui.shape(c,0xa0101013,10,0));
                FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
                pos.bottomMargin=Ui.dp(c,9); pos.setMarginEnd(pos.bottomMargin); stage.addView(stamp,pos);
            }
            addView(stage,Ui.size(c,-1,-2));
        } else if(playback!=null) addView(new VoiceClip(c,playback,item,null),Ui.size(c,-1,48));
        LinearLayout row=Ui.row(c); Ui.pad(row,12,0,2,0);
        String label=name;
        if(film || gif) label=Language.text(film?R.string.media_film:R.string.media_motion);
        else if(!user && name.equals(item.optString("name"))) {
            label=name.substring(name.lastIndexOf('.')+1).toUpperCase(java.util.Locale.ROOT);
            if(image) label+="  ·  "+item.optInt("width")+" × "+item.optInt("height");
            label+="  ·  "+android.text.format.Formatter.formatShortFileSize(c,item.optLong("bytes"));
        }
        TextView caption=Ui.bold(c,label,13,film || gif?Ui.ACCENT:Ui.MUTED);
        caption.setSingleLine(true); caption.setEllipsize(TextUtils.TruncateAt.MIDDLE); caption.setMinimumHeight(Ui.dp(c,48));
        caption.setGravity(Gravity.CENTER_VERTICAL);
        IconView.decorate(caption,film || gif?IconView.PLAY:image?IconView.IMAGE:IconView.MIC,0,16,Ui.ACCENT);
        if(film || image) caption.setOnClickListener(show);
        row.addView(caption,new LayoutParams(0,-2,1));
        if(!user) row.addView(save(c,file,item),Ui.size(c,48,48));
        addView(row);
    }
    void markdown(String label,String address) {
        if(address.equals(url) && label.equals(title)) return;
        clear(); url=address; title=label; prompt(false);
    }
    private void prompt(boolean failed) {
        removeAllViews(); Context c=getContext(); String host=MediaFetch.host(url);
        if(host==null) return;
        LinearLayout row=Ui.row(c); Ui.pad(row,14,12,14,12);
        IconView icon=new IconView(c,IconView.IMAGE,null,null); icon.color(Ui.ACCENT); icon.glyphSize(24);
        row.addView(icon,Ui.size(c,32,40)); LinearLayout labels=Ui.column(c); Ui.pad(labels,10,0,0,0);
        TextView name=Ui.bold(c,title.isEmpty()?Language.text(R.string.photo_image):title,14,Ui.INK);
        name.setMaxLines(2); name.setEllipsize(TextUtils.TruncateAt.END); labels.addView(name); Ui.gap(labels,4);
        TextView status=Ui.text(c,c.getString(failed?R.string.media_fetch_error:R.string.media_fetch,host),12,failed?Ui.DANGER:Ui.ACCENT);
        labels.addView(status); row.addView(labels,new LayoutParams(0,-2,1));
        IconView original=new IconView(c,IconView.UP,Language.text(R.string.media_external),v -> {
            try { c.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url))); }
            catch(RuntimeException unavailable) { AgentDialogs.toast(c,Language.text(R.string.attachment_unavailable)); }
        }); original.setRotation(45); original.color(Ui.MUTED); row.addView(original,Ui.size(c,44,44));
        Ui.pressable(row,Ui.PANEL2,17,0); row.setOnClickListener(v -> {
            if(pending!=null) return;
            status.setText(Language.text(R.string.loading)); String address=url; Context app=c.getApplicationContext();
            OpenAiClient.Cancel request=new OpenAiClient.Cancel(); pending=request;
            downloads.execute(() -> {
                JSONObject meta=new JSONObject();
                try {
                    File file=MediaFetch.load(app,address,meta,request);
                    main.post(() -> {
                        if(request!=pending) { file.delete(); return; }
                        temporary=file; pending=null; render(file,meta,title.isEmpty()?meta.optString("name"):title,null,false);
                    });
                } catch(Exception e) { main.post(() -> { if(request==pending) { pending=null; prompt(true); } }); }
            });
        }); addView(row);
    }
    private void clear() {
        if(pending!=null) { pending.stop(); pending=null; }
        if(temporary!=null) { final File file=temporary; temporary=null; io.execute(file::delete); }
    }
    @Override protected void onDetachedFromWindow() {
        if(url!=null && (pending!=null || temporary!=null)) { clear(); prompt(false); }
        super.onDetachedFromWindow();
    }
    /** A hardware display list can be reused on scroll without another onDraw. Watch the viewport
     * instead. No frames are scheduled while idle and obsolete decodes never replace a new one. */
    private static final class Thumbnail extends ImageView implements ViewTreeObserver.OnScrollChangedListener,
            ViewTreeObserver.OnGlobalLayoutListener {
        private final File file;
        private final Rect bounds=new Rect();
        private final boolean film,user;
        private final int width,height;
        private boolean visible,failed;
        private int ticket;
        private Future<?> pending;
        Thumbnail(Context c,File file,boolean film,boolean user,int w,int h) {
            super(c); this.file=file; this.film=film; this.user=user; width=w; height=h;
            setBackgroundColor(Ui.PANEL); setScaleType(ScaleType.FIT_CENTER);
        }
        @Override protected void onMeasure(int w,int h) {
            int available=MeasureSpec.getSize(w);
            int scaled=width>0 && height>0?Math.round(available*(height/(float)width)):Ui.dp(getContext(),212);
            int target=user?Ui.dp(getContext(),160):Math.max(Ui.dp(getContext(),120),Math.min(Ui.dp(getContext(),340),scaled));
            setMeasuredDimension(available,resolveSize(target,h));
        }
        @Override public void onVisibilityAggregated(boolean show) {
            super.onVisibilityAggregated(show); observe(show && isAttachedToWindow());
        }
        @Override protected void onDetachedFromWindow() { observe(false); super.onDetachedFromWindow(); }
        private void observe(boolean on) {
            if(on==visible) return;
            visible=on; ViewTreeObserver tree=getViewTreeObserver();
            if(on) { tree.addOnScrollChangedListener(this); tree.addOnGlobalLayoutListener(this); refresh(); }
            else { tree.removeOnScrollChangedListener(this); tree.removeOnGlobalLayoutListener(this); release(); }
        }
        @Override public void onScrollChanged() { refresh(); }
        @Override public void onGlobalLayout() { refresh(); }
        private void refresh() {
            if(!visible || failed) return;
            if(getWidth()==0 || !getLocalVisibleRect(bounds)) { release(); return; }
            if(getDrawable()!=null || pending!=null) return;
            final int key=++ticket,edge=Math.min(960,Math.max(256,getWidth()));
            pending=io.submit(() -> {
                Bitmap image=null;
                try { image=MediaViewer.preview(file,film,edge); } catch(Exception ignored) { }
                Bitmap frame=image;
                main.post(() -> {
                    if(key!=ticket) return;
                    pending=null;
                    if(!visible || !getLocalVisibleRect(bounds)) return;
                    if(frame==null) { failed=true; setImageDrawable(new android.graphics.drawable.ColorDrawable(Ui.PANEL3)); return; }
                    setImageBitmap(frame);
                    if(Ui.motion()) { setAlpha(.35f); animate().alpha(1).setDuration(160).start(); }
                });
            });
        }
        private void release() {
            if(pending!=null) { ticket++; pending.cancel(false); pending=null; }
            if(getDrawable()!=null && !failed) { animate().cancel(); setAlpha(1f); setImageDrawable(null); }
        }
    }
}
