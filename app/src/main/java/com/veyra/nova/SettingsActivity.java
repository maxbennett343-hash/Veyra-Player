package com.veyra.nova;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Theme, accent, animation and media visibility controls. */
public class SettingsActivity extends Activity {
    private Prefs pref;private Style s;private LinearLayout body;private int page=0;
    private ScrollView currentScroll;
    @Override public void onCreate(Bundle b){
        setTheme(new Prefs(this).dark()?R.style.VeyraDark:R.style.VeyraLight);
        super.onCreate(b);pref=new Prefs(this);page=Math.max(0,Math.min(3,pref.number("settings_page",0)));render();}
    private void render(){
        final int previousY=currentScroll==null?0:currentScroll.getScrollY();
        s=new Style(this);s.window(this);
        LinearLayout shell=s.vertical();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);scroll.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        body=s.vertical();body.setPadding(s.dp(16),s.dp(6),s.dp(16),s.dp(30));scroll.addView(body);

        LinearLayout header=s.horizontal();header.setPadding(s.dp(16),s.dp(8),s.dp(16),s.dp(8));
        FrameLayout back=s.iconCircle(R.drawable.ic_back,52,false);back.setBackground(s.flatRipple(22));back.setContentDescription("Назад");back.setOnClickListener(v->finish());header.addView(back);
        LinearLayout titleBox=s.vertical();titleBox.setPadding(s.dp(14),0,0,0);
        titleBox.addView(s.text("Настройки",26,true));
        titleBox.addView(s.muted("Veyra Player",12));
        header.addView(titleBox,new LinearLayout.LayoutParams(0,-2,1));
        shell.addView(header,s.wide(0));

