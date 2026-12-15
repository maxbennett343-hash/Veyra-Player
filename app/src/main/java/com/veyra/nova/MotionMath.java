package com.veyra.nova;

/** Deterministic motion/layout calculations; no dependency on Android. */
final class MotionMath {
    static final float TWO_PI=(float)(Math.PI*2);
    private MotionMath() {}
    static boolean canAnimate(boolean active, boolean attached, boolean shown, boolean enabled){
        return active && attached && shown && enabled;
    }
    static int frameInterval(boolean lowRam, boolean powerSave, boolean ambient){
        return ambient ? 60 : (lowRam || powerSave ? 33 : 16);
    }
    static long period(long base, int speed){
        return Math.max(100L,Math.round(base*100.0/Math.max(40,Math.min(200,speed))));
    }
    static float envelope(int index,int count){
        if(count<2)return 1f;
        double t=Math.max(0,Math.min(count-1,index))/(double)(count-1);
        return (float)Math.pow(Math.max(0,Math.sin(Math.PI*t)),0.65);
    }
    static float oscillation(float phase,int index,boolean playing){
        if(!playing)return 0.20f;
        double a=Math.sin(phase+index*0.43);
        double b=Math.sin(phase*2-index*0.19);
        return (float)(0.18+0.82*Math.min(1.0,Math.abs(a*0.74+b*0.26)));
    }
    static int transportMain(int availableDp){return availableDp>=280?88:availableDp>=240?76:64;}
    static int transportSkip(int availableDp){return availableDp>=280?68:availableDp>=240?60:48;}
    static int transportSpacing(int availableDp){return availableDp>=280?16:availableDp>=240?10:6;}
    static int mainControl(int availableDp){return availableDp>=300?68:availableDp>=276?60:56;}
    static int sideControl(int availableDp){
        return Math.max(28,Math.min(50,(availableDp-mainControl(availableDp)-26)/4));
    }
}
