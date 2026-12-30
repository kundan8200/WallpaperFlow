using System;
using System.Collections.Generic;
using System.IO;
using System.Web.Script.Serialization;

namespace WallpaperFlow
{
    public enum WallpaperSourceMode
    {
        SmartMix = 0,
        BingDaily = 1,
        Wallhaven = 2,
        Reddit = 3,
        Picsum = 4
    }

    public enum WallpaperFitStyle
    {
        Fill = 0,
        Fit = 1,
        Stretch = 2,
        Tile = 3,
        Center = 4
    }

    public class WallpaperEntry
    {
        public string FilePath { get; set; }
        public string Title { get; set; }
        public string Source { get; set; }
        public string OriginUrl { get; set; }
        public int Width { get; set; }
        public int Height { get; set; }
        public string DownloadedAt { get; set; }
        public bool IsFavorite { get; set; }

        public WallpaperEntry()
        {
            FilePath = string.Empty;
            Title = "Untitled Wallpaper";
            Source = "Unknown";
            OriginUrl = string.Empty;
            DownloadedAt = DateTime.Now.ToString("yyyy-MM-dd HH:mm");
        }
    }

    public class WallpaperCandidate
    {
        public string ImageUrl { get; set; }
        public string ThumbnailUrl { get; set; }
        public string Title { get; set; }
        public string Source { get; set; }
        public string OriginUrl { get; set; }
        public int Width { get; set; }
        public int Height { get; set; }
    }

    public class WallpaperCategory
    {
        public string Id { get; set; }
        public string DisplayName { get; set; }
        public string Query { get; set; }
        public string RedditSubreddits { get; set; }
        public string WallhavenCategories { get; set; }

        public WallpaperCategory(string id, string displayName, string query, string redditSubreddits, string wallhavenCategories)
        {
            Id = id;
            DisplayName = displayName;
            Query = query;
            RedditSubreddits = redditSubreddits;
            WallhavenCategories = wallhavenCategories;
        }

        public static WallpaperCategory[] GetAll()
        {
            return new WallpaperCategory[]
            {
                new WallpaperCategory("all", "All", "nature landscape", "wallpapers+EarthPorn+spaceporn", "110"),
                new WallpaperCategory("nature", "Nature", "nature landscape", "EarthPorn+natureporn", "100"),
                new WallpaperCategory("space", "Space", "space galaxy nebula", "spaceporn+astrophotography", "100"),
                new WallpaperCategory("dark", "Dark / AMOLED", "dark amoled black", "Amoledbackgrounds+darkwallpapers", "100"),
                new WallpaperCategory("minimal", "Minimal", "minimalist minimal", "minimalwallpaper+MinimalWallpaper", "100"),
                new WallpaperCategory("mountains", "Mountains", "mountains peaks landscape", "EarthPorn+mountains", "100"),
                new WallpaperCategory("city", "City / Cyberpunk", "city skyline cyberpunk", "CityPorn+cyberpunk", "100"),
                new WallpaperCategory("ocean", "Ocean", "ocean beach waves", "waterporn+oceanporn", "100"),
                new WallpaperCategory("cars", "Cars", "supercar sports car", "carporn+supercars", "100"),
                new WallpaperCategory("abstract", "Abstract", "abstract geometric art", "abstractwallpaper+AbstractArt", "100"),
                new WallpaperCategory("anime", "Anime", "anime scenery", "Animewallpaper+Moescape", "010"),
                new WallpaperCategory("architecture", "Architecture", "modern architecture", "ArchitecturePorn+brutalism", "100")
            };
        }

        public static WallpaperCategory FindById(string id)
        {
            WallpaperCategory[] all = GetAll();
            if (!string.IsNullOrEmpty(id))
            {
                foreach (WallpaperCategory c in all)
                {
                    if (string.Equals(c.Id, id, StringComparison.OrdinalIgnoreCase))
                    {
                        return c;
                    }
                }
            }
            return all[0];
        }
    }

    public class AppSettings
    {
        public int IntervalMinutes { get; set; }
        public WallpaperSourceMode SourceMode { get; set; }
        public WallpaperFitStyle FitStyle { get; set; }
        public string CategoryId { get; set; }
        public string SearchQuery { get; set; }
        public string RedditSubreddits { get; set; }
        public bool AutoStartWithWindows { get; set; }
        public bool ChangeOnStartup { get; set; }
        public bool IsPaused { get; set; }
        public bool ShowNotifications { get; set; }
        public int MaxCacheFiles { get; set; }
        public string CacheDirectory { get; set; }
        public string UpdateUrl { get; set; }
        public List<WallpaperEntry> History { get; set; }
        public int CurrentHistoryIndex { get; set; }

