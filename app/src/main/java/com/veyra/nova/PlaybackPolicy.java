package com.veyra.nova;

/** Pure lifecycle policy, isolated from Android for repeatable tests. */
public final class PlaybackPolicy {
    private PlaybackPolicy(){}
    public enum Exit { KEEP, PAUSE, STOP }
    public static boolean pauseMusic(boolean lastScreenHidden,boolean pausePreference){return lastScreenHidden&&pausePreference;}
    public static Exit videoExit(boolean finishing,boolean configurationChange,boolean pip,boolean pausePreference){
        if(finishing&&!configurationChange)return Exit.STOP;
        if(configurationChange||pip)return Exit.KEEP;
        return pausePreference?Exit.PAUSE:Exit.KEEP;
    }
    public static boolean autoPip(boolean playing,boolean pausePreference,boolean pipEnabled,boolean alreadyPip){return playing&&!pausePreference&&pipEnabled&&!alreadyPip;}
}
