package com.veyra.nova;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.MediaMetadata;
import android.media.MediaMetadataRetriever;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Foreground audio playback with session, focus, queue, repeat, shuffle and sleep timer. */
public class PlaybackService extends Service {
    public static final String EVENT="com.veyra.nova.PLAYBACK_STATE";
    public static final String PLAY="com.veyra.nova.PLAY";
    public static final String TOGGLE="com.veyra.nova.TOGGLE";
    public static final String NEXT="com.veyra.nova.NEXT";
    public static final String PREV="com.veyra.nova.PREV";
    public static final String STOP="com.veyra.nova.STOP";
    public static final String PAUSE="com.veyra.nova.PAUSE";
    public static final String SEEK="com.veyra.nova.SEEK";
    public static final String SPEED="com.veyra.nova.SPEED";
    public static final String EFFECTS="com.veyra.nova.EFFECTS";
    private static final String CHANNEL="veyra_nova_playback";
    private static final int NOTICE=2200;
    private static final QueueModel<MediaItem> queue=new QueueModel<>();
    private static final Random random=new Random();
    public static final String SELECT="com.veyra.nova.SELECT";
    public static volatile String title="", artist="",currentUri="";
    public static volatile boolean playing=false,loading=false;
    public static volatile long position=0,duration=0;
    public static volatile boolean shuffle=false;
    public static volatile int repeat=0;  // 0 off, 1 all, 2 single
    public static volatile float speed=1f;
    public static volatile long sleepUntil=0;
    private static volatile PlaybackService live;
    private MediaPlayer player;
    private volatile Bitmap notificationArtwork;
    private volatile String artworkUri="";
    private final ExecutorService artworkExecutor=new ThreadPoolExecutor(1,1,20L,TimeUnit.SECONDS,
        new LinkedBlockingQueue<Runnable>(3),new ThreadPoolExecutor.DiscardOldestPolicy());
    private boolean pendingPause=false;
    private long lastSavedAt=0L;
    private boolean restoredThisTrack=false;
    /** Called on the main thread by the Application when its last screen disappears. */
    public static void pauseForBackground(){
        PlaybackService service=live;
        if(service!=null)service.handler.post(service::pauseAndSave);
    }
    public static void pauseForVideo(){suspendForVideo();}
    public static void suspendForVideo(){PlaybackService service=live;if(service!=null){service.videoSuspended=true;service.pauseAndSave();
        if(service.session!=null)service.session.setActive(false);service.stopForeground(true);}}
    private boolean videoSuspended=false;

