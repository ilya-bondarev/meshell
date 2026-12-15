package services.voice;

import java.util.regex.Pattern;

/** Limits of a single foreground capture. Raw PCM never enters the chat store. */
public final class VoiceRules {
    private VoiceRules() { }
    public static final int MIN_MS=500, MAX_MS=120_000, MAX_BYTES=640*1024, BIT_RATE=32_000;
    public static final int RECOGNITION_MS=60_000, RESPONSE_MS=10_000, UNDO_MS=2_000;
    public static final int HOLD_MS=150, DECODE_MS=120_000;
    /** Signed drag progress in [-1,1]. On an ambiguous diagonal prefer discard over locking the mic. */
    public static float drag(float leftDp,float upDp) {
        float discard=Math.min(1,Math.max(0,leftDp)/68f);
        float lock=Math.min(1,Math.max(0,upDp)/60f);
        return discard>=lock?-discard:lock;
    }
    public static boolean usable(long ms,long bytes) {
        return ms>=MIN_MS && ms<=MAX_MS+1000 && bytes>0 && bytes<=MAX_BYTES;
    }
    public static int cost(int ms) { return 32+(Math.min(MAX_MS+1000,Math.max(0,ms))+99)/100; }
    public static float level(float db) { return Math.max(0f,Math.min(1f,(db+2)/12)); }

    // Compile only when an answer is first spoken, not per line or during app startup.
    private static final class Speech {
        static final Pattern LINK=Pattern.compile("!?\\[([^\\]\\n]{0,250})\\]\\([^)]*\\)");
        static final Pattern MARK=Pattern.compile("https?://\\S+|^[#>• -]+|[*`|]");
        static final Pattern SPACE=Pattern.compile("\\s+");
    }
    /** Bound work before parsing; keep code blocks and link targets out of spoken answers. */
    public static String spoken(String text,int offset,String more) {
        final int limit=3000;
        StringBuilder out=new StringBuilder(); String fence=null;
        int start=Math.min(text.length(),Math.max(0,offset));
        boolean clipped=text.length()-start>limit*2;
        String sample=text.substring(start,clipped?start+limit*2:text.length());
        for(String line:sample.split("\n")) {
            String part=line.trim();
            if(fence!=null) { if(part.startsWith(fence)) fence=null; continue; }
            if(part.startsWith("```") || part.startsWith("~~~")) { fence=part.substring(0,3); continue; }
            if(part.isEmpty()) continue;
            part=Speech.LINK.matcher(part).replaceAll("$1");
            part=Speech.MARK.matcher(part).replaceAll(" ");
            part=Speech.SPACE.matcher(part).replaceAll(" ").trim();
            if(!part.isEmpty()) out.append(part).append('\n');
            if(out.length()>limit) { clipped=true; break; }
        }
        if(out.length()>limit) {
            int end=out.lastIndexOf(" ",limit);
            out.setLength(end>limit/2?end:Character.isHighSurrogate(out.charAt(limit-1))?limit-1:limit);
        }
        if(clipped || out.length()==0) out.append("\n").append(more);
        return out.toString().trim();
    }
}
