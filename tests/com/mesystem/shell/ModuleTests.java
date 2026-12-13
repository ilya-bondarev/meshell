package com.mesystem.shell;

import android.content.res.Resources;
import org.json.JSONArray;
import org.json.JSONObject;
import services.modules.ActionResult;

final class ModuleTests {
    static int run(Resources resources) throws Exception {
        ModuleDefinition definitions=new ModuleDefinition(resources);
        JSONObject action=new JSONObject().put("id","status").put("command","getprop ro.build.version.release")
            .put("cwd","/private/workspace").put("env_secrets",new JSONObject().put("API_TOKEN","personal-alias"));
        JSONObject value=new JSONObject().put("id","system-status").put("title","System").put("permissions",new JSONArray().put("secrets")).put("actions",new JSONArray().put(action));
        definitions.validate(value);
        value.put("enabled",true).put("hidden_password","never-export");
        JSONObject portable=definitions.portable(value);
        if(portable.has("hidden_password") || portable.has("enabled") || portable.getJSONArray("actions").getJSONObject(0).has("cwd")
            || !portable.getJSONArray("actions").getJSONObject(0).getJSONObject("env_secrets").getString("API_TOKEN").equals("API_TOKEN"))
            throw new AssertionError("portable schema projection");
        boolean rejected=false; try { definitions.validate(value); } catch(IllegalArgumentException error) { rejected=true; }
        if(!rejected) throw new AssertionError("unknown import fields must fail visibly");
        portable.getJSONArray("actions").put(portable.getJSONArray("actions").getJSONObject(0));
        rejected=false; try { definitions.validate(portable); } catch(IllegalArgumentException error) { rejected=true; }
        if(!rejected) throw new AssertionError("duplicate action identity");
        if(!GitHubModule.command("issues",new JSONObject().put("repo","octo-org/hello.world")).equals("gh issue list -R 'octo-org/hello.world' --limit 30"))
            throw new AssertionError("GitHub repository command");
        if(!GitHubModule.command("repo",new JSONObject().put("repo","https://github.com/owner/name/")).equals(GitHubModule.command("repo",new JSONObject().put("repo","owner/name")))) throw new AssertionError("pasted repository URL must retain validated target");
        for(String repo:new String[]{"https://example.com/a/b","https://github.com/owner/name/issues","","owner","owner/name;rm -rf ~","../x/y","a/b/c"}) {
            rejected=false; try { GitHubModule.command("repo",new JSONObject().put("repo",repo)); } catch(IllegalArgumentException error) { rejected=true; }
            if(!rejected) throw new AssertionError("GitHub repository accepted: "+repo);
        }
        JSONObject fetch=new JSONObject().put("id","weather").put("title","Weather").put("actions",new JSONArray().put(new JSONObject().put("id","now").put("command","curl -fsS https://wttr.in/?format=3")));
        rejected=false; try { definitions.validate(fetch); } catch(IllegalArgumentException error) { rejected=error.getMessage().endsWith("network"); }
        if(!rejected) throw new AssertionError("undeclared network permission must be named and rejected");
        if(!definitions.portable(fetch).getJSONArray("permissions").toString().equals("[\"network\"]")) throw new AssertionError("portable export declares implied permissions");
        fetch.put("permissions",new JSONArray().put("network")); definitions.validate(fetch);
        JSONObject all=new JSONObject().put("id","all").put("title","All").put("packages",new JSONArray().put("jq")).put("actions",new JSONArray().put(new JSONObject().put("id","a")
            .put("command","settings put global x 1; screencap -p /sdcard/a.png").put("env_secrets",new JSONObject().put("TOKEN","alias"))));
        if(!definitions.required(all).toString().equals("[storage, screen, system, secrets, packages]")) throw new AssertionError("permission inference order: "+definitions.required(all));
        for(JSONArray invalid:new JSONArray[]{new JSONArray().put("camera"),new JSONArray().put("network").put("network")}) {
            rejected=false; try { definitions.validate(new JSONObject(fetch.toString()).put("permissions",invalid)); } catch(IllegalArgumentException error) { rejected=true; }
            if(!rejected) throw new AssertionError("permission vocabulary and uniqueness: "+invalid);
        }
        ActionResult die=ActionResult.parse("dice","die","⚁  2");
        if(die==null || die.face!=2 || ActionResult.parse("dice","die","⚀  2")!=null)
            throw new AssertionError("draw only the reported face; fall back on a mismatched result");
        System.out.println("MODULE_TESTS_OK 10"); return 10;
    }
}
