package com.wallpaperflow.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

public class WallpaperAlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context context, Intent intent) {
        final PrefsManager prefs = new PrefsManager(context);
        if (prefs.isPaused()) return;

        final PendingResult pending = goAsync();
        final Context appCtx = context.getApplicationContext();

        // Schedule next alarm immediately so intervals never drift
        Scheduler.scheduleNext(appCtx);

        new Thread(new Runnable() {
            @Override
            public void run() {
                PowerManager.WakeLock wl = null;
                try {
                    PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
                    if (pm != null) {
                        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WallpaperFlow:FetchLock");
                        wl.acquire(45_000L);
                    }
                    WallpaperEngine engine = new WallpaperEngine(appCtx);
                    engine.fetchAndApplyNext(false);

                    Intent uiIntent = new Intent(Scheduler.ACTION_WALLPAPER_UPDATED);
                    uiIntent.setPackage(appCtx.getPackageName());
                    appCtx.sendBroadcast(uiIntent);
                } catch (Exception ignored) {
                } finally {
                    if (wl != null && wl.isHeld()) {
                        try { wl.release(); } catch (Exception ignored) {}
                    }
                    pending.finish();
                }
            }
        }).start();
    }
}
