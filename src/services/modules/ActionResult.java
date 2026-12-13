package services.modules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Read-only projections of the bundled catalogue's stdout contracts. Never runs a command. */
public final class ActionResult {
    public enum Scene { APPS, CLEAN, BATTERY, NIGHT, DAY, AUTO, PHONE, COIN, DIE, D20, BALL, KEY,
        SIGNAL, PING, SPEED, LOAD, PHOTO, VIDEO, GALLERY, FOLDER, CLOCK, DISK, HEAT, SKY, MOON }
    public static final class Row {
        public final String label,value;
        public final boolean field;
        public final float fraction; // negative = no track
        private Row(String label,String value,boolean field,float fraction) {
            this.label=label; this.value=value; this.field=field; this.fraction=fraction;
        }
    }
    public final Scene scene;
    public final String headline,note;
    public final List<Row> rows=new ArrayList<>();
    public String symbol="";
    public float fraction=-1;
    public int face,total;
    private static final int LIMIT=16;
    private static final String NUM="[0-9]{1,12}(?:[.][0-9]{1,5})?";
    private static final Pattern PACKAGE=Pattern.compile("[a-zA-Z0-9_]+(?:[.][a-zA-Z0-9_]+)*");
    private static final Pattern SIZE=Pattern.compile("(?:(\\d{4}-\\d{2}-\\d{2})\\s+)?("+NUM+")\\s*([BKMG])B?\\s+(.+)");
    private ActionResult(Scene scene,String headline,String note) {
        this.scene=scene; this.headline=headline; this.note=note;
    }
    private void add(Row row) {
        total++;
        if(rows.size()<LIMIT) rows.add(row);
    }
    private ActionResult field(String label,String value) {
        if(!value.isEmpty()) add(new Row(label,value,true,-1));
        return this;
    }
    private void line(String label,String value) {
        add(new Row(label,value,false,-1));
    }
    private void bar(String label,String value,double part,double max) {
        add(new Row(label,value,false,max>0?(float)Math.min(1,part/max):0));
    }
    private static Matcher match(String pattern,String text) {
        Matcher m=Pattern.compile(pattern).matcher(text);
        return m.matches()?m:null;
    }
    private static String after(String[] lines,String key) {
        for(String line:lines) if(line.startsWith(key)) return line.substring(key.length()).trim();
        return "";
    }
    private static double number(String value) { return Double.parseDouble(value); }
    private static String decimal(double value) { return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString(); }
    private static String filename(String path) { return path.substring(path.lastIndexOf('/')+1); }

    public static boolean sensitive(String id,String action) { return "dice".equals(id) && "password".equals(action); }