        // Keep category navigation visible while scrolling through settings.
        LinearLayout tabs=s.horizontal();
        tabs.setPadding(s.dp(8),s.dp(4),s.dp(8),s.dp(4));
        tabs.setBackground(s.shape(s.card,20));
        String[] sections={"Вид","Плеер","Файлы","О Veyra"};
        int[] icons={R.drawable.ic_appearance,R.drawable.ic_sliders,R.drawable.ic_folder,R.drawable.ic_info};
        for(int i=0;i<sections.length;i++){
            final int target=i;
            boolean selected=i==page;
            LinearLayout tab=s.vertical();tab.setGravity(Gravity.CENTER);
            tab.setMinimumHeight(s.dp(68));
            tab.setBackground(s.flatRipple(16));
            ImageView glyph=new ImageView(this);glyph.setImageResource(icons[i]);
            glyph.setColorFilter(selected?s.onAccent:s.sub);
            FrameLayout marker=new FrameLayout(this);marker.setBackground(selected?s.solid(s.accent,18):s.shape(android.graphics.Color.TRANSPARENT,18));
            marker.addView(glyph,new FrameLayout.LayoutParams(s.dp(30),s.dp(30),Gravity.CENTER));
            tab.addView(marker,new LinearLayout.LayoutParams(s.dp(52),s.dp(38)));
            TextView label=s.text(sections[i],11,true);label.setGravity(Gravity.CENTER);
            label.setTextColor(selected?s.accent:s.sub);
            label.setMaxLines(1);tab.addView(label,s.wide(0));
            tab.setContentDescription("Настройки: "+sections[i]);tab.setSelected(selected);
            tab.setFocusable(true);s.pressMotion(tab);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(i>0)lp.leftMargin=s.dp(4);tabs.addView(tab,lp);
            tab.setOnClickListener(v->{if(page!=target){page=target;pref.putNumber("settings_page",target);currentScroll=null;render();}});
        }
        LinearLayout.LayoutParams tabsLp=new LinearLayout.LayoutParams(-1,-2);
        tabsLp.setMargins(s.dp(16),s.dp(4),s.dp(16),s.dp(8));shell.addView(tabs,tabsLp);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        if(page==0){
            heading("Тема интерфейса");
            themeSelector();
            heading("Цветовой акцент");
            colorSelector();
            heading("Шрифт и размер текста");
            fontSelector();
            heading("Стекло и прозрачность");
            glassSelector();
            heading("Обложки по умолчанию");
            explanatory("Выбери оформление для треков без встроенной обложки. Оригинальные обложки песен сохраняются.");

            coverSelector();
            heading("Движение");
            toggle("Плавные переходы","Анимации интерфейса", "animations",true,false);
            toggle("Живая обложка","Плавное световое движение поверх обложки только во время музыки", "animated_cover",true,false);
            toggle("Декоративный визуализатор","Анимированные полосы под обложкой", "decorative_wave",false,false);
            heading("Экран музыки");
            toggle("Спектр вместо обложки","Скрыть изображение и показывать большую анимацию полос. Режим доступен также из меню плеера.", "wave_only",false,false);
            animationSpeedChoice();
        }else if(page==1){
            heading("Продолжение воспроизведения");

            toggle("Пауза музыки при сворачивании","Приостанавливать музыку при выходе в другое приложение.", "pause_on_background",false,false);

            toggle("Пауза при закрытии экрана музыки","Закрыть экран — не значит потерять текущий трек", "pause_on_player_close",false,false);
            TextView continueSong=s.pill("▶  Продолжить последний трек",false);
            continueSong.setOnClickListener(v->startActivity(new Intent(this,MainActivity.class)
                .putExtra("continue_last",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)));
            body.addView(continueSong,s.wide(14));

            heading("Видео");
            toggle("Пауза видео при сворачивании","Если выключено, звук видео продолжает играть в фоне.","pause_video_background",false,false);
            toggle("Автоматическое мини-окно","При выходе домой — картинка в картинке (если разрешено системой).","video_auto_pip",false,false);
            toggle("Поворот в полный экран","Альбомная ориентация при разворачивании", "video_rotate",true,false);
            toggle("Жесты перемотки","Свайп по кадру для перемотки", "video_seek_gesture",true,false);
            toggle("Яркость и громкость жестами","В обычном просмотре: свайп вверх или вниз слева — яркость, справа — громкость.","video_vertical_gestures",true,false);
            toggle("Повтор видео","Повторять открытый ролик до остановки.","video_repeat",false,false);
            int brightness=VideoBrightness.normalize(pref.number("video_brightness",-1));
            TextView brightnessMode=s.action(brightness<0?"Яркость видео · системная":"Яркость видео · "+brightness+"%");
            brightnessMode.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Яркость видео").setMessage("Ручное значение сохраняется автоматически в настройках просмотра. Системный режим использует яркость Android.")
                .setNegativeButton("Закрыть",null).setPositiveButton("Системная",(d,w)->{pref.putNumber("video_brightness",-1);render();}).show());body.addView(brightnessMode,s.wide(8));
            toggle("Заполнять экран", "Кадр растягивается до границ: часть изображения может обрезаться. Вписывание сохраняет весь кадр.", "video_fill",false,false);

