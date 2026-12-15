package services.voice;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** One model serves several languages. Pin the exact gzip Git objects, not a moving catalogue. */
public final class SpeechPack {
    public static final String SOURCE="https://raw.githubusercontent.com/dkaraush/tinyasr/70dc7786290e6481693242ab9f296b6e446576e1/models/";
    public static final SpeechPack VAD=new SpeechPack("silero_vad.onnx",1936861,2204103,"a7c248644718ed29544de783889463a292995045","");
    public static final List<SpeechPack> ALL=Collections.unmodifiableList(Arrays.asList(
        new SpeechPack("en-ru-uk.tzf",33400935,38257705,"b3c9fc7d8f0270eaeae847dfb85d43e81450308f","ru en uk"),
        new SpeechPack("en-es-it-pt.tzf",32201841,36923569,"fa7fd4dd5521159511303a93b307cef17dfbd7b7","es it pt en"),
        new SpeechPack("fr-de.tzf",32274593,37013290,"12ade73014b8d33d2b7b12fa23b8e8fd5e9180e0","fr de"),
        new SpeechPack("tr-az.tzf",31313514,37020527,"1aaa2c366bd33dc6d269f126d5704a2b4aecc2c7","tr az"),
        new SpeechPack("pl-cs-sk.tzf",31813790,39697123,"793fdfaa21522e330f0e2d62b8bd8154be4d40df","pl cs sk"),
        new SpeechPack("bg-sr-hr-bs-sl-mk.tzf",36792926,41178617,"b9ac452fb4267758da0232cb4420d6fa2fa7e804","bg sr sr_latn hr bs sl mk"),
        new SpeechPack("uz.tzf",34192850,39151265,"c401f86636f691edb358866ac1deafed68cc812f","uz-Latn uz-Cyrl en"),
        new SpeechPack("zh.tzf",37248441,49852403,"ba43ae0609a817720c61a403bf7f7dd3039740b4","zh-Hans zh-Hant"),
        new SpeechPack("ar.tzf",31288207,47732701,"e5b5af55e1ffcb6a8810ac80c3f84070c519e02d","ar"),
        new SpeechPack("en-fa.tzf",30111631,34619127,"7e05ada18689b74815f301c02157c898bbd855a5","fa en"),
        new SpeechPack("en-km.tzf",30127841,34618350,"d27d2c9df9ecf6fdb60a7a4f5a08e22a402c2264","km en"),
        new SpeechPack("hi-mr-ur.tzf",31845599,42916681,"27176a4e7ca0cb5f1b4fe709a5c60c257c372aeb","hi mr ur"),
        new SpeechPack("id-ms.tzf",31307751,37020915,"e62b09365ba24bfeb475a8704dd6c37104669bf6","id ms")
    ));
    public final String file,blob;
    public final int compressed,bytes;
    public final List<String> languages;
    private SpeechPack(String file,int compressed,int bytes,String blob,String codes) {
        this.file=file; this.compressed=compressed; this.bytes=bytes; this.blob=blob;
        languages=Collections.unmodifiableList(Arrays.asList(codes.split(" ")));
    }
    public String choice(String code) {
        if(!languages.contains(code)) throw new IllegalArgumentException();
        return file+":"+code;
    }
    public String preferred(String code) { return languages.contains(code)?code:languages.get(0); }
    public static SpeechPack find(String choice) {
        for(SpeechPack pack:ALL) for(String code:pack.languages) if(pack.choice(code).equals(choice)) return pack;
        return null;
    }
    public static String code(String choice) { return choice.substring(choice.indexOf(':')+1); }
    public int downloadBytes(boolean shared) { return compressed+(shared?0:VAD.compressed); }
    public int installedBytes() { return bytes+VAD.bytes; }
}
