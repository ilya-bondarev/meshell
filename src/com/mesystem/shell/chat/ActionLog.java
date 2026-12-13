package com.mesystem.shell;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ActionLog {
    private static final Pattern LEGACY=Pattern.compile("(?s)\\n\\n\\*\\*▶ ([a-z_]+)\\*\\*\\n```json\\n(.*?)\\n```\\n(?:```text\\n(.*?)\\n```\\n)?");
    static String migrate(String text,JSONArray actions) throws Exception {
        Matcher match=LEGACY.matcher(text); StringBuffer clean=new StringBuffer();
        while(match.find()) {
            actions.put(new JSONObject().put("name",match.group(1)).put("arguments",match.group(2))
                .put("output",match.group(3)==null?"":match.group(3)).put("state",match.group(3)==null?"interrupted":"done"));
            match.appendReplacement(clean,"");
        }
        match.appendTail(clean); return clean.toString().trim();
    }
    /** Read saved evidence, never execute it. A missing index returns a bounded recent catalogue. */
    static JSONObject read(String encoded,int index,int start,int count,String part) throws Exception {
        JSONArray actions=new JSONArray(encoded);
        if(index< -1 || start<0 || count<1 || count>ContextBudget.RESULT_PAGE_CHARS || !("output".equals(part) || "arguments".equals(part))) throw new IllegalArgumentException("Invalid tool-result range or part");
        if(index==-1) {
            JSONArray entries=new JSONArray();
            for(int i=Math.max(0,actions.length()-20);i<actions.length();i++) {
                JSONObject action=actions.getJSONObject(i);
                entries.put(new JSONObject().put("action_index",i).put("name",action.optString("name")).put("state",action.optString("state")));
            }
            return new JSONObject().put("total_actions",actions.length()).put("recent_actions",entries);
        }
        if(index>=actions.length()) throw new IllegalArgumentException("Tool action does not exist in this message");
        JSONObject action=actions.getJSONObject(index); String output=action.optString(part);
        int end=pageEnd(output,start,count);
        return new JSONObject().put("action_index",index).put("name",action.optString("name")).put("state",action.optString("state")).put("part",part)
            .put("start_char",start).put("next_char",end).put("total_chars",output.length()).put("output",output.substring(start,end));
    }
    private static int pageEnd(String output,int start,int count) {
        if(start>output.length() || (start<output.length() && Character.isLowSurrogate(output.charAt(start)))) throw new IllegalArgumentException("Invalid character boundary");
        int end=split(output,start,count);
        if(end==start && start<output.length()) throw new IllegalArgumentException("Character count cannot fit the next Unicode character");
        return end;
    }
    // Display can tolerate isolated surrogate halves in damaged saved text. Evidence reads still reject invalid start offsets.
    private static int split(String text,int start,int count) {
        int end=(int)Math.min(text.length(),(long)start+count);
        if(end<text.length() && end>start && Character.isSurrogatePair(text.charAt(end-1),text.charAt(end))) end--;
        return end;
    }
    static boolean failed(JSONObject output) {
        return output.has("error") || output.optBoolean("timed_out") || (output.has("exit_code") && output.optInt("exit_code")!=0);
    }
    // Index only summaries. Do not retain another decoded copy of every result in a long thread.
    enum Status { ACTIVE, DONE, ERROR, STOPPED, UNKNOWN, DAMAGED }
    private static JSONObject object(String encoded) {
        try { return new JSONObject(encoded); } catch(org.json.JSONException ignored) { return null; }
    }
    private static String pretty(String text) {
        JSONObject json=object(text);
        try { if(json!=null) return json.toString(2); } catch(org.json.JSONException ignored) { }
        return text;
    }
    static final class Journal {
        final long message;
        private final String encoded;
        final List<Entry> calls;
        final int issues;
        final TurnTools.Plan plan;
        Journal(long message,String encoded,boolean live) {
            this.message=message; this.encoded=encoded==null?"":encoded;
            List<Entry> entries=new ArrayList<>(); int problems=0;
            JSONArray array;
            try { array=new JSONArray(this.encoded); } catch(org.json.JSONException damaged) { array=new JSONArray().put(JSONObject.NULL); }
            for(int i=0;i<array.length();i++) {
                Entry entry=new Entry(this,i,array.optJSONObject(i),live);
                entries.add(entry); if(entry.issue()) problems++;
            }
            calls=java.util.Collections.unmodifiableList(entries); issues=problems;
            TurnTools.Plan latest=null;
            for(int i=entries.size()-1;i>=0;i--) {
                Entry entry=entries.get(i);
                if(entry.status==Status.DONE && TurnTools.PLAN.equals(entry.name)) try {
                    latest=new TurnTools.Plan(new JSONObject(array.getJSONObject(i).getString("arguments"))); break;
                } catch(Exception ignored) { /* A damaged plan must not hide earlier evidence. */ }
            }
            plan=latest;
        }
    }
    static final class Entry {
        final Journal journal;
        final int index;
        final String name,hint;
        private final String search;
        final long started,elapsed;
        final Status status;
        private Entry(Journal journal,int index,JSONObject record,boolean live) {
            this.journal=journal; this.index=index;
            JSONObject a=record==null?new JSONObject():record;
            name=a.isNull("name")?"":a.optString("name");
            started=a.optLong("started",0); elapsed=a.optLong("elapsed_ms",-1);
            JSONObject args=object(a.optString("arguments"));
            String target="",cwd="";
            if(args!=null) {
                cwd=args.optString("cwd");
                if(args.has("command")) target=args.optString("command");
                else if(args.has("path")) target=args.optString("path");
                else if(args.has("module")) target=args.optString("module")+" · "+args.optString("action");
                else if(args.has("message_id")) target="#"+args.optString("message_id")+(args.has("action_index")?" / "+args.optString("action_index"):"");
                else target=args.optString("query",args.optString("device"));
            }
            search=(name+" "+cwd+" "+target).toLowerCase(Locale.ROOT);
            hint=target.substring(0,split(target,0,240)).replaceAll("\\s+"," ").trim();
            if(name.trim().isEmpty() || a.isNull("state")) { status=Status.DAMAGED; return; }
            switch(a.optString("state")) {
                case "running": status=live?Status.ACTIVE:Status.UNKNOWN; break;
                case "done":
                    // Migrated logs may have plain text instead of a structured envelope.
                    JSONObject result=object(a.optString("output"));
                    if(a.isNull("output") || result==null && (a.has("started") || a.has("elapsed_ms") || a.optString("output").trim().isEmpty())) status=Status.DAMAGED;
                    else status=result!=null && failed(result)?Status.ERROR:Status.DONE;
                    break;
                case "error": status=Status.ERROR; break;
                case "stopped": status=Status.STOPPED; break;
                default: status=Status.UNKNOWN;
            }
        }
        boolean issue() { return status!=Status.DONE && status!=Status.ACTIVE; }
        boolean matches(String query) { return search.contains(query.toLowerCase(Locale.ROOT)); }
        Detail detail() {
            try {
                JSONArray list=new JSONArray(journal.encoded); JSONObject record=list.optJSONObject(index);
                if(record!=null) return new Detail(record.optString("arguments"),record.optString("output"));
                return new Detail("",list.optString(index));
            } catch(org.json.JSONException damaged) { return new Detail("",journal.encoded); }
        }
    }
    static final class Detail {
        final String arguments,result,raw;
        final boolean timedOut,truncated;
        final Integer exit;
        private Detail(String args,String saved) {
            arguments=pretty(args); raw=saved; JSONObject value=object(saved);
            timedOut=value!=null && value.optBoolean("timed_out"); truncated=value!=null && value.optBoolean("truncated");
            exit=value!=null && value.has("exit_code")?value.optInt("exit_code"):null;
            String output=value==null?"":value.optString("output");
            result=value==null || output.isEmpty() || value.has("error")?pretty(saved):output;
        }
        static List<String> pages(String text) {
            List<String> pages=new ArrayList<>(); int at=0;
            do {
                int end=split(text,at,ContextBudget.RESULT_PAGE_CHARS);
                pages.add(text.substring(at,end)); at=end;
            } while(at<text.length());
            return pages;
        }
    }
    static String context(String encoded) throws Exception {
        JSONArray actions;
        try { actions=new JSONArray(encoded); }
        catch(Exception e) { return "\nTool journal is damaged. Actions may have run: check the actual state first.\n"; }
        StringBuilder out=new StringBuilder();
        for(int i=0;i<actions.length();i++) {
            JSONObject a=actions.optJSONObject(i);
            if(a==null) { out.append("\nDamaged action record; outcome unknown. Check the state first.\n"); continue; }
            String value=a.optString("output");
            value=ContextBudget.toolText(value,ContextBudget.TOOL_EXCERPT_CHARS);
            out.append("\n[action_index=").append(i).append("] ").append(a.optString("name")).append(' ').append(ContextBudget.excerpt(a.optString("arguments"),ContextBudget.TOOL_ARGUMENT_CHARS))
                .append(" → ").append(a.optString("state")).append('\n').append(value).append('\n');
        }
        return out.toString();
    }
}
