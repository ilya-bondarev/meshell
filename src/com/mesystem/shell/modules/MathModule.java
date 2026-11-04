package com.mesystem.shell;

import android.content.Context;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import services.mathematics.MathRules;

/** Mathematics adapter: validated paper queues exposed to the UI and chat tools. */
final class MathModule {
    static final String ID="mathematics";
    private final MathStore store;
    MathModule(Context context) { store=new MathStore(context); }
    synchronized MathRules.Sheet sheet() { return store.load(); }
    synchronized void demo() {
        List<MathRules.Problem> tasks=Arrays.asList(
            new MathRules.Problem(Language.text(R.string.math_demo),Language.text(R.string.math_demo_equation)),
            new MathRules.Problem(Language.text(R.string.math_demo),Language.text(R.string.math_demo_fractions)),
            new MathRules.Problem(Language.text(R.string.math_demo),Language.text(R.string.math_demo_system)),
            new MathRules.Problem(Language.text(R.string.math_demo),Language.text(R.string.math_demo_advanced)));
        store.save(new MathRules.Sheet(tasks,0));
    }
    synchronized MathRules.Sheet next() { MathRules.Sheet value=required().next(); store.save(value); return value; }
    synchronized MathRules.Sheet previous() { MathRules.Sheet value=required().previous(); store.save(value); return value; }
    private MathRules.Sheet required() {
        MathRules.Sheet value=sheet(); if(value==null) throw new IllegalStateException(Language.text(R.string.math_empty)); return value;
    }
    synchronized void clear() { store.clear(); }
    synchronized JSONObject execute(String action,JSONObject args) throws Exception {
        if(action.equals("set_tasks")) {
            JSONArray values=args.getJSONArray("tasks"); List<MathRules.Problem> tasks=new ArrayList<>();
            if(values.length()>MathRules.MAX_TASKS) throw new IllegalArgumentException("Too many tasks");
            for(int i=0;i<values.length();i++) {
                JSONObject item=values.getJSONObject(i);
                java.util.Iterator<String> keys=item.keys();
                while(keys.hasNext()) {
                    String key=keys.next();
                    if(!key.equals("title") && !key.equals("statement")) throw new IllegalArgumentException("Unknown task field: "+key);
                }
                if(!(item.get("statement") instanceof String) || (item.has("title") && !(item.get("title") instanceof String)))
                    throw new IllegalArgumentException("Task title and statement must be strings");

                tasks.add(new MathRules.Problem(item.optString("title",""),item.getString("statement")));
            }
            store.save(new MathRules.Sheet(tasks,0));
        } else if(action.equals("next")) next();
        else if(action.equals("previous")) previous();
        else if(!action.equals("list")) throw new IllegalArgumentException("Unknown mathematics action: "+action);
        MathRules.Sheet value=sheet(); JSONArray tasks=new JSONArray();
        if(value!=null) for(MathRules.Problem task:value.tasks) tasks.put(new JSONObject().put("title",task.title).put("statement",task.statement));
        return new JSONObject().put("tasks",tasks).put("position",value==null?0:value.position).put("has_next",value!=null && value.hasNext());
    }
}
