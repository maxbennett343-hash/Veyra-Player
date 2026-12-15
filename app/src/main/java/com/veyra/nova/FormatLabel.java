package com.veyra.nova;
import java.util.Locale;
final class FormatLabel {
    private FormatLabel(){}
    static String label(String raw,boolean video){
        String s=raw==null?"":raw.trim().toUpperCase(Locale.ROOT);
        if(s.isEmpty()||"OTHER".equals(s)||s.length()>5)return video?"VIDEO":"AUDIO";
        for(int i=0;i<s.length();i++){char c=s.charAt(i);if(!(c>='A'&&c<='Z')&&!(c>='0'&&c<='9'))return video?"VIDEO":"AUDIO";}
        return s;
    }
    static int palette(String raw,boolean video){
        if(video)return 5;
        switch(label(raw,false)){
            case "MP3":return 0;
            case "FLAC":case "ALAC":case "WAV":case "AIFF":return 1;
            case "M4A":case "AAC":case "M4B":return 2;
            case "OPUS":case "OGG":case "OGA":return 3;
            default:return 4;
        }
    }
}
