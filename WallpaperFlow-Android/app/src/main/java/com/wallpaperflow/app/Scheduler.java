package com.wallpaperflow.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class Scheduler {
    private static final int ALARM_REQUEST_CODE = 1001;
    public static final String ACTION_CHANGE_WALLPAPER = "com.wallpaperflow.app.ACTION_CHANGE_WALLPAPER";
    public static final String ACTION_WALLPAPER_UPDATED = "com.wallpaperflow.app.ACTION_WALLPAPER_UPDATED";

    public static void scheduleNext(Context context) {
        PrefsManager prefs = new PrefsManager(context);
        if (prefs.isPaused()) {
            cancel(context);
            return;
        }

        long intervalMs = Math.max(1, prefs.getIntervalMinutes()) * 60_000L;
        long triggerAt = System.currentTimeMillis() + intervalMs;
        prefs.setNextChangeMillis(triggerAt);

        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        PendingIntent pi = buildAlarmIntent(context);
        am.cancel(pi);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (SecurityException e) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        }
    }

    public static void cancel(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            am.cancel(buildAlarmIntent(context));
        }
    }

    public static void syncBackgroundService(Context context) {
        PrefsManager prefs = new PrefsManager(context);
        Intent svc = new Intent(context, WallpaperForegroundService.class);
        if (prefs.isKeepAliveEnabled() && !prefs.isPaused()) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(svc);
                } else {
                    context.startService(svc);
                }
            } catch (Exception ignored) {
                // Fallback to AlarmManager only if OS restricts foreground start
            }
        } else {
            try {
                context.stopService(svc);
            } catch (Exception ignored) {}
        }
    }

    private static PendingIntent buildAlarmIntent(Context context) {
        Intent intent = new Intent(context, WallpaperAlarmReceiver.class);
        intent.setAction(ACTION_CHANGE_WALLPAPER);
        return PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
