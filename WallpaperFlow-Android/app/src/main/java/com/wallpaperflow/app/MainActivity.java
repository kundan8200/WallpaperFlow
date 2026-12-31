package com.wallpaperflow.app;

import android.Manifest;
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
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

// Dedicated 2D Anime Real Music Player Activity (v3.0.0 — zero wallpaper code).
public class MainActivity extends Activity {
    private static final int REQ_PERMS = 301;

    private PrefsManager prefs;
    private MusicRecommender recommender;
    private MusicSources sources;
    private final AtomicInteger searchToken = new AtomicInteger(0);

    private boolean isSeeking = false;
    private boolean loadingUi = false;
    private boolean receiverRegistered = false;
    private int activeTab = 0;
    private String activeLang = "All";
    private String activeCatId = "all";
    private String activeLibView = "Liked";
    private String lastArtTrackId = "";

    private final List<MusicTrack> discoverPool = new ArrayList<>();
    private final List<Button> langBtns = new ArrayList<>();
    private final List<Button> catBtns = new ArrayList<>();

    // Header + tabs
    private TextView tvSleepPill;
    private Button btnTabDiscover, btnTabLibrary, btnTabQueue, btnTabSettings;
    private LinearLayout pageDiscover, pageLibrary, pageQueue, pageSettings;

    // Now Playing deck
    private ImageView ivNowArt;
    private MiniVisualizerView miniVisualizer;
    private TextView tvNowTitle, tvNowArtist, tvNowStatus, tvElapsed, tvTotal;
    private SeekBar sbMusic;
    private Button btnShuffle, btnPlayPause, btnRepeat, btnLikeNow;
    private android.animation.ObjectAnimator artPulseX, artPulseY;

    // Discover
    private EditText etSearch;
    private LinearLayout langRow, categoryRow, discoverList;
    private TextView tvDiscoverStatus;
    private ProgressBar discoverProgress;

    // Library
    private LinearLayout libNavRow, libList;
    private TextView tvLibStatus;

    // Queue
    private TextView tvQueueStatus;
    private LinearLayout queueList;

    // Settings
    private Spinner spEqPreset, spSpeed, spSleep;
    private SeekBar sbBass;
    private TextView tvBassLabel;
    private Switch swSmartRadio;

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

        bindViews();
        buildLanguageAndCategories();
        setupListeners();
        loadSettingsIntoUi();
        requestNeededPermissions();

        TextView tvSub = findViewById(R.id.tvSubtitle);
        tvSub.setText("✦ 2D Anime Music v" + AppUpdater.getCurrentVersionName(this) + " • Ad-Free");

        switchTab(0);
        loadDiscover("All", "");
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

