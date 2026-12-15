package com.veyra.nova;

/** Pure brightness policy. -1 means Android controls brightness; manual minimum prevents black screen. */
public final class VideoBrightness {
    private VideoBrightness(){}
    public static int manual(int percent){return Math.max(2,Math.min(100,percent));}
    public static int normalize(int percent){return percent<0?-1:manual(percent);}
    public static float windowValue(int percent,boolean pip){int value=normalize(percent);return pip||value<0?-1f:value/100f;}
}
