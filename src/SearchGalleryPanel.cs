using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.IO;
using System.Threading;
using System.Windows.Forms;

namespace WallpaperFlow
{
    public class SearchGalleryPanel : Panel
    {
        private readonly Color _bgColor = Color.FromArgb(18, 14, 36);
        private readonly Color _cardColor = Color.FromArgb(30, 23, 58);
        private readonly Color _inputBg = Color.FromArgb(40, 31, 77);
        private readonly Color _textPrimary = Color.FromArgb(255, 248, 254);
        private readonly Color _textSecondary = Color.FromArgb(194, 184, 232);
        private readonly Color _accent = Color.FromArgb(56, 232, 255);

        private readonly AppSettings _settings;
        private readonly WallpaperService _service;
        private readonly Action<WallpaperEntry, string> _onWallpaperApplied;
        private readonly Action<string, string> _onUseForAutoRotate;

        private TextBox _txtSearch;
        private RoundedButton _btnSearch;
        private RoundedButton _btnUseAuto;
        private FlowLayoutPanel _categoryBar;
        private FlowLayoutPanel _grid;
        private Label _lblStatus;
        private RoundedButton _btnLoadMore;

        private readonly List<RoundedButton> _catButtons = new List<RoundedButton>();
        private readonly List<Image> _loadedThumbs = new List<Image>();
        private string _activeCategoryId;
        private string _activeQuery;
        private int _currentPage = 1;
        private int _searchToken = 0;
        private bool _hasLoadedOnce = false;
        private bool _isBusy = false;

        public SearchGalleryPanel(
            AppSettings settings,
            WallpaperService service,
            Action<WallpaperEntry, string> onWallpaperApplied,
            Action<string, string> onUseForAutoRotate)
        {
            _settings = settings;
            _service = service;
            _onWallpaperApplied = onWallpaperApplied;
            _onUseForAutoRotate = onUseForAutoRotate;
            _activeCategoryId = string.IsNullOrEmpty(settings.CategoryId) ? "all" : settings.CategoryId;
            _activeQuery = settings.SearchQuery ?? string.Empty;

            BackColor = _bgColor;
            Size = new Size(821, 558);
            DoubleBuffered = true;

            BuildUi();
        }

        public void EnsureLoaded()
        {
            if (!_hasLoadedOnce)
            {
                _hasLoadedOnce = true;
                PerformSearch(false);
            }
        }

        public void SyncFromSettings()
        {
            _activeCategoryId = string.IsNullOrEmpty(_settings.CategoryId) ? "all" : _settings.CategoryId;
            HighlightCategories();
        }

