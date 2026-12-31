package com.wallpaperflow.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

// Full-featured background music player service:
// MediaSession + lock-screen progress bar, hardware Equalizer, BassBoost, Speed, Sleep Timer, Queue, Audio Focus & Headset Unplug Pause.
public class MusicPlaybackService extends Service {
    public static final String CHANNEL_ID = "wallpaperflow_music_channel";
    public static final int NOTIFICATION_ID = 3001;

    public static final String ACTION_PLAY_TRACK = "com.wallpaperflow.app.MUSIC_PLAY_TRACK";
    public static final String ACTION_TOGGLE = "com.wallpaperflow.app.MUSIC_TOGGLE";
    public static final String ACTION_NEXT = "com.wallpaperflow.app.MUSIC_NEXT";
    public static final String ACTION_PREV = "com.wallpaperflow.app.MUSIC_PREV";
    public static final String ACTION_SEEK = "com.wallpaperflow.app.MUSIC_SEEK";
    public static final String ACTION_APPLY_FX = "com.wallpaperflow.app.MUSIC_APPLY_FX";
    public static final String ACTION_STOP = "com.wallpaperflow.app.MUSIC_STOP";
    public static final String ACTION_STATE_CHANGED = "com.wallpaperflow.app.MUSIC_STATE_CHANGED";
    public static final String EXTRA_SEEK_MS = "seek_ms";

    public static final String[] EQ_PRESETS = new String[]{
            "Flat", "Bass Boost", "Party", "Pop", "Rock", "Vocal", "Chill", "Lo-fi"
    };

    // Shared reactive state read by MainActivity
    public static volatile MusicTrack currentTrack = null;
    public static volatile Bitmap currentArt = null;
    public static volatile boolean isPlaying = false;
    public static volatile boolean isBuffering = false;
    public static volatile boolean isPrepared = false;
    public static volatile int currentPositionMs = 0;
    public static volatile int totalDurationMs = 0;
    public static volatile long sleepEndTimeMs = 0L;
    public static volatile String statusMessage = "Tap any song to start playing!";
    public static volatile String activeFilter = "All";

    public static final List<MusicTrack> sharedPool = new ArrayList<>();
    public static final List<MusicTrack> upNextQueue = new ArrayList<>();
    private static final List<MusicTrack> history = new ArrayList<>();
    private static volatile MusicTrack pendingTrack = null;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicInteger playToken = new AtomicInteger(0);
    private final Random random = new Random();

