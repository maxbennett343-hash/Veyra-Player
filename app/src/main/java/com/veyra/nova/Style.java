package com.veyra.nova;

import android.app.Activity;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;

/** Dependency-free, adaptive design system for Veyra. */
public final class Style {
    public final int bg,card,raised,text,sub,accent,accent2,border,onAccent;
    public final boolean dark;
    private final Context context;
    private final Prefs prefs;
    private final int panelAlpha;
    private static final int[][] PALETTE={
        {0xFF69B5FF,0xFF7381E8},{0xFFAF78FF,0xFF6D5DFB},{0xFFFF6B9F,0xFF9B67FF},
        {0xFF49E8B8,0xFF16AABF},{0xFFFFCB65,0xFFFF855E},
        {0xFFFF5678,0xFFBD2860},{0xFF6C8BFF,0xFF3F40C6},{0xFFB6DBF4,0xFF6598C4}
    };
    public Style(Context c){
        context=c;prefs=new Prefs(c);dark=prefs.dark();
        int transparency=Math.max(20,Math.min(70,prefs.number("glass_transparency",48)));
        panelAlpha=prefs.bool("glass_enabled",true)?Math.round(255f*(100-transparency)/100f):255;
        int[] cs=PALETTE[prefs.accent()];accent=cs[0];accent2=cs[1];
        onAccent=Color.luminance(accent)>0.21?0xFF0A1423:Color.WHITE;
        boolean amoled=prefs.themeMode()==2;
        bg=amoled?0xFF000000:dark?0xFF10141C:0xFFF7F8FB;
        card=amoled?0xFF121317:dark?0xFF1E2633:0xFFFFFFFF;
        raised=amoled?0xFF24252B:dark?0xFF303C4F:0xFFE5EAF3;
        text=dark?0xFFF2F6FF:0xFF162034;
        sub=dark?0xFFB7C4D8:0xFF526176;
        border=amoled?0xFF34343B:dark?0xFF3B495E:0xFFD6DFEA;
    }
    public int dp(int px){return (int)(context.getResources().getDisplayMetrics().density*px+0.5f);}
    public GradientDrawable solid(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    public GradientDrawable shape(int color,int radius){
        GradientDrawable g=new GradientDrawable();
        if ((color==card || color==raised) && panelAlpha<255) {
            color=Color.argb(panelAlpha,Color.red(color),Color.green(color),Color.blue(color));
        }
        g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    /** Opaque, softly illuminated background. Translucent cards remain readable over it. */
    public GradientDrawable surface(){
        int blend=dark?11:7;
        int glow=Color.rgb(
            (Color.red(bg)*(100-blend)+Color.red(accent)*blend)/100,
            (Color.green(bg)*(100-blend)+Color.green(accent)*blend)/100,
            (Color.blue(bg)*(100-blend)+Color.blue(accent)*blend)/100);
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{bg,glow,bg});
    }
    public GradientDrawable outlined(int color,int radius){
        GradientDrawable g=shape(color,radius);
        int outline=panelAlpha==255?border:Color.argb(110,Color.red(border),Color.green(border),Color.blue(border));
        g.setStroke(dp(1),outline);return g;
    }
    /** Use behind any Activity content to make real panel alpha visibly meaningful. */
    public FrameLayout screen(View content){
        FrameLayout layout=new FrameLayout(context);
        layout.addView(new AmbientBackdropView(context),new FrameLayout.LayoutParams(-1,-1));
        layout.addView(content,new FrameLayout.LayoutParams(-1,-1));
        return layout;
    }
    public GradientDrawable gradient(int radius){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{accent2,accent});
        g.setCornerRadius(dp(radius));return g;
    }
    public void applyFont(TextView tv,float size,boolean bold){
        String[] families={"sans-serif","sans-serif-medium","sans-serif-condensed","sans-serif-light","serif","monospace"};
        int choice=Math.max(0,Math.min(families.length-1,prefs.number("font_family",0)));
        String family=families[choice];if(choice==0&&bold)family="sans-serif-medium";
        tv.setTypeface(Typeface.create(family,bold&&choice!=0?Typeface.BOLD:Typeface.NORMAL));
        tv.setTextSize(size*Math.max(85,Math.min(120,prefs.number("font_scale",100)))/100f);
    }
    public TextView text(String text,float size,boolean bold){TextView tv=new TextView(context);tv.setText(text);applyFont(tv,size,bold);tv.setTextColor(this.text);tv.setGravity(Gravity.CENTER_VERTICAL);return tv;}
    public TextView muted(String value,float size){TextView tv=text(value,size,false);tv.setTextColor(sub);return tv;}
    public TextView action(String name){TextView tv=text(name,14,true);tv.setGravity(Gravity.CENTER);
        tv.setBackground(touch(shape(raised,12)));tv.setPadding(dp(13),dp(12),dp(13),dp(12));tv.setMinHeight(dp(52));pressMotion(tv);return tv;}
    public TextView primary(String label){TextView tv=action(label);tv.setBackground(touch(shape(accent,13)));
        tv.setTextColor(onAccent);tv.setElevation(dp(1));return tv;}
    public View iconButton(int drawable){
        FrameLayout frame=new FrameLayout(context);
        frame.setBackground(flatRipple(24));
        ImageView icon=new ImageView(context);
        icon(icon,drawable);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setColorFilter(accent);
        FrameLayout.LayoutParams layout=new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.CENTER);
        frame.addView(icon,layout);
        frame.setLayoutParams(new LinearLayout.LayoutParams(dp(52),dp(52)));
        frame.setMinimumWidth(dp(52));frame.setMinimumHeight(dp(52));frame.setFocusable(true);pressMotion(frame);
        return frame;
    }
    public LinearLayout vertical(){LinearLayout l=new LinearLayout(context);l.setOrientation(LinearLayout.VERTICAL);return l;}
    public LinearLayout horizontal(){LinearLayout l=new LinearLayout(context);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    public void gap(LinearLayout parent,int pixels){View spacer=new View(context);parent.addView(spacer,new LinearLayout.LayoutParams(1,dp(pixels)));}
    public LinearLayout panel(int padding){LinearLayout l=vertical();l.setPadding(dp(padding),dp(padding),dp(padding),dp(padding));l.setBackground(outlined(card,15));return l;}
    public LinearLayout.LayoutParams wide(int bottom){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(bottom);return lp;}
    public void insets(View root){
        if(Build.VERSION.SDK_INT>=35){
            final int left=root.getPaddingLeft(),top=root.getPaddingTop(),right=root.getPaddingRight(),bottom=root.getPaddingBottom();
            root.setOnApplyWindowInsetsListener((v,ins)->{
                android.graphics.Insets bars=ins.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(left+bars.left,top+bars.top,right+bars.right,bottom+bars.bottom);return ins;
            });
            root.requestApplyInsets();
        }
    }
    public void window(Activity a){a.getWindow().setStatusBarColor(bg);a.getWindow().setNavigationBarColor(bg);
        if(!dark)a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        else a.getWindow().getDecorView().setSystemUiVisibility(0);
    }
    public boolean motionEnabled(){return prefs.animation()&&ValueAnimator.areAnimatorsEnabled();}
    public void appear(View v){
        v.animate().cancel();v.setAlpha(1f);v.setTranslationY(0);
        if(!motionEnabled())return;
        v.setAlpha(0f);v.setTranslationY(dp(6));
        v.animate().alpha(1f).translationY(0).setDuration(210).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }
    /** Scale feedback without consuming touch or interfering with click/accessibility events. */
    public void pressMotion(View v){
        if(!motionEnabled())return;
        StateListAnimator states=new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_enabled},scaleMotion(v,.96f,90));
        states.addState(new int[]{},scaleMotion(v,1f,145));
        v.setStateListAnimator(states);
    }
    private AnimatorSet scaleMotion(View v,float value,long duration){
        AnimatorSet set=new AnimatorSet();
        set.playTogether(ObjectAnimator.ofFloat(v,View.SCALE_X,value),ObjectAnimator.ofFloat(v,View.SCALE_Y,value));
        set.setDuration(duration);return set;
    }
    public static void icon(ImageView image,int resource){
        if(!Integer.valueOf(resource).equals(image.getTag())){image.setImageResource(resource);image.setTag(resource);}
    }
    public static void label(TextView view,CharSequence value){
        if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);
    }
    /** Material-like touch ripple. All assets are native and work offline. */
    public android.graphics.drawable.Drawable touch(android.graphics.drawable.Drawable base){
        return new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(dark?0x26FFFFFF:0x22000000),base,null);
    }
    public static int iconSize(int size){return size>=76?44:size>=64?37:size>=52?32:size>=44?30:Math.max(20,size-10);}
    public android.graphics.drawable.Drawable flatRipple(int radius){
        return new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(dark?0x28FFFFFF:0x20000000),null,solid(Color.WHITE,radius));
    }
    public void actionIcon(TextView button,int resource){
        android.graphics.drawable.Drawable icon=context.getDrawable(resource);
        if(icon==null)return;
        icon=icon.mutate();icon.setTint(button.getCurrentTextColor());
        icon.setBounds(0,0,dp(22),dp(22));
        button.setCompoundDrawablePadding(dp(7));
        button.setCompoundDrawablesRelative(icon,null,null,null);
    }
    public void motionIcon(ImageView image,int resource){
        if(Integer.valueOf(resource).equals(image.getTag()))return;
        icon(image,resource);
        image.animate().cancel();image.setScaleX(1f);image.setScaleY(1f);
        if(motionEnabled()&&image.isShown()){
            image.setScaleX(.83f);image.setScaleY(.83f);
            image.animate().scaleX(1f).scaleY(1f).setDuration(180)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }
    public FrameLayout iconCircle(int resource,int size,boolean emphasized){
        FrameLayout box=new FrameLayout(context);
        box.setBackground(touch(emphasized?solid(accent,Math.min(28,size/2)):shape(raised,Math.min(18,size/2))));
        ImageView icon=new ImageView(context);icon(icon,resource);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setColorFilter(emphasized?onAccent:text);
        FrameLayout.LayoutParams iconLp=new FrameLayout.LayoutParams(dp(iconSize(size)),dp(iconSize(size)),Gravity.CENTER);
        box.addView(icon,iconLp);
        box.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));
        box.setFocusable(true);box.setClickable(true);pressMotion(box);return box;
    }
    public TextView pill(String label,boolean subtle){
        TextView item=text(label,14,true);item.setGravity(Gravity.CENTER);
        item.setPadding(dp(17),dp(13),dp(17),dp(13));
        item.setBackground(touch(subtle?shape(card,14):shape(accent,14)));
        if(!subtle)item.setTextColor(onAccent);
        item.setMinHeight(dp(48));pressMotion(item);
        return item;
    }
    public GradientDrawable raisedPanel(int radius){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{
                Color.argb(panelAlpha,Color.red(card),Color.green(card),Color.blue(card)),
                Color.argb(panelAlpha,Color.red(raised),Color.green(raised),Color.blue(raised))});
        g.setCornerRadius(dp(radius));return g;
    }
    public void tint(Switch s){int[][] states={{android.R.attr.state_checked},{}};
        s.setThumbTintList(new ColorStateList(states,new int[]{Color.WHITE,sub}));
        s.setTrackTintList(new ColorStateList(states,new int[]{accent,dark?0xFF465266:0xFFB4C0D0}));
        s.setSplitTrack(false);s.setSwitchMinWidth(dp(48));s.setMinimumHeight(dp(48));}
}