        public AppSettings()
        {
            IntervalMinutes = 5;
            SourceMode = WallpaperSourceMode.SmartMix;
            FitStyle = WallpaperFitStyle.Fill;
            CategoryId = "all";
            SearchQuery = "nature landscape";
            RedditSubreddits = "wallpapers+EarthPorn+spaceporn";
            AutoStartWithWindows = true;
            ChangeOnStartup = true;
            IsPaused = false;
            ShowNotifications = false;
            MaxCacheFiles = 60;
            CacheDirectory = GetDefaultCacheDirectory();
            UpdateUrl = AppUpdater.DefaultUpdateUrl;
            History = new List<WallpaperEntry>();
            CurrentHistoryIndex = -1;
        }

        public static string GetAppDataDirectory()
        {
            string baseDir = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
            string dir = Path.Combine(baseDir, "WallpaperFlow");
            if (!Directory.Exists(dir))
            {
                Directory.CreateDirectory(dir);
            }
            return dir;
        }

        public static string GetDefaultCacheDirectory()
        {
            return Path.Combine(GetAppDataDirectory(), "Wallpapers");
        }

        public string GetFavoritesDirectory()
        {
            string dir = Path.Combine(CacheDirectory, "Favorites");
            if (!Directory.Exists(dir))
            {
                Directory.CreateDirectory(dir);
            }
            return dir;
        }

        public static string GetSettingsPath()
        {
            return Path.Combine(GetAppDataDirectory(), "settings.json");
        }

        public static AppSettings Load()
        {
            try
            {
                string path = GetSettingsPath();
                if (File.Exists(path))
                {
                    string json = File.ReadAllText(path);
                    JavaScriptSerializer serializer = new JavaScriptSerializer();
                    serializer.MaxJsonLength = int.MaxValue;
                    AppSettings loaded = serializer.Deserialize<AppSettings>(json);
                    if (loaded != null)
                    {
                        loaded.Normalize();
                        return loaded;
                    }
                }
            }
            catch
            {
                // Fall through to defaults if settings file is corrupted
            }

            AppSettings defaults = new AppSettings();
            defaults.Normalize();
            return defaults;
        }

        public void Save()
        {
            try
            {
                Normalize();
                string path = GetSettingsPath();
                JavaScriptSerializer serializer = new JavaScriptSerializer();
                serializer.MaxJsonLength = int.MaxValue;
                string json = serializer.Serialize(this);
                File.WriteAllText(path, json);
            }
            catch
            {
                // Avoid crashing background timer on transient IO failure
            }
        }

        public void Normalize()
        {
            if (IntervalMinutes < 1) IntervalMinutes = 1;
            if (IntervalMinutes > 1440) IntervalMinutes = 1440;
            if (MaxCacheFiles < 10) MaxCacheFiles = 10;
            if (MaxCacheFiles > 500) MaxCacheFiles = 500;
            if (string.IsNullOrEmpty(CacheDirectory)) CacheDirectory = GetDefaultCacheDirectory();
            if (string.IsNullOrEmpty(UpdateUrl)) UpdateUrl = AppUpdater.DefaultUpdateUrl;
            if (string.IsNullOrEmpty(CategoryId)) CategoryId = "all";
            if (string.IsNullOrEmpty(RedditSubreddits)) RedditSubreddits = "wallpapers+EarthPorn+spaceporn";
            if (SearchQuery == null) SearchQuery = "nature landscape";
            if (History == null) History = new List<WallpaperEntry>();

            if (!Directory.Exists(CacheDirectory))
            {
                try
                {
                    Directory.CreateDirectory(CacheDirectory);
                }
                catch
                {
                    CacheDirectory = GetDefaultCacheDirectory();
                    if (!Directory.Exists(CacheDirectory))
                    {
                        Directory.CreateDirectory(CacheDirectory);
                    }
                }
            }

            if (CurrentHistoryIndex >= History.Count)
            {
                CurrentHistoryIndex = History.Count - 1;
            }
        }
    }
}