    private void bindViews() {
        tvSleepPill = findViewById(R.id.tvSleepPill);
        btnTabDiscover = findViewById(R.id.btnTabDiscover);
        btnTabLibrary = findViewById(R.id.btnTabLibrary);
        btnTabQueue = findViewById(R.id.btnTabQueue);
        btnTabSettings = findViewById(R.id.btnTabSettings);
        pageDiscover = findViewById(R.id.pageDiscover);
        pageLibrary = findViewById(R.id.pageLibrary);
        pageQueue = findViewById(R.id.pageQueue);
        pageSettings = findViewById(R.id.pageSettings);

        ivNowArt = findViewById(R.id.ivNowArt);
        miniVisualizer = findViewById(R.id.miniVisualizer);
        tvNowTitle = findViewById(R.id.tvNowTitle);
        tvNowArtist = findViewById(R.id.tvNowArtist);
        tvNowStatus = findViewById(R.id.tvNowStatus);
        tvElapsed = findViewById(R.id.tvElapsed);
        tvTotal = findViewById(R.id.tvTotal);
        sbMusic = findViewById(R.id.sbMusic);
        btnShuffle = findViewById(R.id.btnShuffle);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnRepeat = findViewById(R.id.btnRepeat);
        btnLikeNow = findViewById(R.id.btnLikeNow);

        etSearch = findViewById(R.id.etSearch);
        langRow = findViewById(R.id.langRow);
        categoryRow = findViewById(R.id.categoryRow);
        discoverList = findViewById(R.id.discoverList);
        tvDiscoverStatus = findViewById(R.id.tvDiscoverStatus);
        discoverProgress = findViewById(R.id.discoverProgress);

        libNavRow = findViewById(R.id.libNavRow);
        libList = findViewById(R.id.libList);
        tvLibStatus = findViewById(R.id.tvLibStatus);

        tvQueueStatus = findViewById(R.id.tvQueueStatus);
        queueList = findViewById(R.id.queueList);

        spEqPreset = findViewById(R.id.spEqPreset);
        spSpeed = findViewById(R.id.spSpeed);
        spSleep = findViewById(R.id.spSleep);
        sbBass = findViewById(R.id.sbBass);
        tvBassLabel = findViewById(R.id.tvBassLabel);
        swSmartRadio = findViewById(R.id.swSmartRadio);

        spEqPreset.setAdapter(makeAdapter(MusicPlaybackService.EQ_PRESETS));
        spSpeed.setAdapter(makeAdapter(new String[]{"0.75×", "1.0× (Normal)", "1.25×", "1.5×", "2.0×"}));
        spSleep.setAdapter(makeAdapter(new String[]{"Off", "5 minutes", "15 minutes", "30 minutes", "45 minutes", "60 minutes"}));
    }