            heading("Звук и эффекты");
            soundQualityChoice();
            explanatory("По умолчанию установлен высокий уровень качества звука. Это профиль аудиоэффектов, а не повышение исходного битрейта.");
            toggle("Системный эквалайзер","Доступен при поддержке аудиоэффектов устройством", "eq_enabled",false,false);
            equalizerChoice();
        }else if(page==2){
            heading("Медиатека");
            toggle("Значки форматов","Показывать MP3, FLAC, M4A и другие форматы у файлов без обложки","file_badges",true,false);
            toggle("Компактный список","Больше файлов на экране медиатеки","compact_library",false,false);
            toggle("Музыка","Показывать музыку в библиотеке","audio",true,false);
            toggle("Видео","Показывать локальные видео","video",true,false);
            toggle("Все аудиозаписи","В том числе голосовые заметки и короткие звуки","all_sounds",false,false);
            durationChoice();sortChoice();
            heading("Аудиоформаты");formatGrid(Prefs.AUDIO);
            heading("Видеоформаты");formatGrid(Prefs.VIDEO);
            toggle("Другие расширения","Файлы, которые система опознала как аудио или видео", "format_OTHER",false,false);
            LinearLayout controls=s.horizontal();
            TextView all=s.pill("Все форматы",true);
            all.setOnClickListener(v->{pref.setAllFormats(true);render();});
            controls.addView(all,new LinearLayout.LayoutParams(0,-2,1));
            TextView basics=s.pill("Основные",true);
            basics.setOnClickListener(v->{pref.setAllFormats(false);
                for(String ext:new String[]{"MP3","M4A","AAC","FLAC","WAV","OGG","OPUS","MP4","MKV","WEBM","MOV"})pref.flag("format_"+ext,true);
                render();});
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-2,1);rp.leftMargin=s.dp(9);
            controls.addView(basics,rp);body.addView(controls,s.wide(14));
            heading("Скрытые файлы");
            TextView restore=s.pill("Вернуть скрытые ("+pref.hiddenCount()+")",true);
            restore.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Вернуть скрытые файлы?")
                .setMessage("Файлы на телефоне не изменятся.").setNegativeButton("Отмена",null)
                .setPositiveButton("Вернуть",(d,w)->{pref.resetHidden();render();}).show());
            body.addView(restore,s.wide(10));
        }else{
            heading("Veyra Player 4.1 Beta");
            LinearLayout about=s.panel(20);
            about.addView(s.text("Veyra Player",22,true),s.wide(5));
            about.addView(s.muted("Только локальные файлы. Без рекламы, подписок и аналитики.",14));
            s.gap(about,14);
            about.addView(s.muted("Видео: AndroidX Media3 / ExoPlayer. Музыка: Android MediaPlayer, MediaSession и системные аудиоэффекты.",12));

            body.addView(about,s.wide(16));
            TextView clearArtwork=s.pill("Очистить кэш обложек",true);
            clearArtwork.setOnClickListener(v->{
                Artwork.clearCache(this);
                Toast.makeText(this,"Миниатюры будут заново загружаться при открытии",Toast.LENGTH_SHORT).show();
            });
            body.addView(clearArtwork,s.wide(12));
            TextView reset=s.pill("Сбросить оформление и фильтры",true);
            reset.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Сбросить настройки?")
                .setMessage("Избранное, плейлисты и сохранённые позиции останутся.")
                .setNegativeButton("Отмена",null).setPositiveButton("Сбросить",(d,w)->{
                    for(String key:new String[]{"dark","theme_mode","accent","glass_level","glass_enabled","glass_transparency","motion_speed","animations","animated_cover","decorative_wave","wave_only","video_rotate","video_seek_gesture","audio","video","all_sounds","minimum","sort","format_OTHER","sound_quality"}){
                        if(key.equals("accent")||key.equals("minimum")||key.equals("theme_mode")||key.equals("glass_level")||key.equals("glass_transparency")||key.equals("motion_speed")||key.equals("sound_quality"))
                            pref.putNumber(key,key.equals("minimum")?15:key.equals("glass_transparency")?48:key.equals("motion_speed")?100:key.equals("glass_level")?1:key.equals("sound_quality")?2:0);
                        else if(key.equals("sort"))pref.putString("sort","title");
                        else pref.flag(key,!key.equals("all_sounds")&&!key.equals("format_OTHER")&&!key.equals("decorative_wave")&&!key.equals("wave_only"));
                    }
                    pref.setAllFormats(true);pref.flag("format_OTHER",false);pref.putNumber("font_family",0);pref.putNumber("font_scale",100);render();
                }).show());
            body.addView(reset,s.wide(11));
        }
        currentScroll=scroll;
        s.insets(shell);setContentView(s.screen(shell));
        scroll.post(()->scroll.scrollTo(0,previousY));
        if(previousY==0)s.appear(body);
    }
    private void fontSelector(){
        final String[] names={"Стандартный","Средний","Компактный","Лёгкий","С засечками","Моноширинный"};
        int selected=Math.max(0,Math.min(names.length-1,pref.number("font_family",0)));
        TextView choose=s.action(names[selected]+"  ›");choose.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Шрифт интерфейса")
            .setSingleChoiceItems(names,selected,(d,i)->{pref.putNumber("font_family",i);d.dismiss();render();}).setNegativeButton("Отмена",null).show());body.addView(choose,s.wide(8));
        TextView label=s.muted("Размер текста: "+pref.number("font_scale",100)+"%",13);body.addView(label,s.wide(5));
        SeekBar scale=new SeekBar(this);scale.setMax(35);scale.setProgress(Math.max(0,Math.min(35,pref.number("font_scale",100)-85)));
        scale.setProgressTintList(android.content.res.ColorStateList.valueOf(s.accent));scale.setThumbTintList(android.content.res.ColorStateList.valueOf(s.accent));
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int n,boolean user){label.setText("Размер текста: "+(n+85)+"%");}
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){pref.putNumber("font_scale",bar.getProgress()+85);render();}
        });body.addView(scale,s.wide(8));
    }
    private void glassSelector(){
        final boolean enabled=pref.bool("glass_enabled",true);
        LinearLayout row=s.horizontal();row.setPadding(s.dp(15),s.dp(12),s.dp(12),s.dp(12));
        row.setBackground(s.touch(s.outlined(s.card,17)));
        LinearLayout labels=s.vertical();labels.addView(s.text("Прозрачные панели",15,true));
        labels.addView(s.muted(enabled?"Включено · фон виден сквозь карточки":"Выключено · непрозрачные карточки",12));
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        Switch on=new Switch(this);s.tint(on);on.setChecked(enabled);
        on.setContentDescription("Включить или выключить прозрачность");
        on.setOnCheckedChangeListener((button,value)->{pref.flag("glass_enabled",value);render();});
        row.addView(on);row.setOnClickListener(v->on.setChecked(!on.isChecked()));
        body.addView(row,s.wide(12));

        TextView opacity=s.muted("Прозрачность карточек: "+pref.number("glass_transparency",48)+"%",14);
        body.addView(opacity,s.wide(5));
        SeekBar slider=new SeekBar(this);
        slider.setMax(70);slider.setMin(20);slider.setProgress(pref.number("glass_transparency",48));
        slider.setEnabled(enabled);
        slider.setProgressTintList(android.content.res.ColorStateList.valueOf(s.accent));
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(s.accent));
        slider.setContentDescription("Степень прозрачности карточек");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar sb,int progress,boolean fromUser){
                opacity.setText("Прозрачность карточек: "+progress+"%");
            }
            @Override public void onStartTrackingTouch(SeekBar sb){}
            @Override public void onStopTrackingTouch(SeekBar sb){
                pref.putNumber("glass_transparency",sb.getProgress());render();
            }
        });
        body.addView(slider,s.wide(12));
        LinearLayout sample=s.vertical();sample.setBackground(s.outlined(s.card,20));
        sample.setPadding(s.dp(17),s.dp(14),s.dp(17),s.dp(14));
        sample.addView(s.text("Предпросмотр",16,true),s.wide(4));
        sample.addView(s.muted("Текст остаётся контрастным",13));
        body.addView(sample,s.wide(10));

    }
    private void animationSpeedChoice(){
        final int[] speeds={60,100,145};
        final String[] labels={"Спокойный","Обычный","Динамичный"};
        int current=pref.number("motion_speed",100);
        int selected=1;for(int i=0;i<speeds.length;i++)if(speeds[i]==current)selected=i;
        final int choice=selected;
        TextView button=s.action("Темп анимации: "+labels[choice]+"  ›");
        button.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Скорость анимации полос")
            .setSingleChoiceItems(labels,choice,(dialog,index)->{
                pref.putNumber("motion_speed",speeds[index]);dialog.dismiss();render();
            }).setNegativeButton("Отмена",null).show());
        body.addView(button,s.wide(12));
    }

    private void coverSelector(){
        final int[] covers={R.drawable.cover_clean_glow,R.drawable.cover_clean_noir,R.drawable.cover_clean_rose,
            R.drawable.cover_clean_nebula,R.drawable.cover_clean_prism,R.drawable.cover_clean_stellar,R.drawable.cover_clean_aurora};
        final String[] labels={"Glow","Noir","Rose","Nebula","Prism","Stellar","Aurora"};
        int selected=pref.number("cover_style",0);
        int width=getResources().getConfiguration().screenWidthDp;
        int columns=width>=560?4:width>=340?3:2;
        int edge=Math.max(68,Math.min(140,(width-32-8*(columns-1))/columns-12));
        for(int start=0;start<covers.length;start+=columns){
            LinearLayout row=s.horizontal();row.setGravity(Gravity.TOP);
            for(int col=0;col<columns;col++){
                int i=start+col;
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                if(col>0)lp.leftMargin=s.dp(8);
                if(i>=covers.length){row.addView(new View(this),lp);continue;}
                final int index=i;
                LinearLayout column=s.vertical();column.setGravity(Gravity.CENTER);
                column.setPadding(s.dp(5),s.dp(5),s.dp(5),s.dp(9));
                android.graphics.drawable.GradientDrawable border=s.shape(index==selected?s.raised:s.card,16);
                border.setStroke(s.dp(index==selected?2:1),index==selected?s.accent:s.border);
                column.setBackground(s.touch(border));
                ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
                thumb.setImageResource(covers[i]);thumb.setBackground(s.shape(s.raised,12));thumb.setClipToOutline(true);
                column.addView(thumb,new LinearLayout.LayoutParams(s.dp(edge),s.dp(edge)));
                TextView label=s.text((index==selected?"✓ ":"")+labels[i],12,true);
                label.setGravity(Gravity.CENTER);label.setMaxLines(1);
                label.setTextColor(index==selected?s.accent:s.text);
                label.setPadding(0,s.dp(8),0,0);column.addView(label);
                column.setContentDescription("Обложка "+labels[i]);column.setSelected(index==selected);
                column.setFocusable(true);s.pressMotion(column);
                column.setOnClickListener(v->{pref.putNumber("cover_style",index);render();});
                row.addView(column,lp);
            }
            body.addView(row,s.wide(8));
        }
    }
    private void explanatory(String message){
        TextView t=s.muted(message,13);t.setPadding(s.dp(6),s.dp(4),s.dp(6),s.dp(12));body.addView(t);
    }
    private void heading(String h){TextView t=s.text(h,15,true);t.setTextColor(s.accent);t.setPadding(s.dp(4),s.dp(20),0,s.dp(10));body.addView(t);}
    private void toggle(String label,String desc,String key,boolean initial,boolean redraw){
        LinearLayout row=s.horizontal();row.setPadding(s.dp(14),s.dp(10),s.dp(12),s.dp(10));
        row.setMinimumHeight(s.dp(72));row.setBackground(s.touch(s.shape(s.card,18)));
        LinearLayout names=s.vertical();names.addView(s.text(label,16,true),s.wide(4));names.addView(s.muted(desc,13));
        row.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=new Switch(this);sw.setChecked(pref.bool(key,initial));sw.setContentDescription(label);s.tint(sw);
        sw.setOnCheckedChangeListener((b,on)->{pref.flag(key,on);
            if("eq_enabled".equals(key)&&!PlaybackService.currentUri.isEmpty())PlaybackService.send(this,PlaybackService.EFFECTS);
            if("video_repeat".equals(key))VideoPlaybackService.updateRepeat(on);
            if(redraw)recreate();});row.addView(sw);
        row.setOnClickListener(v->sw.setChecked(!sw.isChecked()));s.pressMotion(row);
        body.addView(row,s.wide(8));
    }
    private void themeSelector(){
        String[] names={"Тёмная","Светлая","AMOLED"};
        LinearLayout row=s.horizontal();
        int current=pref.themeMode();
        for(int i=0;i<names.length;i++){
            final int choice=i;
            TextView button=s.action((current==i?"✓  ":"")+names[i]);
            s.applyFont(button,13,true);
            button.setTextColor(current==i?s.accent:s.text);
            button.setBackground(s.touch(s.outlined(current==i?s.raised:s.card,12)));
            button.setOnClickListener(v->{pref.putNumber("theme_mode",choice);recreate();});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(i>0)lp.leftMargin=s.dp(7);
            row.addView(button,lp);
        }
        body.addView(row,s.wide(10));
    }
    private void colorSelector(){GridLayout grid=new GridLayout(this);grid.setColumnCount(2);
        for(int i=0;i<Prefs.COLORS.length;i++){
            final int choice=i;
            TextView color=s.action((pref.accent()==choice?"✓   ":"●   ")+Prefs.COLORS[i]);
            int[] colors={0xFF18C7FF,0xFFAF78FF,0xFFFF6B9F,0xFF49E8B8,0xFFFFCB65,0xFFFF5678,0xFF6C8BFF,0xFFB6DBF4};
            color.setTextColor(colors[i]);color.setBackground(s.outlined(pref.accent()==choice?s.raised:s.card,16));
            GridLayout.LayoutParams lp=new GridLayout.LayoutParams();lp.width=0;lp.height=-2;
            lp.columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1f);lp.setMargins(0,0,s.dp(7),s.dp(7));
            grid.addView(color,lp);color.setOnClickListener(v->{pref.putNumber("accent",choice);render();});
        }
        body.addView(grid,s.wide(7));
    }
    private void soundQualityChoice(){
        final String[] options={"Экономичный","Сбалансированный","Высокий","Максимальный"};
        final String[] descriptions={"Минимальная обработка и экономия ресурсов","Лёгкая обработка без заметного окраса","По умолчанию: умеренная обработка аудиосигнала","Самая выраженная обработка с усилением баса"};
        int current=pref.soundQuality();
        TextView b=s.action("Качество звука: "+options[current]+"  ›");
        b.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Качество звука")
            .setSingleChoiceItems(options,current,(d,w)->{pref.putNumber("sound_quality",w);
                if(!PlaybackService.currentUri.isEmpty())PlaybackService.send(this,PlaybackService.EFFECTS);
                d.dismiss();render();}).setNegativeButton("Отмена",null).show());
        body.addView(b,s.wide(5));
        explanatory(descriptions[current]);
    }

    private void equalizerChoice(){
        final String[] options={"Нейтральный","Басовый","Вокал","Яркий","Мягкий"};
        int current=Math.max(0,Math.min(options.length-1,pref.number("eq_preset",0)));
        TextView b=s.action("Профиль эквалайзера: "+options[current]+"  ›");
        b.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Эквалайзер")
            .setSingleChoiceItems(options,current,(d,w)->{pref.putNumber("eq_preset",w);
                if(!PlaybackService.currentUri.isEmpty())PlaybackService.send(this,PlaybackService.EFFECTS);
                d.dismiss();render();}).setNegativeButton("Отмена",null).show());
        body.addView(b,s.wide(8));
    }
    private void durationChoice(){final int[] sec={0,10,15,30,60,120,300};
        final String[] options={"Любой длительности","10 секунд","15 секунд","30 секунд","1 минута","2 минуты","5 минут"};
        int selected=0;for(int i=0;i<sec.length;i++)if(pref.minSeconds()==sec[i])selected=i;
        final int current=selected;
        TextView b=s.action("Минимальная длительность: "+options[current]+"  ›");
        b.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Скрывать короткие аудиофайлы")
            .setSingleChoiceItems(options,current,(d,w)->{pref.putNumber("minimum",sec[w]);d.dismiss();render();}).setNegativeButton("Отмена",null).show());
        body.addView(b,s.wide(8));
    }
    private void sortChoice(){final String[] keys={"title","recent","duration","size"};
        final String[] options={"По названию","Сначала новые","Сначала длинные","Сначала большие"};
        int selected=0;for(int i=0;i<keys.length;i++)if(keys[i].equals(pref.string("sort","title")))selected=i;
        final int current=selected;
        TextView b=s.action("Сортировка: "+options[current]+"  ›");
        b.setOnClickListener(v->new VeyraDialog.Builder(this).setTitle("Сортировка медиатеки")
            .setSingleChoiceItems(options,current,(d,w)->{pref.putString("sort",keys[w]);d.dismiss();render();}).setNegativeButton("Отмена",null).show());
        body.addView(b,s.wide(8));
    }
    private void formatGrid(String[] formats){
        GridLayout grid=new GridLayout(this);grid.setColumnCount(3);
        for(String ext:formats){
            TextView chip=s.action("");
            updateChip(chip,ext);
            GridLayout.LayoutParams lp=new GridLayout.LayoutParams();lp.width=0;lp.height=-2;
            lp.columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1f);
            lp.setMargins(0,0,s.dp(5),s.dp(7));grid.addView(chip,lp);
            chip.setOnClickListener(v->{pref.flag("format_"+ext,!pref.format(ext));updateChip(chip,ext);});
        }
        body.addView(grid,s.wide(8));
    }
    private void updateChip(TextView chip,String ext){boolean on=pref.format(ext);
        chip.setText((on?"✓  ":"")+ext);chip.setTextColor(on?s.accent:s.sub);
        chip.setBackground(s.shape(on?s.raised:s.card,11));s.applyFont(chip,12,true);
    }
}
