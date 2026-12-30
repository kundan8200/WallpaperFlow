using System;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.IO;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Win32;

namespace WallpaperFlow
{
    public class RoundedPanel : Panel
    {
        public int CornerRadius { get; set; }
        public Color BorderColor { get; set; }
        public Color FillColor { get; set; }

        public RoundedPanel()
        {
            CornerRadius = 12;
            BorderColor = Color.FromArgb(108, 88, 184);
            FillColor = Color.FromArgb(30, 23, 58);
            DoubleBuffered = true;
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.UserPaint | ControlStyles.ResizeRedraw | ControlStyles.OptimizedDoubleBuffer, true);
            BackColor = Color.Transparent;
        }

        protected override void OnPaintBackground(PaintEventArgs e)
        {
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            Color outer = (Parent != null && Parent.BackColor.A == 255) ? Parent.BackColor : Color.FromArgb(18, 14, 36);
            using (SolidBrush bg = new SolidBrush(outer))
            {
                e.Graphics.FillRectangle(bg, ClientRectangle);
            }
            // Hard 2D manga/anime offset shadow
            RectangleF shadowRect = new RectangleF(3f, 3f, Width - 3.5f, Height - 3.5f);
            using (GraphicsPath sp = IconHelper.CreateRoundedRect(shadowRect, CornerRadius))
            using (SolidBrush sb = new SolidBrush(Color.FromArgb(9, 6, 20)))
            {
                e.Graphics.FillPath(sb, sp);
            }
            // Cel-shaded card body
            RectangleF rect = new RectangleF(0.5f, 0.5f, Width - 4f, Height - 4f);
            using (GraphicsPath path = IconHelper.CreateRoundedRect(rect, CornerRadius))
            {
                using (SolidBrush fill = new SolidBrush(FillColor))
                {
                    e.Graphics.FillPath(fill, path);
                }
            }
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            RectangleF rect = new RectangleF(0.5f, 0.5f, Width - 4f, Height - 4f);
            using (GraphicsPath path = IconHelper.CreateRoundedRect(rect, CornerRadius))
            {
                if (BorderColor.A > 0)
                {
                    using (Pen pen = new Pen(BorderColor, 2f))
                    {
                        e.Graphics.DrawPath(pen, path);
                    }
                }
            }
        }
    }

    public class RoundedButton : Control
    {
        private bool _hover;
        private bool _pressed;

        public int CornerRadius { get; set; }
        public Color NormalColor { get; set; }
        public Color HoverColor { get; set; }
        public Color PressColor { get; set; }
        public Color BorderColor { get; set; }
        public bool IsActive { get; set; }
        public Color ActiveColor { get; set; }

        public RoundedButton()
        {
            CornerRadius = 9;
            NormalColor = Color.FromArgb(40, 31, 77);
            HoverColor = Color.FromArgb(56, 43, 108);
            PressColor = Color.FromArgb(24, 18, 48);
            BorderColor = Color.FromArgb(108, 88, 184);
            ActiveColor = Color.FromArgb(255, 79, 163);
            ForeColor = Color.FromArgb(255, 248, 254);
            Font = new Font("Segoe UI", 9.25f, FontStyle.Bold);
            Cursor = Cursors.Hand;
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.UserPaint | ControlStyles.ResizeRedraw | ControlStyles.OptimizedDoubleBuffer | ControlStyles.SupportsTransparentBackColor, true);
            BackColor = Color.Transparent;
            Size = new Size(110, 34);
        }

        protected override void OnMouseEnter(EventArgs e)
        {
            _hover = true;
            Invalidate();
            base.OnMouseEnter(e);
        }

        protected override void OnMouseLeave(EventArgs e)
        {
            _hover = false;
            _pressed = false;
            Invalidate();
            base.OnMouseLeave(e);
        }

        protected override void OnMouseDown(MouseEventArgs e)
        {
            if (e.Button == MouseButtons.Left)
            {
                _pressed = true;
                Invalidate();
            }
            base.OnMouseDown(e);
        }

        protected override void OnMouseUp(MouseEventArgs e)
        {
            _pressed = false;
            Invalidate();
            base.OnMouseUp(e);
        }

        protected override void OnEnabledChanged(EventArgs e)
        {
            Cursor = Enabled ? Cursors.Hand : Cursors.Default;
            Invalidate();
            base.OnEnabledChanged(e);
        }

        protected override void OnTextChanged(EventArgs e)
        {
            Invalidate();
            base.OnTextChanged(e);
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            e.Graphics.TextRenderingHint = TextRenderingHint.ClearTypeGridFit;

            Color fill = IsActive ? ActiveColor : NormalColor;
            if (!Enabled)
            {
                fill = Color.FromArgb(28, 22, 50);
            }
            else if (_pressed)
            {
                fill = IsActive ? Color.FromArgb(215, 52, 132) : PressColor;
            }
            else if (_hover)
            {
                fill = IsActive ? Color.FromArgb(255, 110, 184) : HoverColor;
            }

            // Hard 2D cel-shaded offset shadow
            if (!_pressed)
            {
                RectangleF shRect = new RectangleF(2.5f, 2.5f, Width - 3f, Height - 3f);
                using (GraphicsPath sp = IconHelper.CreateRoundedRect(shRect, CornerRadius))
                using (SolidBrush sb = new SolidBrush(Color.FromArgb(9, 6, 20)))
                {
                    e.Graphics.FillPath(sb, sp);
                }
            }

            float shift = _pressed ? 1.5f : 0f;
            RectangleF rect = new RectangleF(0.5f + shift, 0.5f + shift, Width - 3.5f, Height - 3.5f);
            using (GraphicsPath path = IconHelper.CreateRoundedRect(rect, CornerRadius))
            {
                using (SolidBrush brush = new SolidBrush(fill))
                {
                    e.Graphics.FillPath(brush, path);
                }
                Color outline = IsActive ? Color.FromArgb(255, 214, 236) : BorderColor;
                if (outline.A > 0)
                {
                    using (Pen pen = new Pen(outline, 1.8f))
                    {
                        e.Graphics.DrawPath(pen, path);
                    }
                }
            }

            Color textColor = Enabled ? ForeColor : Color.FromArgb(100, 116, 139);
            TextFormatFlags flags = TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis;
            TextRenderer.DrawText(e.Graphics, Text, Font, ClientRectangle, textColor, flags);
        }
    }

    public class MainForm : Form
    {
        private readonly Color _bgColor = Color.FromArgb(18, 14, 36);
        private readonly Color _cardColor = Color.FromArgb(30, 23, 58);
        private readonly Color _inputBg = Color.FromArgb(40, 31, 77);
        private readonly Color _textPrimary = Color.FromArgb(255, 248, 254);
        private readonly Color _textSecondary = Color.FromArgb(194, 184, 232);
        private readonly Color _accent = Color.FromArgb(56, 232, 255);
        private readonly Color _accentDark = Color.FromArgb(255, 79, 163);
        private readonly Color _success = Color.FromArgb(56, 245, 160);
        private readonly Color _warning = Color.FromArgb(255, 209, 102);

        private readonly AppSettings _settings;
        private readonly WallpaperService _service;
        private readonly string _exePath;
        private bool _allowVisible;
        private bool _isExiting;
        private bool _isFetching;
        private bool _loadingUi;
        private DateTime _nextChangeUtc;
        private Image _previewImage;

        private Icon _appIcon;
        private NotifyIcon _trayIcon;
        private ContextMenuStrip _trayMenu;
        private ToolStripMenuItem _trayPauseItem;
        private ToolStripMenuItem _trayAutoStartItem;
        private ToolStripMenuItem _trayIntervalMenu;
        private ToolStripMenuItem _traySourceMenu;
        private System.Windows.Forms.Timer _tickTimer;

        // Header controls
        private Label _statusDot;
        private Label _statusText;
        private Label _countdownLabel;
        private RoundedButton _tabDashboard;
        private RoundedButton _tabSearch;
        private RoundedButton _tabMusic;
        private Panel _dashboardPanel;
        private SearchGalleryPanel _searchPanel;
        private MusicPlayerPanel _musicPanel;

        // Preview controls
        private Panel _previewHost;
        private Label _wpTitleLabel;
        private Label _wpMetaLabel;

        // Action buttons
        private RoundedButton _btnPrev;
        private RoundedButton _btnNext;
        private RoundedButton _btnPause;
        private RoundedButton _btnFav;
        private RoundedButton _btnFolder;

        // Settings controls
        private RoundedButton[] _intervalButtons;
        private readonly int[] _intervalPresets = new int[] { 1, 5, 10, 15, 30, 60 };
        private NumericUpDown _numInterval;
        private ComboBox _cmbFit;
        private ComboBox _cmbSource;
        private ComboBox _cmbCategory;
        private TextBox _txtQuery;
        private NumericUpDown _numCache;
        private CheckBox _chkAutoStart;
        private CheckBox _chkChangeOnStart;
        private CheckBox _chkNotify;

        public MainForm(AppSettings settings, bool startInBackground)
        {
            _settings = settings;
            _service = new WallpaperService();
            _exePath = Application.ExecutablePath;
            _allowVisible = !startInBackground;

            // Sync registry state with saved preference on first run / startup
            SyncAutoStartRegistry();

            InitializeWindow();
            BuildUi();
            BuildTrayIcon();
            LoadSettingsIntoUi();
            RefreshCurrentPreview();
            ScheduleNextChange();

            SystemEvents.PowerModeChanged += OnPowerModeChanged;

            _tickTimer = new System.Windows.Forms.Timer();
            _tickTimer.Interval = 1000;
            _tickTimer.Tick += OnTick;
            _tickTimer.Start();

            if (_settings.ChangeOnStartup || _service.GetCurrentEntry(_settings) == null)
            {
                TriggerNextWallpaperAsync(false);
            }
            else
            {
                UpdateStatusText("Ready — rotating saved schedule");
            }

            if (startInBackground && _settings.ShowNotifications && _trayIcon != null)
            {
                _trayIcon.ShowBalloonTip(2500, "WallpaperFlow is running", string.Format("Changing wallpaper every {0} min in the background.", _settings.IntervalMinutes), ToolTipIcon.Info);
            }

            // Silently check for GitHub updates on launch & pop up if a newer release is available
            CheckForUpdateSilently(startInBackground);
        }

        private void CheckForUpdateSilently(bool backgroundLaunch)
        {
            string url = _settings.UpdateUrl;
            if (string.IsNullOrEmpty(url)) return;
            ThreadPool.QueueUserWorkItem(state =>
            {
                UpdateInfo info = AppUpdater.CheckForUpdates(url);
                if (info != null && info.HasUpdate)
                {
                    SafeInvoke(() =>
                    {
                        if (backgroundLaunch && !Visible)
                        {
                            if (_trayIcon != null)
                            {
                                _trayIcon.ShowBalloonTip(3500, "WallpaperFlow Update Available", string.Format("v{0} is ready! Open WallpaperFlow to update.", info.LatestVersion), ToolTipIcon.Info);
                            }
                        }
                        else
                        {
                            OpenUpdateDialog();
                        }
                    });
                }
            });
        }

        protected override void SetVisibleCore(bool value)
        {
            if (!_allowVisible && value)
            {
                if (!IsHandleCreated) CreateHandle();
                value = false;
            }
            base.SetVisibleCore(value);
        }

        protected override void OnPaintBackground(PaintEventArgs e)
        {
            base.OnPaintBackground(e);
            Graphics g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;

            // Subtle 2D anime twilight sky band & sakura sparkle accents
            using (LinearGradientBrush sky = new LinearGradientBrush(
                new Rectangle(0, 0, Width, 74),
                Color.FromArgb(46, 20, 82),
                _bgColor,
                LinearGradientMode.Vertical))
            {
                g.FillRectangle(sky, new Rectangle(0, 0, Width, 74));
            }
            using (SolidBrush petal = new SolidBrush(Color.FromArgb(75, 255, 130, 195)))
            {
                g.FillEllipse(petal, 224, 10, 8, 5);
                g.FillEllipse(petal, 536, 52, 7, 4);
                g.FillEllipse(petal, 850, 24, 8, 5);
                g.FillEllipse(petal, 14, 58, 6, 4);
            }
            using (SolidBrush star = new SolidBrush(Color.FromArgb(140, 255, 240, 254)))
            {
                g.FillEllipse(star, 240, 50, 3, 3);
                g.FillEllipse(star, 548, 12, 3, 3);
                g.FillEllipse(star, 854, 54, 2, 2);
            }
            using (Pen divider = new Pen(Color.FromArgb(120, 255, 79, 163), 2f))
            {
                g.DrawLine(divider, 0, 66, Width, 66);
            }
        }

        private void InitializeWindow()
        {
            Text = "WallpaperFlow — Automatic Desktop Wallpaper";
            Size = new Size(880, 675);
            MinimumSize = new Size(840, 650);
            StartPosition = FormStartPosition.CenterScreen;
            FormBorderStyle = FormBorderStyle.FixedSingle;
            MaximizeBox = false;
            BackColor = _bgColor;
            ForeColor = _textPrimary;
            Font = new Font("Segoe UI", 9.25f, FontStyle.Regular);
            DoubleBuffered = true;

            _appIcon = IconHelper.CreateAppIcon(64);
            Icon = _appIcon;
        }

        private void BuildUi()
        {
            // Header
            PictureBox logoBox = new PictureBox();
            logoBox.Location = new Point(22, 16);
            logoBox.Size = new Size(38, 38);
            logoBox.Image = IconHelper.DrawIconBitmap(64);
            logoBox.SizeMode = PictureBoxSizeMode.Zoom;
            Controls.Add(logoBox);

            Label appTitle = new Label();
            appTitle.Text = "★ WallpaperFlow";
            appTitle.Font = new Font("Segoe UI", 15.5f, FontStyle.Bold);
            appTitle.ForeColor = _textPrimary;
            appTitle.AutoSize = true;
            appTitle.Location = new Point(66, 11);
            Controls.Add(appTitle);

            Label appSubtitle = new Label();
            appSubtitle.Text = string.Format("✦ 2D Anime v{0} • Walls & Music", AppUpdater.CurrentVersion);
            appSubtitle.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            appSubtitle.ForeColor = _accentDark;
            appSubtitle.AutoSize = true;
            appSubtitle.Location = new Point(68, 39);
            Controls.Add(appSubtitle);

            // Tab Switcher Buttons in Header
            _tabDashboard = new RoundedButton();
            _tabDashboard.Text = "✦ Home";
            _tabDashboard.IsActive = true;
            _tabDashboard.Font = new Font("Segoe UI", 8.75f, FontStyle.Bold);
            _tabDashboard.Location = new Point(268, 18);
            _tabDashboard.Size = new Size(86, 34);
            _tabDashboard.CornerRadius = 9;
            _tabDashboard.Click += (s, e) => SwitchTab(0);
            Controls.Add(_tabDashboard);

            _tabSearch = new RoundedButton();
            _tabSearch.Text = "✦ Walls";
            _tabSearch.IsActive = false;
            _tabSearch.Font = new Font("Segoe UI", 8.75f, FontStyle.Bold);
            _tabSearch.Location = new Point(360, 18);
            _tabSearch.Size = new Size(88, 34);
            _tabSearch.CornerRadius = 9;
            _tabSearch.Click += (s, e) => SwitchTab(1);
            Controls.Add(_tabSearch);

            _tabMusic = new RoundedButton();
            _tabMusic.Text = "♪ Music";
            _tabMusic.IsActive = false;
            _tabMusic.ActiveColor = Color.FromArgb(25, 195, 125);
            _tabMusic.Font = new Font("Segoe UI", 8.75f, FontStyle.Bold);
            _tabMusic.Location = new Point(454, 18);
            _tabMusic.Size = new Size(88, 34);
            _tabMusic.CornerRadius = 9;
            _tabMusic.Click += (s, e) => SwitchTab(2);
            Controls.Add(_tabMusic);

            // Live countdown badge on top right
            RoundedPanel statusPill = new RoundedPanel();
            statusPill.Location = new Point(555, 16);
            statusPill.Size = new Size(288, 38);
            statusPill.CornerRadius = 18;
            statusPill.FillColor = _cardColor;
            statusPill.BorderColor = Color.FromArgb(44, 62, 98);
            Controls.Add(statusPill);

            _statusDot = new Label();
            _statusDot.Text = "●";
            _statusDot.Font = new Font("Segoe UI", 10f, FontStyle.Bold);
            _statusDot.ForeColor = _success;
            _statusDot.AutoSize = true;
            _statusDot.Location = new Point(14, 9);
            statusPill.Controls.Add(_statusDot);

            _countdownLabel = new Label();
            _countdownLabel.Text = "Next change in 05:00";
            _countdownLabel.Font = new Font("Segoe UI", 9.5f, FontStyle.Bold);
            _countdownLabel.ForeColor = _textPrimary;
            _countdownLabel.Location = new Point(34, 9);
            _countdownLabel.Size = new Size(242, 20);
            _countdownLabel.TextAlign = ContentAlignment.MiddleLeft;
            statusPill.Controls.Add(_countdownLabel);

            // Dashboard Container Panel
            _dashboardPanel = new Panel();
            _dashboardPanel.Location = new Point(22, 68);
            _dashboardPanel.Size = new Size(821, 560);
            _dashboardPanel.BackColor = _bgColor;
            Controls.Add(_dashboardPanel);

            // Search & Categories Gallery Panel
            _searchPanel = new SearchGalleryPanel(
                _settings,
                _service,
                (entry, status) =>
                {
                    ScheduleNextChange();
                    UpdateStatusText(status);
                    RefreshCurrentPreview();
                },
                (catId, query) =>
                {
                    ApplyCategoryAndQuery(catId, query);
                });
            _searchPanel.Location = new Point(22, 68);
            _searchPanel.Size = new Size(821, 560);
            _searchPanel.Visible = false;
            Controls.Add(_searchPanel);

            // Music Player Panel
            _musicPanel = new MusicPlayerPanel();
            _musicPanel.Location = new Point(22, 68);
            _musicPanel.Size = new Size(821, 560);
            _musicPanel.Visible = false;
            Controls.Add(_musicPanel);

            // Preview Card
            RoundedPanel previewCard = new RoundedPanel();
            previewCard.Location = new Point(0, 0);
            previewCard.Size = new Size(821, 290);
            previewCard.CornerRadius = 14;
            previewCard.FillColor = _cardColor;
            _dashboardPanel.Controls.Add(previewCard);

            _previewHost = new Panel();
            _previewHost.Location = new Point(12, 12);
            _previewHost.Size = new Size(797, 214);
            _previewHost.BackColor = Color.FromArgb(9, 14, 26);
            _previewHost.Paint += OnPaintPreview;
            previewCard.Controls.Add(_previewHost);

            _wpTitleLabel = new Label();
            _wpTitleLabel.Text = "Waiting for your first wallpaper...";
            _wpTitleLabel.Font = new Font("Segoe UI", 10.5f, FontStyle.Bold);
            _wpTitleLabel.ForeColor = _textPrimary;
            _wpTitleLabel.Location = new Point(14, 233);
            _wpTitleLabel.Size = new Size(575, 22);
            _wpTitleLabel.AutoEllipsis = true;
            previewCard.Controls.Add(_wpTitleLabel);

            _wpMetaLabel = new Label();
            _wpMetaLabel.Text = "Sources: Bing Daily • Wallhaven • Reddit • Picsum";
            _wpMetaLabel.Font = new Font("Segoe UI", 8.5f, FontStyle.Regular);
            _wpMetaLabel.ForeColor = _textSecondary;
            _wpMetaLabel.Location = new Point(14, 257);
            _wpMetaLabel.Size = new Size(575, 20);
            _wpMetaLabel.AutoEllipsis = true;
            previewCard.Controls.Add(_wpMetaLabel);

            _statusText = new Label();
            _statusText.Text = "Starting...";
            _statusText.Font = new Font("Segoe UI", 8.5f, FontStyle.Regular);
            _statusText.ForeColor = _accent;
            _statusText.Location = new Point(590, 244);
            _statusText.Size = new Size(216, 22);
            _statusText.TextAlign = ContentAlignment.MiddleRight;
            _statusText.AutoEllipsis = true;
            previewCard.Controls.Add(_statusText);

            // Action Controls Bar
            _btnPrev = new RoundedButton();
            _btnPrev.Text = "◀  Previous";
            _btnPrev.Location = new Point(0, 301);
            _btnPrev.Size = new Size(118, 36);
            _btnPrev.Click += (s, e) => ApplyHistoryAsync(-1);
            _dashboardPanel.Controls.Add(_btnPrev);

            _btnNext = new RoundedButton();
            _btnNext.Text = "↻  Change Wallpaper Now";
            _btnNext.IsActive = true;
            _btnNext.Font = new Font("Segoe UI", 9.5f, FontStyle.Bold);
            _btnNext.Location = new Point(126, 301);
            _btnNext.Size = new Size(232, 36);
            _btnNext.Click += (s, e) => TriggerNextWallpaperAsync(true);
            _dashboardPanel.Controls.Add(_btnNext);

            _btnPause = new RoundedButton();
            _btnPause.Text = "❚❚  Pause";
            _btnPause.Location = new Point(366, 301);
            _btnPause.Size = new Size(124, 36);
            _btnPause.Click += (s, e) => TogglePause();
            _dashboardPanel.Controls.Add(_btnPause);

            _btnFav = new RoundedButton();
            _btnFav.Text = "☆  Save Favorite";
            _btnFav.Location = new Point(498, 301);
            _btnFav.Size = new Size(134, 36);
            _btnFav.Click += (s, e) => ToggleCurrentFavorite();
            _dashboardPanel.Controls.Add(_btnFav);

            RoundedButton btnSaveWp = new RoundedButton();
            btnSaveWp.Text = "↓  Download";
            btnSaveWp.Location = new Point(640, 301);
            btnSaveWp.Size = new Size(98, 36);
            btnSaveWp.Click += (s, e) =>
            {
                string msg;
                _service.SaveWallpaperToPictures(_service.GetCurrentEntry(_settings), out msg);
                UpdateStatusText(msg);
            };
            _dashboardPanel.Controls.Add(btnSaveWp);

            _btnFolder = new RoundedButton();
            _btnFolder.Text = "Folder";
            _btnFolder.Location = new Point(746, 301);
            _btnFolder.Size = new Size(75, 36);
            _btnFolder.Click += (s, e) => OpenWallpapersFolder();
            _dashboardPanel.Controls.Add(_btnFolder);

            // Settings Row — Schedule Card (Left)
            RoundedPanel scheduleCard = new RoundedPanel();
            scheduleCard.Location = new Point(0, 349);
            scheduleCard.Size = new Size(402, 130);
            scheduleCard.CornerRadius = 12;
            scheduleCard.FillColor = _cardColor;
            _dashboardPanel.Controls.Add(scheduleCard);

            Label lblScheduleTitle = new Label();
            lblScheduleTitle.Text = "CHANGE INTERVAL & DISPLAY";
            lblScheduleTitle.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            lblScheduleTitle.ForeColor = _accent;
            lblScheduleTitle.AutoSize = true;
            lblScheduleTitle.Location = new Point(16, 12);
            scheduleCard.Controls.Add(lblScheduleTitle);

            _intervalButtons = new RoundedButton[_intervalPresets.Length];
            int bx = 16;
            for (int i = 0; i < _intervalPresets.Length; i++)
            {
                int mins = _intervalPresets[i];
                RoundedButton btn = new RoundedButton();
                btn.Text = mins >= 60 ? (mins / 60) + "h" : mins + "m";
                btn.Size = new Size(56, 32);
                btn.Location = new Point(bx, 38);
                btn.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
                btn.Tag = mins;
                btn.Click += (s, e) => SetIntervalMinutes(mins);
                scheduleCard.Controls.Add(btn);
                _intervalButtons[i] = btn;
                bx += 62;
            }

            Label lblCustom = new Label();
            lblCustom.Text = "Custom (min):";
            lblCustom.ForeColor = _textSecondary;
            lblCustom.AutoSize = true;
            lblCustom.Location = new Point(16, 86);
            scheduleCard.Controls.Add(lblCustom);

            _numInterval = new NumericUpDown();
            _numInterval.Minimum = 1;
            _numInterval.Maximum = 1440;
            _numInterval.Value = 5;
            _numInterval.Location = new Point(108, 83);
            _numInterval.Size = new Size(68, 25);
            _numInterval.BackColor = _inputBg;
            _numInterval.ForeColor = _textPrimary;
            _numInterval.BorderStyle = BorderStyle.FixedSingle;
            _numInterval.ValueChanged += (s, e) =>
            {
                if (_loadingUi) return;
                SetIntervalMinutes((int)_numInterval.Value);
            };
            scheduleCard.Controls.Add(_numInterval);

            Label lblFit = new Label();
            lblFit.Text = "Fit style:";
            lblFit.ForeColor = _textSecondary;
            lblFit.AutoSize = true;
            lblFit.Location = new Point(206, 86);
            scheduleCard.Controls.Add(lblFit);

            _cmbFit = new ComboBox();
            _cmbFit.DropDownStyle = ComboBoxStyle.DropDownList;
            _cmbFit.BackColor = _inputBg;
            _cmbFit.ForeColor = _textPrimary;
            _cmbFit.FlatStyle = FlatStyle.Flat;
            _cmbFit.Location = new Point(266, 83);
            _cmbFit.Size = new Size(120, 25);
            _cmbFit.Items.AddRange(new object[] { "Fill", "Fit", "Stretch", "Tile", "Center" });
            _cmbFit.SelectedIndexChanged += (s, e) =>
            {
                if (_loadingUi) return;
                _settings.FitStyle = (WallpaperFitStyle)_cmbFit.SelectedIndex;
                _settings.Save();
                _service.ReapplyCurrentStyle(_settings);
                UpdateStatusText("Display style updated");
            };
            scheduleCard.Controls.Add(_cmbFit);

            // Settings Row — Source Card (Right)
            RoundedPanel sourceCard = new RoundedPanel();
            sourceCard.Location = new Point(419, 349);
            sourceCard.Size = new Size(402, 130);
            sourceCard.CornerRadius = 12;
            sourceCard.FillColor = _cardColor;
            _dashboardPanel.Controls.Add(sourceCard);

            Label lblSourceTitle = new Label();
            lblSourceTitle.Text = "ONLINE WALLPAPER SOURCES";
            lblSourceTitle.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            lblSourceTitle.ForeColor = _accent;
            lblSourceTitle.AutoSize = true;
            lblSourceTitle.Location = new Point(16, 12);
            sourceCard.Controls.Add(lblSourceTitle);

            Label lblSite = new Label();
            lblSite.Text = "Source:";
            lblSite.ForeColor = _textSecondary;
            lblSite.AutoSize = true;
            lblSite.Location = new Point(16, 42);
            sourceCard.Controls.Add(lblSite);

            _cmbSource = new ComboBox();
            _cmbSource.DropDownStyle = ComboBoxStyle.DropDownList;
            _cmbSource.BackColor = _inputBg;
            _cmbSource.ForeColor = _textPrimary;
            _cmbSource.FlatStyle = FlatStyle.Flat;
            _cmbSource.Location = new Point(78, 39);
            _cmbSource.Size = new Size(192, 25);
            _cmbSource.Items.AddRange(new object[]
            {
                "Smart Mix (All Sites)",
                "Bing Daily (UHD)",
                "Wallhaven (Search)",
                "Reddit (Wallpapers)",
                "Picsum Photos"
            });
            _cmbSource.SelectedIndexChanged += (s, e) =>
            {
                if (_loadingUi) return;
                _settings.SourceMode = (WallpaperSourceMode)_cmbSource.SelectedIndex;
                _settings.Save();
                UpdateTrayCheckmarks();
                UpdateStatusText("Source updated");
            };
            sourceCard.Controls.Add(_cmbSource);

            Label lblKeep = new Label();
            lblKeep.Text = "Keep:";
            lblKeep.ForeColor = _textSecondary;
            lblKeep.AutoSize = true;
            lblKeep.Location = new Point(282, 42);
            sourceCard.Controls.Add(lblKeep);

            _numCache = new NumericUpDown();
            _numCache.Minimum = 10;
            _numCache.Maximum = 500;
            _numCache.Value = 60;
            _numCache.Location = new Point(324, 39);
            _numCache.Size = new Size(62, 25);
            _numCache.BackColor = _inputBg;
            _numCache.ForeColor = _textPrimary;
            _numCache.BorderStyle = BorderStyle.FixedSingle;
            _numCache.ValueChanged += (s, e) =>
            {
                if (_loadingUi) return;
                _settings.MaxCacheFiles = (int)_numCache.Value;
                _settings.Save();
            };
            sourceCard.Controls.Add(_numCache);

            Label lblQuery = new Label();
            lblQuery.Text = "Category:";
            lblQuery.ForeColor = _textSecondary;
            lblQuery.AutoSize = true;
            lblQuery.Location = new Point(16, 72);
            sourceCard.Controls.Add(lblQuery);

            _cmbCategory = new ComboBox();
            _cmbCategory.DropDownStyle = ComboBoxStyle.DropDownList;
            _cmbCategory.BackColor = _inputBg;
            _cmbCategory.ForeColor = _textPrimary;
            _cmbCategory.FlatStyle = FlatStyle.Flat;
            _cmbCategory.Location = new Point(78, 69);
            _cmbCategory.Size = new Size(138, 25);
            foreach (WallpaperCategory cat in WallpaperCategory.GetAll())
            {
                _cmbCategory.Items.Add(cat.DisplayName);
            }
            _cmbCategory.SelectedIndexChanged += (s, e) =>
            {
                if (_loadingUi) return;
                WallpaperCategory[] cats = WallpaperCategory.GetAll();
                if (_cmbCategory.SelectedIndex >= 0 && _cmbCategory.SelectedIndex < cats.Length)
                {
                    WallpaperCategory selected = cats[_cmbCategory.SelectedIndex];
                    ApplyCategoryAndQuery(selected.Id, selected.Query);
                }
            };
            sourceCard.Controls.Add(_cmbCategory);

            _txtQuery = new TextBox();
            _txtQuery.Location = new Point(222, 69);
            _txtQuery.Size = new Size(164, 24);
            _txtQuery.BackColor = _inputBg;
            _txtQuery.ForeColor = _textPrimary;
            _txtQuery.BorderStyle = BorderStyle.FixedSingle;
            _txtQuery.TextChanged += (s, e) =>
            {
                if (_loadingUi) return;
                _settings.SearchQuery = _txtQuery.Text.Trim();
                _settings.Save();
            };
            sourceCard.Controls.Add(_txtQuery);

            RoundedButton btnOpenSearch = new RoundedButton();
            btnOpenSearch.Text = "Browse & Search Wallpapers  →";
            btnOpenSearch.Font = new Font("Segoe UI", 8.25f, FontStyle.Bold);
            btnOpenSearch.Size = new Size(308, 24);
            btnOpenSearch.CornerRadius = 6;
            btnOpenSearch.Location = new Point(78, 98);
            btnOpenSearch.BorderColor = _accent;
            btnOpenSearch.ForeColor = _accent;
            btnOpenSearch.Click += (s, e) => SwitchTab(1);
            sourceCard.Controls.Add(btnOpenSearch);

            // Startup & Background Card
            RoundedPanel startupCard = new RoundedPanel();
            startupCard.Location = new Point(0, 491);
            startupCard.Size = new Size(821, 66);
            startupCard.CornerRadius = 12;
            startupCard.FillColor = _cardColor;
            _dashboardPanel.Controls.Add(startupCard);

            _chkAutoStart = new CheckBox();
            _chkAutoStart.Text = "Start automatically in background when Windows boots";
            _chkAutoStart.BackColor = _cardColor;
            _chkAutoStart.ForeColor = _textPrimary;
            _chkAutoStart.AutoSize = true;
            _chkAutoStart.Location = new Point(18, 12);
            _chkAutoStart.CheckedChanged += (s, e) =>
            {
                if (_loadingUi) return;
                ToggleAutoStart(_chkAutoStart.Checked);
            };
            startupCard.Controls.Add(_chkAutoStart);

            _chkChangeOnStart = new CheckBox();
            _chkChangeOnStart.Text = "Change wallpaper immediately on startup";
            _chkChangeOnStart.BackColor = _cardColor;
            _chkChangeOnStart.ForeColor = _textPrimary;
            _chkChangeOnStart.AutoSize = true;
            _chkChangeOnStart.Location = new Point(386, 12);
            _chkChangeOnStart.CheckedChanged += (s, e) =>
            {
                if (_loadingUi) return;
                _settings.ChangeOnStartup = _chkChangeOnStart.Checked;
                _settings.Save();
            };
            startupCard.Controls.Add(_chkChangeOnStart);

            _chkNotify = new CheckBox();
            _chkNotify.Text = "Show notification on change";
            _chkNotify.BackColor = _cardColor;
            _chkNotify.ForeColor = _textPrimary;
            _chkNotify.AutoSize = true;
            _chkNotify.Location = new Point(642, 12);
            _chkNotify.CheckedChanged += (s, e) =>
            {
                if (_loadingUi) return;
                _settings.ShowNotifications = _chkNotify.Checked;
                _settings.Save();
            };
            startupCard.Controls.Add(_chkNotify);

            Size res = NativeMethods.GetPrimaryScreenPhysicalResolution();
            Label hintLabel = new Label();
            hintLabel.Text = string.Format("Screen: {0}×{1}  •  v{2}  •  Closes to system tray.", res.Width, res.Height, AppUpdater.CurrentVersion);
            hintLabel.Font = new Font("Segoe UI", 8f, FontStyle.Regular);
            hintLabel.BackColor = _cardColor;
            hintLabel.ForeColor = _textSecondary;
            hintLabel.AutoSize = true;
            hintLabel.Location = new Point(18, 40);
            startupCard.Controls.Add(hintLabel);

            RoundedButton btnCheckUpdate = new RoundedButton();
            btnCheckUpdate.Text = "↻  Check Online Update";
            btnCheckUpdate.Font = new Font("Segoe UI", 8.25f, FontStyle.Bold);
            btnCheckUpdate.Location = new Point(628, 34);
            btnCheckUpdate.Size = new Size(176, 25);
            btnCheckUpdate.CornerRadius = 6;
            btnCheckUpdate.BorderColor = _accent;
            btnCheckUpdate.ForeColor = _accent;
            btnCheckUpdate.Click += (s, e) => OpenUpdateDialog();
            startupCard.Controls.Add(btnCheckUpdate);
        }

        private void OpenUpdateDialog()
        {
            Form dlg = new Form();
            dlg.Text = "Online App Update — WallpaperFlow";
            dlg.Size = new Size(490, 250);
            dlg.StartPosition = FormStartPosition.CenterParent;
            dlg.FormBorderStyle = FormBorderStyle.FixedDialog;
            dlg.MaximizeBox = false;
            dlg.MinimizeBox = false;
            dlg.BackColor = _bgColor;
            dlg.ForeColor = _textPrimary;

            Label lblCur = new Label();
            lblCur.Text = string.Format("Current version: v{0}  (updates replace EXE in place — data is kept!)", AppUpdater.CurrentVersion);
            lblCur.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            lblCur.Location = new Point(18, 16);
            lblCur.Size = new Size(440, 20);
            dlg.Controls.Add(lblCur);

            Label lblUrl = new Label();
            lblUrl.Text = "Update manifest URL (update-manifest.json or GitHub releases/latest API):";
            lblUrl.ForeColor = _textSecondary;
            lblUrl.Location = new Point(18, 46);
            lblUrl.Size = new Size(440, 18);
            dlg.Controls.Add(lblUrl);

            TextBox txtUrl = new TextBox();
            txtUrl.Location = new Point(18, 68);
            txtUrl.Size = new Size(436, 24);
            txtUrl.BackColor = _inputBg;
            txtUrl.ForeColor = _textPrimary;
            txtUrl.BorderStyle = BorderStyle.FixedSingle;
            txtUrl.Text = _settings.UpdateUrl ?? string.Empty;
            dlg.Controls.Add(txtUrl);

            Label lblState = new Label();
            lblState.Text = "Enter your HTTPS update URL and click Check Now.";
            lblState.ForeColor = _accent;
            lblState.Location = new Point(18, 104);
            lblState.Size = new Size(436, 46);
            dlg.Controls.Add(lblState);

            RoundedButton btnCheck = new RoundedButton();
            btnCheck.Text = "Check Now";
            btnCheck.IsActive = true;
            btnCheck.Location = new Point(18, 162);
            btnCheck.Size = new Size(130, 34);
            dlg.Controls.Add(btnCheck);

            RoundedButton btnInstall = new RoundedButton();
            btnInstall.Text = "Update & Restart";
            btnInstall.Enabled = false;
            btnInstall.ActiveColor = _success;
            btnInstall.Location = new Point(158, 162);
            btnInstall.Size = new Size(160, 34);
            dlg.Controls.Add(btnInstall);

            UpdateInfo foundInfo = null;

            btnCheck.Click += (s, e) =>
            {
                string u = txtUrl.Text.Trim();
                _settings.UpdateUrl = u;
                _settings.Save();
                btnCheck.Enabled = false;
                btnInstall.Enabled = false;
                lblState.Text = "Checking online for updates...";
                ThreadPool.QueueUserWorkItem(state =>
                {
                    UpdateInfo info = AppUpdater.CheckForUpdates(u);
                    if (!dlg.IsDisposed && dlg.IsHandleCreated)
                    {
                        dlg.BeginInvoke(new Action(() =>
                        {
                            btnCheck.Enabled = true;
                            foundInfo = info;
                            lblState.Text = string.IsNullOrEmpty(info.ReleaseNotes)
                                ? info.Message
                                : info.Message + "\r\n" + info.ReleaseNotes;
                            btnInstall.Enabled = info.HasUpdate;
                            btnInstall.IsActive = info.HasUpdate;
                            btnInstall.Invalidate();
                        }));
                    }
                });
            };

            btnInstall.Click += (s, e) =>
            {
                if (foundInfo == null || !foundInfo.HasUpdate) return;
                btnCheck.Enabled = false;
                btnInstall.Enabled = false;
                lblState.Text = "Downloading update...";
                string dlUrl = foundInfo.DownloadUrl;
                ThreadPool.QueueUserWorkItem(state =>
                {
                    try
                    {
                        string newExe = AppUpdater.DownloadUpdateExe(dlUrl, pct =>
                        {
                            if (!dlg.IsDisposed && dlg.IsHandleCreated)
                            {
                                dlg.BeginInvoke(new Action(() => lblState.Text = string.Format("Downloading update... {0}%", pct)));
                            }
                        });
                        if (!dlg.IsDisposed && dlg.IsHandleCreated)
                        {
                            dlg.BeginInvoke(new Action(() =>
                            {
                                lblState.Text = "Applying update and restarting...";
                                AppUpdater.ApplyUpdateAndRestart(newExe, _exePath);
                                ExitApplication();
                            }));
                        }
                    }
                    catch (Exception ex)
                    {
                        if (!dlg.IsDisposed && dlg.IsHandleCreated)
                        {
                            dlg.BeginInvoke(new Action(() =>
                            {
                                btnCheck.Enabled = true;
                                btnInstall.Enabled = true;
                                lblState.Text = "Download failed: " + ex.Message;
                            }));
                        }
                    }
                });
            };

            dlg.ShowDialog(this);
        }

        private void BuildTrayIcon()
        {
            _trayMenu = new ContextMenuStrip();

            ToolStripMenuItem openItem = new ToolStripMenuItem("Open WallpaperFlow");
            openItem.Font = new Font(openItem.Font, FontStyle.Bold);
            openItem.Click += (s, e) => ShowMainWindow();
            _trayMenu.Items.Add(openItem);

            _trayMenu.Items.Add(new ToolStripSeparator());

            ToolStripMenuItem nextItem = new ToolStripMenuItem("Next Wallpaper");
            nextItem.Click += (s, e) => TriggerNextWallpaperAsync(true);
            _trayMenu.Items.Add(nextItem);

            ToolStripMenuItem prevItem = new ToolStripMenuItem("Previous Wallpaper");
            prevItem.Click += (s, e) => ApplyHistoryAsync(-1);
            _trayMenu.Items.Add(prevItem);

            _trayPauseItem = new ToolStripMenuItem("Pause Auto-Rotate");
            _trayPauseItem.Click += (s, e) => TogglePause();
            _trayMenu.Items.Add(_trayPauseItem);

            _trayMenu.Items.Add(new ToolStripSeparator());

            _trayIntervalMenu = new ToolStripMenuItem("Change Interval");
            foreach (int mins in _intervalPresets)
            {
                int val = mins;
                string label = val >= 60 ? "Every 1 hour" : string.Format("Every {0} min", val);
                ToolStripMenuItem mItem = new ToolStripMenuItem(label);
                mItem.Tag = val;
                mItem.Click += (s, e) => SetIntervalMinutes(val);
                _trayIntervalMenu.DropDownItems.Add(mItem);
            }
            _trayMenu.Items.Add(_trayIntervalMenu);

            _traySourceMenu = new ToolStripMenuItem("Wallpaper Source");
            string[] srcNames = new string[] { "Smart Mix (All Sites)", "Bing Daily", "Wallhaven", "Reddit", "Picsum Photos" };
            for (int i = 0; i < srcNames.Length; i++)
            {
                int modeIdx = i;
                ToolStripMenuItem sItem = new ToolStripMenuItem(srcNames[i]);
                sItem.Tag = modeIdx;
                sItem.Click += (s, e) =>
                {
                    _settings.SourceMode = (WallpaperSourceMode)modeIdx;
                    _settings.Save();
                    if (_cmbSource != null)
                    {
                        _loadingUi = true;
                        _cmbSource.SelectedIndex = modeIdx;
                        _loadingUi = false;
                    }
                    UpdateTrayCheckmarks();
                };
                _traySourceMenu.DropDownItems.Add(sItem);
            }
            _trayMenu.Items.Add(_traySourceMenu);

            _trayMenu.Items.Add(new ToolStripSeparator());

            _trayAutoStartItem = new ToolStripMenuItem("Start with Windows");
            _trayAutoStartItem.Click += (s, e) => ToggleAutoStart(!_settings.AutoStartWithWindows);
            _trayMenu.Items.Add(_trayAutoStartItem);

            ToolStripMenuItem folderItem = new ToolStripMenuItem("Open Wallpapers Folder");
            folderItem.Click += (s, e) => OpenWallpapersFolder();
            _trayMenu.Items.Add(folderItem);

            _trayMenu.Items.Add(new ToolStripSeparator());

            ToolStripMenuItem updateItem = new ToolStripMenuItem("Check for Updates");
            updateItem.Click += (s, e) => { ShowMainWindow(); OpenUpdateDialog(); };
            _trayMenu.Items.Add(updateItem);

            ToolStripMenuItem exitItem = new ToolStripMenuItem("Exit");
            exitItem.Click += (s, e) => ExitApplication();
            _trayMenu.Items.Add(exitItem);

            _trayIcon = new NotifyIcon();
            _trayIcon.Icon = _appIcon;
            _trayIcon.Text = "WallpaperFlow — Auto Wallpaper";
            _trayIcon.ContextMenuStrip = _trayMenu;
            _trayIcon.Visible = true;
            _trayIcon.DoubleClick += (s, e) => ShowMainWindow();
        }

        private void LoadSettingsIntoUi()
        {
            _loadingUi = true;
            try
            {
                _numInterval.Value = Math.Max(1, Math.Min(1440, _settings.IntervalMinutes));
                _cmbFit.SelectedIndex = Math.Max(0, Math.Min(4, (int)_settings.FitStyle));
                _cmbSource.SelectedIndex = Math.Max(0, Math.Min(4, (int)_settings.SourceMode));
                SyncCategoryDropdown();
                _txtQuery.Text = _settings.SearchQuery;
                _numCache.Value = Math.Max(10, Math.Min(500, _settings.MaxCacheFiles));
                _chkAutoStart.Checked = _settings.AutoStartWithWindows;
                _chkChangeOnStart.Checked = _settings.ChangeOnStartup;
                _chkNotify.Checked = _settings.ShowNotifications;

                HighlightIntervalButtons();
                UpdatePauseUi();
                UpdateTrayCheckmarks();
            }
            finally
            {
                _loadingUi = false;
            }
        }

        private void HighlightIntervalButtons()
        {
            if (_intervalButtons == null) return;
            for (int i = 0; i < _intervalButtons.Length; i++)
            {
                int mins = (int)_intervalButtons[i].Tag;
                _intervalButtons[i].IsActive = (mins == _settings.IntervalMinutes);
                _intervalButtons[i].Invalidate();
            }
        }

        private void SwitchTab(int tabIndex)
        {
            if (_dashboardPanel != null) _dashboardPanel.Visible = (tabIndex == 0);
            if (_searchPanel != null)
            {
                _searchPanel.Visible = (tabIndex == 1);
                if (tabIndex == 1)
                {
                    _searchPanel.SyncFromSettings();
                    _searchPanel.EnsureLoaded();
                }
            }
            if (_musicPanel != null)
            {
                _musicPanel.Visible = (tabIndex == 2);
                if (tabIndex == 2)
                {
                    _musicPanel.EnsureLoaded();
                }
            }
            if (_tabDashboard != null)
            {
                _tabDashboard.IsActive = (tabIndex == 0);
                _tabDashboard.Invalidate();
            }
            if (_tabSearch != null)
            {
                _tabSearch.IsActive = (tabIndex == 1);
                _tabSearch.Invalidate();
            }
            if (_tabMusic != null)
            {
                _tabMusic.IsActive = (tabIndex == 2);
                _tabMusic.Invalidate();
            }
        }

        private void ApplyCategoryAndQuery(string categoryId, string query)
        {
            WallpaperCategory cat = WallpaperCategory.FindById(categoryId);
            _settings.CategoryId = cat.Id;
            _settings.RedditSubreddits = cat.RedditSubreddits;
            _settings.SearchQuery = string.IsNullOrEmpty(query) ? cat.Query : query;
            _settings.Save();

            _loadingUi = true;
            SyncCategoryDropdown();
            if (_txtQuery != null) _txtQuery.Text = _settings.SearchQuery;
            _loadingUi = false;

            if (_searchPanel != null) _searchPanel.SyncFromSettings();
            UpdateStatusText(string.Format("Category: {0}", cat.DisplayName));
        }

        private void SyncCategoryDropdown()
        {
            if (_cmbCategory == null) return;
            WallpaperCategory[] cats = WallpaperCategory.GetAll();
            int found = 0;
            for (int i = 0; i < cats.Length; i++)
            {
                if (string.Equals(cats[i].Id, _settings.CategoryId, StringComparison.OrdinalIgnoreCase))
                {
                    found = i;
                    break;
                }
            }
            if (found < _cmbCategory.Items.Count)
            {
                _cmbCategory.SelectedIndex = found;
            }
        }

        private void UpdateTrayCheckmarks()
        {
            if (_trayPauseItem != null)
            {
                _trayPauseItem.Text = _settings.IsPaused ? "Resume Auto-Rotate" : "Pause Auto-Rotate";
            }
            if (_trayAutoStartItem != null)
            {
                _trayAutoStartItem.Checked = _settings.AutoStartWithWindows;
            }
            if (_trayIntervalMenu != null)
            {
                foreach (ToolStripMenuItem item in _trayIntervalMenu.DropDownItems)
                {
                    item.Checked = ((int)item.Tag == _settings.IntervalMinutes);
                }
            }
            if (_traySourceMenu != null)
            {
                foreach (ToolStripMenuItem item in _traySourceMenu.DropDownItems)
                {
                    item.Checked = ((int)item.Tag == (int)_settings.SourceMode);
                }
            }
        }

        private void UpdatePauseUi()
        {
            if (_btnPause != null)
            {
                _btnPause.Text = _settings.IsPaused ? "▶  Resume" : "❚❚  Pause";
                _btnPause.IsActive = _settings.IsPaused;
                _btnPause.ActiveColor = _warning;
                _btnPause.Invalidate();
            }
            UpdateCountdownDisplay();
            UpdateTrayCheckmarks();
        }

        private void SetIntervalMinutes(int minutes)
        {
            if (minutes < 1) minutes = 1;
            if (minutes > 1440) minutes = 1440;
            _settings.IntervalMinutes = minutes;
            _settings.Save();

            _loadingUi = true;
            _numInterval.Value = minutes;
            _loadingUi = false;

            HighlightIntervalButtons();
            UpdateTrayCheckmarks();
            ScheduleNextChange();
            UpdateStatusText(string.Format("Interval set to {0} min", minutes));
        }

        private void ScheduleNextChange()
        {
            _nextChangeUtc = DateTime.UtcNow.AddMinutes(_settings.IntervalMinutes);
            UpdateCountdownDisplay();
        }

        private void OnTick(object sender, EventArgs e)
        {
            if (_isExiting) return;

            if (!_settings.IsPaused && !_isFetching && DateTime.UtcNow >= _nextChangeUtc)
            {
                TriggerNextWallpaperAsync(false);
            }
            else
            {
                UpdateCountdownDisplay();
            }
        }

        private void UpdateCountdownDisplay()
        {
            if (_countdownLabel == null || _statusDot == null) return;

            if (_isFetching)
            {
                _statusDot.ForeColor = _accent;
                _countdownLabel.Text = "Fetching wallpaper...";
                SetTrayText("WallpaperFlow — Fetching...");
                return;
            }

            if (_settings.IsPaused)
            {
                _statusDot.ForeColor = _warning;
                _countdownLabel.Text = "Auto-rotate paused";
                SetTrayText("WallpaperFlow — Paused");
                return;
            }

            TimeSpan remaining = _nextChangeUtc - DateTime.UtcNow;
            if (remaining.TotalSeconds < 0) remaining = TimeSpan.Zero;

            string formatted;
            if (remaining.TotalHours >= 1)
                formatted = string.Format("{0:D2}:{1:D2}:{2:D2}", (int)remaining.TotalHours, remaining.Minutes, remaining.Seconds);
            else
                formatted = string.Format("{0:D2}:{1:D2}", remaining.Minutes, remaining.Seconds);

            _statusDot.ForeColor = _success;
            _countdownLabel.Text = "Next change in " + formatted;
            SetTrayText("WallpaperFlow — Next: " + formatted);
        }

        private void SetTrayText(string text)
        {
            if (_trayIcon == null) return;
            if (text.Length > 63) text = text.Substring(0, 63);
            _trayIcon.Text = text;
        }

        private void TogglePause()
        {
            _settings.IsPaused = !_settings.IsPaused;
            _settings.Save();
            if (!_settings.IsPaused)
            {
                ScheduleNextChange();
                UpdateStatusText("Auto-rotate resumed");
            }
            else
            {
                UpdateStatusText("Auto-rotate paused");
            }
            UpdatePauseUi();
        }

        private void ToggleAutoStart(bool enable)
        {
            bool ok = NativeMethods.SetAutoStart(enable, _exePath);
            if (ok)
            {
                _settings.AutoStartWithWindows = enable;
                _settings.Save();
                UpdateStatusText(enable ? "Auto-start enabled" : "Auto-start disabled");
            }
            else
            {
                UpdateStatusText("Could not update startup setting");
            }

            _loadingUi = true;
            if (_chkAutoStart != null) _chkAutoStart.Checked = _settings.AutoStartWithWindows;
            _loadingUi = false;
            UpdateTrayCheckmarks();
        }

        private void SyncAutoStartRegistry()
        {
            if (_settings.AutoStartWithWindows)
            {
                NativeMethods.SetAutoStart(true, _exePath);
            }
            else if (NativeMethods.IsAutoStartEnabled())
            {
                NativeMethods.SetAutoStart(false, _exePath);
            }
        }

        private void TriggerNextWallpaperAsync(bool userInitiated)
        {
            if (_isFetching) return;
            _isFetching = true;
            SetActionButtonsEnabled(false);
            UpdateStatusText("Downloading wallpaper...");
            UpdateCountdownDisplay();

            ThreadPool.QueueUserWorkItem(state =>
            {
                string status;
                WallpaperEntry entry = _service.FetchAndApplyNext(_settings, out status);

                SafeInvoke(() =>
                {
                    _isFetching = false;
                    SetActionButtonsEnabled(true);
                    ScheduleNextChange();
                    UpdateStatusText(status);

                    if (entry != null)
                    {
                        RefreshCurrentPreview();
                        if (_settings.ShowNotifications && !userInitiated && _trayIcon != null)
                        {
                            _trayIcon.ShowBalloonTip(2000, "Wallpaper Updated", string.Format("{0} ({1})", entry.Title, entry.Source), ToolTipIcon.None);
                        }
                    }
                });
            });
        }

        private void ApplyHistoryAsync(int offset)
        {
            if (_isFetching) return;
            _isFetching = true;
            SetActionButtonsEnabled(false);
            UpdateStatusText("Loading previous wallpaper...");

            ThreadPool.QueueUserWorkItem(state =>
            {
                string status;
                WallpaperEntry entry = _service.ApplyHistoryOffset(_settings, offset, out status);

                SafeInvoke(() =>
                {
                    _isFetching = false;
                    SetActionButtonsEnabled(true);
                    UpdateStatusText(status);
                    if (entry != null)
                    {
                        RefreshCurrentPreview();
                    }
                });
            });
        }

        private void ToggleCurrentFavorite()
        {
            WallpaperEntry entry = _service.GetCurrentEntry(_settings);
            string msg;
            if (_service.ToggleFavorite(_settings, entry, out msg))
            {
                UpdateFavoriteButton(entry);
            }
            UpdateStatusText(msg);
        }

        private void UpdateFavoriteButton(WallpaperEntry entry)
        {
            if (_btnFav == null) return;
            if (entry != null && entry.IsFavorite)
            {
                _btnFav.Text = "★  Favorited";
                _btnFav.IsActive = true;
                _btnFav.ActiveColor = Color.FromArgb(202, 138, 4);
            }
            else
            {
                _btnFav.Text = "☆  Save Favorite";
                _btnFav.IsActive = false;
            }
            _btnFav.Invalidate();
        }

        private void RefreshCurrentPreview()
        {
            WallpaperEntry entry = _service.GetCurrentEntry(_settings);
            if (entry == null || string.IsNullOrEmpty(entry.FilePath) || !File.Exists(entry.FilePath))
            {
                _wpTitleLabel.Text = "Waiting for your first wallpaper...";
                _wpMetaLabel.Text = "Click 'Change Wallpaper Now' or wait for automatic rotation.";
                UpdateFavoriteButton(null);
                return;
            }

            try
            {
                // Load via byte buffer so file on disk stays unlocked for Windows/deletion
                byte[] data = File.ReadAllBytes(entry.FilePath);
                using (MemoryStream ms = new MemoryStream(data))
                using (Image raw = Image.FromStream(ms))
                {
                    Image old = _previewImage;
                    _previewImage = new Bitmap(raw);
                    if (old != null) old.Dispose();
                }
            }
            catch
            {
                // Keep previous preview if read fails transiently
            }

            _wpTitleLabel.Text = entry.Title;
            _wpMetaLabel.Text = string.Format("Source: {0}   •   {1} × {2}   •   Saved {3}", entry.Source, entry.Width, entry.Height, entry.DownloadedAt);
            UpdateFavoriteButton(entry);
            _previewHost.Invalidate();
        }

        private void OnPaintPreview(object sender, PaintEventArgs e)
        {
            Graphics g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.Clear(Color.FromArgb(9, 14, 26));

            if (_previewImage == null)
            {
                TextRenderer.DrawText(
                    g,
                    "Downloading high-resolution wallpaper preview...",
                    new Font("Segoe UI", 10f, FontStyle.Regular),
                    _previewHost.ClientRectangle,
                    _textSecondary,
                    TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter);
                return;
            }

            // Cover-crop preview to fill the widescreen card cleanly
            float boxW = _previewHost.Width;
            float boxH = _previewHost.Height;
            float imgW = _previewImage.Width;
            float imgH = _previewImage.Height;

            float scale = Math.Max(boxW / imgW, boxH / imgH);
            float drawW = imgW * scale;
            float drawH = imgH * scale;
            float x = (boxW - drawW) / 2f;
            float y = (boxH - drawH) / 2f;

            g.DrawImage(_previewImage, x, y, drawW, drawH);

            using (Pen border = new Pen(Color.FromArgb(60, 148, 163, 184), 1f))
            {
                g.DrawRectangle(border, 0, 0, _previewHost.Width - 1, _previewHost.Height - 1);
            }
        }

        private void SetActionButtonsEnabled(bool enabled)
        {
            _btnNext.Enabled = enabled;
            _btnPrev.Enabled = enabled;
        }

        private void UpdateStatusText(string text)
        {
            if (_statusText != null)
            {
                _statusText.Text = text;
            }
        }

        private void OpenWallpapersFolder()
        {
            try
            {
                if (!Directory.Exists(_settings.CacheDirectory))
                {
                    Directory.CreateDirectory(_settings.CacheDirectory);
                }
                Process.Start("explorer.exe", _settings.CacheDirectory);
            }
            catch (Exception ex)
            {
                UpdateStatusText("Could not open folder: " + ex.Message);
            }
        }

        private void OnPowerModeChanged(object sender, PowerModeChangedEventArgs e)
        {
            if (e.Mode == PowerModes.Resume)
            {
                SafeInvoke(() =>
                {
                    if (!_settings.IsPaused && DateTime.UtcNow >= _nextChangeUtc)
                    {
                        TriggerNextWallpaperAsync(false);
                    }
                });
            }
        }

        public void ShowMainWindow()
        {
            _allowVisible = true;
            ShowInTaskbar = true;
            if (!Visible)
            {
                Show();
            }
            if (WindowState == FormWindowState.Minimized)
            {
                WindowState = FormWindowState.Normal;
            }
            Activate();
            BringToFront();
            RefreshCurrentPreview();
        }

        private void ExitApplication()
        {
            _isExiting = true;
            if (_tickTimer != null)
            {
                _tickTimer.Stop();
                _tickTimer.Dispose();
            }
            if (_trayIcon != null)
            {
                _trayIcon.Visible = false;
                _trayIcon.Dispose();
            }
            SystemEvents.PowerModeChanged -= OnPowerModeChanged;
            if (_musicPanel != null) _musicPanel.DisposeAudio();
            if (_previewImage != null) _previewImage.Dispose();
            if (_appIcon != null) _appIcon.Dispose();
            Application.Exit();
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            if (!_isExiting && e.CloseReason == CloseReason.UserClosing)
            {
                e.Cancel = true;
                Hide();
                ShowInTaskbar = false;
                if (_settings.ShowNotifications && _trayIcon != null)
                {
                    _trayIcon.ShowBalloonTip(1800, "Still running in background", "WallpaperFlow stays in the system tray to change your wallpaper automatically.", ToolTipIcon.Info);
                }
                return;
            }
            base.OnFormClosing(e);
        }

        private void SafeInvoke(Action action)
        {
            if (_isExiting || IsDisposed || !IsHandleCreated) return;
            try
            {
                BeginInvoke(action);
            }
            catch
            {
                // Form disposed during shutdown
            }
        }
    }
}
