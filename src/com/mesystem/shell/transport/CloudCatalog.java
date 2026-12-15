package com.mesystem.shell;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import static com.mesystem.shell.CloudWire.*;

/** Read-only picker endpoints, separate from both the local model list and ThreadService. */
final class CloudCatalog {
    enum Kind { MODELS, ENVIRONMENTS }
    interface Get { byte[] page(String path) throws Exception; }
    static final class Option {
        final String id,label;
        final List<String> efforts;
        final boolean shared;
        private Option(String id,String label,List<String> efforts,boolean shared) {
            this.id=id; this.label=label; this.efforts=Collections.unmodifiableList(efforts); this.shared=shared;
        }
    }
    // An explicit managed configuration allows the service to defer executor readiness.
    static final Option BASE=new Option("asenvcfg_base","",Collections.emptyList(),false);
    static final class Selection {
        final Option model,environment;
        final String effort;
        Selection(Option model,String effort,Option environment) {
            this.model=model; this.effort=effort; this.environment=environment;
        }
    }
    private static String field(JSONObject row,String key) {
        Object value=row.opt(key); return value instanceof String?((String)value).trim():"";
    }
    private static Option parse(JSONObject row,String scope) {
        if(scope.isEmpty()) {
            String model=field(row,"model"),name=field(row,"displayName");
            if(row.optBoolean("hidden") || model.isEmpty()) return null;
            ArrayList<String> efforts=new ArrayList<>();
            JSONArray levels=row.optJSONArray("supportedReasoningEfforts");
            if(levels!=null) for(int i=0;i<levels.length();i++) {
                JSONObject level=levels.optJSONObject(i); if(level==null) continue;
                String effort=field(level,"reasoningEffort");
                if(!effort.isEmpty() && !efforts.contains(effort)) efforts.add(effort);
            }
            return new Option(model,name.isEmpty()?model:name,efforts,false);
        }
        String id=field(row,"id"),name=field(row,"name"),state=field(row,"status");
        // Pending/failed revisions are usable only with a previous, ready version.
        if(id.isEmpty() || BASE.id.equals(id) || name.isEmpty() || row.optLong("versionRevision")<=1 ||
            field(row,"latestReadyVersionId").isEmpty() || !(state.equals("ready") || state.equals("pending") || state.equals("failed"))) return null;
        return new Option(id,name,Collections.emptyList(),scope.equals("workspace"));
    }
    static List<Option> read(Get get,Kind kind) throws Exception {
        Map<String,Option> result=new LinkedHashMap<>();
        for(String scope:kind==Kind.MODELS?new String[]{""}:new String[]{"user","workspace"}) {
            String path=scope.isEmpty()?"/v2/models?limit=100&includeHidden=false":
                "/v2/environment-configs?scope="+scope+"&limit=100&omitDraft=true";
            HashSet<String> seen=new HashSet<>(); String cursor="";
            do {
                if(seen.size()>=10) throw new Failure(Failure.SIZE);
                byte[] content=get.page(path+(cursor.isEmpty()?"":"&cursor="+URLEncoder.encode(cursor,"UTF-8")));
                try {
                    JSONObject page=new JSONObject(new String(content,StandardCharsets.UTF_8));
                    JSONArray rows=page.getJSONArray("data");
                    if(rows.length()>100) throw new Failure(Failure.SIZE);
                    for(int i=0;i<rows.length();i++) {
                        Option entry=parse(rows.getJSONObject(i),scope);
                        if(entry!=null) result.putIfAbsent(entry.id,entry);
                    }
                    if(page.isNull("nextCursor")) break;
                    cursor=field(page,"nextCursor");
                    if(cursor.isEmpty() || cursor.length()>4096 || !seen.add(cursor)) throw invalid();
                } catch(JSONException e) { throw invalid(); }
            } while(true);
        }
        return Collections.unmodifiableList(new ArrayList<>(result.values()));
    }
}
