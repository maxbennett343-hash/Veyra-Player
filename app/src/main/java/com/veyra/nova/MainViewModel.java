package com.veyra.nova;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Comparator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Owns media discovery and change observation instead of MainActivity. */
public final class MainViewModel extends ViewModel {
    private final Context app;
    private final MutableLiveData<List<MediaItem>> library = new MutableLiveData<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicInteger generation = new AtomicInteger();
    private volatile boolean closed = false;
    private volatile List<MediaItem> snapshot = java.util.Collections.emptyList();
    private boolean watching = false;
    private final Runnable observeRefresh = () -> refresh(false);
    private final ContentObserver changes = new ContentObserver(handler) {
        @Override public void onChange(boolean selfChange) { changed(); }
        @Override public void onChange(boolean selfChange, android.net.Uri uri) { changed(); }
    };

    public MainViewModel(Context context) { app = context.getApplicationContext(); }
    public LiveData<List<MediaItem>> library() { return library; }

    /** Debounce a burst of filesystem changes into one scan. */
    private void changed() {
        if(closed)return;
        MediaRepository.invalidate();
        handler.removeCallbacks(observeRefresh);
        handler.postDelayed(observeRefresh, 650);
    }
    public void watch() {
        if (watching || closed) return;
        try {
            app.getContentResolver().registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, changes);
            app.getContentResolver().registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, changes);
            watching = true;
        } catch (SecurityException ignored) {
            try { app.getContentResolver().unregisterContentObserver(changes); } catch (Exception ignored2) { }
            watching = false;
        }
    }
    public void refresh(boolean force) {
        if (closed) return;
        int request = generation.incrementAndGet();
        try{executor.execute(() -> {
            if(closed || request!=generation.get())return;
            List<MediaItem> result = MediaRepository.scan(app, force);
            if (closed) return;
            handler.post(() -> {
                if (!closed && request == generation.get()) {
                    snapshot = java.util.Collections.unmodifiableList(new ArrayList<>(result));
                    library.setValue(snapshot);
                }
            });
        });}catch(java.util.concurrent.RejectedExecutionException ignored){/* ViewModel closed during refresh. */}
    }
    /** UI-specific filtering and sorting is computed from the immutable repository snapshot. */
    public List<MediaItem> visible(Prefs prefs, String section, String query) {
        String search = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        ArrayList<MediaItem> matched = new ArrayList<>();
        for (MediaItem item : snapshot) {
            if (!prefs.accepted(item)) continue;
            if ("music".equals(section) && item.video) continue;
            if ("video".equals(section) && !item.video) continue;
            if ("favorites".equals(section) && !prefs.favorite(item)) continue;
            if (!search.isEmpty() && !(item.title + " " + item.name + " " + item.artist + " " + item.album + " " + item.extension + " " + item.folder)
                .toLowerCase(Locale.ROOT).contains(search)) continue;
            matched.add(item);
        }
        switch (prefs.string("sort", "title")) {
            case "recent": matched.sort((a,b) -> Long.compare(b.added, a.added)); break;
            case "duration": matched.sort((a,b) -> Long.compare(b.durationMs,a.durationMs)); break;
            case "size": matched.sort((a,b) -> Long.compare(b.bytes,a.bytes)); break;
            default: matched.sort((a,b) -> a.title.compareToIgnoreCase(b.title));
        }
        return matched;
    }
    public void close() {
        closed = true;
        generation.incrementAndGet();
        handler.removeCallbacks(observeRefresh);
        if (watching) { try { app.getContentResolver().unregisterContentObserver(changes); } catch (Exception ignored) {} }
        watching = false;
        executor.shutdownNow();
    }
    @Override protected void onCleared() { close(); super.onCleared(); }
}
