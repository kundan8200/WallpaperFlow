using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Threading;
using System.Windows.Forms;
using System.Windows.Media;

namespace WallpaperFlow
{
    public class MusicPlayerPanel : Panel
    {
        private readonly System.Drawing.Color _bgColor = System.Drawing.Color.FromArgb(18, 14, 36);
        private readonly System.Drawing.Color _cardColor = System.Drawing.Color.FromArgb(30, 23, 58);
        private readonly System.Drawing.Color _rowColor = System.Drawing.Color.FromArgb(36, 28, 70);
        private readonly System.Drawing.Color _inputBg = System.Drawing.Color.FromArgb(40, 31, 77);
        private readonly System.Drawing.Color _textPrimary = System.Drawing.Color.FromArgb(255, 248, 254);
        private readonly System.Drawing.Color _textSecondary = System.Drawing.Color.FromArgb(194, 184, 232);
        private readonly System.Drawing.Color _spotifyGreen = System.Drawing.Color.FromArgb(25, 195, 125);
        private readonly System.Drawing.Color _accent = System.Drawing.Color.FromArgb(56, 232, 255);

        private readonly MusicTasteProfile _profile;
        private readonly MusicRecommender _recommender;
        private readonly MusicSources _sources;
        private readonly MediaPlayer _player;
        private readonly System.Windows.Forms.Timer _progressTimer;

        private TextBox _txtSearch;
        private RoundedButton _btnSearch;
        private RoundedButton _btnAddFolder;
        private readonly List<RoundedButton> _filterButtons = new List<RoundedButton>();
        private readonly List<RoundedButton> _categoryButtons = new List<RoundedButton>();
        private FlowLayoutPanel _trackListPanel;
        private Label _lblStatus;

        // Now Playing bar
        private PictureBox _pbNowArt;
        private Label _lblNowTitle;
        private Label _lblNowArtist;
        private Label _lblElapsed;
        private Label _lblTotal;
        private TrackBar _seekBar;
        private TrackBar _volumeBar;
        private RoundedButton _btnRadio;
        private RoundedButton _btnPrev;
        private RoundedButton _btnPlayPause;
        private RoundedButton _btnNext;
        private RoundedButton _btnRepeat;
        private RoundedButton _btnLikeNow;
        private RoundedButton _btnDownloadNow;

        private string _activeFilter = "All";
        private string _activeCategoryId = "all";
        private List<MusicTrack> _currentPool = new List<MusicTrack>();
        private readonly List<MusicTrack> _playHistory = new List<MusicTrack>();
        private readonly List<Image> _loadedArt = new List<Image>();
        private MusicTrack _currentTrack;
        private bool _isPlaying = false;
        private bool _isSeeking = false;
        private bool _hasLoadedOnce = false;
        private int _searchToken = 0;
        private int _playToken = 0;

        public MusicPlayerPanel()
        {
            _profile = MusicTasteProfile.Load();
            _recommender = new MusicRecommender(_profile);
            _sources = new MusicSources();
            _sources.JamendoClientId = _profile.JamendoClientId;

            _player = new MediaPlayer();
            _player.Volume = _profile.VolumePercent / 100.0;
            _player.MediaOpened += OnMediaOpened;
            _player.MediaEnded += OnMediaEnded;
            _player.MediaFailed += OnMediaFailed;

            _progressTimer = new System.Windows.Forms.Timer();
            _progressTimer.Interval = 500;
            _progressTimer.Tick += OnProgressTick;

            BackColor = _bgColor;
            Size = new Size(821, 560);
            DoubleBuffered = true;

            BuildUi();
        }

        public void EnsureLoaded()
        {
            if (!_hasLoadedOnce)
            {
                _hasLoadedOnce = true;
                LoadLibraryForFilter(_activeFilter, string.Empty);
            }
        }

        public void DisposeAudio()
        {
            try
            {
                _progressTimer.Stop();
                _progressTimer.Dispose();
                _player.Stop();
                _player.Close();
            }
            catch { }
        }

