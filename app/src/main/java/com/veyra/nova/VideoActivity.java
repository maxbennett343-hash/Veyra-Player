package com.veyra.nova;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.media.AudioManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Rational;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.GestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.Format;
import androidx.media3.common.Tracks;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

/** Native video surface in one Activity; fullscreen does not recreate the player or reset its position. */
public final class VideoActivity extends Activity {
    private Prefs prefs;
    private Style style;
    private Uri uri;
    private String title;
    private FrameLayout root, normalStage, immersiveLayer;
    private ScrollView normalScroll;
    private PlayerView playerView;
    private ExoPlayer player;
    private VideoPlaybackService videoService;
    private boolean bound=false;
    private Player.Listener uiListener;
    private final ServiceConnection connection=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder binder){
            if(!bound||isFinishing()||isDestroyed())return;
            videoService=((VideoPlaybackService.LocalBinder)binder).service();
            attachPlayer(videoService.open(uri.toString(),title));
        }
        @Override public void onServiceDisconnected(ComponentName name){detachPlayer();videoService=null;}
    };
    private LinearLayout immersiveHeader;
    private TextView time, feedback, fitLabel, immersiveFitAction, speedLabel, videoDetails, remainingTime;
    private FrameLayout normalPlay;
    private SeekBar progress;
    private boolean draggingProgress = false;
    private boolean gestureSeeking=false;
    private int gestureMode=0, gestureBrightness=0, gestureVolume=0;
    private TextView gestureFeedback;
    private android.app.Dialog videoToolsDialog;
    private final Runnable hideGestureFeedback=()->{if(gestureFeedback!=null)gestureFeedback.setVisibility(View.GONE);};
    private long gestureTarget=0,gestureStart=0;
    private boolean rotationRequested=false;
    private boolean fullscreen=false, pipRequested=false, pipRestoreNormal=false;
    private boolean firstFrame=false;
    private int requestedBefore=ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable ticker=new Runnable(){@Override public void run(){refreshTime();handler.postDelayed(this,player!=null&&player.isPlaying()&&!fullscreen?250:1000);}};
    private final Runnable frameTimeout=()->{
        if(player!=null && player.isPlaying() && !firstFrame && player.getPlaybackState()==Player.STATE_READY){
            if(!fullscreen&&!isInPictureInPictureMode()){feedback.setText("Ожидание изображения…");feedback.setVisibility(View.VISIBLE);}
        }
    };

    @Override public void onCreate(Bundle state){
        prefs=new Prefs(this);
        setTheme(prefs.dark()?R.style.VeyraDark:R.style.VeyraLight);
        super.onCreate(state);
        style=new Style(this);style.window(this);
        restoreBrightness();
        String raw=getIntent().getStringExtra("uri");
        if(raw==null||raw.isEmpty()){finish();return;}
        uri=Uri.parse(raw);
        title=getIntent().getStringExtra("title");if(title==null||title.trim().isEmpty())title="Видео";
        createUi();
    }

    private FrameLayout icon(int res,int size,java.lang.Runnable click){
        FrameLayout b=style.iconCircle(res,size,false);b.setBackground(style.flatRipple(size/2));
        b.setOnClickListener(v->click.run());return b;
    }
    private TextView smallAction(String label, java.lang.Runnable click){
        TextView t=style.pill(label,true);
        style.applyFont(t,13,true);t.setOnClickListener(v->click.run());return t;
    }
    private void createUi(){
        root=new FrameLayout(this);root.setBackgroundColor(Color.TRANSPARENT);
        normalScroll=new ScrollView(this);normalScroll.setFillViewport(true);normalScroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=style.vertical();body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(style.dp(16),style.dp(8),style.dp(16),style.dp(28));
        normalScroll.addView(body);root.addView(normalScroll,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=style.horizontal();
        FrameLayout back=icon(R.drawable.ic_back,44,()->finish());back.setContentDescription("Назад к медиатеке");header.addView(back);
        LinearLayout labels=style.vertical();labels.setPadding(style.dp(13),0,style.dp(6),0);
        TextView name=style.text(title,16,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(name);header.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        FrameLayout options=icon(R.drawable.ic_settings,44,this::showVideoTools);options.setBackground(style.flatRipple(20));
        options.setContentDescription("Настройки просмотра видео");header.addView(options);
        FrameLayout pip=icon(R.drawable.ic_pip,44,this::enterPip);pip.setContentDescription("Картинка в картинке");
        LinearLayout.LayoutParams pipParams=new LinearLayout.LayoutParams(style.dp(44),style.dp(44));
        pipParams.leftMargin=style.dp(7);header.addView(pip,pipParams);
        body.addView(header,style.wide(15));
        // Keep the preview close to the title.

        normalStage=new FrameLayout(this);
        normalStage.setBackground(style.shape(Color.BLACK,12));
        normalStage.setClipToOutline(true);
        playerView=new PlayerView(this);playerView.setBackgroundColor(Color.BLACK);
        // In regular mode use a compact dock. In fullscreen use the Media3 native controller.
        playerView.setUseController(false);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        playerView.setShutterBackgroundColor(Color.BLACK);
        GestureDetector gestures=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent event){
                gestureSeeking=false;gestureMode=0;gestureStart=player==null?0:player.getCurrentPosition();
                gestureBrightness=effectiveBrightness();AudioManager a=audioManager();
                gestureVolume=a==null?0:a.getStreamVolume(AudioManager.STREAM_MUSIC);return true;
            }
            @Override public boolean onScroll(MotionEvent start,MotionEvent end,float dx,float dy){
                if(fullscreen||start==null||end==null||player==null)return false;
                float delta=end.getX()-start.getX(), vertical=start.getY()-end.getY();
                if(gestureMode==0){
                    if(Math.max(Math.abs(delta),Math.abs(vertical))<style.dp(18))return false;
                    if(Math.abs(vertical)>Math.abs(delta)){
                        if(!prefs.bool("video_vertical_gestures",true))return false;
                        gestureMode=start.getX()<playerView.getWidth()/2f?2:3;
                    }else{
                        if(!prefs.bool("video_seek_gesture",true)||player.getDuration()<=0)return false;
                        gestureMode=1;gestureSeeking=true;
                    }
                }
                if(gestureMode==2){
                    int level=VideoBrightness.manual(gestureBrightness+Math.round(vertical/Math.max(1,playerView.getHeight())*100));
                    setBrightness(level);showGestureFeedback("Яркость  "+level+"%");return true;
                }
                if(gestureMode==3){
                    AudioManager a=audioManager();if(a==null)return true;
                    int max=Math.max(1,a.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                    int level=Math.max(0,Math.min(max,gestureVolume+Math.round(vertical/Math.max(1,playerView.getHeight())*max)));
                    try{a.setStreamVolume(AudioManager.STREAM_MUSIC,level,0);showGestureFeedback("Громкость  "+Math.round(level*100f/max)+"%");}catch(SecurityException ignored){}return true;
                }
                long duration=player.getDuration();if(duration<=0)return true;
                gestureTarget=Math.max(0,Math.min(duration,gestureStart+(long)(delta/Math.max(1,playerView.getWidth())*Math.min(duration,180000L))));
                Style.label(time,MediaItem.clock(gestureTarget));
                Style.label(remainingTime,"−"+MediaItem.clock(Math.max(0,duration-gestureTarget)));
                progress.setProgress(VideoUiPolicy.progress(gestureTarget,duration));showGestureFeedback(MediaItem.clock(gestureTarget));return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent event){
                if(!fullscreen)togglePlayback();return true;
            }
            @Override public boolean onDoubleTap(MotionEvent event){
                if(fullscreen)return false;
                float fraction=event.getX()/Math.max(1,playerView.getWidth());
                if(fraction<.42f)seek(-10000);
                else if(fraction>.58f)seek(10000);
                else togglePlayback();
                return true;
            }
        });
        playerView.setOnTouchListener((view,event)->{
            if(fullscreen)return false;
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN && (prefs.bool("video_vertical_gestures",true)||prefs.bool("video_seek_gesture",true)))view.getParent().requestDisallowInterceptTouchEvent(true);
            boolean handled=gestures.onTouchEvent(event);
            if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL){
                if(gestureSeeking){if(event.getActionMasked()==MotionEvent.ACTION_UP&&player!=null){if(videoService!=null)videoService.seekTo(gestureTarget);}gestureSeeking=false;refreshTime();handled=true;}
                gestureMode=0;handler.removeCallbacks(hideGestureFeedback);handler.postDelayed(hideGestureFeedback,650);
                view.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return handled;
        });
        playerView.setControllerAutoShow(true);
        playerView.setControllerShowTimeoutMs(3800);
        // Keep the built-in Media3 fullscreen control synchronized with our immersive layer.
        playerView.setFullscreenButtonClickListener(wantsFullscreen -> fullscreen(wantsFullscreen,true));
        playerView.setResizeMode(prefs.bool("video_fill",false)?AspectRatioFrameLayout.RESIZE_MODE_ZOOM:AspectRatioFrameLayout.RESIZE_MODE_FIT);
        normalStage.addView(playerView,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        feedback=style.muted("Загрузка видео…",13);feedback.setGravity(Gravity.CENTER);feedback.setTextColor(Color.WHITE);
        normalStage.addView(feedback,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
        gestureFeedback=style.text("",15,true);gestureFeedback.setTextColor(Color.WHITE);gestureFeedback.setGravity(Gravity.CENTER);
        gestureFeedback.setPadding(style.dp(16),style.dp(9),style.dp(16),style.dp(9));
        gestureFeedback.setBackground(style.solid(0xD9000000,18));gestureFeedback.setVisibility(View.GONE);
        FrameLayout.LayoutParams gestureLp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);gestureLp.topMargin=style.dp(12);
        normalStage.addView(gestureFeedback,gestureLp);
        LinearLayout.LayoutParams stageLp=new LinearLayout.LayoutParams(-1,style.dp(226));
        stageLp.gravity=Gravity.CENTER_HORIZONTAL;stageLp.bottomMargin=style.dp(13);
        body.addView(normalStage,stageLp);
        normalStage.post(this::resizePreview);

        // A compact, touch-friendly video dock immediately below the image. The player stays
        // at its native resolution; RESIZE_MODE_FIT never crops unless the user asks for it.
        LinearLayout timeline=style.horizontal();timeline.setGravity(Gravity.CENTER_VERTICAL);
        progress=new SeekBar(this);progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(style.accent));
        progress.setThumbTintList(android.content.res.ColorStateList.valueOf(style.accent));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(style.border));
        progress.setContentDescription("Позиция воспроизведения видео");
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar bar){draggingProgress=true;}
            @Override public void onProgressChanged(SeekBar bar,int value,boolean fromUser){
                if(fromUser && player!=null){long duration=player.getDuration();
                    if(duration>0){long pos=(long)(duration*(value/1000d));Style.label(time,MediaItem.clock(pos));Style.label(remainingTime,"−"+MediaItem.clock(Math.max(0,duration-pos)));}}
            }
            @Override public void onStopTrackingTouch(SeekBar bar){
                draggingProgress=false;
                if(player!=null){long duration=player.getDuration();
                    if(duration>0&&videoService!=null)videoService.seekTo(duration*bar.getProgress()/1000);}
                refreshTime();
            }
        });
        timeline.addView(progress,new LinearLayout.LayoutParams(-1,style.dp(44)));
        body.addView(timeline,style.wide(0));
        LinearLayout times=style.horizontal();
        time=style.muted("0:00",13);times.addView(time,new LinearLayout.LayoutParams(0,-2,1));
        remainingTime=style.muted("−0:00",13);remainingTime.setGravity(Gravity.END);
        times.addView(remainingTime,new LinearLayout.LayoutParams(0,-2,1));body.addView(times,style.wide(12));

        // The entire transport is centered; fullscreen belongs in a separate row.
        int available=getResources().getConfiguration().screenWidthDp-32;
        int primary=VideoUiPolicy.primary(available),skip=VideoUiPolicy.skip(available),gap=VideoUiPolicy.gap(available);
        LinearLayout transport=style.horizontal();transport.setGravity(Gravity.CENTER);
        FrameLayout back10=icon(R.drawable.ic_replay10,skip,()->seek(-10000));
        back10.setContentDescription("На 10 секунд назад");
        transport.addView(back10,new LinearLayout.LayoutParams(style.dp(skip),style.dp(skip)));
        normalPlay=style.iconCircle(R.drawable.ic_play,primary,true);
        normalPlay.setContentDescription("Воспроизвести или приостановить видео");
        normalPlay.setOnClickListener(v->togglePlayback());
        LinearLayout.LayoutParams playLp=new LinearLayout.LayoutParams(style.dp(primary),style.dp(primary));
        playLp.leftMargin=style.dp(gap);playLp.rightMargin=style.dp(gap);transport.addView(normalPlay,playLp);
        FrameLayout forward10=icon(R.drawable.ic_forward10,skip,()->seek(10000));
        forward10.setContentDescription("На 10 секунд вперёд");
        transport.addView(forward10,new LinearLayout.LayoutParams(style.dp(skip),style.dp(skip)));
        body.addView(transport,style.wide(16));

        LinearLayout tools=style.horizontal();
        speedLabel=videoAction(tools,R.drawable.ic_speed,String.format(java.util.Locale.ROOT,"%.2f×",prefs.number("video_speedPct",100)/100f),this::pickSpeed);
        fitLabel=videoAction(tools,R.drawable.ic_fit,prefs.bool("video_fill",false)?"Заполнить":"Вписать",this::toggleFit);
        videoAction(tools,R.drawable.ic_fullscreen,"На весь экран",()->fullscreen(true,true));
        body.addView(tools,style.wide(8));
        LinearLayout tracks=style.horizontal();
        videoAction(tracks,R.drawable.ic_audio_track,"Аудиодорожки",()->pickTrack(C.TRACK_TYPE_AUDIO));
        videoAction(tracks,R.drawable.ic_subtitles,"Субтитры",()->pickTrack(C.TRACK_TYPE_TEXT));
        videoAction(tracks,R.drawable.ic_restart,"С начала",()->{if(videoService!=null)videoService.seekTo(0);refreshTime();});
        body.addView(tracks,style.wide(14));
        videoDetails=style.muted("Сведения о видео появятся после загрузки",12);
        videoDetails.setGravity(Gravity.CENTER);videoDetails.setPadding(style.dp(8),style.dp(12),style.dp(8),style.dp(12));
        videoDetails.setBackground(style.shape(style.card,14));body.addView(videoDetails,style.wide(6));
        body.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));

        immersiveLayer=new FrameLayout(this);immersiveLayer.setBackgroundColor(Color.BLACK);immersiveLayer.setVisibility(View.GONE);
        root.addView(immersiveLayer,new FrameLayout.LayoutParams(-1,-1));
        immersiveHeader=style.horizontal();immersiveHeader.setGravity(Gravity.CENTER_VERTICAL);
        immersiveHeader.setPadding(style.dp(14),style.dp(12),style.dp(14),style.dp(6));
        immersiveHeader.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xC8000000,0x00000000}));
        FrameLayout collapse=icon(R.drawable.ic_fullscreen_exit,48,()->fullscreen(false,false));
        immersiveStyle(collapse);collapse.setContentDescription("Выйти из полноэкранного режима");immersiveHeader.addView(collapse);
        TextView immersiveTitle=style.muted(title,13);immersiveTitle.setTextColor(Color.WHITE);
        immersiveTitle.setSingleLine(true);immersiveTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams itlp=new LinearLayout.LayoutParams(0,-2,1);itlp.leftMargin=style.dp(12);immersiveHeader.addView(immersiveTitle,itlp);
        FrameLayout immersiveSettings=icon(R.drawable.ic_settings,48,this::showVideoTools);immersiveStyle(immersiveSettings);immersiveSettings.setContentDescription("Настройки видео");immersiveHeader.addView(immersiveSettings);
        FrameLayout immersivePip=icon(R.drawable.ic_pip,48,this::enterPip);immersiveStyle(immersivePip);immersivePip.setContentDescription("Картинка в картинке");immersiveHeader.addView(immersivePip);
        FrameLayout.LayoutParams headerLp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);immersiveLayer.addView(immersiveHeader,headerLp);
        // Transparent control strip remains available when the system video controller hides.
        TextView immersiveFit=smallAction(prefs.bool("video_fill",false)?"Заполнить":"Вписать",this::toggleFit);
        immersiveFitAction=immersiveFit;immersiveFit.setTextColor(Color.WHITE);immersiveFit.setBackground(style.touch(style.shape(0xB0000000,14)));
        FrameLayout.LayoutParams toggleLp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END);
        toggleLp.topMargin=style.dp(68);toggleLp.rightMargin=style.dp(14);immersiveLayer.addView(immersiveFit,toggleLp);

        if(Build.VERSION.SDK_INT>=30){
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                boolean edge=Build.VERSION.SDK_INT>=35;
                v.setPadding(fullscreen||!edge?0:bars.left,fullscreen||!edge?0:bars.top,fullscreen||!edge?0:bars.right,fullscreen||!edge?0:bars.bottom);
                Insets cutout=insets.getInsets(WindowInsets.Type.displayCutout());
                immersiveHeader.setPadding(style.dp(14)+cutout.left,style.dp(12)+cutout.top,style.dp(14)+cutout.right,style.dp(6));
                return insets;
            });
        }
        playerView.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) visibility->{
            if(fullscreen&&!pipRequested){immersiveHeader.setVisibility(visibility);immersiveFitAction.setVisibility(visibility);}
        });
        setContentView(style.screen(root));
    }
    private TextView videoAction(LinearLayout row,int resource,String label,Runnable click){
        LinearLayout box=style.vertical();box.setGravity(Gravity.CENTER);box.setPadding(style.dp(3),style.dp(8),style.dp(3),style.dp(8));
        box.setMinimumHeight(style.dp(64));box.setBackground(style.touch(style.shape(style.card,16)));
        ImageView glyph=new ImageView(this);glyph.setImageResource(resource);glyph.setColorFilter(style.accent);
        glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(glyph,new LinearLayout.LayoutParams(style.dp(28),style.dp(28)));
        TextView caption=style.text(label,12,true);caption.setGravity(Gravity.CENTER);caption.setMaxLines(2);
        caption.setEllipsize(android.text.TextUtils.TruncateAt.END);box.addView(caption,style.wide(0));
        box.setFocusable(true);box.setOnClickListener(view->click.run());style.pressMotion(box);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.leftMargin=style.dp(3);lp.rightMargin=style.dp(3);row.addView(box,lp);return caption;
    }
    private void updateVideoDetails(){
        if(videoDetails==null||player==null)return;
        Format format=player.getVideoFormat();
        if(format==null)return;
        StringBuilder text=new StringBuilder();
        if(format.width>0&&format.height>0)text.append(format.width).append(" × ").append(format.height);
        if(format.frameRate>0&&Float.isFinite(format.frameRate)){if(text.length()>0)text.append("  ·  ");text.append(String.format(java.util.Locale.ROOT,"%.1f кадр/с",format.frameRate));}
        if(format.sampleMimeType!=null){if(text.length()>0)text.append("  ·  ");text.append(format.sampleMimeType.replace("video/","").toUpperCase(java.util.Locale.ROOT));}
        Style.label(videoDetails,text.length()>0?text.toString():"Сведения о видео недоступны");
    }
    private void syncScreenOn(){
        boolean keep=player!=null&&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED&&!isInPictureInPictureMode();
        if(keep)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void immersiveStyle(FrameLayout control){control.setBackground(style.touch(style.shape(0x99000000,24)));((ImageView)control.getChildAt(0)).setColorFilter(Color.WHITE);}
    private void resizePreview(){
        if(fullscreen||normalStage==null)return;
        int width=normalStage.getWidth();if(width<=0)return;
        float ratio=16f/9f;
        // Keep vertical videos comfortable too, without forcing them to fill/crop.
        if(player!=null){VideoSize sz=player.getVideoSize();if(sz!=null&&sz.width>0&&sz.height>0){
            float aspect=(sz.width*sz.pixelWidthHeightRatio)/(float)sz.height;
            if(sz.unappliedRotationDegrees==90||sz.unappliedRotationDegrees==270)aspect=1f/Math.max(.01f,aspect);
            ratio=Math.max(.35f,Math.min(5f,aspect));
        }}
        float density=getResources().getDisplayMetrics().density;
        int target=style.dp(VideoUiPolicy.previewHeight(Math.round(width/density),getResources().getConfiguration().screenHeightDp,ratio));
        ViewGroup.LayoutParams p=normalStage.getLayoutParams();if(p.height!=target){p.height=target;normalStage.setLayoutParams(p);}
    }
    private void fullscreen(boolean enable,boolean rotateLandscape){
        if(fullscreen==enable)return;
        fullscreen=enable;
        ViewGroup parent=(ViewGroup)playerView.getParent();if(parent!=null)parent.removeView(playerView);
        if(enable){
            playerView.setUseController(true);
            immersiveLayer.addView(playerView,0,new FrameLayout.LayoutParams(-1,-1));
            immersiveLayer.setVisibility(View.VISIBLE);normalScroll.setVisibility(View.INVISIBLE);
            requestedBefore=getRequestedOrientation();
            rotationRequested=rotateLandscape&&prefs.bool("video_rotate",true);
            if(rotationRequested)setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            playerView.setFullscreenButtonState(true);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            if(Build.VERSION.SDK_INT>=30&&getWindow().getInsetsController()!=null){
                android.view.WindowInsetsController controller=getWindow().getInsetsController();
                controller.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        }else{
            playerView.setUseController(false);
            normalStage.addView(playerView,0,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
            immersiveLayer.setVisibility(View.GONE);normalScroll.setVisibility(View.VISIBLE);
            if(rotationRequested){
                setRequestedOrientation(requestedBefore);
            }
            rotationRequested=false;playerView.setFullscreenButtonState(false);
            if(Build.VERSION.SDK_INT>=30&&getWindow().getInsetsController()!=null)getWindow().getInsetsController().show(WindowInsets.Type.systemBars());
            style.window(this);normalStage.post(this::resizePreview);
        }
        if(Build.VERSION.SDK_INT>=20)root.requestApplyInsets();
        if(enable&&!pipRequested)playerView.showController();
        restoreBrightness();
    }
    /** Brightness is an immediate, durable preference; no confirmation is required. */
    private int savedBrightness(){return VideoBrightness.normalize(prefs.number("video_brightness",-1));}
    private AudioManager audioManager(){return (AudioManager)getSystemService(AUDIO_SERVICE);}
    private int effectiveBrightness(){
        int saved=savedBrightness();if(saved>=0)return saved;
        int system=android.provider.Settings.System.getInt(getContentResolver(),android.provider.Settings.System.SCREEN_BRIGHTNESS,128);
        return VideoBrightness.manual(Math.round(system*100f/255f));
    }
    private void showGestureFeedback(String message){
        if(gestureFeedback==null)return;gestureFeedback.setText(message);gestureFeedback.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideGestureFeedback);handler.postDelayed(hideGestureFeedback,850);
    }
    private void setBrightness(int percent){
        int value=VideoBrightness.normalize(percent);
        if(savedBrightness()!=value)prefs.putNumber("video_brightness",value);
        restoreBrightness();
    }
    private void restoreBrightness(){
        if(prefs==null)return;
        float value=VideoBrightness.windowValue(savedBrightness(),isInPictureInPictureMode());
        applyWindowBrightness(getWindow(),value);
        if(videoToolsDialog!=null&&videoToolsDialog.isShowing())applyWindowBrightness(videoToolsDialog.getWindow(),value);
    }
    private static void applyWindowBrightness(android.view.Window window,float value){
        if(window==null)return;WindowManager.LayoutParams attributes=window.getAttributes();
        if(attributes.screenBrightness!=value){attributes.screenBrightness=value;window.setAttributes(attributes);}
    }
    private void showVideoTools(){
        if(videoToolsDialog!=null&&videoToolsDialog.isShowing())return;
        LinearLayout controls=style.vertical();
        int original=savedBrightness();
        TextView brightnessLabel=style.text(original<0?"Яркость · системная":"Яркость · "+original+"%",15,true);
        controls.addView(brightnessLabel,style.wide(4));
        SeekBar brightness=new SeekBar(this);brightness.setMax(98);brightness.setProgress(effectiveBrightness()-2);
        brightness.setProgressTintList(android.content.res.ColorStateList.valueOf(style.accent));brightness.setThumbTintList(android.content.res.ColorStateList.valueOf(style.accent));
        brightness.setContentDescription("Яркость видео");
        brightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar b,int value,boolean user){if(user){int level=value+2;setBrightness(level);brightnessLabel.setText("Яркость · "+level+"%");}}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){}
        });
        controls.addView(brightness,new LinearLayout.LayoutParams(-1,style.dp(48)));
        TextView reset=style.action("Системная яркость");reset.setOnClickListener(v->{setBrightness(-1);brightness.setProgress(effectiveBrightness()-2);brightnessLabel.setText("Яркость · системная");});controls.addView(reset,style.wide(14));
        AudioManager manager=audioManager();
        if(manager!=null){int max=Math.max(1,manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            TextView volumeLabel=style.text("Громкость · "+Math.round(100f*manager.getStreamVolume(AudioManager.STREAM_MUSIC)/max)+"%",15,true);controls.addView(volumeLabel,style.wide(4));
            SeekBar volume=new SeekBar(this);volume.setMax(max);volume.setProgress(manager.getStreamVolume(AudioManager.STREAM_MUSIC));
            volume.setProgressTintList(android.content.res.ColorStateList.valueOf(style.accent));volume.setThumbTintList(android.content.res.ColorStateList.valueOf(style.accent));volume.setContentDescription("Громкость медиа");
            volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                @Override public void onProgressChanged(SeekBar b,int value,boolean user){if(user)try{manager.setStreamVolume(AudioManager.STREAM_MUSIC,value,0);volumeLabel.setText("Громкость · "+Math.round(100f*value/max)+"%");}catch(SecurityException ignored){}}
                @Override public void onStartTrackingTouch(SeekBar b){}
                @Override public void onStopTrackingTouch(SeekBar b){}
            });controls.addView(volume,new LinearLayout.LayoutParams(-1,style.dp(48)));
        }
        LinearLayout tracks=style.horizontal();
        TextView audio=style.action("Аудиодорожки");audio.setOnClickListener(v->{videoToolsDialog.dismiss();pickTrack(C.TRACK_TYPE_AUDIO);});
        TextView subtitles=style.action("Субтитры");subtitles.setOnClickListener(v->{videoToolsDialog.dismiss();pickTrack(C.TRACK_TYPE_TEXT);});
        tracks.addView(audio,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams second=new LinearLayout.LayoutParams(0,-2,1);second.leftMargin=style.dp(6);tracks.addView(subtitles,second);controls.addView(tracks,style.wide(10));
        TextView repeat=style.action(prefs.bool("video_repeat",false)?"Повтор видео: вкл.":"Повтор видео: выкл.");
        repeat.setOnClickListener(v->{boolean value=!prefs.bool("video_repeat",false);prefs.flag("video_repeat",value);VideoPlaybackService.updateRepeat(value);repeat.setText(value?"Повтор видео: вкл.":"Повтор видео: выкл.");});controls.addView(repeat,style.wide(6));
        videoToolsDialog=new VeyraDialog.Builder(this).setTitle("Просмотр видео").setView(controls)
            .setPositiveButton("Готово",null).show();
        videoToolsDialog.setOnDismissListener(d->{videoToolsDialog=null;restoreBrightness();});
        restoreBrightness();
    }
    private void pickTrack(int type){
        final ExoPlayer current=player;
        if(current==null){Toast.makeText(this,"Видео ещё не загружено",Toast.LENGTH_SHORT).show();return;}
        final java.util.ArrayList<Tracks.Group> groups=new java.util.ArrayList<>();
        final java.util.ArrayList<Integer> indices=new java.util.ArrayList<>();
        java.util.ArrayList<CharSequence> labels=new java.util.ArrayList<>();
        labels.add("Автоматически");labels.add("Выключить");
        TrackSelectionParameters params=current.getTrackSelectionParameters();
        int selected=params.disabledTrackTypes.contains(type)?1:0;
        for(Tracks.Group group:current.getCurrentTracks().getGroups()){
            if(group.getType()!=type)continue;
            for(int i=0;i<group.length;i++){
                if(!group.isTrackSupported(i))continue;
                Format format=group.getTrackFormat(i);groups.add(group);indices.add(i);
                String language=format.language==null||format.language.equals("und")?"":format.language;
                String name=format.label==null||format.label.isEmpty()?"Дорожка "+groups.size():format.label;
                if(!language.isEmpty())name+=" · "+language;
                if(type==C.TRACK_TYPE_AUDIO&&format.channelCount>0)name+=" · "+format.channelCount+" кан.";
                labels.add(name);TrackSelectionOverride override=params.overrides.get(group.getMediaTrackGroup());
                if(selected!=1&&override!=null&&override.trackIndices.contains(i))selected=labels.size()-1;
            }
        }
        if(groups.isEmpty()){new VeyraDialog.Builder(this).setTitle(type==C.TRACK_TYPE_TEXT?"Субтитры":"Аудиодорожки").setMessage("В этом файле нет доступных дорожек данного типа.").setPositiveButton("Закрыть",null).show();return;}
        new VeyraDialog.Builder(this).setTitle(type==C.TRACK_TYPE_TEXT?"Субтитры":"Аудиодорожки")
            .setSingleChoiceItems(labels.toArray(new CharSequence[0]),selected,(d,index)->{
                if(player!=current||videoService==null||!videoService.owns(current)){d.dismiss();return;}
                TrackSelectionParameters.Builder builder=current.getTrackSelectionParameters().buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type,index==1);
                if(index>=2){int i=index-2;builder.setOverrideForType(new TrackSelectionOverride(groups.get(i).getMediaTrackGroup(),indices.get(i)));}
                current.setTrackSelectionParameters(builder.build());d.dismiss();
            }).setNegativeButton("Закрыть",null).show();
    }

    private void toggleFit(){
        boolean fill=!prefs.bool("video_fill",false);prefs.flag("video_fill",fill);
        playerView.setResizeMode(fill?AspectRatioFrameLayout.RESIZE_MODE_ZOOM:AspectRatioFrameLayout.RESIZE_MODE_FIT);
        if(fitLabel!=null)fitLabel.setText(fill?"Заполнить":"Вписать");
        if(immersiveFitAction!=null)immersiveFitAction.setText(fill?"Заполнить":"Вписать");
    }
    private void togglePlayback(){
        if(player==null||videoService==null||!videoService.owns(player)){disconnect();initPlayer();return;}
        if(player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED)videoService.pause();else videoService.resumePlayback();
        updateNormalPlay();
    }
    private void updateNormalPlay(){
        if(normalPlay==null||player==null)return;
        ImageView icon=(ImageView)normalPlay.getChildAt(0);
        style.motionIcon(icon,(player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED)?R.drawable.ic_pause:R.drawable.ic_play);
        icon.setColorFilter(style.onAccent);
        normalPlay.setContentDescription((player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED)?"Пауза":"Воспроизвести");
    }
    private void seek(long delta){if(player==null)return;
        long p=Math.max(0,player.getCurrentPosition()+delta);long d=player.getDuration();
        if(d>0)p=Math.min(p,d);if(videoService!=null)videoService.seekTo(p);refreshTime();}
    private void refreshTime(){if(player==null||time==null)return;
        long position=Math.max(0,player.getCurrentPosition());
        long duration=Math.max(0,player.getDuration());
        if(!draggingProgress&&!gestureSeeking){
            Style.label(time,MediaItem.clock(position));
            Style.label(remainingTime,"−"+MediaItem.clock(Math.max(0,duration-position)));
            if(progress!=null){int value=VideoUiPolicy.progress(position,duration);if(progress.getProgress()!=value)progress.setProgress(value);
                int buffered=VideoUiPolicy.progress(player.getBufferedPosition(),duration);if(progress.getSecondaryProgress()!=buffered)progress.setSecondaryProgress(buffered); }
        }
        updateNormalPlay();
    }
    private void showError(String heading,String detail){
        if(fullscreen)fullscreen(false,false);
        handler.removeCallbacks(frameTimeout);
        if(player!=null)player.pause();
        feedback.setText(heading+"\n"+detail);
        feedback.setPadding(style.dp(15),style.dp(20),style.dp(15),style.dp(20));
        feedback.setVisibility(View.VISIBLE);
        feedback.append("\n\nНажмите, чтобы повторить");feedback.setOnClickListener(v->{if(videoService!=null&&player!=null&&videoService.owns(player)){videoService.resumePlayback();feedback.setVisibility(View.GONE);}else{disconnect();initPlayer();}});
        Toast.makeText(this,heading,Toast.LENGTH_LONG).show();
    }
    private void initPlayer(){
        if(bound||uri==null)return;
        try{
            VideoPlaybackService.screenVisible(uri.toString());
            Intent intent=VideoPlaybackService.openIntent(this,uri.toString(),title);
            if(!VideoPlaybackService.matches(uri.toString()))startForegroundService(intent);
            bound=bindService(intent,connection,Context.BIND_AUTO_CREATE);
            if(!bound)showError("Не удалось запустить видео","Сервис воспроизведения недоступен.");
        }catch(RuntimeException e){showError("Не удалось запустить видео",e.getClass().getSimpleName());}
    }
    private void attachPlayer(ExoPlayer shared){
        detachPlayer();player=shared;firstFrame=false;
        if(player==null){showError("Ошибка запуска видео","Не удалось создать видеоплеер.");return;}
        feedback.setOnClickListener(null);feedback.setClickable(false);feedback.setText("Загрузка видео…");
        feedback.setVisibility(player.getPlaybackState()==Player.STATE_BUFFERING?View.VISIBLE:View.GONE);
        uiListener=new Player.Listener(){
            @Override public void onPlaybackStateChanged(int state){
                if(state==Player.STATE_READY){feedback.setVisibility(View.GONE);handler.removeCallbacks(frameTimeout);handler.postDelayed(frameTimeout,15000);}
                else if(state==Player.STATE_BUFFERING){feedback.setText("Загрузка видео…");feedback.setVisibility(View.VISIBLE);}
                else if(state==Player.STATE_ENDED){feedback.setVisibility(View.GONE);}
                refreshTime();syncScreenOn();updateVideoDetails();
            }
            @Override public void onIsPlayingChanged(boolean playing){if(playing&&!firstFrame){handler.removeCallbacks(frameTimeout);handler.postDelayed(frameTimeout,15000);}updateNormalPlay();}
            @Override public void onPlayWhenReadyChanged(boolean play,int reason){updateNormalPlay();syncScreenOn();}
            @Override public void onRenderedFirstFrame(){firstFrame=true;feedback.setVisibility(View.GONE);handler.removeCallbacks(frameTimeout);}
            @Override public void onVideoSizeChanged(VideoSize size){normalStage.post(VideoActivity.this::resizePreview);updateVideoDetails();}
            @Override public void onTracksChanged(Tracks tracks){updateVideoDetails();}
            @Override public void onPlayerError(PlaybackException e){showError("Не удалось воспроизвести видео","Код ошибки: "+e.errorCode);}
        };
        player.addListener(uiListener);playerView.setPlayer(player);resizePreview();refreshTime();updateVideoDetails();syncScreenOn();
        if(player.isPlaying()&&!firstFrame){handler.removeCallbacks(frameTimeout);handler.postDelayed(frameTimeout,15000);}
        if(player.getPlayerError()!=null)showError("Не удалось воспроизвести видео","Код ошибки: "+player.getPlayerError().errorCode);
    }
    private void savePosition(){if(videoService!=null)videoService.savePosition();}
    private void detachPlayer(){
        handler.removeCallbacks(frameTimeout);
        if(player!=null){if(uiListener!=null)player.removeListener(uiListener);playerView.setPlayer(null);}
        player=null;uiListener=null;syncScreenOn();
    }
    private void pickSpeed(){
        final int[] speeds={50,75,100,125,150,175,200};
        final String[] labels={"0.50×","0.75×","1.00×","1.25×","1.50×","1.75×","2.00×"};
        new VeyraDialog.Builder(this).setTitle("Скорость просмотра")
            .setItems(labels,(d,index)->{prefs.putNumber("video_speedPct",speeds[index]);
                if(player!=null)player.setPlaybackSpeed(speeds[index]/100f);
                if(speedLabel!=null)speedLabel.setText(labels[index]);}).show();
    }

    private void enterPip(){
        if(player==null)return;
        if(Build.VERSION.SDK_INT<26){Toast.makeText(this,"PiP недоступен",Toast.LENGTH_SHORT).show();return;}
        try{
            pipRestoreNormal=!fullscreen;
            if(!fullscreen)fullscreen(true,false);
            pipRequested=true;
            playerView.setUseController(false);
            immersiveHeader.setVisibility(View.GONE);immersiveFitAction.setVisibility(View.GONE);
            VideoSize size=player.getVideoSize();
            float aspect=size.width>0&&size.height>0?(size.width*size.pixelWidthHeightRatio)/size.height:16f/9f;
            if(size.unappliedRotationDegrees==90||size.unappliedRotationDegrees==270)aspect=1f/Math.max(.01f,aspect);
            aspect=Math.max(.43f,Math.min(2.30f,aspect));
            boolean ok=enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(Math.round(aspect*1000),1000)).build());
            if(!ok){pipRequested=false;playerView.setUseController(fullscreen);immersiveHeader.setVisibility(View.VISIBLE);immersiveFitAction.setVisibility(View.VISIBLE);if(pipRestoreNormal)fullscreen(false,false);}
        }catch(Exception e){pipRequested=false;playerView.setUseController(fullscreen);immersiveHeader.setVisibility(View.VISIBLE);immersiveFitAction.setVisibility(View.VISIBLE);
            if(pipRestoreNormal)fullscreen(false,false);Toast.makeText(this,"PiP недоступен",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onStart(){super.onStart();if(uri==null)return;restoreBrightness();initPlayer();handler.removeCallbacks(ticker);handler.post(ticker);}
    @Override protected void onResume(){super.onResume();restoreBrightness();}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus)restoreBrightness();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);String next=intent.getStringExtra("uri");if(next!=null&&uri!=null&&!next.equals(uri.toString())){setIntent(intent);recreate();}}
    @Override protected void onUserLeaveHint(){super.onUserLeaveHint();
        if(PlaybackPolicy.autoPip(player!=null&&player.getPlayWhenReady(),prefs.bool("pause_video_background",false),prefs.bool("video_auto_pip",false),isInPictureInPictureMode()))enterPip();}
    @Override protected void onPause(){savePosition();super.onPause();}
    @Override protected void onStop(){
        handler.removeCallbacks(ticker);savePosition();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean pip=isInPictureInPictureMode()||pipRequested;
        PlaybackPolicy.Exit decision=PlaybackPolicy.videoExit(isFinishing(),isChangingConfigurations(),pip,prefs.bool("pause_video_background",false));
        if(uri!=null)VideoPlaybackService.screenExit(uri.toString(),decision);
        if(!pip||isFinishing())disconnect();
        super.onStop();
    }
    private void disconnect(){detachPlayer();if(bound){bound=false;unbindService(connection);}videoService=null;}
    @Override public void onPictureInPictureModeChanged(boolean inPip,Configuration cfg){
        super.onPictureInPictureModeChanged(inPip,cfg);pipRequested=inPip;restoreBrightness();syncScreenOn();
        immersiveHeader.setVisibility(inPip?View.GONE:View.VISIBLE);
        immersiveFitAction.setVisibility(inPip?View.GONE:View.VISIBLE);
        if(!inPip){savePosition();if(pipRestoreNormal&&fullscreen)fullscreen(false,false);}
        if(playerView!=null)playerView.setUseController(!inPip&&fullscreen);
    }
    @Override public void onConfigurationChanged(Configuration cfg){super.onConfigurationChanged(cfg);restoreBrightness();
        if(fullscreen&&Build.VERSION.SDK_INT>=20){root.requestApplyInsets();if(!pipRequested&&!isInPictureInPictureMode())playerView.setFullscreenButtonState(true);}
        else if(normalStage!=null)normalStage.post(this::resizePreview);}
    @Override public void onBackPressed(){if(fullscreen){fullscreen(false,false);return;}savePosition();super.onBackPressed();}
    @Override protected void onDestroy(){if(videoToolsDialog!=null)videoToolsDialog.dismiss();savePosition();if(isFinishing()&&videoService!=null&&videoService.owns(player))videoService.stopPlayback();disconnect();handler.removeCallbacksAndMessages(null);
        if(fullscreen)getWindow().getDecorView().setSystemUiVisibility(0);super.onDestroy();}
}
