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
    private static final Pattern WEB_URL=Pattern.compile("(?i:https?://)[^\\s<>`]+");
    private static final Pattern LOCAL=Pattern.compile("(?:sandbox:/|file:///|meshell://attachment/|/sdcard/MeShell/|/storage/emulated/0/MeShell/|/data/user/[0-9]+/me\\.sh\\.term/home/projects/)[^\\s<>`]+" );
    private static final Pattern TARGET=Pattern.compile("(?:"+WEB_URL.pattern()+"|"+LOCAL.pattern()+")");
    private static final Pattern INLINE=Pattern.compile("\\*\\*(.+?)\\*\\*|__([^_]+)__|(?<!`)(`+)(?!`)([^\\n]+?)(?<!`)\\3(?!`)|~~(.+?)~~|\\[([^]\\n]+)]\\(|(?<!\\*)\\*([^*\\n]+)\\*|<("+TARGET.pattern()+")>|(?<![\\w@/])("+TARGET.pattern()+")|\\\\([\\\\`*{}_\\[\\]()~])");
    private static final int MAX_NESTING=16;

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
        return render(source,streaming,true,0);
    }
    private static CharSequence render(String source,boolean streaming,boolean links,int depth) {
        if(depth>=MAX_NESTING) return source; // Model output must not cause unbounded recursion.
        SpannableStringBuilder result=new SpannableStringBuilder(); Matcher m=INLINE.matcher(source); int from=0;
        while(m.find(from)) {
            result.append(source,from,m.start()); int start=result.length(),next=m.end();
            if(m.group(4)!=null) {
                result.append(m.group(4)); int end=result.length();
                result.setSpan(new TypefaceSpan("monospace"),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                result.setSpan(new RelativeSizeSpan(.9f),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                result.setSpan(new ForegroundColorSpan(Ui.ACCENT),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                result.setSpan(new BackgroundColorSpan(Ui.PANEL),start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if(m.group(6)!=null) {
                int end=linkEnd(source,next);
                String url=source.substring(next,end<0?source.length():end);
                if(url.indexOf(' ')>=0) url=url.replace(" ","%20");
                if(links && TARGET.matcher(url).matches()) {
                    // A partial destination is display-only until its closing parenthesis arrives.
                    if(end>=0 || streaming) result.append(render(m.group(6),false,false,depth+1));
                    else result.append(source,m.start(),source.length());
                    if(end>=0) link(result,start,url);
                    next=end<0?source.length():end+1;
                } else if(end>=0) { next=end+1; result.append(source,m.start(),next); }
                else result.append(m.group());
            } else if(m.group(8)!=null || m.group(9)!=null) {
                String url=m.group(8)!=null?m.group(8):m.group(9);
                int end=m.group(8)!=null?url.length():bareEnd(url);
                if(links && TARGET.matcher(url.substring(0,end)).matches()) {
                    result.append(url,0,end); link(result,start,url.substring(0,end));
                    result.append(url,end,url.length());
                } else result.append(m.group());
            } else if(m.group(10)!=null) result.append(m.group(10));
            else {
                String value=m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(5)!=null?m.group(5):m.group(7);
                result.append(render(value,streaming && next==source.length(),links,depth+1));
                if(result.length()>start) {
                    Object style=m.group(5)!=null?new StrikethroughSpan():new StyleSpan(m.group(7)!=null?Typeface.ITALIC:Typeface.BOLD);
                    result.setSpan(style,start,result.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            from=next;
        }
        result.append(source,from,source.length()); return result;
    }
    private static void link(SpannableStringBuilder result,int start,String url) {
        if(result.length()>start) result.setSpan(LOCAL.matcher(url).matches()?new FileLinkSpan(url):new URLSpan(url),start,result.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    interface Image { void add(int start,int end,String title,String url); }
    // Emit complete inline image destinations only; keep literal and escaped code on the normal span path.
    static void images(String source,Image out) {
        if(source.indexOf("![")<0) return;
        int code=0;
        for(int i=0;i+1<source.length();i++) {
            char ch=source.charAt(i);
            if(ch=='\\' && code==0) { i++; continue; }
            if(ch=='`') {
                int end=i+1; while(end<source.length() && source.charAt(end)=='`') end++;
                if(code==0) code=end-i; else if(code==end-i) code=0;
                i=end-1; continue;
            }
            if(code!=0 || ch!='!' || source.charAt(i+1)!='[') continue;
            int label=i+2;
            while(label<source.length() && source.charAt(label)!=']' && source.charAt(label)!='[' && source.charAt(label)!='\n') label++;
            if(!source.startsWith("](",label)) continue;
            int start=label+2,end=linkEnd(source,start);
            if(end<0) continue;
            String url=source.substring(start,end);
            if(MediaFetch.host(url)!=null) out.add(i,end+1,source.substring(i+2,label),url);
            i=end;
        }
    }
    private static int linkEnd(String source,int start) {
        int nesting=0;
        boolean local=LOCAL.matcher(source).region(start,source.length()).lookingAt();
        for(int i=start;i<source.length();i++) {
            char ch=source.charAt(i);
            if(ch==' ' && local) continue;
            if(Character.isWhitespace(ch) || ch=='<' || ch=='>') return -1;
            if(ch=='(') nesting++;
            else if(ch==')') { if(nesting==0) return i; nesting--; }
        }
        return -1;
    }
    private static int bareEnd(String url) {
        int round=0,square=0,curly=0;
        for(int i=0;i<url.length();i++) {
            switch(url.charAt(i)) {
                case '(': round++; break; case ')': round--; break;
                case '[': square++; break; case ']': square--; break;
                case '{': curly++; break; case '}': curly--; break;
            }
        }
        int end=url.length();
        while(end>0) {
            char ch=url.charAt(end-1);
            if(".,!?;:\"'".indexOf(ch)>=0) end--;
            else if(ch==')' && round<0) { end--; round++; }
            else if(ch==']' && square<0) { end--; square++; }
            else if(ch=='}' && curly<0) { end--; curly++; }
            else break;
        }
        return end;
    }
}