        private void BuildUi()
        {
            // Top Search + Language + Mood Categories Card
            RoundedPanel topCard = new RoundedPanel();
            topCard.Location = new Point(0, 0);
            topCard.Size = new Size(821, 134);
            topCard.CornerRadius = 12;
            topCard.FillColor = _cardColor;
            Controls.Add(topCard);

            _txtSearch = new TextBox();
            _txtSearch.Location = new Point(14, 14);
            _txtSearch.Size = new Size(478, 28);
            _txtSearch.Font = new Font("Segoe UI", 10.25f, FontStyle.Regular);
            _txtSearch.BackColor = _inputBg;
            _txtSearch.ForeColor = _textPrimary;
            _txtSearch.BorderStyle = BorderStyle.FixedSingle;
            _txtSearch.KeyDown += (s, e) =>
            {
                if (e.KeyCode == Keys.Enter)
                {
                    e.SuppressKeyPress = true;
                    LoadLibraryForFilter(_activeFilter, _txtSearch.Text.Trim());
                }
            };
            topCard.Controls.Add(_txtSearch);

            _btnSearch = new RoundedButton();
            _btnSearch.Text = "Search Songs";
            _btnSearch.IsActive = true;
            _btnSearch.ActiveColor = _spotifyGreen;
            _btnSearch.Font = new Font("Segoe UI", 9.25f, FontStyle.Bold);
            _btnSearch.Location = new Point(500, 12);
            _btnSearch.Size = new Size(124, 32);
            _btnSearch.Click += (s, e) => LoadLibraryForFilter(_activeFilter, _txtSearch.Text.Trim());
            topCard.Controls.Add(_btnSearch);

            _btnAddFolder = new RoundedButton();
            _btnAddFolder.Text = "+ Folder";
            _btnAddFolder.Font = new Font("Segoe UI", 8.75f, FontStyle.Bold);
            _btnAddFolder.Location = new Point(632, 12);
            _btnAddFolder.Size = new Size(86, 32);
            _btnAddFolder.Click += (s, e) => AddLocalMusicFolder();
            topCard.Controls.Add(_btnAddFolder);

            RoundedButton btnSources = new RoundedButton();
            btnSources.Text = "Sources";
            btnSources.Font = new Font("Segoe UI", 8.75f, FontStyle.Bold);
            btnSources.Location = new Point(724, 12);
            btnSources.Size = new Size(82, 32);
            btnSources.BorderColor = _accent;
            btnSources.ForeColor = _accent;
            btnSources.Click += (s, e) => OpenMusicSourcesDialog();
            topCard.Controls.Add(btnSources);

            string[] filters = new string[] { "All", "Hindi", "English", "Punjabi", "Gujarati", "Liked", "Local" };
            int fx = 14;
            foreach (string filter in filters)
            {
                string captured = filter;
                RoundedButton chip = new RoundedButton();
                chip.Text = filter == "Liked" ? "♥ Liked" : filter == "Local" ? "My Files" : filter;
                chip.Tag = filter;
                chip.Font = new Font("Segoe UI", 8.25f, FontStyle.Bold);
                int cw = filter == "All" ? 50 : filter == "Local" ? 74 : filter == "Gujarati" ? 74 : 68;
                chip.Size = new Size(cw, 28);
                chip.CornerRadius = 8;
                chip.Location = new Point(fx, 54);
                chip.ActiveColor = _spotifyGreen;
                chip.Click += (s, e) =>
                {
                    _activeFilter = captured;
                    HighlightFilterChips();
                    LoadLibraryForFilter(captured, _txtSearch.Text.Trim());
                };
                topCard.Controls.Add(chip);
                _filterButtons.Add(chip);
                fx += chip.Width + 5;
            }
            HighlightFilterChips();

            Label adFreeBadge = new Label();
            adFreeBadge.Text = "● Ad-Free • Smart Radio";
            adFreeBadge.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            adFreeBadge.ForeColor = _spotifyGreen;
            adFreeBadge.BackColor = _cardColor;
            adFreeBadge.Location = new Point(560, 59);
            adFreeBadge.Size = new Size(246, 20);
            adFreeBadge.TextAlign = ContentAlignment.MiddleRight;
            topCard.Controls.Add(adFreeBadge);

            // Mood / Genre Categories Row
            FlowLayoutPanel catRow = new FlowLayoutPanel();
            catRow.Location = new Point(12, 88);
            catRow.Size = new Size(797, 38);
            catRow.BackColor = _cardColor;
            catRow.WrapContents = false;
            catRow.AutoScroll = true;
            topCard.Controls.Add(catRow);

            foreach (MusicCategory cat in MusicCategory.GetAll())
            {
                MusicCategory captured = cat;
                RoundedButton cBtn = new RoundedButton();
                cBtn.Text = cat.DisplayName;
                cBtn.Tag = cat.Id;
                cBtn.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
                int cw = Math.Max(56, TextRenderer.MeasureText(cat.DisplayName, cBtn.Font).Width + 16);
                cBtn.Size = new Size(cw, 26);
                cBtn.CornerRadius = 7;
                cBtn.Margin = new Padding(0, 2, 5, 0);
                cBtn.ActiveColor = _accent;
                cBtn.Click += (s, e) =>
                {
                    _activeCategoryId = captured.Id;
                    _txtSearch.Text = string.Empty;
                    HighlightCategoryChips();
                    LoadLibraryForFilter(_activeFilter, string.Empty);
                };
                catRow.Controls.Add(cBtn);
                _categoryButtons.Add(cBtn);
            }
            HighlightCategoryChips();

            // Status strip
            _lblStatus = new Label();
            _lblStatus.Text = "Pick a mood category (Party, Workout, Romantic, Sad, Lo-fi...) — matching full songs load automatically!";
            _lblStatus.ForeColor = _textSecondary;
            _lblStatus.Font = new Font("Segoe UI", 8.5f, FontStyle.Regular);
            _lblStatus.Location = new Point(4, 140);
            _lblStatus.Size = new Size(810, 20);
            _lblStatus.AutoEllipsis = true;
            Controls.Add(_lblStatus);

            // Scrollable track list
            _trackListPanel = new FlowLayoutPanel();
            _trackListPanel.Location = new Point(0, 162);
            _trackListPanel.Size = new Size(821, 290);
            _trackListPanel.BackColor = _bgColor;
            _trackListPanel.FlowDirection = FlowDirection.TopDown;
            _trackListPanel.WrapContents = false;
            _trackListPanel.AutoScroll = true;
            _trackListPanel.Padding = new Padding(0, 2, 0, 6);
            Controls.Add(_trackListPanel);

            // Bottom Now Playing Deck
            RoundedPanel deck = new RoundedPanel();
            deck.Location = new Point(0, 459);
            deck.Size = new Size(821, 98);
            deck.CornerRadius = 12;
            deck.FillColor = _cardColor;
            deck.BorderColor = System.Drawing.Color.FromArgb(44, 62, 98);
            Controls.Add(deck);

            _pbNowArt = new PictureBox();
            _pbNowArt.Location = new Point(12, 16);
            _pbNowArt.Size = new Size(64, 64);
            _pbNowArt.BackColor = System.Drawing.Color.FromArgb(9, 14, 26);
            _pbNowArt.SizeMode = PictureBoxSizeMode.Zoom;
            deck.Controls.Add(_pbNowArt);

            _lblNowTitle = new Label();
            _lblNowTitle.Text = "Nothing playing yet";
            _lblNowTitle.Font = new Font("Segoe UI", 10f, FontStyle.Bold);
            _lblNowTitle.ForeColor = _textPrimary;
            _lblNowTitle.BackColor = _cardColor;
            _lblNowTitle.Location = new Point(86, 18);
            _lblNowTitle.Size = new Size(215, 22);
            _lblNowTitle.AutoEllipsis = true;
            deck.Controls.Add(_lblNowTitle);

            _lblNowArtist = new Label();
            _lblNowArtist.Text = "Pick a song to start Smart Radio";
            _lblNowArtist.Font = new Font("Segoe UI", 8.25f, FontStyle.Regular);
            _lblNowArtist.ForeColor = _textSecondary;
            _lblNowArtist.BackColor = _cardColor;
            _lblNowArtist.Location = new Point(86, 41);
            _lblNowArtist.Size = new Size(215, 18);
            _lblNowArtist.AutoEllipsis = true;
            deck.Controls.Add(_lblNowArtist);

            _btnLikeNow = new RoundedButton();
            _btnLikeNow.Text = "♡ Like";
            _btnLikeNow.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            _btnLikeNow.Location = new Point(86, 62);
            _btnLikeNow.Size = new Size(74, 24);
            _btnLikeNow.CornerRadius = 6;
            _btnLikeNow.ActiveColor = _spotifyGreen;
            _btnLikeNow.Click += (s, e) =>
            {
                if (_currentTrack == null) return;
                bool liked = _recommender.ToggleLike(_currentTrack);
                UpdateNowLikeButton(liked);
                _lblStatus.Text = liked ? "Added to Liked (boosted in Smart Radio)" : "Removed from Liked";
            };
            deck.Controls.Add(_btnLikeNow);

            _btnDownloadNow = new RoundedButton();
            _btnDownloadNow.Text = "↓ Save";
            _btnDownloadNow.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            _btnDownloadNow.Location = new Point(166, 62);
            _btnDownloadNow.Size = new Size(74, 24);
            _btnDownloadNow.CornerRadius = 6;
            _btnDownloadNow.ActiveColor = _accent;
            _btnDownloadNow.Click += (s, e) =>
            {
                if (_currentTrack == null) return;
                DownloadTrackAsync(_currentTrack, _btnDownloadNow);
            };
            deck.Controls.Add(_btnDownloadNow);

            // Center Transport Controls
            _btnRadio = new RoundedButton();
            _btnRadio.Text = "Radio";
            _btnRadio.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            _btnRadio.IsActive = _profile.SmartRadioEnabled;
            _btnRadio.ActiveColor = _spotifyGreen;
            _btnRadio.Location = new Point(320, 16);
            _btnRadio.Size = new Size(64, 30);
            _btnRadio.CornerRadius = 8;
            _btnRadio.Click += (s, e) =>
            {
                _profile.SmartRadioEnabled = !_profile.SmartRadioEnabled;
                _profile.Save();
                _btnRadio.IsActive = _profile.SmartRadioEnabled;
                _btnRadio.Invalidate();
                _lblStatus.Text = _profile.SmartRadioEnabled ? "Smart Radio ON (Spotify-style queue)" : "Smart Radio OFF (sequential)";
            };
            deck.Controls.Add(_btnRadio);

            _btnPrev = new RoundedButton();
            _btnPrev.Text = "⏮";
            _btnPrev.Font = new Font("Segoe UI Symbol", 11f, FontStyle.Bold);
            _btnPrev.Location = new Point(392, 14);
            _btnPrev.Size = new Size(44, 34);
            _btnPrev.CornerRadius = 17;
            _btnPrev.Click += (s, e) => PlayPrevious();
            deck.Controls.Add(_btnPrev);

            _btnPlayPause = new RoundedButton();
            _btnPlayPause.Text = "▶";
            _btnPlayPause.IsActive = true;
            _btnPlayPause.ActiveColor = _spotifyGreen;
            _btnPlayPause.Font = new Font("Segoe UI Symbol", 12f, FontStyle.Bold);
            _btnPlayPause.Location = new Point(444, 10);
            _btnPlayPause.Size = new Size(52, 42);
            _btnPlayPause.CornerRadius = 21;
            _btnPlayPause.Click += (s, e) => TogglePlayPause();
            deck.Controls.Add(_btnPlayPause);

            _btnNext = new RoundedButton();
            _btnNext.Text = "⏭";
            _btnNext.Font = new Font("Segoe UI Symbol", 11f, FontStyle.Bold);
            _btnNext.Location = new Point(504, 14);
            _btnNext.Size = new Size(44, 34);
            _btnNext.CornerRadius = 17;
            _btnNext.Click += (s, e) => PlayNext(true);
            deck.Controls.Add(_btnNext);

            _btnRepeat = new RoundedButton();
            _btnRepeat.Location = new Point(556, 16);
            _btnRepeat.Size = new Size(68, 30);
            _btnRepeat.CornerRadius = 8;
            _btnRepeat.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            _btnRepeat.ActiveColor = _spotifyGreen;
            _btnRepeat.Click += (s, e) =>
            {
                _profile.RepeatMode = (_profile.RepeatMode + 1) % 3;
                _profile.Save();
                UpdateRepeatButton();
            };
            deck.Controls.Add(_btnRepeat);
            UpdateRepeatButton();

            // Seekbar
            _lblElapsed = new Label();
            _lblElapsed.Text = "0:00";
            _lblElapsed.Font = new Font("Segoe UI", 7.75f, FontStyle.Regular);
            _lblElapsed.ForeColor = _textSecondary;
            _lblElapsed.BackColor = _cardColor;
            _lblElapsed.Location = new Point(306, 62);
            _lblElapsed.Size = new Size(34, 18);
            _lblElapsed.TextAlign = ContentAlignment.MiddleRight;
            deck.Controls.Add(_lblElapsed);

            _seekBar = new TrackBar();
            _seekBar.Location = new Point(342, 57);
            _seekBar.Size = new Size(258, 28);
            _seekBar.Minimum = 0;
            _seekBar.Maximum = 1000;
            _seekBar.TickStyle = TickStyle.None;
            _seekBar.BackColor = _cardColor;
            _seekBar.MouseDown += (s, e) => { _isSeeking = true; };
            _seekBar.MouseUp += (s, e) =>
            {
                _isSeeking = false;
                try
                {
                    if (_player.NaturalDuration.HasTimeSpan)
                    {
                        double totalSec = _player.NaturalDuration.TimeSpan.TotalSeconds;
                        double targetSec = (_seekBar.Value / 1000.0) * totalSec;
                        _player.Position = TimeSpan.FromSeconds(targetSec);
                    }
                }
                catch { }
            };
            deck.Controls.Add(_seekBar);

            _lblTotal = new Label();
            _lblTotal.Text = "0:00";
            _lblTotal.Font = new Font("Segoe UI", 7.75f, FontStyle.Regular);
            _lblTotal.ForeColor = _textSecondary;
            _lblTotal.BackColor = _cardColor;
            _lblTotal.Location = new Point(602, 62);
            _lblTotal.Size = new Size(36, 18);
            deck.Controls.Add(_lblTotal);

            // Volume
            Label lblVol = new Label();
            lblVol.Text = "Volume";
            lblVol.Font = new Font("Segoe UI", 8f, FontStyle.Regular);
            lblVol.ForeColor = _textSecondary;
            lblVol.BackColor = _cardColor;
            lblVol.Location = new Point(664, 24);
            lblVol.Size = new Size(48, 18);
            deck.Controls.Add(lblVol);

            _volumeBar = new TrackBar();
            _volumeBar.Location = new Point(658, 44);
            _volumeBar.Size = new Size(148, 28);
            _volumeBar.Minimum = 0;
            _volumeBar.Maximum = 100;
            _volumeBar.Value = _profile.VolumePercent;
            _volumeBar.TickStyle = TickStyle.None;
            _volumeBar.BackColor = _cardColor;
            _volumeBar.ValueChanged += (s, e) =>
            {
                _profile.VolumePercent = _volumeBar.Value;
                _player.Volume = _volumeBar.Value / 100.0;
                _profile.Save();
            };
            deck.Controls.Add(_volumeBar);
        }

