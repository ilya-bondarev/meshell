import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

public final class RepositoryCheck {
    private static void fail(String message) { throw new IllegalStateException(message); }
    private static String read(Path path) throws Exception { return new String(Files.readAllBytes(path),StandardCharsets.UTF_8); }
    private static Map<String,String> resources(Path path) throws Exception {
        DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        NodeList nodes=factory.newDocumentBuilder().parse(path.toFile()).getDocumentElement().getChildNodes();
        Map<String,String> out=new TreeMap<>();
        for(int i=0;i<nodes.getLength();i++) if(nodes.item(i) instanceof Element) {
            Element item=(Element)nodes.item(i); String key=item.getTagName()+":"+item.getAttribute("name");
            if(out.put(key,item.getTextContent())!=null) fail("Duplicate resource: "+key);
        }
        return out;
    }
    private static List<String> formats(String text) {
        List<String> out=new ArrayList<>(); Matcher match=Pattern.compile("%(?!%)[0-9$.+-]*[a-zA-Z]").matcher(text.replace("%%",""));
        while(match.find()) out.add(match.group()); return out;
    }
    public static void main(String[] args) throws Exception {
        Path root=Paths.get(args[0]).toAbsolutePath();
        List<Path> files=new ArrayList<>();
        try(java.util.stream.Stream<Path> walk=Files.walk(root)) {
            walk.filter(Files::isRegularFile).filter(p -> !p.startsWith(root.resolve(".git")) && !p.startsWith(root.resolve("build")) && !p.startsWith(root.resolve(".local"))).forEach(files::add);
        }
        Pattern literal=Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\""),secret=Pattern.compile("-----BEGIN (?:[A-Z ]+)?PRIVATE KEY-----|\\b(?:gh[pousr]_[A-Za-z0-9]{20,}|sk-[A-Za-z0-9]{20,}|AIza[A-Za-z0-9_-]{30,}|AKIA[A-Z0-9]{16})");
        for(Path path:files) {
            String relative=root.relativize(path).toString().replace('\\','/');
            if(relative.matches(".*\\.(apk|apksig|class|dex|jar|zip|bundle|p12|jks|keystore|pem|key|db|sqlite|log|pyc)$") || path.getFileName().toString().startsWith(".env")) fail("Local artifact: "+relative);
            String text=read(path);
            if(secret.matcher(text).find()) fail("Possible secret: "+relative);
            if(relative.startsWith("src/") && relative.endsWith(".java")) {
                Matcher match=literal.matcher(text); while(match.find()) if(Pattern.compile("\\p{IsCyrillic}").matcher(match.group()).find()) fail("Hardcoded translation: "+relative);
                if(relative.startsWith("src/services/") && Pattern.compile("import (android|com\\.mesystem)").matcher(text).find()) fail("Domain platform dependency: "+relative);
                if(!relative.contains("/persistence/") && Pattern.compile("rawQuery\\(|execSQL\\(|get(?:Readable|Writable)Database\\(").matcher(text).find()) fail("Storage outside persistence: "+relative);
                if(relative.contains("/presentation/") && Pattern.compile("100-used|left<=|optInt\\(\"enabled\"\\).*>=|1073741824|optDouble\\(\"(?:rx|tx)_per_second\".*?/1024").matcher(text).find()) fail("Rule in rendering: "+relative);
                if(relative.endsWith("/CompactContext.java") && Pattern.compile("import android\\.|Language\\.text|SharedPreferences|HttpsURLConnection").matcher(text).find()) fail("Compaction policy depends on platform/transport: "+relative);
                if(relative.contains("/presentation/") && Pattern.compile("(?:CompactContext\\.(?:run|live|needsCompaction|needsLive|cutoff)|ContextBudget\\.(?:history|projectWire|estimate))\\s*\\(").matcher(text).find()) fail("Context rule in rendering: "+relative);
                if(!relative.endsWith("/ContextBudget.java") && (text.contains("\"_context_window\"") || text.contains("\"_context_model\""))) fail("Context checkpoint schema outside its owner: "+relative);
                if(text.contains("setTooltipText(")) fail("Tooltip: "+relative);
                if(Pattern.compile("static final .*Language\\.text").matcher(text).find()) fail("Locale-dependent constant: "+relative);
            }
        }
        Path mathjax=root.resolve("assets/mathjax/tex-svg-full.js");
        byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(mathjax));
        StringBuilder hash=new StringBuilder(); for(byte b:digest) hash.append(String.format("%02x",b&255));
        if(!hash.toString().equals("a4354ff94fd868aea0cc6eaaa79a57fda0588646fc46ee3700a349ee0a11cbe6")) fail("Bundled MathJax hash differs; verify upstream and update the pin deliberately");
        String renderer=read(root.resolve("src/com/mesystem/shell/presentation/FormulaView.java"));
        if(renderer.contains("addJavascriptInterface") || !renderer.contains("setBlockNetworkLoads(true)") || !renderer.contains("setAllowFileAccess(false)") || !renderer.contains("setAllowContentAccess(false)")) fail("Formula renderer must remain offline and non-bridged");
        Map<String,String> en=resources(root.resolve("res/values/strings.xml")),ru=resources(root.resolve("res/values-ru/strings.xml"));
        if(!en.keySet().equals(ru.keySet())) fail("Language keys differ");
        for(String key:en.keySet())
            if(!formats(en.get(key)).equals(formats(ru.get(key)))) fail("Format mismatch: "+key);
        System.out.println("REPOSITORY_CHECK_OK: languages, ownership, artifacts, secret signatures");
    }
}
