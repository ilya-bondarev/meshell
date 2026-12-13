package com.mesystem.shell;

import org.json.JSONObject;

final class AgentConfig {
    final String name,model,effort,instructions;
    final int context;
    final boolean tools,fast;
    AgentConfig(String name,String model,String effort,int context,boolean tools,String instructions) {
        this(name,model,effort,context,tools,instructions,false);
    }
    AgentConfig(String name,String model,String effort,int context,boolean tools,String instructions,boolean fast) {
        this.fast=fast; this.name=clean(name,48,Language.text(R.string.primary)); this.model=clean(model,100,OpenAiClient.DEFAULT_MODEL);
        this.effort=clean(effort,24,"auto"); this.context=context==0?0:Math.max(4096,context);
        this.tools=tools; this.instructions=instructions==null?"":instructions.trim();
    }
    private static String clean(String text,int max,String fallback) {
        String value=text==null?"":text.trim(); if(value.isEmpty()) return fallback;
        if(value.length()>max) throw new IllegalArgumentException(Language.text(R.string.value_too_long)); return value;
    }
    String budgetText() { return context==0?"":Integer.toString(context); }
    static int legacy(int n,boolean explicit) { return !explicit && n==64000?0:n; }
    String encode() {
        try { return new JSONObject().put("name",name).put("model",model).put("effort",effort)
            .put("fast",fast).put("context",context).put("contextExplicit",true).put("tools",tools).put("instructions",instructions).toString(); }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
    static AgentConfig decode(String text,AgentConfig fallback) {
        try { JSONObject o=new JSONObject(text); return new AgentConfig(o.optString("name",fallback.name),o.optString("model",fallback.model),
            o.optString("effort",fallback.effort),legacy(o.optInt("context",fallback.context),o.has("contextExplicit")),o.optBoolean("tools",fallback.tools),o.optString("instructions",""),o.optBoolean("fast",false)); }
        catch(Exception e) { return fallback; }
    }
    AgentConfig model(String selected,String depth) { return new AgentConfig(name,selected,depth,context,tools,instructions,model.equals(selected) && fast); }
    AgentConfig speed(boolean on) { return new AgentConfig(name,model,effort,context,tools,instructions,on); }
    AgentConfig options(int budget,boolean enabled) { return new AgentConfig(name,model,effort,budget,enabled,instructions,fast); }
}
