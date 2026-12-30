package com.wallpaperflow.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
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

public class MusicUiController {
    private static final int REQ_AUDIO = 302;

    private final Activity activity;
    private final MusicRecommender recommender;
    private final MusicSources sources = new MusicSources();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicInteger searchToken = new AtomicInteger(0);
    private final AtomicInteger playToken = new AtomicInteger(0);

    private MediaPlayer player;
    private boolean isPrepared = false;
    private boolean isSeeking = false;
    private boolean loadedOnce = false;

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
    private final List<MusicTrack> history = new ArrayList<>();
    private MusicTrack currentTrack;
    private String activeFilter = "All";
    private String activeCategoryId = "all";

    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            if (player != null && isPrepared && !isSeeking) {
                try {
                    if (player.isPlaying()) {
                        int pos = player.getCurrentPosition();
                        int dur = player.getDuration();
                        tvElapsed.setText(formatTime(pos / 1000));
                        if (dur > 0) {
                            tvTotal.setText(formatTime(dur / 1000));
                            seekBar.setProgress((int) ((pos * 1000L) / dur));
                        }
                    }
                } catch (Exception ignored) {}
            }
            handler.postDelayed(this, 500L);
        }
    };

    public MusicUiController(Activity activity) {
        this.activity = activity;
        this.recommender = new MusicRecommender(activity);
        bindViews();
        buildFilters();
        buildCategories();
        setupListeners();
        updateRadioAndRepeatUi();
    }

    public void ensureLoaded() {
        if (!loadedOnce) {
            loadedOnce = true;
            requestAudioPermissionIfNeeded();
            loadLibrary(activeFilter, "");
        }
        handler.removeCallbacks(progressTicker);
        handler.post(progressTicker);
    }

    public void onPauseUi() {
        handler.removeCallbacks(progressTicker);
    }

    public void onDestroy() {
        handler.removeCallbacks(progressTicker);
        releasePlayer();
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
        final Button btnDlNow = activity.findViewById(R.id.btnMusicDownloadNow);
        if (btnDlNow != null) {
            btnDlNow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (currentTrack == null) {
                        Toast.makeText(activity, "Play or pick a song first", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    downloadTrackAsync(currentTrack, btnDlNow);
                }
            });
        }
        btnRadio = activity.findViewById(R.id.btnMusicRadio);
        btnPlay = activity.findViewById(R.id.btnMusicPlay);
        btnRepeat = activity.findViewById(R.id.btnMusicRepeat);
        etSearch = activity.findViewById(R.id.etMusicSearch);
        filterRow = activity.findViewById(R.id.musicFilterRow);
        categoryRow = activity.findViewById(R.id.musicCategoryRow);
        trackList = activity.findViewById(R.id.musicTrackList);
    }

    private void buildFilters() {
        filterRow.removeAllViews();
        filterBtns.clear();
        String[] filters = new String[]{"All", "Hindi", "English", "Punjabi", "Liked", "Local"};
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
            public void onClick(View v) { togglePlayPause(); }
        });
        activity.findViewById(R.id.btnMusicNext).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { playNext(true); }
        });
        activity.findViewById(R.id.btnMusicPrev).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { playPrevious(); }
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
                if (currentTrack == null) return;
                boolean liked = recommender.toggleLike(currentTrack);
                btnLikeNow.setText(liked ? "♥" : "♡");
                btnLikeNow.setBackgroundResource(liked ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
            }
        });
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && player != null && isPrepared) {
                    int dur = player.getDuration();
                    if (dur > 0) tvElapsed.setText(formatTime((int) ((progress * (long) dur) / 1000000L)));
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar sb) { isSeeking = true; }
            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                isSeeking = false;
                if (player != null && isPrepared) {
                    int dur = player.getDuration();
                    if (dur > 0) player.seekTo((int) ((sb.getProgress() * (long) dur) / 1000L));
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
                        tracks = recommender.rankTracks(tracks, currentTrack);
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
            public void onClick(View v) {
                downloadTrackAsync(t, dlBtn);
            }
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
                try {
                    activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.getSpotifySearchUrl())));
                } catch (Exception ignored) {}
            }
        });
        row.addView(spBtn);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { playTrack(t, true); }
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

    private void playTrack(final MusicTrack t, boolean pushHistory) {
        if (t == null || t.streamUrl.isEmpty()) return;
        if (pushHistory && currentTrack != null && !currentTrack.id.equals(t.id)) {
            history.add(currentTrack);
            if (history.size() > 40) history.remove(0);
        }

        currentTrack = t;
        recommender.recordPlayStart(t);

        tvNowTitle.setText(t.title);
        tvNowArtist.setText(t.artist + " • " + t.getBadgeText());
        boolean liked = recommender.isLiked(t);
        btnLikeNow.setText(liked ? "♥" : "♡");
        btnLikeNow.setBackgroundResource(liked ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
        seekBar.setProgress(0);
        tvElapsed.setText("0:00");
        tvTotal.setText(t.durationSeconds > 0 ? formatTime(t.durationSeconds) : "--:--");
        ivNowArt.setImageDrawable(null);
        tvStatus.setText("Buffering: " + t.title + "...");

        if (t.artworkUrl != null && !t.artworkUrl.isEmpty()) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    byte[] bytes = sources.downloadBytes(t.artworkUrl, 8000);
                    if (bytes == null || bytes.length < 400) return;
                    final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp == null) return;
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (currentTrack != null && t.artworkUrl.equals(currentTrack.artworkUrl)) {
                                ivNowArt.setImageBitmap(bmp);
                            } else {
                                bmp.recycle();
                            }
                        }
                    });
                }
            }).start();
        }

        final int myPlayToken = playToken.incrementAndGet();
        releasePlayer();
        btnPlay.setText("▶");

        if (t.isLocal) {
            startLocalPlayback(t, t.streamUrl);
            return;
        }

        tvStatus.setText("Loading \"" + t.title + "\"...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final java.io.File cached = sources.downloadTrackToCache(activity, t);
                activity.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (myPlayToken != playToken.get()) return;
                        if (cached == null || !cached.exists()) {
                            tvStatus.setText("Could not load audio stream — try another track.");
                            return;
                        }
                        startLocalPlayback(t, cached.getAbsolutePath());
                    }
                });
            }
        }).start();
    }

    private void startLocalPlayback(final MusicTrack t, String localPath) {
        releasePlayer();
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            if (localPath.startsWith("content://")) {
                player.setDataSource(activity, Uri.parse(localPath));
            } else {
                player.setDataSource(localPath);
            }
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    isPrepared = true;
                    mp.start();
                    btnPlay.setText("❚❚");
                    int dur = mp.getDuration();
                    if (dur > 0) tvTotal.setText(formatTime(dur / 1000));
                    tvStatus.setText("Playing: " + t.title + " — " + t.artist);
                }
            });
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    if (currentTrack != null) recommender.recordPlayCompleted(currentTrack);
                    int rpt = recommender.getRepeatMode();
                    if (rpt == 2) {
                        mp.seekTo(0);
                        mp.start();
                    } else if (rpt == 0) {
                        btnPlay.setText("▶");
                    } else {
                        playNext(false);
                    }
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    btnPlay.setText("▶");
                    tvStatus.setText("Playback error (" + what + "/" + extra + ")");
                    return true;
                }
            });
            player.prepareAsync();
        } catch (Exception e) {
            tvStatus.setText("Playback error: " + e.getMessage());
        }
    }

    private void togglePlayPause() {
        if (currentTrack == null) {
            if (!currentPool.isEmpty()) playTrack(currentPool.get(0), false);
            return;
        }
        if (player != null && isPrepared) {
            if (player.isPlaying()) {
                player.pause();
                btnPlay.setText("▶");
            } else {
                player.start();
                btnPlay.setText("❚❚");
            }
        }
    }

    private void playNext(boolean userSkipped) {
        if (userSkipped && currentTrack != null && player != null && isPrepared) {
            try {
                int pos = player.getCurrentPosition();
                int dur = player.getDuration();
                if (dur > 10000 && pos < Math.min(25000, dur / 4)) {
                    recommender.recordEarlySkip(currentTrack);
                }
            } catch (Exception ignored) {}
        }
        if (currentPool.isEmpty()) return;

        MusicTrack next;
        if (recommender.isSmartRadioEnabled()) {
            next = recommender.pickNextTrack(currentPool, currentTrack, activeFilter);
        } else {
            int idx = -1;
            for (int i = 0; i < currentPool.size(); i++) {
                if (currentTrack != null && currentPool.get(i).id.equals(currentTrack.id)) {
                    idx = i;
                    break;
                }
            }
            next = currentPool.get((idx + 1) % currentPool.size());
        }
        if (next != null) playTrack(next, true);
    }

    private void playPrevious() {
        if (!history.isEmpty()) {
            MusicTrack prev = history.remove(history.size() - 1);
            playTrack(prev, false);
        } else if (player != null && isPrepared) {
            player.seekTo(0);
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

    private void releasePlayer() {
        isPrepared = false;
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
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
