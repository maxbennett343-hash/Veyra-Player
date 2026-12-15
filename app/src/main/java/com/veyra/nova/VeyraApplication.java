package com.veyra.nova;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/** Distinguishes leaving the app from moving among Veyra's own screens. */
public final class VeyraApplication extends Application implements Application.ActivityLifecycleCallbacks {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private int started=0;
    private final Runnable backgroundCheck=()->{
        if(PlaybackPolicy.pauseMusic(started==0,new Prefs(this).bool("pause_on_background",false))) {
            PlaybackService.pauseForBackground();
        }
    };
    @Override public void onCreate(){super.onCreate();registerActivityLifecycleCallbacks(this);}
    @Override public void onActivityStarted(Activity activity){started++;handler.removeCallbacks(backgroundCheck);}
    @Override public void onActivityStopped(Activity activity){
        started=Math.max(0,started-1);
        if(started==0)handler.postDelayed(backgroundCheck,350);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityResumed(Activity a){}
    @Override public void onActivityPaused(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
    @Override public void onActivityDestroyed(Activity a){}
}
