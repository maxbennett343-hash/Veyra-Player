package com.veyra.nova;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Resolution-independent media file artwork. Actual embedded artwork always takes priority. */
final class FormatArtwork extends Drawable {
    private static final int[][] PALETTES={
        {0xFF142F58,0xFF254E83,0xFF91C8FF},
        {0xFF113B36,0xFF205B4C,0xFF8EE6C0},
        {0xFF38255C,0xFF65418B,0xFFD8B8FF},
        {0xFF433019,0xFF785328,0xFFFFD395},
        {0xFF263344,0xFF41566B,0xFFC5D6EB},
        {0xFF4A2032,0xFF803953,0xFFFFBBCF}
    };
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path file=new Path(),fold=new Path(),glyph=new Path();
    private final RectF rect=new RectF();
    private final String label;
    private final int tint;
    private final Shader gradient;
    private final boolean video;
    private int alpha=255;
    private ColorFilter filter;
    FormatArtwork(String extension,boolean video){
        this.video=video;label=FormatLabel.label(extension,video);
        int[] c=PALETTES[FormatLabel.palette(extension,video)];
        tint=c[2];gradient=new LinearGradient(0,0,100,100,c[1],c[0],Shader.TileMode.CLAMP);
        file.moveTo(27,12);file.lineTo(59,12);file.lineTo(76,29);file.lineTo(76,78);
        file.quadTo(76,85,69,85);file.lineTo(31,85);file.quadTo(24,85,24,78);file.lineTo(24,19);file.quadTo(24,12,27,12);file.close();
        fold.moveTo(59,13);fold.lineTo(59,29);fold.lineTo(75,29);
        if(video){glyph.moveTo(44,37);glyph.lineTo(61,47);glyph.lineTo(44,57);glyph.close();}
        else{glyph.moveTo(48,35);glyph.lineTo(64,31);glyph.lineTo(64,50);
            glyph.cubicTo(64,59,48,61,48,53);glyph.cubicTo(48,48,55,46,59,47);
            glyph.lineTo(59,38);glyph.lineTo(53,40);glyph.lineTo(53,57);
            glyph.cubicTo(53,65,37,67,37,59);glyph.cubicTo(37,54,43,52,48,53);glyph.close();}
    }
    @Override public int getIntrinsicWidth(){return 128;}
    @Override public int getIntrinsicHeight(){return 128;}
    @Override public void draw(Canvas canvas){
        Rect b=getBounds();if(b.isEmpty())return;
        int save=canvas.save();
        canvas.translate(b.left,b.top);canvas.scale(b.width()/100f,b.height()/100f);
        p.setColorFilter(filter);p.setAlpha(alpha);p.setStyle(Paint.Style.FILL);p.setShader(gradient);
        rect.set(0,0,100,100);canvas.drawRoundRect(rect,17,17,p);p.setShader(null);
        p.setColor(0x20FFFFFF);p.setAlpha(alpha*32/255);canvas.drawPath(file,p);
        p.setColor(tint);p.setAlpha(alpha*205/255);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);
        p.setStrokeJoin(Paint.Join.ROUND);canvas.drawPath(file,p);canvas.drawPath(fold,p);
        p.setStyle(Paint.Style.FILL);p.setAlpha(alpha);canvas.drawPath(glyph,p);
        p.setColor(0xA0000000);p.setAlpha(alpha*160/255);rect.set(18,68,82,91);canvas.drawRoundRect(rect,6,6,p);
        p.setColor(Color.WHITE);p.setAlpha(alpha);p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextSize(label.length()>4?12:15);
        canvas.drawText(label,50,85,p);canvas.restoreToCount(save);
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter f){filter=f;invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
