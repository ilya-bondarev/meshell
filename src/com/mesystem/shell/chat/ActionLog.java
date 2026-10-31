package com.mesystem.shell;

import org.json.JSONArray;
import org.json.JSONObject;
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
        if(start>output.length() || (start<output.length() && Character.isLowSurrogate(output.charAt(start)))) throw new IllegalArgumentException("Invalid character boundary");
        int end=(int)Math.min(output.length(),(long)start+count);
        if(end<output.length() && end>start && Character.isHighSurrogate(output.charAt(end-1))) end--;
        if(end==start && start<output.length()) throw new IllegalArgumentException("Character count cannot fit the next Unicode character");
        return new JSONObject().put("action_index",index).put("name",action.optString("name")).put("state",action.optString("state")).put("part",part)
            .put("start_char",start).put("next_char",end).put("total_chars",output.length()).put("output",output.substring(start,end));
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