        private void HighlightFilterChips()
        {
            foreach (RoundedButton btn in _filterButtons)
            {
                string tag = btn.Tag as string;
                btn.IsActive = string.Equals(tag, _activeFilter, StringComparison.OrdinalIgnoreCase);
                btn.Invalidate();
            }
        }

        private void HighlightCategoryChips()
        {
            foreach (RoundedButton btn in _categoryButtons)
            {
                string id = btn.Tag as string;
                btn.IsActive = string.Equals(id, _activeCategoryId, StringComparison.OrdinalIgnoreCase);
                btn.Invalidate();
            }
        }

        private void UpdateRepeatButton()
        {
            if (_profile.RepeatMode == 2)
            {
                _btnRepeat.Text = "Rpt 1";
                _btnRepeat.IsActive = true;
            }
            else if (_profile.RepeatMode == 1)
            {
                _btnRepeat.Text = "Rpt All";
                _btnRepeat.IsActive = true;
            }
            else
            {
                _btnRepeat.Text = "Rpt Off";
                _btnRepeat.IsActive = false;
            }
            _btnRepeat.Invalidate();
        }

        private void UpdateNowLikeButton(bool liked)
        {
            _btnLikeNow.Text = liked ? "♥ Liked" : "♡ Like";
            _btnLikeNow.IsActive = liked;
            _btnLikeNow.Invalidate();
        }

