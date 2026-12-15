package com.veyra.nova;

import android.content.Context;
import android.media.MediaPlayer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;

/** Optional system audio effects. Hardware/device support is not guaranteed. */
final class AudioFx {
    private Equalizer eq;
    private BassBoost bass;
    AudioFx(Context context,MediaPlayer player){
        try{eq=new Equalizer(0,player.getAudioSessionId());}catch(Exception ignored){}
        try{bass=new BassBoost(0,player.getAudioSessionId());}catch(Exception ignored){}
        apply(new Prefs(context));
    }
    void apply(Prefs p){
        boolean eqEnabled=p.bool("eq_enabled",false);
        int preset=Math.max(0,Math.min(4,p.number("eq_preset",0)));
        int quality=p.soundQuality();
        if(eq!=null)try{
            short[] range=eq.getBandLevelRange();
            short min=range[0],max=range[1];
            float[][] userCurves={{0f,0f,0f,0f,0f},{0.85f,0.55f,0f,-0.2f,-0.3f},
                {-0.2f,0.1f,0.7f,0.55f,0f},{-0.2f,0.0f,0.2f,0.6f,0.8f},
                {0.3f,0.2f,0f,-0.25f,-0.35f}};
            float[][] qualityCurves={{0f,0f,0f,0f,0f},{0.05f,0.03f,0f,0.02f,0.03f},
                {0.12f,0.08f,0.02f,0.06f,0.08f},{0.22f,0.14f,0.06f,0.12f,0.16f}};
            float[] curve=eqEnabled?userCurves[preset]:qualityCurves[quality];
            short bands=eq.getNumberOfBands();
            for(short i=0;i<bands;i++){
                int id=bands<=1?2:Math.min(4,Math.round((i/(float)(bands-1))*4f));
                float u=curve[id];
                short level=(short)(u>=0?Math.round(max*u):Math.round(-min*u));
                eq.setBandLevel(i,(short)Math.max(min,Math.min(max,level)));
            }
            eq.setEnabled(eqEnabled || quality>0);
        }catch(Exception ignored){}
        if(bass!=null)try{
            short strength=(short)(eqEnabled && preset==1?500:(quality==3?420:quality==2?260:quality==1?120:0));
            if(bass.getStrengthSupported())bass.setStrength(strength);
            bass.setEnabled(eqEnabled || quality>0);
        }catch(Exception ignored){}
    }
    void release(){try{if(eq!=null)eq.release();}catch(Exception ignored){}try{if(bass!=null)bass.release();}catch(Exception ignored){}
        eq=null;bass=null;}
}
