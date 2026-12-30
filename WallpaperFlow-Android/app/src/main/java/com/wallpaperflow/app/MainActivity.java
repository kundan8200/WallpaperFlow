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
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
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
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    private PrefsManager prefs;
    private WallpaperEngine engine;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean fetching = false;
    private boolean loadingUi = false;

    private View statusDot;
    private TextView tvCountdown;
    private ImageView ivPreview;
    private TextView tvEmptyPreview;
    private ProgressBar progressBar;
    private TextView tvTitle;
    private TextView tvMeta;
    private TextView tvStatus;
    private TextView tvFooter;

    private Button btnNext;
    private Button btnPrev;
    private Button btnPause;
    private Button btnFavorite;
    private Button[] intervalBtns;
    private final int[] intervalPresets = new int[]{1, 5, 10, 15, 30, 60};
    private EditText etCustomMin;
    private Button btnTargetBoth;
    private Button btnTargetHome;
    private Button btnTargetLock;
    private Spinner spSource;
    private Spinner spCategory;
    private EditText etTopic;
    private Switch swAutoStart;
    private Switch swChangeOnBoot;
    private Switch swKeepAlive;
    private Switch swNotify;

    // Tabs & Gallery Search
    private Button btnTabDashboard;
    private Button btnTabSearch;
    private Button btnTabMusic;
    private LinearLayout layoutDashboard;
    private LinearLayout layoutSearch;
    private LinearLayout layoutMusic;
    private MusicUiController musicController;
    private EditText etGallerySearch;
    private LinearLayout galleryCategoriesRow;
    private LinearLayout galleryGrid;
    private TextView tvGalleryStatus;
    private ProgressBar galleryProgress;
    private Button btnLoadMore;
    private final List<Button> galleryCatButtons = new ArrayList<>();
    private final List<WallpaperCandidate> galleryItems = new ArrayList<>();
    private final AtomicInteger searchToken = new AtomicInteger(0);
    private String activeGalleryCategory = "all";
    private String activeGalleryQuery = "";
    private int galleryPage = 1;
    private boolean galleryLoadedOnce = false;
    private boolean galleryBusy = false;

    private final BroadcastReceiver updateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshPreview();
            tvStatus.setText(prefs.getLastStatus());
            updateCountdown();
        }
    };

    private final Runnable uiTicker = new Runnable() {
        @Override
        public void run() {
            updateCountdown();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new PrefsManager(this);
        engine = new WallpaperEngine(this);

        bindViews();
        buildGalleryCategories();
        setupListeners();
        loadPrefsIntoUi();
        refreshPreview();
        requestNotificationPermissionIfNeeded();

        int[] screen = engine.getScreenSize();
        tvFooter.setText("v" + AppUpdater.getCurrentVersionName(this) + " • " + screen[0] + "×" + screen[1] + " • Offline cache ready");

        // Ensure background scheduler & service are running
        if (!prefs.isPaused()) {
            if (prefs.getNextChangeMillis() <= System.currentTimeMillis()) {
                Scheduler.scheduleNext(this);
            }
            Scheduler.syncBackgroundService(this);
        }

        // Fetch first wallpaper automatically on initial install
        if (prefs.getCurrentItem() == null) {
            fetchNextAsync(true);
        }

        // Automatically check GitHub Releases for a newer version & show Update Available popup
        checkForUpdateSilently();
    }

    private void checkForUpdateSilently() {
        final String url = prefs.getUpdateUrl();
        if (url == null || url.trim().isEmpty()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final AppUpdater.UpdateInfo info = AppUpdater.checkForUpdates(MainActivity.this, url);
                if (info != null && info.hasUpdate) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && !isDestroyed()) {
                                showAutoUpdatePopup(info);
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private void showAutoUpdatePopup(final AppUpdater.UpdateInfo info) {
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Update Available: v" + info.latestVersionName)
                .setMessage(info.message
                        + (info.notes != null && !info.notes.isEmpty() ? "\n\n" + info.notes : "")
                        + "\n\nTap Update Now to install directly without uninstalling (all settings stay safe).")
                .setPositiveButton("Update Now", null)
                .setNegativeButton("Later", null)
                .create();

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface di) {
                final Button btn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                btn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        btn.setEnabled(false);
                        btn.setText("Downloading...");
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    AppUpdater.downloadApk(MainActivity.this, info.downloadUrl, new AppUpdater.ProgressListener() {
                                        @Override
                                        public void onProgress(final int pct) {
                                            runOnUiThread(new Runnable() {
                                                @Override
                                                public void run() {
                                                    btn.setText("Downloading " + pct + "%");
                                                }
                                            });
                                        }
                                    });
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            dialog.dismiss();
                                            AppUpdater.installUpdateInPlace(MainActivity.this);
                                        }
                                    });
                                } catch (final Exception ex) {
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            btn.setEnabled(true);
                                            btn.setText("Update Now");
                                            Toast.makeText(MainActivity.this, "Update failed: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                                        }
                                    });
                                }
                            }
                        }).start();
                    }
                });
            }
        });
        dialog.show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(Scheduler.ACTION_WALLPAPER_UPDATED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(updateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(updateReceiver, filter);
        }
        refreshPreview();
        updateCountdown();
        if (musicController != null) musicController.onResumeUi();
        handler.post(uiTicker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(uiTicker);
        if (musicController != null) musicController.onPauseUi();
        try {
            unregisterReceiver(updateReceiver);
        } catch (Exception ignored) {}
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (musicController != null) musicController.onDestroy();
        super.onDestroy();
    }

    private void bindViews() {
        statusDot = findViewById(R.id.statusDot);
        tvCountdown = findViewById(R.id.tvCountdown);
        ivPreview = findViewById(R.id.ivPreview);
        tvEmptyPreview = findViewById(R.id.tvEmptyPreview);
        progressBar = findViewById(R.id.progressBar);
        tvTitle = findViewById(R.id.tvTitle);
        tvMeta = findViewById(R.id.tvMeta);
        tvStatus = findViewById(R.id.tvStatus);
        tvFooter = findViewById(R.id.tvFooter);

        btnNext = findViewById(R.id.btnNext);
        btnPrev = findViewById(R.id.btnPrev);
        btnPause = findViewById(R.id.btnPause);
        btnFavorite = findViewById(R.id.btnFavorite);

        intervalBtns = new Button[]{
                findViewById(R.id.btnInt1),
                findViewById(R.id.btnInt5),
                findViewById(R.id.btnInt10),
                findViewById(R.id.btnInt15),
                findViewById(R.id.btnInt30),
                findViewById(R.id.btnInt60)
        };
        etCustomMin = findViewById(R.id.etCustomMin);

        btnTargetBoth = findViewById(R.id.btnTargetBoth);
        btnTargetHome = findViewById(R.id.btnTargetHome);
        btnTargetLock = findViewById(R.id.btnTargetLock);

        spSource = findViewById(R.id.spSource);
        String[] sources = new String[]{
                "Smart Mix (All Sites)",
                "Bing Daily (Portrait)",
                "Wallhaven (Search)",
                "Reddit (Mobile / AMOLED)",
                "Picsum Photos"
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, R.layout.spinner_item, sources);
        adapter.setDropDownViewResource(R.layout.spinner_item);
        spSource.setAdapter(adapter);

        spCategory = findViewById(R.id.spCategory);
        WallpaperCategory[] allCats = WallpaperCategory.getAll();
        String[] catNames = new String[allCats.length];
        for (int i = 0; i < allCats.length; i++) {
            catNames[i] = "Category: " + allCats[i].displayName;
        }
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(this, R.layout.spinner_item, catNames);
        catAdapter.setDropDownViewResource(R.layout.spinner_item);
        spCategory.setAdapter(catAdapter);

        etTopic = findViewById(R.id.etTopic);
        swAutoStart = findViewById(R.id.swAutoStart);
        swChangeOnBoot = findViewById(R.id.swChangeOnBoot);
        swKeepAlive = findViewById(R.id.swKeepAlive);
        swNotify = findViewById(R.id.swNotify);

        btnTabDashboard = findViewById(R.id.btnTabDashboard);
        btnTabSearch = findViewById(R.id.btnTabSearch);
        btnTabMusic = findViewById(R.id.btnTabMusic);
        layoutDashboard = findViewById(R.id.layoutDashboard);
        layoutSearch = findViewById(R.id.layoutSearch);
        layoutMusic = findViewById(R.id.layoutMusic);
        musicController = new MusicUiController(this);
        etGallerySearch = findViewById(R.id.etGallerySearch);
        galleryCategoriesRow = findViewById(R.id.galleryCategoriesRow);
        galleryGrid = findViewById(R.id.galleryGrid);
        tvGalleryStatus = findViewById(R.id.tvGalleryStatus);
        galleryProgress = findViewById(R.id.galleryProgress);
        btnLoadMore = findViewById(R.id.btnLoadMore);
    }

    private void buildGalleryCategories() {
        galleryCategoriesRow.removeAllViews();
        galleryCatButtons.clear();
        float density = getResources().getDisplayMetrics().density;
        for (final WallpaperCategory cat : WallpaperCategory.getAll()) {
            Button chip = new Button(this);
            chip.setText(cat.displayName);
            chip.setTag(cat.id);
            chip.setAllCaps(false);
            chip.setTextSize(12f);
            chip.setTextColor(getResources().getColor(R.color.text_primary));
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setPadding((int) (14 * density), 0, (int) (14 * density), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (int) (34 * density));
            lp.setMarginEnd((int) (6 * density));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeGalleryCategory = cat.id;
                    activeGalleryQuery = cat.query;
                    etGallerySearch.setText("");
                    highlightGalleryCategories();
                    performGallerySearch(false);
                }
            });
            galleryCategoriesRow.addView(chip);
            galleryCatButtons.add(chip);
        }
        highlightGalleryCategories();
    }

    private void highlightGalleryCategories() {
        for (Button b : galleryCatButtons) {
            String id = (String) b.getTag();
            boolean active = activeGalleryCategory != null && activeGalleryCategory.equalsIgnoreCase(id);
            b.setBackgroundResource(active ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        }
    }

    private void switchTab(int tabIndex) {
        layoutDashboard.setVisibility(tabIndex == 0 ? View.VISIBLE : View.GONE);
        layoutSearch.setVisibility(tabIndex == 1 ? View.VISIBLE : View.GONE);
        layoutMusic.setVisibility(tabIndex == 2 ? View.VISIBLE : View.GONE);
        btnTabDashboard.setBackgroundResource(tabIndex == 0 ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        btnTabSearch.setBackgroundResource(tabIndex == 1 ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        btnTabMusic.setBackgroundResource(tabIndex == 2 ? R.drawable.bg_chip_spotify : R.drawable.bg_chip);
        if (tabIndex == 1) {
            activeGalleryCategory = prefs.getCategoryId();
            highlightGalleryCategories();
            if (!galleryLoadedOnce) {
                galleryLoadedOnce = true;
                performGallerySearch(false);
            }
        } else if (tabIndex == 2 && musicController != null) {
            musicController.ensureLoaded();
        }
    }

    private void performGallerySearch(final boolean loadMore) {
        if (loadMore && galleryBusy) return;
        final int token = searchToken.incrementAndGet();
        if (loadMore) {
            galleryPage++;
        } else {
            galleryPage = 1;
            galleryItems.clear();
            galleryGrid.removeAllViews();
        }

        galleryBusy = true;
        btnLoadMore.setEnabled(false);
        galleryProgress.setVisibility(View.VISIBLE);

        final WallpaperCategory cat = WallpaperCategory.findById(activeGalleryCategory);
        final String queryToUse = (activeGalleryQuery != null && !activeGalleryQuery.trim().isEmpty())
                ? activeGalleryQuery.trim()
                : cat.query;
        final int pageToUse = galleryPage;
        final String catId = activeGalleryCategory;

        tvGalleryStatus.setText("Searching \"" + queryToUse + "\" (" + cat.displayName + ")...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<WallpaperCandidate> results = engine.searchWallpapers(queryToUse, catId, pageToUse);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (token != searchToken.get()) return;
                        galleryBusy = false;
                        btnLoadMore.setEnabled(true);
                        galleryProgress.setVisibility(View.GONE);

                        if (results == null || results.isEmpty()) {
                            tvGalleryStatus.setText("No wallpapers found — try another word or category.");
                            return;
                        }

                        int count = Math.min(results.size(), 16);
                        for (int i = 0; i < count; i++) {
                            galleryItems.add(results.get(i));
                        }
                        tvGalleryStatus.setText("Showing " + galleryItems.size() + " wallpapers — tap any image to apply!");
                        appendPairsToGrid(results.subList(0, count), token);
                    }
                });
            }
        }).start();
    }

    private void appendPairsToGrid(List<WallpaperCandidate> batch, final int token) {
        float density = getResources().getDisplayMetrics().density;
        int cardH = (int) (215 * density);
        int gap = (int) (8 * density);

        for (int i = 0; i < batch.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = gap;
            row.setLayoutParams(rowLp);

            WallpaperCandidate left = batch.get(i);
            row.addView(buildThumbCard(left, cardH, token, true, gap));

            if (i + 1 < batch.size()) {
                WallpaperCandidate right = batch.get(i + 1);
                row.addView(buildThumbCard(right, cardH, token, false, gap));
            } else {
                View spacer = new View(this);
                LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, cardH, 1f);
                spLp.setMarginStart(gap / 2);
                spacer.setLayoutParams(spLp);
                row.addView(spacer);
            }
            galleryGrid.addView(row);
        }
    }

    private View buildThumbCard(final WallpaperCandidate c, int heightPx, final int token, boolean isLeft, int gap) {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding((int) (4 * density), (int) (4 * density), (int) (4 * density), (int) (6 * density));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.setMarginEnd(gap / 2);
        else lp.setMarginStart(gap / 2);
        card.setLayoutParams(lp);

        final ImageView img = new ImageView(this);
        img.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx));
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundColor(0xFF090E1A);
        card.addView(img);

        TextView label = new TextView(this);
        String res = (c.width > 0 && c.height > 0) ? (c.width + "×" + c.height) : c.source;
        label.setText(c.source + " • " + res);
        label.setTextColor(getResources().getColor(R.color.text_secondary));
        label.setTextSize(10.5f);
        label.setMaxLines(1);
        label.setPadding((int) (4 * density), (int) (4 * density), (int) (4 * density), 0);
        card.addView(label);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showApplyDialog(c);
            }
        });

        final String thumbUrl = (c.thumbnailUrl != null && !c.thumbnailUrl.isEmpty()) ? c.thumbnailUrl : c.imageUrl;
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (token != searchToken.get()) return;
                final Bitmap bmp = engine.downloadThumbnail(thumbUrl);
                if (bmp == null) return;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (token != searchToken.get()) {
                            bmp.recycle();
                            return;
                        }
                        img.setImageBitmap(bmp);
                    }
                });
            }
        }).start();

        return card;
    }

    private void showApplyDialog(final WallpaperCandidate c) {
        String[] options = new String[]{"Set Both Screens", "Home Screen Only", "Lock Screen Only", "Download to Gallery", "Cancel"};
        new AlertDialog.Builder(this)
                .setTitle(c.title)
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 4) return;
                        if (which == 3) {
                            tvGalleryStatus.setText("Downloading wallpaper to Gallery...");
                            galleryProgress.setVisibility(View.VISIBLE);
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    final String saved = engine.saveCandidateToGallery(c);
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            galleryProgress.setVisibility(View.GONE);
                                            String msg = saved != null ? "Saved to " + saved : "Download failed";
                                            tvGalleryStatus.setText(msg);
                                            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                                        }
                                    });
                                }
                            }).start();
                            return;
                        }
                        final int target = which == 0 ? PrefsManager.TARGET_BOTH
                                : which == 1 ? PrefsManager.TARGET_HOME
                                : PrefsManager.TARGET_LOCK;
                        tvGalleryStatus.setText("Downloading full resolution...");
                        galleryProgress.setVisibility(View.VISIBLE);
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                final WallpaperEngine.Result res = engine.downloadAndApplyCandidate(c, target);
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        galleryProgress.setVisibility(View.GONE);
                                        tvGalleryStatus.setText(res.message);
                                        Toast.makeText(MainActivity.this, res.message, Toast.LENGTH_SHORT).show();
                                        if (res.success) {
                                            refreshPreview();
                                            tvStatus.setText(res.message);
                                            if (!prefs.isPaused()) Scheduler.scheduleNext(MainActivity.this);
                                        }
                                    }
                                });
                            }
                        }).start();
                    }
                })
                .show();
    }

    private void setupListeners() {
        btnTabDashboard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { switchTab(0); }
        });
        btnTabSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { switchTab(1); }
        });
        btnTabMusic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { switchTab(2); }
        });
        findViewById(R.id.btnOpenGalleryQuick).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { switchTab(1); }
        });
        findViewById(R.id.btnGallerySearch).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideKeyboard(etGallerySearch);
                activeGalleryQuery = etGallerySearch.getText().toString().trim();
                performGallerySearch(false);
            }
        });
        etGallerySearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideKeyboard(etGallerySearch);
                    activeGalleryQuery = etGallerySearch.getText().toString().trim();
                    performGallerySearch(false);
                    return true;
                }
                return false;
            }
        });
        findViewById(R.id.btnUseForAuto).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                WallpaperCategory cat = WallpaperCategory.findById(activeGalleryCategory);
                String q = etGallerySearch.getText().toString().trim();
                String finalQ = q.isEmpty() ? cat.query : q;
                prefs.setCategoryId(cat.id);
                prefs.setTopic(finalQ);
                loadingUi = true;
                syncCategorySpinner();
                etTopic.setText(finalQ);
                loadingUi = false;
                Toast.makeText(MainActivity.this, "Auto-rotate set to: " + cat.displayName + " (" + finalQ + ")", Toast.LENGTH_SHORT).show();
            }
        });
        btnLoadMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                performGallerySearch(true);
            }
        });

        spCategory.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (loadingUi) return;
                WallpaperCategory[] cats = WallpaperCategory.getAll();
                if (position >= 0 && position < cats.length) {
                    WallpaperCategory c = cats[position];
                    prefs.setCategoryId(c.id);
                    prefs.setTopic(c.query);
                    activeGalleryCategory = c.id;
                    activeGalleryQuery = c.query;
                    loadingUi = true;
                    etTopic.setText(c.query);
                    loadingUi = false;
                    highlightGalleryCategories();
                    tvStatus.setText("Category: " + c.displayName);
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        btnNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchNextAsync(true);
            }
        });

        btnPrev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyHistoryAsync(-1);
            }
        });

        btnPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean paused = !prefs.isPaused();
                prefs.setPaused(paused);
                if (paused) {
                    Scheduler.cancel(MainActivity.this);
                    Scheduler.syncBackgroundService(MainActivity.this);
                    tvStatus.setText("Paused");
                } else {
                    Scheduler.scheduleNext(MainActivity.this);
                    Scheduler.syncBackgroundService(MainActivity.this);
                    tvStatus.setText("Resumed");
                }
                updatePauseButton();
                updateCountdown();
            }
        });

        btnFavorite.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PrefsManager.HistoryItem cur = prefs.getCurrentItem();
                if (cur == null) {
                    Toast.makeText(MainActivity.this, "No wallpaper loaded yet", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (engine.toggleFavorite(cur)) {
                    updateFavoriteButton(cur);
                    tvStatus.setText(cur.favorite ? "Saved to favorites" : "Removed favorite");
                }
            }
        });

        findViewById(R.id.btnDownloadWp).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (prefs.getCurrentItem() == null) {
                    Toast.makeText(MainActivity.this, "No wallpaper loaded yet", Toast.LENGTH_SHORT).show();
                    return;
                }
                tvStatus.setText("Saving to Gallery...");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String saved = engine.saveCurrentToGallery();
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                String msg = saved != null ? "Saved to " + saved : "Save failed";
                                tvStatus.setText(msg);
                                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }).start();
            }
        });

        for (int i = 0; i < intervalBtns.length; i++) {
            final int mins = intervalPresets[i];
            intervalBtns[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setInterval(mins);
                }
            });
        }

        findViewById(R.id.btnApplyCustom).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    int val = Integer.parseInt(etCustomMin.getText().toString().trim());
                    val = Math.max(1, Math.min(1440, val));
                    setInterval(val);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Enter minutes (1–1440)", Toast.LENGTH_SHORT).show();
                }
            }
        });

        btnTargetBoth.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { setTarget(PrefsManager.TARGET_BOTH); }
        });
        btnTargetHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { setTarget(PrefsManager.TARGET_HOME); }
        });
        btnTargetLock.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { setTarget(PrefsManager.TARGET_LOCK); }
        });

        spSource.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (loadingUi) return;
                prefs.setSourceMode(position);
                tvStatus.setText("Source updated");
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        findViewById(R.id.btnSaveTopic).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = etTopic.getText().toString().trim();
                prefs.setTopic(t);
                tvStatus.setText(t.isEmpty() ? "Topic cleared" : "Topic: " + t);
                Toast.makeText(MainActivity.this, "Topic saved", Toast.LENGTH_SHORT).show();
            }
        });

        swAutoStart.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (loadingUi) return;
                prefs.setAutoStartEnabled(isChecked);
                tvStatus.setText(isChecked ? "Auto-start enabled" : "Auto-start disabled");
            }
        });

        swChangeOnBoot.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (loadingUi) return;
                prefs.setChangeOnBootEnabled(isChecked);
            }
        });

        swKeepAlive.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (loadingUi) return;
                prefs.setKeepAliveEnabled(isChecked);
                if (isChecked) requestNotificationPermissionIfNeeded();
                Scheduler.syncBackgroundService(MainActivity.this);
                tvStatus.setText(isChecked ? "Background keep-alive on" : "Alarm-only mode");
            }
        });

        swNotify.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (loadingUi) return;
                prefs.setNotifyEnabled(isChecked);
                if (isChecked) requestNotificationPermissionIfNeeded();
            }
        });

        findViewById(R.id.btnBattery).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openBatteryOptimizationSettings();
            }
        });

        findViewById(R.id.btnCheckUpdate).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUpdateDialog();
            }
        });
    }

    private void openUpdateDialog() {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding((int) (18 * d), (int) (12 * d), (int) (18 * d), (int) (8 * d));

        TextView tvCur = new TextView(this);
        tvCur.setText("Current version: v" + AppUpdater.getCurrentVersionName(this)
                + "\nUpdates install directly over this app — all settings & favorites stay safe.");
        tvCur.setTextColor(getResources().getColor(R.color.text_secondary));
        tvCur.setTextSize(12f);
        container.addView(tvCur);

        final EditText etUrl = new EditText(this);
        etUrl.setHint("https://.../update-manifest.json or GitHub API");
        etUrl.setText(prefs.getUpdateUrl());
        etUrl.setTextSize(13f);
        etUrl.setSingleLine(true);
        container.addView(etUrl);

        final TextView tvState = new TextView(this);
        tvState.setText("Paste your HTTPS update feed URL and tap Check.");
        tvState.setTextColor(getResources().getColor(R.color.accent));
        tvState.setTextSize(12.5f);
        tvState.setPadding(0, (int) (10 * d), 0, (int) (4 * d));
        container.addView(tvState);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Online App Update")
                .setView(container)
                .setPositiveButton("Check Now", null)
                .setNegativeButton("Close", null)
                .create();

        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface di) {
                final Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                final AppUpdater.UpdateInfo[] found = new AppUpdater.UpdateInfo[1];

                positive.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (found[0] != null && found[0].hasUpdate) {
                            positive.setEnabled(false);
                            tvState.setText("Downloading update APK...");
                            final String dlUrl = found[0].downloadUrl;
                            new Thread(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        AppUpdater.downloadApk(MainActivity.this, dlUrl, new AppUpdater.ProgressListener() {
                                            @Override
                                            public void onProgress(final int pct) {
                                                runOnUiThread(new Runnable() {
                                                    @Override
                                                    public void run() {
                                                        tvState.setText("Downloading APK... " + pct + "%");
                                                    }
                                                });
                                            }
                                        });
                                        runOnUiThread(new Runnable() {
                                            @Override
                                            public void run() {
                                                tvState.setText("Opening Android installer (no uninstall needed)...");
                                                positive.setEnabled(true);
                                                AppUpdater.installUpdateInPlace(MainActivity.this);
                                            }
                                        });
                                    } catch (final Exception ex) {
                                        runOnUiThread(new Runnable() {
                                            @Override
                                            public void run() {
                                                positive.setEnabled(true);
                                                tvState.setText("Download failed: " + ex.getMessage());
                                            }
                                        });
                                    }
                                }
                            }).start();
                            return;
                        }

                        final String url = etUrl.getText().toString().trim();
                        prefs.setUpdateUrl(url);
                        positive.setEnabled(false);
                        tvState.setText("Checking online...");
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                final AppUpdater.UpdateInfo info = AppUpdater.checkForUpdates(MainActivity.this, url);
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        positive.setEnabled(true);
                                        found[0] = info;
                                        tvState.setText(info.notes != null && !info.notes.isEmpty()
                                                ? info.message + "\n" + info.notes
                                                : info.message);
                                        if (info.hasUpdate) {
                                            positive.setText("Update Now");
                                        }
                                    }
                                });
                            }
                        }).start();
                    }
                });
            }
        });
        dialog.show();
    }

    private void loadPrefsIntoUi() {
        loadingUi = true;
        try {
            etCustomMin.setText(String.valueOf(prefs.getIntervalMinutes()));
            highlightIntervalButtons(prefs.getIntervalMinutes());
            highlightTargetButtons(prefs.getTargetScreen());
            spSource.setSelection(Math.max(0, Math.min(4, prefs.getSourceMode())));
            activeGalleryCategory = prefs.getCategoryId();
            syncCategorySpinner();
            etTopic.setText(prefs.getTopic());
            swAutoStart.setChecked(prefs.isAutoStartEnabled());
            swChangeOnBoot.setChecked(prefs.isChangeOnBootEnabled());
            swKeepAlive.setChecked(prefs.isKeepAliveEnabled());
            swNotify.setChecked(prefs.isNotifyEnabled());
            tvStatus.setText(prefs.getLastStatus());
            updatePauseButton();
        } finally {
            loadingUi = false;
        }
    }

    private void syncCategorySpinner() {
        WallpaperCategory[] cats = WallpaperCategory.getAll();
        int idx = 0;
        for (int i = 0; i < cats.length; i++) {
            if (cats[i].id.equalsIgnoreCase(prefs.getCategoryId())) {
                idx = i;
                break;
            }
        }
        spCategory.setSelection(idx);
    }

    private void hideKeyboard(View view) {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && view != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        } catch (Exception ignored) {}
    }

    private void setInterval(int minutes) {
        prefs.setIntervalMinutes(minutes);
        etCustomMin.setText(String.valueOf(minutes));
        highlightIntervalButtons(minutes);
        if (!prefs.isPaused()) {
            Scheduler.scheduleNext(this);
            Scheduler.syncBackgroundService(this);
        }
        updateCountdown();
        tvStatus.setText("Interval: " + minutes + " min");
    }

    private void setTarget(final int target) {
        prefs.setTargetScreen(target);
        highlightTargetButtons(target);
        new Thread(new Runnable() {
            @Override
            public void run() {
                engine.reapplyCurrentTarget();
            }
        }).start();
        tvStatus.setText(target == PrefsManager.TARGET_HOME ? "Home screen only"
                : target == PrefsManager.TARGET_LOCK ? "Lock screen only" : "Both screens");
    }

    private void highlightIntervalButtons(int activeMinutes) {
        for (int i = 0; i < intervalBtns.length; i++) {
            boolean active = intervalPresets[i] == activeMinutes;
            intervalBtns[i].setBackgroundResource(active ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        }
    }

    private void highlightTargetButtons(int target) {
        btnTargetBoth.setBackgroundResource(target == PrefsManager.TARGET_BOTH ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        btnTargetHome.setBackgroundResource(target == PrefsManager.TARGET_HOME ? R.drawable.bg_chip_active : R.drawable.bg_chip);
        btnTargetLock.setBackgroundResource(target == PrefsManager.TARGET_LOCK ? R.drawable.bg_chip_active : R.drawable.bg_chip);
    }

    private void updatePauseButton() {
        if (prefs.isPaused()) {
            btnPause.setText("▶ Resume");
            btnPause.setBackgroundResource(R.drawable.btn_warning);
        } else {
            btnPause.setText("❚❚ Pause");
            btnPause.setBackgroundResource(R.drawable.btn_secondary);
        }
    }

    private void updateFavoriteButton(PrefsManager.HistoryItem item) {
        if (item != null && item.favorite) {
            btnFavorite.setText("★ Favorited");
            btnFavorite.setBackgroundResource(R.drawable.btn_gold);
        } else {
            btnFavorite.setText("☆ Favorite");
            btnFavorite.setBackgroundResource(R.drawable.btn_secondary);
        }
    }

    private void updateCountdown() {
        GradientDrawable dot = (GradientDrawable) statusDot.getBackground();
        if (fetching) {
            dot.setColor(getResources().getColor(R.color.accent));
            tvCountdown.setText("Loading...");
            return;
        }
        if (prefs.isPaused()) {
            dot.setColor(getResources().getColor(R.color.warning));
            tvCountdown.setText("Paused");
            return;
        }
        long remaining = Math.max(0L, prefs.getNextChangeMillis() - System.currentTimeMillis());
        long totalSec = remaining / 1000L;
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;

        dot.setColor(getResources().getColor(R.color.success));
        if (h > 0) {
            tvCountdown.setText(String.format(Locale.US, "%d:%02d:%02d", h, m, s));
        } else {
            tvCountdown.setText(String.format(Locale.US, "%02d:%02d", m, s));
        }
    }

    private void fetchNextAsync(final boolean userInitiated) {
        if (fetching) return;
        fetching = true;
        btnNext.setEnabled(false);
        btnPrev.setEnabled(false);
        progressBar.setVisibility(View.VISIBLE);
        tvStatus.setText("Downloading...");
        updateCountdown();

        new Thread(new Runnable() {
            @Override
            public void run() {
                final WallpaperEngine.Result res = engine.fetchAndApplyNext(userInitiated);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        fetching = false;
                        btnNext.setEnabled(true);
                        btnPrev.setEnabled(true);
                        progressBar.setVisibility(View.GONE);
                        if (!prefs.isPaused()) {
                            Scheduler.scheduleNext(MainActivity.this);
                        }
                        tvStatus.setText(res.message);
                        refreshPreview();
                        updateCountdown();
                    }
                });
            }
        }).start();
    }

    private void applyHistoryAsync(final int delta) {
        if (fetching) return;
        fetching = true;
        btnNext.setEnabled(false);
        btnPrev.setEnabled(false);
        tvStatus.setText("Loading...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                final WallpaperEngine.Result res = engine.applyHistoryOffset(delta);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        fetching = false;
                        btnNext.setEnabled(true);
                        btnPrev.setEnabled(true);
                        tvStatus.setText(res.message);
                        if (res.success) refreshPreview();
                    }
                });
            }
        }).start();
    }

    private void refreshPreview() {
        PrefsManager.HistoryItem item = prefs.getCurrentItem();
        if (item == null || item.filePath == null || !new File(item.filePath).exists()) {
            ivPreview.setImageDrawable(null);
            tvEmptyPreview.setVisibility(View.VISIBLE);
            tvTitle.setText("Waiting for your first wallpaper...");
            tvMeta.setText("Tap 'Change Wallpaper Now' to start");
            updateFavoriteButton(null);
            return;
        }

        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 2;
            Bitmap bmp = BitmapFactory.decodeFile(item.filePath, opts);
            if (bmp != null) {
                ivPreview.setImageBitmap(bmp);
                tvEmptyPreview.setVisibility(View.GONE);
            }
        } catch (Exception ignored) {}

        tvTitle.setText(item.title);
        tvMeta.setText(item.source + "  •  " + item.width + "×" + item.height + "  •  " + item.savedAt);
        updateFavoriteButton(item);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 201);
            }
        }
    }

    private void openBatteryOptimizationSettings() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && pm != null
                    && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
                return;
            }
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
        }
    }
}
