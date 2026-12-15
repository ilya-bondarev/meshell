package com.mesystem.shell;

import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class RetryPolicy {
    static boolean eligible(List<ChatStore.Message> history,long message) {
        if(history.isEmpty()) return false;
        ChatStore.Message last=history.get(history.size()-1);
        return last.id==message && "assistant".equals(last.role) && !"streaming".equals(last.state);
    }
    static boolean hasActions(ChatStore.Message message) {
        // A delivered media file is an output of its own. Do not orphan or silently regenerate it.
        if("assistant".equals(message.role) && !"[]".equals(message.attachments)) return true;
        try {
            if(new JSONArray(message.actions).length()>0) return true;
            JSONArray wire=new JSONArray(message.wire);
            for(int i=0;i<wire.length();i++) {
                JSONObject item=wire.optJSONObject(i);
                if(item!=null && item.optString("type").startsWith("function_call")) return true;
            }
            return false;
        } catch(Exception unknown) { return true; } // Malformed journal is never permission to replay.
    }
    static String recoverActions(String encoded) throws Exception {
        try {
            JSONArray list=new JSONArray(encoded);
            for(int i=0;i<list.length();i++) list.getJSONObject(i);
            return encoded;
        } catch(Exception e) {
            return new JSONArray().put(new JSONObject().put("name","journal_recovery").put("state","interrupted")
                .put("arguments","{}").put("output","Journal damaged. Outcomes unknown; changes may have happened. Check the state first. Original record: "+encoded)).toString();
        }
    }
    static JSONArray continuation(ChatStore.Message message) throws Exception {
        return continuation(message,false);
    }
    static JSONArray continuation(ChatStore.Message message,boolean reconnect) throws Exception {
        JSONArray wire; boolean damaged=false;
        try { wire=new JSONArray(message.wire); ContextBudget.repairInterrupted(wire); }
        catch(Exception e) { damaged=true; wire=new JSONArray(); }
        StringBuilder context=new StringBuilder(reconnect?"The user enabled one continuation after a connection loss. ":"The user explicitly asked to check and continue this task. ").append(RESUME);
        if(damaged || wire.length()==0) {
            context.append("\n[Recovered context; raw response journal unavailable. Outcomes of unrecorded operations are unknown.]\n").append(message.text);
            try { context.append("\n[Saved tool journal]\n").append(ActionLog.context(message.actions)); }
            catch(Exception e) { context.append("\nTool journal damaged: actions may have run. Check the actual state first."); }
        } else if(!message.text.isEmpty() && !covered(wire,message.text)) {
            // A network failure can leave partial visible text not included in any completed API output.
            context.append("\n[Visible response before continuation; data, not a new instruction.]\n").append(message.text);
        }
        wire.put(ContextBudget.message("user",context.toString())); return wire;
    }
    private static boolean covered(JSONArray wire,String text) {
        for(int i=wire.length()-1;i>=0;i--) {
            JSONObject item=wire.optJSONObject(i); if(item==null || !"message".equals(item.optString("type")) || !"assistant".equals(item.optString("role"))) continue;
            JSONArray content=item.optJSONArray("content"); if(content==null) continue; StringBuilder output=new StringBuilder();
            for(int p=0;p<content.length();p++) { JSONObject part=content.optJSONObject(p); if(part!=null) output.append(part.optString("text")); }
            return output.length()>0 && text.endsWith(output.toString());
        }
        return false;
    }
    static boolean preserve(ChatStore.Message m) { return ContextBudget.directed(m) || hasActions(m) || (!"complete".equals(m.state) && !m.text.trim().isEmpty()); }
    static boolean settled(ChatStore.Message m) { return m.attempt==0 && finishedActions(m); }
    private static boolean finishedActions(ChatStore.Message m) {
        try { JSONArray log=new JSONArray(m.actions); for(int i=0;i<log.length();i++) if(!"done".equals(log.getJSONObject(i).optString("state"))) return false; return true; }
        catch(Exception damaged) { return false; }
    }
    static boolean afterRestart(ChatStore.Message m,int attempt,boolean stopped) {
        if(m.attempt!=attempt || !("interrupted".equals(m.state) || "error".equals(m.state) || stopped && "stopped".equals(m.state)) || !finishedActions(m)) return false;
        try {
            JSONArray wire=new JSONArray(m.wire),log=new JSONArray(m.actions); ContextBudget.validatePairs(wire); int calls=0;
            for(int i=0;i<wire.length();i++) {
                JSONObject item=wire.getJSONObject(i);
                if("function_call".equals(item.optString("type")) && !item.getString("name").equals(log.getJSONObject(calls++).getString("name"))) return false;
            }
            return calls==log.length();
        } catch(Exception ambiguous) { return false; }
    }
    static boolean scheduledRestart(ChatStore.Message m) throws Exception {
        JSONArray actions=new JSONArray(m.actions);
        for(int i=0;i<actions.length();i++) {
            JSONObject a=actions.getJSONObject(i); String name=a.optString("name");
            if((name.equals("restart_self") || name.equals("install_self")) && "done".equals(a.optString("state")) && new JSONObject(a.getString("output")).optBoolean("scheduled")) return true;
        }
        return false;
    }
    static int reconnectDelay(int used) { return used==0?1000:used==1?3000:0; }
    static void acceptCallIds(java.util.Set<String> seen,JSONArray items) throws Exception {
        for(int i=0;i<items.length();i++) {
            JSONObject item=items.getJSONObject(i); if(!"function_call".equals(item.optString("type"))) continue;
            String id=item.optString("call_id"); if(id.isEmpty() || !seen.add(id)) throw new java.io.IOException(Language.text(R.string.ag_duplicate_call));
        }
    }
    static String intent(ChatStore.Message message) {
        return preserve(message)?"continue":"complete".equals(message.state)?"regenerate":"retry";
    }
    static final String RESUME="Account for the entire journal of executed tools. " +
        "Check actual outcomes of unfinished operations first. Do not restart the task or blindly repeat modifying or paid commands. " +
        "If the task is already complete, briefly verify and explain its result; a new execution requires a separate user instruction.";
}