        private void OpenMusicSourcesDialog()
        {
            Form dlg = new Form();
            dlg.Text = "Original HQ Music Sources";
            dlg.Size = new Size(470, 230);
            dlg.StartPosition = FormStartPosition.CenterParent;
            dlg.FormBorderStyle = FormBorderStyle.FixedDialog;
            dlg.MaximizeBox = false;
            dlg.MinimizeBox = false;
            dlg.BackColor = _bgColor;
            dlg.ForeColor = _textPrimary;

            Label info = new Label();
            info.Text = "Active full-length HQ websites (no API key needed):\r\n  • Audius (320 kbps original MP3 streams)\r\n  • Internet Archive Music (netlabels & open audio MP3s)\r\n  • Local My Files (MP3 / M4A / WAV)\r\n\r\nOptional: Add free Jamendo Client ID (developer.jamendo.com) for 600k+ more:";
            info.Location = new Point(16, 14);
            info.Size = new Size(424, 102);
            info.ForeColor = _textSecondary;
            dlg.Controls.Add(info);

            TextBox txtKey = new TextBox();
            txtKey.Location = new Point(16, 122);
            txtKey.Size = new Size(422, 24);
            txtKey.BackColor = _inputBg;
            txtKey.ForeColor = _textPrimary;
            txtKey.BorderStyle = BorderStyle.FixedSingle;
            txtKey.Text = _profile.JamendoClientId ?? string.Empty;
            dlg.Controls.Add(txtKey);

            RoundedButton btnSave = new RoundedButton();
            btnSave.Text = "Save & Refresh";
            btnSave.IsActive = true;
            btnSave.ActiveColor = _spotifyGreen;
            btnSave.Location = new Point(16, 154);
            btnSave.Size = new Size(140, 32);
            btnSave.Click += (s, e) =>
            {
                _profile.JamendoClientId = txtKey.Text.Trim();
                _profile.Save();
                _sources.JamendoClientId = _profile.JamendoClientId;
                dlg.Close();
                LoadLibraryForFilter(_activeFilter, _txtSearch.Text.Trim());
            };
            dlg.Controls.Add(btnSave);

            dlg.ShowDialog(this);
        }

