using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.IO;
using System.Threading;
using System.Windows.Forms;
using System.Windows.Media;

namespace WallpaperFlow
{
    public class RoundedPanel : Panel
    {
        public int CornerRadius { get; set; }
        public System.Drawing.Color BorderColor { get; set; }
        public System.Drawing.Color FillColor { get; set; }

        public RoundedPanel()
        {
            CornerRadius = 14;
            BorderColor = System.Drawing.Color.FromArgb(95, 255, 255, 255);
            FillColor = System.Drawing.Color.FromArgb(32, 255, 255, 255);
            DoubleBuffered = true;
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.UserPaint | ControlStyles.ResizeRedraw | ControlStyles.OptimizedDoubleBuffer | ControlStyles.SupportsTransparentBackColor, true);
            BackColor = System.Drawing.Color.Transparent;
        }

        protected override void OnPaintBackground(PaintEventArgs e)
        {
            if (Width <= 3 || Height <= 3) return;
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            System.Drawing.Color outer = (Parent != null && Parent.BackColor.A == 255) ? Parent.BackColor : System.Drawing.Color.FromArgb(12, 10, 28);
            using (SolidBrush bg = new SolidBrush(outer)) e.Graphics.FillRectangle(bg, ClientRectangle);

            // Soft frosted glass gradient sheen
            RectangleF rect = new RectangleF(0.5f, 0.5f, Width - 2f, Height - 2f);
            using (GraphicsPath path = IconHelper.CreateRoundedRect(rect, CornerRadius))
            using (System.Drawing.Drawing2D.LinearGradientBrush glass = new System.Drawing.Drawing2D.LinearGradientBrush(
                rect,
                System.Drawing.Color.FromArgb(52, 255, 255, 255),
                System.Drawing.Color.FromArgb(18, 120, 140, 255),
                LinearGradientMode.ForwardDiagonal))
            {
                e.Graphics.FillPath(glass, path);
            }
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            RectangleF rect = new RectangleF(0.5f, 0.5f, Width - 2f, Height - 2f);
            using (GraphicsPath path = IconHelper.CreateRoundedRect(rect, CornerRadius))
            {
                if (BorderColor.A > 0)
                {
                    using (System.Drawing.Pen pen = new System.Drawing.Pen(BorderColor, 1.4f)) e.Graphics.DrawPath(pen, path);
                }
                // Crisp specular top glass highlight line
                using (System.Drawing.Pen sheen = new System.Drawing.Pen(System.Drawing.Color.FromArgb(95, 255, 255, 255), 1.2f))
                {
                    e.Graphics.DrawLine(sheen, CornerRadius, 1.5f, Math.Max(CornerRadius, Width - CornerRadius), 1.5f);
                }
            }
        }
    }

    public class RoundedButton : Control
    {
        private bool _hover;
        private bool _pressed;

        public int CornerRadius { get; set; }
        public System.Drawing.Color NormalColor { get; set; }
        public System.Drawing.Color HoverColor { get; set; }
        public System.Drawing.Color PressColor { get; set; }
        public System.Drawing.Color BorderColor { get; set; }
        public bool IsActive { get; set; }
        public System.Drawing.Color ActiveColor { get; set; }

        public RoundedButton()
        {
            CornerRadius = 9;
            NormalColor = System.Drawing.Color.FromArgb(40, 31, 77);
            HoverColor = System.Drawing.Color.FromArgb(56, 43, 108);
            PressColor = System.Drawing.Color.FromArgb(24, 18, 48);
            BorderColor = System.Drawing.Color.FromArgb(108, 88, 184);
            ActiveColor = System.Drawing.Color.FromArgb(255, 79, 163);
            ForeColor = System.Drawing.Color.FromArgb(255, 248, 254);
            Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            Cursor = Cursors.Hand;
            SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.UserPaint | ControlStyles.ResizeRedraw | ControlStyles.OptimizedDoubleBuffer | ControlStyles.SupportsTransparentBackColor, true);
            BackColor = System.Drawing.Color.Transparent;
            Size = new Size(100, 34);
        }

        protected override void OnMouseEnter(EventArgs e) { _hover = true; Invalidate(); base.OnMouseEnter(e); }
        protected override void OnMouseLeave(EventArgs e) { _hover = false; _pressed = false; Invalidate(); base.OnMouseLeave(e); }
        protected override void OnMouseDown(MouseEventArgs e) { if (e.Button == MouseButtons.Left) { _pressed = true; Invalidate(); } base.OnMouseDown(e); }
        protected override void OnMouseUp(MouseEventArgs e) { _pressed = false; Invalidate(); base.OnMouseUp(e); }
        protected override void OnEnabledChanged(EventArgs e) { Cursor = Enabled ? Cursors.Hand : Cursors.Default; Invalidate(); base.OnEnabledChanged(e); }
        protected override void OnTextChanged(EventArgs e) { Invalidate(); base.OnTextChanged(e); }

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
            e.Graphics.TextRenderingHint = TextRenderingHint.ClearTypeGridFit;

            System.Drawing.Color fill = IsActive ? ActiveColor : NormalColor;
            if (!Enabled) fill = System.Drawing.Color.FromArgb(28, 22, 50);
            else if (_pressed) fill = IsActive ? System.Drawing.Color.FromArgb(215, 52, 132) : PressColor;
            else if (_hover) fill = IsActive ? System.Drawing.Color.FromArgb(255, 110, 184) : HoverColor;

            if (!_pressed)
            {
                RectangleF sh = new RectangleF(2.5f, 2.5f, Width - 3f, Height - 3f);
                using (GraphicsPath sp = IconHelper.CreateRoundedRect(sh, CornerRadius))
                using (SolidBrush sb = new SolidBrush(System.Drawing.Color.FromArgb(9, 6, 20))) e.Graphics.FillPath(sb, sp);
            }

            float shift = _pressed ? 1.5f : 0f;
            RectangleF rect = new RectangleF(0.5f + shift, 0.5f + shift, Width - 3.5f, Height - 3.5f);
            using (GraphicsPath path = IconHelper.CreateRoundedRect(rect, CornerRadius))
            {
                using (SolidBrush brush = new SolidBrush(fill)) e.Graphics.FillPath(brush, path);
                System.Drawing.Color outline = IsActive ? System.Drawing.Color.FromArgb(255, 214, 236) : BorderColor;
                if (outline.A > 0)
                {
                    using (System.Drawing.Pen pen = new System.Drawing.Pen(outline, 1.8f)) e.Graphics.DrawPath(pen, path);
                }
            }

            System.Drawing.Color textColor = Enabled ? ForeColor : System.Drawing.Color.FromArgb(120, 110, 150);
            TextFormatFlags flags = TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis;
            TextRenderer.DrawText(e.Graphics, Text, Font, ClientRectangle, textColor, flags);
        }
    }

    public class MainForm : Form
    {
        private readonly System.Drawing.Color _bgColor = System.Drawing.Color.FromArgb(12, 10, 28);
        private readonly System.Drawing.Color _cardColor = System.Drawing.Color.FromArgb(30, 26, 62);
        private readonly System.Drawing.Color _rowColor = System.Drawing.Color.FromArgb(36, 30, 74);
        private readonly System.Drawing.Color _inputBg = System.Drawing.Color.FromArgb(44, 36, 86);
        private readonly System.Drawing.Color _textPrimary = System.Drawing.Color.FromArgb(255, 255, 255);
        private readonly System.Drawing.Color _textSecondary = System.Drawing.Color.FromArgb(212, 206, 240);
        private readonly System.Drawing.Color _pink = System.Drawing.Color.FromArgb(255, 93, 177);
        private readonly System.Drawing.Color _cyan = System.Drawing.Color.FromArgb(75, 232, 255);
        private readonly System.Drawing.Color _mint = System.Drawing.Color.FromArgb(40, 210, 150);
        private readonly System.Drawing.Color _gold = System.Drawing.Color.FromArgb(255, 209, 102);

        private double _animPhase = 0.0;
        private System.Windows.Forms.Timer _animTimer;
        private Panel _visualizerPanel;

        private readonly AppSettings _settings;
        private readonly MusicTasteProfile _profile;
        private readonly MusicRecommender _recommender;
        private readonly MusicSources _sources;
        private readonly MediaPlayer _player;
        private readonly System.Windows.Forms.Timer _progressTimer;
        private readonly string _exePath;

        private Icon _appIcon;
        private NotifyIcon _trayIcon;
        private ContextMenuStrip _trayMenu;
        private ToolStripMenuItem _trayPlayItem;

        private bool _allowVisible;
        private bool _isExiting;
        private bool _isPlaying;
        private bool _isSeeking;
        private bool _isMuted;
        private int _savedVolume = 80;
        private int _searchToken;
        private int _playToken;
        private int _activeTab;
        private string _activeLang = "All";
        private string _activeCatId = "all";
        private string _activeLibView = "Liked"; // Liked, Local, Recent, or playlist:{id}
        private DateTime _sleepEndUtc = DateTime.MinValue;

        private List<MusicTrack> _currentPool = new List<MusicTrack>();
        private readonly List<MusicTrack> _upNextQueue = new List<MusicTrack>();
        private readonly List<MusicTrack> _playHistory = new List<MusicTrack>();
        private readonly List<Image> _loadedArt = new List<Image>();
        private MusicTrack _currentTrack;

        // Header tabs
        private RoundedButton[] _tabButtons;
        private Label _sleepBadge;

        // Pages
        private Panel _pageDiscover;
        private Panel _pageLibrary;
        private Panel _pageQueue;
        private Panel _pageSettings;

        // Discover controls
        private TextBox _txtSearch;
        private readonly List<RoundedButton> _langBtns = new List<RoundedButton>();
        private readonly List<RoundedButton> _catBtns = new List<RoundedButton>();
        private Label _lblDiscoverStatus;
        private FlowLayoutPanel _discoverList;

        // Library controls
        private FlowLayoutPanel _libNavBar;
        private Label _lblLibStatus;
        private FlowLayoutPanel _libList;

        // Queue controls
        private Label _lblQueueStatus;
        private FlowLayoutPanel _queueList;

        // Settings controls
        private ComboBox _cmbSleep;
        private ComboBox _cmbSpeed;
        private TextBox _txtJamendoKey;
        private CheckBox _chkSmartRadio;
        private CheckBox _chkAutoStart;
        private CheckBox _chkMinToTray;

        // Now Playing deck
        private PictureBox _pbNowArt;
        private Label _lblNowTitle;
        private Label _lblNowArtist;
        private Label _lblElapsed;
        private Label _lblTotal;
        private TrackBar _seekBar;
        private TrackBar _volumeBar;
        private RoundedButton _btnShuffle;
        private RoundedButton _btnPlayPause;
        private RoundedButton _btnRepeat;
        private RoundedButton _btnLikeNow;
        private RoundedButton _btnSaveNow;
        private RoundedButton _btnMute;
        private Label _lblNowStatus;

        public MainForm(AppSettings settings, bool startInBackground)
        {
            _settings = settings;
            _exePath = Application.ExecutablePath;
            _allowVisible = !startInBackground;

            _profile = MusicTasteProfile.Load();
            _recommender = new MusicRecommender(_profile);
            _sources = new MusicSources();
            _sources.JamendoClientId = _profile.JamendoClientId;
            _savedVolume = _profile.VolumePercent;

            _player = new MediaPlayer();
            _player.Volume = _profile.VolumePercent / 100.0;
            try { _player.SpeedRatio = _profile.PlaybackSpeed; } catch { }
            _player.MediaOpened += OnMediaOpened;
            _player.MediaEnded += OnMediaEnded;
            _player.MediaFailed += OnMediaFailed;

            _progressTimer = new System.Windows.Forms.Timer();
            _progressTimer.Interval = 500;
            _progressTimer.Tick += OnProgressTick;

            _animTimer = new System.Windows.Forms.Timer();
            _animTimer.Interval = 55;
            _animTimer.Tick += (s, e) =>
            {
                _animPhase += 0.14;
                if (Visible && WindowState != FormWindowState.Minimized)
                {
                    Invalidate(new Rectangle(0, 0, Width, 74));
                    if (_visualizerPanel != null && _isPlaying) _visualizerPanel.Invalidate();
                }
            };
            _animTimer.Start();

            InitializeWindow();
            BuildUi();
            BuildTrayIcon();
            SwitchTab(0);
            LoadDiscover(_activeLang, string.Empty);

            CheckForUpdateSilently(startInBackground);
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
            if (ClientRectangle.Width <= 0 || ClientRectangle.Height <= 0) return;
            Graphics g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            using (System.Drawing.Drawing2D.LinearGradientBrush baseBg = new System.Drawing.Drawing2D.LinearGradientBrush(
                ClientRectangle, System.Drawing.Color.FromArgb(10, 8, 26), System.Drawing.Color.FromArgb(18, 12, 46), LinearGradientMode.ForwardDiagonal))
            {
                g.FillRectangle(baseBg, ClientRectangle);
            }
            // Animated glowing aurora orbs
            float x1 = (float)(Width * (0.20 + 0.16 * Math.Sin(_animPhase * 0.35)));
            float y1 = (float)(32 + 12 * Math.Cos(_animPhase * 0.25));
            using (SolidBrush orb1 = new SolidBrush(System.Drawing.Color.FromArgb(65, 255, 79, 163)))
                g.FillEllipse(orb1, x1 - 160, y1 - 80, 320, 160);

            float x2 = (float)(Width * (0.78 + 0.14 * Math.Cos(_animPhase * 0.30)));
            float y2 = (float)(38 + 10 * Math.Sin(_animPhase * 0.28));
            using (SolidBrush orb2 = new SolidBrush(System.Drawing.Color.FromArgb(55, 56, 232, 255)))
                g.FillEllipse(orb2, x2 - 150, y2 - 80, 300, 160);

            using (System.Drawing.Pen div = new System.Drawing.Pen(System.Drawing.Color.FromArgb(90, 255, 255, 255), 1.2f))
                g.DrawLine(div, 0, 68, Width, 68);
        }

        protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
        {
            if (!(ActiveControl is TextBox))
            {
                if (keyData == Keys.Space) { TogglePlayPause(); return true; }
                if (keyData == (Keys.Control | Keys.Right)) { PlayNext(true); return true; }
                if (keyData == (Keys.Control | Keys.Left)) { PlayPrevious(); return true; }
                if (keyData == Keys.Right) { SeekBySeconds(5); return true; }
                if (keyData == Keys.Left) { SeekBySeconds(-5); return true; }
                if (keyData == (Keys.Control | Keys.M)) { ToggleMute(); return true; }
            }
            return base.ProcessCmdKey(ref msg, keyData);
        }

        private void InitializeWindow()
        {
            Text = "★ WallpaperFlow Music — 2D Anime Music Player";
            Size = new Size(920, 710);
            StartPosition = FormStartPosition.CenterScreen;
            FormBorderStyle = FormBorderStyle.FixedSingle;
            MaximizeBox = false;
            BackColor = _bgColor;
            ForeColor = _textPrimary;
            Font = new Font("Segoe UI", 9f, FontStyle.Regular);
            DoubleBuffered = true;
            _appIcon = IconHelper.CreateAppIcon(64);
            Icon = _appIcon;
        }

        private void BuildUi()
        {
            // Header
            PictureBox logo = new PictureBox();
            logo.Location = new Point(20, 14);
            logo.Size = new Size(40, 40);
            logo.Image = IconHelper.DrawIconBitmap(64);
            logo.SizeMode = PictureBoxSizeMode.Zoom;
            Controls.Add(logo);

            Label title = new Label();
            title.Text = "★ WallpaperFlow";
            title.Font = new Font("Segoe UI", 15f, FontStyle.Bold);
            title.ForeColor = _textPrimary;
            title.AutoSize = true;
            title.Location = new Point(68, 10);
            Controls.Add(title);

            Label sub = new Label();
            sub.Text = string.Format("✦ Real Music Player v{0}", AppUpdater.CurrentVersion);
            sub.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            sub.ForeColor = _pink;
            sub.AutoSize = true;
            sub.Location = new Point(70, 38);
            Controls.Add(sub);

            string[] tabNames = new string[] { "♪ Discover", "♥ Library", "☰ Queue", "⚙ Settings" };
            _tabButtons = new RoundedButton[tabNames.Length];
            int tx = 285;
            for (int i = 0; i < tabNames.Length; i++)
            {
                int idx = i;
                RoundedButton tb = new RoundedButton();
                tb.Text = tabNames[i];
                tb.Location = new Point(tx, 16);
                tb.Size = new Size(106, 36);
                tb.CornerRadius = 10;
                tb.ActiveColor = i == 0 ? _mint : i == 1 ? _pink : _cyan;
                tb.Click += (s, e) => SwitchTab(idx);
                Controls.Add(tb);
                _tabButtons[i] = tb;
                tx += 112;
            }

            _sleepBadge = new Label();
            _sleepBadge.Text = "320K HQ • Ad-Free";
            _sleepBadge.Font = new Font("Segoe UI", 8.25f, FontStyle.Bold);
            _sleepBadge.ForeColor = _cyan;
            _sleepBadge.Location = new Point(734, 24);
            _sleepBadge.Size = new Size(156, 22);
            _sleepBadge.TextAlign = ContentAlignment.MiddleRight;
            Controls.Add(_sleepBadge);

            // Pages container area: y=76, h=474, w=866
            _pageDiscover = new Panel { Location = new Point(20, 76), Size = new Size(866, 474), BackColor = _bgColor };
            _pageLibrary = new Panel { Location = new Point(20, 76), Size = new Size(866, 474), BackColor = _bgColor, Visible = false };
            _pageQueue = new Panel { Location = new Point(20, 76), Size = new Size(866, 474), BackColor = _bgColor, Visible = false };
            _pageSettings = new Panel { Location = new Point(20, 76), Size = new Size(866, 474), BackColor = _bgColor, Visible = false };
            Controls.Add(_pageDiscover);
            Controls.Add(_pageLibrary);
            Controls.Add(_pageQueue);
            Controls.Add(_pageSettings);

            BuildDiscoverPage();
            BuildLibraryPage();
            BuildQueuePage();
            BuildSettingsPage();
            BuildNowPlayingDeck();
        }

        private void BuildDiscoverPage()
        {
            RoundedPanel top = new RoundedPanel { Location = new Point(0, 0), Size = new Size(866, 132), FillColor = _cardColor };
            _pageDiscover.Controls.Add(top);

            _txtSearch = new TextBox
            {
                Location = new Point(14, 14),
                Size = new Size(572, 28),
                Font = new Font("Segoe UI", 10.25f),
                BackColor = _inputBg,
                ForeColor = _textPrimary,
                BorderStyle = BorderStyle.FixedSingle
            };
            _txtSearch.KeyDown += (s, e) =>
            {
                if (e.KeyCode == Keys.Enter) { e.SuppressKeyPress = true; LoadDiscover(_activeLang, _txtSearch.Text.Trim()); }
            };
            top.Controls.Add(_txtSearch);

            RoundedButton btnSearch = new RoundedButton { Text = "Search Songs", IsActive = true, ActiveColor = _mint, Location = new Point(594, 12), Size = new Size(126, 32) };
            btnSearch.Click += (s, e) => LoadDiscover(_activeLang, _txtSearch.Text.Trim());
            top.Controls.Add(btnSearch);

            RoundedButton btnAddAll = new RoundedButton { Text = "+ Queue All", Location = new Point(726, 12), Size = new Size(124, 32) };
            btnAddAll.Click += (s, e) =>
            {
                foreach (MusicTrack t in _currentPool) _upNextQueue.Add(t);
                _lblNowStatus.Text = string.Format("Added {0} songs to Queue!", _currentPool.Count);
            };
            top.Controls.Add(btnAddAll);

            string[] langs = new string[] { "All", "Hindi", "English", "Punjabi", "Gujarati" };
            int lx = 14;
            foreach (string lang in langs)
            {
                string captured = lang;
                RoundedButton lb = new RoundedButton
                {
                    Text = lang,
                    Tag = lang,
                    Size = new Size(lang == "Gujarati" ? 82 : lang == "All" ? 56 : 74, 28),
                    Location = new Point(lx, 52),
                    ActiveColor = _mint,
                    Font = new Font("Segoe UI", 8.5f, FontStyle.Bold)
                };
                lb.Click += (s, e) => { _activeLang = captured; HighlightLangs(); LoadDiscover(_activeLang, _txtSearch.Text.Trim()); };
                top.Controls.Add(lb);
                _langBtns.Add(lb);
                lx += lb.Width + 6;
            }
            HighlightLangs();

            Label tip = new Label
            {
                Text = "✦ Typo-smart search (e.g. ksariya → Kesariya)",
                ForeColor = _textSecondary,
                BackColor = _cardColor,
                Font = new Font("Segoe UI", 8f, FontStyle.Bold),
                Location = new Point(490, 58),
                Size = new Size(360, 18),
                TextAlign = ContentAlignment.MiddleRight
            };
            top.Controls.Add(tip);

            FlowLayoutPanel catRow = new FlowLayoutPanel
            {
                Location = new Point(12, 86),
                Size = new Size(840, 38),
                BackColor = _cardColor,
                WrapContents = false,
                AutoScroll = true
            };
            top.Controls.Add(catRow);

            foreach (MusicCategory cat in MusicCategory.GetAll())
            {
                MusicCategory captured = cat;
                RoundedButton cb = new RoundedButton
                {
                    Text = cat.DisplayName,
                    Tag = cat.Id,
                    Font = new Font("Segoe UI", 8f, FontStyle.Bold),
                    CornerRadius = 8,
                    Margin = new Padding(0, 2, 5, 0),
                    ActiveColor = _pink
                };
                cb.Size = new Size(Math.Max(60, TextRenderer.MeasureText(cat.DisplayName, cb.Font).Width + 18), 26);
                cb.Click += (s, e) => { _activeCatId = captured.Id; _txtSearch.Text = string.Empty; HighlightCats(); LoadDiscover(_activeLang, string.Empty); };
                catRow.Controls.Add(cb);
                _catBtns.Add(cb);
            }
            HighlightCats();

            _lblDiscoverStatus = new Label
            {
                Text = "Loading full-length Hindi, Punjabi, Gujarati & English songs...",
                ForeColor = _textSecondary,
                Location = new Point(4, 138),
                Size = new Size(858, 20),
                AutoEllipsis = true
            };
            _pageDiscover.Controls.Add(_lblDiscoverStatus);

            _discoverList = new FlowLayoutPanel
            {
                Location = new Point(0, 160),
                Size = new Size(866, 312),
                BackColor = _bgColor,
                FlowDirection = FlowDirection.TopDown,
                WrapContents = false,
                AutoScroll = true
            };
            _pageDiscover.Controls.Add(_discoverList);
        }

        private void BuildLibraryPage()
        {
            RoundedPanel top = new RoundedPanel { Location = new Point(0, 0), Size = new Size(866, 62), FillColor = _cardColor };
            _pageLibrary.Controls.Add(top);

            _libNavBar = new FlowLayoutPanel
            {
                Location = new Point(12, 12),
                Size = new Size(692, 38),
                BackColor = _cardColor,
                WrapContents = false,
                AutoScroll = true
            };
            top.Controls.Add(_libNavBar);

            RoundedButton btnNewPl = new RoundedButton { Text = "+ New Playlist", IsActive = true, ActiveColor = _pink, Location = new Point(712, 13), Size = new Size(140, 32) };
            btnNewPl.Click += (s, e) => CreatePlaylistDialog();
            top.Controls.Add(btnNewPl);

            _lblLibStatus = new Label
            {
                Text = "Your liked songs, playlists, local MP3s (call recordings strictly blocked), and recently played.",
                ForeColor = _textSecondary,
                Location = new Point(4, 68),
                Size = new Size(858, 20),
                AutoEllipsis = true
            };
            _pageLibrary.Controls.Add(_lblLibStatus);

            _libList = new FlowLayoutPanel
            {
                Location = new Point(0, 92),
                Size = new Size(866, 380),
                BackColor = _bgColor,
                FlowDirection = FlowDirection.TopDown,
                WrapContents = false,
                AutoScroll = true
            };
            _pageLibrary.Controls.Add(_libList);
        }

        private void BuildQueuePage()
        {
            RoundedPanel top = new RoundedPanel { Location = new Point(0, 0), Size = new Size(866, 58), FillColor = _cardColor };
            _pageQueue.Controls.Add(top);

            _lblQueueStatus = new Label
            {
                Text = "Up Next Queue — add songs using '+Q' from Discover or Library.",
                ForeColor = _textPrimary,
                BackColor = _cardColor,
                Font = new Font("Segoe UI", 9.5f, FontStyle.Bold),
                Location = new Point(16, 17),
                Size = new Size(640, 22)
            };
            top.Controls.Add(_lblQueueStatus);

            RoundedButton btnClear = new RoundedButton { Text = "Clear Queue", Location = new Point(716, 12), Size = new Size(134, 32) };
            btnClear.Click += (s, e) => { _upNextQueue.Clear(); RenderQueue(); };
            top.Controls.Add(btnClear);

            _queueList = new FlowLayoutPanel
            {
                Location = new Point(0, 68),
                Size = new Size(866, 404),
                BackColor = _bgColor,
                FlowDirection = FlowDirection.TopDown,
                WrapContents = false,
                AutoScroll = true
            };
            _pageQueue.Controls.Add(_queueList);
        }

        private void BuildSettingsPage()
        {
            RoundedPanel card1 = new RoundedPanel { Location = new Point(0, 0), Size = new Size(424, 210), FillColor = _cardColor };
            _pageSettings.Controls.Add(card1);

            AddSectionLabel(card1, "PLAYBACK & SLEEP TIMER", 16, 14);

            Label lSleep = new Label { Text = "Sleep Timer:", ForeColor = _textSecondary, BackColor = _cardColor, Location = new Point(16, 48), AutoSize = true };
            card1.Controls.Add(lSleep);
            _cmbSleep = new ComboBox { DropDownStyle = ComboBoxStyle.DropDownList, BackColor = _inputBg, ForeColor = _textPrimary, FlatStyle = FlatStyle.Flat, Location = new Point(140, 44), Size = new Size(150, 25) };
            _cmbSleep.Items.AddRange(new object[] { "Off", "5 minutes", "15 minutes", "30 minutes", "45 minutes", "60 minutes" });
            _cmbSleep.SelectedIndex = 0;
            _cmbSleep.SelectedIndexChanged += (s, e) => ApplySleepTimer(_cmbSleep.SelectedIndex);
            card1.Controls.Add(_cmbSleep);

            Label lSpeed = new Label { Text = "Playback Speed:", ForeColor = _textSecondary, BackColor = _cardColor, Location = new Point(16, 88), AutoSize = true };
            card1.Controls.Add(lSpeed);
            _cmbSpeed = new ComboBox { DropDownStyle = ComboBoxStyle.DropDownList, BackColor = _inputBg, ForeColor = _textPrimary, FlatStyle = FlatStyle.Flat, Location = new Point(140, 84), Size = new Size(150, 25) };
            _cmbSpeed.Items.AddRange(new object[] { "0.75×", "1.0× (Normal)", "1.25×", "1.5×", "2.0×" });
            _cmbSpeed.SelectedIndex = SpeedToIndex(_profile.PlaybackSpeed);
            _cmbSpeed.SelectedIndexChanged += (s, e) =>
            {
                double[] speeds = new double[] { 0.75, 1.0, 1.25, 1.5, 2.0 };
                _profile.PlaybackSpeed = speeds[Math.Max(0, _cmbSpeed.SelectedIndex)];
                _profile.Save();
                try { _player.SpeedRatio = _profile.PlaybackSpeed; } catch { }
                _lblNowStatus.Text = string.Format("Playback speed: {0}×", _profile.PlaybackSpeed);
            };
            card1.Controls.Add(_cmbSpeed);

            _chkSmartRadio = new CheckBox { Text = "Smart Radio auto-queue (Spotify-style scoring)", Checked = _profile.SmartRadioEnabled, ForeColor = _textPrimary, BackColor = _cardColor, Location = new Point(16, 128), AutoSize = true };
            _chkSmartRadio.CheckedChanged += (s, e) => { _profile.SmartRadioEnabled = _chkSmartRadio.Checked; _profile.Save(); };
            card1.Controls.Add(_chkSmartRadio);

            Label shortcuts = new Label
            {
                Text = "Keys: Space=Play/Pause • Ctrl+←/→=Prev/Next • ←/→=Seek ±5s • Ctrl+M=Mute",
                ForeColor = _textSecondary,
                BackColor = _cardColor,
                Font = new Font("Segoe UI", 7.75f),
                Location = new Point(16, 166),
                Size = new Size(390, 26)
            };
            card1.Controls.Add(shortcuts);

            RoundedPanel card2 = new RoundedPanel { Location = new Point(442, 0), Size = new Size(424, 210), FillColor = _cardColor };
            _pageSettings.Controls.Add(card2);

            AddSectionLabel(card2, "HQ MUSIC SOURCES & PRIVACY", 16, 14);
            Label srcInfo = new Label
            {
                Text = "Active: Audius (320K HQ MP3) • Internet Archive • Local My Files\r\nPrivacy: Call recordings, voice memos & WhatsApp notes blocked.\r\n\r\nOptional Jamendo Client ID (developer.jamendo.com):",
                ForeColor = _textSecondary,
                BackColor = _cardColor,
                Location = new Point(16, 44),
                Size = new Size(390, 68)
            };
            card2.Controls.Add(srcInfo);

            _txtJamendoKey = new TextBox { Text = _profile.JamendoClientId, BackColor = _inputBg, ForeColor = _textPrimary, BorderStyle = BorderStyle.FixedSingle, Location = new Point(16, 118), Size = new Size(388, 24) };
            card2.Controls.Add(_txtJamendoKey);

            RoundedButton btnSaveKey = new RoundedButton { Text = "Save Key", IsActive = true, ActiveColor = _mint, Location = new Point(16, 152), Size = new Size(124, 34) };
            btnSaveKey.Click += (s, e) => { _profile.JamendoClientId = _txtJamendoKey.Text.Trim(); _profile.Save(); _sources.JamendoClientId = _profile.JamendoClientId; _lblNowStatus.Text = "Music sources updated!"; };
            card2.Controls.Add(btnSaveKey);

            RoundedButton btnAddFolder = new RoundedButton { Text = "+ Add Music Folder", Location = new Point(150, 152), Size = new Size(156, 34) };
            btnAddFolder.Click += (s, e) => AddLocalMusicFolder();
            card2.Controls.Add(btnAddFolder);

            RoundedPanel card3 = new RoundedPanel { Location = new Point(0, 226), Size = new Size(866, 130), FillColor = _cardColor };
            _pageSettings.Controls.Add(card3);

            AddSectionLabel(card3, "APP & ONLINE UPDATES", 16, 14);
            _chkMinToTray = new CheckBox { Text = "Keep playing in system tray when closing window", Checked = _settings.MinimizeToTray, ForeColor = _textPrimary, BackColor = _cardColor, Location = new Point(16, 46), AutoSize = true };
            _chkMinToTray.CheckedChanged += (s, e) => { _settings.MinimizeToTray = _chkMinToTray.Checked; _settings.Save(); };
            card3.Controls.Add(_chkMinToTray);

            _chkAutoStart = new CheckBox { Text = "Start WallpaperFlow Music automatically with Windows", Checked = _settings.AutoStartWithWindows, ForeColor = _textPrimary, BackColor = _cardColor, Location = new Point(16, 76), AutoSize = true };
            _chkAutoStart.CheckedChanged += (s, e) => { _settings.AutoStartWithWindows = _chkAutoStart.Checked; _settings.Save(); NativeMethods.SetAutoStart(_settings.AutoStartWithWindows, _exePath); };
            card3.Controls.Add(_chkAutoStart);

            RoundedButton btnUpdate = new RoundedButton { Text = "↻  Check Online Update (v" + AppUpdater.CurrentVersion + ")", IsActive = true, ActiveColor = _pink, Location = new Point(594, 52), Size = new Size(252, 40) };
            btnUpdate.Click += (s, e) => OpenUpdateDialog();
            card3.Controls.Add(btnUpdate);
        }

        private void BuildNowPlayingDeck()
        {
            RoundedPanel deck = new RoundedPanel { Location = new Point(20, 558), Size = new Size(866, 102), FillColor = _cardColor, BorderColor = _pink };
            Controls.Add(deck);

            _pbNowArt = new PictureBox { Location = new Point(12, 16), Size = new Size(68, 68), BackColor = System.Drawing.Color.FromArgb(9, 6, 20), SizeMode = PictureBoxSizeMode.Zoom };
            deck.Controls.Add(_pbNowArt);

            _lblNowTitle = new Label { Text = "Nothing playing yet", Font = new Font("Segoe UI", 10.5f, FontStyle.Bold), ForeColor = _textPrimary, BackColor = _cardColor, Location = new Point(90, 14), Size = new Size(240, 22), AutoEllipsis = true };
            deck.Controls.Add(_lblNowTitle);

            _lblNowArtist = new Label { Text = "Pick any song to start playing", Font = new Font("Segoe UI", 8.25f), ForeColor = _textSecondary, BackColor = _cardColor, Location = new Point(90, 36), Size = new Size(240, 18), AutoEllipsis = true };
            deck.Controls.Add(_lblNowArtist);

            _btnLikeNow = new RoundedButton { Text = "♡", Location = new Point(90, 60), Size = new Size(38, 28), CornerRadius = 7, ActiveColor = _pink };
            _btnLikeNow.Click += (s, e) =>
            {
                if (_currentTrack == null) return;
                bool liked = _recommender.ToggleLike(_currentTrack);
                _btnLikeNow.Text = liked ? "♥" : "♡";
                _btnLikeNow.IsActive = liked;
                _btnLikeNow.Invalidate();
            };
            deck.Controls.Add(_btnLikeNow);

            _btnSaveNow = new RoundedButton { Text = "↓ Save", Location = new Point(134, 60), Size = new Size(68, 28), CornerRadius = 7, Font = new Font("Segoe UI", 8f, FontStyle.Bold) };
            _btnSaveNow.Click += (s, e) => { if (_currentTrack != null) DownloadTrackAsync(_currentTrack, _btnSaveNow); };
            deck.Controls.Add(_btnSaveNow);

            RoundedButton btnPlNow = new RoundedButton { Text = "+ PL", Location = new Point(208, 60), Size = new Size(56, 28), CornerRadius = 7, Font = new Font("Segoe UI", 8f, FontStyle.Bold) };
            btnPlNow.Click += (s, e) => { if (_currentTrack != null) ShowAddToPlaylistDialog(_currentTrack); };
            deck.Controls.Add(btnPlNow);

            // Center transport
            _btnShuffle = new RoundedButton { Text = "Shuf", IsActive = _profile.ShuffleEnabled, ActiveColor = _cyan, Location = new Point(352, 14), Size = new Size(56, 30), Font = new Font("Segoe UI", 8f, FontStyle.Bold) };
            _btnShuffle.Click += (s, e) => { _profile.ShuffleEnabled = !_profile.ShuffleEnabled; _profile.Save(); _btnShuffle.IsActive = _profile.ShuffleEnabled; _btnShuffle.Invalidate(); };
            deck.Controls.Add(_btnShuffle);

            RoundedButton btnPrev = new RoundedButton { Text = "⏮", Location = new Point(416, 12), Size = new Size(44, 34), CornerRadius = 17 };
            btnPrev.Click += (s, e) => PlayPrevious();
            deck.Controls.Add(btnPrev);

            _btnPlayPause = new RoundedButton { Text = "▶", IsActive = true, ActiveColor = _mint, Font = new Font("Segoe UI Symbol", 12f, FontStyle.Bold), Location = new Point(468, 8), Size = new Size(54, 42), CornerRadius = 21 };
            _btnPlayPause.Click += (s, e) => TogglePlayPause();
            deck.Controls.Add(_btnPlayPause);

            RoundedButton btnNext = new RoundedButton { Text = "⏭", Location = new Point(530, 12), Size = new Size(44, 34), CornerRadius = 17 };
            btnNext.Click += (s, e) => PlayNext(true);
            deck.Controls.Add(btnNext);

            _btnRepeat = new RoundedButton { Location = new Point(582, 14), Size = new Size(64, 30), Font = new Font("Segoe UI", 8f, FontStyle.Bold), ActiveColor = _mint };
            _btnRepeat.Click += (s, e) => { _profile.RepeatMode = (_profile.RepeatMode + 1) % 3; _profile.Save(); UpdateRepeatButton(); };
            deck.Controls.Add(_btnRepeat);
            UpdateRepeatButton();

            _lblElapsed = new Label { Text = "0:00", ForeColor = _textSecondary, BackColor = _cardColor, Location = new Point(318, 61), Size = new Size(36, 18), TextAlign = ContentAlignment.MiddleRight, Font = new Font("Segoe UI", 7.75f) };
            deck.Controls.Add(_lblElapsed);

            _seekBar = new TrackBar { Location = new Point(356, 56), Size = new Size(276, 26), Minimum = 0, Maximum = 1000, TickStyle = TickStyle.None, BackColor = _cardColor };
            _seekBar.MouseDown += (s, e) => { _isSeeking = true; };
            _seekBar.MouseUp += (s, e) =>
            {
                _isSeeking = false;
                try { if (_player.NaturalDuration.HasTimeSpan) _player.Position = TimeSpan.FromSeconds((_seekBar.Value / 1000.0) * _player.NaturalDuration.TimeSpan.TotalSeconds); } catch { }
            };
            deck.Controls.Add(_seekBar);

            _lblTotal = new Label { Text = "0:00", ForeColor = _textSecondary, BackColor = _cardColor, Location = new Point(634, 61), Size = new Size(38, 18), Font = new Font("Segoe UI", 7.75f) };
            deck.Controls.Add(_lblTotal);

            _btnMute = new RoundedButton { Text = "Vol", Location = new Point(692, 14), Size = new Size(46, 26), CornerRadius = 7, Font = new Font("Segoe UI", 7.75f, FontStyle.Bold) };
            _btnMute.Click += (s, e) => ToggleMute();
            deck.Controls.Add(_btnMute);

            _volumeBar = new TrackBar { Location = new Point(740, 14), Size = new Size(112, 26), Minimum = 0, Maximum = 100, Value = _profile.VolumePercent, TickStyle = TickStyle.None, BackColor = _cardColor };
            _volumeBar.ValueChanged += (s, e) =>
            {
                _profile.VolumePercent = _volumeBar.Value;
                _player.Volume = _isMuted ? 0 : (_volumeBar.Value / 100.0);
                _profile.Save();
            };
            deck.Controls.Add(_volumeBar);

            _lblNowStatus = new Label { Text = "Ready • Glass Aurora Music", ForeColor = _cyan, BackColor = _cardColor, Location = new Point(682, 46), Size = new Size(124, 38), Font = new Font("Segoe UI", 7.75f), AutoEllipsis = true };
            deck.Controls.Add(_lblNowStatus);

            _visualizerPanel = new Panel { Location = new Point(808, 48), Size = new Size(46, 36), BackColor = _cardColor };
            _visualizerPanel.Paint += (s, e) =>
            {
                Graphics g = e.Graphics;
                g.SmoothingMode = SmoothingMode.AntiAlias;
                int bars = 6;
                float bw = 5f, gap = 2.8f;
                using (System.Drawing.Drawing2D.LinearGradientBrush br = new System.Drawing.Drawing2D.LinearGradientBrush(
                    new Rectangle(0, 0, 46, 36), _cyan, _pink, LinearGradientMode.Vertical))
                {
                    for (int i = 0; i < bars; i++)
                    {
                        double ratio = _isPlaying
                            ? (0.22 + 0.78 * (0.5 + 0.5 * Math.Sin(_animPhase * 1.45 + i * 1.1)))
                            : 0.18;
                        float bh = (float)Math.Max(bw, 34 * ratio);
                        float x = i * (bw + gap);
                        using (GraphicsPath bp = IconHelper.CreateRoundedRect(new RectangleF(x, 34 - bh, bw, bh), 2.5f))
                            g.FillPath(br, bp);
                    }
                }
            };
            deck.Controls.Add(_visualizerPanel);
        }

        private void BuildTrayIcon()
        {
            _trayMenu = new ContextMenuStrip();
            ToolStripMenuItem open = new ToolStripMenuItem("Open WallpaperFlow Music");
            open.Font = new Font(open.Font, FontStyle.Bold);
            open.Click += (s, e) => ShowMainWindow();
            _trayMenu.Items.Add(open);
            _trayMenu.Items.Add(new ToolStripSeparator());

            _trayPlayItem = new ToolStripMenuItem("Play / Pause");
            _trayPlayItem.Click += (s, e) => TogglePlayPause();
            _trayMenu.Items.Add(_trayPlayItem);

            ToolStripMenuItem next = new ToolStripMenuItem("Next Song");
            next.Click += (s, e) => PlayNext(true);
            _trayMenu.Items.Add(next);

            ToolStripMenuItem prev = new ToolStripMenuItem("Previous Song");
            prev.Click += (s, e) => PlayPrevious();
            _trayMenu.Items.Add(prev);

            _trayMenu.Items.Add(new ToolStripSeparator());
            ToolStripMenuItem upd = new ToolStripMenuItem("Check for Updates");
            upd.Click += (s, e) => { ShowMainWindow(); OpenUpdateDialog(); };
            _trayMenu.Items.Add(upd);

            ToolStripMenuItem exit = new ToolStripMenuItem("Exit");
            exit.Click += (s, e) => ExitApplication();
            _trayMenu.Items.Add(exit);

            _trayIcon = new NotifyIcon { Icon = _appIcon, Text = "WallpaperFlow Music", ContextMenuStrip = _trayMenu, Visible = true };
            _trayIcon.DoubleClick += (s, e) => ShowMainWindow();
        }

        private void SwitchTab(int idx)
        {
            _activeTab = idx;
            _pageDiscover.Visible = (idx == 0);
            _pageLibrary.Visible = (idx == 1);
            _pageQueue.Visible = (idx == 2);
            _pageSettings.Visible = (idx == 3);
            for (int i = 0; i < _tabButtons.Length; i++) { _tabButtons[i].IsActive = (i == idx); _tabButtons[i].Invalidate(); }
            if (idx == 1) { BuildLibraryNav(); RenderLibraryView(); }
            if (idx == 2) RenderQueue();
        }

        private void HighlightLangs() { foreach (RoundedButton b in _langBtns) { b.IsActive = string.Equals(b.Tag as string, _activeLang, StringComparison.OrdinalIgnoreCase); b.Invalidate(); } }
        private void HighlightCats() { foreach (RoundedButton b in _catBtns) { b.IsActive = string.Equals(b.Tag as string, _activeCatId, StringComparison.OrdinalIgnoreCase); b.Invalidate(); } }

        private void LoadDiscover(string lang, string query)
        {
            int token = Interlocked.Increment(ref _searchToken);
            string catId = _activeCatId;
            MusicCategory cat = MusicCategory.FindById(catId);
            ClearFlow(_discoverList);
            _lblDiscoverStatus.Text = string.Format("Loading {0} • {1} full-length songs...", lang, cat.DisplayName);

            ThreadPool.QueueUserWorkItem(state =>
            {
                List<MusicTrack> online = _sources.SearchOnline(query, lang, catId);
                string corrected = _sources.LastCorrectedQuery;
                if (!string.IsNullOrEmpty(query))
                {
                    MusicSources.RankByFuzzyRelevance(online, query, !string.IsNullOrEmpty(corrected) ? corrected : query);
                }
                else
                {
                    online = _recommender.RankTracks(online, _currentTrack);
                }

                SafeInvoke(() =>
                {
                    if (token != _searchToken) return;
                    _currentPool = online;
                    if (online.Count == 0)
                    {
                        _lblDiscoverStatus.Text = "No songs found — try another search or category.";
                        return;
                    }
                    int count = Math.Min(online.Count, 30);
                    _lblDiscoverStatus.Text = !string.IsNullOrEmpty(query) && !string.IsNullOrEmpty(corrected)
                        ? string.Format("Showing {0} full songs matching \"{1}\" (from \"{2}\")", count, corrected, query)
                        : string.Format("Showing {0} full-length HQ songs ({1} • {2})", count, lang, cat.DisplayName);
                    for (int i = 0; i < count; i++) AddTrackRow(_discoverList, online[i], token, null);
                });
            });
        }

        private void BuildLibraryNav()
        {
            _libNavBar.Controls.Clear();
            AddLibTabButton("♥ Liked", "Liked");
            AddLibTabButton("My Files", "Local");
            AddLibTabButton("Recent", "Recent");
            foreach (MusicPlaylist pl in _profile.Playlists)
            {
                AddLibTabButton("♫ " + pl.Name, "pl:" + pl.Id);
            }
        }

        private void AddLibTabButton(string label, string key)
        {
            RoundedButton b = new RoundedButton
            {
                Text = label,
                IsActive = string.Equals(_activeLibView, key, StringComparison.OrdinalIgnoreCase),
                ActiveColor = _pink,
                Font = new Font("Segoe UI", 8.25f, FontStyle.Bold),
                CornerRadius = 8,
                Margin = new Padding(0, 2, 6, 0)
            };
            b.Size = new Size(Math.Max(72, TextRenderer.MeasureText(label, b.Font).Width + 20), 30);
            b.Click += (s, e) => { _activeLibView = key; BuildLibraryNav(); RenderLibraryView(); };
            _libNavBar.Controls.Add(b);
        }

        private void RenderLibraryView()
        {
            int token = Interlocked.Increment(ref _searchToken);
            ClearFlow(_libList);

            if (_activeLibView == "Liked")
            {
                List<MusicTrack> tracks = new List<MusicTrack>(_profile.LikedTracksCache);
                _currentPool = tracks;
                _lblLibStatus.Text = string.Format("♥ Liked Songs ({0})", tracks.Count);
                foreach (MusicTrack t in tracks) AddTrackRow(_libList, t, token, null);
            }
            else if (_activeLibView == "Recent")
            {
                List<MusicTrack> tracks = new List<MusicTrack>(_profile.RecentTracksCache);
                _currentPool = tracks;
                _lblLibStatus.Text = string.Format("Recently Played ({0})", tracks.Count);
                foreach (MusicTrack t in tracks) AddTrackRow(_libList, t, token, null);
            }
            else if (_activeLibView == "Local")
            {
                _lblLibStatus.Text = "Scanning local music folders (call recordings strictly skipped)...";
                ThreadPool.QueueUserWorkItem(state =>
                {
                    List<MusicTrack> local = _sources.LoadLocalLibrary(_profile.LocalFolders);
                    SafeInvoke(() =>
                    {
                        if (token != _searchToken) return;
                        _currentPool = local;
                        _lblLibStatus.Text = local.Count == 0
                            ? "No local MP3/M4A files found — add a folder in Settings."
                            : string.Format("My Files ({0} songs • call recordings excluded)", local.Count);
                        foreach (MusicTrack t in local) AddTrackRow(_libList, t, token, null);
                    });
                });
            }
            else if (_activeLibView.StartsWith("pl:"))
            {
                string pid = _activeLibView.Substring(3);
                MusicPlaylist pl = _profile.Playlists.Find(p => p.Id == pid);
                if (pl == null) { _activeLibView = "Liked"; RenderLibraryView(); return; }
                _currentPool = new List<MusicTrack>(pl.Tracks);
                _lblLibStatus.Text = string.Format("Playlist \"{0}\" ({1} songs)", pl.Name, pl.Tracks.Count);

                RoundedButton btnDel = new RoundedButton { Text = "Delete Playlist \"" + pl.Name + "\"", Size = new Size(220, 28), Margin = new Padding(0, 0, 0, 8), ActiveColor = _pink };
                btnDel.Click += (s, e) =>
                {
                    _profile.Playlists.Remove(pl);
                    _profile.Save();
                    _activeLibView = "Liked";
                    BuildLibraryNav();
                    RenderLibraryView();
                };
                _libList.Controls.Add(btnDel);

                foreach (MusicTrack t in pl.Tracks) AddTrackRow(_libList, t, token, pl);
            }
        }

        private void RenderQueue()
        {
            int token = Interlocked.Increment(ref _searchToken);
            ClearFlow(_queueList);
            _lblQueueStatus.Text = string.Format("Up Next Queue ({0} songs) • Smart Radio: {1}", _upNextQueue.Count, _profile.SmartRadioEnabled ? "ON" : "OFF");

            for (int i = 0; i < _upNextQueue.Count; i++)
            {
                int idx = i;
                MusicTrack t = _upNextQueue[i];
                RoundedPanel row = new RoundedPanel { Size = new Size(842, 50), CornerRadius = 9, FillColor = _rowColor, BorderColor = System.Drawing.Color.FromArgb(90, 72, 160), Margin = new Padding(0, 0, 0, 6) };
                Label lbl = new Label { Text = string.Format("{0}.  {1} — {2}  ({3})", idx + 1, t.Title, t.Artist, t.GetBadgeText()), ForeColor = _textPrimary, BackColor = _rowColor, Font = new Font("Segoe UI", 9f, FontStyle.Bold), Location = new Point(12, 14), Size = new Size(660, 22), AutoEllipsis = true };
                row.Controls.Add(lbl);

                RoundedButton bp = new RoundedButton { Text = "▶ Play", IsActive = true, ActiveColor = _mint, Location = new Point(682, 10), Size = new Size(76, 28), CornerRadius = 7 };
                bp.Click += (s, e) => { _upNextQueue.RemoveAt(idx); PlayTrack(t, true); RenderQueue(); };
                row.Controls.Add(bp);

                RoundedButton br = new RoundedButton { Text = "✕", Location = new Point(766, 10), Size = new Size(62, 28), CornerRadius = 7 };
                br.Click += (s, e) => { _upNextQueue.RemoveAt(idx); RenderQueue(); };
                row.Controls.Add(br);
                _queueList.Controls.Add(row);
            }
        }

        private void AddTrackRow(FlowLayoutPanel host, MusicTrack track, int token, MusicPlaylist owningPlaylist)
        {
            RoundedPanel row = new RoundedPanel { Size = new Size(842, 56), CornerRadius = 9, FillColor = _rowColor, BorderColor = System.Drawing.Color.FromArgb(88, 70, 156), Margin = new Padding(0, 0, 0, 6) };

            PictureBox art = new PictureBox { Location = new Point(8, 8), Size = new Size(40, 40), BackColor = System.Drawing.Color.FromArgb(9, 6, 20), SizeMode = PictureBoxSizeMode.Zoom };
            row.Controls.Add(art);

            Label lTitle = new Label { Text = track.Title, Font = new Font("Segoe UI", 9.5f, FontStyle.Bold), ForeColor = _textPrimary, BackColor = _rowColor, Location = new Point(56, 8), Size = new Size(430, 20), AutoEllipsis = true };
            row.Controls.Add(lTitle);

            Label lSub = new Label { Text = string.Format("{0}  •  {1}  •  {2}", track.Artist, track.Language, track.GetBadgeText()), Font = new Font("Segoe UI", 7.85f), ForeColor = _cyan, BackColor = _rowColor, Location = new Point(56, 30), Size = new Size(430, 18), AutoEllipsis = true };
            row.Controls.Add(lSub);

            RoundedButton bPlay = new RoundedButton { Text = "▶ Play", IsActive = true, ActiveColor = _mint, Location = new Point(496, 13), Size = new Size(68, 28), CornerRadius = 7, Font = new Font("Segoe UI", 8f, FontStyle.Bold) };
            bPlay.Click += (s, e) => PlayTrack(track, true);
            row.Controls.Add(bPlay);

            RoundedButton bQ = new RoundedButton { Text = "+Q", Location = new Point(570, 13), Size = new Size(40, 28), CornerRadius = 7, Font = new Font("Segoe UI", 7.8f, FontStyle.Bold) };
            bQ.Click += (s, e) => { _upNextQueue.Add(track); _lblNowStatus.Text = "Added to Queue: " + track.Title; };
            row.Controls.Add(bQ);

            RoundedButton bPl = new RoundedButton { Text = owningPlaylist != null ? "−PL" : "+PL", Location = new Point(616, 13), Size = new Size(44, 28), CornerRadius = 7, Font = new Font("Segoe UI", 7.8f, FontStyle.Bold) };
            bPl.Click += (s, e) =>
            {
                if (owningPlaylist != null)
                {
                    owningPlaylist.Tracks.Remove(track);
                    _profile.Save();
                    RenderLibraryView();
                }
                else ShowAddToPlaylistDialog(track);
            };
            row.Controls.Add(bPl);

            RoundedButton bDl = new RoundedButton { Text = track.IsLocal ? "✓" : "↓", Enabled = !track.IsLocal, Location = new Point(666, 13), Size = new Size(34, 28), CornerRadius = 7, ActiveColor = _cyan };
            bDl.Click += (s, e) => DownloadTrackAsync(track, bDl);
            row.Controls.Add(bDl);

            bool liked = _recommender.IsLiked(track);
            RoundedButton bLike = new RoundedButton { Text = liked ? "♥" : "♡", IsActive = liked, ActiveColor = _pink, Location = new Point(706, 13), Size = new Size(34, 28), CornerRadius = 7 };
            bLike.Click += (s, e) =>
            {
                bool now = _recommender.ToggleLike(track);
                bLike.Text = now ? "♥" : "♡";
                bLike.IsActive = now;
                bLike.Invalidate();
            };
            row.Controls.Add(bLike);

            RoundedButton bSp = new RoundedButton { Text = "Spotify ↗", Location = new Point(746, 13), Size = new Size(84, 28), CornerRadius = 7, Font = new Font("Segoe UI", 7.75f, FontStyle.Bold) };
            bSp.Click += (s, e) => { try { Process.Start(track.GetSpotifySearchUrl()); } catch { } };
            row.Controls.Add(bSp);

            host.Controls.Add(row);

            if (!string.IsNullOrEmpty(track.ArtworkUrl))
            {
                string artUrl = track.ArtworkUrl;
                ThreadPool.QueueUserWorkItem(state =>
                {
                    if (token != _searchToken) return;
                    try
                    {
                        byte[] bytes = _sources.DownloadBytes(artUrl, 9000);
                        if (bytes == null || bytes.Length < 400) return;
                        using (MemoryStream ms = new MemoryStream(bytes))
                        using (Image raw = Image.FromStream(ms))
                        {
                            Bitmap copy = new Bitmap(raw);
                            SafeInvoke(() => { if (token != _searchToken || art.IsDisposed) { copy.Dispose(); return; } _loadedArt.Add(copy); art.Image = copy; });
                        }
                    }
                    catch { }
                });
            }
        }

        private void PlayTrack(MusicTrack track, bool pushHistory)
        {
            if (track == null || string.IsNullOrEmpty(track.StreamUrl)) return;
            if (pushHistory && _currentTrack != null && _currentTrack.Id != track.Id)
            {
                _playHistory.Add(_currentTrack);
                if (_playHistory.Count > 50) _playHistory.RemoveAt(0);
            }

            _currentTrack = track;
            _recommender.RecordPlayStart(track);
            _lblNowTitle.Text = track.Title;
            _lblNowArtist.Text = track.Artist + " • " + track.GetBadgeText();
            bool liked = _recommender.IsLiked(track);
            _btnLikeNow.Text = liked ? "♥" : "♡";
            _btnLikeNow.IsActive = liked;
            _btnLikeNow.Invalidate();
            _seekBar.Value = 0;
            _lblElapsed.Text = "0:00";
            _lblTotal.Text = track.DurationSeconds > 0 ? FormatTime(track.DurationSeconds) : "--:--";
            _pbNowArt.Image = null;

            if (!string.IsNullOrEmpty(track.ArtworkUrl))
            {
                string u = track.ArtworkUrl;
                ThreadPool.QueueUserWorkItem(state =>
                {
                    try
                    {
                        byte[] bytes = _sources.DownloadBytes(u, 9000);
                        if (bytes == null || bytes.Length < 400) return;
                        using (MemoryStream ms = new MemoryStream(bytes))
                        using (Image raw = Image.FromStream(ms))
                        {
                            Bitmap copy = new Bitmap(raw);
                            SafeInvoke(() => { if (_currentTrack == null || _currentTrack.ArtworkUrl != u) { copy.Dispose(); return; } _loadedArt.Add(copy); _pbNowArt.Image = copy; });
                        }
                    }
                    catch { }
                });
            }

            int myTok = Interlocked.Increment(ref _playToken);
            _progressTimer.Stop();
            _isPlaying = false;
            try { _player.Stop(); _player.Close(); } catch { }

            if (track.IsLocal) { StartLocalPlayback(track, track.StreamUrl); return; }

            _lblNowStatus.Text = "Buffering...";
            ThreadPool.QueueUserWorkItem(state =>
            {
                string cached = null;
                try
                {
                    cached = _sources.DownloadTrackToCache(track, pct => SafeInvoke(() => { if (myTok == _playToken) _lblNowStatus.Text = string.Format("Loading {0}%", pct); }), () => myTok != _playToken);
                }
                catch { }
                SafeInvoke(() =>
                {
                    if (myTok != _playToken) return;
                    if (string.IsNullOrEmpty(cached) || !File.Exists(cached)) { _lblNowStatus.Text = "Stream failed"; return; }
                    StartLocalPlayback(track, cached);
                });
            });
        }

        private void StartLocalPlayback(MusicTrack track, string path)
        {
            try
            {
                _player.Open(new Uri(Path.GetFullPath(path)));
                _player.Volume = _isMuted ? 0 : (_volumeBar.Value / 100.0);
                try { _player.SpeedRatio = _profile.PlaybackSpeed; } catch { }
                _player.Play();
                _isPlaying = true;
                _btnPlayPause.Text = "❚❚";
                _btnPlayPause.Invalidate();
                _progressTimer.Start();
                _lblNowStatus.Text = "Playing • " + track.Source;
            }
            catch (Exception ex) { _lblNowStatus.Text = "Error: " + ex.Message; }
        }

        private void TogglePlayPause()
        {
            if (_currentTrack == null) { if (_currentPool.Count > 0) PlayTrack(_currentPool[0], false); return; }
            if (_isPlaying) { _player.Pause(); _isPlaying = false; _btnPlayPause.Text = "▶"; _progressTimer.Stop(); }
            else { _player.Play(); _isPlaying = true; _btnPlayPause.Text = "❚❚"; _progressTimer.Start(); }
            _btnPlayPause.Invalidate();
        }

        private void ToggleMute()
        {
            _isMuted = !_isMuted;
            _btnMute.Text = _isMuted ? "Mute" : "Vol";
            _btnMute.IsActive = _isMuted;
            _btnMute.Invalidate();
            _player.Volume = _isMuted ? 0 : (_volumeBar.Value / 100.0);
        }

        private void SeekBySeconds(int delta)
        {
            try
            {
                if (_player.NaturalDuration.HasTimeSpan)
                {
                    double target = Math.Max(0, Math.Min(_player.NaturalDuration.TimeSpan.TotalSeconds, _player.Position.TotalSeconds + delta));
                    _player.Position = TimeSpan.FromSeconds(target);
                }
            }
            catch { }
        }

        private void PlayNext(bool userSkipped)
        {
            if (userSkipped && _currentTrack != null)
            {
                try
                {
                    double dur = _player.NaturalDuration.HasTimeSpan ? _player.NaturalDuration.TimeSpan.TotalSeconds : 60;
                    if (dur > 10 && _player.Position.TotalSeconds < Math.Min(25, dur * 0.25)) _recommender.RecordEarlySkip(_currentTrack);
                }
                catch { }
            }

            if (_profile.RepeatMode == 2 && !userSkipped && _currentTrack != null)
            {
                _player.Position = TimeSpan.Zero;
                _player.Play();
                return;
            }

            if (_upNextQueue.Count > 0)
            {
                MusicTrack queued = _upNextQueue[0];
                _upNextQueue.RemoveAt(0);
                PlayTrack(queued, true);
                if (_activeTab == 2) RenderQueue();
                return;
            }

            if (_currentPool.Count == 0) return;
            MusicTrack next;
            if (_profile.ShuffleEnabled)
            {
                Random r = new Random();
                next = _currentPool[r.Next(_currentPool.Count)];
            }
            else if (_profile.SmartRadioEnabled)
            {
                next = _recommender.PickNextTrack(_currentPool, _currentTrack, _activeLang);
            }
            else
            {
                int idx = _currentPool.FindIndex(t => _currentTrack != null && t.Id == _currentTrack.Id);
                next = _currentPool[(idx + 1) % _currentPool.Count];
            }
            if (next != null) PlayTrack(next, true);
        }

        private void PlayPrevious()
        {
            if (_playHistory.Count > 0)
            {
                MusicTrack prev = _playHistory[_playHistory.Count - 1];
                _playHistory.RemoveAt(_playHistory.Count - 1);
                PlayTrack(prev, false);
            }
            else { try { _player.Position = TimeSpan.Zero; } catch { } }
        }

        private void OnMediaOpened(object sender, EventArgs e)
        {
            if (_player.NaturalDuration.HasTimeSpan) _lblTotal.Text = FormatTime((int)_player.NaturalDuration.TimeSpan.TotalSeconds);
        }

        private void OnMediaEnded(object sender, EventArgs e)
        {
            if (_currentTrack != null) _recommender.RecordPlayCompleted(_currentTrack);
            if (_profile.RepeatMode == 0 && _upNextQueue.Count == 0)
            {
                _isPlaying = false;
                _btnPlayPause.Text = "▶";
                _btnPlayPause.Invalidate();
                _progressTimer.Stop();
                return;
            }
            PlayNext(false);
        }

        private void OnMediaFailed(object sender, ExceptionEventArgs e)
        {
            _isPlaying = false;
            _btnPlayPause.Text = "▶";
            _btnPlayPause.Invalidate();
            _progressTimer.Stop();
            _lblNowStatus.Text = "Playback error";
        }

        private void OnProgressTick(object sender, EventArgs e)
        {
            if (_sleepEndUtc != DateTime.MinValue)
            {
                TimeSpan rem = _sleepEndUtc - DateTime.UtcNow;
                if (rem.TotalSeconds <= 0)
                {
                    _sleepEndUtc = DateTime.MinValue;
                    _cmbSleep.SelectedIndex = 0;
                    _sleepBadge.Text = "320K HQ • Ad-Free";
                    if (_isPlaying) TogglePlayPause();
                    _lblNowStatus.Text = "Sleep timer paused music";
                }
                else
                {
                    _sleepBadge.Text = string.Format("Sleep {0}:{1:D2}", (int)rem.TotalMinutes, rem.Seconds);
                }
            }

            if (!_isPlaying || _isSeeking) return;
            try
            {
                double pos = _player.Position.TotalSeconds;
                _lblElapsed.Text = FormatTime((int)pos);
                if (_player.NaturalDuration.HasTimeSpan)
                {
                    double dur = _player.NaturalDuration.TimeSpan.TotalSeconds;
                    if (dur > 0) { _lblTotal.Text = FormatTime((int)dur); _seekBar.Value = (int)Math.Max(0, Math.Min(1000, (pos / dur) * 1000.0)); }
                }
            }
            catch { }
        }

        private void ApplySleepTimer(int idx)
        {
            int[] mins = new int[] { 0, 5, 15, 30, 45, 60 };
            int m = (idx >= 0 && idx < mins.Length) ? mins[idx] : 0;
            if (m <= 0) { _sleepEndUtc = DateTime.MinValue; _sleepBadge.Text = "320K HQ • Ad-Free"; }
            else { _sleepEndUtc = DateTime.UtcNow.AddMinutes(m); _lblNowStatus.Text = "Sleep timer: " + m + " min"; }
        }

        private void UpdateRepeatButton()
        {
            _btnRepeat.Text = _profile.RepeatMode == 2 ? "Rpt 1" : _profile.RepeatMode == 1 ? "Rpt All" : "Rpt Off";
            _btnRepeat.IsActive = _profile.RepeatMode != 0;
            _btnRepeat.Invalidate();
        }

        private void CreatePlaylistDialog()
        {
            Form d = new Form { Text = "New Playlist", Size = new Size(340, 150), StartPosition = FormStartPosition.CenterParent, FormBorderStyle = FormBorderStyle.FixedDialog, MaximizeBox = false, MinimizeBox = false, BackColor = _bgColor, ForeColor = _textPrimary };
            TextBox tb = new TextBox { Location = new Point(16, 20), Size = new Size(290, 26), BackColor = _inputBg, ForeColor = _textPrimary, BorderStyle = BorderStyle.FixedSingle, Text = "My Mix" };
            d.Controls.Add(tb);
            RoundedButton ok = new RoundedButton { Text = "Create Playlist", IsActive = true, ActiveColor = _pink, Location = new Point(16, 60), Size = new Size(140, 34) };
            ok.Click += (s, e) =>
            {
                string name = tb.Text.Trim();
                if (!string.IsNullOrEmpty(name))
                {
                    MusicPlaylist pl = new MusicPlaylist { Name = name };
                    _profile.Playlists.Add(pl);
                    _profile.Save();
                    _activeLibView = "pl:" + pl.Id;
                    BuildLibraryNav();
                    RenderLibraryView();
                }
                d.Close();
            };
            d.Controls.Add(ok);
            d.ShowDialog(this);
        }

        private void ShowAddToPlaylistDialog(MusicTrack track)
        {
            if (_profile.Playlists.Count == 0) { CreatePlaylistDialog(); return; }
            ContextMenuStrip menu = new ContextMenuStrip();
            foreach (MusicPlaylist pl in _profile.Playlists)
            {
                MusicPlaylist captured = pl;
                ToolStripMenuItem item = new ToolStripMenuItem("Add to: " + pl.Name);
                item.Click += (s, e) =>
                {
                    if (!captured.Tracks.Exists(t => t.Id == track.Id)) captured.Tracks.Add(track);
                    _profile.Save();
                    _lblNowStatus.Text = "Added to " + captured.Name;
                };
                menu.Items.Add(item);
            }
            menu.Show(Cursor.Position);
        }

        private void AddLocalMusicFolder()
        {
            using (FolderBrowserDialog fbd = new FolderBrowserDialog())
            {
                fbd.Description = "Select folder with your MP3/M4A/WAV songs";
                if (fbd.ShowDialog() == DialogResult.OK && !string.IsNullOrEmpty(fbd.SelectedPath))
                {
                    if (!_profile.LocalFolders.Contains(fbd.SelectedPath)) { _profile.LocalFolders.Add(fbd.SelectedPath); _profile.Save(); }
                    _activeLibView = "Local";
                    SwitchTab(1);
                }
            }
        }

        private void DownloadTrackAsync(MusicTrack track, RoundedButton btn)
        {
            btn.Enabled = false;
            btn.Text = "...";
            btn.Invalidate();
            ThreadPool.QueueUserWorkItem(state =>
            {
                string saved = null;
                try { saved = _sources.SaveTrackToDownloads(track, pct => SafeInvoke(() => _lblNowStatus.Text = string.Format("Saving {0}%", pct))); } catch { }
                SafeInvoke(() =>
                {
                    if (!string.IsNullOrEmpty(saved))
                    {
                        btn.Text = "✓"; btn.IsActive = true; btn.ActiveColor = _mint; btn.Invalidate();
                        _lblNowStatus.Text = "Saved to Music!";
                    }
                    else
                    {
                        btn.Enabled = true; btn.Text = "↓"; btn.Invalidate();
                        _lblNowStatus.Text = "Download failed";
                    }
                });
            });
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
                        if (backgroundLaunch && !Visible) { if (_trayIcon != null) _trayIcon.ShowBalloonTip(3500, "Update Available", "v" + info.LatestVersion + " is ready!", ToolTipIcon.Info); }
                        else OpenUpdateDialog();
                    });
                }
            });
        }

        private void OpenUpdateDialog()
        {
            Form dlg = new Form { Text = "Online Update — WallpaperFlow Music", Size = new Size(490, 240), StartPosition = FormStartPosition.CenterParent, FormBorderStyle = FormBorderStyle.FixedDialog, MaximizeBox = false, MinimizeBox = false, BackColor = _bgColor, ForeColor = _textPrimary };
            dlg.Controls.Add(new Label { Text = "Current version: v" + AppUpdater.CurrentVersion + " (in-place update, keeps all playlists & likes!)", Location = new Point(18, 16), Size = new Size(440, 20), Font = new Font("Segoe UI", 9f, FontStyle.Bold) });
            TextBox txtUrl = new TextBox { Location = new Point(18, 52), Size = new Size(436, 24), BackColor = _inputBg, ForeColor = _textPrimary, BorderStyle = BorderStyle.FixedSingle, Text = _settings.UpdateUrl };
            dlg.Controls.Add(txtUrl);
            Label lblState = new Label { Text = "Click Check Now to check GitHub Releases.", ForeColor = _cyan, Location = new Point(18, 90), Size = new Size(436, 50) };
            dlg.Controls.Add(lblState);
            RoundedButton bCheck = new RoundedButton { Text = "Check Now", IsActive = true, ActiveColor = _pink, Location = new Point(18, 152), Size = new Size(130, 34) };
            RoundedButton bInstall = new RoundedButton { Text = "Update & Restart", Enabled = false, ActiveColor = _mint, Location = new Point(158, 152), Size = new Size(160, 34) };
            dlg.Controls.Add(bCheck); dlg.Controls.Add(bInstall);
            UpdateInfo found = null;
            bCheck.Click += (s, e) =>
            {
                _settings.UpdateUrl = txtUrl.Text.Trim(); _settings.Save();
                bCheck.Enabled = false; lblState.Text = "Checking...";
                ThreadPool.QueueUserWorkItem(st =>
                {
                    UpdateInfo info = AppUpdater.CheckForUpdates(_settings.UpdateUrl);
                    if (!dlg.IsDisposed && dlg.IsHandleCreated) dlg.BeginInvoke(new Action(() =>
                    {
                        bCheck.Enabled = true; found = info;
                        lblState.Text = string.IsNullOrEmpty(info.ReleaseNotes) ? info.Message : info.Message + "\r\n" + info.ReleaseNotes;
                        bInstall.Enabled = info.HasUpdate; bInstall.IsActive = info.HasUpdate; bInstall.Invalidate();
                    }));
                });
            };
            bInstall.Click += (s, e) =>
            {
                if (found == null || !found.HasUpdate) return;
                bCheck.Enabled = false; bInstall.Enabled = false; lblState.Text = "Downloading...";
                ThreadPool.QueueUserWorkItem(st =>
                {
                    try
                    {
                        string newExe = AppUpdater.DownloadUpdateExe(found.DownloadUrl, pct => { if (!dlg.IsDisposed && dlg.IsHandleCreated) dlg.BeginInvoke(new Action(() => lblState.Text = "Downloading... " + pct + "%")); });
                        if (!dlg.IsDisposed && dlg.IsHandleCreated) dlg.BeginInvoke(new Action(() => { AppUpdater.ApplyUpdateAndRestart(newExe, _exePath); ExitApplication(); }));
                    }
                    catch (Exception ex) { if (!dlg.IsDisposed && dlg.IsHandleCreated) dlg.BeginInvoke(new Action(() => { bCheck.Enabled = true; bInstall.Enabled = true; lblState.Text = "Failed: " + ex.Message; })); }
                });
            };
            dlg.ShowDialog(this);
        }

        private void ClearFlow(FlowLayoutPanel panel)
        {
            panel.SuspendLayout();
            while (panel.Controls.Count > 0) { Control c = panel.Controls[0]; panel.Controls.RemoveAt(0); c.Dispose(); }
            panel.ResumeLayout();
        }

        public void ShowMainWindow() { _allowVisible = true; ShowInTaskbar = true; if (!Visible) Show(); if (WindowState == FormWindowState.Minimized) WindowState = FormWindowState.Normal; Activate(); }

        private void ExitApplication()
        {
            _isExiting = true;
            try { _progressTimer.Stop(); _progressTimer.Dispose(); if (_animTimer != null) { _animTimer.Stop(); _animTimer.Dispose(); } _player.Stop(); _player.Close(); } catch { }
            if (_trayIcon != null) { _trayIcon.Visible = false; _trayIcon.Dispose(); }
            foreach (Image img in _loadedArt) { try { img.Dispose(); } catch { } }
            Application.Exit();
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            if (!_isExiting && _settings.MinimizeToTray && e.CloseReason == CloseReason.UserClosing)
            {
                e.Cancel = true; Hide(); ShowInTaskbar = false; return;
            }
            ExitApplication();
            base.OnFormClosing(e);
        }

        private void AddSectionLabel(Control parent, string text, int x, int y)
        {
            parent.Controls.Add(new Label { Text = text, ForeColor = _cyan, BackColor = _cardColor, Font = new Font("Segoe UI", 8f, FontStyle.Bold), Location = new Point(x, y), AutoSize = true });
        }

        private static int SpeedToIndex(double spd) { if (spd < 0.9) return 0; if (spd < 1.15) return 1; if (spd < 1.4) return 2; if (spd < 1.75) return 3; return 4; }
        private static string FormatTime(int sec) { if (sec < 0) sec = 0; return string.Format("{0}:{1:D2}", sec / 60, sec % 60); }
        private void SafeInvoke(Action a) { if (_isExiting || IsDisposed || !IsHandleCreated) return; try { BeginInvoke(a); } catch { } }
    }
}