        private void BuildUi()
        {
            // Top search card
            RoundedPanel topCard = new RoundedPanel();
            topCard.Location = new Point(0, 0);
            topCard.Size = new Size(821, 102);
            topCard.CornerRadius = 12;
            topCard.FillColor = _cardColor;
            Controls.Add(topCard);

            _txtSearch = new TextBox();
            _txtSearch.Location = new Point(14, 14);
            _txtSearch.Size = new Size(470, 28);
            _txtSearch.Font = new Font("Segoe UI", 10.5f, FontStyle.Regular);
            _txtSearch.BackColor = _inputBg;
            _txtSearch.ForeColor = _textPrimary;
            _txtSearch.BorderStyle = BorderStyle.FixedSingle;
            _txtSearch.Text = string.Empty;
            _txtSearch.KeyDown += (s, e) =>
            {
                if (e.KeyCode == Keys.Enter)
                {
                    e.SuppressKeyPress = true;
                    _activeQuery = _txtSearch.Text.Trim();
                    PerformSearch(false);
                }
            };
            topCard.Controls.Add(_txtSearch);

            _btnSearch = new RoundedButton();
            _btnSearch.Text = "Search";
            _btnSearch.IsActive = true;
            _btnSearch.Font = new Font("Segoe UI", 9.5f, FontStyle.Bold);
            _btnSearch.Location = new Point(494, 12);
            _btnSearch.Size = new Size(106, 32);
            _btnSearch.Click += (s, e) =>
            {
                _activeQuery = _txtSearch.Text.Trim();
                PerformSearch(false);
            };
            topCard.Controls.Add(_btnSearch);

            _btnUseAuto = new RoundedButton();
            _btnUseAuto.Text = "Use for Auto-Rotate";
            _btnUseAuto.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            _btnUseAuto.Location = new Point(608, 12);
            _btnUseAuto.Size = new Size(198, 32);
            _btnUseAuto.Click += (s, e) =>
            {
                string q = _txtSearch.Text.Trim();
                WallpaperCategory cat = WallpaperCategory.FindById(_activeCategoryId);
                string finalQuery = string.IsNullOrEmpty(q) ? cat.Query : q;
                if (_onUseForAutoRotate != null)
                {
                    _onUseForAutoRotate(_activeCategoryId, finalQuery);
                }
                _lblStatus.Text = string.Format("Auto-rotate updated: {0} ({1})", cat.DisplayName, finalQuery);
            };
            topCard.Controls.Add(_btnUseAuto);

            // Category chips bar (two neat rows if needed via FlowLayoutPanel)
            _categoryBar = new FlowLayoutPanel();
            _categoryBar.Location = new Point(12, 50);
            _categoryBar.Size = new Size(797, 46);
            _categoryBar.BackColor = _cardColor;
            _categoryBar.WrapContents = true;
            _categoryBar.AutoScroll = false;
            topCard.Controls.Add(_categoryBar);

            WallpaperCategory[] categories = WallpaperCategory.GetAll();
            foreach (WallpaperCategory cat in categories)
            {
                WallpaperCategory captured = cat;
                RoundedButton chip = new RoundedButton();
                chip.Text = cat.DisplayName;
                chip.Tag = cat.Id;
                chip.Font = new Font("Segoe UI", 8.25f, FontStyle.Bold);
                int w = Math.Max(58, TextRenderer.MeasureText(cat.DisplayName, chip.Font).Width + 18);
                chip.Size = new Size(w, 24);
                chip.CornerRadius = 7;
                chip.Margin = new Padding(0, 0, 5, 4);
                chip.Click += (s, e) =>
                {
                    _activeCategoryId = captured.Id;
                    _txtSearch.Text = string.Empty;
                    _activeQuery = captured.Query;
                    HighlightCategories();
                    PerformSearch(false);
                };
                _categoryBar.Controls.Add(chip);
                _catButtons.Add(chip);
            }
            HighlightCategories();

            // Expand top card slightly so wrapped second row of categories has generous padding
            topCard.Size = new Size(821, 114);
            _categoryBar.Size = new Size(797, 58);

            // Status line + Load More
            _lblStatus = new Label();
            _lblStatus.Text = "Pick a category or search any keyword — click any wallpaper to apply instantly.";
            _lblStatus.ForeColor = _textSecondary;
            _lblStatus.Font = new Font("Segoe UI", 8.75f, FontStyle.Regular);
            _lblStatus.Location = new Point(4, 122);
            _lblStatus.Size = new Size(660, 22);
            _lblStatus.AutoEllipsis = true;
            Controls.Add(_lblStatus);

            _btnLoadMore = new RoundedButton();
            _btnLoadMore.Text = "Load More  →";
            _btnLoadMore.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            _btnLoadMore.Location = new Point(695, 118);
            _btnLoadMore.Size = new Size(126, 28);
            _btnLoadMore.Click += (s, e) => PerformSearch(true);
            Controls.Add(_btnLoadMore);

            // Scrollable 4-column thumbnail grid
            _grid = new FlowLayoutPanel();
            _grid.Location = new Point(0, 150);
            _grid.Size = new Size(821, 408);
            _grid.BackColor = _bgColor;
            _grid.AutoScroll = true;
            _grid.WrapContents = true;
            _grid.Padding = new Padding(0, 2, 0, 8);
            Controls.Add(_grid);
        }

        private void HighlightCategories()
        {
            foreach (RoundedButton btn in _catButtons)
            {
                string id = btn.Tag as string;
                btn.IsActive = string.Equals(id, _activeCategoryId, StringComparison.OrdinalIgnoreCase);
                btn.Invalidate();
            }
        }