        private void AddLocalMusicFolder()
        {
            using (FolderBrowserDialog fbd = new FolderBrowserDialog())
            {
                fbd.Description = "Select a folder with your Hindi, English, or Punjabi MP3/M4A songs";
                if (fbd.ShowDialog() == DialogResult.OK && !string.IsNullOrEmpty(fbd.SelectedPath))
                {
                    if (!_profile.LocalFolders.Contains(fbd.SelectedPath))
                    {
                        _profile.LocalFolders.Add(fbd.SelectedPath);
                        _profile.Save();
                    }
                    _activeFilter = "Local";
                    HighlightFilterChips();
                    LoadLibraryForFilter("Local", string.Empty);
                }
            }
        }

        private void LoadLibraryForFilter(string filter, string query)
        {
            int token = Interlocked.Increment(ref _searchToken);
            string catId = _activeCategoryId;
            MusicCategory cat = MusicCategory.FindById(catId);
            ClearTrackRows();
            _lblStatus.Text = string.Format("Loading {0} • {1} full-length songs...", filter, cat.DisplayName);

            ThreadPool.QueueUserWorkItem(state =>
            {
                List<MusicTrack> tracks = new List<MusicTrack>();
                string corrected = string.Empty;
                if (string.Equals(filter, "Liked", StringComparison.OrdinalIgnoreCase))
                {
                    tracks = new List<MusicTrack>(_profile.LikedTracksCache);
                    if (!string.IsNullOrEmpty(query))
                    {
                        MusicSources.RankByFuzzyRelevance(tracks, query, query);
                    }
                }
                else if (string.Equals(filter, "Local", StringComparison.OrdinalIgnoreCase))
                {
                    tracks = _sources.LoadLocalLibrary(_profile.LocalFolders);
                    if (!string.IsNullOrEmpty(query))
                    {
                        tracks = tracks.FindAll(t => MusicSources.ComputeRelevanceScore(t, query) >= 24.0);
                        MusicSources.RankByFuzzyRelevance(tracks, query, query);
                    }
                    else if (cat.Id != "all")
                    {
                        List<MusicTrack> moodMatches = tracks.FindAll(t =>
                            !string.IsNullOrEmpty(t.Mood) && string.Equals(t.Mood, cat.DisplayName, StringComparison.OrdinalIgnoreCase));
                        if (moodMatches.Count > 0) tracks = moodMatches;
                    }
                }
                else
                {
                    // Blend local matching tracks + full-length fuzzy-matched online tracks
                    List<MusicTrack> local = _sources.LoadLocalLibrary(_profile.LocalFolders);
                    foreach (MusicTrack lt in local)
                    {
                        bool langMatch = !string.IsNullOrEmpty(query) ||
                                         string.Equals(filter, "All", StringComparison.OrdinalIgnoreCase) ||
                                         string.Equals(lt.Language, filter, StringComparison.OrdinalIgnoreCase);
                        bool moodMatch = !string.IsNullOrEmpty(query) ||
                                         cat.Id == "all" ||
                                         (!string.IsNullOrEmpty(lt.Mood) && string.Equals(lt.Mood, cat.DisplayName, StringComparison.OrdinalIgnoreCase));
                        bool queryMatch = string.IsNullOrEmpty(query) ||
                                          MusicSources.ComputeRelevanceScore(lt, query) >= 26.0;

                        if (langMatch && moodMatch && queryMatch)
                        {
                            tracks.Add(lt);
                        }
                    }

                    List<MusicTrack> online = _sources.SearchOnline(query, filter, catId);
                    corrected = _sources.LastCorrectedQuery;
                    tracks.AddRange(online);

                    if (!string.IsNullOrEmpty(query))
                    {
                        string rankTarget = !string.IsNullOrEmpty(corrected) ? corrected : query;
                        MusicSources.RankByFuzzyRelevance(tracks, query, rankTarget);
                    }
                    else
                    {
                        tracks = _recommender.RankTracks(tracks, _currentTrack);
                    }
                }

                SafeInvoke(() =>
                {
                    if (token != _searchToken) return;
                    _currentPool = tracks;

                    if (tracks.Count == 0)
                    {
                        _lblStatus.Text = string.Equals(filter, "Local", StringComparison.OrdinalIgnoreCase)
                            ? "No audio files found yet — click '+ Add Music Folder' to import your MP3/M4A songs."
                            : "No tracks found — try another keyword or category.";
                        return;
                    }

                    int showCount = Math.Min(tracks.Count, 30);
                    if (!string.IsNullOrEmpty(query) && !string.IsNullOrEmpty(corrected))
                    {
                        _lblStatus.Text = string.Format("Showing {0} full songs matching \"{1}\" (from \"{2}\") • Related included!", showCount, corrected, query);
                    }
                    else if (!string.IsNullOrEmpty(query))
                    {
                        _lblStatus.Text = string.Format("Showing {0} full songs for \"{1}\" • Best matches first • Zero ads.", showCount, query);
                    }
                    else
                    {
                        _lblStatus.Text = string.Format("Showing {0} full-length songs ({1} • {2}) • Full timeline • Zero ads.", showCount, filter, cat.DisplayName);
                    }
                    for (int i = 0; i < showCount; i++)
                    {
                        AddTrackRow(tracks[i], token);
                    }
                });
            });
        }

