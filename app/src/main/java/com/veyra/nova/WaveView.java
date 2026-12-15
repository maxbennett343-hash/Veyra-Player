package com.veyra.nova;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

/** Decorative waveform. It does not record audio or claim frequency analysis. */
public class WaveView extends PhaseMotionView {
    private static final int BARS=36;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Style style;
    private final float[] envelope=new float[BARS];
    private boolean playing;
    public WaveView(Context c){
        super(c,2100L,false);style=new Style(c);p.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<BARS;i++)envelope[i]=MotionMath.envelope(i,BARS);
    }
    public void setPlaying(boolean active){
        if(playing==active)return;
        playing=active;setMotionActive(active);
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        int w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
        float center=h*0.5f,step=w/(float)(BARS+1);
        p.setStrokeWidth(Math.max(1f,step*.42f));
        for(int i=0;i<BARS;i++){
            float extent=Math.max(0.7f,h*.39f*envelope[i]*MotionMath.oscillation(phase,i,playing));
            p.setColor(i%4==0?style.accent2:style.accent);
            p.setAlpha(playing?232:126);
            float x=step*(i+1);
            canvas.drawLine(x,center-extent,x,center+extent,p);
        }
    }
}
