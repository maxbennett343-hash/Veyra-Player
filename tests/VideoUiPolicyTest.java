package com.veyra.nova;
public final class VideoUiPolicyTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        for(int w=200;w<=1200;w++){check(VideoUiPolicy.primary(w)+2*VideoUiPolicy.skip(w)+2*VideoUiPolicy.gap(w)<=w);}
        check(VideoUiPolicy.progress(0,100)==0);check(VideoUiPolicy.progress(50,100)==500);
        check(VideoUiPolicy.progress(500,100)==1000);check(VideoUiPolicy.progress(-1,100)==0);
        check(VideoUiPolicy.progress(100,0)==0);check(VideoUiPolicy.progress(Long.MAX_VALUE,Long.MAX_VALUE)==1000);
        check(VideoUiPolicy.previewHeight(320,800,16f/9f)==180);
        check(VideoUiPolicy.previewHeight(320,800,9f/16f)==416);
        check(VideoUiPolicy.previewHeight(320,800,Float.NaN)==180);
        System.out.println("PASS: centered transport geometry, progress, preview sizing");
    }
}
