package com.veyra.nova;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import java.util.*;

/** Scoped MediaStore index; never requests access to all files on the phone. */
public final class MediaRepository {
    private MediaRepository(){}
    private static volatile List<MediaItem> cached;
    private static volatile long refreshedAt;
    private static final java.util.concurrent.atomic.AtomicLong changes=new java.util.concurrent.atomic.AtomicLong();
    private static volatile long cachedGeneration=-1;
    public static void invalidate() { changes.incrementAndGet(); }
    public static List<MediaItem> scan(Context context) { return scan(context, false); }
    public static synchronized List<MediaItem> scan(Context context, boolean force){
        long now = android.os.SystemClock.elapsedRealtime();
        long generation=changes.get();
        if (!force && cached != null && cachedGeneration==generation && now - refreshedAt < 30000) return cached;
        List<MediaItem> result=new ArrayList<>();
        query(context,false,result);query(context,true,result);
        result.sort((a,b)->a.title.compareToIgnoreCase(b.title));
        cached = Collections.unmodifiableList(new ArrayList<>(result));
        cachedGeneration=generation;
        refreshedAt = android.os.SystemClock.elapsedRealtime();
        return cached;
    }
    private static void query(Context c,boolean video,List<MediaItem> output){
        Uri collection=video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        ArrayList<String> cols=new ArrayList<>(Arrays.asList(MediaStore.MediaColumns._ID,MediaStore.MediaColumns.TITLE,
                MediaStore.MediaColumns.DISPLAY_NAME,MediaStore.MediaColumns.MIME_TYPE,MediaStore.MediaColumns.DURATION,
                MediaStore.MediaColumns.SIZE,MediaStore.MediaColumns.DATE_ADDED));
        if(Build.VERSION.SDK_INT>=29)cols.add(MediaStore.MediaColumns.RELATIVE_PATH);
        if(!video){cols.add(MediaStore.Audio.Media.ARTIST);cols.add(MediaStore.Audio.Media.ALBUM);cols.add(MediaStore.Audio.Media.IS_MUSIC);}
        try(Cursor cur=c.getContentResolver().query(collection,cols.toArray(new String[0]),null,null,
                MediaStore.MediaColumns.DATE_ADDED+" DESC")){
            if(cur==null)return;
            while(cur.moveToNext()){
                long id=longValue(cur,MediaStore.MediaColumns._ID);
                Uri uri=ContentUris.withAppendedId(collection,id);
                String name=str(cur,MediaStore.MediaColumns.DISPLAY_NAME);
                String mime=str(cur,MediaStore.MediaColumns.MIME_TYPE);
                String extension=MediaItem.extension(name);
                if(extension.equals("OTHER"))extension=mimeExt(mime,video);
                boolean isMusic=video||longValue(cur,MediaStore.Audio.Media.IS_MUSIC)>0;
                output.add(new MediaItem(uri,video,str(cur,MediaStore.MediaColumns.TITLE),name,
                        video?"":str(cur,MediaStore.Audio.Media.ARTIST),video?"":str(cur,MediaStore.Audio.Media.ALBUM),
                        extension,str(cur,MediaStore.MediaColumns.RELATIVE_PATH),longValue(cur,MediaStore.MediaColumns.DURATION),
                        longValue(cur,MediaStore.MediaColumns.SIZE),longValue(cur,MediaStore.MediaColumns.DATE_ADDED),isMusic));
            }
        } catch(SecurityException ignored){} catch(Exception ignored){}
    }
    private static String str(Cursor c,String col){int i=c.getColumnIndex(col);return i<0||c.isNull(i)?"":c.getString(i);}
    private static long longValue(Cursor c,String col){int i=c.getColumnIndex(col);return i<0||c.isNull(i)?0:c.getLong(i);}
    private static String mimeExt(String mime,boolean video){if(mime==null)return "OTHER";
        switch(mime.toLowerCase(Locale.ROOT)){
            case "audio/mpeg":return "MP3";
            case "audio/mp4":return "M4A";
            case "audio/flac":return "FLAC";
            case "audio/wav":return "WAV";
            case "audio/aac":return "AAC";
            case "audio/ogg":return "OGG";
            case "audio/opus":return "OPUS";
            case "video/mp4":return "MP4";
            case "video/x-matroska":return "MKV";
            case "video/webm":return "WEBM";
            case "video/quicktime":return "MOV";
            default:return "OTHER";
        }
    }
}
