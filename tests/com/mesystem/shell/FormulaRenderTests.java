package com.mesystem.shell;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Separate, disposable test APK: real WebView and bundled SVG, no account or INTERNET permission. */
public final class FormulaRenderTests extends Instrumentation {
    private Activity activity;
    private FormulaView view;
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }
    private String js(String script) throws Exception {
        CountDownLatch done=new CountDownLatch(1); AtomicReference<String> result=new AtomicReference<>();
        runOnMainSync(() -> view.evaluateJavascript(script,value -> { result.set(value); done.countDown(); }));
        if(!done.await(5,TimeUnit.SECONDS)) throw new AssertionError("WebView callback timeout"); return result.get();
    }
    private JSONObject state() throws Exception { return new JSONObject(new JSONTokener(js("JSON.stringify(MeShellMath.state)")).nextValue().toString()); }
    private void render(String source,boolean expectError) throws Exception {
        runOnMainSync(() -> view.display(source)); long until=System.currentTimeMillis()+15000; JSONObject state=null;
        while(System.currentTimeMillis()<until) {
            Thread.sleep(100); try { state=state(); if(state.optBoolean("ready")) break; } catch(org.json.JSONException pending) { }
        }
        if(state==null || !state.optBoolean("ready") || (state.optInt("errors")>0)!=expectError)
            throw new AssertionError("Formula result: "+state+" source: "+source+" page: "+js("JSON.stringify({url:location.href,html:document.documentElement.outerHTML.slice(0,4500),math:typeof MathJax})"));
        if(!expectError && Integer.parseInt(js("document.querySelectorAll('mjx-container svg').length"))<1) throw new AssertionError("No actual SVG output: "+source);
    }
    private int awaitChatHeight() throws Exception {
        int expected=Ui.dp(activity,Math.max(36,state().getInt("height")));
        long deadline=android.os.SystemClock.uptimeMillis()+5000;
        java.util.concurrent.atomic.AtomicInteger actual=new java.util.concurrent.atomic.AtomicInteger();
        do {
            runOnMainSync(() -> actual.set(view.getHeight()));
            if(actual.get()==expected) return expected;
            Thread.sleep(50);
        } while(android.os.SystemClock.uptimeMillis()<deadline);
        throw new AssertionError("Chat formula height: expected "+expected+"px, measured "+actual.get()+"px");
    }
    private void verifyPaperScreen() throws Exception {
        // This is the disposable package's app and DB, never the user's MeShell instance.
        MathModule module=((MeShellApp)getTargetContext().getApplicationContext()).modules().mathematics;
        runOnMainSync(module::demo);
        Activity paper=startActivitySync(new Intent().setClassName(getTargetContext().getPackageName(),MathPaperActivity.class.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            waitForIdleSync(); Thread.sleep(700);
            java.util.concurrent.FutureTask<Void> checks=new java.util.concurrent.FutureTask<>(() -> {
                android.view.View content=paper.findViewById(android.R.id.content);
                int[] origin=new int[2]; content.getLocationOnScreen(origin);
                if(origin[1]!=0) throw new AssertionError("Paper reserves hidden status-bar space: y="+origin[1]);
                android.graphics.drawable.Drawable background=paper.getWindow().getDecorView().getBackground();
                if(!(background instanceof android.graphics.drawable.ColorDrawable) || ((android.graphics.drawable.ColorDrawable)background).getColor()!=android.graphics.Color.WHITE)
                    throw new AssertionError("Paper window inherits a dark background");
                if((paper.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)==0)
                    throw new AssertionError("Paper does not keep the screen awake");
                android.widget.LinearLayout root=(android.widget.LinearLayout)((android.view.ViewGroup)content).getChildAt(0);
                android.view.ViewGroup controls=(android.view.ViewGroup)root.getChildAt(1);
                android.view.View next=controls.getChildAt(5),previous=controls.getChildAt(1);
                if(previous.isEnabled() || !next.isEnabled()) throw new AssertionError("Paper initial navigation state");
                next.performClick();
                if(module.sheet().position!=1 || !previous.isEnabled()) throw new AssertionError("Paper next must advance exactly one task");
                previous.performClick();
                if(module.sheet().position!=0 || previous.isEnabled()) throw new AssertionError("Paper previous must restore first task");
            },null);
            runOnMainSync(checks); checks.get();
        } finally { runOnMainSync(paper::finish); }
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            activity=startActivitySync(new Intent().setClassName(getTargetContext().getPackageName(),"android.app.Activity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> { Language.initialize(activity.getResources()); view=new FormulaView(activity,true); activity.setContentView(view); });
            String[] samples={
                "x_1^2+\\frac{1}{1+\\frac{1}{x}}", "\\sqrt[3]{x^2+1}", "\\left|\\frac{x}{y}\\right|",
                "\\begin{cases}2x+y=7\\\\x-y=2\\end{cases}","\\begin{pmatrix}1&2\\\\3&4\\end{pmatrix}",
                "\\begin{aligned}a&=b+c\\\\&=d\\end{aligned}","\\sum_{k=1}^n k^2", "\\prod_{j=1}^n a_j",
                "\\int_0^1 x^2\\,dx", "\\iint_D f(x,y)\\,dx\\,dy", "\\lim_{x\\to0}\\frac{\\sin x}{x}",
                "\\frac{\\partial^2 f}{\\partial x\\partial y}", "\\vec a\\cdot\\vec b", "\\binom{n}{k}",
                "\\mathbb{R}\\subset\\mathbb{C}", "P(A\\mid B)=\\frac{P(A\\cap B)}{P(B)}", "\\overline{z}+\\hat x",
                "\\cancel{x}+\\underbrace{a+\\cdots+a}_{n}", "\\bra{\\psi}A\\ket{\\phi}", "\\ce{H2O}",
                "\\begin{bmatrix}\\lambda&0\\\\0&\\lambda\\end{bmatrix}", "\\text{Пример: }\\quad x\\geq0"
            };
            for(String sample:samples) render("\\["+sample+"\\]",false);
            render("**Inline** \\(\\frac{3}{4}\\) and $x^2$.",false);
            render("\\[\\notARealMathCommand{x}\\]",true);
            render("\\[x=1\\]",false);
            // Model-provided HTML must remain inert text, even in math-enabled prose.
            render("<img src=x onerror=alert(1)> \\(x=1\\)",false);
            if(!js("document.querySelector('#task img')===null").equals("true")) throw new AssertionError("Raw HTML executed");
            render("`\\(literal\\)` and \\(x=1\\)",false);
            if(!js("document.querySelectorAll('mjx-container svg').length").equals("1")) throw new AssertionError("Inline code was typeset");
            runOnMainSync(() -> view.textSize(60));
            render("**A long condition** "+new String(new char[2000]).replace('\0','x')+" \\(x=1\\)",false);
            if(!js("parseFloat(getComputedStyle(document.getElementById('task')).fontSize)").equals("60")) throw new AssertionError("Manual text size was silently shrunk");
            runOnMainSync(() -> { view=new FormulaView(activity,false); android.widget.LinearLayout column=Ui.column(activity); column.addView(view); activity.setContentView(column); });
            String chat="**Chat** \\(\\frac{1}{2}\\)";
            render(chat,false);
            // HTML reports CSS pixels; the native layout uses physical pixels. Verify growth and shrink.
            int compact=awaitChatHeight();
            render("\\[x=1\\]\n\n\\[x=2\\]",false);
            if(awaitChatHeight()<=compact) throw new AssertionError("Chat formula did not grow");
            render(chat,false);
            if(awaitChatHeight()!=compact) throw new AssertionError("Chat formula did not shrink back");
            verifyPaperScreen();
            WorkspaceChecks.emptyArchive(this,activity);
            WorkspaceChecks.standardModules(this,activity);
            WorkspaceChecks.workspace(this,activity);
            result.putString("stream","FORMULA_RENDER_TESTS_OK "+(samples.length+13)+"; offline SVG, visible errors, recovery, HTML/code inert, large text, chat height, paper fullscreen, navigation, standard modules; Orbit, settings, notifications and tool inspector\n");

            runOnMainSync(() -> activity.finish()); finish(Activity.RESULT_OK,result);
        } catch(Throwable error) {
            result.putString("stream",android.util.Log.getStackTraceString(error));
            if(activity!=null) runOnMainSync(() -> activity.finish()); finish(Activity.RESULT_CANCELED,result);
        }
    }
}