        private void AddTrackRow(MusicTrack track, int token)
        {
            RoundedPanel row = new RoundedPanel();
            row.Size = new Size(796, 56);
            row.CornerRadius = 9;
            row.FillColor = _rowColor;
            row.BorderColor = System.Drawing.Color.FromArgb(34, 48, 78);
            row.Margin = new Padding(0, 0, 0, 6);

            PictureBox art = new PictureBox();
            art.Location = new Point(8, 8);
            art.Size = new Size(40, 40);
            art.BackColor = System.Drawing.Color.FromArgb(9, 14, 26);
            art.SizeMode = PictureBoxSizeMode.Zoom;
            row.Controls.Add(art);

            Label lblTitle = new Label();
            lblTitle.Text = track.Title;
            lblTitle.Font = new Font("Segoe UI", 9.5f, FontStyle.Bold);
            lblTitle.ForeColor = _textPrimary;
            lblTitle.BackColor = _rowColor;
            lblTitle.Location = new Point(56, 8);
            lblTitle.Size = new Size(365, 20);
            lblTitle.AutoEllipsis = true;
            row.Controls.Add(lblTitle);

            Label lblSub = new Label();
            lblSub.Text = string.Format("{0}  •  {1}  •  {2}", track.Artist, track.Language, track.GetBadgeText());
            lblSub.Font = new Font("Segoe UI", 8f, FontStyle.Regular);
            lblSub.ForeColor = track.IsPreview ? _textSecondary : _spotifyGreen;
            lblSub.BackColor = _rowColor;
            lblSub.Location = new Point(56, 30);
            lblSub.Size = new Size(390, 18);
            lblSub.AutoEllipsis = true;
            row.Controls.Add(lblSub);

            RoundedButton btnPlay = new RoundedButton();
            btnPlay.Text = "▶ Play";
            btnPlay.IsActive = true;
            btnPlay.ActiveColor = _spotifyGreen;
            btnPlay.Font = new Font("Segoe UI", 8.25f, FontStyle.Bold);
            btnPlay.Location = new Point(496, 13);
            btnPlay.Size = new Size(72, 30);
            btnPlay.CornerRadius = 8;
            btnPlay.Click += (s, e) => PlayTrack(track, true);
            row.Controls.Add(btnPlay);

            RoundedButton btnDownload = new RoundedButton();
            btnDownload.Text = track.IsLocal ? "✓" : "↓";
            btnDownload.Enabled = !track.IsLocal;
            btnDownload.ActiveColor = _accent;
            btnDownload.Font = new Font("Segoe UI", 9.5f, FontStyle.Bold);
            btnDownload.Location = new Point(574, 13);
            btnDownload.Size = new Size(38, 30);
            btnDownload.CornerRadius = 8;
            btnDownload.Click += (s, e) => DownloadTrackAsync(track, btnDownload);
            row.Controls.Add(btnDownload);

            RoundedButton btnLike = new RoundedButton();
            bool liked = _recommender.IsLiked(track);
            btnLike.Text = liked ? "♥" : "♡";
            btnLike.IsActive = liked;
            btnLike.ActiveColor = _spotifyGreen;
            btnLike.Font = new Font("Segoe UI", 10f, FontStyle.Bold);
            btnLike.Location = new Point(618, 13);
            btnLike.Size = new Size(38, 30);
            btnLike.CornerRadius = 8;
            btnLike.Click += (s, e) =>
            {
                bool now = _recommender.ToggleLike(track);
                btnLike.Text = now ? "♥" : "♡";
                btnLike.IsActive = now;
                btnLike.Invalidate();
                if (_currentTrack != null && _currentTrack.Id == track.Id) UpdateNowLikeButton(now);
            };
            row.Controls.Add(btnLike);

            RoundedButton btnSpotify = new RoundedButton();
            btnSpotify.Text = "Spotify ↗";
            btnSpotify.Font = new Font("Segoe UI", 8f, FontStyle.Regular);
            btnSpotify.Location = new Point(662, 13);
            btnSpotify.Size = new Size(122, 30);
            btnSpotify.CornerRadius = 8;
            btnSpotify.BorderColor = System.Drawing.Color.FromArgb(46, 68, 102);
            btnSpotify.Click += (s, e) =>
            {
                try { Process.Start(track.GetSpotifySearchUrl()); } catch { }
            };
            row.Controls.Add(btnSpotify);

            _trackListPanel.Controls.Add(row);

            if (!string.IsNullOrEmpty(track.ArtworkUrl))
            {
                ThreadPool.QueueUserWorkItem(state =>
                {
                    if (token != _searchToken) return;
                    try
                    {
                        byte[] bytes = _sources.DownloadBytes(track.ArtworkUrl, 9000);
                        if (bytes == null || bytes.Length < 400) return;
                        using (MemoryStream ms = new MemoryStream(bytes))
                        using (Image raw = Image.FromStream(ms))
                        {
                            Bitmap copy = new Bitmap(raw);
                            SafeInvoke(() =>
                            {
                                if (token != _searchToken || art.IsDisposed) { copy.Dispose(); return; }
                                _loadedArt.Add(copy);
                                art.Image = copy;
                            });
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
            _lblNowArtist.Text = string.Format("{0}  •  {1}", track.Artist, track.GetBadgeText());
            UpdateNowLikeButton(_recommender.IsLiked(track));
            _seekBar.Value = 0;
            _lblElapsed.Text = "0:00";
            _lblTotal.Text = track.DurationSeconds > 0 ? FormatTime(track.DurationSeconds) : "--:--";
            _pbNowArt.Image = null;

            if (!string.IsNullOrEmpty(track.ArtworkUrl))
            {
                string url = track.ArtworkUrl;
                ThreadPool.QueueUserWorkItem(state =>
                {
                    try
                    {
                        byte[] bytes = _sources.DownloadBytes(url, 9000);
                        if (bytes == null || bytes.Length < 400) return;
                        using (MemoryStream ms = new MemoryStream(bytes))
                        using (Image raw = Image.FromStream(ms))
                        {
                            Bitmap copy = new Bitmap(raw);
                            SafeInvoke(() =>
                            {
                                if (_currentTrack == null || _currentTrack.ArtworkUrl != url) { copy.Dispose(); return; }
                                _loadedArt.Add(copy);
                                _pbNowArt.Image = copy;
                            });
                        }
                    }
                    catch { }
                });
            }

            int myPlayToken = Interlocked.Increment(ref _playToken);
            _progressTimer.Stop();
            _isPlaying = false;
            _btnPlayPause.Text = "▶";
            _btnPlayPause.Invalidate();
            try
            {
                _player.Stop();
                _player.Close();
            }
            catch { }

            if (track.IsLocal)
            {
                StartLocalPlayback(track, track.StreamUrl);
                return;
            }

            _lblStatus.Text = string.Format("Buffering \"{0}\"...", track.Title);
            ThreadPool.QueueUserWorkItem(state =>
            {
                string cachedPath = null;
                string errMsg = null;
                try
                {
                    cachedPath = _sources.DownloadTrackToCache(
                        track,
                        pct => SafeInvoke(() =>
                        {
                            if (myPlayToken == _playToken)
                            {
                                _lblStatus.Text = string.Format("Loading \"{0}\"... {1}%", track.Title, pct);
                            }
                        }),
                        () => myPlayToken != _playToken);
                }
                catch (Exception ex)
                {
                    errMsg = ex.Message;
                }

                SafeInvoke(() =>
                {
                    if (myPlayToken != _playToken) return;
                    if (string.IsNullOrEmpty(cachedPath) || !File.Exists(cachedPath))
                    {
                        _lblStatus.Text = string.IsNullOrEmpty(errMsg)
                            ? "Could not load audio stream — try another track."
                            : "Audio load error: " + errMsg;
                        return;
                    }
                    StartLocalPlayback(track, cachedPath);
                });
            });
        }

        private void StartLocalPlayback(MusicTrack track, string localFilePath)
        {
            try
            {
                Uri uri = new Uri(Path.GetFullPath(localFilePath));
                _player.Open(uri);
                _player.Volume = _volumeBar.Value / 100.0;
                _player.Play();
                _isPlaying = true;
                _btnPlayPause.Text = "❚❚";
                _btnPlayPause.Invalidate();
                _progressTimer.Start();
                _lblStatus.Text = string.Format("Playing: {0} — {1} ({2})", track.Title, track.Artist, track.GetBadgeText());
            }
            catch (Exception ex)
            {
                _lblStatus.Text = "Playback failed: " + ex.Message;
            }
        }

        private void TogglePlayPause()
        {
            if (_currentTrack == null)
            {
                if (_currentPool.Count > 0) PlayTrack(_currentPool[0], false);
                return;
            }

            if (_isPlaying)
            {
                _player.Pause();
                _isPlaying = false;
                _btnPlayPause.Text = "▶";
                _progressTimer.Stop();
            }
            else
            {
                _player.Play();
                _isPlaying = true;
                _btnPlayPause.Text = "❚❚";
                _progressTimer.Start();
            }
            _btnPlayPause.Invalidate();
        }

        private void PlayNext(bool userSkipped)
        {
            if (userSkipped && _currentTrack != null)
            {
                try
                {
                    double pos = _player.Position.TotalSeconds;
                    double dur = _player.NaturalDuration.HasTimeSpan ? _player.NaturalDuration.TimeSpan.TotalSeconds : 60.0;
                    if (dur > 10 && pos < Math.Min(25.0, dur * 0.25))
                    {
                        _recommender.RecordEarlySkip(_currentTrack);
                    }
                }
                catch { }
            }

            if (_profile.RepeatMode == 2 && !userSkipped && _currentTrack != null)
            {
                _player.Position = TimeSpan.Zero;
                _player.Play();
                return;
            }

            if (_currentPool.Count == 0) return;

            MusicTrack next;
            if (_profile.SmartRadioEnabled)
            {
                next = _recommender.PickNextTrack(_currentPool, _currentTrack, _activeFilter);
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
            else if (_currentTrack != null)
            {
                try { _player.Position = TimeSpan.Zero; } catch { }
            }
        }

        private void OnMediaOpened(object sender, EventArgs e)
        {
            if (_player.NaturalDuration.HasTimeSpan)
            {
                _lblTotal.Text = FormatTime((int)_player.NaturalDuration.TimeSpan.TotalSeconds);
            }
        }

        private void OnMediaEnded(object sender, EventArgs e)
        {
            if (_currentTrack != null) _recommender.RecordPlayCompleted(_currentTrack);
            if (_profile.RepeatMode == 0)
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
            string reason = (e != null && e.ErrorException != null) ? e.ErrorException.Message : "Unsupported format";
            _isPlaying = false;
            _btnPlayPause.Text = "▶";
            _btnPlayPause.Invalidate();
            _progressTimer.Stop();
            _lblStatus.Text = "Playback error: " + reason;
        }

        private void OnProgressTick(object sender, EventArgs e)
        {
            if (!_isPlaying || _isSeeking) return;
            try
            {
                double pos = _player.Position.TotalSeconds;
                _lblElapsed.Text = FormatTime((int)pos);
                if (_player.NaturalDuration.HasTimeSpan)
                {
                    double dur = _player.NaturalDuration.TimeSpan.TotalSeconds;
                    if (dur > 0)
                    {
                        _lblTotal.Text = FormatTime((int)dur);
                        int val = (int)Math.Max(0, Math.Min(1000, (pos / dur) * 1000.0));
                        _seekBar.Value = val;
                    }
                }
            }
            catch { }
        }

        private static string FormatTime(int seconds)
        {
            if (seconds < 0) seconds = 0;
            int m = seconds / 60;
            int s = seconds % 60;
            return string.Format("{0}:{1:D2}", m, s);
        }

        private void DownloadTrackAsync(MusicTrack track, RoundedButton btn)
        {
            if (track == null || btn == null) return;
            btn.Enabled = false;
            btn.Text = "...";
            btn.Invalidate();
            _lblStatus.Text = string.Format("Downloading \"{0}\"...", track.Title);

            ThreadPool.QueueUserWorkItem(state =>
            {
                string savedPath = null;
                string err = null;
                try
                {
                    savedPath = _sources.SaveTrackToDownloads(track, pct => SafeInvoke(() =>
                    {
                        _lblStatus.Text = string.Format("Downloading \"{0}\"... {1}%", track.Title, pct);
                    }));
                }
                catch (Exception ex)
                {
                    err = ex.Message;
                }

                SafeInvoke(() =>
                {
                    if (!string.IsNullOrEmpty(savedPath) && File.Exists(savedPath))
                    {
                        string dir = Path.GetDirectoryName(savedPath);
                        if (!string.IsNullOrEmpty(dir) && !_profile.LocalFolders.Contains(dir))
                        {
                            _profile.LocalFolders.Add(dir);
                            _profile.Save();
                        }
                        btn.Text = "✓";
                        btn.IsActive = true;
                        btn.ActiveColor = _spotifyGreen;
                        btn.Invalidate();
                        _lblStatus.Text = "Downloaded: " + savedPath;
                    }
                    else
                    {
                        btn.Enabled = true;
                        btn.Text = "↓";
                        btn.Invalidate();
                        _lblStatus.Text = string.IsNullOrEmpty(err) ? "Download failed" : "Download error: " + err;
                    }
                });
            });
        }

        private void ClearTrackRows()
        {
            _trackListPanel.SuspendLayout();
            while (_trackListPanel.Controls.Count > 0)
            {
                Control c = _trackListPanel.Controls[0];
                _trackListPanel.Controls.RemoveAt(0);
                c.Dispose();
            }
            _trackListPanel.ResumeLayout();

            foreach (Image img in _loadedArt)
            {
                try { img.Dispose(); } catch { }
            }
            _loadedArt.Clear();
        }

        private void SafeInvoke(Action action)
        {
            if (IsDisposed || !IsHandleCreated) return;
            try { BeginInvoke(action); } catch { }
        }
    }
}
