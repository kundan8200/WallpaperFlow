package com.wallpaperflow.app;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

// YUME – Enter Your Music Universe (Android v4.0.0)
// Pure 2D Anime Music Streaming Platform with 5 live anime atmospheres, 30 Moods,
// My Mood Mix builder, 28 Indian & International languages, paginated All Songs,
// Global fuzzy Search, Full-Screen Player w/ 24-bar visualizer, Playlists & Smart Radio.
public class MainActivity extends Activity {
    private static final int REQ_PERMS = 401;

    private static final String SCR_HOME = "home";
    private static final String SCR_DISCOVER = "discover";
    private static final String SCR_ALL_SONGS = "all_songs";
    private static final String SCR_MOODS = "moods";
    private static final String SCR_MOOD_DETAIL = "mood_detail";
    private static final String SCR_MOOD_MIX = "mood_mix";
    private static final String SCR_LANGUAGES = "languages";
    private static final String SCR_LANG_DETAIL = "lang_detail";
    private static final String SCR_SEARCH = "search";
    private static final String SCR_LIBRARY = "library";
    private static final String SCR_QUEUE = "queue";
    private static final String SCR_SETTINGS = "settings";

    private PrefsManager prefs;
    private MusicRecommender recommender;
    private MusicSources sources;
    private LyricsService lyricsService;
    private YouTubeService youtubeService;
    private final AtomicInteger loadToken = new AtomicInteger(0);
    private final android.os.Handler debounceHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingDebounce = null;

    private boolean isSeeking = false;
    private boolean receiverRegistered = false;
    private String currentScreen = SCR_HOME;
    private String activeLibTab = "Liked";
    private String lastArtTrackId = "";
    private String lastSearchQuery = "";
    private String activeSearchFilter = "All";
    private String activeSearchMode = "normal"; // normal, lyrics, videos

    // All Songs pagination & filters
    private String allSongsLang = "All";
    private String allSongsSort = "Default";
    private int allSongsPage = 0;
    private final List<MusicTrack> allSongsPool = new ArrayList<>();

    // Detail screens context
    private YumeData.MoodItem selectedMood = null;
    private YumeData.LanguageItem selectedLang = null;
    private String selectedLangSub = "";
    private final Set<String> mixSelectedMoodIds = new HashSet<>();

    // Current active track pool for quick playback
    private final List<MusicTrack> activePool = new ArrayList<>();

    // Root views
    private YumeAtmosphereView yumeAtmosphere, fullAtmosphere;
    private TextView tvTopTagline, btnModePill, btnProfileTop;
    private ScrollView mainScroll;
    private LinearLayout contentHost;
    private TextView navHome, navSearch, navMoods, navLibrary, navMore;

    // Mini Player
    private LinearLayout miniPlayerCard;
    private AnimeArtView miniArtFallback;
    private ImageView miniArtImage;
    private TextView tvMiniTitle, tvMiniArtist, btnMiniLike, btnMiniPlay, btnMiniNext;
    private MiniVisualizerView miniVisualizer;
    private ProgressBar miniProgress;

    // Full-Screen Player Overlay
    private FrameLayout fullPlayerOverlay;
    private AnimeArtView fullArtFallback;
    private ImageView fullArtImage;
    private TextView tvFullStatus, btnFullSleep, tvFullTitle, tvFullArtist, btnFullFollow;
    private MiniVisualizerView fullVisualizer;
    private SeekBar fullSeekBar;
    private TextView tvFullElapsed, tvFullTotal, btnFullShuffle, btnFullPrev, btnFullPlay, btnFullNext, btnFullRepeat;
    private TextView btnFullLike, btnFullPlaylist, btnFullSave, btnFullQueue, btnFullEq;
    private ObjectAnimator fullArtPulseX, fullArtPulseY;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { syncFromService(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new PrefsManager(this);
        recommender = new MusicRecommender(this);
        sources = new MusicSources();
        sources.setJamendoClientId(prefs.getJamendoClientId());
        lyricsService = new LyricsService();
        youtubeService = new YouTubeService();

        bindRootViews();
        applyAtmosphereMode(recommender.getAtmosphereMode());
        bindNavigationAndPlayerListeners();
        requestNeededPermissions();

        openScreen(SCR_HOME, false);
        checkForUpdateSilently();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!receiverRegistered) {
            try {
                IntentFilter f = new IntentFilter(MusicPlaybackService.ACTION_STATE_CHANGED);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(stateReceiver, f, Context.RECEIVER_NOT_EXPORTED);
                else registerReceiver(stateReceiver, f);
                receiverRegistered = true;
            } catch (Exception ignored) {}
        }
        syncFromService();
    }

