package com.mesystem.shell;

import android.graphics.Typeface;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.URLSpan;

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
    static int run() {
        checks=0;
        Spanned text=render("A **bold** __strong__ `x=1` ~~old~~ *soft*",false,"A bold strong x=1 old soft");
        StyleSpan[] styles=text.getSpans(0,text.length(),StyleSpan.class);
        check(styles.length==3 && styles[0].getStyle()==Typeface.BOLD && styles[1].getStyle()==Typeface.BOLD && styles[2].getStyle()==Typeface.ITALIC,"existing emphasis styles");
        check(text.getSpanStart(styles[0])==2 && text.getSpanEnd(styles[0])==6 && text.getSpanStart(styles[1])==7 && text.getSpanEnd(styles[1])==13 && text.getSpanStart(styles[2])==22 && text.getSpanEnd(styles[2])==26,"existing emphasis ranges");
        check(span(text,TypefaceSpan.class,14,17).getFamily().equals("monospace"),"inline code font");
        check(span(text,RelativeSizeSpan.class,14,17).getSizeChange()==.9f,"inline code size");
        check(span(text,ForegroundColorSpan.class,14,17).getForegroundColor()==Ui.MINT,"inline code foreground");
        check(span(text,BackgroundColorSpan.class,14,17).getBackgroundColor()==Ui.PANEL,"inline code background");
        span(text,StrikethroughSpan.class,18,21);
        text=render("See [MeShell](https://example.org/repo).",false,"See MeShell.");
        check(span(text,URLSpan.class,4,11).getURL().equals("https://example.org/repo"),"link destination retained");
        text=render("`[literal](https://example.org)`",false,"[literal](https://example.org)");
        check(text.getSpans(0,text.length(),URLSpan.class).length==0,"inline code stays literal");
        render("**unfinished",false,"**unfinished");
        span(render("**unfinished",true,"unfinished"),StyleSpan.class,0,10);
        span(render("`unfinished",true,"unfinished"),TypefaceSpan.class,0,10);
        // Characterize the screenshot regression before changing the parser.
        text=render("**[meshell](https://github.com/ilya-bondarev/meshell)**",false,"[meshell](https://github.com/ilya-bondarev/meshell)");
        check(text.getSpans(0,text.length(),URLSpan.class).length==0,"legacy nested link rendering captured");
        System.out.println("MARKDOWN_TESTS_OK "+checks); return checks;
    }
}
