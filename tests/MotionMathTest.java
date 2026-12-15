package com.veyra.nova;
public final class MotionMathTest {
    private static int checks;
    private static void check(boolean ok){checks++;if(!ok)throw new AssertionError("check "+checks);}
    public static void main(String[] args){
        for(int mask=0;mask<16;mask++){
            check(MotionMath.canAnimate((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0)==(mask==15));
        }
        check(MotionMath.frameInterval(false,false,false)==16);
        check(MotionMath.frameInterval(true,false,false)==33);
        check(MotionMath.frameInterval(false,true,false)==33);
        check(MotionMath.frameInterval(false,false,true)==60);
        for(int w=240;w<=1000;w++){
            int side=MotionMath.sideControl(w),main=MotionMath.mainControl(w);
            check(side>=28&&side<=50);check(main+4*side+26<=w);
            check(MotionMath.transportMain(w)+2*MotionMath.transportSkip(w)+2*MotionMath.transportSpacing(w)+8<=w);
        }
        for(int i=0;i<36;i++){
            float env=MotionMath.envelope(i,36);
            check(env>=0f&&env<=1f);
            for(int j=0;j<100;j++){
                float a=MotionMath.oscillation(j*MotionMath.TWO_PI/100,i,true);
                check(a>=0.17f&&a<=1.001f);
            }
            check(MotionMath.oscillation(0,i,false)==.20f);
        }
        check(MotionMath.period(2000,100)==2000);
        check(MotionMath.period(2000,0)==5000);
        check(MotionMath.period(2000,200)==1000);
        System.out.println("PASS: "+checks+" assertions (motion lifecycle, layout and waveform)");
    }
}
