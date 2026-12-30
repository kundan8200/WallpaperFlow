package com.wallpaperflow.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

public class WallpaperForegroundService extends Service {
    private static final String CHANNEL_ID = "wallpaperflow_service_channel";
    private static final int NOTIFICATION_ID = 1001;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile boolean fetching = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            final PrefsManager prefs = new PrefsManager(WallpaperForegroundService.this);
            if (prefs.isPaused() || !prefs.isKeepAliveEnabled()) {
                stopSelf();
                return;
            }

            long now = System.currentTimeMillis();
            long next = prefs.getNextChangeMillis();
            if (!fetching && next > 0 && now >= next) {
                fetching = true;
                Scheduler.scheduleNext(WallpaperForegroundService.this);
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            WallpaperEngine engine = new WallpaperEngine(WallpaperForegroundService.this);
                            engine.fetchAndApplyNext(false);
                            Intent ui = new Intent(Scheduler.ACTION_WALLPAPER_UPDATED);
                            ui.setPackage(getPackageName());
                            sendBroadcast(ui);
                        } finally {
                            fetching = false;
                        }
                    }
                }).start();
            }

            updateNotification(prefs);
            handler.postDelayed(this, 15_000L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        ensureChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        PrefsManager prefs = new PrefsManager(this);
        if (prefs.isPaused() || !prefs.isKeepAliveEnabled()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification notif = buildNotification(prefs);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIFICATION_ID, notif);
        }

        if (prefs.getNextChangeMillis() <= System.currentTimeMillis()) {
            Scheduler.scheduleNext(this);
        }

        handler.removeCallbacks(ticker);
        handler.post(ticker);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(ticker);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.channel_name),
                    NotificationManager.IMPORTANCE_MIN);
            ch.setDescription(getString(R.string.channel_desc));
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private void updateNotification(PrefsManager prefs) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIFICATION_ID, buildNotification(prefs));
            }
        } catch (Exception ignored) {}
    }

    private Notification buildNotification(PrefsManager prefs) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        long remainingMs = Math.max(0L, prefs.getNextChangeMillis() - System.currentTimeMillis());
        long mins = (remainingMs + 59_999L) / 60_000L;
        String text = "Changing every " + prefs.getIntervalMinutes() + " min • Next in ~" + mins + " min";

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        b.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("WallpaperFlow Active")
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true);

        return b.build();
    }
}
