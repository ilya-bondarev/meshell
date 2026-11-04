package com.mesystem.shell;

import android.text.Html;
import android.text.SpannedString;
import java.util.ArrayList;
import java.util.List;

/** Protects TeX delimiters from Markdown escaping; never interprets mathematics. */
final class FormulaMarkup {
    private static final class Part {
        final int start,end;
        Part(int start,int end) { this.start=start; this.end=end; }
    }
    private static boolean escaped(String text,int at) {
        int slashes=0; while(at>0 && text.charAt(--at)=='\\') slashes++; return slashes%2==1;
    }
    private static List<Part> parts(String text) {
        List<Part> result=new ArrayList<>();
        for(int i=0;i<text.length();i++) {
            if(text.charAt(i)=='`' && !escaped(text,i)) {
                int end=i; while(end<text.length() && text.charAt(end)=='`') end++;
                String run=text.substring(i,end); int close=text.indexOf(run,end);
                if(close<0) break; i=close+run.length()-1; continue;
            }
            String open=null,close=null;
            if(!escaped(text,i)) {
                if(text.startsWith("\\[",i)) { open="\\["; close="\\]"; }
                else if(text.startsWith("\\(",i)) { open="\\("; close="\\)"; }
                else if(text.startsWith("$$",i)) { open="$$"; close="$$"; }
                else if(text.charAt(i)=='$') { open="$"; close="$"; }
            }
            if(open==null) continue;
            int end=text.indexOf(close,i+open.length());
            while(end>=0 && escaped(text,end)) end=text.indexOf(close,end+close.length());
            if(end<0 || end==i+open.length()) continue;
            result.add(new Part(i,end+close.length())); i=end+close.length()-1;
        } return result;
    }
    static boolean hasMath(String text) { return !parts(text).isEmpty(); }
    static String html(String source) {
        List<Part> parts=parts(source); StringBuilder protectedText=new StringBuilder(); int start=0;
        // A prefix absent from the source prevents a user's text colliding with a placeholder.
        String marker="MESHELLFORMULA"; while(source.contains(marker)) marker+="X";
        for(int i=0;i<parts.size();i++) {
            Part p=parts.get(i); protectedText.append(source,start,p.start).append(marker).append(i).append("END"); start=p.end;
        }
        protectedText.append(source,start,source.length());
        CharSequence markdown=MarkdownInline.render(protectedText.toString(),false);
        String html=Html.toHtml(new SpannedString(markdown),Html.TO_HTML_PARAGRAPH_LINES_CONSECUTIVE);
        html=html.replace("<tt>","<code>").replace("</tt>","</code>");
        for(int i=0;i<parts.size();i++) {
            Part p=parts.get(i); html=html.replace(marker+i+"END",Html.escapeHtml(source.substring(p.start,p.end)));
        } return html;
    }
}
