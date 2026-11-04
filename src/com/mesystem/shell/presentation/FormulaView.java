package com.mesystem.shell;

import android.content.Context;
import android.graphics.Color;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** One offline, non-bridged MathJax surface shared by paper mode and assistant prose. */
final class FormulaView extends WebView {
    private final boolean paper;
    private boolean loaded,disposed,autoFit=true;
    private String source="";
    private int size;
    private int generation;
    FormulaView(Context context,boolean paper) {
        super(context); this.paper=paper; size=paper?52:18;
        setBackgroundColor(paper?Color.WHITE:Color.TRANSPARENT);
        WebSettings settings=getSettings(); settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false); settings.setAllowContentAccess(false); settings.setBlockNetworkLoads(true);
        settings.setDomStorageEnabled(false); settings.setSaveFormData(false); settings.setSupportZoom(paper);
        settings.setBuiltInZoomControls(paper); settings.setDisplayZoomControls(false);
        if(android.os.Build.VERSION.SDK_INT>=29) settings.setForceDark(WebSettings.FORCE_DARK_OFF);
        setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request) {
                String scheme=request.getUrl().getScheme();
                if(request.hasGesture() && request.isForMainFrame() && ("https".equals(scheme) || "http".equals(scheme))) {
                    try { context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,request.getUrl()).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); }
                    catch(android.content.ActivityNotFoundException error) { android.widget.Toast.makeText(context,request.getUrl().toString(),android.widget.Toast.LENGTH_LONG).show(); }
                }
                return true;
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request) {
                // loadDataWithBaseURL supplies the main document itself; only subresources are intercepted.
                if(request.isForMainFrame()) return null;
                try {
                    if(request.getUrl().toString().equals("https://meshell.invalid/math/tex-svg-full.js"))
                        return new WebResourceResponse("application/javascript","UTF-8",context.getAssets().open("mathjax/tex-svg-full.js"));
                } catch(java.io.IOException error) { android.util.Log.e("MeShellMath","Missing bundled MathJax",error); }
                return new WebResourceResponse("text/plain","UTF-8",403,"Offline renderer",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageFinished(WebView view,String url) { if(!disposed) { loaded=true; render(); } }
        });
        try(java.io.InputStream input=context.getResources().openRawResource(R.raw.formula_page);
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()) {
            byte[] buffer=new byte[8192]; int n; while((n=input.read(buffer))!=-1) bytes.write(buffer,0,n);
            loadDataWithBaseURL("https://meshell.invalid/math/",new String(bytes.toByteArray(),StandardCharsets.UTF_8),"text/html","UTF-8",null);
        } catch(java.io.IOException error) { throw new IllegalStateException("Cannot load formula renderer",error); }
        if(!paper) setLayoutParams(new android.widget.LinearLayout.LayoutParams(-1,Ui.dp(context,70)));
    }
    void display(String text) { source=text; render(); }
    void textSize(int value) { autoFit=false; size=Math.max(24,Math.min(80,value)); render(); }
    int textSize() { return size; }
    private void render() {
        if(!loaded || disposed) return;
        int ticket=++generation;
        String ink=paper?"#000000":String.format(java.util.Locale.ROOT,"#%06x",Ui.INK&0xffffff);
        String bg=paper?"#ffffff":"transparent";
        evaluateJavascript("MeShellMath.render("+JSONObject.quote(FormulaMarkup.html(source))+","+paper+","+size+","+JSONObject.quote(ink)+","+JSONObject.quote(bg)+","+JSONObject.quote(Language.text(R.string.math_formula_error))+","+autoFit+");",null);
        if(!paper) postDelayed(() -> measureContent(ticket,0),100);
    }
    private void measureContent(int ticket,int attempt) {
        if(disposed || ticket!=generation) return;
        evaluateJavascript("JSON.stringify(MeShellMath.state)",value -> {
            if(disposed || ticket!=generation) return;
            try {
                String decoded=new org.json.JSONTokener(value).nextValue().toString(); JSONObject state=new JSONObject(decoded);
                if(state.optBoolean("ready")) {
                    int height=Ui.dp(getContext(),Math.max(36,state.getInt("height")));
                    if(getLayoutParams()!=null && getLayoutParams().height!=height) { getLayoutParams().height=height; requestLayout(); }
                } else if(attempt<60) postDelayed(() -> measureContent(ticket,attempt+1),100);
            } catch(Exception error) { android.util.Log.e("MeShellMath","Formula measurement failed",error); }
        });
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        super.onSizeChanged(w,h,oldw,oldh); if(w!=oldw && loaded) post(this::render);
    }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); disposed=true; generation++; stopLoading(); destroy(); }
}
