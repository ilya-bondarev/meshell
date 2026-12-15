package com.mesystem.shell;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

final class ContextBudget {
    /** Codex catalogue separates the default from the optional larger window. Zero follows the model. */
    static final class Window {
        final int max, usable, trigger;
        final boolean known;
        Window(JSONObject info,int cap) {
            int advertised=info.optInt("max_context_window");
            if(advertised<4096) advertised=info.optInt("context_window");
            known=advertised>=4096;
            max=known?advertised:272000;
            int percent=info.optInt("effective_context_window_percent",95);
            if(percent<1 || percent>100) percent=95;
            int selected=cap<=0?max:Math.min(max,cap);
            usable=Math.min(selected,(int)((long)max*percent/100));
            int limit=info.optInt("auto_compact_token_limit");
            trigger=Math.min(limit>0?limit:Integer.MAX_VALUE,(int)(selected*9L/10));
        }
        int parse(String text) {
            if(text.trim().isEmpty()) return 0;
            int n=Integer.parseInt(text.trim());
            if(n<4096 || n>max) throw new IllegalArgumentException(Language.text(R.string.context_4096)+max+Language.text(R.string.tokens));
            return n;
        }
    }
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
    // Same UTF-8 byte allowance as estimate(), without splitting surrogate pairs.
    static int fragmentEnd(String body,int start,int tokens) {
        int bytes=tokens*3,i=start;
        while(i<body.length()) {
            int cp=body.codePointAt(i);
            bytes-=cp<128?1:cp<2048?2:cp<65536?3:4;
            if(bytes<0) break;
            i+=Character.charCount(cp);
        }
        return i;
    }
    static JSONObject message(String role,String text) throws Exception {
        return new JSONObject().put("role",role).put("content",new JSONArray().put(new JSONObject()
            .put("type",role.equals("user")?"input_text":"output_text").put("text",text)));
    }
    // Stored only in the local journal. The service sees a genuine user message, never local offsets.
    private static final String DIRECTION="_steer";
    static JSONObject direction(String text,int offset) throws Exception {
        return new JSONObject().put(DIRECTION,text).put("offset",offset);
    }
    static boolean directed(ChatStore.Message m) { return m.wire!=null && m.wire.contains("\""+DIRECTION+"\":"); }
    interface Piece { void show(boolean user,String text); }
    static void transcript(ChatStore.Message m,Piece out) {
        int from=prefix(m,out);
        if(from<m.text.length()) out.show(false,m.text.substring(from));
    }
    // The unfinished Markdown after the last direction remains one updatable segment.
    static int prefix(ChatStore.Message m,Piece out) {
        int from=0;
        if(directed(m)) try {
            JSONArray journal=new JSONArray(m.wire);
            for(int i=0;i<journal.length();i++) {
                JSONObject item=journal.optJSONObject(i); if(item==null || !item.has(DIRECTION)) continue;
                int end=Math.max(from,Math.min(m.text.length(),item.optInt("offset")));
                if(end>from) out.show(false,m.text.substring(from,end));
                out.show(true,item.optString(DIRECTION)); from=end;
            }
        } catch(org.json.JSONException damaged) { /* Original answer is still readable. */ }
        return from;
    }
    static JSONArray history(List<ChatStore.Message> messages,long exclude,int budget,JSONObject model,JSONArray... fixed) throws Exception {
        if(budget<=0) throw new IllegalArgumentException("No room for conversation history. Compact the active chain or increase context.");
        List<JSONArray> turns=new ArrayList<>(); JSONArray turn=null;
        // Only the current turn may upload a recording. Never expand a whole conversation of clips.
        long latest=0;
        for(int i=messages.size()-1;i>=0;i--) {
            ChatStore.Message m=messages.get(i);
            if(m.id!=exclude && "user".equals(m.role)) { latest=m.id; break; }
        }
        for(ChatStore.Message message:messages) {
            if(message.id==exclude) continue;
            // A durable compact prefix may end at a user message. Retain its assistant suffix too.
            if(turn==null || "user".equals(message.role)) { turn=new JSONArray(); turns.add(turn); }
            String text=message.text;
            if(directed(message)) {
                JSONArray parts=new JSONArray();
                transcript(message,(user,part) -> {
                    try { parts.put(message(user?"user":"assistant",part)); }
                    catch(Exception e) { throw new IllegalStateException(e); }
                });
                append(turn,parts); text="";
            }
            if(!"[]".equals(message.actions)) text+="\n[Executed tools; message_id="+message.id+"]"+ActionLog.context(message.actions);
            if("assistant".equals(message.role) && !"[]".equals(message.attachments))
                text+="\n[Assistant media stored locally; bytes not resent.]";
            if(turn!=null && (!text.isEmpty() || !message.attachments.equals("[]"))) {
                JSONObject entry=message(message.role,text);
                if("user".equals(message.role) && !message.attachments.equals("[]")) {
                    JSONArray files=new JSONArray(message.attachments);
                    if(message.id!=latest) for(int i=files.length()-1;i>=0;i--) if(Attachments.voice(files.optJSONObject(i))) {
                        files.remove(i);
                        entry.getJSONArray("content").put(new JSONObject().put("type","input_text")
                            .put("text","[Earlier voice note stored locally, audio not resent. Ask if its exact contents matter.]"));
                    }
                    entry.put("_attachments",files).put("_attachment_message",message.id);
                }
                turn.put(entry);
            }
        }
        // A nearly full attachment projection must leave room to disclose an omitted prefix.
        JSONObject notice=message("user","[Context budget omitted older turns, not summarized. Original history remains local. Do not assume missing decisions or action outcomes; verify them before modifying or paid actions.]");
        int noticeCost=estimate(notice);
        int first=turns.size(),used=0;
        Attachments.Inline inline=new Attachments.Inline(model);
        for(JSONArray window:fixed) inline.reserve(window);
        while(first>0) {
            JSONArray candidate=turns.get(first-1);
            int cost=estimate(candidate);
            for(int i=0;i<candidate.length();i++) {
                JSONObject entry=candidate.getJSONObject(i); JSONArray files=entry.optJSONArray("_attachments");
                if(files==null) continue;
                int extra=inline.project(files,entry.getLong("_attachment_message"),budget-used-cost-(first>1?noticeCost:0));
                entry.remove("_attachment_message"); entry.put("_attachment_cost",extra); cost+=extra;
            }
            if(used+cost>budget) break;
            used+=cost; first--;
        }
        if(first==turns.size() && !turns.isEmpty()) throw new IllegalArgumentException("The last message exceeds the context window. Increase the budget in settings.");
        JSONArray result=new JSONArray();
        if(first>0) {
            int cost=noticeCost;
            while(first<turns.size() && used+cost>budget) used-=estimate(turns.get(first++));
            if(first==turns.size()) throw new IllegalArgumentException("The last message and omission notice exceed the context window. Increase context.");
            result.put(notice);
        }
        for(int i=first;i<turns.size();i++) append(result,turns.get(i));
        return result;
    }
    static Attachments.Links materializeAttachments(JSONArray input,JSONObject model) throws Exception {
        Attachments.Links links=new Attachments.Links(OpenAiClient.acceptsImages(model));
        for(int i=0;i<input.length();i++) {
            JSONObject entry=input.getJSONObject(i); JSONArray files=entry.optJSONArray("_attachments");
            entry.remove("_attachments"); entry.remove("_attachment_cost");
            if(files==null) continue;
            if(!OpenAiClient.acceptsAudio(model) && Attachments.voice(files)!=null) throw new IllegalArgumentException(Language.text(R.string.voice_unsupported));
            Attachments.append(entry.getJSONArray("content"),files,links);
        }
        return links;
    }
    static void append(JSONArray target,JSONArray source) throws Exception { for(int i=0;i<source.length();i++) target.put(source.get(i)); }
    static final String CHECKPOINT="_context_window", CHECKPOINT_MODEL="_context_model";
    static final int TOOL_EXCERPT_CHARS=1536, TOOL_ARGUMENT_CHARS=2048, RESULT_PAGE_CHARS=8000, RESULT_PAGE_DEFAULT=4000;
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
    static int canonicalLength(JSONArray journal,String model) throws Exception {
        for(int i=journal.length()-1;i>=0;i--) {
            JSONObject item=journal.getJSONObject(i);
            if(item.has(CHECKPOINT) && model.equals(item.optString(CHECKPOINT_MODEL))) return item.getJSONArray(CHECKPOINT).length();
        }
        return 0;
    }
    static JSONArray projectWire(JSONArray journal,String model,int budget) throws Exception {
        JSONArray wire=new JSONArray(),result=new JSONArray(); int canonical=0;
        for(int i=0;i<journal.length();i++) {
            JSONObject item=journal.getJSONObject(i);
            if(item.has(DIRECTION)) { wire.put(message("user",item.getString(DIRECTION))); continue; }
            if(!item.has(CHECKPOINT)) { wire.put(item); continue; }
            // Rebuild from original evidence on model switches; opaque state is model-bound.
            if(model.equals(item.optString(CHECKPOINT_MODEL))) {
                wire=new JSONArray(item.getJSONArray(CHECKPOINT).toString()); canonical=wire.length();
            }
        }
        int used=estimate(wire);
        // Only shorten fresh journal data under pressure; canonical backend windows stay intact.
        for(int i=0;i<wire.length();i++) {
            JSONObject item=wire.getJSONObject(i);
            if(used<=budget || i<canonical || !"function_call_output".equals(item.optString("type"))) { result.put(item); continue; }
            JSONObject reduced=projectOutput(item,TOOL_EXCERPT_CHARS);
            used+=estimate(reduced)-estimate(item); result.put(reduced);
        }
        return result;
    }
    private static JSONObject projectOutput(JSONObject item,int limit) throws Exception {
        JSONObject copy=new JSONObject(item.toString()); Object payload=item.get("output");
        if(payload instanceof JSONArray) {
            JSONArray content=new JSONArray(),parts=(JSONArray)payload;
            for(int p=0;p<parts.length();p++) {
                JSONObject part=parts.getJSONObject(p);
                if("input_text".equals(part.optString("type"))) content.put(new JSONObject().put("type","input_text").put("text",toolText(part.optString("text"),limit)));
                else content.put(part);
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
