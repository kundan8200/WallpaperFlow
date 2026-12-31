using System;
using System.Collections.Generic;
using System.IO;
using System.Web.Script.Serialization;

namespace WallpaperFlow
{
    public class MusicTrack
    {
        public string Id { get; set; }
        public string Title { get; set; }
        public string Artist { get; set; }
        public string Album { get; set; }
        public string Language { get; set; }
        public string Mood { get; set; }
        public string StreamUrl { get; set; }
        public string ArtworkUrl { get; set; }
        public int DurationSeconds { get; set; }
        public string Source { get; set; }
        public bool IsPreview { get; set; }
        public bool IsLocal { get; set; }

        public MusicTrack()
        {
            Id = string.Empty;
            Title = "Unknown Track";
            Artist = "Unknown Artist";
            Album = string.Empty;
            Language = "Other";
            Mood = "Mix";
            StreamUrl = string.Empty;
            ArtworkUrl = string.Empty;
            Source = "Local";
        }

        public string GetBadgeText()
        {
            string dur = string.Empty;
            if (DurationSeconds > 0)
            {
                dur = string.Format("{0}:{1:D2} • ", DurationSeconds / 60, DurationSeconds % 60);
            }
            if (IsLocal) return dur + "LOCAL • FULL";
            if (string.Equals(Source, "Archive", StringComparison.OrdinalIgnoreCase)) return dur + "ARCHIVE • HQ MP3";
            if (string.Equals(Source, "Jamendo", StringComparison.OrdinalIgnoreCase)) return dur + "JAMENDO • HQ";
            if (string.Equals(Source, "Audius", StringComparison.OrdinalIgnoreCase)) return dur + "AUDIUS • 320K HQ";
            return dur + "FULL • HQ";
        }

        public string GetSpotifySearchUrl()
        {
            return "https://open.spotify.com/search/" + Uri.EscapeDataString((Title + " " + Artist).Trim());
        }
    }

    public class MusicPlaylist
    {
        public string Id { get; set; }
        public string Name { get; set; }
        public List<MusicTrack> Tracks { get; set; }

        public MusicPlaylist()
        {
            Id = Guid.NewGuid().ToString("N");
            Name = "My Playlist";
            Tracks = new List<MusicTrack>();
        }
    }

    public class MusicTasteProfile
    {
        public List<string> LikedTrackIds { get; set; }
        public Dictionary<string, double> LanguageScores { get; set; }
        public Dictionary<string, double> ArtistScores { get; set; }
        public Dictionary<string, int> PlayCounts { get; set; }
        public Dictionary<string, int> SkipCounts { get; set; }
        public List<string> RecentTrackIds { get; set; }
        public List<MusicTrack> RecentTracksCache { get; set; }
        public List<string> LocalFolders { get; set; }
        public List<MusicTrack> LikedTracksCache { get; set; }
        public List<MusicPlaylist> Playlists { get; set; }
        public int VolumePercent { get; set; }
        public bool SmartRadioEnabled { get; set; }
        public bool ShuffleEnabled { get; set; }
        public int RepeatMode { get; set; } // 0 = Off, 1 = All, 2 = One
        public double PlaybackSpeed { get; set; }
        public string JamendoClientId { get; set; }

        public MusicTasteProfile()
        {
            LikedTrackIds = new List<string>();
            LanguageScores = new Dictionary<string, double>(StringComparer.OrdinalIgnoreCase);
            ArtistScores = new Dictionary<string, double>(StringComparer.OrdinalIgnoreCase);
            PlayCounts = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
            SkipCounts = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
            RecentTrackIds = new List<string>();
            RecentTracksCache = new List<MusicTrack>();
            LocalFolders = new List<string>();
            LikedTracksCache = new List<MusicTrack>();
            Playlists = new List<MusicPlaylist>();
            VolumePercent = 80;
            SmartRadioEnabled = true;
            ShuffleEnabled = false;
            RepeatMode = 1;
            PlaybackSpeed = 1.0;
            JamendoClientId = string.Empty;
        }

        public static string GetPath()
        {
            return Path.Combine(AppSettings.GetAppDataDirectory(), "music_taste.json");
        }

        public static MusicTasteProfile Load()
        {
            try
            {
                string path = GetPath();
                if (File.Exists(path))
                {
                    JavaScriptSerializer ser = new JavaScriptSerializer();
                    ser.MaxJsonLength = int.MaxValue;
                    MusicTasteProfile loaded = ser.Deserialize<MusicTasteProfile>(File.ReadAllText(path));
                    if (loaded != null)
                    {
                        loaded.Normalize();
                        return loaded;
                    }
                }
            }
            catch { }

            MusicTasteProfile fresh = new MusicTasteProfile();
            fresh.Normalize();
            return fresh;
        }

        public void Save()
        {
            try
            {
                Normalize();
                JavaScriptSerializer ser = new JavaScriptSerializer();
                ser.MaxJsonLength = int.MaxValue;
                File.WriteAllText(GetPath(), ser.Serialize(this));
            }
            catch { }
        }

        public void Normalize()
        {
            if (LikedTrackIds == null) LikedTrackIds = new List<string>();
            if (LanguageScores == null) LanguageScores = new Dictionary<string, double>(StringComparer.OrdinalIgnoreCase);
            if (ArtistScores == null) ArtistScores = new Dictionary<string, double>(StringComparer.OrdinalIgnoreCase);
            if (PlayCounts == null) PlayCounts = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
            if (SkipCounts == null) SkipCounts = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
            if (RecentTrackIds == null) RecentTrackIds = new List<string>();
            if (RecentTracksCache == null) RecentTracksCache = new List<MusicTrack>();
            if (LocalFolders == null) LocalFolders = new List<string>();
            if (LikedTracksCache == null) LikedTracksCache = new List<MusicTrack>();
            if (Playlists == null) Playlists = new List<MusicPlaylist>();
            if (VolumePercent < 0) VolumePercent = 0;
            if (VolumePercent > 100) VolumePercent = 100;
            if (RepeatMode < 0 || RepeatMode > 2) RepeatMode = 1;
            if (PlaybackSpeed < 0.5 || PlaybackSpeed > 2.5) PlaybackSpeed = 1.0;
            if (JamendoClientId == null) JamendoClientId = string.Empty;

            if (LocalFolders.Count == 0)
            {
                string userMusic = Environment.GetFolderPath(Environment.SpecialFolder.MyMusic);
                if (!string.IsNullOrEmpty(userMusic) && Directory.Exists(userMusic))
                {
                    LocalFolders.Add(userMusic);
                }
            }
        }
    }
}
