package com.mesystem.shell;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.URLSpan;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Inline Markdown presentation shared by prose, headings and table cells. */
final class MarkdownInline {
    private static final Pattern INLINE=Pattern.compile("\\*\\*(.+?)\\*\\*|__([^_]+)__|`([^`\\n]+)`|~~(.+?)~~|\\[([^]\\n]+)]\\((https?://[^)\\s]+)\\)|(?<!\\*)\\*([^*\\n]+)\\*");

    static CharSequence render(String source,boolean streaming) {
        if(streaming) {
            int code=0,bold=0;
            for(int i=0;i<source.length();i++) {
                if(source.charAt(i)=='`') { code++; continue; }
                if(code%2!=0) continue;
                if(i+1<source.length() && source.charAt(i)=='*' && source.charAt(i+1)=='*') { bold++; i++; }
            }
            if(code%2!=0) source+='`';
            if(bold%2!=0) source+="**";
        }
        SpannableStringBuilder result=new SpannableStringBuilder(); Matcher m=INLINE.matcher(source); int from=0;
        while(m.find()) {
            result.append(source,from,m.start()); int start=result.length();
            String value=m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(3)!=null?m.group(3):m.group(4)!=null?m.group(4):m.group(5)!=null?m.group(5):m.group(7);
            result.append(value); int end=result.length();
            if(m.group(1)!=null || m.group(2)!=null) result.setSpan(new StyleSpan(Typeface.BOLD),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            else if(m.group(3)!=null) {
                result.setSpan(new TypefaceSpan("monospace"),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                result.setSpan(new RelativeSizeSpan(.9f),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                result.setSpan(new ForegroundColorSpan(Ui.MINT),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                result.setSpan(new BackgroundColorSpan(Ui.PANEL),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if(m.group(4)!=null) result.setSpan(new StrikethroughSpan(),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            else if(m.group(5)!=null) result.setSpan(new URLSpan(m.group(6)),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            else result.setSpan(new StyleSpan(Typeface.ITALIC),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            from=m.end();
        }
        result.append(source,from,source.length()); return result;
    }
}
