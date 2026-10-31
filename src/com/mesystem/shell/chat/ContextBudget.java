package com.mesystem.shell;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class ContextBudget {
    static int estimate(Object value) throws Exception {
        if(value instanceof String) {
            String s=(String)value;
            if(s.startsWith("data:image/")) return 2048;
            return Math.max(1,(s.getBytes(StandardCharsets.UTF_8).length+2)/3);
        }
        if(value instanceof JSONArray) { int sum=0; JSONArray a=(JSONArray)value; for(int i=0;i<a.length();i++) sum+=estimate(a.get(i)); return sum; }
        if(value instanceof JSONObject) {
            int sum=12; JSONObject o=(JSONObject)value; java.util.Iterator<String> names=o.keys();
            while(names.hasNext()) { String name=names.next(); if(name.startsWith("_attachment")) continue; sum+=name.length()/3+estimate(o.get(name)); } return sum+o.optInt("_attachment_cost");
        }
        return 1;
    }
    static JSONObject message(String role,String text) throws Exception {
        return new JSONObject().put("role",role).put("content",new JSONArray().put(new JSONObject()
            .put("type",role.equals("user")?"input_text":"output_text").put("text",text)));
    }
    static JSONArray history(List<ChatStore.Message> messages,long exclude,int budget) throws Exception {
        if(budget<=0) throw new IllegalArgumentException("No room for conversation history. Compact the active chain or increase context.");
        List<JSONArray> turns=new ArrayList<>(); JSONArray turn=null;
        for(ChatStore.Message message:messages) {
            if(message.id==exclude) continue;
            // A durable compact prefix may end at a user message. Retain its assistant suffix too.
            if(turn==null || "user".equals(message.role)) { turn=new JSONArray(); turns.add(turn); }
            String text=message.text;
            if(!"[]".equals(message.actions)) text+="\n[Executed tools; message_id="+message.id+"]"+ActionLog.context(message.actions);
            if(turn!=null && (!text.isEmpty() || !message.attachments.equals("[]"))) {
                JSONObject entry=message(message.role,text);
                if("user".equals(message.role) && !message.attachments.equals("[]")) {
                    JSONArray files=new JSONArray(message.attachments);
                    entry.put("_attachments",files).put("_attachment_cost",Attachments.estimate(files));
                }
                turn.put(entry);
            }
        }
        int first=turns.size(),used=0;
        while(first>0) {
            int cost=estimate(turns.get(first-1));
            if(used+cost>budget) break;
            used+=cost; first--;
        }
        if(first==turns.size() && !turns.isEmpty()) throw new IllegalArgumentException("The last message exceeds the context window. Increase the budget in settings.");
        JSONArray result=new JSONArray();
        if(first>0) {
            JSONObject notice=message("user","[Context budget omitted older turns, not summarized. Original history remains local. Do not assume missing decisions or action outcomes; verify them before modifying or paid actions.]");
            int cost=estimate(notice);
            while(first<turns.size() && used+cost>budget) used-=estimate(turns.get(first++));
            if(first==turns.size()) throw new IllegalArgumentException("The last message and omission notice exceed the context window. Increase context.");
            result.put(notice);
        }
        for(int i=first;i<turns.size();i++) append(result,turns.get(i));
        return result;
    }
    static void materializeAttachments(JSONArray input) throws Exception {
        for(int i=0;i<input.length();i++) {
            JSONObject entry=input.getJSONObject(i); JSONArray files=entry.optJSONArray("_attachments");
            entry.remove("_attachments"); entry.remove("_attachment_cost");
            if(files!=null) Attachments.append(entry.getJSONArray("content"),files);
        }
    }
    static void append(JSONArray target,JSONArray source) throws Exception { for(int i=0;i<source.length();i++) target.put(source.get(i)); }
    static final String CHECKPOINT="_context_window", CHECKPOINT_MODEL="_context_model";
    static final int OLD_TOOL_CHARS=1536, RECENT_TOOL_CHARS=12000, RECENT_TOOL_OUTPUTS=2, TOOL_ARGUMENT_CHARS=2048, RESULT_PAGE_CHARS=8000, RESULT_PAGE_DEFAULT=4000;
    static String toolText(String text,int limit) throws Exception {
        if(text.length()<=limit) return text;
        // Shell metadata (exit code, timeout, truncation) must survive a large output body.
        JSONObject value;
        try { value=new JSONObject(text); } catch(org.json.JSONException plainText) { return excerpt(text,limit); }
        for(String key:new String[]{"output","content","text"}) {
            Object body=value.opt(key);
            if(body instanceof String && ((String)body).length()>limit/2) value.put(key,excerpt((String)body,limit/2));
        }
        return excerpt(value.toString(),limit);
    }
    static String excerpt(String text,int characters) {
        if(text.length()<=characters) return text;
        String marker="\n[… excerpt; middle omitted; original in local tool journal …]\n";
        int room=Math.max(0,characters-marker.length()),head=room/2,tail=text.length()-(room-head);
        if(head>0 && Character.isHighSurrogate(text.charAt(head-1))) head--;
        if(tail<text.length() && Character.isLowSurrogate(text.charAt(tail))) tail++;
        return text.substring(0,head)+marker+text.substring(tail);
    }
    /** Checkpoints are local journal records, never Responses input items. Original events remain. */
    static JSONObject checkpoint(JSONArray window,String model) throws Exception {
        return new JSONObject().put(CHECKPOINT,window).put(CHECKPOINT_MODEL,model);
    }
    static JSONArray projectWire(JSONArray journal,String model) throws Exception {
        JSONArray wire=new JSONArray(),result=new JSONArray(); int outputs=0,canonical=0;
        for(int i=0;i<journal.length();i++) {
            JSONObject item=journal.getJSONObject(i);
            if(!item.has(CHECKPOINT)) { wire.put(item); continue; }
            // Rebuild from original evidence on model switches; opaque state is model-bound.
            if(model.equals(item.optString(CHECKPOINT_MODEL))) {
                wire=new JSONArray(item.getJSONArray(CHECKPOINT).toString()); canonical=wire.length();
            }
        }
        for(int i=canonical;i<wire.length();i++) if("function_call_output".equals(wire.getJSONObject(i).optString("type"))) outputs++;
        for(int i=0;i<wire.length();i++) {
            JSONObject item=wire.getJSONObject(i);
            if(i<canonical || !"function_call_output".equals(item.optString("type"))) { result.put(item); continue; }
            boolean recent=outputs--<=RECENT_TOOL_OUTPUTS;
            int limit=recent?RECENT_TOOL_CHARS:OLD_TOOL_CHARS;
            result.put(projectOutput(item,limit,recent));
        }
        validatePairs(result); return result;
    }
    private static JSONObject projectOutput(JSONObject item,int limit,boolean recent) throws Exception {
        JSONObject copy=new JSONObject(item.toString()); Object payload=item.get("output");
        if(payload instanceof JSONArray) {
            JSONArray content=new JSONArray(),parts=(JSONArray)payload;
            for(int p=0;p<parts.length();p++) {
                JSONObject part=parts.getJSONObject(p);
                if("input_text".equals(part.optString("type"))) content.put(new JSONObject().put("type","input_text").put("text",toolText(part.optString("text"),limit)));
                else if(recent) content.put(part);
                else content.put(new JSONObject().put("type","input_text").put("text","[Earlier tool image omitted from active context. Original kept in journal; recapture if needed. Contents not inferred.]"));
            }
            copy.put("output",content);
        } else copy.put("output",toolText(String.valueOf(payload),limit));
        return copy;
    }
    static void validatePairs(JSONArray wire) throws Exception {
        java.util.HashSet<String> pending=new java.util.HashSet<>(),seen=new java.util.HashSet<>();
        for(int i=0;i<wire.length();i++) {
            JSONObject item=wire.getJSONObject(i); String type=item.optString("type");
            if("function_call".equals(type)) {
                String id=item.getString("call_id");
                if(id.isEmpty() || !seen.add(id)) throw new IllegalArgumentException("Duplicate or empty tool call identity");
                pending.add(id);
            }
            if("function_call_output".equals(type) && !pending.remove(item.getString("call_id"))) throw new IllegalArgumentException("Tool result without its call");
        }
        if(!pending.isEmpty()) throw new IllegalArgumentException("Unresolved tool calls must be repaired before compaction");
    }
    static void repairInterrupted(JSONArray wire) throws Exception {
        java.util.LinkedHashSet<String> pending=new java.util.LinkedHashSet<>();
        for(int i=0;i<wire.length();i++) {
            JSONObject item=wire.getJSONObject(i);
            if("function_call".equals(item.optString("type"))) pending.add(item.getString("call_id"));
            if("function_call_output".equals(item.optString("type"))) pending.remove(item.getString("call_id"));
        }
        for(String call:pending) wire.put(new JSONObject().put("type","function_call_output").put("call_id",call)
            .put("output","Execution was interrupted. Outcome unconfirmed. Check the actual state; do not blindly repeat a modifying command."));
    }
}
