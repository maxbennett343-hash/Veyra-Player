package com.veyra.nova;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import androidx.lifecycle.Observer;

/** Veyra 3.1: accessible, reliably clickable media library. */
public class MainActivity extends Activity {
    private static final int READ=11, DELETE=12, DELETE29=13, WRITE=14, NOTIFY=15;
    private MainViewModel mediaModel;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final List<MediaItem> all=new ArrayList<>();
    private final List<MediaItem> showing=new ArrayList<>();
    private Prefs pref;private Style s;
    private LinearLayout root,homePanel,libraryPanel,playlistPanel,mini,navBar;
    private ListView list;
    private MediaAdapter adapter;
    private TextView miniTitle,miniArtist,resultCount,emptyLibrary,libraryTitle;
    private EditText librarySearchInput;
    private View clearSearch;
    private TextView sortButton,shuffleButton;
    private String highlightedUri="";
    private final Runnable searchFilter=()->filter();
    private ProgressBar miniProgress;
    private ImageView miniCover,miniToggleIcon;
    private FrameLayout center,miniIsland;
    private String section="home",playlist="",search="";
    private String themeKey="";
    private boolean requestContinue=false;
    // Keep the observer after the fields it reads: Java forbids illegal forward references.
    private final Observer<List<MediaItem>> mediaObserver = items -> {
        if (isFinishing() || isDestroyed()) return;
        all.clear(); all.addAll(items); redrawData();
        if (requestContinue) { requestContinue=false; continueAudio(); }
    };
    private MediaItem deleteTarget;
    private final Runnable miniTicker=new Runnable(){@Override public void run(){updateMini();handler.postDelayed(this,1000);}};
    private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        updateMini();String error=i.getStringExtra("error");if(error!=null)Toast.makeText(MainActivity.this,error,Toast.LENGTH_LONG).show();
    }};
    @Override public void onCreate(Bundle b){
        setTheme(new Prefs(this).dark()?R.style.VeyraDark:R.style.VeyraLight);
        super.onCreate(b);
        requestContinue=getIntent().getBooleanExtra("continue_last",false);
        if(b!=null){section=b.getString("section","home");playlist=b.getString("playlist","");search=b.getString("search","");requestContinue=b.getBoolean("requestContinue",false);}
        pref=new Prefs(this);s=new Style(this);build();
        mediaModel = new MainViewModel(getApplicationContext());
        mediaModel.library().observeForever(mediaObserver);
        if(canRead()){mediaModel.watch();refresh();requestNotificationPermission();}else requestRead();}
    private String styleKey(){return pref.themeMode()+":"+pref.accent()+":"+pref.bool("glass_enabled",true)+":"+pref.number("glass_transparency",48)+":"+pref.number("font_family",0)+":"+pref.number("font_scale",100)+":"+pref.bool("compact_library",false)+":"+pref.bool("file_badges",true)+":"+pref.animation();}
    private void build(){
        s=new Style(this);themeKey=styleKey();s.window(this);
        root=s.vertical();root.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        LinearLayout header=s.horizontal();header.setPadding(s.dp(18),s.dp(12),s.dp(18),s.dp(8));
        // Clean app bar: the launcher icon and version slogan do not belong on every screen.
        TextView libraryLabel=s.text("Veyra",30,true);
        libraryLabel.setLetterSpacing(.015f);
        libraryLabel.setTextColor(s.accent);
        header.addView(libraryLabel,new LinearLayout.LayoutParams(0,-2,1));
        View refresh=s.iconButton(R.drawable.ic_refresh);
        refresh.setContentDescription("Обновить медиатеку");
        refresh.setOnClickListener(v->{if(canRead())refresh();else requestRead();});header.addView(refresh,new LinearLayout.LayoutParams(s.dp(52),s.dp(52)));
        View gear=s.iconButton(R.drawable.ic_settings);
        gear.setContentDescription("Настройки");
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(s.dp(52),s.dp(52));gp.leftMargin=s.dp(2);header.addView(gear,gp);
        gear.setOnClickListener(v->startActivity(new Intent(this,SettingsActivity.class)));
        root.addView(header);

        center=new FrameLayout(this);
        root.addView(center,new LinearLayout.LayoutParams(-1,0,1));
        buildHome();buildLibrary();buildPlaylists();
        mini=s.horizontal();mini.setPadding(s.dp(10),s.dp(7),s.dp(6),s.dp(7));
        mini.setBackground(s.touch(s.outlined(s.raised,20)));
        miniCover=new ImageView(this);miniCover.setImageResource(Artwork.fallbackResource(this));
        miniCover.setBackground(s.shape(s.card,14));miniCover.setClipToOutline(true);
        miniCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mini.addView(miniCover,new LinearLayout.LayoutParams(s.dp(54),s.dp(54)));
        LinearLayout miniLabels=s.vertical();
        miniTitle=s.text("Сейчас играет",15,true);miniTitle.setSingleLine(true);miniTitle.setEllipsize(TextUtils.TruncateAt.END);
        miniArtist=s.muted("",13);miniArtist.setSingleLine(true);miniArtist.setEllipsize(TextUtils.TruncateAt.END);
        miniLabels.addView(miniTitle);miniLabels.addView(miniArtist);
        LinearLayout.LayoutParams mt=new LinearLayout.LayoutParams(0,-2,1);mt.leftMargin=s.dp(11);mini.addView(miniLabels,mt);
        FrameLayout miniControl=s.iconCircle(R.drawable.ic_play,56,true);
        miniToggleIcon=(ImageView)miniControl.getChildAt(0);
        miniControl.setContentDescription("Пауза или воспроизведение");
        miniControl.setOnClickListener(v->PlaybackService.send(this,PlaybackService.TOGGLE));mini.addView(miniControl);
        FrameLayout next=s.iconCircle(R.drawable.ic_next,48,false);
        next.setBackground(s.flatRipple(22));next.setContentDescription("Следующая композиция");next.setOnClickListener(v->PlaybackService.send(this,PlaybackService.NEXT));mini.addView(next);
        miniLabels.setOnClickListener(v->startActivity(new Intent(this,PlayerActivity.class)));
        miniCover.setOnClickListener(v->startActivity(new Intent(this,PlayerActivity.class)));
        mini.setOnClickListener(v->startActivity(new Intent(this,PlayerActivity.class)));
        miniIsland=new FrameLayout(this);
        miniIsland.addView(mini,new FrameLayout.LayoutParams(-1,-2));
        miniProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        miniProgress.setMax(1000);
        miniProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(s.accent));
        miniProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(s.border));miniProgress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-1,s.dp(3),Gravity.BOTTOM);
        bar.leftMargin=s.dp(16);bar.rightMargin=s.dp(16);
        miniIsland.addView(miniProgress,bar);
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);
        mp.setMargins(s.dp(14),0,s.dp(14),s.dp(10));root.addView(miniIsland,mp);
        LinearLayout bottom=s.horizontal();bottom.setPadding(s.dp(3),s.dp(3),s.dp(3),s.dp(3));
        bottom.setBackground(s.shape(s.card,23));bottom.setElevation(0);navBar=bottom;
        nav(bottom,R.drawable.ic_home,"Главная","home");nav(bottom,R.drawable.ic_music,"Музыка","music");
        nav(bottom,R.drawable.ic_video,"Видео","video");nav(bottom,R.drawable.ic_heart,"Избранное","favorites");
        nav(bottom,R.drawable.ic_playlist,"Списки","playlists");
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.setMargins(s.dp(12),0,s.dp(12),s.dp(10));root.addView(bottom,bp);
        s.insets(root);setContentView(s.screen(root));
        select(section);updateMini();s.appear(center);
    }
    /** Material-style navigation: one consistent icon size, 48dp+ touch target. */
    private void nav(LinearLayout bottom,int drawable,String label,String name){
        LinearLayout cell=s.vertical();cell.setGravity(Gravity.CENTER);cell.setTag(name);
        boolean active=section.equals(name);
        FrameLayout indicator=new FrameLayout(this);
        indicator.setBackground(s.shape(active?android.graphics.Color.argb(45,android.graphics.Color.red(s.accent),android.graphics.Color.green(s.accent),android.graphics.Color.blue(s.accent)):0x00000000,17));
        ImageView glyph=new ImageView(this);
        glyph.setImageResource(drawable);
        glyph.setColorFilter(active?s.accent:s.sub);
        indicator.addView(glyph,new FrameLayout.LayoutParams(s.dp(30),s.dp(30),Gravity.CENTER));
        cell.addView(indicator,new LinearLayout.LayoutParams(s.dp(52),s.dp(38)));
        TextView caption=s.text(label,11,active);caption.setGravity(Gravity.CENTER);caption.setMaxLines(1);caption.setEllipsize(TextUtils.TruncateAt.END);
        caption.setTextColor(active?s.accent:s.sub);
        LinearLayout.LayoutParams textLp=new LinearLayout.LayoutParams(-1,-2);
        textLp.topMargin=s.dp(4);cell.addView(caption,textLp);
        cell.setPadding(0,s.dp(3),0,s.dp(3));cell.setBackground(s.flatRipple(16));
        cell.setMinimumHeight(s.dp(62));cell.setContentDescription(label);cell.setFocusable(true);cell.setSelected(active);
        cell.setOnClickListener(v->switchSection(name));s.pressMotion(cell);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        bottom.addView(cell,lp);
    }
    private void switchSection(String name){
        if(name.equals(section))return;
        section=name;select(name);s.appear(center);
    }
    private void updateNav(){
        if(navBar==null)return;
        for(int i=0;i<navBar.getChildCount();i++){
            View child=navBar.getChildAt(i);
            if(!(child instanceof LinearLayout))continue;
            LinearLayout cell=(LinearLayout)child;
            boolean active=section.equals(cell.getTag());boolean changed=cell.isSelected()!=active;cell.setSelected(active);
            if(cell.getChildCount()>1 && cell.getChildAt(0) instanceof FrameLayout){
                FrameLayout indicator=(FrameLayout)cell.getChildAt(0);
                indicator.setBackground(s.shape(active?android.graphics.Color.argb(45,android.graphics.Color.red(s.accent),android.graphics.Color.green(s.accent),android.graphics.Color.blue(s.accent)):0x00000000,17));
                if(indicator.getChildCount()>0 && indicator.getChildAt(0) instanceof ImageView){
                    ImageView glyph=(ImageView)indicator.getChildAt(0);
                    glyph.setColorFilter(active?s.accent:s.sub);
                    if(changed){
                        glyph.animate().cancel();
                        if(s.motionEnabled()){glyph.setScaleX(.88f);glyph.setScaleY(.88f);glyph.animate().scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
                        else{glyph.setScaleX(1f);glyph.setScaleY(1f);}
                    }
                }
                ((TextView)cell.getChildAt(1)).setTextColor(active?s.accent:s.sub);
            }
        }
    }
    private void buildHome(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        homePanel=s.vertical();homePanel.setPadding(s.dp(18),s.dp(14),s.dp(18),s.dp(26));
        scroll.addView(homePanel);
        center.addView(scroll,new FrameLayout.LayoutParams(-1,-1));homePanel.setTag(scroll);
        drawHome();
    }
    /** An image-led dashboard with native typography and quick actions, not stacked fake buttons. */
    private void drawHome(){
        if(homePanel==null)return;homePanel.removeAllViews();
        String savedAudio=pref.string("last_audio_id","");
        TextView title=s.text("Медиатека",28,true);homePanel.addView(title,s.wide(4));
        homePanel.addView(s.muted("Музыка и видео на устройстве",14),s.wide(16));
        LinearLayout feature=s.horizontal();feature.setPadding(s.dp(12),s.dp(12),s.dp(12),s.dp(12));
        feature.setBackground(s.touch(s.outlined(s.raised,22)));
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageResource(Artwork.fallbackResource(this));image.setBackground(s.shape(s.card,16));image.setClipToOutline(true);
        if(!savedAudio.isEmpty())for(MediaItem recent:all){
            if(!recent.video&&recent.id().equals(savedAudio)){Artwork.setThumbnail(this,recent,image,256);break;}
        }
        feature.addView(image,new LinearLayout.LayoutParams(s.dp(76),s.dp(76)));
        LinearLayout copy=s.vertical();copy.setPadding(s.dp(12),0,s.dp(8),0);
        copy.addView(s.muted(savedAudio.isEmpty()?"ЛОКАЛЬНАЯ МУЗЫКА":"ПРОДОЛЖИТЬ",11),s.wide(4));
        TextView headline=s.text(savedAudio.isEmpty()?"Твоя музыка":pref.string("last_audio_title","Последняя композиция"),17,true);
        headline.setMaxLines(2);headline.setEllipsize(TextUtils.TruncateAt.END);copy.addView(headline,s.wide(3));
        TextView sub=s.muted(savedAudio.isEmpty()?"Открыть медиатеку":MediaItem.clock(pref.number("last_audio_pos",0)),12);
        copy.addView(sub);feature.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        FrameLayout launch=s.iconCircle(R.drawable.ic_play,52,true);
        launch.setContentDescription(savedAudio.isEmpty()?"Открыть музыку":"Продолжить воспроизведение");
        View.OnClickListener resume=v->{if(savedAudio.isEmpty())switchSection("music");else continueAudio();};
        launch.setOnClickListener(resume);feature.setOnClickListener(resume);feature.addView(launch);
        homePanel.addView(feature,s.wide(18));

        // Resume the exact last video instead of forcing users to hunt for it in the library.
        String lastVideo=pref.string("last_video_id","");
        if(!lastVideo.isEmpty())for(MediaItem item:all){
            if(!item.video||!item.id().equals(lastVideo))continue;
            LinearLayout videoResume=s.horizontal();
            videoResume.setPadding(s.dp(10),s.dp(10),s.dp(10),s.dp(10));
            videoResume.setBackground(s.touch(s.shape(s.card,18)));
            ImageView thumbnail=new ImageView(this);thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumbnail.setBackground(s.shape(s.raised,12));thumbnail.setClipToOutline(true);
            Artwork.setThumbnail(this,item,thumbnail,256);
            videoResume.addView(thumbnail,new LinearLayout.LayoutParams(s.dp(70),s.dp(52)));
            LinearLayout info=s.vertical();info.setPadding(s.dp(12),0,0,0);
            TextView caption=s.text("Продолжить видео",13,true);info.addView(caption);
            TextView detail=s.muted(item.title+"   ·   "+MediaItem.clock(pref.number(
                    "video_resume_"+Integer.toHexString(lastVideo.hashCode()),0)),12);
            detail.setSingleLine(true);detail.setEllipsize(TextUtils.TruncateAt.END);info.addView(detail);
            videoResume.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            videoResume.setOnClickListener(v->open(item));
            homePanel.addView(videoResume,s.wide(17));
            break;
        }

        LinearLayout counters=s.horizontal();
        int mus=0,vid=0;for(MediaItem m:all)if(pref.accepted(m)){if(m.video)vid++;else mus++;}
        dashboardShortcut(counters,R.drawable.ic_music,"Музыка",fileCount(mus),"music");
        dashboardShortcut(counters,R.drawable.ic_video,"Видео",fileCount(vid),"video");
        dashboardShortcut(counters,R.drawable.ic_heart,"Избранное",fileCount(countFav()),"favorites");
        homePanel.addView(counters,s.wide(18));
        LinearLayout quickSearch=s.horizontal();
        quickSearch.setPadding(s.dp(14),s.dp(13),s.dp(14),s.dp(13));
        quickSearch.setBackground(s.touch(s.shape(s.card,17)));
        ImageView magnifier=new ImageView(this);
        magnifier.setImageResource(R.drawable.ic_search);magnifier.setColorFilter(s.accent);
        quickSearch.addView(magnifier,new LinearLayout.LayoutParams(s.dp(23),s.dp(23)));
        TextView searchLabel=s.muted("Найти музыку или видео",14);
        LinearLayout.LayoutParams searchLp=new LinearLayout.LayoutParams(0,-2,1);
        searchLp.leftMargin=s.dp(13);quickSearch.addView(searchLabel,searchLp);
        quickSearch.setContentDescription("Поиск по названию, исполнителю и формату");
        quickSearch.setOnClickListener(v->{
            switchSection("all");
            if(librarySearchInput!=null){librarySearchInput.requestFocus();
                android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
                if(keyboard!=null)keyboard.showSoftInput(librarySearchInput,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        });
        homePanel.addView(quickSearch,s.wide(22));
        titleRow(homePanel,"Недавно добавлено","Смотреть всё",()->switchSection("all"));
        int total=0;for(MediaItem item:newest()){if(total>=6)break;total++;homePanel.addView(itemRow(item),s.wide(7));}
        if(total==0){TextView empty=s.muted("Здесь появятся твои треки и видео. Разреши доступ к медиатеке.",14);
            empty.setPadding(s.dp(5),s.dp(25),s.dp(5),s.dp(25));homePanel.addView(empty);}

    }
    private void dashboardShortcut(LinearLayout row,int icon,String label,String count,String target){
        LinearLayout cell=s.vertical();cell.setPadding(s.dp(12),s.dp(13),s.dp(8),s.dp(13));
        cell.setBackground(s.touch(s.shape(s.card,18)));
        ImageView glyph=new ImageView(this);glyph.setImageResource(icon);glyph.setColorFilter(s.accent);
        cell.addView(glyph,new LinearLayout.LayoutParams(s.dp(23),s.dp(23)));
        s.gap(cell,10);
        TextView name=s.text(label,13,true);cell.addView(name);
        TextView amount=s.muted(count,11);amount.setSingleLine();cell.addView(amount);
        cell.setOnClickListener(v->switchSection(target));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=s.dp(8);row.addView(cell,lp);
    }
    private void continueAudio(){
        String id=pref.string("last_audio_id", "");
        if(id.isEmpty())return;
        ArrayList<MediaItem> queue=new ArrayList<>();int selected=-1;
        for(MediaItem item:all){if(item.video)continue;
            if(item.id().equals(id))selected=queue.size();
            queue.add(item);
        }
        if(selected<0){Toast.makeText(this,"Последний файл не найден. Обнови медиатеку.",Toast.LENGTH_LONG).show();return;}
        PlaybackService.useQueue(queue,selected);
        try{PlaybackService.send(this,PlaybackService.PLAY);
            startActivity(new Intent(this,PlayerActivity.class));
        }catch(Exception ex){Toast.makeText(this,"Не удалось запустить аудио",Toast.LENGTH_LONG).show();}
    }
    private List<MediaItem> newest(){ArrayList<MediaItem> n=new ArrayList<>();for(MediaItem m:all)if(pref.accepted(m))n.add(m);n.sort((a,b)->Long.compare(b.added,a.added));return n;}
    private String fileCount(int n){int a=n%100,b=n%10;return n+" "+(a>=11&&a<=14?"файлов":b==1?"файл":b>=2&&b<=4?"файла":"файлов");}
    private int countFav(){int c=0;for(MediaItem m:all)if(pref.favorite(m))c++;return c;}
    private void stat(LinearLayout parent,String icon,String count,String label,String target){
        LinearLayout box=s.panel(11);box.setGravity(Gravity.CENTER);
        TextView a=s.text(icon,19,true);a.setTextColor(s.accent);a.setGravity(Gravity.CENTER);box.addView(a);
        TextView b=s.text(count,21,true);b.setGravity(Gravity.CENTER);box.addView(b);
        TextView c=s.muted(label,11);c.setGravity(Gravity.CENTER);box.addView(c);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=s.dp(7);parent.addView(box,lp);
        box.setOnClickListener(v->switchSection(target));
    }
    private void titleRow(LinearLayout parent,String title,String link,Runnable click){
        LinearLayout row=s.horizontal();TextView h=s.text(title,17,true);row.addView(h,new LinearLayout.LayoutParams(0,-2,1));
        if(!link.isEmpty()){TextView b=s.muted(link+"  ›",12);b.setTextColor(s.accent);row.addView(b);if(click!=null)b.setOnClickListener(v->click.run());}
        parent.addView(row,s.wide(11));
    }
    private View itemRow(MediaItem m){
        LinearLayout row=s.horizontal();row.setPadding(s.dp(9),s.dp(9),s.dp(9),s.dp(9));row.setBackground(s.touch(s.shape(s.card,16)));
        ImageView icon=new ImageView(this);icon.setScaleType(ImageView.ScaleType.CENTER_CROP);Artwork.setThumbnail(this,m,icon,192);
        icon.setBackground(s.shape(s.raised,11));icon.setClipToOutline(true);
        row.addView(icon,new LinearLayout.LayoutParams(s.dp(54),s.dp(54)));
        LinearLayout labels=s.vertical();labels.setPadding(s.dp(12),0,0,0);
        TextView title=s.text(m.title,14,true);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);labels.addView(title);
        TextView sub=s.muted(m.details(),11);sub.setSingleLine();sub.setEllipsize(TextUtils.TruncateAt.END);labels.addView(sub);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        if(pref.favorite(m)){ImageView heart=new ImageView(this);heart.setImageResource(R.drawable.ic_heart_filled);heart.setColorFilter(s.accent);row.addView(heart,new LinearLayout.LayoutParams(s.dp(16),s.dp(16)));}
        FrameLayout more=s.iconCircle(R.drawable.ic_more,48,false);
        more.setContentDescription("Действия с файлом");more.setOnClickListener(v->actions(m));
        row.addView(more);
        row.setOnClickListener(v->open(m));row.setOnLongClickListener(v->{actions(m);return true;});
        return row;
    }
    private void buildLibrary(){
        libraryPanel=s.vertical();libraryPanel.setPadding(s.dp(15),s.dp(8),s.dp(15),s.dp(8));
        libraryTitle=s.text("Медиатека",26,true);
        libraryPanel.addView(libraryTitle,s.wide(10));
        EditText input=new EditText(this);input.setSingleLine(true);s.applyFont(input,15,false);input.setTextColor(s.text);input.setHintTextColor(s.sub);
        input.setHint("Поиск по медиатеке");input.setText(search);librarySearchInput=input;
        input.setBackgroundColor(android.graphics.Color.TRANSPARENT);input.setMinHeight(s.dp(52));input.setCompoundDrawablePadding(s.dp(10));
        android.graphics.drawable.Drawable searchIcon=getDrawable(R.drawable.ic_search);
        if(searchIcon!=null){searchIcon=searchIcon.mutate();searchIcon.setTint(s.sub);searchIcon.setBounds(0,0,s.dp(26),s.dp(26));input.setCompoundDrawables(searchIcon,null,null,null);}input.setPadding(s.dp(16),s.dp(11),s.dp(12),s.dp(11));
        input.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence v,int a,int c,int f){}
            @Override public void onTextChanged(CharSequence v,int st,int before,int count){search=v.toString().toLowerCase(Locale.ROOT);if(clearSearch!=null)clearSearch.setVisibility(search.isEmpty()?View.GONE:View.VISIBLE);handler.removeCallbacks(searchFilter);handler.postDelayed(searchFilter,120);}
            @Override public void afterTextChanged(Editable e){}
        });
        LinearLayout searchRow=s.horizontal();searchRow.setBackground(s.outlined(s.card,18));
        searchRow.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        FrameLayout clear=s.iconCircle(R.drawable.ic_close,48,false);clear.setBackground(s.flatRipple(18));
        clear.setContentDescription("Очистить поиск");clear.setVisibility(search.isEmpty()?View.GONE:View.VISIBLE);
        clear.setOnClickListener(v->{input.setText("");handler.removeCallbacks(searchFilter);filter();});
        clearSearch=clear;searchRow.addView(clear);
        libraryPanel.addView(searchRow,s.wide(10));
        LinearLayout tools=s.horizontal();
        sortButton=s.action("Сортировка");s.actionIcon(sortButton,R.drawable.ic_sort);
        sortButton.setOnClickListener(v->chooseLibraryOrder());
        tools.addView(sortButton,new LinearLayout.LayoutParams(0,-2,1));
        shuffleButton=s.primary("Случайно");s.actionIcon(shuffleButton,R.drawable.ic_shuffle);
        shuffleButton.setOnClickListener(v->shuffleLibrary());
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,-2,1);sp.leftMargin=s.dp(8);tools.addView(shuffleButton,sp);
        libraryPanel.addView(tools,s.wide(9));
        resultCount=s.muted("",13);libraryPanel.addView(resultCount,s.wide(4));
        list=new ListView(this);
        list.setCacheColorHint(s.bg);list.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        // Never show Android's default gray ListView separators.
        list.setDivider(null);list.setDividerHeight(0);
        list.setSelector(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        list.setVerticalScrollBarEnabled(false);
        list.setItemsCanFocus(false);list.setFastScrollEnabled(false);
        adapter=new MediaAdapter();list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,pos,id)->{if(pos>=0&&pos<showing.size())open(showing.get(pos));});
        list.setOnItemLongClickListener((p,v,pos,id)->{if(pos>=0&&pos<showing.size())actions(showing.get(pos));return true;});
        FrameLayout listArea=new FrameLayout(this);
        listArea.addView(list,new FrameLayout.LayoutParams(-1,-1));
        emptyLibrary=s.muted("Здесь пока ничего нет. Попробуй изменить фильтры или предоставить доступ к файлам.",14);
        emptyLibrary.setGravity(Gravity.CENTER);
        emptyLibrary.setPadding(s.dp(27),s.dp(35),s.dp(27),s.dp(35));
        listArea.addView(emptyLibrary,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
        libraryPanel.addView(listArea,new LinearLayout.LayoutParams(-1,0,1));
        center.addView(libraryPanel,new FrameLayout.LayoutParams(-1,-1));
        filter();
    }
    private void chooseLibraryOrder(){
        String[] keys={"title","recent","duration","size"};
        String[] names={"По названию","Сначала новые","По длительности","По размеру"};
        int selected=0;for(int i=0;i<keys.length;i++)if(keys[i].equals(pref.string("sort","title")))selected=i;
        new VeyraDialog.Builder(this).setTitle("Сортировка медиатеки")
            .setSingleChoiceItems(names,selected,(dialog,index)->{pref.putString("sort",keys[index]);dialog.dismiss();filter();})
            .setNeutralButton(pref.bool("compact_library",false)?"Обычный список":"Компактный список",(dialog,index)->{pref.flag("compact_library",!pref.bool("compact_library",false));recreate();})
            .setNegativeButton("Отмена",null).show();
    }
    private void shuffleLibrary(){
        handler.removeCallbacks(searchFilter);filter();
        ArrayList<MediaItem> audio=new ArrayList<>();
        for(MediaItem item:showing)if(!item.video)audio.add(item);
        if(audio.isEmpty()){Toast.makeText(this,"Нет аудиофайлов",Toast.LENGTH_SHORT).show();return;}
        PlaybackService.shuffle=true;pref.flag("shuffle",true);
        open(audio.get(new java.util.Random().nextInt(audio.size())));
    }
    private void buildPlaylists(){
        ScrollView sc=new ScrollView(this);
        playlistPanel=s.vertical();playlistPanel.setPadding(s.dp(18),s.dp(16),s.dp(18),s.dp(20));
        sc.addView(playlistPanel);center.addView(sc,new FrameLayout.LayoutParams(-1,-1));
        drawPlaylists();
    }
    private void drawPlaylists(){if(playlistPanel==null)return;playlistPanel.removeAllViews();
        titleRow(playlistPanel,"Мои плейлисты","",null);
        TextView add=s.primary("＋  Новый плейлист");add.setOnClickListener(v->createPlaylist(null));playlistPanel.addView(add,s.wide(15));
        if(!playlist.isEmpty()){
            TextView all=s.action("‹  К списку плейлистов");all.setOnClickListener(v->{playlist="";switchSection("playlists");drawPlaylists();});playlistPanel.addView(all,s.wide(10));
            Set<String> ids=pref.playlistItems(playlist);
            for(MediaItem m:this.all)if(ids.contains(m.id()))playlistPanel.addView(itemRow(m),s.wide(7));
            return;
        }
        for(String name:pref.playlistNames()){
            LinearLayout row=s.horizontal();row.setPadding(s.dp(14),s.dp(12),s.dp(14),s.dp(12));row.setBackground(s.touch(s.shape(s.card,15)));
            ImageView glyph=new ImageView(this);glyph.setImageResource(R.drawable.ic_playlist);glyph.setColorFilter(s.accent);row.addView(glyph,new LinearLayout.LayoutParams(s.dp(24),s.dp(24)));
            LinearLayout labels=s.vertical();labels.setPadding(s.dp(12),0,0,0);labels.addView(s.text(name,16,true));labels.addView(s.muted(fileCount(pref.playlistItems(name).size()),12));row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            row.setOnClickListener(v->{playlist=name;drawPlaylists();});
            row.setOnLongClickListener(v->{new VeyraDialog.Builder(this).setTitle(name)
                .setItems(new String[]{"Открыть","Удалить плейлист"},(d,which)->{
                    if(which==0){playlist=name;drawPlaylists();}
                    else new VeyraDialog.Builder(this).setTitle("Удалить плейлист?")
                        .setMessage("Медиафайлы останутся на устройстве.").setNegativeButton("Отмена",null)
                        .setPositiveButton("Удалить",(dd,w)->{pref.deletePlaylist(name);drawPlaylists();}).show();
                }).show();return true;});
            playlistPanel.addView(row,s.wide(8));
        }
        if(pref.playlistNames().isEmpty())playlistPanel.addView(s.muted("Добавь первый плейлист и собирай в нём любимую музыку.",14));
    }
    private void select(String value){
        if(libraryTitle!=null)libraryTitle.setText("music".equals(value)?"Музыка":"video".equals(value)?"Видео":"all".equals(value)?"Все медиа":"Избранное");
        updateNav();
        if(homePanel!=null)((View)homePanel.getTag()).setVisibility("home".equals(value)?View.VISIBLE:View.GONE);
        if(libraryPanel!=null)libraryPanel.setVisibility(("music".equals(value)||"video".equals(value)||"favorites".equals(value)||"all".equals(value))?View.VISIBLE:View.GONE);
        if(playlistPanel!=null)((ScrollView)playlistPanel.getParent()).setVisibility("playlists".equals(value)?View.VISIBLE:View.GONE);
        if("home".equals(value))drawHome();else if("playlists".equals(value))drawPlaylists();else filter();
    }
    private void filter(){
        if(adapter==null||resultCount==null||mediaModel==null)return;
        handler.removeCallbacks(searchFilter);
        showing.clear();
        showing.addAll(mediaModel.visible(pref,section,search));
        adapter.notifyDataSetChanged();
        if(emptyLibrary!=null)emptyLibrary.setVisibility(showing.isEmpty()?View.VISIBLE:View.GONE);
        resultCount.setText(fileCount(showing.size()));
        if(shuffleButton!=null){boolean audio=false;for(MediaItem item:showing)if(!item.video){audio=true;break;}shuffleButton.setEnabled(audio);shuffleButton.setAlpha(audio?1f:.45f);}
        if(list!=null)list.setFastScrollEnabled(showing.size()>120);
    }
    private void open(MediaItem m){
        if(m.video){startActivity(new Intent(this,VideoActivity.class).putExtra("uri",m.id()).putExtra("title",m.title).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));return;}
        List<MediaItem> q=new ArrayList<>();int selected=0;
        if("playlists".equals(section)&&!playlist.isEmpty()){
            Set<String> ids=pref.playlistItems(playlist);
            for(MediaItem x:all)if(!x.video&&ids.contains(x.id())&&pref.accepted(x)){
                if(x.id().equals(m.id()))selected=q.size();q.add(x);
            }
        }else {
            List<MediaItem> source="home".equals(section)?newest():showing;
            for(MediaItem x:source)if(!x.video){if(x.id().equals(m.id()))selected=q.size();q.add(x);}
        }
        // A selected item must be in the queue even when a previous filter is still active.
        boolean found=false;for(int n=0;n<q.size();n++)if(q.get(n).id().equals(m.id())){selected=n;found=true;break;}
        if(!found){selected=q.size();q.add(m);}
        PlaybackService.useQueue(q,selected);
        try{PlaybackService.send(this,PlaybackService.PLAY);startActivity(new Intent(this,PlayerActivity.class));}
        catch(Exception ex){Toast.makeText(this,"Не удалось запустить воспроизведение",Toast.LENGTH_LONG).show();}
    }
    private void queueAction(MediaItem m,boolean next){
        if(PlaybackService.currentUri.isEmpty()){open(m);return;}
        if(PlaybackService.enqueue(m,next))Toast.makeText(this,next?"Будет играть следующим":"Добавлено в очередь",Toast.LENGTH_SHORT).show();
    }
    private void actions(MediaItem m){
        String fav=pref.favorite(m)?"Убрать из избранного":"Добавить в избранное";
        String[] common={m.video?"Открыть видео":"Воспроизвести",fav,"Добавить в плейлист","Поделиться",
                    "Сведения о файле","Скрыть из медиатеки","Удалить с устройства"};
        String[] options=m.video?common:Arrays.copyOf(common,9);
        if(!m.video){options[7]="Играть следующим";options[8]="Добавить в очередь";}
        new VeyraDialog.Builder(this).setTitle(m.title)
            .setItems(options,(d,w)->{
                switch(w){
                    case 0:open(m);break;
                    case 1:pref.favoriteToggle(m);redrawData();break;
                    case 2:addToPlaylist(m);break;
                    case 3:share(m);break;
                    case 4:info(m);break;
                    case 5:pref.hide(m);redrawData();Toast.makeText(this,"Файл скрыт без удаления",Toast.LENGTH_SHORT).show();break;
                    case 6:deleteConfirm(m);break;
                    case 7:queueAction(m,true);break;
                    case 8:queueAction(m,false);break;
                }
            }).show();
    }
    private void addToPlaylist(MediaItem m){List<String> names=pref.playlistNames();
        String[] options=new String[names.size()+1];options[0]="＋ Создать новый";
        for(int i=0;i<names.size();i++)options[i+1]=names.get(i);
        new VeyraDialog.Builder(this).setTitle("Добавить в плейлист").setItems(options,(d,w)->{
            if(w==0)createPlaylist(m);else{pref.addToPlaylist(names.get(w-1),m);Toast.makeText(this,"Добавлено",Toast.LENGTH_SHORT).show();}
        }).show();
    }
    private void createPlaylist(MediaItem item){EditText e=new EditText(this);e.setSingleLine(true);e.setHint("Название плейлиста");
        new VeyraDialog.Builder(this).setTitle("Новый плейлист").setView(e).setNegativeButton("Отмена",null)
            .setPositiveButton("Создать",(d,w)->{String name=e.getText().toString().trim();if(name.isEmpty())return;
                pref.createPlaylist(name);if(item!=null)pref.addToPlaylist(name,item);drawPlaylists();
            }).show();}
    private void share(MediaItem m){Intent intent=new Intent(Intent.ACTION_SEND);intent.setType(m.video?"video/*":"audio/*");
        intent.putExtra(Intent.EXTRA_STREAM,m.uri);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent,"Поделиться файлом"));}
    private void info(MediaItem m){new VeyraDialog.Builder(this).setTitle("Сведения о файле")
        .setMessage("Название: "+m.name+"\nФормат: "+m.extension+"\nДлительность: "+MediaItem.clock(m.durationMs)+
            "\nРазмер: "+String.format(Locale.ROOT,"%.1f МБ",m.bytes/1048576.0)+"\nПапка: "+m.folder)
        .setPositiveButton("Закрыть",null).show();}
    private void deleteConfirm(MediaItem m){new VeyraDialog.Builder(this)
        .setTitle("Удалить файл с телефона?")
        .setMessage(m.name+"\n\nФайл будет удалён из памяти устройства. Это не скрытие из Veyra.")
        .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,w)->delete(m)).show();}
    private void delete(MediaItem m){deleteTarget=m;
        if(Build.VERSION.SDK_INT>=30){
            try{PendingIntent request=MediaStore.createDeleteRequest(getContentResolver(),Collections.singletonList(m.uri));
                startIntentSenderForResult(request.getIntentSender(),DELETE,null,0,0,0);
            }catch(Exception ex){Toast.makeText(this,"Ошибка запроса удаления",Toast.LENGTH_LONG).show();}
        }else{
            if(Build.VERSION.SDK_INT<=28&&checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},WRITE);return;
            }
            try{int count=getContentResolver().delete(m.uri,null,null);if(count>0){pref.removeReferences(m);refresh();}}
            catch(android.app.RecoverableSecurityException ex){
                if(Build.VERSION.SDK_INT==29)try{startIntentSenderForResult(ex.getUserAction().getActionIntent().getIntentSender(),DELETE29,null,0,0,0);}
                    catch(IntentSender.SendIntentException ignored){}
            }catch(Exception ex){Toast.makeText(this,"Удаление недоступно",Toast.LENGTH_LONG).show();}
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==DELETE){if(result==RESULT_OK&&deleteTarget!=null){pref.removeReferences(deleteTarget);refresh();}deleteTarget=null;}
        else if(request==DELETE29){if(result==RESULT_OK&&deleteTarget!=null)delete(deleteTarget);else deleteTarget=null;}
    }
    private boolean canRead(){if(Build.VERSION.SDK_INT>=33)return
        checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO)==PackageManager.PERMISSION_GRANTED ||
        checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)==PackageManager.PERMISSION_GRANTED;
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;
    }
    private void requestRead(){if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{Manifest.permission.READ_MEDIA_AUDIO,Manifest.permission.READ_MEDIA_VIDEO},READ);
        else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},READ);}
    private void requestNotificationPermission(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){super.onRequestPermissionsResult(code,permissions,grants);
        if(code==READ){if(canRead()){refresh();requestNotificationPermission();}
            else Toast.makeText(this,"Доступ к медиатеке пока не предоставлен",Toast.LENGTH_LONG).show();}
        else if(code==WRITE&&deleteTarget!=null){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)delete(deleteTarget);}
    }
    private void refresh(){
        if(!canRead()){
            Toast.makeText(this,"Разреши доступ к музыке и видео в настройках Android",Toast.LENGTH_LONG).show();
            return;
        }
        if(mediaModel!=null){mediaModel.watch();mediaModel.refresh(true);}
    }
    private void redrawData(){if("home".equals(section))drawHome();else if("playlists".equals(section))drawPlaylists();else filter();}
    private void updateMini(){if(mini==null)return;
        if(!highlightedUri.equals(PlaybackService.currentUri)){highlightedUri=PlaybackService.currentUri;if(adapter!=null)adapter.notifyDataSetChanged();}
        boolean show=!PlaybackService.currentUri.isEmpty();
        if(miniIsland!=null)miniIsland.setVisibility(show?View.VISIBLE:View.GONE);
        if(miniProgress!=null){long d=PlaybackService.duration;
            int progress=d<=0?0:(int)Math.min(1000,1000L*Math.max(0,PlaybackService.position)/d);
            if(miniProgress.getProgress()!=progress)miniProgress.setProgress(progress);}
        if(show){
            if(!PlaybackService.title.contentEquals(miniTitle.getText()))miniTitle.setText(PlaybackService.title);
            if(miniArtist!=null&&!PlaybackService.artist.contentEquals(miniArtist.getText()))miniArtist.setText(PlaybackService.artist);
            if(miniToggleIcon!=null){s.motionIcon(miniToggleIcon,PlaybackService.playing?R.drawable.ic_pause:R.drawable.ic_play);miniToggleIcon.setColorFilter(s.onAccent);}
            MediaItem item=PlaybackService.current();
            if(item!=null && miniCover!=null)Artwork.setThumbnail(this,item,miniCover,192);
        }
    }
    @Override protected void onStart(){super.onStart();IntentFilter f=new IntentFilter(PlaybackService.EVENT);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f);
        updateMini();handler.removeCallbacks(miniTicker);handler.post(miniTicker);}
    @Override protected void onStop(){handler.removeCallbacks(miniTicker);try{unregisterReceiver(receiver);}catch(Exception ignored){}super.onStop();}
    @Override protected void onResume(){super.onResume();if(pref!=null){if(!styleKey().equals(themeKey)){recreate();return;}
        else redrawData();}updateMini();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);
        if(intent!=null && intent.getBooleanExtra("continue_last",false)){if(all.isEmpty()){requestContinue=true;refresh();}else continueAudio();}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putString("section",section);out.putString("playlist",playlist);out.putString("search",search);out.putBoolean("requestContinue",requestContinue);
        super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){
        handler.removeCallbacks(searchFilter);
        if(mediaModel!=null){mediaModel.library().removeObserver(mediaObserver);mediaModel.close();mediaModel=null;}
        super.onDestroy();
    }
    private final class MediaAdapter extends BaseAdapter {
        private final class Holder {
            LinearLayout row;
            LinearLayout labels;
            ImageView art,heart;
            TextView title,details,formatTime;
            View more;
        }
        @Override public int getCount(){return showing.size();}
        @Override public MediaItem getItem(int i){return showing.get(i);}
        @Override public long getItemId(int i){return showing.get(i).id().hashCode();}
        @Override public View getView(int pos,View convert,android.view.ViewGroup parent){
            FrameLayout cell;Holder holder;
            if(convert instanceof FrameLayout && convert.getTag() instanceof Holder){
                cell=(FrameLayout)convert;holder=(Holder)cell.getTag();
            }else{
                holder=new Holder();
                cell=new FrameLayout(MainActivity.this);
                // Gap is outside the card; transparent spacing replaces gray lines.
                cell.setPadding(0,0,0,s.dp(2));
                holder.row=s.horizontal();
                boolean compact=pref.bool("compact_library",false);
                holder.row.setMinimumHeight(s.dp(compact?60:76));
                holder.row.setPadding(s.dp(6),s.dp(compact?5:9),s.dp(2),s.dp(compact?5:9));
                holder.row.setBackground(s.touch(s.shape(android.graphics.Color.TRANSPARENT,12)));
                cell.addView(holder.row,new FrameLayout.LayoutParams(-1,-2));
                holder.art=new ImageView(MainActivity.this);
                holder.art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                holder.art.setBackground(s.shape(s.raised,13));holder.art.setClipToOutline(true);
                holder.row.addView(holder.art,new LinearLayout.LayoutParams(s.dp(compact?46:56),s.dp(compact?46:56)));
                holder.labels=s.vertical();holder.labels.setPadding(s.dp(11),0,0,0);
                holder.title=s.text("",16,true);holder.title.setSingleLine(true);
                holder.title.setEllipsize(TextUtils.TruncateAt.END);
                holder.details=s.muted("",12);holder.details.setSingleLine(true);
                holder.details.setEllipsize(TextUtils.TruncateAt.END);
                holder.labels.addView(holder.title,s.wide(3));
                LinearLayout metadata=s.horizontal();metadata.addView(holder.details,new LinearLayout.LayoutParams(0,-2,1));
                holder.formatTime=s.muted("",11);holder.formatTime.setSingleLine(true);holder.formatTime.setGravity(Gravity.END);
                metadata.addView(holder.formatTime,new LinearLayout.LayoutParams(-2,-2));holder.labels.addView(metadata);
                holder.row.addView(holder.labels,new LinearLayout.LayoutParams(0,-2,1));
                holder.heart=new ImageView(MainActivity.this);holder.heart.setImageResource(R.drawable.ic_heart_filled);holder.heart.setColorFilter(s.accent);
                LinearLayout.LayoutParams heartLp=new LinearLayout.LayoutParams(s.dp(24),s.dp(24));
                heartLp.leftMargin=s.dp(8);heartLp.rightMargin=s.dp(6);heartLp.gravity=android.view.Gravity.CENTER_VERTICAL;
                holder.row.addView(holder.heart,heartLp);
                holder.more=s.iconCircle(R.drawable.ic_more,48,false);holder.more.setBackground(s.flatRipple(18));
                holder.row.addView(holder.more);
                cell.setTag(holder);
            }
            MediaItem m=getItem(pos);
            Artwork.setThumbnail(MainActivity.this,m,holder.art,192);
            Style.label(holder.title,m.title);
            boolean current=m.id().equals(PlaybackService.currentUri);
            holder.title.setTextColor(current?s.accent:s.text);
            holder.row.setBackground(s.touch(s.shape(current?s.raised:android.graphics.Color.TRANSPARENT,14)));
            holder.heart.setVisibility(pref.favorite(m)?View.VISIBLE:View.GONE);
            Style.label(holder.details,m.video?"Видео":(m.artist.equals("Неизвестный исполнитель")?"Без исполнителя":m.artist));
            Style.label(holder.formatTime,FormatLabel.label(m.extension,m.video)+"  ·  "+MediaItem.clock(m.durationMs));
            // Explicit click handlers prevent ListView/child-button event conflicts.
            View.OnClickListener play=v->open(m);
            holder.row.setOnClickListener(play);
            holder.labels.setOnClickListener(play);
            holder.art.setOnClickListener(play);
            View.OnLongClickListener menu=v->{actions(m);return true;};
            holder.row.setOnLongClickListener(menu);holder.labels.setOnLongClickListener(menu);holder.art.setOnLongClickListener(menu);
            holder.more.setOnClickListener(v->actions(m));
            holder.more.setContentDescription("Действия с файлом "+m.name);
            holder.row.setContentDescription("Открыть: "+m.title);
            return cell;
        }
    }
}
