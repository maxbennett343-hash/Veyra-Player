package com.veyra.nova;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** One lifecycle-aware animation clock per visible, active effect. */
abstract class PhaseMotionView extends View {
    private final long basePeriod;
    private final boolean ambient;
    private final Prefs motionPrefs;
    private ValueAnimator animator;
    private boolean motionActive;
    private long lastFrame;
    protected float phase;
    PhaseMotionView(Context context,long period,boolean ambient){
        super(context);
        basePeriod=period;this.ambient=ambient;motionPrefs=new Prefs(context);
    }
    protected final void setMotionActive(boolean active){
        if(motionActive==active)return;
        motionActive=active;syncMotion();invalidate();
    }
    private void stopMotion(){
        if(animator!=null){animator.cancel();animator.removeAllUpdateListeners();animator=null;}
    }
    private void syncMotion(){
        if(motionPrefs==null)return;
        boolean enabled=motionPrefs.animation() && ValueAnimator.areAnimatorsEnabled();
        boolean visible=isShown() && getWindowVisibility()==VISIBLE;
        if(!MotionMath.canAnimate(motionActive,isAttachedToWindow(),visible,enabled)){
            stopMotion();return;
        }
        if(animator!=null)return;
        ActivityManager am=(ActivityManager)getContext().getSystemService(Context.ACTIVITY_SERVICE);
        PowerManager pm=(PowerManager)getContext().getSystemService(Context.POWER_SERVICE);
        int interval=MotionMath.frameInterval(am!=null&&am.isLowRamDevice(),pm!=null&&pm.isPowerSaveMode(),ambient);
        float start=phase%MotionMath.TWO_PI;
        animator=ValueAnimator.ofFloat(start,start+MotionMath.TWO_PI);
        animator.setDuration(MotionMath.period(basePeriod,motionPrefs.number("motion_speed",100)));
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        lastFrame=0;
        animator.addUpdateListener(a->{
            long now=SystemClock.uptimeMillis();
            if(now-lastFrame>=interval){lastFrame=now;phase=(Float)a.getAnimatedValue();invalidate();}
        });
        animator.start();
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();syncMotion();}
    @Override protected void onDetachedFromWindow(){stopMotion();super.onDetachedFromWindow();}
    @Override public void onVisibilityAggregated(boolean visible){super.onVisibilityAggregated(visible);if(visible)syncMotion();else stopMotion();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE)syncMotion();else stopMotion();}
}