        private void PerformSearch(bool nextPage)
        {
            if (nextPage && _isBusy) return;

            int token = Interlocked.Increment(ref _searchToken);
            if (nextPage)
            {
                _currentPage++;
            }
            else
            {
                _currentPage = 1;
                ClearGrid();
            }

            _isBusy = true;
            _btnLoadMore.Enabled = false;
            WallpaperCategory cat = WallpaperCategory.FindById(_activeCategoryId);
            string queryToUse = string.IsNullOrEmpty(_activeQuery) ? cat.Query : _activeQuery;
            int pageToUse = _currentPage;
            string catIdToUse = _activeCategoryId;

            _lblStatus.Text = string.Format("Searching \"{0}\" ({1})...", queryToUse, cat.DisplayName);

            ThreadPool.QueueUserWorkItem(state =>
            {
                List<WallpaperCandidate> results;
                try
                {
                    results = _service.SearchWallpapers(queryToUse, catIdToUse, pageToUse);
                }
                catch
                {
                    results = new List<WallpaperCandidate>();
                }

                SafeInvoke(() =>
                {
                    if (token != _searchToken) return;
                    _isBusy = false;
                    _btnLoadMore.Enabled = true;

                    if (results == null || results.Count == 0)
                    {
                        _lblStatus.Text = "No wallpapers found — try another keyword or category.";
                        return;
                    }

                    int limit = Math.Min(results.Count, 20);
                    _lblStatus.Text = string.Format("Showing {0} wallpapers for \"{1}\" — click any thumbnail to apply.", _grid.Controls.Count + limit, queryToUse);

                    for (int i = 0; i < limit; i++)
                    {
                        WallpaperCandidate candidate = results[i];
                        AddThumbnailCard(candidate, token);
                    }
                });
            });
        }

        private void AddThumbnailCard(WallpaperCandidate candidate, int searchToken)
        {
            RoundedPanel card = new RoundedPanel();
            card.Size = new Size(192, 134);
            card.CornerRadius = 10;
            card.FillColor = _cardColor;
            card.BorderColor = Color.FromArgb(40, 56, 88);
            card.Margin = new Padding(0, 0, 10, 10);
            card.Cursor = Cursors.Hand;

            PictureBox pic = new PictureBox();
            pic.Location = new Point(6, 6);
            pic.Size = new Size(180, 96);
            pic.BackColor = Color.FromArgb(9, 14, 26);
            pic.SizeMode = PictureBoxSizeMode.Zoom;
            pic.Cursor = Cursors.Hand;
            card.Controls.Add(pic);

            string resText = (candidate.Width > 0 && candidate.Height > 0)
                ? string.Format("{0}×{1}", candidate.Width, candidate.Height)
                : candidate.Source;

            Label lbl = new Label();
            lbl.Text = string.Format("{0}  •  {1}", candidate.Source, resText);
            lbl.Font = new Font("Segoe UI", 7.5f, FontStyle.Regular);
            lbl.ForeColor = _textSecondary;
            lbl.BackColor = _cardColor;
            lbl.Location = new Point(8, 107);
            lbl.Size = new Size(144, 20);
            lbl.AutoEllipsis = true;
            lbl.Cursor = Cursors.Hand;
            card.Controls.Add(lbl);

            RoundedButton btnSave = new RoundedButton();
            btnSave.Text = "↓";
            btnSave.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            btnSave.Location = new Point(156, 105);
            btnSave.Size = new Size(30, 22);
            btnSave.CornerRadius = 6;
            btnSave.ActiveColor = _accent;
            btnSave.Click += (s, e) =>
            {
                btnSave.Enabled = false;
                btnSave.Text = "...";
                btnSave.Invalidate();
                ThreadPool.QueueUserWorkItem(state =>
                {
                    string msg;
                    string saved = _service.DownloadCandidateToPictures(candidate, out msg);
                    SafeInvoke(() =>
                    {
                        _lblStatus.Text = msg;
                        btnSave.Text = string.IsNullOrEmpty(saved) ? "↓" : "✓";
                        btnSave.IsActive = !string.IsNullOrEmpty(saved);
                        btnSave.Enabled = string.IsNullOrEmpty(saved);
                        btnSave.Invalidate();
                    });
                });
            };
            card.Controls.Add(btnSave);

            EventHandler applyHandler = (s, e) => ApplyCandidateAsync(candidate, card);
            card.Click += applyHandler;
            pic.Click += applyHandler;
            lbl.Click += applyHandler;

            EventHandler hoverOn = (s, e) =>
            {
                card.BorderColor = _accent;
                card.Invalidate();
            };
            EventHandler hoverOff = (s, e) =>
            {
                card.BorderColor = Color.FromArgb(40, 56, 88);
                card.Invalidate();
            };
            pic.MouseEnter += hoverOn;
            pic.MouseLeave += hoverOff;
            lbl.MouseEnter += hoverOn;
            lbl.MouseLeave += hoverOff;

            _grid.Controls.Add(card);

            string thumbUrl = !string.IsNullOrEmpty(candidate.ThumbnailUrl) ? candidate.ThumbnailUrl : candidate.ImageUrl;
            ThreadPool.QueueUserWorkItem(state =>
            {
                if (searchToken != _searchToken) return;
                try
                {
                    byte[] bytes = _service.DownloadThumbnail(thumbUrl);
                    if (bytes == null || bytes.Length < 500) return;
                    using (MemoryStream ms = new MemoryStream(bytes))
                    using (Image raw = Image.FromStream(ms))
                    {
                        Bitmap copy = new Bitmap(raw);
                        SafeInvoke(() =>
                        {
                            if (searchToken != _searchToken || pic.IsDisposed)
                            {
                                copy.Dispose();
                                return;
                            }
                            _loadedThumbs.Add(copy);
                            pic.SizeMode = PictureBoxSizeMode.CenterImage;
                            pic.Image = CropToBox(copy, pic.Width, pic.Height);
                            _loadedThumbs.Add(pic.Image);
                        });
                    }
                }
                catch
                {
                    // Ignore broken thumbnail
                }
            });
        }

