package com.veyra.nova;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Thumbnail pipeline: downsample off-main-thread, memory LRU, bounded disk cache. */
public final class Artwork {
    // sizeOf is in KiB, not rounded MiB per bitmap: <= 16 MiB cached pixel storage.
    private static final LruCache<String, Bitmap> RAM = new LruCache<String, Bitmap>(16 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bmp) {
            return Math.max(1, (bmp.getAllocationByteCount() + 1023) / 1024);
        }
    };
    private static final ThreadPoolExecutor WORKERS = new ThreadPoolExecutor(2, 2,
            30, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>(80),
            new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long DISK_LIMIT = 48L * 1024 * 1024;
    private Artwork() {}

    /** Clear only derived thumbnails, never the user's media or album covers. */
    public static void clearCache(Context context) {
        RAM.evictAll();
        Context app = context.getApplicationContext();
        WORKERS.execute(() -> {
            File dir = new File(app.getCacheDir(), "artwork");
            File[] files = dir.listFiles();
            if (files != null) for (File file : files) if (file.isFile()) file.delete();
        });
    }

    public static int fallbackResource(Context c) {
        int cover = new Prefs(c).number("cover_style", 0);
        switch(cover){
            case 1:return R.drawable.cover_clean_noir;
            case 2:return R.drawable.cover_clean_rose;
            case 3:return R.drawable.cover_clean_nebula;
            case 4:return R.drawable.cover_clean_prism;
            case 5:return R.drawable.cover_clean_stellar;
            case 6:return R.drawable.cover_clean_aurora;
            default:return R.drawable.cover_clean_glow;
        }
    }

    /** Rasterize the selected vector at the bounded size needed by MediaSession/Binder. */
    public static Bitmap fallbackBitmap(Context context,int size){
        try{
            int edge=Math.max(32,Math.min(256,size));
            android.graphics.drawable.Drawable drawable=context.getDrawable(fallbackResource(context));
            if(drawable==null)return null;
            drawable=drawable.mutate();
            Bitmap bitmap=Bitmap.createBitmap(edge,edge,Bitmap.Config.ARGB_8888);
            drawable.setBounds(0,0,edge,edge);
            drawable.draw(new android.graphics.Canvas(bitmap));
            return bitmap;
        }catch(RuntimeException|OutOfMemoryError ignored){return null;}
    }

    private static int fallbackThumbnail(Context c) {
        switch(new Prefs(c).number("cover_style",0)){
            case 1:return R.drawable.cover_clean_noir;case 2:return R.drawable.cover_clean_rose;
            case 3:return R.drawable.cover_clean_nebula;case 4:return R.drawable.cover_clean_prism;
            case 5:return R.drawable.cover_clean_stellar;case 6:return R.drawable.cover_clean_aurora;
            default:return R.drawable.cover_clean_glow;
        }
    }
    public static void set(Context context, MediaItem media, ImageView view) {
        set(context, media, view, 256);
    }

    /** Expected display edge in pixels, e.g. 128 for lists or 768 for Now Playing. */
    public static void set(Context context, MediaItem media, ImageView view, int requestedPx) {
        bind(context,media,view,requestedPx,false);
    }
    public static void setThumbnail(Context context,MediaItem media,ImageView view,int requestedPx){
        bind(context,media,view,requestedPx,new Prefs(context).bool("file_badges",true));
    }
    private static void bind(Context context, MediaItem media, ImageView view, int requestedPx,boolean fileBadge) {
        final int edge = Math.max(64, Math.min(requestedPx, 1024));
        final String key = cacheKey(media, edge);
        // Include placeholder choice in the view binding so a theme change updates fallback art.
        final String binding = key + "/cover/" + fallbackResource(context)+"/badge/"+fileBadge;
        if (binding.equals(view.getTag())) return;
        view.setTag(binding);
        Bitmap cached = RAM.get(key);
        if (cached != null && !cached.isRecycled()) { view.setImageBitmap(cached); return; }
        if(fileBadge)view.setImageDrawable(new FormatArtwork(media.extension,media.video));
        else view.setImageResource(edge<=256?fallbackThumbnail(context):fallbackResource(context));
        final java.lang.ref.WeakReference<ImageView> target=new java.lang.ref.WeakReference<>(view);
        final Context app = context.getApplicationContext();
        WORKERS.execute(() -> {
            Bitmap thumb = null;
            try {
                File disk = fileFor(app, key);
                if (disk.isFile()) {
                    thumb = readSampled(disk.getAbsolutePath(), edge);
                    if (thumb == null) disk.delete();
                    else disk.setLastModified(System.currentTimeMillis());
                }
                if (thumb == null) {
                    thumb = fromMedia(app, media, edge);
                    if (thumb != null) {
                        File dir = disk.getParentFile();
                        if (dir != null && (dir.isDirectory() || dir.mkdirs())) {
                            File temp = File.createTempFile("art-", ".tmp", dir);
                            try (FileOutputStream out = new FileOutputStream(temp)) {
                                if(!thumb.compress(Bitmap.CompressFormat.JPEG, 92, out))throw new java.io.IOException("Artwork encoding failed");
                                out.flush();
                                if (!temp.renameTo(disk)) temp.delete();
                            } catch (Exception ignored) { temp.delete(); }
                            trim(dir);
                        }
                    }
                }
            } catch (OutOfMemoryError ignored) {
                // No crash if a faulty codec returns an unexpectedly huge embedded image.
            } catch (Exception ignored) { }
            if (thumb != null) {
                final Bitmap ready = thumb;
                RAM.put(key, ready);
                MAIN.post(() -> {
                    ImageView image=target.get();
                    if (image!=null && binding.equals(image.getTag()) && !ready.isRecycled()) image.setImageBitmap(ready);
                });
            }
        });
    }

    private static Bitmap fromMedia(Context app, MediaItem media, int edge) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(app, media.uri);
            if (media.video) {
                Bitmap frame;
                if (Build.VERSION.SDK_INT >= 27)
                    frame = r.getScaledFrameAtTime(1000000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC, edge, edge);
                else frame = r.getFrameAtTime(1000000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (frame == null) return null;
                Bitmap scaled = shrink(frame, edge);
                if (frame != scaled) frame.recycle();
                return scaled;
            }
            byte[] raw = r.getEmbeddedPicture();
            if (raw == null || raw.length == 0) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            o.inSampleSize = sampleSize(o.outWidth, o.outHeight, edge);
            o.inJustDecodeBounds = false;
            Bitmap decoded = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            if (decoded == null) return null;
            Bitmap scaled = shrink(decoded, edge);
            if (decoded != scaled) decoded.recycle();
            return scaled;
        } catch (Exception | OutOfMemoryError ignored) { return null; }
        finally { try { r.release(); } catch (Exception ignored) { } }
    }

    private static Bitmap readSampled(String path, int edge) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        o.inSampleSize = sampleSize(o.outWidth, o.outHeight, edge);
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(path, o);
    }
    private static int sampleSize(int w, int h, int edge) {
        int size = 1;
        while (Math.max(w,h) / (size * 2) >= edge && size <= 32) size *= 2;
        return size;
    }
    private static Bitmap shrink(Bitmap source, int edge) {
        int w = source.getWidth(), h = source.getHeight();
        if (Math.max(w, h) <= edge) return source;
        float f = edge / (float) Math.max(w, h);
        return Bitmap.createScaledBitmap(source, Math.max(1, Math.round(w*f)), Math.max(1, Math.round(h*f)), true);
    }
    private static String cacheKey(MediaItem media, int edge) {
        return "v2|" + media.id() + "|" + media.bytes + "|" + media.added + "|" + edge;
    }
    private static File fileFor(Context c, String key) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getBytes("UTF-8"));
        StringBuilder out = new StringBuilder();
        for (byte b : hash) out.append(String.format(Locale.ROOT, "%02x", b & 255));
        return new File(new File(c.getCacheDir(), "artwork"), out.toString() + ".jpg");
    }
    private static synchronized void trim(File dir) {
        File[] entries = dir.listFiles((f, name) -> name.endsWith(".jpg"));
        if (entries == null) return;
        long total = 0; for (File e : entries) total += e.length();
        if (total <= DISK_LIMIT) return;
        java.util.Arrays.sort(entries, (a,b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File e : entries) {
            if (total <= DISK_LIMIT) break;
            long size = e.length();
            if (e.delete()) total -= size;
        }
    }
}