    @Override
    protected void onPause() {
        if (receiverRegistered) {
            try { unregisterReceiver(stateReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (fullPlayerOverlay.getVisibility() == View.VISIBLE) {
            closeFullPlayer();
            return;
        }
        if (SCR_MOOD_DETAIL.equals(currentScreen) || SCR_MOOD_MIX.equals(currentScreen)) {
            yumeAtmosphere.clearMoodTint(recommender.getAtmosphereMode());
            openScreen(SCR_MOODS, true);
            return;
        }
        if (SCR_LANG_DETAIL.equals(currentScreen)) {
            openScreen(SCR_LANGUAGES, true);
            return;
        }
        if (!SCR_HOME.equals(currentScreen)) {
            openScreen(SCR_HOME, true);
            return;
        }
        super.onBackPressed();
    }

    private void bindRootViews() {
        yumeAtmosphere = findViewById(R.id.yumeAtmosphere);
        fullAtmosphere = findViewById(R.id.fullAtmosphere);
        tvTopTagline = findViewById(R.id.tvTopTagline);
        btnModePill = findViewById(R.id.btnModePill);
        btnProfileTop = findViewById(R.id.btnProfileTop);
        mainScroll = findViewById(R.id.mainScroll);
        contentHost = findViewById(R.id.contentHost);

        navHome = findViewById(R.id.navHome);
        navSearch = findViewById(R.id.navSearch);
        navMoods = findViewById(R.id.navMoods);
        navLibrary = findViewById(R.id.navLibrary);
        navMore = findViewById(R.id.navMore);

        miniPlayerCard = findViewById(R.id.miniPlayerCard);
        miniArtFallback = findViewById(R.id.miniArtFallback);
        miniArtImage = findViewById(R.id.miniArtImage);
        tvMiniTitle = findViewById(R.id.tvMiniTitle);
        tvMiniArtist = findViewById(R.id.tvMiniArtist);
        btnMiniLike = findViewById(R.id.btnMiniLike);
        btnMiniPlay = findViewById(R.id.btnMiniPlay);
        btnMiniNext = findViewById(R.id.btnMiniNext);
        miniVisualizer = findViewById(R.id.miniVisualizer);
        miniProgress = findViewById(R.id.miniProgress);

        fullPlayerOverlay = findViewById(R.id.fullPlayerOverlay);
        fullArtFallback = findViewById(R.id.fullArtFallback);
        fullArtImage = findViewById(R.id.fullArtImage);
        tvFullStatus = findViewById(R.id.tvFullStatus);
        btnFullSleep = findViewById(R.id.btnFullSleep);
        tvFullTitle = findViewById(R.id.tvFullTitle);
        tvFullArtist = findViewById(R.id.tvFullArtist);
        btnFullFollow = findViewById(R.id.btnFullFollow);
        fullVisualizer = findViewById(R.id.fullVisualizer);
        fullVisualizer.setBarCount(24);
        fullSeekBar = findViewById(R.id.fullSeekBar);
        tvFullElapsed = findViewById(R.id.tvFullElapsed);
        tvFullTotal = findViewById(R.id.tvFullTotal);
        btnFullShuffle = findViewById(R.id.btnFullShuffle);
        btnFullPrev = findViewById(R.id.btnFullPrev);
        btnFullPlay = findViewById(R.id.btnFullPlay);
        btnFullNext = findViewById(R.id.btnFullNext);
        btnFullRepeat = findViewById(R.id.btnFullRepeat);
        btnFullLike = findViewById(R.id.btnFullLike);
        btnFullPlaylist = findViewById(R.id.btnFullPlaylist);
        btnFullSave = findViewById(R.id.btnFullSave);
        btnFullQueue = findViewById(R.id.btnFullQueue);
        btnFullEq = findViewById(R.id.btnFullEq);

        miniArtFallback.configure(0xFFA855F7, 0xFFEC4899, 201, 10f, "♪");
        fullArtFallback.configure(0xFFA855F7, 0xFFEC4899, 202, 22f, "♫");
        updateProfileBadge();
    }

    private void updateProfileBadge() {
        btnProfileTop.setText(recommender.getAvatarEmoji());
        tvTopTagline.setText(YumeData.getDynamicGreeting(recommender.getUserName()));
    }

    private void applyAtmosphereMode(int mode) {
        recommender.setAtmosphereMode(mode);
        yumeAtmosphere.setMode(mode);
        fullAtmosphere.setMode(mode);
        btnModePill.setText(YumeData.MODE_EMOJIS[mode] + " " + YumeData.MODE_NAMES[mode]);
    }

    private void bindNavigationAndPlayerListeners() {
        btnModePill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); showAtmosphereDialog(); }
        });
        btnProfileTop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); openScreen(SCR_SETTINGS, true); }
        });

        navHome.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { yumeAtmosphere.clearMoodTint(recommender.getAtmosphereMode()); openScreen(SCR_HOME, true); }
        });
        navSearch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { yumeAtmosphere.clearMoodTint(recommender.getAtmosphereMode()); openScreen(SCR_SEARCH, true); }
        });
        navMoods.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openScreen(SCR_MOODS, true); }
        });
        navLibrary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { yumeAtmosphere.clearMoodTint(recommender.getAtmosphereMode()); openScreen(SCR_LIBRARY, true); }
        });
        navMore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); showMoreMenuDialog(); }
        });

        // Mini player -> expand Full-Screen Player
        miniPlayerCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openFullPlayer(); }
        });
        btnMiniPlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); togglePlay(); }
        });
        btnMiniNext.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_NEXT); }
        });
        btnMiniLike.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); toggleCurrentLike(); }
        });

        // Full-Screen Player controls
        findViewById(R.id.btnFullClose).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeFullPlayer(); }
        });
        btnFullPlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); togglePlay(); }
        });
        btnFullNext.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_NEXT); }
        });
        btnFullPrev.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_PREV); }
        });
        btnFullShuffle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                animatePress(v);
                recommender.setShuffleEnabled(!recommender.isShuffleEnabled());
                updateTransportUi();
            }
        });
        btnFullRepeat.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                animatePress(v);
                recommender.setRepeatMode((recommender.getRepeatMode() + 1) % 3);
                updateTransportUi();
            }
        });
        btnFullLike.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); toggleCurrentLike(); }
        });
        btnFullPlaylist.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (MusicPlaybackService.currentTrack != null) showAddToPlaylistDialog(MusicPlaybackService.currentTrack);
            }
        });
        btnFullSave.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (MusicPlaybackService.currentTrack != null) downloadTrackAsync(MusicPlaybackService.currentTrack);
            }
        });
        btnFullQueue.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeFullPlayer(); openScreen(SCR_QUEUE, true); }
        });
        btnFullEq.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showQuickFxDialog(); }
        });
        btnFullSleep.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showSleepTimerDialog(); }
        });
        btnFullFollow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                MusicTrack cur = MusicPlaybackService.currentTrack;
                if (cur == null || cur.artist.isEmpty()) return;
                boolean followed = recommender.toggleFollowArtist(cur.artist);
                Toast.makeText(MainActivity.this, followed ? "Following " + cur.artist : "Unfollowed " + cur.artist, Toast.LENGTH_SHORT).show();
                syncFromService();
            }
        });
        fullSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && MusicPlaybackService.totalDurationMs > 0) {
                    tvFullElapsed.setText(formatTime((int) ((progress * (long) MusicPlaybackService.totalDurationMs) / 1000000L)));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { isSeeking = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                isSeeking = false;
                if (MusicPlaybackService.totalDurationMs > 0) {
                    MusicPlaybackService.seekTo(MainActivity.this, (int) ((sb.getProgress() * (long) MusicPlaybackService.totalDurationMs) / 1000L));
                }
            }
        });
    }

    private void togglePlay() {
        if (MusicPlaybackService.currentTrack == null && !activePool.isEmpty()) {
            MusicPlaybackService.playTrack(this, activePool.get(0), activePool, "All");
        } else {
            MusicPlaybackService.sendCommand(this, MusicPlaybackService.ACTION_TOGGLE);
        }
    }

    private void toggleCurrentLike() {
        MusicTrack cur = MusicPlaybackService.currentTrack;
        if (cur == null) return;
        boolean liked = recommender.toggleLike(cur);
        Toast.makeText(this, liked ? "Added to Liked Songs ♥" : "Removed from Liked Songs", Toast.LENGTH_SHORT).show();
        syncFromService();
    }

    private void openFullPlayer() {
        fullPlayerOverlay.setVisibility(View.VISIBLE);
        fullPlayerOverlay.setAlpha(0f);
        fullPlayerOverlay.setTranslationY(140f);
        fullPlayerOverlay.animate().alpha(1f).translationY(0f).setDuration(280L)
                .setInterpolator(new DecelerateInterpolator()).start();
        syncFromService();
    }

    private void closeFullPlayer() {
        fullPlayerOverlay.animate().alpha(0f).translationY(140f).setDuration(220L)
                .withEndAction(new Runnable() {
                    @Override public void run() { fullPlayerOverlay.setVisibility(View.GONE); }
                }).start();
    }

    private void openScreen(String screen, boolean animate) {
        currentScreen = screen;
        loadToken.incrementAndGet(); // Cancel stale async callbacks from previous screen
        contentHost.removeAllViews();
        mainScroll.scrollTo(0, 0);
        updateBottomNavHighlight();

        if (SCR_HOME.equals(screen)) renderHome();
        else if (SCR_DISCOVER.equals(screen)) renderDiscover();
        else if (SCR_ALL_SONGS.equals(screen)) renderAllSongs(true);
        else if (SCR_MOODS.equals(screen)) renderMoodUniverse();
        else if (SCR_MOOD_DETAIL.equals(screen)) renderMoodDetail();
        else if (SCR_MOOD_MIX.equals(screen)) renderMoodMixBuilder();
        else if (SCR_LANGUAGES.equals(screen)) renderLanguages();
        else if (SCR_LANG_DETAIL.equals(screen)) renderLanguageDetail();
        else if (SCR_SEARCH.equals(screen)) renderSearch(lastSearchQuery);
        else if (SCR_LIBRARY.equals(screen)) renderLibrary();
        else if (SCR_QUEUE.equals(screen)) renderQueue();
        else if (SCR_SETTINGS.equals(screen)) renderSettings();

        if (animate) {
            contentHost.setAlpha(0f);
            contentHost.setTranslationY(24f);
            contentHost.animate().alpha(1f).translationY(0f).setDuration(240L)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private void updateBottomNavHighlight() {
        int active = 0xFFEC4899;
        int inactive = 0xFFA1A1AA;
        navHome.setTextColor(SCR_HOME.equals(currentScreen) ? active : inactive);
        navSearch.setTextColor(SCR_SEARCH.equals(currentScreen) ? active : inactive);
        navMoods.setTextColor((SCR_MOODS.equals(currentScreen) || SCR_MOOD_DETAIL.equals(currentScreen) || SCR_MOOD_MIX.equals(currentScreen)) ? active : inactive);
        navLibrary.setTextColor(SCR_LIBRARY.equals(currentScreen) ? active : inactive);
        boolean isMore = SCR_DISCOVER.equals(currentScreen) || SCR_ALL_SONGS.equals(currentScreen)
                || SCR_LANGUAGES.equals(currentScreen) || SCR_LANG_DETAIL.equals(currentScreen)
                || SCR_QUEUE.equals(currentScreen) || SCR_SETTINGS.equals(currentScreen);
        navMore.setTextColor(isMore ? active : inactive);
    }

    private void syncFromService() {
        long sleepEnd = MusicPlaybackService.sleepEndTimeMs;
        if (sleepEnd > System.currentTimeMillis()) {
            long sec = (sleepEnd - System.currentTimeMillis()) / 1000L;
            btnFullSleep.setText(String.format(Locale.US, "☾ %d:%02d", sec / 60, sec % 60));
        } else {
            btnFullSleep.setText("☾ Off");
        }

        updateTransportUi();
        MusicTrack cur = MusicPlaybackService.currentTrack;
        if (cur == null) return;

        tvMiniTitle.setText(cur.title);
        tvMiniArtist.setText(cur.artist + " • " + cur.language);
        btnMiniPlay.setText(MusicPlaybackService.isPlaying ? "❚❚" : "▶");
        boolean liked = recommender.isLiked(cur);
        btnMiniLike.setText(liked ? "♥" : "♡");
        btnMiniLike.setTextColor(liked ? 0xFFEC4899 : 0xFFFFFFFF);
        miniVisualizer.setPlaying(MusicPlaybackService.isPlaying);

        tvFullTitle.setText(cur.title);
        tvFullArtist.setText(cur.artist + " • " + cur.getBadgeText());
        tvFullStatus.setText(MusicPlaybackService.statusMessage);
        btnFullPlay.setText(MusicPlaybackService.isPlaying ? "❚❚" : "▶");
        btnFullLike.setText(liked ? "♥ Liked" : "♡ Like");
        btnFullLike.setBackgroundResource(liked ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        boolean followed = recommender.isArtistFollowed(cur.artist);
        btnFullFollow.setText(followed ? "✓ Following" : "+ Follow");
        btnFullFollow.setBackgroundResource(followed ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
        fullVisualizer.setPlaying(MusicPlaybackService.isPlaying && fullPlayerOverlay.getVisibility() == View.VISIBLE);
        updateFullArtPulse(MusicPlaybackService.isPlaying && fullPlayerOverlay.getVisibility() == View.VISIBLE);

        // Tint full-screen player mood atmosphere softly
        YumeData.MoodItem curMood = YumeData.findMood(cur.mood != null ? cur.mood.toLowerCase() : "");
        if (curMood != null && cur.mood != null && curMood.name.equalsIgnoreCase(cur.mood)) {
            fullAtmosphere.setMoodColors(curMood.colorStart, curMood.colorEnd, curMood.atmosphereMode);
        }

        if (!isSeeking) {
            int pos = Math.max(0, MusicPlaybackService.currentPositionMs);
            int dur = Math.max(0, MusicPlaybackService.totalDurationMs);
            tvFullElapsed.setText(formatTime(pos / 1000));
            if (dur > 0) {
                tvFullTotal.setText(formatTime(dur / 1000));
                int progress = (int) ((pos * 1000L) / dur);
                miniProgress.setProgress(progress);
                fullSeekBar.setProgress(progress);
            }
        }

        if (MusicPlaybackService.currentArt != null) {
            miniArtImage.setImageBitmap(MusicPlaybackService.currentArt);
            fullArtImage.setImageBitmap(MusicPlaybackService.currentArt);
            lastArtTrackId = cur.id;
        } else if (!cur.id.equals(lastArtTrackId)) {
            miniArtImage.setImageDrawable(null);
            fullArtImage.setImageDrawable(null);
            int seed = Math.abs(cur.title.hashCode());
            miniArtFallback.configure(0xFFA855F7, 0xFFEC4899, seed, 10f, "♪");
            fullArtFallback.configure(0xFFA855F7, 0xFFEC4899, seed, 22f, "♫");
            lastArtTrackId = cur.id;
        }
    }

    private void updateTransportUi() {
        btnFullShuffle.setTextColor(recommender.isShuffleEnabled() ? 0xFF4BE8FF : 0xFFA1A1AA);
        int rpt = recommender.getRepeatMode();
        btnFullRepeat.setText(rpt == 2 ? "↻ 1" : rpt == 1 ? "↻ All" : "↻ Off");
        btnFullRepeat.setTextColor(rpt == 0 ? 0xFFA1A1AA : 0xFFA855F7);
    }

    private void updateFullArtPulse(boolean playing) {
        if (playing) {
            if (fullArtPulseX == null) {
                fullArtPulseX = ObjectAnimator.ofFloat(fullArtImage, "scaleX", 1f, 1.035f, 1f);
                fullArtPulseX.setDuration(1700L);
                fullArtPulseX.setRepeatCount(ValueAnimator.INFINITE);
                fullArtPulseY = ObjectAnimator.ofFloat(fullArtImage, "scaleY", 1f, 1.035f, 1f);
                fullArtPulseY.setDuration(1700L);
                fullArtPulseY.setRepeatCount(ValueAnimator.INFINITE);
            }
            if (!fullArtPulseX.isStarted()) { fullArtPulseX.start(); fullArtPulseY.start(); }
        } else {
            if (fullArtPulseX != null && fullArtPulseX.isStarted()) { fullArtPulseX.cancel(); fullArtPulseY.cancel(); }
            fullArtImage.setScaleX(1f);
            fullArtImage.setScaleY(1f);
        }
    }

    // =========================================================================
    // 1. HOME SCREEN
    // =========================================================================
    private void renderHome() {
        final int token = loadToken.get();
        // Quick Anime Atmosphere Strip
        HorizontalScrollView modeStrip = new HorizontalScrollView(this);
        modeStrip.setHorizontalScrollBarEnabled(false);
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < YumeData.MODE_NAMES.length; i++) {
            final int mIdx = i;
            TextView chip = makeChip(YumeData.MODE_EMOJIS[i] + " " + YumeData.MODE_NAMES[i],
                    recommender.getAtmosphereMode() == i ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    applyAtmosphereMode(mIdx);
                    openScreen(SCR_HOME, false);
                }
            });
            modeRow.addView(chip);
        }
        modeStrip.addView(modeRow);
        addBottomMargin(modeStrip, 10);
        contentHost.addView(modeStrip);

        // Hero Anime Universe Card
        FrameLayout hero = new FrameLayout(this);
        hero.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(148), 12));
        AnimeArtView heroArt = new AnimeArtView(this);
        heroArt.configure(0xFFA855F7, 0xFFEC4899, 707, 18f, "");
        hero.addView(heroArt, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout heroOverlay = new LinearLayout(this);
        heroOverlay.setOrientation(LinearLayout.VERTICAL);
        heroOverlay.setGravity(Gravity.BOTTOM);
        heroOverlay.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable scrim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x11090812, 0xCC090812});
        scrim.setCornerRadius(dp(18));
        heroOverlay.setBackground(scrim);

        TextView badge = new TextView(this);
        badge.setText("✦ YUME UNIVERSE • v" + AppUpdater.getCurrentVersionName(this));
        badge.setTextColor(0xFF4BE8FF);
        badge.setTextSize(10.5f);
        badge.setTypeface(null, Typeface.BOLD);
        heroOverlay.addView(badge);

        TextView hTitle = new TextView(this);
        hTitle.setText("Enter Your Music Universe");
        hTitle.setTextColor(0xFFFFFFFF);
        hTitle.setTextSize(19f);
        hTitle.setTypeface(null, Typeface.BOLD);
        heroOverlay.addView(hTitle);

        TextView hSub = new TextView(this);
        hSub.setText("30 Moods • 28 Languages • Full 320K HQ • Ad-Free");
        hSub.setTextColor(0xFFE2E8F0);
        hSub.setTextSize(11.5f);
        heroOverlay.addView(hSub);

        LinearLayout hBtns = new LinearLayout(this);
        hBtns.setOrientation(LinearLayout.HORIZONTAL);
        hBtns.setPadding(0, dp(8), 0, 0);
        Button bExplore = makeSmallBtn("♪ Discover", R.drawable.btn_primary);
        bExplore.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_DISCOVER, true); } });
        Button bMix = makeSmallBtn("✦ Mood Mix", R.drawable.btn_secondary);
        bMix.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_MOOD_MIX, true); } });
        hBtns.addView(bExplore);
        addStartMargin(bMix, 8);
        hBtns.addView(bMix);
        heroOverlay.addView(hBtns);
        hero.addView(heroOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        contentHost.addView(hero);

        // Quick Shortcut Grid (All Songs, Languages, Discover, Queue)
        LinearLayout quickRow = new LinearLayout(this);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        quickRow.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        quickRow.addView(makeQuickTile("♫ All Songs", "Full Catalog", 0xFFA855F7, new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_ALL_SONGS, true); } }));
        View sp1 = new View(this); sp1.setLayoutParams(new LinearLayout.LayoutParams(dp(8), 1)); quickRow.addView(sp1);
        quickRow.addView(makeQuickTile("🌐 Languages", "28 Languages", 0xFFEC4899, new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_LANGUAGES, true); } }));
        contentHost.addView(quickRow);

        // Featured Anime Playlists Horizontal Shelf
        addSectionHeader("Featured Anime Playlists", "See All →", new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_DISCOVER, true); } });
        addShelfRow(YumeData.getHomeFeaturedPlaylists());

        // Your Favourite Languages Pills
        addSectionHeader("Your Languages", "Manage →", new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_LANGUAGES, true); } });
        HorizontalScrollView langScroll = new HorizontalScrollView(this);
        langScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout langRow = new LinearLayout(this);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final String lname : recommender.getPreferredLanguages()) {
            TextView c = makeChip("♫ " + lname, R.drawable.bg_chip_spotify);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectedLang = YumeData.findLanguage(lname);
                    selectedLangSub = "";
                    openScreen(SCR_LANG_DETAIL, true);
                }
            });
            langRow.addView(c);
        }
        langScroll.addView(langRow);
        addBottomMargin(langScroll, 12);
        contentHost.addView(langScroll);

        // Recently Played (if any)
        List<MusicTrack> recent = recommender.getRecentTracks();
        if (!recent.isEmpty()) {
            addSectionHeader("Recently Played", "Library →", new View.OnClickListener() {
                @Override public void onClick(View v) { activeLibTab = "Recent"; openScreen(SCR_LIBRARY, true); }
            });
            int rCount = Math.min(recent.size(), 4);
            for (int i = 0; i < rCount; i++) addTrackRow(contentHost, recent.get(i), recent, token, null, i);
        }

        // Made For You / Your Daily Mix (Live Real Tracks)
        addSectionHeader("Made For You • Daily Mix", "Refresh ↻", new View.OnClickListener() {
            @Override public void onClick(View v) { openScreen(SCR_HOME, false); }
        });
        final LinearLayout mixHost = new LinearLayout(this);
        mixHost.setOrientation(LinearLayout.VERTICAL);
        final TextView loadingTv = makeMutedText("✦ Curating your personal HQ mix...");
        mixHost.addView(loadingTv);
        contentHost.addView(mixHost);

        List<String> prefLangs = recommender.getPreferredLanguages();
        final String primaryLang = prefLangs.isEmpty() ? "Hindi" : prefLangs.get(new Random().nextInt(prefLangs.size()));
        new Thread(new Runnable() {
            @Override public void run() {
                List<MusicTrack> tracks = sources.searchOnline("", primaryLang, "all");
                final List<MusicTrack> ranked = recommender.rankTracks(tracks, MusicPlaybackService.currentTrack);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (token != loadToken.get()) return;
                        mixHost.removeAllViews();
                        if (ranked.isEmpty()) { mixHost.addView(makeMutedText("Connect to internet to load live music.")); return; }
                        activePool.clear();
                        activePool.addAll(ranked);
                        int n = Math.min(ranked.size(), 10);
                        for (int i = 0; i < n; i++) addTrackRow(mixHost, ranked.get(i), ranked, token, null, i);
                    }
                });
            }
        }).start();
    }

    // =========================================================================
    // 2. DISCOVER SCREEN
    // =========================================================================
    private void renderDiscover() {
        final int token = loadToken.get();
        addTitleBlock("Discover Universe", "Global Charts, Regional Hits & Anime Soundtracks");

        addSectionHeader("Top Charts & Collections", null, null);
        addShelfRow(YumeData.getDiscoverCharts());

        addSectionHeader("Popular Artists", null, null);
        HorizontalScrollView artistScroll = new HorizontalScrollView(this);
        artistScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout artistRow = new LinearLayout(this);
        artistRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final String artist : YumeData.POPULAR_ARTISTS) {
            TextView c = makeChip("★ " + artist, recommender.isArtistFollowed(artist) ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { lastSearchQuery = artist; openScreen(SCR_SEARCH, true); }
            });
            artistRow.addView(c);
        }
        artistScroll.addView(artistRow);
        addBottomMargin(artistScroll, 12);
        contentHost.addView(artistScroll);

        addSectionHeader("Trending Live Right Now", "All Songs →", new View.OnClickListener() {
            @Override public void onClick(View v) { openScreen(SCR_ALL_SONGS, true); }
        });
        final LinearLayout listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        listHost.addView(makeMutedText("Loading live HQ chart tracks..."));
        contentHost.addView(listHost);

        new Thread(new Runnable() {
            @Override public void run() {
                final List<MusicTrack> tracks = sources.searchOnline("", "All", "all");
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (token != loadToken.get()) return;
                        listHost.removeAllViews();
                        activePool.clear(); activePool.addAll(tracks);
                        for (int i = 0; i < Math.min(tracks.size(), 18); i++) addTrackRow(listHost, tracks.get(i), tracks, token, null, i);
                    }
                });
            }
        }).start();
    }

    // =========================================================================
    // 3. ALL SONGS (SCALABLE PAGINATED LIBRARY)
    // =========================================================================
    private void renderAllSongs(boolean reset) {
        if (reset) { allSongsPage = 0; allSongsPool.clear(); }
        final int token = loadToken.get();
        addTitleBlock("All Songs Library", "Scalable real catalog • Paginated with Load More");

        // Language Filter Chips
        HorizontalScrollView filterScroll = new HorizontalScrollView(this);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final String fl : new String[]{"All", "Hindi", "English", "Gujarati", "Punjabi", "Japanese", "Korean"}) {
            TextView chip = makeChip(fl, allSongsLang.equalsIgnoreCase(fl) ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { allSongsLang = fl; renderAllSongs(true); }
            });
            filterRow.addView(chip);
        }
        filterScroll.addView(filterRow);
        addBottomMargin(filterScroll, 8);
        contentHost.addView(filterScroll);

        // Action Bar: Play All, Shuffle All, Sort
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        Button bPlay = makeSmallBtn("▶ Play All", R.drawable.btn_primary);
        bPlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (!allSongsPool.isEmpty()) MusicPlaybackService.playTrack(MainActivity.this, allSongsPool.get(0), allSongsPool, "All"); }
        });
        Button bShuf = makeSmallBtn("⇄ Shuffle", R.drawable.btn_secondary);
        bShuf.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!allSongsPool.isEmpty()) {
                    recommender.setShuffleEnabled(true);
                    MusicPlaybackService.playTrack(MainActivity.this, allSongsPool.get(new Random().nextInt(allSongsPool.size())), allSongsPool, "All");
                }
            }
        });
        Button bSort = makeSmallBtn("Sort: " + allSongsSort, R.drawable.btn_secondary);
        bSort.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final String[] sorts = new String[]{"Default", "Title", "Artist", "Duration"};
                new AlertDialog.Builder(MainActivity.this).setTitle("Sort Songs").setItems(sorts, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { allSongsSort = sorts[w]; openScreen(SCR_ALL_SONGS, false); }
                }).show();
            }
        });
        bar.addView(bPlay); addStartMargin(bShuf, 6); bar.addView(bShuf); addStartMargin(bSort, 6); bar.addView(bSort);
        contentHost.addView(bar);

        final TextView countLabel = makeMutedText("Loaded " + allSongsPool.size() + " songs...");
        addBottomMargin(countLabel, 6);
        contentHost.addView(countLabel);

        final LinearLayout listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        contentHost.addView(listHost);

        final Button btnLoadMore = new Button(this);
        btnLoadMore.setText("↓ Load More Songs");
        btnLoadMore.setAllCaps(false);
        btnLoadMore.setTextColor(0xFFFFFFFF);
        btnLoadMore.setBackgroundResource(R.drawable.btn_secondary);
        btnLoadMore.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(42), 14));
        btnLoadMore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { fetchNextAllSongsPage(listHost, countLabel, btnLoadMore, token); }
        });
        contentHost.addView(btnLoadMore);

        if (allSongsPool.isEmpty()) fetchNextAllSongsPage(listHost, countLabel, btnLoadMore, token);
        else paintAllSongsList(listHost, countLabel, token);
    }

    private void fetchNextAllSongsPage(final LinearLayout listHost, final TextView countLabel, final Button btnMore, final int token) {
        btnMore.setEnabled(false);
        btnMore.setText("Loading page " + (allSongsPage + 1) + "...");
        final int page = allSongsPage;
        final String q = allSongsLang.equalsIgnoreCase("All") ? "music" : YumeData.findLanguage(allSongsLang).defaultQuery;
        new Thread(new Runnable() {
            @Override public void run() {
                final List<MusicTrack> batch = sources.searchOnlinePaged(q, allSongsLang, page);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (token != loadToken.get()) return;
                        Set<String> ids = new HashSet<>();
                        for (MusicTrack e : allSongsPool) ids.add(e.id);
                        int added = 0;
                        for (MusicTrack t : batch) if (ids.add(t.id)) { allSongsPool.add(t); added++; }
                        allSongsPage++;
                        btnMore.setEnabled(true);
                        btnMore.setText(added > 0 ? "↓ Load More Songs (" + allSongsPool.size() + " loaded)" : "No more tracks — Tap to retry");
                        paintAllSongsList(listHost, countLabel, token);
                    }
                });
            }
        }).start();
    }

    private void paintAllSongsList(LinearLayout listHost, TextView countLabel, int token) {
        listHost.removeAllViews();
        List<MusicTrack> view = new ArrayList<>(allSongsPool);
        if ("Title".equals(allSongsSort)) Collections.sort(view, new Comparator<MusicTrack>() { @Override public int compare(MusicTrack a, MusicTrack b) { return a.title.compareToIgnoreCase(b.title); } });
        else if ("Artist".equals(allSongsSort)) Collections.sort(view, new Comparator<MusicTrack>() { @Override public int compare(MusicTrack a, MusicTrack b) { return a.artist.compareToIgnoreCase(b.artist); } });
        else if ("Duration".equals(allSongsSort)) Collections.sort(view, new Comparator<MusicTrack>() { @Override public int compare(MusicTrack a, MusicTrack b) { return Integer.compare(b.durationSeconds, a.durationSeconds); } });
        countLabel.setText(view.size() + " full-length HQ tracks loaded (" + allSongsLang + ")");
        activePool.clear(); activePool.addAll(view);
        for (int i = 0; i < view.size(); i++) addTrackRow(listHost, view.get(i), view, token, null, Math.min(i, 10));
    }

    // =========================================================================
    // 4. MOOD UNIVERSE (30 MOODS + MY MOOD MIX)
    // =========================================================================
    private void renderMoodUniverse() {
        addTitleBlock("Mood Universe", "30 Anime Moods • Every mood transforms your atmosphere");

        // MY MOOD MIX Featured Banner
        LinearLayout mixBanner = new LinearLayout(this);
        mixBanner.setOrientation(LinearLayout.HORIZONTAL);
        mixBanner.setGravity(Gravity.CENTER_VERTICAL);
        mixBanner.setBackgroundResource(R.drawable.bg_card_glow);
        mixBanner.setPadding(dp(14), dp(14), dp(14), dp(14));
        mixBanner.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        LinearLayout mixText = new LinearLayout(this);
        mixText.setOrientation(LinearLayout.VERTICAL);
        mixText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView mt1 = new TextView(this); mt1.setText("✦ MY MOOD MIX"); mt1.setTextColor(0xFFFFFFFF); mt1.setTextSize(15f); mt1.setTypeface(null, Typeface.BOLD);
        TextView mt2 = new TextView(this); mt2.setText("Blend 2+ moods (e.g. Sad + Rainy Day) & save mixes"); mt2.setTextColor(0xFFE2E8F0); mt2.setTextSize(11f);
        mixText.addView(mt1); mixText.addView(mt2);
        Button mb = makeSmallBtn("Build →", R.drawable.btn_primary);
        mb.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_MOOD_MIX, true); } });
        mixBanner.addView(mixText); mixBanner.addView(mb);
        mixBanner.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_MOOD_MIX, true); } });
        contentHost.addView(mixBanner);

        // 2-column grid of all 30 moods
        YumeData.MoodItem[] moods = YumeData.getAllMoods();
        for (int i = 0; i < moods.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(96), 8));
            row.addView(makeMoodCard(moods[i]));
            View gap = new View(this); gap.setLayoutParams(new LinearLayout.LayoutParams(dp(8), 1)); row.addView(gap);
            if (i + 1 < moods.length) row.addView(makeMoodCard(moods[i + 1]));
            else { View empty = new View(this); empty.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f)); row.addView(empty); }
            contentHost.addView(row);
        }
    }

    private View makeMoodCard(final YumeData.MoodItem m) {
        FrameLayout card = new FrameLayout(this);
        card.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        AnimeArtView art = new AnimeArtView(this);
        art.configure(m.colorStart, m.colorEnd, m.artSeed, 14f, "");
        card.addView(art, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout ov = new LinearLayout(this);
        ov.setOrientation(LinearLayout.VERTICAL);
        ov.setGravity(Gravity.BOTTOM);
        ov.setPadding(dp(10), dp(8), dp(10), dp(10));
        GradientDrawable scrim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x10090812, 0xCC090812});
        scrim.setCornerRadius(dp(14));
        ov.setBackground(scrim);
        TextView t = new TextView(this); t.setText(m.emoji + " " + m.name); t.setTextColor(0xFFFFFFFF); t.setTextSize(13.5f); t.setTypeface(null, Typeface.BOLD); t.setMaxLines(1);
        TextView s = new TextView(this); s.setText(m.tagline); s.setTextColor(0xFFE2E8F0); s.setTextSize(9.5f); s.setMaxLines(2);
        ov.addView(t); ov.addView(s);
        card.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                animatePress(v);
                selectedMood = m;
                yumeAtmosphere.setMoodColors(m.colorStart, m.colorEnd, m.atmosphereMode);
                openScreen(SCR_MOOD_DETAIL, true);
            }
        });
        return card;
    }

    private void renderMoodDetail() {
        if (selectedMood == null) { openScreen(SCR_MOODS, false); return; }
        final YumeData.MoodItem m = selectedMood;
        final int token = loadToken.get();

        Button back = makeSmallBtn("← All Moods", R.drawable.bg_chip);
        addBottomMargin(back, 8);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { yumeAtmosphere.clearMoodTint(recommender.getAtmosphereMode()); openScreen(SCR_MOODS, true); } });
        contentHost.addView(back);

        FrameLayout banner = new FrameLayout(this);
        banner.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(130), 12));
        AnimeArtView art = new AnimeArtView(this);
        art.configure(m.colorStart, m.colorEnd, m.artSeed, 18f, m.emoji);
        banner.addView(art, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout ov = new LinearLayout(this);
        ov.setOrientation(LinearLayout.VERTICAL); ov.setGravity(Gravity.BOTTOM); ov.setPadding(dp(14), dp(10), dp(14), dp(12));
        GradientDrawable scrim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x10090812, 0xCC090812});
        scrim.setCornerRadius(dp(18)); ov.setBackground(scrim);
        TextView t = new TextView(this); t.setText(m.emoji + " " + m.name + " Universe"); t.setTextColor(0xFFFFFFFF); t.setTextSize(19f); t.setTypeface(null, Typeface.BOLD);
        TextView s = new TextView(this); s.setText(m.tagline + " • Atmosphere shifted!"); s.setTextColor(0xFFE2E8F0); s.setTextSize(11.5f);
        ov.addView(t); ov.addView(s);
        banner.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        contentHost.addView(banner);

        final LinearLayout listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        final List<MusicTrack> moodTracks = new ArrayList<>();

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        Button bPlay = makeSmallBtn("▶ Play All", R.drawable.btn_primary);
        bPlay.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (!moodTracks.isEmpty()) MusicPlaybackService.playTrack(MainActivity.this, moodTracks.get(0), moodTracks, "All"); } });
        Button bShuf = makeSmallBtn("⇄ Shuffle", R.drawable.btn_secondary);
        bShuf.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (!moodTracks.isEmpty()) { recommender.setShuffleEnabled(true); MusicPlaybackService.playTrack(MainActivity.this, moodTracks.get(new Random().nextInt(moodTracks.size())), moodTracks, "All"); } } });
        actions.addView(bPlay); addStartMargin(bShuf, 8); actions.addView(bShuf);
        contentHost.addView(actions);

        listHost.addView(makeMutedText("Finding " + m.name + " tracks..."));
        contentHost.addView(listHost);

        new Thread(new Runnable() {
            @Override public void run() {
                final List<MusicTrack> res = sources.searchOnline(m.query, "All", m.id);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (token != loadToken.get()) return;
                        listHost.removeAllViews();
                        moodTracks.addAll(res);
                        activePool.clear(); activePool.addAll(res);
                        if (res.isEmpty()) { listHost.addView(makeMutedText("No tracks loaded right now.")); return; }
                        for (int i = 0; i < res.size(); i++) addTrackRow(listHost, res.get(i), res, token, null, i);
                    }
                });
            }
        }).start();
    }

    // =========================================================================
    // 5. MY MOOD MIX BUILDER
    // =========================================================================
    private void renderMoodMixBuilder() {
        final int token = loadToken.get();
        addTitleBlock("✦ MY MOOD MIX", "Select 2 or more moods to blend your custom anime playlist");

        // Saved Mood Mixes
        List<MusicRecommender.MoodMix> saved = recommender.getMoodMixes();
        if (!saved.isEmpty()) {
            addSectionHeader("Your Saved Mood Mixes", null, null);
            for (final MusicRecommender.MoodMix mm : saved) {
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL); card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackgroundResource(R.drawable.bg_card);
                card.setPadding(dp(12), dp(10), dp(8), dp(10));
                card.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
                LinearLayout inf = new LinearLayout(this); inf.setOrientation(LinearLayout.VERTICAL); inf.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView n = new TextView(this); n.setText("✦ " + mm.name); n.setTextColor(0xFFFFFFFF); n.setTextSize(13f); n.setTypeface(null, Typeface.BOLD);
                StringBuilder sb = new StringBuilder();
                for (String mid : mm.moodIds) { if (sb.length() > 0) sb.append(" + "); sb.append(YumeData.findMood(mid).name); }
                TextView sub = new TextView(this); sub.setText(sb.toString()); sub.setTextColor(0xFFA855F7); sub.setTextSize(10.5f);
                inf.addView(n); inf.addView(sub);
                Button bRun = makeSmallBtn("▶", R.drawable.btn_primary);
                bRun.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { mixSelectedMoodIds.clear(); mixSelectedMoodIds.addAll(mm.moodIds); openScreen(SCR_MOOD_MIX, false); }
                });
                Button bDel = makeSmallBtn("⋮", R.drawable.bg_chip);
                bDel.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        new AlertDialog.Builder(MainActivity.this).setTitle(mm.name).setItems(new String[]{"Rename Mix", "Delete Mix"}, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                if (w == 0) {
                                    final EditText et = new EditText(MainActivity.this); et.setText(mm.name);
                                    new AlertDialog.Builder(MainActivity.this).setTitle("Rename Mood Mix").setView(et)
                                            .setPositiveButton("Save", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface dd, int ww) { if (!et.getText().toString().trim().isEmpty()) { recommender.renameMoodMix(mm.id, et.getText().toString()); openScreen(SCR_MOOD_MIX, false); } } })
                                            .setNegativeButton("Cancel", null).show();
                                } else { recommender.deleteMoodMix(mm.id); openScreen(SCR_MOOD_MIX, false); }
                            }
                        }).show();
                    }
                });
                card.addView(inf); card.addView(bRun); addStartMargin(bDel, 5); card.addView(bDel);
                contentHost.addView(card);
            }
        }

        // Multi-mood Selector Grid
        addSectionHeader("Tap Moods to Combine (" + mixSelectedMoodIds.size() + " selected)", null, null);
        YumeData.MoodItem[] all = YumeData.getAllMoods();
        for (int i = 0; i < all.length; i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
            for (int j = 0; j < 3; j++) {
                if (i + j >= all.length) { View e = new View(this); e.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f)); row.addView(e); continue; }
                final YumeData.MoodItem m = all[i + j];
                boolean sel = mixSelectedMoodIds.contains(m.id);
                TextView c = new TextView(this);
                c.setText(m.emoji + " " + m.name);
                c.setTextColor(0xFFFFFFFF); c.setTextSize(10.5f); c.setTypeface(null, Typeface.BOLD);
                c.setGravity(Gravity.CENTER);
                c.setBackgroundResource(sel ? R.drawable.bg_chip_active : R.drawable.bg_chip);
                c.setPadding(dp(4), dp(8), dp(4), dp(8));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j > 0) lp.setMarginStart(dp(5));
                c.setLayoutParams(lp);
                c.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (mixSelectedMoodIds.contains(m.id)) mixSelectedMoodIds.remove(m.id); else mixSelectedMoodIds.add(m.id);
                        openScreen(SCR_MOOD_MIX, false);
                    }
                });
                row.addView(c);
            }
            contentHost.addView(row);
        }

        final LinearLayout resultsHost = new LinearLayout(this);
        resultsHost.setOrientation(LinearLayout.VERTICAL);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        Button bGen = makeSmallBtn("✦ Generate Mix", R.drawable.btn_primary);
        Button bSave = makeSmallBtn("♥ Save Mix", R.drawable.btn_secondary);
        btns.addView(bGen); addStartMargin(bSave, 8); btns.addView(bSave);
        contentHost.addView(btns);
        contentHost.addView(resultsHost);

        final Runnable runMix = new Runnable() {
            @Override public void run() {
                if (mixSelectedMoodIds.isEmpty()) { Toast.makeText(MainActivity.this, "Select at least 1 mood!", Toast.LENGTH_SHORT).show(); return; }
                resultsHost.removeAllViews();
                resultsHost.addView(makeMutedText("Blending your custom mood mix..."));
                final List<String> chosen = new ArrayList<>(mixSelectedMoodIds);
                new Thread(new Runnable() {
                    @Override public void run() {
                        List<MusicTrack> merged = new ArrayList<>();
                        Set<String> seen = new HashSet<>();
                        for (String id : chosen) {
                            YumeData.MoodItem mi = YumeData.findMood(id);
                            for (MusicTrack t : sources.searchOnline(mi.query, "All", mi.id)) {
                                if (seen.add(t.id)) merged.add(t);
                            }
                            if (merged.size() >= 28) break;
                        }
                        final List<MusicTrack> finalMix = recommender.rankTracks(merged, MusicPlaybackService.currentTrack);
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (token != loadToken.get()) return;
                                resultsHost.removeAllViews();
                                activePool.clear(); activePool.addAll(finalMix);
                                for (int i = 0; i < Math.min(finalMix.size(), 20); i++) addTrackRow(resultsHost, finalMix.get(i), finalMix, token, null, i);
                            }
                        });
                    }
                }).start();
            }
        };

        bGen.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { runMix.run(); } });
        bSave.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (mixSelectedMoodIds.isEmpty()) { Toast.makeText(MainActivity.this, "Select moods first!", Toast.LENGTH_SHORT).show(); return; }
                final EditText et = new EditText(MainActivity.this);
                et.setHint("e.g. Rainy Midnight Drive");
                new AlertDialog.Builder(MainActivity.this).setTitle("Save Mood Mix").setView(et)
                        .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                String n = et.getText().toString().trim();
                                if (!n.isEmpty()) { recommender.saveMoodMix(n, new ArrayList<>(mixSelectedMoodIds)); Toast.makeText(MainActivity.this, "Saved!", Toast.LENGTH_SHORT).show(); openScreen(SCR_MOOD_MIX, false); }
                            }
                        }).setNegativeButton("Cancel", null).show();
            }
        });
        if (!mixSelectedMoodIds.isEmpty()) runMix.run();
    }

    // =========================================================================
    // 6. LANGUAGES UNIVERSE (16 INDIAN + 12 INTERNATIONAL)
    // =========================================================================
    private void renderLanguages() {
        addTitleBlock("Languages Universe", "28 Indian & International Languages • Tap to explore");

        Button btnPrefs = makeSmallBtn("★ Edit Preferred Languages (" + recommender.getPreferredLanguages().size() + ")", R.drawable.btn_primary);
        addBottomMargin(btnPrefs, 10);
        btnPrefs.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showPreferredLanguagesDialog(); } });
        contentHost.addView(btnPrefs);

        addSectionHeader("Indian Languages (16)", null, null);
        addLanguageGrid(YumeData.getIndianLanguages());

        addSectionHeader("International Languages (12)", null, null);
        addLanguageGrid(YumeData.getInternationalLanguages());
    }

    private void addLanguageGrid(List<YumeData.LanguageItem> langs) {
        for (int i = 0; i < langs.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(72), 7));
            row.addView(makeLanguageCard(langs.get(i)));
            View g = new View(this); g.setLayoutParams(new LinearLayout.LayoutParams(dp(7), 1)); row.addView(g);
            if (i + 1 < langs.size()) row.addView(makeLanguageCard(langs.get(i + 1)));
            else { View e = new View(this); e.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f)); row.addView(e); }
            contentHost.addView(row);
        }
    }

    private View makeLanguageCard(final YumeData.LanguageItem l) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(8), dp(10), dp(8));
        card.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{withAlpha(l.colorStart, 0xCC), withAlpha(l.colorEnd, 0xAA)});
        gd.setCornerRadius(dp(14));
        gd.setStroke(dp(1), 0x55FFFFFF);
        card.setBackground(gd);

        boolean fav = recommender.getPreferredLanguages().contains(l.name);
        TextView t = new TextView(this); t.setText((fav ? "★ " : "") + l.name); t.setTextColor(0xFFFFFFFF); t.setTextSize(13.5f); t.setTypeface(null, Typeface.BOLD);
        TextView n = new TextView(this); n.setText(l.nativeName + " • " + l.collections.length + " collections"); n.setTextColor(0xFFF3E8FF); n.setTextSize(10f); n.setMaxLines(1);
        card.addView(t); card.addView(n);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { animatePress(v); selectedLang = l; selectedLangSub = ""; openScreen(SCR_LANG_DETAIL, true); }
        });
        return card;
    }

    private void renderLanguageDetail() {
        if (selectedLang == null) { openScreen(SCR_LANGUAGES, false); return; }
        final YumeData.LanguageItem l = selectedLang;
        final int token = loadToken.get();

        Button back = makeSmallBtn("← All Languages", R.drawable.bg_chip);
        addBottomMargin(back, 8);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_LANGUAGES, true); } });
        contentHost.addView(back);

        addTitleBlock(l.name + " • " + l.nativeName, "Select a curated collection or browse top tracks");

        // Sub-collection chips (e.g. Garba, Folk, Romantic, Anime Openings, J-Pop...)
        HorizontalScrollView subScroll = new HorizontalScrollView(this);
        subScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView allChip = makeChip("All " + l.name, selectedLangSub.isEmpty() ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        allChip.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { selectedLangSub = ""; openScreen(SCR_LANG_DETAIL, false); } });
        subRow.addView(allChip);
        for (final String col : l.collections) {
            TextView c = makeChip(col, col.equals(selectedLangSub) ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { selectedLangSub = col; openScreen(SCR_LANG_DETAIL, false); } });
            subRow.addView(c);
        }
        subScroll.addView(subRow);
        addBottomMargin(subScroll, 10);
        contentHost.addView(subScroll);

        final LinearLayout listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        listHost.addView(makeMutedText("Loading " + l.name + (selectedLangSub.isEmpty() ? "" : " • " + selectedLangSub) + " HQ tracks..."));
        contentHost.addView(listHost);

        final String query = selectedLangSub.isEmpty() ? l.defaultQuery : selectedLangSub.toLowerCase();
        new Thread(new Runnable() {
            @Override public void run() {
                final List<MusicTrack> res = sources.searchOnline(query, l.name, "all");
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (token != loadToken.get()) return;
                        listHost.removeAllViews();
                        activePool.clear(); activePool.addAll(res);
                        if (res.isEmpty()) { listHost.addView(makeMutedText("No tracks found for this collection yet.")); return; }
                        for (int i = 0; i < res.size(); i++) addTrackRow(listHost, res.get(i), res, token, null, i);
                    }
                });
            }
        }).start();
    }

    // =========================================================================
    // 7. GLOBAL SEARCH SCREEN (NORMAL, LYRICS SEARCH & YOUTUBE MUSIC VIDEOS)
    // =========================================================================
    private void renderSearch(String initialQuery) {
        addTitleBlock("Global Search", "Titles, artists, native scripts, lyrics & music videos");

        // Search Mode Selector: Normal | Lyrics | Videos
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));
        String[][] modes = new String[][]{
                {"normal", "♪ Normal"},
                {"lyrics", "✎ Lyrics"},
                {"videos", "▶ Videos"}
        };
        for (int i = 0; i < modes.length; i++) {
            final String mKey = modes[i][0];
            TextView mb = new TextView(this);
            mb.setText(modes[i][1]);
            mb.setTextColor(0xFFFFFFFF);
            mb.setTextSize(11.5f);
            mb.setTypeface(null, Typeface.BOLD);
            mb.setGravity(Gravity.CENTER);
            mb.setPadding(dp(8), dp(8), dp(8), dp(8));
            mb.setBackgroundResource(activeSearchMode.equals(mKey) ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMarginStart(dp(6));
            mb.setLayoutParams(lp);
            mb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    activeSearchMode = mKey;
                    openScreen(SCR_SEARCH, false);
                }
            });
            modeRow.addView(mb);
        }
        contentHost.addView(modeRow);

        // Search Bar
        LinearLayout searchBar = new LinearLayout(this);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));

        final EditText et = new EditText(this);
        et.setLayoutParams(new LinearLayout.LayoutParams(0, dp(42), 1f));
        et.setBackgroundResource(R.drawable.bg_input);
        et.setHint("lyrics".equals(activeSearchMode)
                ? "Type any remembered lyric line..."
                : "videos".equals(activeSearchMode)
                ? "Search music videos & official audio..."
                : "Search songs, artists, albums or lyrics...");
        et.setHintTextColor(0xFF9A8EC7);
        et.setTextColor(0xFFFFFFFF);
        et.setTextSize(12.5f);
        et.setSingleLine(true);
        et.setPadding(dp(14), 0, dp(14), 0);
        et.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        if (initialQuery != null) et.setText(initialQuery);

        Button btnGo = makeSmallBtn("Go", R.drawable.btn_primary);
        addStartMargin(btnGo, 6);
        searchBar.addView(et);
        searchBar.addView(btnGo);
        contentHost.addView(searchBar);

        // Language filter chips + Clear Filters
        HorizontalScrollView fScroll = new HorizontalScrollView(this);
        fScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout fRow = new LinearLayout(this); fRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final String fl : new String[]{"All", "Hindi", "English", "Gujarati", "Punjabi", "Japanese", "Korean"}) {
            TextView c = makeChip(fl, activeSearchFilter.equals(fl) ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { activeSearchFilter = fl; lastSearchQuery = et.getText().toString().trim(); openScreen(SCR_SEARCH, false); }
            });
            fRow.addView(c);
        }
        if (!"All".equals(activeSearchFilter)) {
            TextView clr = makeChip("✕ Clear", R.drawable.bg_chip_active);
            clr.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { activeSearchFilter = "All"; lastSearchQuery = et.getText().toString().trim(); openScreen(SCR_SEARCH, false); }
            });
            fRow.addView(clr);
        }
        fScroll.addView(fRow); addBottomMargin(fScroll, 10); contentHost.addView(fScroll);

        final LinearLayout resultsHost = new LinearLayout(this);
        resultsHost.setOrientation(LinearLayout.VERTICAL);

        final Runnable doSearch = new Runnable() {
            @Override public void run() {
                if (pendingDebounce != null) { debounceHandler.removeCallbacks(pendingDebounce); pendingDebounce = null; }
                final String q = et.getText().toString().trim();
                lastSearchQuery = q;
                hideKeyboard(et);
                if (q.isEmpty()) return;
                recommender.addRecentSearch(q);
                resultsHost.removeAllViews();
                final int sTok = loadToken.incrementAndGet();

                if ("lyrics".equals(activeSearchMode)) {
                    resultsHost.addView(makeMutedText("✎ Searching lyric indexes for \"" + q + "\"..."));
                    new Thread(new Runnable() {
                        @Override public void run() {
                            final LyricsService.LyricsSearchResult lr = lyricsService.searchByLyrics(q, sources);
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    if (sTok != loadToken.get()) return;
                                    resultsHost.removeAllViews();
                                    renderLyricsResults(resultsHost, lr, q, sTok);
                                }
                            });
                        }
                    }).start();
                } else if ("videos".equals(activeSearchMode)) {
                    resultsHost.addView(makeMutedText("▶ Searching YouTube Music Videos for \"" + q + "\"..."));
                    new Thread(new Runnable() {
                        @Override public void run() {
                            final YouTubeService.VideoSearchResult vr = youtubeService.searchMusicVideos(q, prefs.getYouTubeApiKey(), 10);
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    if (sTok != loadToken.get()) return;
                                    resultsHost.removeAllViews();
                                    renderVideoResults(resultsHost, vr, q, sTok);
                                }
                            });
                        }
                    }).start();
                } else {
                    resultsHost.addView(makeMutedText("✦ Searching Audius, Archive, Jamendo & Catalog for \"" + q + "\"..."));
                    new Thread(new Runnable() {
                        @Override public void run() {
                            final List<MusicTrack> res = sources.searchOnline(q, activeSearchFilter, "all");
                            final String corr = sources.getLastCorrectedQuery();
                            final String diag = sources.getLastDiagnostics();
                            MusicSources.rankByFuzzyRelevance(res, q, !corr.isEmpty() ? corr : q);
                            runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    if (sTok != loadToken.get()) return;
                                    resultsHost.removeAllViews();
                                    renderNormalSearchResults(resultsHost, res, q, corr, diag, sTok);
                                }
                            });
                        }
                    }).start();
                }
            }
        };

        // Debounced live search when typing >= 4 chars in Normal mode
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (pendingDebounce != null) debounceHandler.removeCallbacks(pendingDebounce);
                if (!"normal".equals(activeSearchMode)) return;
                final String val = s != null ? s.toString().trim() : "";
                if (val.length() >= 4 && !val.equalsIgnoreCase(lastSearchQuery)) {
                    pendingDebounce = new Runnable() {
                        @Override public void run() { doSearch.run(); }
                    };
                    debounceHandler.postDelayed(pendingDebounce, 800L);
                }
            }
        });

        btnGo.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { doSearch.run(); } });
        et.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) { doSearch.run(); return true; }
                return false;
            }
        });

        contentHost.addView(resultsHost);

        if (initialQuery != null && !initialQuery.trim().isEmpty()) {
            doSearch.run();
        } else if ("lyrics".equals(activeSearchMode)) {
            addSectionHeader("Try Searching by Lyrics", null, null);
            List<String> samples = new ArrayList<>();
            samples.add("Tum hi ho ab tum hi ho");
            samples.add("Kesariya tera ishq hai piya");
            samples.add("I wanna be your vacuum cleaner");
            samples.add("Heeriye heeriye aa");
            samples.add("Tari aankh no afini");
            samples.add("Excuses tell me why");
            addSingleColChips(samples, et, doSearch);
        } else {
            List<String> recent = recommender.getRecentSearches();
            if (!recent.isEmpty()) {
                addSectionHeader("Recent Searches", "Clear", new View.OnClickListener() {
                    @Override public void onClick(View v) { recommender.clearRecentSearches(); openScreen(SCR_SEARCH, false); }
                });
                addWrapChips(recent, et, doSearch);
            }
            addSectionHeader("Trending Searches", null, null);
            List<String> tr = new ArrayList<>();
            Collections.addAll(tr, YumeData.TRENDING_SEARCHES);
            addWrapChips(tr, et, doSearch);
        }
    }

    private void renderNormalSearchResults(LinearLayout host, List<MusicTrack> res, final String q, String corr, String diag, int token) {
        if (!corr.isEmpty()) {
            TextView cTv = makeMutedText("✦ Showing matches for \"" + corr + "\" (searched: \"" + q + "\")");
            cTv.setTextColor(0xFF4BE8FF); host.addView(cTv);
        }
        if (diag != null && !diag.isEmpty()) {
            TextView dTv = makeMutedText("Providers: " + diag);
            dTv.setTextSize(10f); host.addView(dTv);
        }

        // Quick action pills to jump to Lyrics Search or Music Videos for the same query
        LinearLayout quick = new LinearLayout(this); quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        Button bLyr = makeSmallBtn("✎ Search Lyrics", R.drawable.btn_secondary);
        bLyr.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { activeSearchMode = "lyrics"; lastSearchQuery = q; openScreen(SCR_SEARCH, false); } });
        Button bVid = makeSmallBtn("▶ Music Videos", R.drawable.btn_secondary);
        bVid.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { activeSearchMode = "videos"; lastSearchQuery = q; openScreen(SCR_SEARCH, false); } });
        Button bYtExt = makeSmallBtn("YouTube ↗", R.drawable.bg_chip);
        bYtExt.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openExternalUrl("https://www.youtube.com/results?search_query=" + Uri.encode(q + " official song")); } });
        quick.addView(bLyr); addStartMargin(bVid, 6); quick.addView(bVid); addStartMargin(bYtExt, 6); quick.addView(bYtExt);
        host.addView(quick);

        if (res.isEmpty()) {
            host.addView(makeMutedText("No matches found across active providers. Try \"Search Lyrics\" or \"Music Videos\" above!"));
            return;
        }

        List<MusicTrack> playable = new ArrayList<>();
        List<MusicTrack> metadataOnly = new ArrayList<>();
        for (MusicTrack t : res) {
            if (t.isPlayableAudio()) playable.add(t); else metadataOnly.add(t);
        }
        activePool.clear();
        activePool.addAll(playable);

        // 1. Best Match Card
        MusicTrack best = !playable.isEmpty() ? playable.get(0) : res.get(0);
        TextView bmH = makeCardHeading("★ BEST MATCH"); host.addView(bmH);
        addTrackRow(host, best, playable.isEmpty() ? res : playable, token, null, 0);

        // 2. Full Playable Songs
        if (playable.size() > 1) {
            TextView sH = makeCardHeading("♪ FULL PLAYABLE SONGS (" + playable.size() + ")"); host.addView(sH);
            int limit = Math.min(playable.size(), 25);
            for (int i = 1; i < limit; i++) addTrackRow(host, playable.get(i), playable, token, null, i);
        }

        // 3. Additional Catalog Matches (Metadata Only — clearly labeled!)
        if (!metadataOnly.isEmpty()) {
            TextView mH = makeCardHeading("◎ CATALOG MATCHES (METADATA ONLY)"); host.addView(mH);
            for (int i = 0; i < metadataOnly.size(); i++) addTrackRow(host, metadataOnly.get(i), metadataOnly, token, null, i);
        }
    }

    private void renderLyricsResults(LinearLayout host, LyricsService.LyricsSearchResult lr, final String q, int token) {
        if (!lr.diagnostics.isEmpty()) {
            TextView dTv = makeMutedText("Lyrics Engines: " + lr.diagnostics);
            dTv.setTextSize(10f); host.addView(dTv);
        }
        if (lr.matches.isEmpty()) {
            host.addView(makeMutedText("No lyric match found for \"" + q + "\". Try a shorter phrase (3–6 words) or search Music Videos!"));
            Button bYt = makeSmallBtn("▶ Search \"" + q + "\" on YouTube", R.drawable.btn_primary);
            bYt.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openExternalUrl("https://www.youtube.com/results?search_query=" + Uri.encode(q)); } });
            host.addView(bYt);
            return;
        }
        TextView hdr = makeCardHeading("✎ LYRICS MATCHES (" + lr.matches.size() + ")"); host.addView(hdr);
        List<MusicTrack> playableOnly = new ArrayList<>();
        for (MusicTrack t : lr.matches) if (t.isPlayableAudio()) playableOnly.add(t);
        if (!playableOnly.isEmpty()) { activePool.clear(); activePool.addAll(playableOnly); }

        for (int i = 0; i < lr.matches.size(); i++) {
            final MusicTrack t = lr.matches.get(i);
            LinearLayout card = makeGlassCard();
            TextView top = new TextView(this);
            top.setText((t.isPlayableAudio() ? "▶ " : "◎ ") + t.title + " — " + t.artist);
            top.setTextColor(0xFFFFFFFF); top.setTextSize(13.5f); top.setTypeface(null, Typeface.BOLD);
            card.addView(top);

            if (!t.lyricSnippet.isEmpty()) {
                TextView sn = new TextView(this);
                sn.setText("“" + t.lyricSnippet + "”");
                sn.setTextColor(0xFFFFB7DC); sn.setTextSize(11.5f);
                sn.setTypeface(null, Typeface.ITALIC);
                addBottomMargin(sn, 4);
                card.addView(sn);
            }

            TextView meta = new TextView(this);
            meta.setText(t.matchPercent + "% match • " + t.language + " • " + t.getBadgeText());
            meta.setTextColor(t.isPlayableAudio() ? 0xFF38F5A0 : 0xFFA855F7);
            meta.setTextSize(10.5f);
            addBottomMargin(meta, 6);
            card.addView(meta);

            LinearLayout btns = new LinearLayout(this); btns.setOrientation(LinearLayout.HORIZONTAL);
            if (t.isPlayableAudio()) {
                Button bPlay = makeSmallBtn("▶ Play Full HQ", R.drawable.btn_primary);
                bPlay.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { MusicPlaybackService.playTrack(MainActivity.this, t, lr.matches, "All"); } });
                btns.addView(bPlay);
            }
            Button bVid = makeSmallBtn("YouTube ↗", R.drawable.btn_secondary);
            bVid.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openExternalUrl(t.getYouTubeSearchUrl()); } });
            if (t.isPlayableAudio()) addStartMargin(bVid, 6);
            btns.addView(bVid);
            Button bSp = makeSmallBtn("Spotify ↗", R.drawable.bg_chip);
            bSp.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openExternalUrl(t.getSpotifySearchUrl()); } });
            addStartMargin(bSp, 6); btns.addView(bSp);
            card.addView(btns);
            host.addView(card);
        }
    }

    private void renderVideoResults(LinearLayout host, YouTubeService.VideoSearchResult vr, final String q, int token) {
        if (vr.missingApiKey || !vr.error.isEmpty()) {
            LinearLayout info = makeGlassCard();
            TextView tv = new TextView(this);
            tv.setText(vr.error); tv.setTextColor(0xFFE2E8F0); tv.setTextSize(12f); addBottomMargin(tv, 8);
            info.addView(tv);
            LinearLayout btns = new LinearLayout(this); btns.setOrientation(LinearLayout.HORIZONTAL);
            Button bKey = makeSmallBtn("⚙ Add YouTube API Key", R.drawable.btn_primary);
            bKey.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openSourcesDialog(); } });
            Button bOpen = makeSmallBtn("Open YouTube ↗", R.drawable.btn_secondary);
            bOpen.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openExternalUrl("https://www.youtube.com/results?search_query=" + Uri.encode(q)); } });
            btns.addView(bKey); addStartMargin(bOpen, 6); btns.addView(bOpen); info.addView(btns);
            host.addView(info);
            return;
        }
        if (vr.videos.isEmpty()) { host.addView(makeMutedText("No embeddable music videos found.")); return; }
        TextView hdr = makeCardHeading("▶ MUSIC VIDEOS & OFFICIAL AUDIO (" + vr.videos.size() + ")"); host.addView(hdr);
        for (int i = 0; i < vr.videos.size(); i++) {
            final MusicTrack v = vr.videos.get(i);
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card); row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 7));

            final ImageView th = new ImageView(this);
            th.setLayoutParams(new LinearLayout.LayoutParams(dp(88), dp(52)));
            th.setScaleType(ImageView.ScaleType.CENTER_CROP);
            th.setBackgroundColor(0xFF19152A);
            row.addView(th);

            LinearLayout inf = new LinearLayout(this); inf.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); ilp.setMarginStart(dp(9)); inf.setLayoutParams(ilp);
            TextView t1 = new TextView(this); t1.setText(v.title); t1.setTextColor(0xFFFFFFFF); t1.setTextSize(12f); t1.setTypeface(null, Typeface.BOLD); t1.setMaxLines(2);
            TextView t2 = new TextView(this); t2.setText(v.channelTitle + (v.isOfficial ? " • OFFICIAL" : "")); t2.setTextColor(v.isOfficial ? 0xFF4BE8FF : 0xFFA1A1AA); t2.setTextSize(10f); t2.setMaxLines(1);
            inf.addView(t1); inf.addView(t2); row.addView(inf);
            row.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View view) { openYouTubeEmbedDialog(v); } });
            host.addView(row);

            final int tokRef = token;
            if (!v.artworkUrl.isEmpty()) {
                new Thread(new Runnable() {
                    @Override public void run() {
                        if (tokRef != loadToken.get()) return;
                        byte[] bytes = sources.downloadBytes(v.artworkUrl, 8000);
                        if (bytes == null || bytes.length < 400) return;
                        final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                        if (bmp == null) return;
                        runOnUiThread(new Runnable() { @Override public void run() { if (tokRef == loadToken.get()) th.setImageBitmap(bmp); else bmp.recycle(); } });
                    }
                }).start();
            }
        }
    }

    private void openYouTubeEmbedDialog(final MusicTrack video) {
        android.webkit.WebView web = new android.webkit.WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        web.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(230)));
        web.loadUrl(YouTubeService.getOfficialEmbedUrl(video.videoId));
        final android.webkit.WebView webRef = web;
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(video.title)
                .setView(web)
                .setPositiveButton("Open in YouTube ↗", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openExternalUrl("https://www.youtube.com/watch?v=" + video.videoId); }
                })
                .setNegativeButton("Close", null)
                .create();
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { try { webRef.stopLoading(); webRef.destroy(); } catch (Exception ignored) {} }
        });
        dlg.show();
    }

    private void addSingleColChips(List<String> items, final EditText target, final Runnable trigger) {
        for (final String s : items) {
            TextView c = new TextView(this);
            c.setText("✎ \"" + s + "\"");
            c.setTextColor(0xFFFFFFFF); c.setTextSize(12f);
            c.setBackgroundResource(R.drawable.bg_card);
            c.setPadding(dp(12), dp(10), dp(12), dp(10));
            addBottomMargin(c, 6);
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { target.setText(s); trigger.run(); } });
            contentHost.addView(c);
        }
    }

    private void openExternalUrl(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { Toast.makeText(this, "Could not open link", Toast.LENGTH_SHORT).show(); }
    }

    private void addWrapChips(List<String> items, final EditText target, final Runnable trigger) {
        for (int i = 0; i < items.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
            for (int j = 0; j < 2 && (i + j) < items.size(); j++) {
                final String s = items.get(i + j);
                TextView c = new TextView(this);
                c.setText("⌕ " + s);
                c.setTextColor(0xFFFFFFFF); c.setTextSize(11.5f);
                c.setBackgroundResource(R.drawable.bg_card);
                c.setPadding(dp(12), dp(9), dp(12), dp(9));
                c.setMaxLines(1);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j > 0) lp.setMarginStart(dp(6));
                c.setLayoutParams(lp);
                c.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { target.setText(s); trigger.run(); }
                });
                row.addView(c);
            }
            contentHost.addView(row);
        }
    }

    // =========================================================================
    // 8. YOUR LIBRARY (LIKED, PLAYLISTS, MIXES, ARTISTS, RECENT, LOCAL)
    // =========================================================================
    private void renderLibrary() {
        final int token = loadToken.get();
        addTitleBlock("Your Library", "Personal playlists, liked tracks, followed artists & local files");

        HorizontalScrollView navScroll = new HorizontalScrollView(this);
        navScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final String[] tab : new String[][]{
                {"Liked", "♥ Liked"}, {"Playlists", "♫ Playlists"}, {"Mixes", "✦ Mood Mixes"},
                {"Artists", "★ Artists"}, {"Recent", "◷ Recent"}, {"Local", "↓ My Files"}
        }) {
            TextView c = makeChip(tab[1], activeLibTab.equals(tab[0]) ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { activeLibTab = tab[0]; openScreen(SCR_LIBRARY, false); }
            });
            navRow.addView(c);
        }
        for (final MusicRecommender.Playlist pl : recommender.getPlaylists()) {
            final String key = "pl:" + pl.id;
            TextView c = makeChip("♪ " + pl.name, activeLibTab.equals(key) ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { activeLibTab = key; openScreen(SCR_LIBRARY, false); } });
            navRow.addView(c);
        }
        navScroll.addView(navRow); addBottomMargin(navScroll, 10); contentHost.addView(navScroll);

        if ("Liked".equals(activeLibTab)) {
            List<MusicTrack> liked = recommender.getLikedTracks();
            contentHost.addView(makeMutedText("♥ Liked Songs (" + liked.size() + ")"));
            if (liked.isEmpty()) contentHost.addView(makeMutedText("Tap ♡ on any song to save it here."));
            else for (int i = 0; i < liked.size(); i++) addTrackRow(contentHost, liked.get(i), liked, token, null, i);
        } else if ("Recent".equals(activeLibTab)) {
            List<MusicTrack> recent = recommender.getRecentTracks();
            contentHost.addView(makeMutedText("Recently Played (" + recent.size() + ")"));
            for (int i = 0; i < recent.size(); i++) addTrackRow(contentHost, recent.get(i), recent, token, null, i);
        } else if ("Playlists".equals(activeLibTab)) {
            Button bNew = makeSmallBtn("+ Create New Playlist", R.drawable.btn_primary);
            addBottomMargin(bNew, 10);
            bNew.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showCreatePlaylistDialog(); } });
            contentHost.addView(bNew);
            List<MusicRecommender.Playlist> pls = recommender.getPlaylists();
            if (pls.isEmpty()) contentHost.addView(makeMutedText("No playlists yet — create your first anime playlist!"));
            for (final MusicRecommender.Playlist pl : pls) {
                LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundResource(R.drawable.bg_card); row.setPadding(dp(10), dp(10), dp(10), dp(10));
                row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 7));
                AnimeArtView art = new AnimeArtView(this); art.configure(0xFFA855F7, 0xFFEC4899, pl.name.hashCode(), 10f, "♫");
                art.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
                LinearLayout info = new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); ilp.setMarginStart(dp(10)); info.setLayoutParams(ilp);
                TextView n = new TextView(this); n.setText(pl.name); n.setTextColor(0xFFFFFFFF); n.setTextSize(13.5f); n.setTypeface(null, Typeface.BOLD);
                TextView s = new TextView(this); s.setText(pl.tracks.size() + " tracks" + (pl.description.isEmpty() ? "" : " • " + pl.description)); s.setTextColor(0xFFA1A1AA); s.setTextSize(10.5f);
                info.addView(n); info.addView(s);
                row.addView(art); row.addView(info);
                row.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { activeLibTab = "pl:" + pl.id; openScreen(SCR_LIBRARY, false); } });
                contentHost.addView(row);
            }
        } else if ("Mixes".equals(activeLibTab)) {
            Button bBuild = makeSmallBtn("✦ Open My Mood Mix Builder", R.drawable.btn_primary);
            addBottomMargin(bBuild, 10);
            bBuild.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openScreen(SCR_MOOD_MIX, true); } });
            contentHost.addView(bBuild);
            for (final MusicRecommender.MoodMix mm : recommender.getMoodMixes()) {
                TextView c = makeChip("✦ " + mm.name + "  (" + mm.moodIds.size() + " moods)", R.drawable.bg_card);
                addBottomMargin(c, 6);
                c.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { mixSelectedMoodIds.clear(); mixSelectedMoodIds.addAll(mm.moodIds); openScreen(SCR_MOOD_MIX, true); }
                });
                contentHost.addView(c);
            }
        } else if ("Artists".equals(activeLibTab)) {
            List<String> artists = recommender.getFollowedArtists();
            if (artists.isEmpty()) contentHost.addView(makeMutedText("No followed artists yet. Tap + Follow in the player!"));
            for (final String a : artists) {
                LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundResource(R.drawable.bg_card); row.setPadding(dp(12), dp(10), dp(10), dp(10));
                row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
                TextView tv = new TextView(this); tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                tv.setText("★ " + a); tv.setTextColor(0xFFFFFFFF); tv.setTextSize(13.5f); tv.setTypeface(null, Typeface.BOLD);
                Button bSearch = makeSmallBtn("Songs →", R.drawable.bg_chip);
                bSearch.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { lastSearchQuery = a; openScreen(SCR_SEARCH, true); } });
                row.addView(tv); row.addView(bSearch); contentHost.addView(row);
            }
        } else if ("Local".equals(activeLibTab)) {
            contentHost.addView(makeMutedText("Scanning phone music (call recordings & voice memos strictly excluded)..."));
            new Thread(new Runnable() {
                @Override public void run() {
                    final List<MusicTrack> local = sources.loadLocalAudio(MainActivity.this);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (token != loadToken.get()) return;
                            contentHost.removeViewAt(contentHost.getChildCount() - 1);
                            contentHost.addView(makeMutedText(local.isEmpty() ? "No local MP3/M4A files found (check Audio permission)." : local.size() + " local tracks • call recordings blocked"));
                            for (int i = 0; i < local.size(); i++) addTrackRow(contentHost, local.get(i), local, token, null, Math.min(i, 10));
                        }
                    });
                }
            }).start();
        } else if (activeLibTab.startsWith("pl:")) {
            final String pid = activeLibTab.substring(3);
            MusicRecommender.Playlist found = null;
            for (MusicRecommender.Playlist p : recommender.getPlaylists()) if (p.id.equals(pid)) { found = p; break; }
            if (found == null) { activeLibTab = "Playlists"; openScreen(SCR_LIBRARY, false); return; }
            final MusicRecommender.Playlist plRef = found;
            addTitleBlock("♫ " + plRef.name, plRef.tracks.size() + " tracks" + (plRef.description.isEmpty() ? "" : " • " + plRef.description));
            LinearLayout acts = new LinearLayout(this); acts.setOrientation(LinearLayout.HORIZONTAL);
            acts.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));
            Button bPlay = makeSmallBtn("▶ Play", R.drawable.btn_primary);
            bPlay.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (!plRef.tracks.isEmpty()) MusicPlaybackService.playTrack(MainActivity.this, plRef.tracks.get(0), plRef.tracks, "All"); } });
            Button bEdit = makeSmallBtn("Edit", R.drawable.btn_secondary);
            bEdit.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showEditPlaylistDialog(plRef); } });
            Button bShare = makeSmallBtn("Share", R.drawable.btn_secondary);
            bShare.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { sharePlaylist(plRef); } });
            Button bDel = makeSmallBtn("Delete", R.drawable.bg_chip);
            bDel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { recommender.deletePlaylist(pid); activeLibTab = "Playlists"; openScreen(SCR_LIBRARY, false); } });
            acts.addView(bPlay); addStartMargin(bEdit, 5); acts.addView(bEdit); addStartMargin(bShare, 5); acts.addView(bShare); addStartMargin(bDel, 5); acts.addView(bDel);
            contentHost.addView(acts);
            for (int i = 0; i < plRef.tracks.size(); i++) addTrackRow(contentHost, plRef.tracks.get(i), plRef.tracks, token, pid, i);
        }
    }

    // =========================================================================
    // 9. QUEUE SCREEN
    // =========================================================================
    private void renderQueue() {
        addTitleBlock("Up Next Queue", "Smart Radio auto-picks your next vibe when queue ends");
        List<MusicTrack> q;
        synchronized (MusicPlaybackService.upNextQueue) { q = new ArrayList<>(MusicPlaybackService.upNextQueue); }
        Button bClear = makeSmallBtn("Clear Queue (" + q.size() + ")", R.drawable.btn_secondary);
        addBottomMargin(bClear, 10);
        bClear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { synchronized (MusicPlaybackService.upNextQueue) { MusicPlaybackService.upNextQueue.clear(); } openScreen(SCR_QUEUE, false); }
        });
        contentHost.addView(bClear);
        if (q.isEmpty()) contentHost.addView(makeMutedText("Queue is empty — tap ⋮ on any song to Add to Queue!"));
        for (int i = 0; i < q.size(); i++) {
            final int idx = i;
            final MusicTrack t = q.get(i);
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card); row.setPadding(dp(12), dp(9), dp(8), dp(9));
            row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
            TextView tv = new TextView(this); tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tv.setText((i + 1) + ". " + t.title + "\n" + t.artist + " • " + t.getBadgeText());
            tv.setTextColor(0xFFFFFFFF); tv.setTextSize(12f); tv.setMaxLines(2);
            Button rm = makeSmallBtn("✕", R.drawable.bg_chip);
            rm.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { synchronized (MusicPlaybackService.upNextQueue) { if (idx < MusicPlaybackService.upNextQueue.size()) MusicPlaybackService.upNextQueue.remove(idx); } openScreen(SCR_QUEUE, false); }
            });
            row.addView(tv); row.addView(rm);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { synchronized (MusicPlaybackService.upNextQueue) { if (idx < MusicPlaybackService.upNextQueue.size()) MusicPlaybackService.upNextQueue.remove(idx); } MusicPlaybackService.playTrack(MainActivity.this, t, activePool, "All"); openScreen(SCR_QUEUE, false); }
            });
            contentHost.addView(row);
        }
    }

    // =========================================================================
    // 10. SETTINGS SCREEN
    // =========================================================================
    private void renderSettings() {
        addTitleBlock("Settings & Audio Studio", "YUME v" + AppUpdater.getCurrentVersionName(this) + " • Enter Your Music Universe");

        // Profile Card
        LinearLayout profCard = makeGlassCard();
        TextView pTitle = makeCardHeading("Profile (Stored Locally On-Device)");
        profCard.addView(pTitle);
        final EditText etName = new EditText(this);
        etName.setBackgroundResource(R.drawable.bg_input); etName.setHint("Your display name"); etName.setHintTextColor(0xFF9A8EC7);
        etName.setTextColor(0xFFFFFFFF); etName.setText(recommender.getUserName()); etName.setSingleLine(true); etName.setPadding(dp(12), dp(8), dp(12), dp(8));
        addBottomMargin(etName, 8); profCard.addView(etName);
        LinearLayout pRow = new LinearLayout(this); pRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final String em : new String[]{"🎧", "🌸", "⚡", "🌙", "🦊", "🎸"}) {
            TextView c = makeChip(em, em.equals(recommender.getAvatarEmoji()) ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { recommender.setAvatarEmoji(em); updateProfileBadge(); openScreen(SCR_SETTINGS, false); } });
            pRow.addView(c);
        }
        addBottomMargin(pRow, 8); profCard.addView(pRow);
        Button bSaveProf = makeSmallBtn("Save Name", R.drawable.btn_primary);
        bSaveProf.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { recommender.setUserName(etName.getText().toString()); updateProfileBadge(); Toast.makeText(MainActivity.this, "Profile updated!", Toast.LENGTH_SHORT).show(); } });
        profCard.addView(bSaveProf);
        contentHost.addView(profCard);

        // Anime Atmosphere Mode Card
        LinearLayout modeCard = makeGlassCard();
        modeCard.addView(makeCardHeading("Anime Atmosphere Mode"));
        for (int i = 0; i < YumeData.MODE_NAMES.length; i++) {
            final int idx = i;
            Button mb = makeSmallBtn(YumeData.MODE_EMOJIS[i] + " " + YumeData.MODE_NAMES[i] + " — " + YumeData.MODE_DESCS[i],
                    recommender.getAtmosphereMode() == i ? R.drawable.btn_primary : R.drawable.btn_secondary);
            mb.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 5));
            mb.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { applyAtmosphereMode(idx); openScreen(SCR_SETTINGS, false); } });
            modeCard.addView(mb);
        }
        contentHost.addView(modeCard);

        // Audio FX & Playback Card
        LinearLayout fxCard = makeGlassCard();
        fxCard.addView(makeCardHeading("Audio Studio & Hardware FX"));
        Button bEq = makeSmallBtn("Open Equalizer, Bass Boost, Speed & Sleep Timer", R.drawable.btn_primary);
        bEq.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(40), 8));
        bEq.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showQuickFxDialog(); } });
        fxCard.addView(bEq);

        Switch swRadio = new Switch(this);
        swRadio.setText("Smart Radio Auto-Next (personalized)");
        swRadio.setTextColor(0xFFFFFFFF);
        swRadio.setChecked(recommender.isSmartRadioEnabled());
        swRadio.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean c) { recommender.setSmartRadioEnabled(c); } });
        fxCard.addView(swRadio);
        contentHost.addView(fxCard);

        // Music Sources, Languages, Privacy & Updates Card
        LinearLayout sysCard = makeGlassCard();
        sysCard.addView(makeCardHeading("Sources, Privacy & Updates"));
        Button bLangs = makeSmallBtn("🌐 Preferred Languages (" + recommender.getPreferredLanguages().size() + ")", R.drawable.btn_secondary);
        bLangs.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(38), 6));
        bLangs.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showPreferredLanguagesDialog(); } });
        Button bSrc = makeSmallBtn("♪ HQ Music Sources (Audius / Archive / Jamendo)", R.drawable.btn_secondary);
        bSrc.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(38), 6));
        bSrc.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openSourcesDialog(); } });
        Button bReset = makeSmallBtn("↺ Reset Recommendations & Clear History", R.drawable.btn_secondary);
        bReset.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(38), 6));
        bReset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                recommender.clearHistory(); recommender.clearRecentSearches(); recommender.resetRecommendations();
                Toast.makeText(MainActivity.this, "History & taste profile reset!", Toast.LENGTH_SHORT).show();
            }
        });
        Button bUpd = makeSmallBtn("↻ Check Online Update (v" + AppUpdater.getCurrentVersionName(this) + ")", R.drawable.btn_primary);
        bUpd.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, dp(42), 2));
        bUpd.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openUpdateDialog(); } });
        sysCard.addView(bLangs); sysCard.addView(bSrc); sysCard.addView(bReset); sysCard.addView(bUpd);
        contentHost.addView(sysCard);

        contentHost.addView(makeMutedText("Note: YUME uses real, legal, ad-free streams (Audius 320K HQ, Internet Archive Music, optional Jamendo) and local MP3/M4A files (call recordings strictly excluded). Profile & library are saved locally on your device."));
    }

    // =========================================================================
    // SHARED UI BUILDERS & HELPERS
    // =========================================================================
    private void addShelfRow(List<YumeData.ShelfCard> cards) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (final YumeData.ShelfCard sc : cards) {
            FrameLayout card = new FrameLayout(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(146), dp(146));
            lp.setMarginEnd(dp(9));
            card.setLayoutParams(lp);
            AnimeArtView art = new AnimeArtView(this);
            art.configure(sc.colorStart, sc.colorEnd, sc.artSeed, 16f, "");
            card.addView(art, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout ov = new LinearLayout(this); ov.setOrientation(LinearLayout.VERTICAL); ov.setGravity(Gravity.BOTTOM); ov.setPadding(dp(10), dp(8), dp(10), dp(10));
            GradientDrawable scrim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x10090812, 0xCC090812});
            scrim.setCornerRadius(dp(16)); ov.setBackground(scrim);
            TextView t = new TextView(this); t.setText(sc.title); t.setTextColor(0xFFFFFFFF); t.setTextSize(13f); t.setTypeface(null, Typeface.BOLD); t.setMaxLines(2);
            TextView s = new TextView(this); s.setText(sc.subtitle); s.setTextColor(0xFFE2E8F0); s.setTextSize(9.5f); s.setMaxLines(1);
            ov.addView(t); ov.addView(s);
            card.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    animatePress(v);
                    lastSearchQuery = sc.query;
                    activeSearchFilter = sc.language;
                    openScreen(SCR_SEARCH, true);
                }
            });
            row.addView(card);
        }
        hsv.addView(row);
        addBottomMargin(hsv, 12);
        contentHost.addView(hsv);
    }

    private void addTrackRow(LinearLayout host, final MusicTrack t, final List<MusicTrack> pool, final int token, final String owningPlaylistId, int animIdx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundResource(R.drawable.bg_card);
        row.setPadding(dp(8), dp(8), dp(6), dp(8));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));

        FrameLayout artBox = new FrameLayout(this);
        artBox.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        AnimeArtView fb = new AnimeArtView(this);
        fb.configure(0xFFA855F7, 0xFFEC4899, t.title.hashCode(), 10f, "♪");
        artBox.addView(fb, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        final ImageView art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artBox.addView(art, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(artBox);

        LinearLayout info = new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.setMarginStart(dp(9)); info.setLayoutParams(ilp);
        TextView title = new TextView(this); title.setText(t.title); title.setTextColor(0xFFFFFFFF); title.setTextSize(12.5f); title.setTypeface(null, Typeface.BOLD); title.setMaxLines(1);
        TextView sub = new TextView(this); sub.setText(t.artist + " • " + t.language + " • " + t.getBadgeText()); sub.setTextColor(0xFFA855F7); sub.setTextSize(10f); sub.setMaxLines(1);
        info.addView(title); info.addView(sub);
        row.addView(info);

        TextView more = new TextView(this);
        more.setText("⋮"); more.setTextColor(0xFFFFFFFF); more.setTextSize(17f); more.setGravity(Gravity.CENTER);
        more.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(36)));
        more.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showTrackMenu(t, owningPlaylistId); } });
        row.addView(more);

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                animatePress(v);
                if (t.isPlayableAudio()) {
                    MusicPlaybackService.playTrack(MainActivity.this, t, pool, "All");
                } else {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(t.title + " — " + t.artist)
                            .setMessage("Metadata match only (no full free audio stream on Audius/Archive/Jamendo yet).\nOpen officially on YouTube or Spotify:")
                            .setPositiveButton("YouTube ↗", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { openExternalUrl(t.getYouTubeSearchUrl()); } })
                            .setNeutralButton("Spotify ↗", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { openExternalUrl(t.getSpotifySearchUrl()); } })
                            .setNegativeButton("Close", null).show();
                }
            }
        });
        host.addView(row);

        row.setAlpha(0f); row.setTranslationY(18f);
        row.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(animIdx * 24L, 220L)).setDuration(210L).setInterpolator(new DecelerateInterpolator()).start();

        if (t.artworkUrl != null && !t.artworkUrl.isEmpty()) {
            new Thread(new Runnable() {
                @Override public void run() {
                    if (token != loadToken.get()) return;
                    byte[] bytes = sources.downloadBytes(t.artworkUrl, 8000);
                    if (bytes == null || bytes.length < 400) return;
                    final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp == null) return;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (token != loadToken.get()) { bmp.recycle(); return; }
                            art.setImageBitmap(bmp);
                        }
                    });
                }
            }).start();
        }
    }

    // =========================================================================
    // DIALOGS
    // =========================================================================
    private void showMoreMenuDialog() {
        String[] items = new String[]{
                "♪ Discover Charts", "♫ All Songs (Full Paginated)", "✦ Mood Universe (30 Moods)",
                "✦ My Mood Mix Builder", "🌐 Languages (28)", "☰ Up Next Queue",
                "↓ Local / Downloads", "✨ Anime Atmosphere Mode", "⚙ Settings & Audio FX"
        };
        new AlertDialog.Builder(this).setTitle("YUME Navigation").setItems(items, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) {
                if (w == 0) openScreen(SCR_DISCOVER, true);
                else if (w == 1) openScreen(SCR_ALL_SONGS, true);
                else if (w == 2) openScreen(SCR_MOODS, true);
                else if (w == 3) openScreen(SCR_MOOD_MIX, true);
                else if (w == 4) openScreen(SCR_LANGUAGES, true);
                else if (w == 5) openScreen(SCR_QUEUE, true);
                else if (w == 6) { activeLibTab = "Local"; openScreen(SCR_LIBRARY, true); }
                else if (w == 7) showAtmosphereDialog();
                else if (w == 8) openScreen(SCR_SETTINGS, true);
            }
        }).show();
    }

    private void showAtmosphereDialog() {
        String[] opts = new String[YumeData.MODE_NAMES.length];
        for (int i = 0; i < opts.length; i++) opts[i] = YumeData.MODE_EMOJIS[i] + " " + YumeData.MODE_NAMES[i] + " — " + YumeData.MODE_DESCS[i];
        new AlertDialog.Builder(this).setTitle("Choose Anime Atmosphere").setItems(opts, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) { applyAtmosphereMode(w); Toast.makeText(MainActivity.this, YumeData.MODE_NAMES[w] + " Mode active!", Toast.LENGTH_SHORT).show(); }
        }).show();
    }

    private void showPreferredLanguagesDialog() {
        YumeData.LanguageItem[] all = YumeData.getAllLanguages();
        final String[] names = new String[all.length];
        final boolean[] checked = new boolean[all.length];
        List<String> cur = recommender.getPreferredLanguages();
        for (int i = 0; i < all.length; i++) { names[i] = all[i].name + " (" + all[i].nativeName + ")"; checked[i] = cur.contains(all[i].name); }
        final List<String> updated = new ArrayList<>(cur);
        final YumeData.LanguageItem[] ref = all;
        new AlertDialog.Builder(this).setTitle("Preferred Languages")
                .setMultiChoiceItems(names, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(DialogInterface d, int w, boolean isChecked) {
                        String n = ref[w].name;
                        if (isChecked && !updated.contains(n)) updated.add(n);
                        else if (!isChecked) updated.remove(n);
                    }
                })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        recommender.setPreferredLanguages(updated);
                        if (SCR_LANGUAGES.equals(currentScreen) || SCR_HOME.equals(currentScreen) || SCR_SETTINGS.equals(currentScreen)) openScreen(currentScreen, false);
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void showQuickFxDialog() {
        LinearLayout lay = new LinearLayout(this); lay.setOrientation(LinearLayout.VERTICAL); lay.setPadding(dp(20), dp(14), dp(20), dp(8));
        TextView l1 = makeCardHeading("Equalizer Preset"); lay.addView(l1);
        final Spinner spEq = new Spinner(this); spEq.setAdapter(makeAdapter(MusicPlaybackService.EQ_PRESETS)); spEq.setSelection(Math.min(MusicPlaybackService.EQ_PRESETS.length - 1, recommender.getEqPresetIndex())); lay.addView(spEq);
        final TextView l2 = makeCardHeading("Bass Boost: " + (recommender.getBassBoostStrength() / 10) + "%"); lay.addView(l2);
        final SeekBar sbB = new SeekBar(this); sbB.setMax(1000); sbB.setProgress(recommender.getBassBoostStrength());
        sbB.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { l2.setText("Bass Boost: " + (p / 10) + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        lay.addView(sbB);
        TextView l3 = makeCardHeading("Playback Speed"); lay.addView(l3);
        final float[] speeds = new float[]{0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        final Spinner spSpd = new Spinner(this); spSpd.setAdapter(makeAdapter(new String[]{"0.75×", "1.0× (Normal)", "1.25×", "1.5×", "2.0×"}));
        float cs = recommender.getPlaybackSpeed(); spSpd.setSelection(cs < 0.9f ? 0 : cs < 1.15f ? 1 : cs < 1.4f ? 2 : cs < 1.75f ? 3 : 4); lay.addView(spSpd);
        new AlertDialog.Builder(this).setTitle("YUME Audio Studio FX").setView(lay)
                .setPositiveButton("Apply", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        recommender.setEqPresetIndex(spEq.getSelectedItemPosition());
                        recommender.setBassBoostStrength(sbB.getProgress());
                        recommender.setPlaybackSpeed(speeds[spSpd.getSelectedItemPosition()]);
                        MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_APPLY_FX);
                        Toast.makeText(MainActivity.this, "Audio FX applied!", Toast.LENGTH_SHORT).show();
                    }
                }).setNegativeButton("Sleep Timer", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { showSleepTimerDialog(); }
                }).show();
    }

    private void showSleepTimerDialog() {
        final String[] labels = new String[]{"Off", "5 minutes", "15 minutes", "30 minutes", "45 minutes", "60 minutes"};
        final int[] mins = new int[]{0, 5, 15, 30, 45, 60};
        new AlertDialog.Builder(this).setTitle("Sleep Timer").setItems(labels, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) { MusicPlaybackService.setSleepTimerMinutes(mins[w]); syncFromService(); Toast.makeText(MainActivity.this, "Sleep timer: " + labels[w], Toast.LENGTH_SHORT).show(); }
        }).show();
    }

    private void showTrackMenu(final MusicTrack t, final String owningPlaylistId) {
        final boolean liked = recommender.isLiked(t);
        List<String> opts = new ArrayList<>();
        opts.add("Add to Up Next Queue");
        opts.add(liked ? "Remove from Liked" : "Like Song ♥");
        opts.add("Download to Music/YUME ↓");
        opts.add(owningPlaylistId != null ? "Remove from Playlist" : "Add to Playlist");
        opts.add("Follow / Search " + t.artist);
        opts.add("Open on Spotify ↗");
        new AlertDialog.Builder(this).setTitle(t.title).setItems(opts.toArray(new String[0]), new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) {
                if (w == 0) { MusicPlaybackService.enqueue(t); Toast.makeText(MainActivity.this, "Added to Queue!", Toast.LENGTH_SHORT).show(); }
                else if (w == 1) { recommender.toggleLike(t); if (SCR_LIBRARY.equals(currentScreen)) openScreen(SCR_LIBRARY, false); syncFromService(); }
                else if (w == 2) downloadTrackAsync(t);
                else if (w == 3) { if (owningPlaylistId != null) { recommender.removeTrackFromPlaylist(owningPlaylistId, t.id); openScreen(SCR_LIBRARY, false); } else showAddToPlaylistDialog(t); }
                else if (w == 4) { lastSearchQuery = t.artist; activeSearchFilter = "All"; openScreen(SCR_SEARCH, true); }
                else if (w == 5) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.getSpotifySearchUrl()))); } catch (Exception ignored) {} }
            }
        }).show();
    }

    private void showCreatePlaylistDialog() {
        LinearLayout lay = new LinearLayout(this); lay.setOrientation(LinearLayout.VERTICAL); lay.setPadding(dp(18), dp(12), dp(18), dp(4));
        final EditText etName = new EditText(this); etName.setHint("Playlist name (e.g. Tokyo Midnight)");
        final EditText etDesc = new EditText(this); etDesc.setHint("Description (optional)");
        lay.addView(etName); lay.addView(etDesc);
        new AlertDialog.Builder(this).setTitle("Create Playlist").setView(lay)
                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String n = etName.getText().toString().trim();
                        if (!n.isEmpty()) {
                            MusicRecommender.Playlist pl = recommender.createPlaylist(n, etDesc.getText().toString());
                            activeLibTab = "pl:" + pl.id; openScreen(SCR_LIBRARY, true);
                        }
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void showEditPlaylistDialog(final MusicRecommender.Playlist pl) {
        LinearLayout lay = new LinearLayout(this); lay.setOrientation(LinearLayout.VERTICAL); lay.setPadding(dp(18), dp(12), dp(18), dp(4));
        final EditText etName = new EditText(this); etName.setText(pl.name);
        final EditText etDesc = new EditText(this); etDesc.setText(pl.description); etDesc.setHint("Description");
        lay.addView(etName); lay.addView(etDesc);
        new AlertDialog.Builder(this).setTitle("Edit Playlist").setView(lay)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { recommender.updatePlaylistMeta(pl.id, etName.getText().toString(), etDesc.getText().toString()); openScreen(SCR_LIBRARY, false); }
                }).setNegativeButton("Cancel", null).show();
    }

    private void sharePlaylist(MusicRecommender.Playlist pl) {
        StringBuilder sb = new StringBuilder("★ YUME Playlist: ").append(pl.name).append("\n");
        for (int i = 0; i < pl.tracks.size(); i++) sb.append(i + 1).append(". ").append(pl.tracks.get(i).title).append(" — ").append(pl.tracks.get(i).artist).append("\n");
        Intent send = new Intent(Intent.ACTION_SEND); send.setType("text/plain"); send.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try { startActivity(Intent.createChooser(send, "Share YUME Playlist")); } catch (Exception ignored) {}
    }

    private void showAddToPlaylistDialog(final MusicTrack t) {
        final List<MusicRecommender.Playlist> pls = recommender.getPlaylists();
        if (pls.isEmpty()) { showCreatePlaylistDialog(); return; }
        String[] names = new String[pls.size()];
        for (int i = 0; i < pls.size(); i++) names[i] = pls.get(i).name;
        new AlertDialog.Builder(this).setTitle("Add to Playlist").setItems(names, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) { recommender.addTrackToPlaylist(pls.get(w).id, t); Toast.makeText(MainActivity.this, "Added to " + pls.get(w).name, Toast.LENGTH_SHORT).show(); }
        }).show();
    }

    private void downloadTrackAsync(final MusicTrack t) {
        if (t == null || t.isLocal) return;
        Toast.makeText(this, "Downloading " + t.title + "...", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                final String saved = sources.saveTrackToPublicMusic(MainActivity.this, t);
                runOnUiThread(new Runnable() {
                    @Override public void run() { Toast.makeText(MainActivity.this, saved != null ? "Saved: " + saved : "Download failed", Toast.LENGTH_SHORT).show(); }
                });
            }
        }).start();
    }

    private void openSourcesDialog() {
        LinearLayout lay = new LinearLayout(this); lay.setOrientation(LinearLayout.VERTICAL); lay.setPadding(dp(18), dp(10), dp(18), dp(4));
        TextView msg = new TextView(this);
        msg.setText("Active: Audius (320K HQ) + Internet Archive Music + LRCLIB Lyrics + Catalog Metadata + Local My Files.\n\nOptional keys unlock even more songs & embedded videos:");
        msg.setTextSize(12f);
        addBottomMargin(msg, 8);
        lay.addView(msg);

        final EditText etJam = new EditText(this); etJam.setHint("Jamendo Client ID (600k+ full songs)"); etJam.setText(prefs.getJamendoClientId()); etJam.setSingleLine(true);
        lay.addView(etJam);
        final EditText etYt = new EditText(this); etYt.setHint("YouTube Data API v3 Key (music videos)"); etYt.setText(prefs.getYouTubeApiKey()); etYt.setSingleLine(true);
        lay.addView(etYt);

        new AlertDialog.Builder(this).setTitle("HQ Music & Video Sources")
                .setView(lay)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String jk = etJam.getText().toString().trim();
                        String yk = etYt.getText().toString().trim();
                        prefs.setJamendoClientId(jk);
                        sources.setJamendoClientId(jk);
                        prefs.setYouTubeApiKey(yk);
                        Toast.makeText(MainActivity.this, "Sources saved!", Toast.LENGTH_SHORT).show();
                    }
                }).setNegativeButton("Close", null).show();
    }

    private void checkForUpdateSilently() {
        final String url = prefs.getUpdateUrl();
        if (url == null || url.trim().isEmpty()) return;
        new Thread(new Runnable() {
            @Override public void run() {
                final AppUpdater.UpdateInfo info = AppUpdater.checkForUpdates(MainActivity.this, url);
                if (info != null && info.hasUpdate) {
                    runOnUiThread(new Runnable() { @Override public void run() { if (!isFinishing() && !isDestroyed()) showAutoUpdatePopup(info); } });
                }
            }
        }).start();
    }

    private void showAutoUpdatePopup(final AppUpdater.UpdateInfo info) {
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Update Available: v" + info.latestVersionName)
                .setMessage(info.message + (info.notes != null && !info.notes.isEmpty() ? "\n\n" + info.notes : "") + "\n\nInstalls directly without uninstalling!")
                .setPositiveButton("Update Now", null).setNegativeButton("Later", null).create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface di) {
                final Button btn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                btn.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        btn.setEnabled(false);
                        new Thread(new Runnable() {
                            @Override public void run() {
                                try {
                                    AppUpdater.downloadApk(MainActivity.this, info.downloadUrl, new AppUpdater.ProgressListener() {
                                        @Override public void onProgress(final int pct) { runOnUiThread(new Runnable() { @Override public void run() { btn.setText("Downloading " + pct + "%"); } }); }
                                    });
                                    runOnUiThread(new Runnable() { @Override public void run() { dialog.dismiss(); AppUpdater.installUpdateInPlace(MainActivity.this); } });
                                } catch (final Exception ex) {
                                    runOnUiThread(new Runnable() { @Override public void run() { btn.setEnabled(true); btn.setText("Update Now"); Toast.makeText(MainActivity.this, "Failed: " + ex.getMessage(), Toast.LENGTH_LONG).show(); } });
                                }
                            }
                        }).start();
                    }
                });
            }
        });
        dialog.show();
    }

    private void openUpdateDialog() {
        final EditText et = new EditText(this); et.setText(prefs.getUpdateUrl()); et.setSingleLine(true);
        final AlertDialog d = new AlertDialog.Builder(this).setTitle("Online Update (v" + AppUpdater.getCurrentVersionName(this) + ")").setView(et).setPositiveButton("Check Now", null).setNegativeButton("Close", null).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface di) {
                final Button pos = d.getButton(AlertDialog.BUTTON_POSITIVE);
                pos.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        final String url = et.getText().toString().trim(); prefs.setUpdateUrl(url); pos.setEnabled(false);
                        new Thread(new Runnable() {
                            @Override public void run() {
                                final AppUpdater.UpdateInfo info = AppUpdater.checkForUpdates(MainActivity.this, url);
                                runOnUiThread(new Runnable() {
                                    @Override public void run() {
                                        pos.setEnabled(true);
                                        if (info.hasUpdate) { d.dismiss(); showAutoUpdatePopup(info); }
                                        else Toast.makeText(MainActivity.this, info.message, Toast.LENGTH_SHORT).show();
                                    }
                                });
                            }
                        }).start();
                    }
                });
            }
        });
        d.show();
    }

    // ---- Micro UI helpers ----
    private void addTitleBlock(String title, String subtitle) {
        TextView t = new TextView(this); t.setText(title); t.setTextColor(0xFFFFFFFF); t.setTextSize(20f); t.setTypeface(null, Typeface.BOLD);
        TextView s = new TextView(this); s.setText(subtitle); s.setTextColor(0xFFA1A1AA); s.setTextSize(11.5f);
        addBottomMargin(s, 10);
        contentHost.addView(t); contentHost.addView(s);
    }

    private void addSectionHeader(String title, String action, View.OnClickListener onClick) {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
        r.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 7));
        TextView t = new TextView(this); t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        t.setText(title); t.setTextColor(0xFFFFFFFF); t.setTextSize(15f); t.setTypeface(null, Typeface.BOLD);
        r.addView(t);
        if (action != null && onClick != null) {
            TextView a = new TextView(this); a.setText(action); a.setTextColor(0xFFEC4899); a.setTextSize(11.5f); a.setTypeface(null, Typeface.BOLD);
            a.setOnClickListener(onClick); r.addView(a);
        }
        contentHost.addView(r);
    }

    private View makeQuickTile(String title, String sub, int color, View.OnClickListener onClick) {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(12), dp(12), dp(12), dp(12));
        c.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{withAlpha(color, 0x99), 0xCC19152A});
        gd.setCornerRadius(dp(14)); gd.setStroke(dp(1), withAlpha(color, 0xCC)); c.setBackground(gd);
        TextView t = new TextView(this); t.setText(title); t.setTextColor(0xFFFFFFFF); t.setTextSize(13f); t.setTypeface(null, Typeface.BOLD);
        TextView s = new TextView(this); s.setText(sub); s.setTextColor(0xFFE2E8F0); s.setTextSize(10f);
        c.addView(t); c.addView(s); c.setOnClickListener(onClick);
        return c;
    }

    private LinearLayout makeGlassCard() {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.bg_card); c.setPadding(dp(13), dp(12), dp(13), dp(12));
        c.setLayoutParams(withBottomMargin(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        return c;
    }

    private TextView makeCardHeading(String text) {
        TextView tv = new TextView(this); tv.setText(text); tv.setTextColor(0xFFEC4899); tv.setTextSize(12f); tv.setTypeface(null, Typeface.BOLD);
        addBottomMargin(tv, 6); return tv;
    }

    private TextView makeMutedText(String text) {
        TextView tv = new TextView(this); tv.setText(text); tv.setTextColor(0xFFA1A1AA); tv.setTextSize(11.5f);
        addBottomMargin(tv, 6); return tv;
    }

    private TextView makeChip(String text, int bgRes) {
        TextView c = new TextView(this);
        c.setText(text); c.setTextColor(0xFFFFFFFF); c.setTextSize(11f); c.setTypeface(null, Typeface.BOLD);
        c.setBackgroundResource(bgRes); c.setPadding(dp(12), dp(7), dp(12), dp(7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(6)); c.setLayoutParams(lp);
        return c;
    }

    private Button makeSmallBtn(String text, int bgRes) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextColor(0xFFFFFFFF); b.setTextSize(11.5f); b.setTypeface(null, Typeface.BOLD);
        b.setBackgroundResource(bgRes); b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setMinHeight(0); b.setMinimumHeight(dp(34)); b.setMinWidth(0); b.setMinimumWidth(0);
        return b;
    }

    private ArrayAdapter<String> makeAdapter(String[] items) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, R.layout.spinner_item, items);
        a.setDropDownViewResource(R.layout.spinner_item);
        return a;
    }

    private void animatePress(View v) {
        if (v == null) return;
        v.animate().cancel(); v.setScaleX(0.92f); v.setScaleY(0.92f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(180L).setInterpolator(new OvershootInterpolator(2.2f)).start();
    }

    private void addBottomMargin(View v, int mbDp) {
        LinearLayout.LayoutParams lp = v.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) v.getLayoutParams()
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(mbDp);
        v.setLayoutParams(lp);
    }

    private void addStartMargin(View v, int msDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(dp(msDp));
        v.setLayoutParams(lp);
    }

    private LinearLayout.LayoutParams withBottomMargin(int w, int h, int mbDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.bottomMargin = dp(mbDp);
        return lp;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private static int withAlpha(int color, int alpha) { return (alpha << 24) | (color & 0x00FFFFFF); }
    private static String formatTime(int sec) { if (sec < 0) sec = 0; return String.format(Locale.US, "%d:%02d", sec / 60, sec % 60); }

    private void hideKeyboard(View v) {
        try { InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); if (imm != null && v != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0); } catch (Exception ignored) {}
    }

    private void requestNeededPermissions() {
        List<String> req = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) req.add(Manifest.permission.READ_MEDIA_AUDIO);
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) req.add(Manifest.permission.POST_NOTIFICATIONS);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) req.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        if (!req.isEmpty()) requestPermissions(req.toArray(new String[0]), REQ_PERMS);
    }
}
