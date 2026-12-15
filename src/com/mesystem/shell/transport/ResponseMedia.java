package com.mesystem.shell;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Final response parts only. Never treat tool results, reasoning or incremental previews as user media. */
final class ResponseMedia {
    final String data;
    final boolean audio,video;
    private ResponseMedia(JSONObject item) {
        String type=item.optString("type");
        audio="output_audio".equals(type) || "audio_url".equals(type);
        video="output_video".equals(type) || "video_url".equals(type);
        data=payload(item);
    }
    private static boolean media(JSONObject item) {
        if(item==null) return false;
        switch(item.optString("type")) {
            case "image_generation_call": case "output_image": case "image_url":
            case "output_audio": case "audio_url": case "output_video": case "video_url": return true;
            default: return false;
        }
    }
    private static boolean message(JSONObject item) {
        return item!=null && "message".equals(item.optString("type")) && "assistant".equals(item.optString("role","assistant"));
    }
    private static String payload(JSONObject item) {
        if("failed".equals(item.optString("status")) || "incomplete".equals(item.optString("status"))) return "";
        for(String key:new String[]{"result","b64_json","data","image_url","audio_url","video_url","url","audio","video"}) {
            Object value=item.opt(key);
            if(value instanceof JSONObject) {
                JSONObject object=(JSONObject)value;
                value=object.has("url")?object.opt("url"):object.opt("data");
            }
            if(value instanceof String && !((String)value).isEmpty()) return (String)value;
        }
        return "";
    }
    static boolean present(JSONArray items) {
        if(items!=null) for(int i=0;i<items.length();i++) {
            JSONObject item=items.optJSONObject(i);
            if(media(item)) return true;
            if(!message(item)) continue;
            JSONArray parts=item.optJSONArray("content");
            if(parts!=null) for(int j=0;j<parts.length();j++) if(media(parts.optJSONObject(j))) return true;
        }
        return false;
    }
    // Keep actual calls in their original order. Binary output belongs to the answer, not the next request.
    static List<ResponseMedia> take(JSONArray items) throws Exception {
        List<ResponseMedia> payloads=new ArrayList<>();
        String note="[Assistant media output omitted from this text history.]";
        for(int i=0;i<items.length();i++) {
            JSONObject item=items.optJSONObject(i);
            if(media(item)) {
                payloads.add(new ResponseMedia(item)); items.put(i,ContextBudget.message("assistant",note)); continue;
            }
            if(!message(item)) continue;
            JSONArray parts=item.optJSONArray("content");
            if(parts!=null) for(int j=0;j<parts.length();j++) {
                JSONObject part=parts.optJSONObject(j);
                if(media(part)) {
                    payloads.add(new ResponseMedia(part));
                    parts.put(j,new JSONObject().put("type","output_text").put("text",note));
                }
            }
        }
        return payloads;
    }
}
