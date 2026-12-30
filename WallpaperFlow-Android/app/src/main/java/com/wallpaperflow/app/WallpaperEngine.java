package com.wallpaperflow.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.app.Notification;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class WallpaperEngine {
    public static final String UPDATES_CHANNEL_ID = "wallpaper_updates_channel";
    private static final int MAX_CACHE_FILES = 40;
    private static final int NOTIF_UPDATE_ID = 2002;
    private static final Object LOCK = new Object();

    private final Context context;
    private final PrefsManager prefs;
    private final WallpaperSources sources = new WallpaperSources();
    private final Random random = new Random();

    public static class Result {
        public boolean success;
        public PrefsManager.HistoryItem item;
        public String message;

        public Result(boolean success, PrefsManager.HistoryItem item, String message) {
            this.success = success;
            this.item = item;
            this.message = message;
        }
    }

    public WallpaperEngine(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = new PrefsManager(this.context);
    }

    public int[] getScreenSize() {
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        if (wm != null && wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getRealMetrics(dm);
        }
        int w = Math.max(720, dm.widthPixels);
        int h = Math.max(1280, dm.heightPixels);
        // Ensure portrait orientation target
        if (w > h) {
            int tmp = w;
            w = h;
            h = tmp;
        }
        return new int[]{w, h};
    }

    public List<WallpaperCandidate> searchWallpapers(String query, String categoryId, int page) {
        int[] screen = getScreenSize();
        return sources.searchWallpapers(query, categoryId, page, screen[0], screen[1]);
    }

    public Bitmap downloadThumbnail(String url) {
        try {
            byte[] bytes = sources.httpGetBytes(url, 12000);
            if (bytes == null || bytes.length < 400) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            int sample = 1;
            while (bounds.outWidth / sample > 480) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        } catch (Exception e) {
            return null;
        }
    }

    public Result downloadAndApplyCandidate(WallpaperCandidate c, int targetScreenOverride) {
        synchronized (LOCK) {
            if (c == null || c.imageUrl == null || c.imageUrl.isEmpty()) {
                return new Result(false, null, "Invalid wallpaper");
            }
            int[] screen = getScreenSize();
            int screenW = screen[0];
            int screenH = screen[1];
            int target = targetScreenOverride >= 0 ? targetScreenOverride : prefs.getTargetScreen();

            try {
                byte[] bytes = sources.httpGetBytes(c.imageUrl, 25000);
                if (bytes == null || bytes.length < 10000) {
                    return new Result(false, null, "Download failed");
                }
                Bitmap cropped = decodeAndCropToScreen(bytes, screenW, screenH);
                if (cropped == null) {
                    return new Result(false, null, "Could not decode image");
                }
                File saved = saveBitmapToCache(cropped, c.source);
                boolean applied = applyBitmap(cropped, target);
                cropped.recycle();

                if (saved != null && applied) {
                    PrefsManager.HistoryItem item = new PrefsManager.HistoryItem();
                    item.filePath = saved.getAbsolutePath();
                    item.title = c.title;
                    item.source = c.source;
                    item.width = screenW;
                    item.height = screenH;
                    item.savedAt = new SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(new Date());
                    item.favorite = false;

                    addToHistory(item);
                    cleanupOldCache(item.filePath);
                    String msg = "Applied from " + item.source;
                    prefs.setLastStatus(msg);
                    return new Result(true, item, msg);
                }
                return new Result(false, null, "Failed to apply wallpaper");
            } catch (Exception e) {
                return new Result(false, null, "Network error — check internet");
            }
        }
    }

    public Result fetchAndApplyNext(boolean userInitiated) {
        synchronized (LOCK) {
            int[] screen = getScreenSize();
            int screenW = screen[0];
            int screenH = screen[1];

            List<WallpaperCandidate> candidates = sources.fetchCandidates(prefs, screenW, screenH);
            int attempts = Math.min(candidates.size(), 5);

            for (int i = 0; i < attempts; i++) {
                WallpaperCandidate c = candidates.get(i);
                try {
                    byte[] bytes = sources.httpGetBytes(c.imageUrl, 20000);
                    if (bytes == null || bytes.length < 15000) continue;

                    Bitmap cropped = decodeAndCropToScreen(bytes, screenW, screenH);
                    if (cropped == null) continue;

                    File saved = saveBitmapToCache(cropped, c.source);
                    boolean applied = applyBitmap(cropped, prefs.getTargetScreen());
                    cropped.recycle();

                    if (saved != null && applied) {
                        PrefsManager.HistoryItem item = new PrefsManager.HistoryItem();
                        item.filePath = saved.getAbsolutePath();
                        item.title = c.title;
                        item.source = c.source;
                        item.width = screenW;
                        item.height = screenH;
                        item.savedAt = new SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(new Date());
                        item.favorite = false;

                        addToHistory(item);
                        cleanupOldCache(item.filePath);
                        String msg = "Applied from " + item.source;
                        prefs.setLastStatus(msg);

                        if (!userInitiated && prefs.isNotifyEnabled()) {
                            showUpdateNotification(item);
                        }
                        return new Result(true, item, msg);
                    }
                } catch (Exception ignored) {
                    // Try next candidate
                }
            }

            // Offline fallback: pick a cached wallpaper
            PrefsManager.HistoryItem offline = pickOfflineFallback();
            if (offline != null) {
                Bitmap bmp = decodeFile(offline.filePath, screenW, screenH);
                if (bmp != null) {
                    boolean applied = applyBitmap(bmp, prefs.getTargetScreen());
                    bmp.recycle();
                    if (applied) {
                        addToHistory(offline);
                        String msg = "Offline mode — saved wallpaper";
                        prefs.setLastStatus(msg);
                        return new Result(true, offline, msg);
                    }
                }
            }

            String err = "No internet — couldn't fetch wallpaper";
            prefs.setLastStatus(err);
            return new Result(false, null, err);
        }
    }

    public Result applyHistoryOffset(int delta) {
        synchronized (LOCK) {
            List<PrefsManager.HistoryItem> history = prefs.getHistory();
            if (history.isEmpty()) {
                return new Result(false, null, "No wallpaper history yet");
            }

            int[] screen = getScreenSize();
            int targetIdx = prefs.getHistoryIndex() + delta;
            while (targetIdx >= 0 && targetIdx < history.size()) {
                PrefsManager.HistoryItem item = history.get(targetIdx);
                if (item != null && item.filePath != null && new File(item.filePath).exists()) {
                    Bitmap bmp = decodeFile(item.filePath, screen[0], screen[1]);
                    if (bmp != null && applyBitmap(bmp, prefs.getTargetScreen())) {
                        bmp.recycle();
                        prefs.setHistoryIndex(targetIdx);
                        String msg = "Loaded from history (" + item.source + ")";
                        prefs.setLastStatus(msg);
                        return new Result(true, item, msg);
                    }
                    if (bmp != null) bmp.recycle();
                }
                targetIdx += (delta >= 0 ? 1 : -1);
            }
            return new Result(false, null, delta < 0 ? "Already at oldest wallpaper" : "Already at newest wallpaper");
        }
    }

    public String saveCandidateToGallery(WallpaperCandidate c) {
        if (c == null || c.imageUrl == null || c.imageUrl.isEmpty()) return null;
        try {
            byte[] bytes = sources.httpGetBytes(c.imageUrl, 25000);
            if (bytes == null || bytes.length < 10000) return null;
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bmp == null) return null;
            String saved = saveBitmapToGallery(bmp, c.source);
            bmp.recycle();
            return saved;
        } catch (Exception e) {
            return null;
        }
    }

    public String saveCurrentToGallery() {
        PrefsManager.HistoryItem cur = prefs.getCurrentItem();
        if (cur == null || cur.filePath == null) return null;
        Bitmap bmp = BitmapFactory.decodeFile(cur.filePath);
        if (bmp == null) return null;
        String saved = saveBitmapToGallery(bmp, cur.source);
        bmp.recycle();
        return saved;
    }

    private String saveBitmapToGallery(Bitmap bmp, String source) {
        try {
            String safe = (source != null ? source : "wp").replaceAll("[^a-zA-Z0-9]", "_").toLowerCase(Locale.US);
            String name = "wp_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + "_" + safe + ".jpg";

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.content.ContentValues values = new android.content.ContentValues();
                values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
                values.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_PICTURES + "/WallpaperFlow");
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 1);

                android.content.ContentResolver cr = context.getContentResolver();
                android.net.Uri uri = cr.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) return null;

                java.io.OutputStream os = cr.openOutputStream(uri);
                bmp.compress(Bitmap.CompressFormat.JPEG, 94, os);
                os.flush();
                os.close();

                values.clear();
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0);
                cr.update(uri, values, null, null);
                return "Pictures/WallpaperFlow/" + name;
            } else {
                File dir = new File(
                        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES),
                        "WallpaperFlow");
                if (!dir.exists()) dir.mkdirs();
                File dst = new File(dir, name);
                FileOutputStream fos = new FileOutputStream(dst);
                bmp.compress(Bitmap.CompressFormat.JPEG, 94, fos);
                fos.flush();
                fos.close();
                return dst.getAbsolutePath();
            }
        } catch (Exception e) {
            return null;
        }
    }

    public boolean toggleFavorite(PrefsManager.HistoryItem current) {
        if (current == null || current.filePath == null) return false;
        File src = new File(current.filePath);
        if (!src.exists()) return false;

        File favDir = getFavoritesDir();
        File favFile = new File(favDir, src.getName());

        try {
            boolean newState = !current.favorite;
            if (newState) {
                copyFile(src, favFile);
            } else if (favFile.exists()) {
                favFile.delete();
            }

            List<PrefsManager.HistoryItem> list = prefs.getHistory();
            for (PrefsManager.HistoryItem item : list) {
                if (item.filePath != null && item.filePath.equals(current.filePath)) {
                    item.favorite = newState;
                }
            }
            prefs.saveHistory(list, prefs.getHistoryIndex());
            current.favorite = newState;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean reapplyCurrentTarget() {
        PrefsManager.HistoryItem current = prefs.getCurrentItem();
        if (current == null) return false;
        int[] screen = getScreenSize();
        Bitmap bmp = decodeFile(current.filePath, screen[0], screen[1]);
        if (bmp == null) return false;
        boolean ok = applyBitmap(bmp, prefs.getTargetScreen());
        bmp.recycle();
        return ok;
    }

    private boolean applyBitmap(Bitmap bmp, int targetScreen) {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(context);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                int flags;
                if (targetScreen == PrefsManager.TARGET_HOME) {
                    flags = WallpaperManager.FLAG_SYSTEM;
                } else if (targetScreen == PrefsManager.TARGET_LOCK) {
                    flags = WallpaperManager.FLAG_LOCK;
                } else {
                    flags = WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK;
                }
                wm.setBitmap(bmp, null, true, flags);
            } else {
                wm.setBitmap(bmp);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Bitmap decodeAndCropToScreen(byte[] bytes, int targetW, int targetH) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (bounds.outWidth < 400 || bounds.outHeight < 400) return null;

        int sample = 1;
        while (bounds.outWidth / sample > targetW * 2 && bounds.outHeight / sample > targetH * 2) {
            sample *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        if (raw == null) return null;

        Bitmap result = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);

        float scale = Math.max((float) targetW / raw.getWidth(), (float) targetH / raw.getHeight());
        float dx = (targetW - raw.getWidth() * scale) * 0.5f;
        float dy = (targetH - raw.getHeight() * scale) * 0.5f;

        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate(dx, dy);

        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        canvas.drawBitmap(raw, matrix, paint);
        raw.recycle();
        return result;
    }

    private Bitmap decodeFile(String path, int targetW, int targetH) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap raw = BitmapFactory.decodeFile(path, opts);
            if (raw == null) return null;
            if (raw.getWidth() == targetW && raw.getHeight() == targetH) return raw;

            Bitmap result = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            float scale = Math.max((float) targetW / raw.getWidth(), (float) targetH / raw.getHeight());
            float dx = (targetW - raw.getWidth() * scale) * 0.5f;
            float dy = (targetH - raw.getHeight() * scale) * 0.5f;
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate(dx, dy);
            canvas.drawBitmap(raw, m, new Paint(Paint.FILTER_BITMAP_FLAG));
            raw.recycle();
            return result;
        } catch (Exception e) {
            return null;
        }
    }

    private File getCacheDir() {
        File dir = new File(context.getFilesDir(), "wallpapers");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private File getFavoritesDir() {
        File dir = new File(getCacheDir(), "favorites");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private File saveBitmapToCache(Bitmap bmp, String source) {
        try {
            String ts = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(new Date());
            String safe = (source != null ? source : "online").replaceAll("[^a-zA-Z0-9]", "_").toLowerCase(Locale.US);
            if (safe.length() > 16) safe = safe.substring(0, 16);
            File file = new File(getCacheDir(), "wp_" + ts + "_" + safe + ".jpg");
            FileOutputStream fos = new FileOutputStream(file);
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos);
            fos.flush();
            fos.close();
            return file;
        } catch (Exception e) {
            return null;
        }
    }

    private void addToHistory(PrefsManager.HistoryItem item) {
        List<PrefsManager.HistoryItem> list = prefs.getHistory();
        if (!list.isEmpty()) {
            PrefsManager.HistoryItem last = list.get(list.size() - 1);
            if (last.filePath != null && last.filePath.equals(item.filePath)) {
                prefs.saveHistory(list, list.size() - 1);
                return;
            }
        }
        list.add(item);
        while (list.size() > 60) {
            list.remove(0);
        }
        prefs.saveHistory(list, list.size() - 1);
    }

    private void cleanupOldCache(String keepPath) {
        File[] files = getCacheDir().listFiles();
        if (files == null) return;
        List<File> jpgs = new ArrayList<>();
        for (File f : files) {
            if (f.isFile() && f.getName().endsWith(".jpg")) jpgs.add(f);
        }
        if (jpgs.size() <= MAX_CACHE_FILES) return;

        File[] arr = jpgs.toArray(new File[0]);
        Arrays.sort(arr, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });

        for (int i = MAX_CACHE_FILES; i < arr.length; i++) {
            if (!arr[i].getAbsolutePath().equals(keepPath)) {
                arr[i].delete();
            }
        }
    }

    private PrefsManager.HistoryItem pickOfflineFallback() {
        List<File> all = new ArrayList<>();
        File[] cached = getCacheDir().listFiles();
        if (cached != null) {
            for (File f : cached) if (f.isFile() && f.getName().endsWith(".jpg")) all.add(f);
        }
        File[] favs = getFavoritesDir().listFiles();
        if (favs != null) {
            for (File f : favs) if (f.isFile() && f.getName().endsWith(".jpg")) all.add(f);
        }
        if (all.isEmpty()) return null;

        File chosen = all.get(random.nextInt(all.size()));
        PrefsManager.HistoryItem item = new PrefsManager.HistoryItem();
        item.filePath = chosen.getAbsolutePath();
        item.title = chosen.getName().replace(".jpg", "");
        item.source = "Saved Cache";
        item.savedAt = new SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(new Date(chosen.lastModified()));
        item.favorite = chosen.getAbsolutePath().contains("/favorites/");
        return item;
    }

    private static void copyFile(File src, File dst) throws Exception {
        FileInputStream in = new FileInputStream(src);
        FileOutputStream out = new FileOutputStream(dst);
        byte[] buf = new byte[8192];
        int len;
        while ((len = in.read(buf)) > 0) {
            out.write(buf, 0, len);
        }
        in.close();
        out.close();
    }

    private void showUpdateNotification(PrefsManager.HistoryItem item) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(
                        UPDATES_CHANNEL_ID,
                        context.getString(R.string.updates_channel_name),
                        NotificationManager.IMPORTANCE_LOW);
                ch.setDescription(context.getString(R.string.updates_channel_desc));
                nm.createNotificationChannel(ch);
            }

            Intent intent = new Intent(context, MainActivity.class);
            PendingIntent pi = PendingIntent.getActivity(
                    context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(context, UPDATES_CHANNEL_ID)
                    : new Notification.Builder(context);

            b.setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("Wallpaper Updated")
                    .setContentText(item.title + " (" + item.source + ")")
                    .setContentIntent(pi)
                    .setAutoCancel(true);

            nm.notify(NOTIF_UPDATE_ID, b.build());
        } catch (Exception ignored) {}
    }
}