    private ArrayAdapter<String> makeAdapter(String[] items) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, R.layout.spinner_item, items);
        a.setDropDownViewResource(R.layout.spinner_item);
        return a;
    }

    private void buildLanguageAndCategories() {
        float d = getResources().getDisplayMetrics().density;
        langRow.removeAllViews();
        langBtns.clear();
        for (final String lang : new String[]{"All", "Hindi", "English", "Punjabi", "Gujarati"}) {
            Button b = makeChip(lang, lang, d, 34);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    activeLang = lang;
                    highlightLangs();
                    loadDiscover(activeLang, etSearch.getText().toString().trim());
                }
            });
            langRow.addView(b);
            langBtns.add(b);
        }
        highlightLangs();

        categoryRow.removeAllViews();
        catBtns.clear();
        for (final MusicCategory cat : MusicCategory.getAll()) {
            Button b = makeChip(cat.displayName, cat.id, d, 32);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    activeCatId = cat.id;
                    etSearch.setText("");
                    highlightCats();
                    loadDiscover(activeLang, "");
                }
            });
            categoryRow.addView(b);
            catBtns.add(b);
        }
        highlightCats();
    }

    private Button makeChip(String text, String tag, float d, int heightDp) {
        Button b = new Button(this);
        b.setText(text);
        b.setTag(tag);
        b.setAllCaps(false);
        b.setTextSize(11.5f);
        b.setTextColor(getResources().getColor(R.color.text_primary));
        b.setPadding((int) (13 * d), 0, (int) (13 * d), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (int) (heightDp * d));
        lp.setMarginEnd((int) (6 * d));
        b.setLayoutParams(lp);
        return b;
    }

    private void highlightLangs() {
        for (Button b : langBtns) b.setBackgroundResource(activeLang.equalsIgnoreCase((String) b.getTag()) ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
    }

    private void highlightCats() {
        for (Button b : catBtns) b.setBackgroundResource(activeCatId.equalsIgnoreCase((String) b.getTag()) ? R.drawable.bg_chip_active : R.drawable.bg_chip);
    }

    private void setupListeners() {
        btnTabDiscover.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { switchTab(0); } });
        btnTabLibrary.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { switchTab(1); } });
        btnTabQueue.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { switchTab(2); } });
        btnTabSettings.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { switchTab(3); } });

        findViewById(R.id.btnSearch).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideKeyboard(); loadDiscover(activeLang, etSearch.getText().toString().trim()); }
        });
        etSearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) { hideKeyboard(); loadDiscover(activeLang, etSearch.getText().toString().trim()); return true; }
                return false;
            }
        });

        btnPlayPause.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                animatePress(v);
                if (MusicPlaybackService.currentTrack == null && !discoverPool.isEmpty()) {
                    MusicPlaybackService.playTrack(MainActivity.this, discoverPool.get(0), discoverPool, activeLang);
                } else {
                    MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_TOGGLE);
                }
            }
        });
        findViewById(R.id.btnNext).setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { animatePress(v); MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_NEXT); } });
        findViewById(R.id.btnPrev).setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { animatePress(v); MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_PREV); } });
        btnShuffle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                recommender.setShuffleEnabled(!recommender.isShuffleEnabled());
                updateTransportToggles();
            }
        });
        btnRepeat.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                recommender.setRepeatMode((recommender.getRepeatMode() + 1) % 3);
                updateTransportToggles();
            }
        });
        btnLikeNow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                MusicTrack cur = MusicPlaybackService.currentTrack;
                if (cur == null) return;
                boolean liked = recommender.toggleLike(cur);
                btnLikeNow.setText(liked ? "♥ Liked" : "♡ Like");
                btnLikeNow.setBackgroundResource(liked ? R.drawable.bg_chip_active : R.drawable.bg_chip);
            }
        });
        findViewById(R.id.btnPlaylistNow).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (MusicPlaybackService.currentTrack != null) showAddToPlaylistDialog(MusicPlaybackService.currentTrack);
            }
        });
        final Button btnDlNow = findViewById(R.id.btnDownloadNow);
        btnDlNow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (MusicPlaybackService.currentTrack != null) downloadTrackAsync(MusicPlaybackService.currentTrack, btnDlNow);
            }
        });

        sbMusic.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && MusicPlaybackService.totalDurationMs > 0) {
                    tvElapsed.setText(formatTime((int) ((progress * (long) MusicPlaybackService.totalDurationMs) / 1000000L)));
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

        findViewById(R.id.btnNewPlaylist).setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showCreatePlaylistDialog(); } });
        findViewById(R.id.btnClearQueue).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                synchronized (MusicPlaybackService.upNextQueue) { MusicPlaybackService.upNextQueue.clear(); }
                renderQueue();
            }
        });

        spEqPreset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (loadingUi) return;
                recommender.setEqPresetIndex(pos);
                MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_APPLY_FX);
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        sbBass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int val, boolean fromUser) {
                tvBassLabel.setText("Bass Boost: " + (val / 10) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                recommender.setBassBoostStrength(sb.getProgress());
                MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_APPLY_FX);
            }
        });
        spSpeed.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (loadingUi) return;
                float[] speeds = new float[]{0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
                recommender.setPlaybackSpeed(speeds[Math.min(speeds.length - 1, pos)]);
                MusicPlaybackService.sendCommand(MainActivity.this, MusicPlaybackService.ACTION_APPLY_FX);
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        spSleep.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (loadingUi) return;
                int[] mins = new int[]{0, 5, 15, 30, 45, 60};
                MusicPlaybackService.setSleepTimerMinutes(mins[Math.min(mins.length - 1, pos)]);
                syncFromService();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        swSmartRadio.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                if (!loadingUi) recommender.setSmartRadioEnabled(checked);
            }
        });
        findViewById(R.id.btnMusicSources).setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openSourcesDialog(); } });
        findViewById(R.id.btnCheckUpdate).setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openUpdateDialog(); } });
    }

    private void loadSettingsIntoUi() {
        loadingUi = true;
        try {
            spEqPreset.setSelection(Math.min(MusicPlaybackService.EQ_PRESETS.length - 1, recommender.getEqPresetIndex()));
            sbBass.setProgress(recommender.getBassBoostStrength());
            tvBassLabel.setText("Bass Boost: " + (recommender.getBassBoostStrength() / 10) + "%");
            float spd = recommender.getPlaybackSpeed();
            spSpeed.setSelection(spd < 0.9f ? 0 : spd < 1.15f ? 1 : spd < 1.4f ? 2 : spd < 1.75f ? 3 : 4);
            swSmartRadio.setChecked(recommender.isSmartRadioEnabled());
            updateTransportToggles();
        } finally {
            loadingUi = false;
        }
    }

    private void updateTransportToggles() {
        btnShuffle.setBackgroundResource(recommender.isShuffleEnabled() ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        int rpt = recommender.getRepeatMode();
        btnRepeat.setText(rpt == 2 ? "Rpt 1" : rpt == 1 ? "Rpt All" : "Rpt Off");
        btnRepeat.setBackgroundResource(rpt == 0 ? R.drawable.bg_chip : R.drawable.bg_chip_spotify);
    }

    private void animatePress(View v) {
        if (v == null) return;
        v.animate().cancel();
        v.setScaleX(0.92f);
        v.setScaleY(0.92f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(180L).setInterpolator(new android.view.animation.OvershootInterpolator(2.2f)).start();
    }

    private void switchTab(int idx) {
        activeTab = idx;
        LinearLayout[] pages = new LinearLayout[]{pageDiscover, pageLibrary, pageQueue, pageSettings};
        for (int i = 0; i < pages.length; i++) {
            if (i == idx) {
                pages[i].setVisibility(View.VISIBLE);
                pages[i].setAlpha(0f);
                pages[i].setTranslationY(24f);
                pages[i].animate().alpha(1f).translationY(0f).setDuration(260L).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            } else {
                pages[i].setVisibility(View.GONE);
            }
        }
        Button[] tabs = new Button[]{btnTabDiscover, btnTabLibrary, btnTabQueue, btnTabSettings};
        for (int i = 0; i < tabs.length; i++) {
            if (i == idx) {
                tabs[i].setBackgroundResource(i == 0 ? R.drawable.bg_chip_spotify : R.drawable.bg_chip_active);
                animatePress(tabs[i]);
            } else {
                tabs[i].setBackgroundResource(R.drawable.bg_chip);
            }
        }
        if (idx == 1) { buildLibraryNav(); renderLibrary(); }
        if (idx == 2) renderQueue();
    }

    private void syncFromService() {
        long sleepEnd = MusicPlaybackService.sleepEndTimeMs;
        if (sleepEnd > System.currentTimeMillis()) {
            long sec = (sleepEnd - System.currentTimeMillis()) / 1000L;
            tvSleepPill.setText(String.format(Locale.US, "Sleep %d:%02d", sec / 60, sec % 60));
        } else {
            tvSleepPill.setText("320K HQ");
        }

        MusicTrack cur = MusicPlaybackService.currentTrack;
        if (cur == null) return;
        tvNowTitle.setText(cur.title);
        tvNowArtist.setText(cur.artist + " • " + cur.getBadgeText());
        tvNowStatus.setText(MusicPlaybackService.statusMessage);
        btnPlayPause.setText(MusicPlaybackService.isPlaying ? "❚❚" : "▶");
        if (miniVisualizer != null) miniVisualizer.setPlaying(MusicPlaybackService.isPlaying);
        updateArtPulseAnimation(MusicPlaybackService.isPlaying);
        boolean liked = recommender.isLiked(cur);
        btnLikeNow.setText(liked ? "♥ Liked" : "♡ Like");
        btnLikeNow.setBackgroundResource(liked ? R.drawable.bg_chip_active : R.drawable.bg_chip);

        if (!isSeeking) {
            int pos = Math.max(0, MusicPlaybackService.currentPositionMs);
            int dur = Math.max(0, MusicPlaybackService.totalDurationMs);
            tvElapsed.setText(formatTime(pos / 1000));
            if (dur > 0) {
                tvTotal.setText(formatTime(dur / 1000));
                sbMusic.setProgress((int) ((pos * 1000L) / dur));
            }
        }
        if (MusicPlaybackService.currentArt != null) {
            ivNowArt.setImageBitmap(MusicPlaybackService.currentArt);
            lastArtTrackId = cur.id;
        } else if (!cur.id.equals(lastArtTrackId)) {
            ivNowArt.setImageDrawable(null);
            lastArtTrackId = cur.id;
        }
    }

    private void loadDiscover(final String lang, final String query) {
        final int token = searchToken.incrementAndGet();
        final String catId = activeCatId;
        final MusicCategory cat = MusicCategory.findById(catId);
        discoverList.removeAllViews();
        discoverProgress.setVisibility(View.VISIBLE);
        tvDiscoverStatus.setText("Loading " + lang + " • " + cat.displayName + " songs...");

        new Thread(new Runnable() {
            @Override public void run() {
                List<MusicTrack> list = sources.searchOnline(query, lang, catId);
                final String corrected = sources.getLastCorrectedQuery();
                if (!query.isEmpty()) MusicSources.rankByFuzzyRelevance(list, query, !corrected.isEmpty() ? corrected : query);
                else list = recommender.rankTracks(list, MusicPlaybackService.currentTrack);
                final List<MusicTrack> finalRes = list;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (token != searchToken.get()) return;
                        discoverProgress.setVisibility(View.GONE);
                        discoverPool.clear();
                        discoverPool.addAll(finalRes);
                        if (finalRes.isEmpty()) { tvDiscoverStatus.setText("No songs found — try another search."); return; }
                        int count = Math.min(finalRes.size(), 25);
                        if (!query.isEmpty() && !corrected.isEmpty()) tvDiscoverStatus.setText("Showing " + count + " songs matching \"" + corrected + "\" (from \"" + query + "\")");
                        else tvDiscoverStatus.setText("Showing " + count + " full-length HQ songs (" + lang + " • " + cat.displayName + ")");
                        for (int i = 0; i < count; i++) addTrackRow(discoverList, finalRes.get(i), finalRes, token, null);
                    }
                });
            }
        }).start();
    }

    private void buildLibraryNav() {
        float d = getResources().getDisplayMetrics().density;
        libNavRow.removeAllViews();
        addLibChip("♥ Liked", "Liked", d);
        addLibChip("My Files", "Local", d);
        addLibChip("Recent", "Recent", d);
        for (MusicRecommender.Playlist pl : recommender.getPlaylists()) addLibChip("♫ " + pl.name, "pl:" + pl.id, d);
    }

    private void addLibChip(String label, final String key, float d) {
        Button b = makeChip(label, key, d, 32);
        b.setBackgroundResource(activeLibView.equals(key) ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { activeLibView = key; buildLibraryNav(); renderLibrary(); } });
        libNavRow.addView(b);
    }

    private void renderLibrary() {
        final int token = searchToken.incrementAndGet();
        libList.removeAllViews();
        if (activeLibView.equals("Liked")) {
            List<MusicTrack> tracks = recommender.getLikedTracks();
            tvLibStatus.setText("♥ Liked Songs (" + tracks.size() + ")");
            for (MusicTrack t : tracks) addTrackRow(libList, t, tracks, token, null);
        } else if (activeLibView.equals("Recent")) {
            List<MusicTrack> tracks = recommender.getRecentTracks();
            tvLibStatus.setText("Recently Played (" + tracks.size() + ")");
            for (MusicTrack t : tracks) addTrackRow(libList, t, tracks, token, null);
        } else if (activeLibView.equals("Local")) {
            tvLibStatus.setText("Scanning phone music (call recordings strictly skipped)...");
            new Thread(new Runnable() {
                @Override public void run() {
                    final List<MusicTrack> local = sources.loadLocalAudio(MainActivity.this);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (token != searchToken.get()) return;
                            tvLibStatus.setText(local.isEmpty() ? "No MP3/M4A files found (allow Audio permission)." : "My Files (" + local.size() + " songs • call recordings excluded)");
                            for (MusicTrack t : local) addTrackRow(libList, t, local, token, null);
                        }
                    });
                }
            }).start();
        } else if (activeLibView.startsWith("pl:")) {
            final String pid = activeLibView.substring(3);
            MusicRecommender.Playlist found = null;
            for (MusicRecommender.Playlist pl : recommender.getPlaylists()) if (pl.id.equals(pid)) { found = pl; break; }
            if (found == null) { activeLibView = "Liked"; renderLibrary(); return; }
            final MusicRecommender.Playlist plRef = found;
            tvLibStatus.setText("Playlist \"" + found.name + "\" (" + found.tracks.size() + " songs)");
            Button del = new Button(this);
            del.setText("Delete Playlist \"" + found.name + "\"");
            del.setAllCaps(false);
            del.setBackgroundResource(R.drawable.btn_secondary);
            del.setTextColor(getResources().getColor(R.color.sakura));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (int) (36 * getResources().getDisplayMetrics().density));
            lp.bottomMargin = (int) (8 * getResources().getDisplayMetrics().density);
            del.setLayoutParams(lp);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { recommender.deletePlaylist(pid); activeLibView = "Liked"; buildLibraryNav(); renderLibrary(); }
            });
            libList.addView(del);
            for (MusicTrack t : plRef.tracks) addTrackRow(libList, t, plRef.tracks, token, pid);
        }
    }

    private void renderQueue() {
        queueList.removeAllViews();
        List<MusicTrack> q;
        synchronized (MusicPlaybackService.upNextQueue) { q = new ArrayList<>(MusicPlaybackService.upNextQueue); }
        tvQueueStatus.setText("Up Next Queue (" + q.size() + ") • Smart Radio: " + (recommender.isSmartRadioEnabled() ? "ON" : "OFF"));
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < q.size(); i++) {
            final int idx = i;
            final MusicTrack t = q.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setBackgroundResource(R.drawable.bg_card);
            row.setPadding((int) (10 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = (int) (6 * d);
            row.setLayoutParams(rlp);

            TextView tv = new TextView(this);
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tv.setText((i + 1) + ". " + t.title + "\n" + t.artist + " • " + t.getBadgeText());
            tv.setTextColor(getResources().getColor(R.color.text_primary));
            tv.setTextSize(12f);
            tv.setMaxLines(2);
            row.addView(tv);

            Button rm = new Button(this);
            rm.setText("✕");
            rm.setBackgroundResource(R.drawable.bg_chip);
            rm.setTextColor(getResources().getColor(R.color.sakura));
            rm.setLayoutParams(new LinearLayout.LayoutParams((int) (36 * d), (int) (34 * d)));
            rm.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    synchronized (MusicPlaybackService.upNextQueue) {
                        if (idx < MusicPlaybackService.upNextQueue.size()) MusicPlaybackService.upNextQueue.remove(idx);
                    }
                    renderQueue();
                }
            });
            row.addView(rm);

            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    synchronized (MusicPlaybackService.upNextQueue) {
                        if (idx < MusicPlaybackService.upNextQueue.size()) MusicPlaybackService.upNextQueue.remove(idx);
                    }
                    MusicPlaybackService.playTrack(MainActivity.this, t, discoverPool, activeLang);
                    renderQueue();
                }
            });
            queueList.addView(row);
        }
    }

    private void addTrackRow(LinearLayout host, final MusicTrack t, final List<MusicTrack> pool, final int token, final String owningPlaylistId) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundResource(R.drawable.bg_card);
        row.setPadding((int) (8 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = (int) (7 * d);
        row.setLayoutParams(rlp);

        final ImageView art = new ImageView(this);
        art.setLayoutParams(new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d)));
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setBackgroundColor(0xFF090614);
        row.addView(art);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        ilp.setMarginStart((int) (8 * d));
        info.setLayoutParams(ilp);

        TextView title = new TextView(this);
        title.setText(t.title);
        title.setTextColor(getResources().getColor(R.color.text_primary));
        title.setTextSize(12.5f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setMaxLines(1);
        info.addView(title);

        TextView sub = new TextView(this);
        sub.setText(t.artist + " • " + t.getBadgeText());
        sub.setTextColor(getResources().getColor(R.color.accent));
        sub.setTextSize(10f);
        sub.setMaxLines(1);
        info.addView(sub);
        row.addView(info);

        Button more = new Button(this);
        more.setText("⋮");
        more.setBackgroundResource(R.drawable.bg_chip);
        more.setTextColor(getResources().getColor(R.color.text_primary));
        more.setLayoutParams(new LinearLayout.LayoutParams((int) (34 * d), (int) (34 * d)));
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTrackMenu(t, owningPlaylistId); }
        });
        row.addView(more);

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { MusicPlaybackService.playTrack(MainActivity.this, t, pool, activeLang); }
        });
        host.addView(row);
        int idxInHost = host.getChildCount() - 1;
        row.setAlpha(0f);
        row.setTranslationY(22f);
        row.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(idxInHost * 28L, 280L)).setDuration(240L).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();

        if (t.artworkUrl != null && !t.artworkUrl.isEmpty()) {
            new Thread(new Runnable() {
                @Override public void run() {
                    if (token != searchToken.get()) return;
                    byte[] bytes = sources.downloadBytes(t.artworkUrl, 8000);
                    if (bytes == null || bytes.length < 400) return;
                    final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp == null) return;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (token != searchToken.get()) { bmp.recycle(); return; }
                            art.setImageBitmap(bmp);
                        }
                    });
                }
            }).start();
        }
    }

    private void showTrackMenu(final MusicTrack t, final String owningPlaylistId) {
        final boolean liked = recommender.isLiked(t);
        String fourth = owningPlaylistId != null ? "Remove from Playlist" : "Add to Playlist";
        String[] opts = new String[]{
                "Add to Up Next Queue",
                liked ? "Remove from Liked" : "Like Song ♥",
                "Download to Music Folder ↓",
                fourth,
                "Open on Spotify ↗"
        };
        new AlertDialog.Builder(this).setTitle(t.title).setItems(opts, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface dialog, int which) {
                if (which == 0) { MusicPlaybackService.enqueue(t); Toast.makeText(MainActivity.this, "Added to Queue!", Toast.LENGTH_SHORT).show(); }
                else if (which == 1) { recommender.toggleLike(t); Toast.makeText(MainActivity.this, liked ? "Removed from Liked" : "Liked!", Toast.LENGTH_SHORT).show(); if (activeTab == 1) renderLibrary(); }
                else if (which == 2) { downloadTrackAsync(t, null); }
                else if (which == 3) {
                    if (owningPlaylistId != null) { recommender.removeTrackFromPlaylist(owningPlaylistId, t.id); renderLibrary(); }
                    else showAddToPlaylistDialog(t);
                } else if (which == 4) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.getSpotifySearchUrl()))); } catch (Exception ignored) {}
                }
            }
        }).show();
    }

    private void showCreatePlaylistDialog() {
        final EditText et = new EditText(this);
        et.setHint("Playlist name (e.g. Late Night Drive)");
        new AlertDialog.Builder(this).setTitle("Create New Playlist").setView(et)
                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String name = et.getText().toString().trim();
                        if (!name.isEmpty()) {
                            MusicRecommender.Playlist pl = recommender.createPlaylist(name);
                            activeLibView = "pl:" + pl.id;
                            switchTab(1);
                        }
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void showAddToPlaylistDialog(final MusicTrack t) {
        final List<MusicRecommender.Playlist> pls = recommender.getPlaylists();
        if (pls.isEmpty()) { showCreatePlaylistDialog(); return; }
        String[] names = new String[pls.size()];
        for (int i = 0; i < pls.size(); i++) names[i] = pls.get(i).name;
        new AlertDialog.Builder(this).setTitle("Add to Playlist").setItems(names, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                recommender.addTrackToPlaylist(pls.get(which).id, t);
                Toast.makeText(MainActivity.this, "Added to " + pls.get(which).name, Toast.LENGTH_SHORT).show();
            }
        }).show();
    }

    private void downloadTrackAsync(final MusicTrack t, final Button btn) {
        if (t == null || t.isLocal) return;
        if (btn != null) { btn.setEnabled(false); btn.setText(".."); }
        Toast.makeText(this, "Downloading " + t.title + "...", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                final String saved = sources.saveTrackToPublicMusic(MainActivity.this, t);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (btn != null) { btn.setEnabled(true); btn.setText(saved != null ? "✓ Saved" : "↓ Save"); }
                        Toast.makeText(MainActivity.this, saved != null ? "Saved: " + saved : "Download failed", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void openSourcesDialog() {
        final EditText et = new EditText(this);
        et.setHint("Jamendo Client ID (optional)");
        et.setText(prefs.getJamendoClientId());
        new AlertDialog.Builder(this)
                .setTitle("Original HQ Music Sources")
                .setMessage("Active: Audius (320K HQ) + Internet Archive Music + Local My Files.\nPaste free Jamendo Client ID (developer.jamendo.com) for 600k+ more:")
                .setView(et)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String k = et.getText().toString().trim();
                        prefs.setJamendoClientId(k);
                        sources.setJamendoClientId(k);
                        loadDiscover(activeLang, etSearch.getText().toString().trim());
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
                    runOnUiThread(new Runnable() {
                        @Override public void run() { if (!isFinishing() && !isDestroyed()) showAutoUpdatePopup(info); }
                    });
                }
            }
        }).start();
    }

    private void showAutoUpdatePopup(final AppUpdater.UpdateInfo info) {
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Update Available: v" + info.latestVersionName)
                .setMessage(info.message + (info.notes != null && !info.notes.isEmpty() ? "\n\n" + info.notes : "") + "\n\nInstalls directly without uninstalling!")
                .setPositiveButton("Update Now", null)
                .setNegativeButton("Later", null).create();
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
        final EditText et = new EditText(this);
        et.setText(prefs.getUpdateUrl());
        et.setSingleLine(true);
        final AlertDialog d = new AlertDialog.Builder(this).setTitle("Online Update (v" + AppUpdater.getCurrentVersionName(this) + ")").setView(et).setPositiveButton("Check Now", null).setNegativeButton("Close", null).create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface di) {
                final Button pos = d.getButton(AlertDialog.BUTTON_POSITIVE);
                pos.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        final String url = et.getText().toString().trim();
                        prefs.setUpdateUrl(url);
                        pos.setEnabled(false);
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

    private void hideKeyboard() {
        try { InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); if (imm != null && etSearch != null) imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0); } catch (Exception ignored) {}
    }

    private void updateArtPulseAnimation(boolean playing) {
        if (ivNowArt == null) return;
        if (playing) {
            if (artPulseX == null) {
                artPulseX = android.animation.ObjectAnimator.ofFloat(ivNowArt, "scaleX", 1f, 1.06f, 1f);
                artPulseX.setDuration(1400L);
                artPulseX.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                artPulseY = android.animation.ObjectAnimator.ofFloat(ivNowArt, "scaleY", 1f, 1.06f, 1f);
                artPulseY.setDuration(1400L);
                artPulseY.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            }
            if (!artPulseX.isStarted()) { artPulseX.start(); artPulseY.start(); }
        } else {
            if (artPulseX != null && artPulseX.isStarted()) { artPulseX.cancel(); artPulseY.cancel(); }
            ivNowArt.setScaleX(1f);
            ivNowArt.setScaleY(1f);
        }
    }

    private static String formatTime(int seconds) {
        if (seconds < 0) seconds = 0;
        return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60);
    }
}
