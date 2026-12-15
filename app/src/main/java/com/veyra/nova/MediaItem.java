package com.veyra.nova;

import android.net.Uri;
import java.util.Locale;

public final class MediaItem {
    public final Uri uri;
    public final boolean video;
    public final String title, name, artist, album, extension, folder;
    public final long durationMs, bytes, added;
    public final boolean music;
    public MediaItem(Uri uri, boolean video, String title, String name, String artist,
                     String album, String extension, String folder,
                     long durationMs, long bytes, long added, boolean music) {
        this.uri=uri; this.video=video;
        this.name=name==null?"":name;
        this.title=title==null||title.trim().isEmpty()? this.name:title;
        this.artist=artist==null||artist.trim().isEmpty()||artist.equals("<unknown>")?"Неизвестный исполнитель":artist;
        this.album=album==null?"":album;
        this.extension=extension==null?"OTHER":extension;
        this.folder=folder==null?"":folder;
        this.durationMs=durationMs;this.bytes=bytes;this.added=added;this.music=music;
    }
    public String id(){return uri.toString();}
    public String details(){return video?extension+"  ·  "+clock(durationMs):artist+"  ·  "+extension+"  ·  "+clock(durationMs);}
    public static String clock(long millis){long s=Math.max(0L,millis/1000L);return String.format(Locale.ROOT,"%d:%02d",s/60,s%60);}
    public static String extension(String file){if(file==null)return "OTHER";int i=file.lastIndexOf('.');return i<0?"OTHER":file.substring(i+1).toUpperCase(Locale.ROOT);}
}
