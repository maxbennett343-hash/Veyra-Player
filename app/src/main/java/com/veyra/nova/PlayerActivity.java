package com.veyra.nova;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.Locale;

/** Veyra now-playing: compact expressive design, true album art and clear controls. */
public final class PlayerActivity extends Activity {
    private Style s;
    private Prefs prefs;
    private TextView track,artist,play,elapsed,remaining,repeatStatus,shuffleStatus,speed,sleep,shuffleLabel,repeatLabel;
    private ImageView art,favoriteIcon;
    private FrameLayout favoriteButton;
    private SeekBar seek;
    private WaveView wave;
    private WaveView fullSpectrum;
    private AuroraMotionView motion;
    private FrameLayout playBox;
    private boolean scrubbing=false;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable ticker=new Runnable(){@Override public void run(){update();handler.postDelayed(this,850);}};
    private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){update();}};

    @Override public void onCreate(Bundle state){
        prefs=new Prefs(this);
        setTheme(prefs.dark()?R.style.VeyraDark:R.style.VeyraLight);
        super.onCreate(state);
        s=new Style(this);s.window(this);
        createScreen();
    }

    private void createScreen(){
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout content=s.vertical();content.setGravity(Gravity.CENTER_HORIZONTAL);
        int screenDp=getResources().getConfiguration().screenWidthDp;
        int insetDp=screenDp<360?16:23;
        content.setPadding(s.dp(insetDp),s.dp(12),s.dp(insetDp),s.dp(29));
        scroll.addView(content);

        LinearLayout toolbar=s.horizontal();
        FrameLayout back=s.iconCircle(R.drawable.ic_back,52,false);back.setBackground(s.flatRipple(22));
        back.setContentDescription("Вернуться к медиатеке");back.setOnClickListener(v->finish());toolbar.addView(back);
        LinearLayout location=s.vertical();location.setGravity(Gravity.CENTER);
        TextView header=s.text("Сейчас играет",19,true);header.setGravity(Gravity.CENTER);
        location.addView(header);
        toolbar.addView(location,new LinearLayout.LayoutParams(0,-2,1));
        FrameLayout more=s.iconCircle(R.drawable.ic_more,52,false);more.setBackground(s.flatRipple(22));
        more.setContentDescription("Дополнительные действия");
        more.setOnClickListener(v->showOptions());toolbar.addView(more);
        content.addView(toolbar,s.wide(22));

        int artworkSide=Math.max(112,Math.min(400,Math.min(screenDp-2*insetDp-4,getResources().getConfiguration().screenHeightDp-330)));
        FrameLayout frame=new FrameLayout(this);
        frame.setBackground(s.shape(s.card,24));frame.setClipToOutline(true);
        frame.setElevation(s.dp(3));
        art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setImageResource(Artwork.fallbackResource(this));
        FrameLayout.LayoutParams inner=new FrameLayout.LayoutParams(-1,-1);
        boolean spectrumOnly=prefs.bool("wave_only",false);
        boolean separateWave=!spectrumOnly&&prefs.bool("decorative_wave",false);
        if(spectrumOnly){
            // Full-height animated spectrum is an alternative to album artwork, not a photo overlay.
            GradientDrawable spectrumBackground=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{s.bg,s.raised,s.bg});
            spectrumBackground.setCornerRadius(s.dp(24));frame.setBackground(spectrumBackground);
            fullSpectrum=new WaveView(this);fullSpectrum.setContentDescription("Анимированный спектр Veyra");
            frame.addView(fullSpectrum,inner);
        }else{
            frame.addView(art,inner);
            // Subtle glow while music plays. Embedded artwork is always used when present.
            if(!separateWave && s.motionEnabled() && prefs.bool("animated_cover",true)){
                motion=new AuroraMotionView(this);
                motion.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                frame.addView(motion,new FrameLayout.LayoutParams(-1,s.dp(102),Gravity.BOTTOM));
            }
        }
        LinearLayout.LayoutParams artworkParams=new LinearLayout.LayoutParams(s.dp(artworkSide),s.dp(artworkSide));
        artworkParams.bottomMargin=s.dp(19);content.addView(frame,artworkParams);

        LinearLayout meta=s.horizontal();meta.setGravity(Gravity.TOP);
        LinearLayout names=s.vertical();
        track=s.text("Выберите композицию",27,true);
        track.setMaxLines(2);track.setEllipsize(TextUtils.TruncateAt.END);track.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        names.addView(track,s.wide(5));
        artist=s.muted("Veyra Player",15);artist.setSingleLine();artist.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(artist);meta.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        // True native 24dp vector avoids clipping caused by a padded 25sp heart glyph.
        favoriteButton=s.iconCircle(R.drawable.ic_heart,56,false);favoriteButton.setBackground(s.flatRipple(24));
        favoriteIcon=(ImageView)favoriteButton.getChildAt(0);
        favoriteButton.setContentDescription("Добавить в избранное");
        favoriteButton.setOnClickListener(v->{MediaItem item=PlaybackService.current();
            if(item!=null){prefs.favoriteToggle(item);update();}});
        LinearLayout.LayoutParams favoriteLp=new LinearLayout.LayoutParams(s.dp(56),s.dp(56));
        favoriteLp.leftMargin=s.dp(10);favoriteLp.topMargin=s.dp(6);favoriteLp.gravity=Gravity.TOP;meta.addView(favoriteButton,favoriteLp);
        content.addView(meta,s.wide(18));

        // Decorative bars are opt-in; default display prioritizes real cover art and controls.
        if(separateWave){
            wave=new WaveView(this);
            wave.setContentDescription("Декоративная звуковая волна");
            content.addView(wave,new LinearLayout.LayoutParams(-1,s.dp(42)));
        }

        seek=new SeekBar(this);seek.setMax(1000);seek.setMinimumHeight(s.dp(44));seek.setPadding(s.dp(6),0,s.dp(6),0);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(s.accent));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(s.accent));
        seek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(s.border));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user){if(user){
                long to=PlaybackService.duration*value/1000L;
                elapsed.setText(MediaItem.clock(to));
            }}
            @Override public void onStartTrackingTouch(SeekBar bar){scrubbing=true;}
            @Override public void onStopTrackingTouch(SeekBar bar){
                scrubbing=false;
                long to=PlaybackService.duration*bar.getProgress()/1000L;
                PlaybackService.send(PlayerActivity.this,PlaybackService.SEEK,(int)Math.min(Integer.MAX_VALUE,to));
            }
        });
        content.addView(seek,s.wide(3));
        LinearLayout times=s.horizontal();
        elapsed=s.muted("0:00",13);times.addView(elapsed,new LinearLayout.LayoutParams(0,-2,1));
        remaining=s.muted("−0:00",13);remaining.setGravity(Gravity.END);times.addView(remaining,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(times,s.wide(20));

        // A wide, three-button transport makes play/skip easier to reach.
        LinearLayout controls=s.horizontal();controls.setGravity(Gravity.CENTER);
        int available=screenDp-2*insetDp;
        int mainSize=MotionMath.transportMain(available),skip=MotionMath.transportSkip(available);
        control(controls,R.drawable.ic_previous,skip,false,"Предыдущая композиция",()->PlaybackService.send(this,PlaybackService.PREV));
        playBox=s.iconCircle(R.drawable.ic_play,mainSize,true);
        playBox.setContentDescription("Воспроизвести или приостановить");
        playBox.setOnClickListener(v->PlaybackService.send(this,PlaybackService.TOGGLE));
        play=new TextView(this);play.setVisibility(View.GONE);
        LinearLayout.LayoutParams pLp=new LinearLayout.LayoutParams(s.dp(mainSize),s.dp(mainSize));
        pLp.leftMargin=s.dp(MotionMath.transportSpacing(available));pLp.rightMargin=s.dp(MotionMath.transportSpacing(available));controls.addView(playBox,pLp);
        control(controls,R.drawable.ic_next,skip,false,"Следующая композиция",()->PlaybackService.send(this,PlaybackService.NEXT));
        content.addView(controls,s.wide(16));

        LinearLayout modes=s.horizontal();modes.setGravity(Gravity.CENTER);
        FrameLayout shuffle=s.iconCircle(R.drawable.ic_shuffle,48,false);
        shuffleLabel=s.text("Перемешивание",13,true);shuffleLabel.setMaxLines(2);
        modeChip(modes,shuffle,shuffleLabel,()->{PlaybackService.shuffle=!PlaybackService.shuffle;prefs.flag("shuffle",PlaybackService.shuffle);update();});
        FrameLayout repeating=s.iconCircle(R.drawable.ic_repeat,48,false);
        repeatLabel=s.text("Повтор выключен",13,true);repeatLabel.setMaxLines(2);
        modeChip(modes,repeating,repeatLabel,()->{PlaybackService.repeat=(PlaybackService.repeat+1)%3;prefs.putNumber("repeat",PlaybackService.repeat);update();});
        shuffleStatus=s.muted("",0);shuffleStatus.setTag(shuffle);
        repeatStatus=s.muted("",0);repeatStatus.setTag(repeating);
        content.addView(modes,s.wide(9));
        LinearLayout tools=s.horizontal();tools.setGravity(Gravity.CENTER);
        speed=tool(tools,R.drawable.ic_speed,"1.00×",this::pickSpeed);
        sleep=tool(tools,R.drawable.ic_timer,"Таймер",this::pickSleep);
        tool(tools,R.drawable.ic_queue,"Очередь",this::showQueue);
        content.addView(tools,s.wide(10));

        s.insets(scroll);setContentView(s.screen(scroll));s.appear(content);update();
    }

    private void modeChip(LinearLayout row,FrameLayout icon,TextView label,Runnable click){
        LinearLayout box=s.horizontal();box.setMinimumHeight(s.dp(56));box.setPadding(s.dp(3),0,s.dp(6),0);
        box.setBackground(s.touch(s.shape(s.card,17)));
        icon.setBackground(s.flatRipple(18));icon.setContentDescription(label.getText());
        icon.setOnClickListener(v->click.run());box.addView(icon,new LinearLayout.LayoutParams(s.dp(48),s.dp(48)));
        label.setEllipsize(TextUtils.TruncateAt.END);box.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        box.setOnClickListener(v->click.run());s.pressMotion(box);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=s.dp(3);lp.rightMargin=s.dp(3);row.addView(box,lp);
    }
    private TextView tool(LinearLayout row,int icon,String label,Runnable click){
        LinearLayout box=s.vertical();box.setGravity(Gravity.CENTER);box.setPadding(0,s.dp(8),0,s.dp(8));
        box.setBackground(s.flatRipple(18));box.setFocusable(true);box.setOnClickListener(v->click.run());s.pressMotion(box);
        ImageView glyph=new ImageView(this);glyph.setImageResource(icon);glyph.setColorFilter(s.accent);
        box.addView(glyph,new LinearLayout.LayoutParams(s.dp(29),s.dp(29)));
        TextView caption=s.text(label,12,true);caption.setGravity(Gravity.CENTER);caption.setMaxLines(1);caption.setEllipsize(TextUtils.TruncateAt.END);box.addView(caption,s.wide(0));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,s.dp(72),1);lp.leftMargin=s.dp(3);lp.rightMargin=s.dp(3);row.addView(box,lp);return caption;
    }
    private FrameLayout control(LinearLayout row,int icon,int diameter,boolean primary,String hint,Runnable click){
        FrameLayout view=s.iconCircle(icon,diameter,primary);
        view.setContentDescription(hint);
        view.setOnClickListener(v->click.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(s.dp(diameter),s.dp(diameter));
        lp.leftMargin=s.dp(2);lp.rightMargin=s.dp(2);row.addView(view,lp);
        return view;
    }
    private void tintControl(FrameLayout control,boolean enabled){
        if(control.getChildCount()>0 && control.getChildAt(0) instanceof ImageView){
            ((ImageView)control.getChildAt(0)).setColorFilter(enabled?s.accent:s.text);
            control.setAlpha(1f);
        }
    }
    private void update(){
        if(track==null)return;
        String name=PlaybackService.title.isEmpty()?"Выберите композицию":PlaybackService.title;
        if(!name.contentEquals(track.getText()))track.setText(name);
        String author=PlaybackService.artist.isEmpty()?"":PlaybackService.artist;
        if(!author.contentEquals(artist.getText()))artist.setText(author);
        FrameLayout button=playBox;
        if(button!=null&&button.getChildCount()>0 && button.getChildAt(0) instanceof ImageView){
            s.motionIcon((ImageView)button.getChildAt(0),PlaybackService.playing?R.drawable.ic_pause:R.drawable.ic_play);
            button.setContentDescription(PlaybackService.playing?"Пауза":"Воспроизвести");
        }
        FrameLayout shuffleControl=(FrameLayout)shuffleStatus.getTag();
        tintControl(shuffleControl,PlaybackService.shuffle);shuffleControl.setSelected(PlaybackService.shuffle);
        Style.label(shuffleLabel,PlaybackService.shuffle?"Случайный порядок":"По порядку");shuffleLabel.setTextColor(PlaybackService.shuffle?s.accent:s.sub);
        shuffleControl.setContentDescription(PlaybackService.shuffle?"Перемешивание включено":"Перемешивание выключено");
        FrameLayout repeatControl=(FrameLayout)repeatStatus.getTag();
        tintControl(repeatControl,PlaybackService.repeat!=0);repeatControl.setSelected(PlaybackService.repeat!=0);
        Style.icon((ImageView)repeatControl.getChildAt(0),PlaybackService.repeat==2?R.drawable.ic_repeat_one:R.drawable.ic_repeat);
        String repeatText=PlaybackService.repeat==2?"Повтор трека":PlaybackService.repeat==1?"Повтор очереди":"Без повтора";
        repeatControl.setContentDescription(repeatText);Style.label(repeatLabel,repeatText);repeatLabel.setTextColor(PlaybackService.repeat!=0?s.accent:s.sub);
        if(wave!=null)wave.setPlaying(PlaybackService.playing);
        if(fullSpectrum!=null)fullSpectrum.setPlaying(PlaybackService.playing);
        if(motion!=null)motion.setPlaying(PlaybackService.playing);
        if(!scrubbing){
            long dur=Math.max(0,PlaybackService.duration),pos=Math.max(0,PlaybackService.position);
            int progress=dur>0?(int)Math.min(1000,pos*1000L/dur):0;
            if(seek.getProgress()!=progress)seek.setProgress(progress);
            Style.label(elapsed,MediaItem.clock(pos));Style.label(remaining,"−"+MediaItem.clock(Math.max(0,dur-pos)));
        }
        Style.label(speed,String.format(Locale.ROOT,"%.2f×",PlaybackService.speed));
        Style.label(sleep,PlaybackService.sleepUntil>System.currentTimeMillis()?"Таймер вкл.":"Таймер");
        MediaItem item=PlaybackService.current();
        if(item!=null){
            if(!prefs.bool("wave_only",false))Artwork.set(this,item,art,768);
            boolean loved=prefs.favorite(item);
            s.motionIcon(favoriteIcon,loved?R.drawable.ic_heart_filled:R.drawable.ic_heart);
            favoriteIcon.setColorFilter(loved?s.accent:s.text);
            favoriteButton.setContentDescription(loved?"Удалить из избранного":"Добавить в избранное");
        }
    }
    private void pickSpeed(){
        float[] values={.5f,.75f,1f,1.25f,1.5f,1.75f,2f};
        String[] names={"0.50×","0.75×","1.00×","1.25×","1.50×","1.75×","2.00×"};
        new VeyraDialog.Builder(this).setTitle("Скорость воспроизведения")
            .setItems(names,(d,n)->PlaybackService.send(this,PlaybackService.SPEED,Math.round(values[n]*100))).show();
    }
    private void pickSleep(){
        int[] min={0,10,15,30,45,60,90};
        String[] names={"Выключить","10 минут","15 минут","30 минут","45 минут","1 час","1 час 30 минут"};
        new VeyraDialog.Builder(this).setTitle("Таймер сна")
            .setItems(names,(d,n)->{PlaybackService.sleepUntil=min[n]==0?0:System.currentTimeMillis()+min[n]*60000L;update();}).show();
    }
    private void showQueue(){
        java.util.List<MediaItem> items=PlaybackService.queueSnapshot();
        if(items.isEmpty()){new VeyraDialog.Builder(this).setTitle("Очередь пуста").setMessage("Выберите музыку в медиатеке.").setPositiveButton("Закрыть",null).show();return;}
        String[] labels=new String[items.size()];int active=PlaybackService.queueIndex();
        for(int i=0;i<items.size();i++){MediaItem m=items.get(i);labels[i]=(i==active?"▶  ":(i+1)+".  ")+m.title+"\n"+m.artist+" · "+MediaItem.clock(m.durationMs);}
        new VeyraDialog.Builder(this).setTitle("Очередь · "+items.size())
            .setItems(labels,(d,n)->PlaybackService.send(this,PlaybackService.SELECT,n))
            .setNeutralButton("Изменить",(d,w)->editQueue()).setNegativeButton("Закрыть",null).show();
    }
    private void editQueue(){
        java.util.List<MediaItem> items=PlaybackService.queueSnapshot();
        if(items.isEmpty()){showQueue();return;}
        String[] names=new String[items.size()];int active=PlaybackService.queueIndex();
        for(int i=0;i<items.size();i++)names[i]=(i==active?"▶  ":(i+1)+".  ")+items.get(i).title;
        new VeyraDialog.Builder(this).setTitle("Изменить очередь")
            .setItems(names,(d,index)->queueItemActions(index))
            .setNegativeButton("Назад",(d,w)->showQueue()).show();
    }
    private void queueItemActions(int index){
        java.util.List<MediaItem> items=PlaybackService.queueSnapshot();
        if(index<0||index>=items.size()){editQueue();return;}
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> actions=new java.util.ArrayList<>();
        if(index>0){labels.add("Выше");actions.add(()->PlaybackService.moveQueueItem(index,index-1));}
        if(index+1<items.size()){labels.add("Ниже");actions.add(()->PlaybackService.moveQueueItem(index,index+1));}
        if(index!=PlaybackService.queueIndex()){labels.add("Убрать из очереди");actions.add(()->PlaybackService.removeQueueItem(index));}
        if(labels.isEmpty()){editQueue();return;}
        new VeyraDialog.Builder(this).setTitle(items.get(index).title)
            .setItems(labels.toArray(new String[0]),(d,n)->{actions.get(n).run();editQueue();})
            .setNegativeButton("Назад",(d,w)->editQueue()).show();
    }
    private void showOptions(){
        new VeyraDialog.Builder(this).setTitle("Сейчас играет")
            .setItems(new String[]{prefs.bool("wave_only",false)?"Показывать обложку":"Показывать только анимацию",
                "Показать очередь","Остановить воспроизведение","Скорость","Таймер сна"},(d,n)->{
                switch(n){
                    case 0:prefs.flag("wave_only",!prefs.bool("wave_only",false));recreate();break;
                    case 1:showQueue();break;
                    case 2:PlaybackService.send(this,PlaybackService.STOP);finish();break;
                    case 3:pickSpeed();break;
                    case 4:pickSleep();break;
                }
            }).show();
    }
    @Override protected void onStart(){super.onStart();IntentFilter filter=new IntentFilter(PlaybackService.EVENT);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,filter);
        handler.post(ticker);
    }
    @Override protected void onStop(){
        if(wave!=null)wave.setPlaying(false);if(fullSpectrum!=null)fullSpectrum.setPlaying(false);if(motion!=null)motion.setPlaying(false);
        handler.removeCallbacks(ticker);
        if(isFinishing() && prefs.bool("pause_on_player_close",false))PlaybackService.pauseForBackground();
        try{unregisterReceiver(receiver);}catch(Exception ignored){}
        super.onStop();
    }
}