    private MediaPlayer player;
    private Equalizer equalizer;
    private BassBoost bassBoost;
    private MediaSession mediaSession;
    private MusicRecommender recommender;
    private MusicSources sources;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean noisyRegistered = false;

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) {
                pauseInternal();
                statusMessage = "Paused (headphones disconnected)";
                broadcastState();
            }
        }
    };

    private final AudioManager.OnAudioFocusChangeListener focusListener = new AudioManager.OnAudioFocusChangeListener() {
        @Override
        public void onAudioFocusChange(int focusChange) {
            if (focusChange == AudioManager.AUDIOFOCUS_LOSS || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                if (player != null && isPrepared && player.isPlaying()) pauseInternal();
            }
        }
    };

    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            // Check Sleep Timer
            if (sleepEndTimeMs > 0 && System.currentTimeMillis() >= sleepEndTimeMs) {
                sleepEndTimeMs = 0L;
                if (player != null && isPrepared && player.isPlaying()) {
                    pauseInternal();
                    statusMessage = "Sleep timer paused music";
                }
            }

            if (player != null && isPrepared) {
                try {
                    currentPositionMs = player.getCurrentPosition();
                    int dur = player.getDuration();
                    if (dur > 0) totalDurationMs = dur;
                    isPlaying = player.isPlaying();
                    updateMediaSessionState();
                    if (isPlaying) updateNotification();
                } catch (Exception ignored) {}
            }
            broadcastState();
            handler.postDelayed(this, 1000L);
        }
    };

    public static void playTrack(Context context, MusicTrack track, List<MusicTrack> pool, String filter) {
        if (track == null) return;
        synchronized (sharedPool) {
            if (pool != null) { sharedPool.clear(); sharedPool.addAll(pool); }
        }
        activeFilter = filter != null ? filter : "All";
        if (currentTrack != null && !currentTrack.id.equals(track.id)) {
            history.add(currentTrack);
            if (history.size() > 40) history.remove(0);
        }
        pendingTrack = track;
        Intent i = new Intent(context, MusicPlaybackService.class);
        i.setAction(ACTION_PLAY_TRACK);
        startCompat(context, i);
    }

    public static void enqueue(MusicTrack track) {
        if (track == null) return;
        synchronized (upNextQueue) { upNextQueue.add(track); }
    }

    public static void setSleepTimerMinutes(int minutes) {
        sleepEndTimeMs = (minutes <= 0) ? 0L : (System.currentTimeMillis() + (minutes * 60_000L));
    }

    public static void sendCommand(Context context, String action) {
        Intent i = new Intent(context, MusicPlaybackService.class);
        i.setAction(action);
        startCompat(context, i);
    }

    public static void seekTo(Context context, int posMs) {
        Intent i = new Intent(context, MusicPlaybackService.class);
        i.setAction(ACTION_SEEK);
        i.putExtra(EXTRA_SEEK_MS, posMs);
        startCompat(context, i);
    }

    private static void startCompat(Context ctx, Intent intent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(intent);
            else ctx.startService(intent);
        } catch (Exception ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        recommender = new MusicRecommender(this);
        sources = new MusicSources();
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        createChannel();
        initMediaSession();
        registerNoisyReceiver();
        handler.post(progressUpdater);
    }

    private void registerNoisyReceiver() {
        if (noisyRegistered) return;
        try {
            registerReceiver(noisyReceiver, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            noisyRegistered = true;
        } catch (Exception ignored) {}
    }

    private void initMediaSession() {
        mediaSession = new MediaSession(this, "WallpaperFlowMusic");
        mediaSession.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { resumeInternal(); }
            @Override public void onPause() { pauseInternal(); }
            @Override public void onSkipToNext() { handleNext(true); }
            @Override public void onSkipToPrevious() { handlePrev(); }
            @Override public void onSeekTo(long pos) { seekInternal((int) pos); }
            @Override public void onStop() { stopSelfClean(); }
        });
        mediaSession.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : "";
        if (ACTION_PLAY_TRACK.equals(action) && pendingTrack != null) {
            MusicTrack t = pendingTrack;
            pendingTrack = null;
            startForegroundWithNotif();
            loadAndPlay(t);
        } else if (ACTION_TOGGLE.equals(action)) {
            startForegroundWithNotif();
            if (player != null && isPrepared) {
                if (player.isPlaying()) pauseInternal(); else resumeInternal();
            } else if (currentTrack != null) {
                loadAndPlay(currentTrack);
            } else if (!sharedPool.isEmpty()) {
                loadAndPlay(sharedPool.get(0));
            }
        } else if (ACTION_NEXT.equals(action)) {
            startForegroundWithNotif();
            handleNext(true);
        } else if (ACTION_PREV.equals(action)) {
            startForegroundWithNotif();
            handlePrev();
        } else if (ACTION_SEEK.equals(action) && intent != null) {
            seekInternal(intent.getIntExtra(EXTRA_SEEK_MS, 0));
        } else if (ACTION_APPLY_FX.equals(action)) {
            applyAudioFxAndSpeed();
        } else if (ACTION_STOP.equals(action)) {
            stopSelfClean();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private void startForegroundWithNotif() {
        Notification notif = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NOTIFICATION_ID, notif);
        } catch (Exception e) {
            try { startForeground(NOTIFICATION_ID, notif); } catch (Exception ignored) {}
        }
    }

    private void loadAndPlay(final MusicTrack t) {
        if (t == null || t.streamUrl == null || t.streamUrl.isEmpty()) return;
        final int token = playToken.incrementAndGet();
        currentTrack = t;
        currentArt = null;
        isBuffering = true;
        isPlaying = false;
        isPrepared = false;
        currentPositionMs = 0;
        totalDurationMs = t.durationSeconds > 0 ? t.durationSeconds * 1000 : 0;
        statusMessage = "Loading \"" + t.title + "\"...";
        recommender.recordPlayStart(t);

        releasePlayer();
        updateMediaSessionMetadata();
        updateMediaSessionState();
        updateNotification();
        broadcastState();

        if (t.artworkUrl != null && !t.artworkUrl.isEmpty()) {
            new Thread(new Runnable() {
                @Override public void run() {
                    byte[] bytes = sources.downloadBytes(t.artworkUrl, 9000);
                    if (bytes == null || bytes.length < 400) return;
                    final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp == null) return;
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (token != playToken.get()) return;
                            currentArt = bmp;
                            updateMediaSessionMetadata();
                            updateNotification();
                            broadcastState();
                        }
                    });
                }
            }).start();
        }

        if (t.isLocal) { startLocalPlayback(t, t.streamUrl, token); return; }

        new Thread(new Runnable() {
            @Override public void run() {
                final File cached = sources.downloadTrackToCache(MusicPlaybackService.this, t);
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (token != playToken.get()) return;
                        if (cached == null || !cached.exists()) {
                            isBuffering = false;
                            statusMessage = "Could not load stream — try another song.";
                            updateMediaSessionState();
                            updateNotification();
                            broadcastState();
                            return;
                        }
                        startLocalPlayback(t, cached.getAbsolutePath(), token);
                    }
                });
            }
        }).start();
    }

    private void startLocalPlayback(final MusicTrack t, String localPath, final int token) {
        releasePlayer();
        requestAudioFocus();
        try {
            player = new MediaPlayer();
            player.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            if (localPath.startsWith("content://")) player.setDataSource(this, Uri.parse(localPath));
            else player.setDataSource(localPath);

            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer mp) {
                    if (token != playToken.get()) { mp.release(); return; }
                    isPrepared = true;
                    isBuffering = false;
                    int dur = mp.getDuration();
                    if (dur > 0) totalDurationMs = dur;
                    initAudioFx(mp.getAudioSessionId());
                    applyAudioFxAndSpeed();
                    mp.start();
                    isPlaying = true;
                    statusMessage = "Playing: " + t.title + " — " + t.artist;
                    updateMediaSessionMetadata();
                    updateMediaSessionState();
                    updateNotification();
                    broadcastState();
                }
            });
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) {
                    if (currentTrack != null) recommender.recordPlayCompleted(currentTrack);
                    int rpt = recommender.getRepeatMode();
                    if (rpt == 2) { mp.seekTo(0); mp.start(); currentPositionMs = 0; updateMediaSessionState(); }
                    else if (rpt == 0 && upNextQueue.isEmpty()) { isPlaying = false; updateMediaSessionState(); updateNotification(); broadcastState(); }
                    else handleNext(false);
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer mp, int what, int extra) {
                    isBuffering = false; isPlaying = false;
                    statusMessage = "Playback error (" + what + "/" + extra + ")";
                    updateMediaSessionState(); updateNotification(); broadcastState();
                    return true;
                }
            });
            player.prepareAsync();
        } catch (Exception e) {
            isBuffering = false; isPlaying = false;
            statusMessage = "Playback error: " + e.getMessage();
            broadcastState();
        }
    }

    private void initAudioFx(int sessionId) {
        releaseAudioFx();
        try {
            equalizer = new Equalizer(0, sessionId);
            equalizer.setEnabled(true);
        } catch (Exception ignored) { equalizer = null; }
        try {
            bassBoost = new BassBoost(0, sessionId);
            bassBoost.setEnabled(true);
        } catch (Exception ignored) { bassBoost = null; }
    }

    private void applyAudioFxAndSpeed() {
        // Playback speed
        if (player != null && isPrepared) {
            try {
                float spd = recommender.getPlaybackSpeed();
                PlaybackParams params = player.getPlaybackParams();
                params.setSpeed(spd);
                player.setPlaybackParams(params);
            } catch (Exception ignored) {}
        }

        // Bass boost
        if (bassBoost != null) {
            try {
                if (bassBoost.getStrengthSupported()) {
                    bassBoost.setStrength((short) recommender.getBassBoostStrength());
                }
            } catch (Exception ignored) {}
        }

        // 5-band Equalizer preset curve
        if (equalizer != null) {
            try {
                short bands = equalizer.getNumberOfBands();
                short[] range = equalizer.getBandLevelRange();
                int minL = range[0];
                int maxL = range[1];
                int preset = recommender.getEqPresetIndex();
                int[] gainsPct;
                switch (preset) {
                    case 1: gainsPct = new int[]{80, 50, 0, 10, 20}; break;     // Bass Boost
                    case 2: gainsPct = new int[]{70, 35, -10, 45, 70}; break;   // Party
                    case 3: gainsPct = new int[]{20, 45, 55, 35, 15}; break;    // Pop
                    case 4: gainsPct = new int[]{60, 25, -15, 35, 65}; break;   // Rock
                    case 5: gainsPct = new int[]{-20, 15, 75, 55, 15}; break;   // Vocal
                    case 6: gainsPct = new int[]{35, 15, 0, 25, 30}; break;     // Chill
                    case 7: gainsPct = new int[]{55, 30, 10, -25, -45}; break;  // Lo-fi
                    default: gainsPct = new int[]{0, 0, 0, 0, 0}; break;        // Flat
                }
                for (short b = 0; b < bands; b++) {
                    int pct = b < gainsPct.length ? gainsPct[b] : 0;
                    short level = (short) (pct >= 0 ? (maxL * pct) / 100 : (minL * (-pct)) / 100);
                    equalizer.setBandLevel(b, level);
                }
            } catch (Exception ignored) {}
        }
    }

    private void resumeInternal() {
        if (player != null && isPrepared && !player.isPlaying()) {
            requestAudioFocus();
            player.start();
            isPlaying = true;
            updateMediaSessionState();
            updateNotification();
            broadcastState();
        }
    }

    private void pauseInternal() {
        if (player != null && isPrepared && player.isPlaying()) {
            player.pause();
            isPlaying = false;
            currentPositionMs = player.getCurrentPosition();
            updateMediaSessionState();
            updateNotification();
            broadcastState();
        }
    }

    private void seekInternal(int posMs) {
        if (player != null && isPrepared) {
            int clamped = Math.max(0, Math.min(totalDurationMs > 0 ? totalDurationMs : posMs, posMs));
            player.seekTo(clamped);
            currentPositionMs = clamped;
            updateMediaSessionState();
            broadcastState();
        }
    }

    private void handleNext(boolean userSkipped) {
        if (userSkipped && currentTrack != null && player != null && isPrepared) {
            try {
                if (totalDurationMs > 10000 && player.getCurrentPosition() < Math.min(25000, totalDurationMs / 4)) {
                    recommender.recordEarlySkip(currentTrack);
                }
            } catch (Exception ignored) {}
        }

        // Priority 1: explicit Up Next Queue
        MusicTrack queued = null;
        synchronized (upNextQueue) {
            if (!upNextQueue.isEmpty()) queued = upNextQueue.remove(0);
        }
        if (queued != null) {
            if (currentTrack != null && !currentTrack.id.equals(queued.id)) history.add(currentTrack);
            loadAndPlay(queued);
            return;
        }

        List<MusicTrack> copy;
        synchronized (sharedPool) { copy = new ArrayList<>(sharedPool); }
        if (copy.isEmpty()) return;

        MusicTrack next;
        if (recommender.isShuffleEnabled()) {
            next = copy.get(random.nextInt(copy.size()));
        } else if (recommender.isSmartRadioEnabled()) {
            next = recommender.pickNextTrack(copy, currentTrack, activeFilter);
        } else {
            int idx = -1;
            for (int i = 0; i < copy.size(); i++) if (currentTrack != null && copy.get(i).id.equals(currentTrack.id)) { idx = i; break; }
            next = copy.get((idx + 1) % copy.size());
        }
        if (next != null) {
            if (currentTrack != null && !currentTrack.id.equals(next.id)) {
                history.add(currentTrack);
                if (history.size() > 40) history.remove(0);
            }
            loadAndPlay(next);
        }
    }

    private void handlePrev() {
        if (!history.isEmpty()) loadAndPlay(history.remove(history.size() - 1));
        else if (player != null && isPrepared) seekInternal(0);
    }

    private void updateMediaSessionMetadata() {
        if (mediaSession == null || currentTrack == null) return;
        MediaMetadata.Builder mb = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, currentTrack.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, currentTrack.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, currentTrack.mood != null ? currentTrack.mood : "WallpaperFlow Music")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, totalDurationMs > 0 ? totalDurationMs : 0L);
        if (currentArt != null) mb.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, currentArt);
        mediaSession.setMetadata(mb.build());
    }

    private void updateMediaSessionState() {
        if (mediaSession == null) return;
        int state = isBuffering ? PlaybackState.STATE_BUFFERING : isPlaying ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;
        mediaSession.setPlaybackState(new PlaybackState.Builder()
                .setActions(actions)
                .setState(state, Math.max(0L, currentPositionMs), isPlaying ? recommender.getPlaybackSpeed() : 0.0f)
                .build());
    }

    private Notification buildNotification() {
        PendingIntent contentPi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String title = currentTrack != null ? currentTrack.title : "WallpaperFlow Music";
        String text = currentTrack != null ? (isBuffering ? "Loading... " + currentTrack.artist : currentTrack.artist) : "Ready to play";
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        b.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title).setContentText(text).setContentIntent(contentPi)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(isPlaying || isBuffering).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous", actionIntent(ACTION_PREV, 1)).build())
                .addAction(new Notification.Action.Builder(isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, isPlaying ? "Pause" : "Play", actionIntent(ACTION_TOGGLE, 2)).build())
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next, "Next", actionIntent(ACTION_NEXT, 3)).build())
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(mediaSession != null ? mediaSession.getSessionToken() : null)
                        .setShowActionsInCompactView(0, 1, 2));
        if (currentArt != null) b.setLargeIcon(currentArt);
        return b.build();
    }

    private PendingIntent actionIntent(String action, int code) {
        Intent i = new Intent(this, MusicPlaybackService.class);
        i.setAction(action);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void updateNotification() {
        try { NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE); if (nm != null) nm.notify(NOTIFICATION_ID, buildNotification()); } catch (Exception ignored) {}
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Music Player", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
    }

    private void requestAudioFocus() {
        if (audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setOnAudioFocusChangeListener(focusListener).build();
                audioManager.requestAudioFocus(focusRequest);
            } else {
                audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            }
        } catch (Exception ignored) {}
    }

    private void broadcastState() {
        Intent i = new Intent(ACTION_STATE_CHANGED);
        i.setPackage(getPackageName());
        sendBroadcast(i);
    }

    private void releaseAudioFx() {
        if (equalizer != null) { try { equalizer.release(); } catch (Exception ignored) {} equalizer = null; }
        if (bassBoost != null) { try { bassBoost.release(); } catch (Exception ignored) {} bassBoost = null; }
    }

    private void releasePlayer() {
        isPrepared = false;
        releaseAudioFx();
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
    }

    private void stopSelfClean() {
        playToken.incrementAndGet();
        isPlaying = false; isBuffering = false;
        releasePlayer(); stopForeground(true); broadcastState(); stopSelf();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(progressUpdater);
        if (noisyRegistered) { try { unregisterReceiver(noisyReceiver); } catch (Exception ignored) {} noisyRegistered = false; }
        releasePlayer();
        if (mediaSession != null) { mediaSession.setActive(false); mediaSession.release(); }
        if (audioManager != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) audioManager.abandonAudioFocusRequest(focusRequest);
                else audioManager.abandonAudioFocus(focusListener);
            } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