        private void ApplyCandidateAsync(WallpaperCandidate candidate, RoundedPanel card)
        {
            _lblStatus.Text = string.Format("Downloading full resolution from {0}...", candidate.Source);
            card.BorderColor = Color.FromArgb(34, 197, 94);
            card.Invalidate();

            ThreadPool.QueueUserWorkItem(state =>
            {
                string status;
                WallpaperEntry entry = _service.DownloadAndApplyCandidate(_settings, candidate, out status);
                SafeInvoke(() =>
                {
                    _lblStatus.Text = status;
                    if (entry != null && _onWallpaperApplied != null)
                    {
                        _onWallpaperApplied(entry, status);
                    }
                });
            });
        }

        private static Bitmap CropToBox(Image source, int targetW, int targetH)
        {
            Bitmap bmp = new Bitmap(targetW, targetH);
            using (Graphics g = Graphics.FromImage(bmp))
            {
                g.InterpolationMode = InterpolationMode.HighQualityBicubic;
                g.SmoothingMode = SmoothingMode.AntiAlias;
                float scale = Math.Max((float)targetW / source.Width, (float)targetH / source.Height);
                float drawW = source.Width * scale;
                float drawH = source.Height * scale;
                float x = (targetW - drawW) / 2f;
                float y = (targetH - drawH) / 2f;
                g.DrawImage(source, x, y, drawW, drawH);
            }
            return bmp;
        }

        private void ClearGrid()
        {
            _grid.SuspendLayout();
            while (_grid.Controls.Count > 0)
            {
                Control c = _grid.Controls[0];
                _grid.Controls.RemoveAt(0);
                c.Dispose();
            }
            _grid.ResumeLayout();

            foreach (Image img in _loadedThumbs)
            {
                try { img.Dispose(); } catch { }
            }
            _loadedThumbs.Clear();
        }

        private void SafeInvoke(Action action)
        {
            if (IsDisposed || !IsHandleCreated) return;
            try
            {
                BeginInvoke(action);
            }
            catch { }
        }
    }
}
