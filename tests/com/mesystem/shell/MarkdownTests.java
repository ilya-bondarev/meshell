package com.mesystem.shell;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.URLSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

final class MarkdownTests {
    private static int checks;
    private static void check(boolean ok,String label) { if(!ok) throw new AssertionError(label); checks++; }
    private static Spanned render(String source,boolean streaming,String expected) {
        Spanned result=(Spanned)MarkdownInline.render(source,streaming);
        check(result.toString().equals(expected),"Markdown text: "+source+" -> "+result);
        return result;
    }
    private static <T> T span(Spanned text,Class<T> type,int start,int end) {
        T[] spans=text.getSpans(0,text.length(),type);
        check(spans.length==1 && text.getSpanStart(spans[0])==start && text.getSpanEnd(spans[0])==end,"Markdown span: "+type.getSimpleName());
        return spans[0];
    }
    private static void url(Spanned text,String expected,int start,int end) {
        check(span(text,URLSpan.class,start,end).getURL().equals(expected),"Markdown destination: "+expected);
    }
    private static void noLinks(Spanned text) { check(text.getSpans(0,text.length(),URLSpan.class).length==0,"no clickable destination: "+text); }
    static int run(Context c) throws Exception {
        checks=0;
        Spanned text=render("A **bold** __strong__ `x=1` ~~old~~ *soft*",false,"A bold strong x=1 old soft");
        StyleSpan[] styles=text.getSpans(0,text.length(),StyleSpan.class);
        check(styles.length==3 && styles[0].getStyle()==Typeface.BOLD && styles[1].getStyle()==Typeface.BOLD && styles[2].getStyle()==Typeface.ITALIC,"existing emphasis styles");
        check(text.getSpanStart(styles[0])==2 && text.getSpanEnd(styles[0])==6 && text.getSpanStart(styles[1])==7 && text.getSpanEnd(styles[1])==13 && text.getSpanStart(styles[2])==22 && text.getSpanEnd(styles[2])==26,"existing emphasis ranges");
        check(span(text,TypefaceSpan.class,14,17).getFamily().equals("monospace"),"inline code font");
        check(span(text,RelativeSizeSpan.class,14,17).getSizeChange()==.9f,"inline code size");
        check(span(text,ForegroundColorSpan.class,14,17).getForegroundColor()==Ui.ACCENT,"inline code foreground");
        check(span(text,BackgroundColorSpan.class,14,17).getBackgroundColor()==Ui.PANEL,"inline code background");
        span(text,StrikethroughSpan.class,18,21);
        text=render("See [MeShell](https://example.org/repo).",false,"See MeShell.");
        url(text,"https://example.org/repo",4,11);
        text=render("`[literal](https://example.org)`",false,"[literal](https://example.org)");
        noLinks(text);
        render("**unfinished",false,"**unfinished");
        span(render("**unfinished",true,"unfinished"),StyleSpan.class,0,10);
        span(render("`unfinished",true,"unfinished"),TypefaceSpan.class,0,10);

        String repo="https://github.com/ilya-bondarev/meshell";
        text=render("**[meshell]("+repo+")**",false,"meshell");
        url(text,repo,0,7); check(span(text,StyleSpan.class,0,7).getStyle()==Typeface.BOLD,"bold outer link");
        text=render("[**meshell**]("+repo+")",false,"meshell");
        url(text,repo,0,7); check(span(text,StyleSpan.class,0,7).getStyle()==Typeface.BOLD,"bold link label");
        text=render("__[*Репозиторий 🙂*]("+repo+")__",false,"Репозиторий 🙂");
        url(text,repo,0,text.length());
        styles=text.getSpans(0,text.length(),StyleSpan.class);
        check(styles.length==2 && styles[0].getStyle()==Typeface.ITALIC && styles[1].getStyle()==Typeface.BOLD,"nested italic and bold link");
        text=render("~~[old](https://example.org)~~",false,"old");
        url(text,"https://example.org",0,3); span(text,StrikethroughSpan.class,0,3);
        text=render("[API](https://example.org/a_(b(c))?x=1#part).",false,"API.");
        url(text,"https://example.org/a_(b(c))?x=1#part",0,3);
        text=render("[a](https://a.example)[b](https://b.example)",false,"ab");
        URLSpan[] urls=text.getSpans(0,text.length(),URLSpan.class);
        check(urls.length==2 && urls[0].getURL().equals("https://a.example") && urls[1].getURL().equals("https://b.example") && text.getSpanEnd(urls[0])==1 && text.getSpanStart(urls[1])==1,"adjacent links do not consume each other");
        text=render("See (https://example.org/a_(b)).",false,"See (https://example.org/a_(b)).");
        url(text,"https://example.org/a_(b)",5,text.length()-2);
        text=render("HTTPS://example.org/path?x=1&y=2#part, next",false,"HTTPS://example.org/path?x=1&y=2#part, next");
        url(text,"HTTPS://example.org/path?x=1&y=2#part",0,text.toString().indexOf(','));
        text=render("<https://example.org/docs>",false,"https://example.org/docs");
        url(text,"https://example.org/docs",0,text.length());
        text=render("`https://example.org` and ``**[raw](https://example.org)**``",false,"https://example.org and **[raw](https://example.org)**");
        noLinks(text);
        text=render("``literal ` [raw](https://example.org)``",false,"literal ` [raw](https://example.org)");
        noLinks(text); span(text,TypefaceSpan.class,0,text.length());
        text=render("\\[literal\\] \\*stars\\*",false,"[literal] *stars*");
        check(text.getSpans(0,text.length(),StyleSpan.class).length==0,"escaped punctuation stays literal");
        for(String literal:new String[]{"[bad](javascript:alert(1))","[file](file:///sdcard/a)","[relative](/docs)","[repo](https://example.org/repo"}) noLinks(render(literal,false,literal));
        text=render("[repo](https://example.org/re",true,"repo"); noLinks(text);
        text=render("**[repo](https://example.org/re",true,"repo"); noLinks(text); span(text,StyleSpan.class,0,4);
        text=render("[repo](https://example.org/re)",true,"repo"); url(text,"https://example.org/re",0,4);
        views(c);
        System.out.println("MARKDOWN_TESTS_OK "+checks); return checks;
    }
    private static final class LinkContext extends ContextWrapper {
        Intent opened; int launches;
        LinkContext(Context base) { super(base); }
        @Override public void startActivity(Intent intent) { opened=intent; launches++; }
        @Override public void startActivity(Intent intent,android.os.Bundle options) { startActivity(intent); }
    }
    private static void linkedViews(View view,List<TextView> out) {
        if(view instanceof TextView) {
            CharSequence text=((TextView)view).getText();
            if(text instanceof Spanned && ((Spanned)text).getSpans(0,text.length(),URLSpan.class).length>0) out.add((TextView)view);
        }
        if(view instanceof ViewGroup) for(int i=0;i<((ViewGroup)view).getChildCount();i++) linkedViews(((ViewGroup)view).getChildAt(i),out);
    }
    private static void views(Context base) throws Exception {
        // app_process is not a registered app: keep smart-selection config process-local,
        // rather than asking the Settings provider or changing the phone's configuration.
        java.lang.reflect.Field memoized=Class.forName("android.view.textclassifier.TextClassificationConstants").getDeclaredField("sMemoizedValuesInitialized");
        memoized.setAccessible(true); boolean previous=memoized.getBoolean(null); memoized.setBoolean(null,true);
        try { viewContracts(base); } finally { memoized.setBoolean(null,previous); }
    }
    private static void viewContracts(Context base) {
        LinkContext c=new LinkContext(base); LinearLayout parent=new LinearLayout(c); parent.setOrientation(LinearLayout.VERTICAL);
        Runnable terminal=() -> { throw new AssertionError("Markdown link must not open terminal"); };
        MarkdownView.update(parent,"# **[Heading](https://example.org/h)**\n\n**[Body](https://example.org/b)**\n\n| Repo | Docs |\n| --- | --- |\n| [**meshell**](https://example.org/r) | https://example.org/docs |\n\n```txt\n[raw](https://example.org/code)\n```",terminal,false);
        List<TextView> linked=new ArrayList<>(); linkedViews(parent,linked);
        check(linked.size()==4,"heading, prose and both table cells share link rendering; fenced code is literal");
        for(TextView view:linked) {
            check(view.isTextSelectable() && view.getMovementMethod() instanceof LinkMovementMethod && view.getLinkTextColors().getDefaultColor()==Ui.ACCENT,"links support tapping, selection and theme color");
            Spanned text=(Spanned)view.getText(); URLSpan link=text.getSpans(0,text.length(),URLSpan.class)[0];
            view.measure(View.MeasureSpec.makeMeasureSpec(700,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            view.layout(0,0,view.getMeasuredWidth(),view.getMeasuredHeight());
            int offset=text.getSpanStart(link),line=view.getLayout().getLineForOffset(offset);
            float x=view.getTotalPaddingLeft()+view.getLayout().getPrimaryHorizontal(offset)+2;
            float y=view.getTotalPaddingTop()+(view.getLayout().getLineTop(line)+view.getLayout().getLineBottom(line))/2f;
            int before=c.launches;
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}) {
                MotionEvent event=MotionEvent.obtain(0,10,action,x,y,0);
                view.getMovementMethod().onTouchEvent(view,(Spannable)text,event); event.recycle();
            }
            check(c.launches==before+1 && Intent.ACTION_VIEW.equals(c.opened.getAction()) && link.getURL().equals(c.opened.getDataString()),"tap dispatches original URL without a real browser or network");
        }
        MarkdownView.update(parent,"[repo](https://example.org/re",terminal,true);
        TextView body=(TextView)((LinearLayout)parent.getChildAt(0)).getChildAt(0);
        check(body.getText().toString().equals("repo"),"streaming hides partial destination in view"); noLinks((Spanned)body.getText());
        MarkdownView.update(parent,"[repo](https://example.org/re)",terminal,true);
        check(body==((LinearLayout)parent.getChildAt(0)).getChildAt(0),"streaming completion reuses text view");
        url((Spanned)body.getText(),"https://example.org/re",0,4);
        MarkdownView.update(parent,"[repo](https://example.org/re)",terminal,false);
        url((Spanned)body.getText(),"https://example.org/re",0,4);
        MarkdownView.update(parent,"[repo](https://example.org/re",terminal,false);
        check(body.getText().toString().equals("[repo](https://example.org/re"),"final incomplete syntax remains visible"); noLinks((Spanned)body.getText());
    }
}
