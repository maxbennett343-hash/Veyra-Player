package com.veyra.nova;
final class VideoUiPolicy {
    private VideoUiPolicy(){}
    static int primary(int width){return width>=300?80:width>=240?72:64;}
    static int skip(int width){return width>=300?60:width>=240?56:48;}
    static int gap(int width){return width>=300?20:width>=240?14:8;}
    static int progress(long position,long duration){
        if(duration<=0)return 0;
        return (int)Math.round(1000d*Math.max(0,Math.min(position,duration))/duration);
    }
    static int previewHeight(int width,int height,float aspect){
        if(width<=0)return 0;
        if(!Float.isFinite(aspect)||aspect<=0)aspect=16f/9f;
        int max=Math.max(100,Math.min(460,Math.round(height*.52f)));
        return Math.max(100,Math.min(max,Math.round(width/aspect)));
    }
}
