package com.wallpaperflow.app;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

// UI controller synced with MusicPlaybackService for true background & lock screen playback.
public class MusicUiController {
    private static final int REQ_AUDIO = 302;

    private final Activity activity;
    private final PrefsManager prefs;
    private final MusicRecommender recommender;
    private final MusicSources sources = new MusicSources();
    private final AtomicInteger searchToken = new AtomicInteger(0);

    private boolean isSeeking = false;
    private boolean loadedOnce = false;
    private boolean receiverRegistered = false;

    private ImageView ivNowArt;
    private TextView tvNowTitle;
    private TextView tvNowArtist;
    private TextView tvElapsed;
    private TextView tvTotal;
    private TextView tvStatus;
    private ProgressBar progressBar;
    private SeekBar seekBar;
    private Button btnLikeNow;
    private Button btnRadio;
    private Button btnPlay;
    private Button btnRepeat;
    private EditText etSearch;
    private LinearLayout filterRow;
    private LinearLayout categoryRow;
    private LinearLayout trackList;

    private final List<Button> filterBtns = new ArrayList<>();
    private final List<Button> categoryBtns = new ArrayList<>();
    private final List<MusicTrack> currentPool = new ArrayList<>();
    private String activeFilter = "All";
    private String activeCategoryId = "all";
    private String lastArtTrackId = "";

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            syncFromService();
        }
    };

    public MusicUiController(Activity activity) {
        this.activity = activity;
        this.prefs = new PrefsManager(activity);
        this.recommender = new MusicRecommender(activity);
        this.sources.setJamendoClientId(this.prefs.getJamendoClientId());
        bindViews();
        buildFilters();
        buildCategories();
        setupListeners();
        updateRadioAndRepeatUi();
        syncFromService();
    }

    public void ensureLoaded() {
        registerReceiverSafe();
        syncFromService();
        if (!loadedOnce) {
            loadedOnce = true;
            requestAudioPermissionIfNeeded();
            loadLibrary(activeFilter, "");
        }
    }

    public void onResumeUi() {
        registerReceiverSafe();
        syncFromService();
    }

    public void onPauseUi() {
        unregisterReceiverSafe();
        // DO NOT stop MusicPlaybackService — music continues playing in background & lock screen!
    }

    public void onDestroy() {
        unregisterReceiverSafe();
    }

    private void registerReceiverSafe() {
        if (receiverRegistered) return;
        try {
            IntentFilter filter = new IntentFilter(MusicPlaybackService.ACTION_STATE_CHANGED);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                activity.registerReceiver(stateReceiver, filter);
            }
            receiverRegistered = true;
        } catch (Exception ignored) {}
    }

    private void unregisterReceiverSafe() {
        if (!receiverRegistered) return;
        try {
            activity.unregisterReceiver(stateReceiver);
        } catch (Exception ignored) {}
        receiverRegistered = false;
    }

    private void syncFromService() {
        MusicTrack cur = MusicPlaybackService.currentTrack;
        if (cur == null) {
            tvNowTitle.setText("Nothing playing yet");
            tvNowArtist.setText("Tap a song to start Smart Radio");
            btnPlay.setText("▶");
            return;
        }

        tvNowTitle.setText(cur.title);
        tvNowArtist.setText(cur.artist + " • " + cur.getBadgeText());
        btnPlay.setText(MusicPlaybackService.isPlaying ? "❚❚" : "▶");

        boolean liked = recommender.isLiked(cur);
        btnLikeNow.setText(liked ? "♥" : "♡");
        btnLikeNow.setBackgroundResource(liked ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);

        if (!isSeeking) {
            int pos = Math.max(0, MusicPlaybackService.currentPositionMs);
            int dur = Math.max(0, MusicPlaybackService.totalDurationMs);
            tvElapsed.setText(formatTime(pos / 1000));
            if (dur > 0) {
                tvTotal.setText(formatTime(dur / 1000));
                seekBar.setProgress((int) ((pos * 1000L) / dur));
            }
        }

        if (MusicPlaybackService.currentArt != null) {
            ivNowArt.setImageBitmap(MusicPlaybackService.currentArt);
            lastArtTrackId = cur.id;
        } else if (!cur.id.equals(lastArtTrackId)) {
            ivNowArt.setImageDrawable(null);
            lastArtTrackId = cur.id;
        }

        if (MusicPlaybackService.statusMessage != null && !MusicPlaybackService.statusMessage.isEmpty()
                && (MusicPlaybackService.isPlaying || MusicPlaybackService.isBuffering)) {
            tvStatus.setText(MusicPlaybackService.statusMessage);
        }
    }

    private void bindViews() {
        ivNowArt = activity.findViewById(R.id.ivNowArt);
        tvNowTitle = activity.findViewById(R.id.tvNowTitle);
        tvNowArtist = activity.findViewById(R.id.tvNowArtist);
        tvElapsed = activity.findViewById(R.id.tvMusicElapsed);
        tvTotal = activity.findViewById(R.id.tvMusicTotal);
        tvStatus = activity.findViewById(R.id.tvMusicStatus);
        progressBar = activity.findViewById(R.id.musicProgress);
        seekBar = activity.findViewById(R.id.sbMusic);
        btnLikeNow = activity.findViewById(R.id.btnMusicLikeNow);
        btnRadio = activity.findViewById(R.id.btnMusicRadio);
        btnPlay = activity.findViewById(R.id.btnMusicPlay);
        btnRepeat = activity.findViewById(R.id.btnMusicRepeat);
        etSearch = activity.findViewById(R.id.etMusicSearch);
        filterRow = activity.findViewById(R.id.musicFilterRow);
        categoryRow = activity.findViewById(R.id.musicCategoryRow);
        trackList = activity.findViewById(R.id.musicTrackList);

        final Button btnDlNow = activity.findViewById(R.id.btnMusicDownloadNow);
        if (btnDlNow != null) {
            btnDlNow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MusicTrack cur = MusicPlaybackService.currentTrack;
                    if (cur == null) {
                        Toast.makeText(activity, "Play or pick a song first", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    downloadTrackAsync(cur, btnDlNow);
                }
            });
        }

        View btnSrc = activity.findViewById(R.id.btnMusicSources);
        if (btnSrc != null) {
            btnSrc.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSourcesDialog();
                }
            });
        }
    }

    private void openSourcesDialog() {
        float d = activity.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) (18 * d), (int) (12 * d), (int) (18 * d), (int) (8 * d));

        TextView info = new TextView(activity);
        info.setText("Active full-length HQ music sites (zero API key):\n• Audius (320 kbps original MP3)\n• Internet Archive Music (netlabels & open MP3s)\n• Local My Files (MP3 / M4A / FLAC)\n\nOptional: Paste a free Jamendo Client ID (developer.jamendo.com) to unlock 600,000+ more original full-length songs:");
        info.setTextSize(12f);
        info.setTextColor(activity.getResources().getColor(R.color.text_secondary));
        box.addView(info);

        final EditText etKey = new EditText(activity);
        etKey.setHint("Jamendo Client ID (optional)");
        etKey.setText(prefs.getJamendoClientId());
        etKey.setSingleLine(true);
        etKey.setTextSize(13f);
        box.addView(etKey);

        new android.app.AlertDialog.Builder(activity)
                .setTitle("Original HQ Music Sources")
                .setView(box)
                .setPositiveButton("Save & Refresh", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String key = etKey.getText().toString().trim();
                        prefs.setJamendoClientId(key);
                        sources.setJamendoClientId(key);
                        loadLibrary(activeFilter, etSearch.getText().toString().trim());
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void buildFilters() {
        filterRow.removeAllViews();
        filterBtns.clear();
        String[] filters = new String[]{"All", "Hindi", "English", "Punjabi", "Gujarati", "Liked", "Local"};
        float d = activity.getResources().getDisplayMetrics().density;
        for (final String f : filters) {
            Button b = new Button(activity);
            b.setText(f.equals("Liked") ? "♥ Liked" : f.equals("Local") ? "My Files" : f);
            b.setTag(f);
            b.setAllCaps(false);
            b.setTextSize(12f);
            b.setTextColor(activity.getResources().getColor(R.color.text_primary));
            b.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (int) (34 * d));
            lp.setMarginEnd((int) (6 * d));
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeFilter = f;
                    highlightFilters();
                    if (f.equals("Local")) requestAudioPermissionIfNeeded();
                    loadLibrary(f, etSearch.getText().toString().trim());
                }
            });
            filterRow.addView(b);
            filterBtns.add(b);
        }
        highlightFilters();
    }

    private void highlightFilters() {
        for (Button b : filterBtns) {
            boolean active = activeFilter.equalsIgnoreCase((String) b.getTag());
            b.setBackgroundResource(active ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
        }
    }

    private void buildCategories() {
        if (categoryRow == null) return;
        categoryRow.removeAllViews();
        categoryBtns.clear();
        float d = activity.getResources().getDisplayMetrics().density;
        for (final MusicCategory cat : MusicCategory.getAll()) {
            Button b = new Button(activity);
            b.setText(cat.displayName);
            b.setTag(cat.id);
            b.setAllCaps(false);
            b.setTextSize(11.5f);
            b.setTextColor(activity.getResources().getColor(R.color.text_primary));
            b.setPadding((int) (13 * d), 0, (int) (13 * d), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (int) (32 * d));
            lp.setMarginEnd((int) (6 * d));
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeCategoryId = cat.id;
                    etSearch.setText("");
                    highlightCategories();
                    loadLibrary(activeFilter, "");
                }
            });
            categoryRow.addView(b);
            categoryBtns.add(b);
        }
        highlightCategories();
    }

    private void highlightCategories() {
        for (Button b : categoryBtns) {
            boolean active = activeCategoryId.equalsIgnoreCase((String) b.getTag());
            b.setBackgroundResource(active ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        }
    }

    private void updateRadioAndRepeatUi() {
        boolean radio = recommender.isSmartRadioEnabled();
        btnRadio.setBackgroundResource(radio ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
        btnRadio.setText(radio ? "Radio" : "Seq");

        int rpt = recommender.getRepeatMode();
        btnRepeat.setText(rpt == 2 ? "Rpt 1" : rpt == 1 ? "Rpt All" : "Rpt Off");
        btnRepeat.setBackgroundResource(rpt == 0 ? R.drawable.bg_chip : R.drawable.bg_chip_spotify);
    }

    private void setupListeners() {
        activity.findViewById(R.id.btnMusicSearch).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideKeyboard();
                loadLibrary(activeFilter, etSearch.getText().toString().trim());
            }
        });
        etSearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideKeyboard();
                    loadLibrary(activeFilter, etSearch.getText().toString().trim());
                    return true;
                }
                return false;
            }
        });

        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (MusicPlaybackService.currentTrack == null && !currentPool.isEmpty()) {
                    MusicPlaybackService.playTrack(activity, currentPool.get(0), currentPool, activeFilter);
                } else {
                    MusicPlaybackService.sendCommand(activity, MusicPlaybackService.ACTION_TOGGLE);
                }
            }
        });
        activity.findViewById(R.id.btnMusicNext).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicPlaybackService.sendCommand(activity, MusicPlaybackService.ACTION_NEXT);
            }
        });
        activity.findViewById(R.id.btnMusicPrev).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicPlaybackService.sendCommand(activity, MusicPlaybackService.ACTION_PREV);
            }
        });
        btnRadio.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean now = !recommender.isSmartRadioEnabled();
                recommender.setSmartRadioEnabled(now);
                updateRadioAndRepeatUi();
                Toast.makeText(activity, now ? "Smart Radio ON" : "Sequential mode", Toast.LENGTH_SHORT).show();
            }
        });
        btnRepeat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                recommender.setRepeatMode((recommender.getRepeatMode() + 1) % 3);
                updateRadioAndRepeatUi();
            }
        });
        btnLikeNow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicTrack cur = MusicPlaybackService.currentTrack;
                if (cur == null) return;
                boolean liked = recommender.toggleLike(cur);
                btnLikeNow.setText(liked ? "♥" : "♡");
                btnLikeNow.setBackgroundResource(liked ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
            }
        });
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && MusicPlaybackService.totalDurationMs > 0) {
                    int targetMs = (int) ((progress * (long) MusicPlaybackService.totalDurationMs) / 1000L);
                    tvElapsed.setText(formatTime(targetMs / 1000));
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar sb) { isSeeking = true; }
            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                isSeeking = false;
                if (MusicPlaybackService.totalDurationMs > 0) {
                    int targetMs = (int) ((sb.getProgress() * (long) MusicPlaybackService.totalDurationMs) / 1000L);
                    MusicPlaybackService.seekTo(activity, targetMs);
                }
            }
        });
    }

    private void loadLibrary(final String filter, final String query) {
        final int token = searchToken.incrementAndGet();
        final String catId = activeCategoryId;
        final MusicCategory cat = MusicCategory.findById(catId);
        trackList.removeAllViews();
        progressBar.setVisibility(View.VISIBLE);
        tvStatus.setText("Loading " + filter + " • " + cat.displayName + " songs...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                String corrected = "";
                List<MusicTrack> tracks = new ArrayList<>();
                if (filter.equalsIgnoreCase("Liked")) {
                    tracks.addAll(recommender.getLikedTracks());
                    if (!query.isEmpty()) MusicSources.rankByFuzzyRelevance(tracks, query, query);
                } else if (filter.equalsIgnoreCase("Local")) {
                    tracks.addAll(sources.loadLocalAudio(activity));
                    if (!query.isEmpty()) {
                        List<MusicTrack> filtered = new ArrayList<>();
                        for (MusicTrack t : tracks) {
                            if (MusicSources.computeRelevanceScore(t, query) >= 24.0) {
                                filtered.add(t);
                            }
                        }
                        MusicSources.rankByFuzzyRelevance(filtered, query, query);
                        tracks = filtered;
                    } else if (!cat.id.equals("all")) {
                        List<MusicTrack> moodMatches = new ArrayList<>();
                        for (MusicTrack t : tracks) {
                            if (t.mood != null && t.mood.equalsIgnoreCase(cat.displayName)) moodMatches.add(t);
                        }
                        if (!moodMatches.isEmpty()) tracks = moodMatches;
                    }
                } else {
                    List<MusicTrack> local = sources.loadLocalAudio(activity);
                    for (MusicTrack lt : local) {
                        boolean langOk = !query.isEmpty() || filter.equalsIgnoreCase("All") || lt.language.equalsIgnoreCase(filter);
                        boolean moodOk = !query.isEmpty() || cat.id.equals("all") || (lt.mood != null && lt.mood.equalsIgnoreCase(cat.displayName));
                        boolean qOk = query.isEmpty() || MusicSources.computeRelevanceScore(lt, query) >= 26.0;
                        if (langOk && moodOk && qOk) tracks.add(lt);
                    }
                    tracks.addAll(sources.searchOnline(query, filter, catId));
                    corrected = sources.getLastCorrectedQuery();
                    if (!query.isEmpty()) {
                        String target = (corrected != null && !corrected.isEmpty()) ? corrected : query;
                        MusicSources.rankByFuzzyRelevance(tracks, query, target);
                    } else {
                        tracks = recommender.rankTracks(tracks, MusicPlaybackService.currentTrack);
                    }
                }

                final String finalCorrected = corrected;
                final List<MusicTrack> finalTracks = tracks;
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (token != searchToken.get()) return;
                        progressBar.setVisibility(View.GONE);
                        currentPool.clear();
                        currentPool.addAll(finalTracks);

                        if (finalTracks.isEmpty()) {
                            tvStatus.setText(filter.equals("Local")
                                    ? "No MP3/M4A files found on phone (allow Audio permission if prompted)."
                                    : "No tracks found — try another keyword or category.");
                            return;
                        }
                        int count = Math.min(finalTracks.size(), 25);
                        if (!query.isEmpty() && finalCorrected != null && !finalCorrected.isEmpty()) {
                            tvStatus.setText("Showing " + count + " songs matching \"" + finalCorrected + "\" (from \"" + query + "\")");
                        } else if (!query.isEmpty()) {
                            tvStatus.setText("Showing " + count + " full songs for \"" + query + "\" • Best matches first");
                        } else {
                            tvStatus.setText("Showing " + count + " full songs (" + filter + " • " + cat.displayName + ") • Ad-free");
                        }
                        for (int i = 0; i < count; i++) {
                            addTrackRow(finalTracks.get(i), token);
                        }
                    }
                });
            }
        }).start();
    }

    private void addTrackRow(final MusicTrack t, final int token) {
        float d = activity.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundResource(R.drawable.bg_card);
        row.setPadding((int) (8 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = (int) (7 * d);
        row.setLayoutParams(rlp);

        final ImageView art = new ImageView(activity);
        art.setLayoutParams(new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d)));
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setBackgroundColor(0xFF090E1A);
        row.addView(art);

        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        ilp.setMarginStart((int) (10 * d));
        info.setLayoutParams(ilp);

        TextView title = new TextView(activity);
        title.setText(t.title);
        title.setTextColor(activity.getResources().getColor(R.color.text_primary));
        title.setTextSize(13f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setMaxLines(1);
        info.addView(title);

        TextView sub = new TextView(activity);
        sub.setText(t.artist + " • " + t.language + " • " + t.getBadgeText());
        sub.setTextColor(t.isPreview ? activity.getResources().getColor(R.color.text_secondary) : 0xFF1DB954);
        sub.setTextSize(10.5f);
        sub.setMaxLines(1);
        info.addView(sub);
        row.addView(info);

        final Button dlBtn = new Button(activity);
        dlBtn.setText(t.isLocal ? "✓" : "↓");
        dlBtn.setEnabled(!t.isLocal);
        dlBtn.setBackgroundResource(R.drawable.bg_chip);
        dlBtn.setTextColor(activity.getResources().getColor(R.color.accent));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams((int) (34 * d), (int) (34 * d));
        dlp.setMarginEnd((int) (4 * d));
        dlBtn.setLayoutParams(dlp);
        dlBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { downloadTrackAsync(t, dlBtn); }
        });
        row.addView(dlBtn);

        final Button likeBtn = new Button(activity);
        boolean liked = recommender.isLiked(t);
        likeBtn.setText(liked ? "♥" : "♡");
        likeBtn.setBackgroundResource(liked ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
        likeBtn.setTextColor(activity.getResources().getColor(R.color.text_primary));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams((int) (36 * d), (int) (34 * d));
        llp.setMarginEnd((int) (5 * d));
        likeBtn.setLayoutParams(llp);
        likeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean now = recommender.toggleLike(t);
                likeBtn.setText(now ? "♥" : "♡");
                likeBtn.setBackgroundResource(now ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
            }
        });
        row.addView(likeBtn);

        Button spBtn = new Button(activity);
        spBtn.setText("↗");
        spBtn.setBackgroundResource(R.drawable.bg_chip);
        spBtn.setTextColor(0xFF1DB954);
        spBtn.setLayoutParams(new LinearLayout.LayoutParams((int) (36 * d), (int) (34 * d)));
        spBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.getSpotifySearchUrl()))); } catch (Exception ignored) {}
            }
        });
        row.addView(spBtn);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicPlaybackService.playTrack(activity, t, currentPool, activeFilter);
            }
        });
        trackList.addView(row);

        if (t.artworkUrl != null && !t.artworkUrl.isEmpty()) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    if (token != searchToken.get()) return;
                    byte[] bytes = sources.downloadBytes(t.artworkUrl, 8000);
                    if (bytes == null || bytes.length < 400) return;
                    final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp == null) return;
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (token != searchToken.get()) { bmp.recycle(); return; }
                            art.setImageBitmap(bmp);
                        }
                    });
                }
            }).start();
        }
    }

    private void downloadTrackAsync(final MusicTrack t, final Button btn) {
        if (t == null || t.isLocal) return;
        btn.setEnabled(false);
        btn.setText("..");
        tvStatus.setText("Downloading \"" + t.title + "\"...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String saved = sources.saveTrackToPublicMusic(activity, t);
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (saved != null) {
                            btn.setText("✓");
                            btn.setBackgroundResource(R.drawable.bg_chip_spotify);
                            btn.setTextColor(0xFFFFFFFF);
                            tvStatus.setText("Saved: " + saved);
                            Toast.makeText(activity, "Downloaded to " + saved, Toast.LENGTH_SHORT).show();
                        } else {
                            btn.setEnabled(true);
                            btn.setText("↓");
                            tvStatus.setText("Download failed");
                            Toast.makeText(activity, "Could not download song", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void requestAudioPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (activity.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(new String[]{Manifest.permission.READ_MEDIA_AUDIO}, REQ_AUDIO);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (activity.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_AUDIO);
            }
        }
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if (imm != null && etSearch != null) imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
        } catch (Exception ignored) {}
    }

    private static String formatTime(int seconds) {
        if (seconds < 0) seconds = 0;
        return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60);
    }
}