    private AudioFx audioFx;
    private MediaSession session;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean hasFocus=false;
    private float duckFactor=1f;
    private final BroadcastReceiver headphonesRemoved=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            if(AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()))pauseAndSave();
        }
    };
    private final AudioManager.OnAudioFocusChangeListener focusListener=this::focusChanged;
    private final Runnable ticker=new Runnable(){@Override public void run(){
        if(player!=null&&!loading){try{
            position=player.getCurrentPosition();duration=player.getDuration();
            if(playing && System.currentTimeMillis()-lastSavedAt>=3000){remember();lastSavedAt=System.currentTimeMillis();}
        }catch(Exception ignored){}}
        if(sleepUntil>0&&System.currentTimeMillis()>=sleepUntil){sleepUntil=0;halt();return;}
        applyOutputVolume();
        handler.postDelayed(this,650);
    }};
    public static synchronized void useQueue(List<MediaItem> list,int selected){
        ArrayList<MediaItem> audio=new ArrayList<>();for(MediaItem m:list)if(!m.video)audio.add(m);
        queue.replace(audio,selected);
    }
    public static MediaItem current(){return queue.current();}
    public static List<MediaItem> queueSnapshot(){return queue.snapshot();}
    public static int queueIndex(){return queue.selected();}
    public static boolean moveQueueItem(int from,int to){return queue.move(from,to);}
    public static boolean removeQueueItem(int at){return queue.remove(at);}
    public static boolean enqueue(MediaItem item,boolean next){return item!=null&&!item.video&&queue.insert(item,next);}
    private static MediaItem shift(int offset,boolean automatic){return queue.shift(offset,automatic,repeat,shuffle,random);}

    public static void send(Context c,String action){send(c,action,0);}
    public static void send(Context c,String action,int value){
        Intent i=new Intent(c,PlaybackService.class).setAction(action).putExtra("value",value);
        if(android.os.Build.VERSION.SDK_INT>=26&&PLAY.equals(action))c.startForegroundService(i);
        else if(live!=null)c.startService(i);
    }
    @Override public void onCreate(){super.onCreate();live=this;
        audioManager=(AudioManager)getSystemService(AUDIO_SERVICE);
        Prefs p=new Prefs(this);shuffle=p.bool("shuffle",false);repeat=p.number("repeat",0);
        speed=p.number("speedPct",100)/100f;
        if(Build.VERSION.SDK_INT>=26){NotificationChannel channel=new NotificationChannel(CHANNEL,"Veyra • Музыка",NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Управление фоновой музыкой");getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
        session=new MediaSession(this,"VeyraPlayer2");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){toggle(true);}
            @Override public void onPause(){toggle(false);}
            @Override public void onSkipToNext(){advance(1,false);}
            @Override public void onSkipToPrevious(){advance(-1,false);}
            @Override public void onSeekTo(long pos){seek((int)pos);}
            @Override public void onStop(){halt();}
        });
        session.setActive(true);
        IntentFilter noisy=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(headphonesRemoved,noisy,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(headphonesRemoved,noisy);
        handler.post(ticker);
    }
    @Override public int onStartCommand(Intent i,int flags,int startId){
        String action=i==null?"":i.getAction();
        if(PLAY.equals(action)){
            MediaItem m=current();
            if(m==null){stopSelf();return START_NOT_STICKY;}
            // Start notification before asynchronous media preparation.
            if(m.id().equals(currentUri)&&player!=null){notificationUpdate();if(!playing)toggle(true);return START_NOT_STICKY;}
            play(m);
        }else if(TOGGLE.equals(action))toggle(loading?pendingPause:!playing);
        else if(PAUSE.equals(action))pauseAndSave();
        else if(SELECT.equals(action)){MediaItem m=queue.select(i.getIntExtra("value",-1));if(m!=null)play(m);}
        else if(NEXT.equals(action))advance(1,false);
        else if(PREV.equals(action))advance(-1,false);
        else if(SEEK.equals(action))seek(i.getIntExtra("value",0));
        else if(SPEED.equals(action))setSpeed(Math.max(0.5f,Math.min(2f,i.getIntExtra("value",100)/100f)));
        else if(EFFECTS.equals(action)){if(audioFx!=null)audioFx.apply(new Prefs(this));}
        else if(STOP.equals(action))halt();
        return START_NOT_STICKY;
    }
    private boolean requestFocus(){
        try{
            if(Build.VERSION.SDK_INT>=26){
                AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
                focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs).setOnAudioFocusChangeListener(focusListener).build();
                hasFocus=audioManager.requestAudioFocus(focusRequest)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            }else hasFocus=audioManager.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }catch(Exception ignored){hasFocus=false;}
        if(hasFocus)duckFactor=1f;
        return hasFocus;
    }
    private void focusChanged(int event){handler.post(()->{
        if(player==null)return;
        if(event==AudioManager.AUDIOFOCUS_LOSS||event==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){pauseAndSave();}
        else if(event==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){duckFactor=0.20f;applyOutputVolume();}
        else if(event==AudioManager.AUDIOFOCUS_GAIN){duckFactor=1f;applyOutputVolume();}
    });}
    /** Sleep timer fades for the final 20 seconds and combines correctly with audio ducking. */
    private void applyOutputVolume(){
        if(player==null||loading)return;
        float timerFactor=1f;
        if(sleepUntil>0){
            long remain=sleepUntil-System.currentTimeMillis();
            timerFactor=Math.max(0f, Math.min(1f,remain/20000f));
        }
        float volume=duckFactor*timerFactor;
        try{player.setVolume(volume,volume);}catch(IllegalStateException ignored){}
    }
    private void releaseFocus(){
        duckFactor=1f;
        if(!hasFocus)return;
        try{
            if(Build.VERSION.SDK_INT>=26 && focusRequest!=null)audioManager.abandonAudioFocusRequest(focusRequest);
            else audioManager.abandonAudioFocus(focusListener);
        }catch(Exception ignored){}
        hasFocus=false;
    }
    private void play(MediaItem m){
        VideoPlaybackService.stopForAudio();videoSuspended=false;if(session!=null)session.setActive(true);
        saveCurrent();releaseFocus();releasePlayer();pendingPause=false;restoredThisTrack=false;
        title=m.title;artist=m.artist;currentUri=m.id();loading=true;playing=false;duration=m.durationMs;
        Prefs oldPosition=new Prefs(this);
        position=oldPosition.audioPosition(m.id());
        notificationArtwork=null;artworkUri="";
        notificationUpdate();loadArtwork(m);emit(null);
        if(!requestFocus())pendingPause=true;
        duckFactor=1f;
        try{
            MediaPlayer mp=new MediaPlayer();player=mp;
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            mp.setDataSource(this,m.uri);
            mp.setOnPreparedListener(p->{
                if(player!=p)return;
                loading=false;
                Prefs remembered=new Prefs(this);
                int lastPos=remembered.audioPosition(m.id());
                if(lastPos>0 && lastPos<p.getDuration()-2500){
                    try{p.seekTo(lastPos);position=lastPos;restoredThisTrack=true;}catch(Exception ignored){}
                }
                if(audioFx==null)audioFx=new AudioFx(this,p);
                applyOutputVolume();
                try{
                    if(!pendingPause){
                        p.start();
                        playing=true;
                        try{p.setPlaybackParams(p.getPlaybackParams().setSpeed(speed));}catch(Exception ignored){}
                    }else{playing=false;remember();}
                    duration=p.getDuration();
                }
                catch(Exception ex){failed("Файл не удалось воспроизвести");return;}
                remember();applyOutputVolume();notificationUpdate();emit(null);
            });
            mp.setOnCompletionListener(p->{
                if(player!=p)return;
                position=0;playing=false;new Prefs(this).saveAudio(currentUri,title,artist,0);
                // Prevent play(next) from saving the completed duration over the cleared bookmark.
                releasePlayer();
                MediaItem next=shift(1,true);
                if(next==null){releaseFocus();playing=false;position=0;remember();notificationUpdate();emit(null);}
                else play(next);
            });
            mp.setOnErrorListener((p,w,x)->{if(player==p)failed("Формат или кодек не поддерживается устройством");return true;});
            mp.prepareAsync();
        }catch(Exception ex){failed("Не удалось открыть аудиофайл");}
    }
    private void failed(String message){loading=false;playing=false;releaseFocus();releasePlayer();emit(message);notificationUpdate();}
    private void toggle(boolean play){
        if(play){VideoPlaybackService.stopForAudio();videoSuspended=false;if(session!=null)session.setActive(true);if(!currentUri.isEmpty())notificationUpdate();}
        if(player==null){if(play&&!currentUri.isEmpty()){MediaItem m=current();if(m!=null)play(m);}return;}
        pendingPause=!play;
        if(loading){if(play&&!hasFocus&&!requestFocus())pendingPause=true;else if(!play)releaseFocus();notificationUpdate();emit(null);return;}
        if(play && !hasFocus && !requestFocus())return;
        try{
            if(play){
                player.start();
                playing=true;
                try{player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));}catch(Exception ignored){}
            }else{player.pause();playing=false;}
            if(!play)releaseFocus();
            saveCurrent();applyOutputVolume();notificationUpdate();emit(null);
        }catch(Exception ignored){}
    }
    private void pauseAndSave(){
        pendingPause=true;
        if(player!=null && !loading){
            try{if(player.isPlaying())player.pause();position=player.getCurrentPosition();}catch(Exception ignored){}
        }
        playing=false;
        releaseFocus();
        if(!loading)remember();
        if(!currentUri.isEmpty()){notificationUpdate();emit(null);}
    }
    private void remember(){
        if(currentUri.isEmpty())return;
        new Prefs(this).saveAudio(currentUri,title,artist,position);
    }
    private void saveCurrent(){
        if(player==null||loading)return;
        try{position=player.getCurrentPosition();}catch(IllegalStateException ignored){}
        remember();
    }
    private void advance(int offset,boolean automatic){MediaItem m=shift(offset,automatic);if(m!=null)play(m);}
    private void seek(int value){if(player!=null&&!loading){try{position=Math.max(0,Math.min(value,player.getDuration()));player.seekTo((int)position);remember();stateUpdate();emit(null);}catch(Exception ignored){}}}
    private void setSpeed(float value){speed=value;new Prefs(this).putNumber("speedPct",Math.round(value*100));
        if(player!=null&&!loading&&playing){try{player.setPlaybackParams(player.getPlaybackParams().setSpeed(value));}catch(Exception ignored){}}
        stateUpdate();emit(null);
    }
    private void stateUpdate(){if(session==null)return;
        PlaybackState state=new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP)
            .setState(loading?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,
                    position,playing?speed:0f).build();
        session.setPlaybackState(state);
        MediaMetadata.Builder meta=new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE,title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,artist)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE,title).putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,artist)
            .putLong(MediaMetadata.METADATA_KEY_DURATION,duration);
        Bitmap bitmap=notificationArtwork;
        if(bitmap!=null){meta.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,bitmap);
            meta.putBitmap(MediaMetadata.METADATA_KEY_ART,bitmap);meta.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON,bitmap);}
        session.setMetadata(meta.build());
    }
    private PendingIntent action(String what,int request){
        return PendingIntent.getService(this,request,new Intent(this,PlaybackService.class).setAction(what),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private void notificationUpdate(){
        if(currentUri.isEmpty()||videoSuspended)return;
        stateUpdate();
        Notification.Builder n=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        PendingIntent activity=PendingIntent.getActivity(this,5,new Intent(this,PlayerActivity.class),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        session.setSessionActivity(activity);
        n.setCategory(Notification.CATEGORY_TRANSPORT).setOnlyAlertOnce(true).setShowWhen(false).setContentTitle(title).setContentText(loading?"Загрузка...":artist)
            .setSmallIcon(com.veyra.nova.R.drawable.ic_notification).setContentIntent(activity)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(playing||loading)
            .addAction(android.R.drawable.ic_media_previous,"Назад",action(PREV,1))
            .addAction((playing||(loading&&!pendingPause))?R.drawable.ic_pause:R.drawable.ic_play,
                    (playing||(loading&&!pendingPause))?"Пауза":"Играть",action(TOGGLE,2))
            .addAction(R.drawable.ic_next,"Дальше",action(NEXT,3));
        if(notificationArtwork!=null)n.setLargeIcon(notificationArtwork);
        if(Build.VERSION.SDK_INT>=21){n.setStyle(new Notification.MediaStyle()
            .setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2));}
        if(Build.VERSION.SDK_INT<26)n.setPriority(Notification.PRIORITY_LOW);
        try{
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,n.build(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NOTICE,n.build());
        }catch(Exception ignored){}
    }
    /** Embedded cover (or an app-designed fallback) is loaded off the main thread.
        Android decides how much artwork its media notification / lock screen shows. */
    private void loadArtwork(MediaItem item){
        final String request=item.id();
        artworkExecutor.execute(()->{
            Bitmap cover=null;
            MediaMetadataRetriever retriever=new MediaMetadataRetriever();
            try{
                retriever.setDataSource(getApplicationContext(),item.uri);
                byte[] raw=retriever.getEmbeddedPicture();
                if(raw!=null){
                    BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(raw,0,raw.length,opt);
                    opt.inSampleSize=1;
                    while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>480)opt.inSampleSize*=2;
                    opt.inJustDecodeBounds=false;
                    cover=BitmapFactory.decodeByteArray(raw,0,raw.length,opt);
                }
            }catch(Exception | OutOfMemoryError ignored){}finally{try{retriever.release();}catch(Exception ignored){}}
            if(cover==null){
                try{
                    int fallback=Artwork.fallbackResource(this);
                    BitmapFactory.Options opt=new BitmapFactory.Options();
                    opt.inJustDecodeBounds=true;
                    BitmapFactory.decodeResource(getResources(),fallback,opt);
                    opt.inSampleSize=1;
                    while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>256)opt.inSampleSize*=2;
                    opt.inJustDecodeBounds=false;
                    cover=BitmapFactory.decodeResource(getResources(),fallback,opt);
                }catch(Exception | OutOfMemoryError ignored){}
            }
            // Notifications and MediaSession metadata travel over Binder: bound bitmap size.
            if(cover!=null){int longest=Math.max(cover.getWidth(),cover.getHeight());
                if(longest>256){float scale=256f/longest;
                    Bitmap smaller=Bitmap.createScaledBitmap(cover,
                        Math.max(1,Math.round(cover.getWidth()*scale)),
                        Math.max(1,Math.round(cover.getHeight()*scale)),true);
                    if(smaller!=cover){cover.recycle();cover=smaller;}
                }
            }
            Bitmap result=cover;
            handler.post(()->{
                if(live==this && result!=null && request.equals(currentUri)){
                    notificationArtwork=result;artworkUri=request;notificationUpdate();emit(null);
                }
            });
        });
    }
    private void emit(String error){Intent i=new Intent(EVENT).setPackage(getPackageName());
        if(error!=null)i.putExtra("error",error);
        sendBroadcast(i);
    }
    private void releasePlayer(){if(audioFx!=null){audioFx.release();audioFx=null;}if(player!=null){try{player.reset();}catch(Exception ignored){}try{player.release();}catch(Exception ignored){}player=null;}}
    private void halt(){saveCurrent();releaseFocus();releasePlayer();playing=false;loading=false;currentUri="";title="";artist="";sleepUntil=0;
        emit(null);stopForeground(true);stopSelf();
    }
    @Override public void onTaskRemoved(Intent root){saveCurrent();if(new Prefs(this).bool("pause_on_background",false))pauseAndSave();super.onTaskRemoved(root);}
    @Override public void onDestroy(){
        saveCurrent();live=null;
        handler.removeCallbacksAndMessages(null);
        try{unregisterReceiver(headphonesRemoved);}catch(Exception ignored){}
        artworkExecutor.shutdownNow();releasePlayer();
        if(session!=null){session.setActive(false);session.release();session=null;}
        releaseFocus();
        playing=false;loading=false;currentUri="";emit(null);super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