    /** Null means unrecognized, unsafe to summarize or incomplete: keep the original text. */
    public static ActionResult parse(String id,String action,String output) {
        if(output==null || output.isEmpty() || output.length()>65536) return null;
        String text=output.replace("\r","").trim();
        if(text.indexOf('\033')>=0) text=text.replaceAll("\033\\[[0-9;?]*[a-zA-Z]","").trim();
        if(text.isEmpty()) return null;
        String[] lines=text.split("\n",1025);
        if(lines.length>1024) return null;
        for(int i=0;i<lines.length;i++) {
            lines[i]=lines[i].trim();
            if(lines[i].length()>512) return null;
        }
        try { return project(id+"/"+action,text,lines); }
        catch(NumberFormatException invalid) { return null; }
    }
    private static ActionResult project(String key,String text,String[] lines) {
        Matcher m; ActionResult r;
        switch(key) {
            case "dice/die": case "dice/d20":
                boolean die=key.endsWith("/die");
                m=match(die?"([⚀-⚅])\\s+([1-6])":"(d20:)\\s*([1-9]|1[0-9]|20)",text);
                if(m==null) return null;
                r=new ActionResult(die?Scene.DIE:Scene.D20,m.group(2),die?"/ 6":"/ 20");
                r.face=Integer.parseInt(r.headline);
                return die && m.group(1).charAt(0)-'⚀'+1!=r.face?null:r;
            case "dice/coin":
                return text.equals("Heads") || text.equals("Tails")?new ActionResult(Scene.COIN,text,""):null;
            case "dice/magic":
                return text.startsWith("🎱 ") && lines.length==1?new ActionResult(Scene.BALL,text.substring(3).trim(),""):null;
            case "dice/password":
                // Do not duplicate the generated secret in a model, a label or an accessibility announcement.
                return text.matches("[a-zA-Z0-9]{1,20}")?new ActionResult(Scene.KEY,"•••• ••••",String.valueOf(text.length())):null;
            case "battery/status": case "battery/details": return battery(lines,key.endsWith("details"));
            case "storage-usage/folders": case "storage-usage/media": case "storage-usage/downloads": case "storage-usage/large-files":
                return storage(lines);
            case "apps/list":
                r=new ActionResult(Scene.APPS,String.valueOf(lines.length),"Installed");
                for(String line:lines) {
                    if(!PACKAGE.matcher(line).matches()) return null;
                    r.line(line,"");
                }
                return r;
            case "apps/count":
                String user=after(lines,"Installed"),system=after(lines,"System"),off=after(lines,"Disabled");
                if(!user.matches("[0-9]+") || !system.matches("[0-9]+") || !off.matches("[0-9]+")) return null;
                return new ActionResult(Scene.APPS,user,"Installed").field("System",system).field("Disabled",off);
            case "apps/trim":
                m=match("Caches cleared, (-?\\d+ MB) freed",text);
                return m==null?null:new ActionResult(Scene.CLEAN,m.group(1),"Freed");
            case "dark-mode/status": case "dark-mode/dark": case "dark-mode/light": case "dark-mode/auto":
                m=match("(?i)(?:night mode:\\s*)?(yes|no|auto|custom)",lines[lines.length-1]);
                if(m==null) return null;
                String night=m.group(1).toLowerCase(Locale.ROOT);
                return night.equals("yes")?new ActionResult(Scene.NIGHT,"Dark",""):night.equals("no")?new ActionResult(Scene.DAY,"Light",""):
                    new ActionResult(Scene.AUTO,night.equals("auto")?"Automatic":"Custom","");
            case "device-card/card": case "device-card/logo":
                // fastfetch can place a text logo to the left of *every* field.
                String host="",os="";
                for(String s:lines) {
                    int h=s.indexOf("Host: "),o=s.indexOf("OS: ");
                    if(h>=0) host=s.substring(h+6).trim();
                    if(o>=0) os=s.substring(o+4).trim();
                }
                r=new ActionResult(Scene.PHONE,host,os);
                for(String s:lines) {
                    m=match(".*?\\b(OS|Host|Kernel|Uptime|Display|CPU|GPU|Memory|Swap|Disk|Battery)(?: \\([^)]*\\))?:\\s+(.+)",s);
                    if(m!=null && !(m.group(1).equals("Host") && !r.headline.isEmpty()) && !(m.group(1).equals("OS") && !r.note.isEmpty())) r.field(m.group(1),m.group(2));
                }
                return r.headline.isEmpty() && r.note.isEmpty() && r.rows.isEmpty()?null:r;
            case "network-tools/interfaces":
                r=new ActionResult(Scene.SIGNAL,"","");
                for(String line:lines) {
                    m=match("(\\S+)\\s+(UP|UNKNOWN|DORMANT|DOWN)(?:\\s+(.+))?",line);
                    if(m==null) return null;
                    r.line(m.group(1),m.group(3)==null?m.group(2):m.group(3));
                }
                return r;
            case "network-tools/public-ip":
                return text.matches("[0-9a-fA-F:.]{3,45}") && (text.contains(".") || text.contains(":"))?new ActionResult(Scene.SIGNAL,text,"IP"):null;
            case "network-tools/check":
                m=match("(HTTP [0-9]{3}) in ("+NUM+" s) via (\\S+)",text);
                return m==null?null:new ActionResult(Scene.SIGNAL,m.group(1),m.group(2)).field("IP",m.group(3));
            case "network-tools/speed":
                m=match("Download ("+NUM+" Mbit/s) \\(("+NUM+" MB) in ("+NUM+" s)\\)",text);
                return m==null?null:new ActionResult(Scene.SPEED,m.group(1),m.group(2)+" · "+m.group(3));
            case "network-tools/ping":
                m=match(".*(?:min/avg/max[^=]*)=\\s*"+NUM+"/("+NUM+")/.*",lines[lines.length-1]);
                if(m==null) return null;
                r=new ActionResult(Scene.PING,m.group(1)+" ms","Average");
                for(String line:lines) {
                    m=match(".*?icmp_seq=(\\d+).*?time([=<])("+NUM+")\\s*ms.*",line);
                    if(m!=null) r.line("#"+m.group(1),("<".equals(m.group(2))?"<":"")+m.group(3)+" ms");
                    m=match(".*?([0-9.]+%) packet loss.*",line); if(m!=null) r.field("Loss",m.group(1));
                }
                return r;
            case "processes/cpu": case "processes/memory": case "processes/summary":
                return processes(lines,key.endsWith("memory"),key.endsWith("summary"));
            case "screen-capture/screenshot": case "screen-capture/record":
                if(!text.startsWith("Saved /") || lines.length!=1) return null;
                String path=text.substring(6);
                return new ActionResult(key.endsWith("record")?Scene.VIDEO:Scene.PHOTO,"Saved",filename(path)).field("Folder",path.substring(0,path.lastIndexOf('/')));
            case "screen-capture/recent":
                r=new ActionResult(Scene.GALLERY,"","");
                for(String line:lines) {
                    if(!line.startsWith("/")) return null;
                    String name=filename(line); int dot=name.lastIndexOf('.');
                    r.line(dot>0?name.substring(0,dot):name,dot>0?name.substring(dot+1).toUpperCase(Locale.ROOT):"");
                }
                return r;
            case "system-status/android":
                String android=after(lines,"Android "); if(android.isEmpty()) return null;
                return new ActionResult(Scene.PHONE,"Android "+android,after(lines,"Device ")).field("Patch",after(lines,"Patch ")).field("Kernel",after(lines,"Kernel "));
            case "system-status/uptime":
                m=match(".*?\\bup\\s+(.+?)(?:,\\s+\\d+ users?)?,\\s+load averages?:?\\s+(.+)",text);
                return m==null?null:new ActionResult(Scene.CLOCK,m.group(1).replaceAll(" +"," "),"").field("Load",m.group(2));
            case "system-status/memory":
                r=new ActionResult(Scene.DISK,"","Free");
                for(String line:lines) {
                    m=match("(Memory|Swap)\\s+("+NUM+") of ("+NUM+") GB free",line);
                    if(m==null) return null;
                    r.add(new Row(m.group(1),m.group(2)+" / "+m.group(3)+" GB",true,ratio(m.group(2),m.group(3))));
                    if(r.rows.size()==2) break;
                }
                return r;
            case "system-status/disk":
                m=match("\\S+\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+(\\d{1,3})%\\s+(.+)",lines[lines.length-1]);
                if(m==null || !m.group(3).matches(NUM+"[KMGT]?[Bi]*")) return null;
                r=new ActionResult(Scene.DISK,diskSize(m.group(3)),"Free").field("Total",diskSize(m.group(1))).field("Used",diskSize(m.group(2))+" · "+m.group(4)+"%");
                r.fraction=1-ratio(m.group(4),"100"); return r;
            case "system-status/thermal":
                r=new ActionResult(Scene.HEAT,"","");
                for(String line:lines) {
                    m=match("(.+?)\\s+("+NUM+" °C)",line); if(m==null) return null;
                    r.line(m.group(1),m.group(2));
                }
                return r;
            case "weather/now": case "weather/today":
                boolean now=key.endsWith("now");
                if(!now && lines.length<2) return null;
                int colon=lines[0].indexOf(": "); if(now && (colon<1 || lines.length!=1)) return null;
                String place=now?lines[0].substring(0,colon):lines[0];
                m=match("(.*?)\\s*([+\\-−]?\\d+°[CF])\\s+\\(feels (.+?)\\)(?:, (.*?), (.*))?",now?lines[0].substring(colon+2):lines[1]);
                if(m==null) return null;
                r=new ActionResult(Scene.SKY,m.group(2),place);
                String weather=m.group(1).trim();
                // wttr.in supplies the actual condition as a glyph, optionally followed by a description.
                if(!weather.isEmpty() && Character.getType(weather.codePointAt(0))==Character.OTHER_SYMBOL) {
                    int end=Character.charCount(weather.codePointAt(0));
                    if(end<weather.length() && weather.charAt(end)=='\ufe0f') end++;
                    r.symbol=weather.substring(0,end); weather=weather.substring(end).trim();
                }
                r.field("Weather",weather).field("Feels",m.group(3));
                if(m.group(4)!=null) r.field("Wind",m.group(4)).field("Humidity",m.group(5));
                if(!now) for(String field:new String[]{"Wind","Humidity","Precipitation","Pressure","UV index","Sunrise","Sunset"}) r.field(field,after(lines,field+" "));
                return r;
            case "weather/forecast":
                r=new ActionResult(Scene.SKY,"","");
                for(String line:lines) {
                    m=match("(\\d{4}-\\d{2}-\\d{2})\\s+(-?\\d+)\\.\\.(-?\\d+) °C\\s+sun ("+NUM+") h\\s+UV ("+NUM+")",line);
                    if(m==null) return null;
                    r.line(m.group(1),m.group(2)+"…"+m.group(3)+" °C\n☀ "+m.group(4)+" h · UV "+m.group(5));
                }
                return r;
            case "weather/moon":
                m=match("(.+?)\\s+day\\s+("+NUM+")",text);
                return m==null || m.group(1).codePointCount(0,m.group(1).length())>2?null:new ActionResult(Scene.MOON,m.group(1),m.group(2));
            default: return null;
        }
    }
    private static String diskSize(String value) {
        Matcher m=match("("+NUM+")([KMGT])(?:i?B)?",value);
        return m==null?value:m.group(1)+" "+m.group(2)+"B";
    }
    private static float ratio(String part,String whole) {
        double a=number(part),b=number(whole);
        if(!Double.isFinite(a) || !Double.isFinite(b) || a<0 || b<=0 || a>b) throw new NumberFormatException();
        return (float)(a/b);
    }
    private static ActionResult battery(String[] lines,boolean details) {
        String status,health,power,temp,voltage;
        float charge;
        if(details) {
            String scale=after(lines,"scale:"); charge=ratio(after(lines,"level:"),scale.isEmpty()?"100":scale);
            status=code(after(lines,"status:"),"unknown","charging","discharging","not-charging","full");
            health=code(after(lines,"health:"),"unknown","good","overheat","dead","over-voltage","failure","cold");
            power="battery";
            for(String s:lines) if(s.endsWith(" powered: true")) power=s.substring(0,s.length()-" powered: true".length());
            temp=after(lines,"temperature:"); if(!temp.isEmpty()) temp=decimal(number(temp)/10)+" °C";
            voltage=after(lines,"voltage:"); if(!voltage.isEmpty()) voltage=decimal(number(voltage)/(number(voltage)>100?1000:1))+" V";
        } else {
            String percent=after(lines,"Charge "); if(!percent.endsWith("%")) return null;
            charge=ratio(percent.substring(0,percent.length()-1),"100");
            status=after(lines,"Status "); health=after(lines,"Health "); power=after(lines,"Power ");
            temp=after(lines,"Temperature "); voltage=after(lines,"Voltage ");
        }
        ActionResult r=new ActionResult(Scene.BATTERY,Math.round(charge*100)+"%",status);
        r.fraction=charge;
        r.field("Temperature",temp).field("Voltage",voltage).field("Health",health).field("Power",power);
        if(details) {
            r.field("Technology",after(lines,"technology:"));
            String counter=after(lines,"Charge counter:"),cycles=after(lines,"cycle count:");
            if(counter.matches(NUM)) r.field("Remaining charge",decimal(number(counter)/1000)+" mAh");
            if(cycles.matches("[0-9]+")) r.field("Cycles",cycles);
        }
        return r;
    }
    private static String code(String raw,String... names) {
        if(raw.isEmpty()) return "";
        int n=Integer.parseInt(raw); return n>0 && n<=names.length?names[n-1]:raw;
    }
    private static final class Sample {
        final String label,value; final double quantity;
        Sample(String label,String value,double quantity) { this.label=label; this.value=value; this.quantity=quantity; }
    }
    private static ActionResult compare(Scene scene,List<Sample> data) {
        if(data.isEmpty()) return null;
        double max=0; for(Sample s:data) max=Math.max(max,s.quantity);
        ActionResult r=new ActionResult(scene,"","");
        for(Sample s:data) r.bar(s.label,s.value,s.quantity,max);
        return r;
    }
    private static ActionResult storage(String[] lines) {
        List<Sample> data=new ArrayList<>();
        for(String line:lines) {
            Matcher m=SIZE.matcher(line); if(!m.matches()) return null;
            String name=m.group(4),unit=m.group(3);
            if(m.group(1)!=null) name+=" · "+m.group(1);
            data.add(new Sample(name,m.group(2)+" "+(unit.equals("B")?unit:unit+"B"),number(m.group(2))*Math.pow(1024,"BKMG".indexOf(unit))));
        }
        return compare(Scene.FOLDER,data);
    }
    private static ActionResult processes(String[] lines,boolean memory,boolean summary) {
        List<Sample> data=new ArrayList<>(); int cpu=-1,command=-1;
        for(String line:lines) {
            if(summary) {
                // Toybox brackets its sorted column; e.g. S[%CPU] is two fields in a row.
                if(line.startsWith("PID ")) {
                    String[] header=line.replace("["," ").replace("]"," ").trim().split("\\s+");
                    for(int i=0;i<header.length;i++) {
                        if(header[i].contains("CPU")) cpu=i;
                        if(header[i].equals("ARGS") || header[i].equals("CMD") || header[i].equals("NAME")) command=i;
                    }
                    continue;
                }
                String[] parts=line.split("\\s+");
                if(cpu<0 || parts.length<=cpu+1 || !parts[0].matches("[0-9]+")) continue;
                String n=parts[cpu].replace("%",""); if(!n.matches(NUM)) continue;
                data.add(new Sample(command>cpu && command<parts.length?parts[command]:parts[parts.length-1],n+"%",number(n)));
            } else {
                if(line.startsWith("PID ")) continue;
                Matcher m=match("\\d+\\s+("+NUM+")%?\\s+"+(memory?"MB":"\\d+")+"\\s+(.+)",line);
                if(m==null) return null;
                data.add(new Sample(m.group(2),m.group(1)+(memory?" MB":"%"),number(m.group(1))));
            }
        }
        return compare(Scene.LOAD,data);
    }
}
