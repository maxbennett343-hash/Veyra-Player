package com.veyra.nova;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

/** Lightweight decorative overlay; one waveform per player mode. */
public final class AuroraMotionView extends PhaseMotionView {
    private static final int BARS=25;
    private final Paint shade=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int accent,secondary;
    private final float[] envelope=new float[BARS];
    private boolean playing;
    public AuroraMotionView(Context c){
        super(c,2250L,false);
        Style style=new Style(c);accent=style.accent;secondary=style.accent2;
        bar.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<BARS;i++)envelope[i]=MotionMath.envelope(i,BARS);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        if(h>0)shade.setShader(new LinearGradient(0,0,0,h,new int[]{0x00000000,0x27000000,0xB0000000},null,Shader.TileMode.CLAMP));
    }
    public void setPlaying(boolean active){
        if(playing==active)return;playing=active;setMotionActive(active);
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        int w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
        canvas.drawRect(0,0,w,h,shade);
        float step=w*.80f/(BARS-1),center=h*.68f;
        bar.setStrokeWidth(Math.max(1.5f,step*.34f));
        for(int i=0;i<BARS;i++){
            float extent=Math.max(1f,h*.26f*envelope[i]*MotionMath.oscillation(phase,i,playing));
            int c=i%4==0?secondary:accent;
            bar.setColor(Color.argb(playing?232:104,Color.red(c),Color.green(c),Color.blue(c)));
            float x=w*.10f+i*step;
            canvas.drawLine(x,center-extent,x,center+extent,bar);
        }
    }
}
