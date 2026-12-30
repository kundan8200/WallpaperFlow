package com.wallpaperflow.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            return;
        }

        final Context appCtx = context.getApplicationContext();
        PrefsManager prefs = new PrefsManager(appCtx);
        if (!prefs.isAutoStartEnabled() || prefs.isPaused()) {
            return;
        }

        Scheduler.scheduleNext(appCtx);
        Scheduler.syncBackgroundService(appCtx);

        if (prefs.isChangeOnBootEnabled()) {
            final PendingResult pending = goAsync();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        WallpaperEngine engine = new WallpaperEngine(appCtx);
                        engine.fetchAndApplyNext(false);
                    } catch (Exception ignored) {
                    } finally {
                        pending.finish();
                    }
                }
            }).start();
        }
    }
}
