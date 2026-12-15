package com.veyra.nova;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.MediaMetadataRetriever;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.*;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Owns video independently of the Activity and its rendering surface. All player calls use the main thread. */
public final class VideoPlaybackService extends Service {
    private static final String CHANNEL="veyra_video_playback";
    private static final int NOTICE=2201;
    static final String OPEN="com.veyra.nova.VIDEO_OPEN", TOGGLE="com.veyra.nova.VIDEO_TOGGLE",
        BACK="com.veyra.nova.VIDEO_BACK", FORWARD="com.veyra.nova.VIDEO_FORWARD", STOP="com.veyra.nova.VIDEO_STOP";
    private static VideoPlaybackService active;
    private static String pendingSource="";
    private static PlaybackPolicy.Exit pendingExit=PlaybackPolicy.Exit.KEEP;
    // Covers a very fast Home/Back press before the asynchronous bind callback arrives.
    static void screenVisible(String uri){if(uri.equals(pendingSource)){pendingSource="";pendingExit=PlaybackPolicy.Exit.KEEP;}}
    static void screenExit(String uri,PlaybackPolicy.Exit decision){
        if(decision==PlaybackPolicy.Exit.KEEP)return;
        if(active!=null&&uri.equals(active.source)&&!active.stopped){
            if(decision==PlaybackPolicy.Exit.STOP)active.stopPlayback();else active.pause();
        }else{pendingSource=uri;pendingExit=decision;}
    }
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService artworkExecutor=Executors.newSingleThreadExecutor();
    private final LocalBinder binder=new LocalBinder();
    private ExoPlayer player;
    private MediaSession session;
    private String source="",title="Видео";
    private Bitmap cover;
    private int generation=0,lastPosition=-1;
    private boolean ready, ended, foreground, stopped, destroyed;
    private final Runnable ticker=new Runnable(){public void run(){savePosition();handler.postDelayed(this,2500);}};
    public final class LocalBinder extends Binder { public VideoPlaybackService service(){return VideoPlaybackService.this;} }
    public static boolean matches(String id){return active!=null&&!active.stopped&&active.player!=null&&id.equals(active.source);}
    public static void stopForAudio(){if(active!=null)active.stopPlayback();}
    static void updateRepeat(boolean repeat){if(active!=null&&active.player!=null&&!active.stopped)active.player.setRepeatMode(repeat?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF);}
    static Intent openIntent(Context c,String uri,String title){return new Intent(c,VideoPlaybackService.class).setAction(OPEN).putExtra("uri",uri).putExtra("title",title);}
    @Override public void onCreate(){
        super.onCreate();active=this;
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Veyra · Видео",NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Фоновое воспроизведение видео");getSystemService(NotificationManager.class).createNotificationChannel(channel);
        session=new MediaSession(this,"VeyraVideo");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){resumePlayback();}
            @Override public void onPause(){pause();}
            @Override public void onSeekTo(long pos){seekTo(pos);}
            @Override public void onRewind(){skip(-10000);}
            @Override public void onFastForward(){skip(10000);}
            @Override public void onStop(){stopPlayback();}
        });
        handler.post(ticker);
    }
    @Override public IBinder onBind(Intent intent){return binder;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?"":intent.getAction();
        if(OPEN.equals(action)){
            String raw=intent.getStringExtra("uri");
            if(raw==null||raw.isEmpty()){stopSelf();return START_NOT_STICKY;}
            open(raw,intent.getStringExtra("title"));
        }else if(TOGGLE.equals(action)){if(player!=null&&player.getPlayWhenReady()&&!ended)pause();else resumePlayback();}
        else if(BACK.equals(action))skip(-10000);
        else if(FORWARD.equals(action))skip(10000);
        else if(STOP.equals(action))stopPlayback();
        else if(player==null)stopSelf();
        return START_NOT_STICKY;
    }
    public ExoPlayer open(String raw,String name){
        if(destroyed)return null;
        PlaybackPolicy.Exit initial=raw.equals(pendingSource)?pendingExit:PlaybackPolicy.Exit.KEEP;screenVisible(raw);
        if(raw.equals(source)&&player!=null&&!stopped){publish();return player;}
        savePosition();releasePlayer();
        source=raw;title=name==null||name.trim().isEmpty()?"Видео":name;cover=null;
        ready=false;ended=false;stopped=false;lastPosition=-1;
        // Clear the competing audio session before requesting audio focus.
        PlaybackService.suspendForVideo();session.setActive(true);publish();if(stopped)return null;
        if(initial==PlaybackPolicy.Exit.STOP){stopPlayback();return null;}
        int token=++generation;loadCover(raw,token);
        try{
            androidx.media3.exoplayer.DefaultRenderersFactory renderers=new androidx.media3.exoplayer.DefaultRenderersFactory(this).setEnableDecoderFallback(true);
            player=new ExoPlayer.Builder(this,renderers).setSeekBackIncrementMs(10000).setSeekForwardIncrementMs(10000).build();
            player.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);
            player.setHandleAudioBecomingNoisy(true);player.setWakeMode(C.WAKE_MODE_LOCAL);
            player.addListener(new Player.Listener(){
                @Override public void onPlaybackStateChanged(int state){
                    if(state==Player.STATE_READY)ready=true;
                    if(state==Player.STATE_ENDED){ended=true;lastPosition=0;Prefs p=new Prefs(VideoPlaybackService.this);p.putNumber(positionKey(),0);
                        if(source.equals(p.string("last_video_id","")))p.putString("last_video_id","");}
                    publish();
                }
                @Override public void onIsPlayingChanged(boolean playing){if(playing)ended=false;publish();}
                @Override public void onPlayWhenReadyChanged(boolean play,int reason){savePosition();publish();}
                @Override public void onPlayerError(PlaybackException error){savePosition();publish();}
            });
            Prefs p=new Prefs(this);
            player.setPlaybackSpeed(Math.max(.5f,Math.min(2f,p.number("video_speedPct",100)/100f)));
            player.setRepeatMode(p.bool("video_repeat",false)?Player.REPEAT_MODE_ONE:Player.REPEAT_MODE_OFF);
            player.setMediaItem(androidx.media3.common.MediaItem.fromUri(Uri.parse(source)));
            int saved=p.number(positionKey(),0);if(saved>0)player.seekTo(saved);
            player.prepare();player.setPlayWhenReady(initial!=PlaybackPolicy.Exit.PAUSE);publish();
        }catch(RuntimeException e){releasePlayer();publish();}
        return player;
    }
    public ExoPlayer getPlayer(){return player;}
    public boolean owns(ExoPlayer p){return p!=null&&player==p&&!stopped;}
    private String positionKey(){return "video_resume_"+Integer.toHexString(source.hashCode());}
    public void savePosition(){
        if(player==null||!ready||ended||source.isEmpty())return;
        long pos=player.getCurrentPosition();int value=(int)Math.max(0,Math.min(Integer.MAX_VALUE,pos));
        if(value==lastPosition)return;lastPosition=value;
        Prefs p=new Prefs(this);p.putNumber(positionKey(),value);p.putString("last_video_id",source);p.putString("last_video_title",title);
    }
    public void pause(){if(player!=null){player.pause();savePosition();publish();}}
    public void resumePlayback(){if(player==null||stopped)return;PlaybackService.suspendForVideo();
        if(player.getPlaybackState()==Player.STATE_ENDED){ended=false;player.seekTo(0);}
        if(player.getPlayerError()!=null)player.prepare();player.setPlayWhenReady(true);publish();}
    public void seekTo(long position){if(player==null||stopped)return;long duration=player.getDuration();
        long target=Math.max(0,position);if(duration>0)target=Math.min(duration,target);ended=false;player.seekTo(target);savePosition();publish();}
    private void skip(long delta){if(player!=null)seekTo(player.getCurrentPosition()+delta);}
    public void stopPlayback(){if(stopped)return;savePosition();stopped=true;if(player!=null)player.pause();
        session.setActive(false);stopForeground(true);foreground=false;stopSelf();}
    private PendingIntent command(String action,int request){return PendingIntent.getService(this,request,new Intent(this,VideoPlaybackService.class).setAction(action),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    private PendingIntent screen(){return PendingIntent.getActivity(this,71,new Intent(this,VideoActivity.class).putExtra("uri",source).putExtra("title",title)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    private void publish(){
        if(session==null||source.isEmpty()||stopped||destroyed)return;
        boolean playing=player!=null&&player.isPlaying();boolean wants=player!=null&&player.getPlayWhenReady()&&!ended;
        int state=player==null?PlaybackState.STATE_BUFFERING:player.getPlayerError()!=null?PlaybackState.STATE_ERROR:
            ended?PlaybackState.STATE_STOPPED:player.getPlaybackState()==Player.STATE_BUFFERING&&wants?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED;
        long pos=player==null?new Prefs(this).number(positionKey(),0):Math.max(0,player.getCurrentPosition());
        long duration=player==null?0:Math.max(0,player.getDuration());
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_REWIND|PlaybackState.ACTION_FAST_FORWARD|PlaybackState.ACTION_STOP)
            .setState(state,pos,playing?player.getPlaybackParameters().speed:0f).build());
        MediaMetadata.Builder metadata=new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,"Видео · Veyra").putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE,title).putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,"Видео · Veyra").putLong(MediaMetadata.METADATA_KEY_DURATION,duration);
        if(cover!=null)metadata.putBitmap(MediaMetadata.METADATA_KEY_ART,cover).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,cover).putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON,cover);
        session.setMetadata(metadata.build());session.setSessionActivity(screen());
        Notification.Builder n=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText("Видео · Veyra")
            .setContentIntent(screen()).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_TRANSPORT).setOnlyAlertOnce(true).setShowWhen(false).setOngoing(wants)
            .addAction(R.drawable.ic_replay10,"−10 с",command(BACK,72))
            .addAction(wants?R.drawable.ic_pause:R.drawable.ic_play,wants?"Пауза":"Играть",command(TOGGLE,73))
            .addAction(R.drawable.ic_forward10,"+10 с",command(FORWARD,74))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel,"Остановить",command(STOP,75))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2));
        if(cover!=null)n.setLargeIcon(cover);
        try{if(!foreground){if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,n.build(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);else startForeground(NOTICE,n.build());foreground=true;}
            else getSystemService(NotificationManager.class).notify(NOTICE,n.build());}catch(RuntimeException e){android.util.Log.w("VeyraVideo","Media notification unavailable",e);if(!foreground){stopped=true;session.setActive(false);stopSelf();}}
    }
    private void loadCover(String raw,int token){artworkExecutor.execute(()->{
        Bitmap image=null;MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{r.setDataSource(getApplicationContext(),Uri.parse(raw));if(Build.VERSION.SDK_INT>=27)image=r.getScaledFrameAtTime(1000000,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,256,144);
            else image=r.getFrameAtTime(1000000,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        }catch(Exception|OutOfMemoryError ignored){}finally{try{r.release();}catch(Exception ignored){}}
        if(image==null)image=Artwork.fallbackBitmap(this,256);
        if(image!=null){int max=Math.max(image.getWidth(),image.getHeight());if(max>256){float scale=256f/max;Bitmap smaller=Bitmap.createScaledBitmap(image,Math.max(1,Math.round(image.getWidth()*scale)),Math.max(1,Math.round(image.getHeight()*scale)),true);if(smaller!=image){image.recycle();image=smaller;}}}
        Bitmap result=image;handler.post(()->{if(!destroyed&&!stopped&&generation==token){cover=result;publish();}else if(result!=null)result.recycle();});
    });}
    private void releasePlayer(){if(player!=null){player.release();player=null;}}
    @Override public void onTaskRemoved(Intent root){savePosition();if(new Prefs(this).bool("pause_video_background",false))pause();super.onTaskRemoved(root);}
    @Override public void onDestroy(){savePosition();destroyed=true;handler.removeCallbacksAndMessages(null);artworkExecutor.shutdownNow();releasePlayer();if(session!=null){session.setActive(false);session.release();session=null;}if(active==this)active=null;super.onDestroy();}
}
