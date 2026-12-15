package com.veyra.nova;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Color glows sit BEHIND alpha-blended panels. No images, blur services, or network. */
public final class AmbientBackdropView extends PhaseMotionView {
    private final Style style;
    private final boolean glass;
    private final Paint blue=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint secondary=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lower=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float radius;

    public AmbientBackdropView(Context context) {
        super(context,12000L,true);
        style=new Style(context);
        glass=new Prefs(context).bool("glass_enabled",true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setMotionActive(glass);
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        radius=Math.max(w,h)*0.52f;
        if(radius<=0)return;
        // Soft light on light themes; blue-violet glows on dark/AMOLED backgrounds.
        int a=style.dark?96:39;
        blue.setShader(new RadialGradient(w*.82f,h*.18f,radius,
            new int[]{withAlpha(style.accent,a),withAlpha(style.accent,0)},null,Shader.TileMode.CLAMP));
        secondary.setShader(new RadialGradient(w*.04f,h*.61f,radius*.88f,
            new int[]{withAlpha(style.accent2,style.dark?94:31),withAlpha(style.accent2,0)},null,Shader.TileMode.CLAMP));
        lower.setShader(new RadialGradient(w*.78f,h*.92f,radius*.8f,
            new int[]{withAlpha(style.accent,style.dark?40:24),withAlpha(style.accent,0)},null,Shader.TileMode.CLAMP));
    }
    private static int withAlpha(int color,int alpha){
        return Color.argb(alpha,Color.red(color),Color.green(color),Color.blue(color));
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        canvas.drawColor(style.bg);
        if(!glass||radius<=0) return;
        int w=getWidth(),h=getHeight();
        canvas.save();canvas.translate((float)Math.sin(phase)*w*.035f,0);
        canvas.drawCircle(w*.82f,h*.18f,radius,blue);
        canvas.restore();
        canvas.save();canvas.translate((float)Math.cos(phase)*w*.025f,0);
        canvas.drawCircle(w*.04f,h*.61f,radius*.88f,secondary);
        canvas.restore();
        canvas.drawCircle(w*.78f,h*.92f,radius*.8f,lower);
    }
}
