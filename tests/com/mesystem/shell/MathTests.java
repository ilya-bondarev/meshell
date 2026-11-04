package com.mesystem.shell;

import android.content.Context;
import java.util.Arrays;
import java.util.Collections;
import org.json.JSONArray;
import org.json.JSONObject;
import services.mathematics.MathRules;

final class MathTests {
    private static int checks;
    private static void check(boolean ok,String label) { if(!ok) throw new AssertionError(label); checks++; System.out.println("PASS "+label); }
    static int domain() {
        checks=0; MathRules.Problem task=new MathRules.Problem(" First "," x+1=2 ");
        MathRules.Sheet sheet=new MathRules.Sheet(Arrays.asList(task,new MathRules.Problem("","y=2")),0);
        check(task.title.equals("First") && task.statement.equals("x+1=2"),"math input trimmed once at domain edge");
        check(sheet.previous()==sheet && !sheet.hasPrevious() && sheet.hasNext(),"math first task boundary");
        MathRules.Sheet last=sheet.next();
        check(last.position==1 && last.next()==last && last.previous().position==0,"math end stops without wrapping or claiming correctness");
        check(sheet.position==0 && last.current().statement.equals("y=2"),"math queue values immutable");
        boolean rejected=false; try { sheet.tasks.clear(); } catch(UnsupportedOperationException e) { rejected=true; }
        check(rejected,"math queue is a defensive copy");
        for(String value:new String[]{"","  ",String.join("",Collections.nCopies(MathRules.MAX_STATEMENT+1,"x"))}) {
            rejected=false; try { new MathRules.Problem("",value); } catch(IllegalArgumentException e) { rejected=true; }
            check(rejected,"math empty or oversized statement rejected");
        }
        rejected=false; try { new MathRules.Sheet(Collections.nCopies(MathRules.MAX_TASKS+1,task),0); } catch(IllegalArgumentException e) { rejected=true; }
        check(rejected,"math oversized set rejected");
        rejected=false; try { new MathRules.Sheet(Arrays.asList(task),1); } catch(IllegalArgumentException e) { rejected=true; }
        check(rejected,"math cursor validated"); return checks;
    }
    static int android(Context context) throws Exception {
        checks=0; MathModule module=new MathModule(context);
        check(module.sheet()==null,"math initially empty without assuming learner level");
        JSONArray tasks=new JSONArray().put(new JSONObject().put("title","A").put("statement","Solve \\(x+1=2\\)."))
            .put(new JSONObject().put("statement","\\[\\frac{1}{2}\\]"));
        module.execute("set_tasks",new JSONObject().put("tasks",tasks)); module.next();
        check(new MathModule(context).sheet().position==1,"math cursor and exact TeX survive reopening");
        String before=module.execute("list",new JSONObject()).toString();
        boolean rejected=false;
        try { module.execute("set_tasks",new JSONObject().put("tasks",new JSONArray().put(tasks.get(0)).put(new JSONObject().put("statement","")))); }
        catch(IllegalArgumentException e) { rejected=true; }
        check(rejected && before.equals(module.execute("list",new JSONObject()).toString()),"invalid replacement retains entire previous queue and cursor");
        for(JSONObject invalid:new JSONObject[]{new JSONObject().put("statement",42),new JSONObject().put("statement","x=1").put("answer","spoiler"),new JSONObject().put("statement","x=1").put("title",JSONObject.NULL)}) {
            rejected=false;
            try { module.execute("set_tasks",new JSONObject().put("tasks",new JSONArray().put(invalid))); } catch(IllegalArgumentException e) { rejected=true; }
            check(rejected && before.equals(module.execute("list",new JSONObject()).toString()),"math task schema rejects non-text and unknown answer fields atomically");
        }
        module.demo(); MathRules.Sheet demo=module.sheet();

        check(demo.position==0 && demo.tasks.size()==4 && demo.tasks.get(2).statement.contains("\\\\"),"localized demo retains TeX row separators");
        module.clear(); check(new MathModule(context).sheet()==null,"math explicit clear removes queue and cursor");
        for(String formula:new String[]{"\\(x_1^2\\)","\\[\\frac{1}{2}\\]","$$\\begin{cases}x=1\\\\y=2\\end{cases}$$","$x+1$"}) {
            check(FormulaMarkup.hasMath(formula) && FormulaMarkup.html(formula).contains(formula),"math delimiters and TeX protected from Markdown: "+formula);
        }
        check(!FormulaMarkup.hasMath("`$x$` and \\$5") && !FormulaMarkup.hasMath("\\[unfinished"),"code, escaped dollars and partial TeX remain literal");
        String html=FormulaMarkup.html("**Solve** \\(x_1\\) <script>alert(1)</script>");
        check(!html.contains("<script>") && html.contains("&lt;script&gt;") && html.contains("<b>Solve</b>") && html.contains("\\(x_1\\)"),"math prose keeps Markdown and escapes raw HTML");
        String collision=FormulaMarkup.html("MESHELLFORMULA0END \\(x\\)");
        check(collision.contains("MESHELLFORMULA0END") && collision.contains("\\(x\\)"),"formula placeholders cannot collide with user text");
        java.lang.reflect.Method parse=MarkdownView.class.getDeclaredMethod("parse",String.class); parse.setAccessible(true);
        java.util.List<?> blocks=(java.util.List<?>)parse.invoke(null,"\\[\nx^2\n\n+y\n\\]\n\n```tex\n\\[z\\]\n```");
        java.lang.reflect.Field kind=blocks.get(0).getClass().getDeclaredField("kind"); kind.setAccessible(true);
        check(blocks.size()==2 && kind.get(blocks.get(0)).equals("math") && kind.get(blocks.get(1)).equals("code"),"multiline display math is one block; fenced TeX stays code");
        System.out.println("MATH_ANDROID_TESTS_OK "+checks); return checks;
    }
}
