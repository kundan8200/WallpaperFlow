using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Imaging;
using System.IO;
using System.Linq;

namespace WallpaperFlow
{
    public class WallpaperService
    {
        private readonly WallpaperSources _sources = new WallpaperSources();
        private readonly Random _random = new Random();
        private readonly object _lock = new object();

        public List<WallpaperCandidate> SearchWallpapers(string query, string categoryId, int page)
        {
            Size screenSize = NativeMethods.GetPrimaryScreenPhysicalResolution();
            return _sources.SearchWallpapers(query, categoryId, page, screenSize);
        }

        public byte[] DownloadThumbnail(string url)
        {
            if (string.IsNullOrEmpty(url)) return null;
            return _sources.HttpGetBytes(url, 12000);
        }

        public WallpaperEntry DownloadAndApplyCandidate(AppSettings settings, WallpaperCandidate candidate, out string statusMessage)
        {
            lock (_lock)
            {
                if (candidate == null || string.IsNullOrEmpty(candidate.ImageUrl))
                {
                    statusMessage = "Invalid wallpaper selection";
                    return null;
                }

                try
                {
                    byte[] bytes = _sources.HttpGetBytes(candidate.ImageUrl, 25000);
                    if (bytes == null || bytes.Length < 10000)
                    {
                        statusMessage = "Image download failed";
                        return null;
                    }

                    WallpaperEntry saved = SaveAndValidateImage(bytes, candidate, settings, false);
                    if (saved == null)
                    {
                        statusMessage = "Image format not supported";
                        return null;
                    }

                    _sources.MarkSeen(candidate.ImageUrl);
                    if (NativeMethods.SetDesktopWallpaper(saved.FilePath, settings.FitStyle))
                    {
                        AddToHistory(settings, saved);
                        CleanupOldCache(settings);
                        settings.Save();
                        statusMessage = string.Format("Applied from {0}", saved.Source);
                        return saved;
                    }

                    statusMessage = "Windows rejected wallpaper update";
                    return null;
                }
                catch
                {
                    statusMessage = "Could not download wallpaper (check internet)";
                    return null;
                }
            }
        }

        public WallpaperEntry FetchAndApplyNext(AppSettings settings, out string statusMessage)
        {
            lock (_lock)
            {
                Size screenSize = NativeMethods.GetPrimaryScreenPhysicalResolution();
                List<WallpaperCandidate> candidates = _sources.FetchCandidates(settings, screenSize);

                int attempts = Math.Min(candidates.Count, 5);
                for (int i = 0; i < attempts; i++)
                {
                    WallpaperCandidate candidate = candidates[i];
                    try
                    {
                        byte[] bytes = _sources.HttpGetBytes(candidate.ImageUrl, 20000);
                        if (bytes == null || bytes.Length < 15000)
                        {
                            continue;
                        }

                        WallpaperEntry saved = SaveAndValidateImage(bytes, candidate, settings, true);
                        if (saved == null)
                        {
                            continue;
                        }

                        _sources.MarkSeen(candidate.ImageUrl);

                        if (NativeMethods.SetDesktopWallpaper(saved.FilePath, settings.FitStyle))
                        {
                            AddToHistory(settings, saved);
                            CleanupOldCache(settings);
                            settings.Save();
                            statusMessage = string.Format("Applied from {0}", saved.Source);
                            return saved;
                        }
                    }
                    catch
                    {
                        // Try next candidate
                    }
                }

                // Offline or network error fallback: rotate a cached local wallpaper
                WallpaperEntry cached = PickOfflineFallback(settings);
                if (cached != null && NativeMethods.SetDesktopWallpaper(cached.FilePath, settings.FitStyle))
                {
                    AddToHistory(settings, cached);
                    settings.Save();
                    statusMessage = "Offline mode — loaded saved wallpaper";
                    return cached;
                }

                statusMessage = "Unable to fetch wallpaper (check internet connection)";
                return null;
            }
        }

        public WallpaperEntry ApplyHistoryOffset(AppSettings settings, int delta, out string statusMessage)
        {
            lock (_lock)
            {
                if (settings.History == null || settings.History.Count == 0)
                {
                    statusMessage = "No wallpaper history yet";
                    return null;
                }

                int targetIndex = settings.CurrentHistoryIndex + delta;
                while (targetIndex >= 0 && targetIndex < settings.History.Count)
                {
                    WallpaperEntry entry = settings.History[targetIndex];
                    if (entry != null && !string.IsNullOrEmpty(entry.FilePath) && File.Exists(entry.FilePath))
                    {
                        if (NativeMethods.SetDesktopWallpaper(entry.FilePath, settings.FitStyle))
                        {
                            settings.CurrentHistoryIndex = targetIndex;
                            settings.Save();
                            statusMessage = string.Format("Loaded from history ({0})", entry.Source);
                            return entry;
                        }
                    }
                    targetIndex += (delta >= 0 ? 1 : -1);
                }

                statusMessage = delta < 0 ? "Already at oldest wallpaper" : "Already at newest wallpaper";
                return null;
            }
        }

        public bool ReapplyCurrentStyle(AppSettings settings)
        {
            lock (_lock)
            {
                WallpaperEntry current = GetCurrentEntry(settings);
                if (current == null || !File.Exists(current.FilePath)) return false;
                return NativeMethods.SetDesktopWallpaper(current.FilePath, settings.FitStyle);
            }
        }

        public WallpaperEntry GetCurrentEntry(AppSettings settings)
        {
            if (settings.History == null || settings.History.Count == 0) return null;
            int idx = settings.CurrentHistoryIndex;
            if (idx < 0 || idx >= settings.History.Count) idx = settings.History.Count - 1;
            WallpaperEntry entry = settings.History[idx];
            if (entry != null && File.Exists(entry.FilePath)) return entry;
            return null;
        }

        public string SaveWallpaperToPictures(WallpaperEntry entry, out string message)
        {
            if (entry == null || string.IsNullOrEmpty(entry.FilePath) || !File.Exists(entry.FilePath))
            {
                message = "No active wallpaper to download";
                return null;
            }
            try
            {
                string pics = Environment.GetFolderPath(Environment.SpecialFolder.MyPictures);
                if (string.IsNullOrEmpty(pics)) pics = AppSettings.GetAppDataDirectory();
                string dir = Path.Combine(pics, "WallpaperFlow");
                if (!Directory.Exists(dir)) Directory.CreateDirectory(dir);
                string dest = Path.Combine(dir, Path.GetFileName(entry.FilePath));
                File.Copy(entry.FilePath, dest, true);
                message = "Saved to Pictures\\WallpaperFlow";
                return dest;
            }
            catch (Exception ex)
            {
                message = "Save failed: " + ex.Message;
                return null;
            }
        }

        public string DownloadCandidateToPictures(WallpaperCandidate candidate, out string message)
        {
            if (candidate == null || string.IsNullOrEmpty(candidate.ImageUrl))
            {
                message = "Invalid wallpaper";
                return null;
            }
            try
            {
                byte[] bytes = _sources.HttpGetBytes(candidate.ImageUrl, 25000);
                if (bytes == null || bytes.Length < 10000)
                {
                    message = "Download failed";
                    return null;
                }
                string pics = Environment.GetFolderPath(Environment.SpecialFolder.MyPictures);
                if (string.IsNullOrEmpty(pics)) pics = AppSettings.GetAppDataDirectory();
                string dir = Path.Combine(pics, "WallpaperFlow");
                if (!Directory.Exists(dir)) Directory.CreateDirectory(dir);
                string name = string.Format("wp_{0}_{1}.jpg", DateTime.Now.ToString("yyyyMMdd_HHmmss"), MakeSafeFilePart(candidate.Source));
                string dest = Path.Combine(dir, name);
                using (MemoryStream ms = new MemoryStream(bytes))
                using (Image img = Image.FromStream(ms))
                {
                    img.Save(dest, ImageFormat.Jpeg);
                }
                message = "Downloaded to Pictures\\WallpaperFlow";
                return dest;
            }
            catch (Exception ex)
            {
                message = "Download error: " + ex.Message;
                return null;
            }
        }

        public bool ToggleFavorite(AppSettings settings, WallpaperEntry entry, out string message)
        {
            if (entry == null || string.IsNullOrEmpty(entry.FilePath) || !File.Exists(entry.FilePath))
            {
                message = "No active wallpaper to save";
                return false;
            }

            try
            {
                string favDir = settings.GetFavoritesDirectory();
                string fileName = Path.GetFileName(entry.FilePath);
                string favPath = Path.Combine(favDir, fileName);

                if (entry.IsFavorite)
                {
                    if (File.Exists(favPath)) File.Delete(favPath);
                    entry.IsFavorite = false;
                    settings.Save();
                    message = "Removed from Favorites";
                    return true;
                }
                else
                {
                    File.Copy(entry.FilePath, favPath, true);
                    entry.IsFavorite = true;
                    settings.Save();
                    message = "Saved to Favorites folder";
                    return true;
                }
            }
            catch (Exception ex)
            {
                message = "Could not update favorite: " + ex.Message;
                return false;
            }
        }

        private WallpaperEntry SaveAndValidateImage(byte[] bytes, WallpaperCandidate candidate, AppSettings settings, bool strictLandscape)
        {
            using (MemoryStream ms = new MemoryStream(bytes))
            using (Image img = Image.FromStream(ms))
            {
                if (strictLandscape)
                {
                    if (img.Width < 1024 || img.Height < 600)
                    {
                        return null;
                    }

                    double ratio = (double)img.Width / (double)img.Height;
                    // Avoid narrow portrait images on landscape laptop screens
                    if (ratio < 1.15)
                    {
                        return null;
                    }
                }
                else if (img.Width < 400 || img.Height < 300)
                {
                    return null;
                }

                if (!Directory.Exists(settings.CacheDirectory))
                {
                    Directory.CreateDirectory(settings.CacheDirectory);
                }

                string timestamp = DateTime.Now.ToString("yyyyMMdd_HHmmss_fff");
                string safeSource = MakeSafeFilePart(candidate.Source);
                string targetPath = Path.Combine(settings.CacheDirectory, string.Format("wp_{0}_{1}.jpg", timestamp, safeSource));

                // Re-encode cleanly as high-quality JPEG so Windows handles every source format reliably
                ImageCodecInfo jpegCodec = GetJpegCodec();
                if (jpegCodec != null)
                {
                    using (EncoderParameters encParams = new EncoderParameters(1))
                    {
                        encParams.Param[0] = new EncoderParameter(Encoder.Quality, 94L);
                        img.Save(targetPath, jpegCodec, encParams);
                    }
                }
                else
                {
                    img.Save(targetPath, ImageFormat.Jpeg);
                }

                return new WallpaperEntry
                {
                    FilePath = targetPath,
                    Title = candidate.Title,
                    Source = candidate.Source,
                    OriginUrl = candidate.OriginUrl,
                    Width = img.Width,
                    Height = img.Height,
                    DownloadedAt = DateTime.Now.ToString("yyyy-MM-dd HH:mm"),
                    IsFavorite = false
                };
            }
        }

        private WallpaperEntry PickOfflineFallback(AppSettings settings)
        {
            try
            {
                List<string> candidates = new List<string>();
                if (Directory.Exists(settings.CacheDirectory))
                {
                    candidates.AddRange(Directory.GetFiles(settings.CacheDirectory, "*.jpg"));
                    candidates.AddRange(Directory.GetFiles(settings.CacheDirectory, "*.png"));
                }

                string favDir = Path.Combine(settings.CacheDirectory, "Favorites");
                if (Directory.Exists(favDir))
                {
                    candidates.AddRange(Directory.GetFiles(favDir, "*.jpg"));
                    candidates.AddRange(Directory.GetFiles(favDir, "*.png"));
                }

                if (candidates.Count == 0) return null;

                WallpaperEntry current = GetCurrentEntry(settings);
                string currentPath = current != null ? current.FilePath : string.Empty;
                List<string> filtered = candidates.Where(p => !string.Equals(p, currentPath, StringComparison.OrdinalIgnoreCase)).ToList();
                string chosen = filtered.Count > 0
                    ? filtered[_random.Next(filtered.Count)]
                    : candidates[_random.Next(candidates.Count)];

                int w = 0;
                int h = 0;
                using (Image img = Image.FromFile(chosen))
                {
                    w = img.Width;
                    h = img.Height;
                }

                return new WallpaperEntry
                {
                    FilePath = chosen,
                    Title = Path.GetFileNameWithoutExtension(chosen),
                    Source = "Local Cache",
                    OriginUrl = string.Empty,
                    Width = w,
                    Height = h,
                    DownloadedAt = File.GetLastWriteTime(chosen).ToString("yyyy-MM-dd HH:mm"),
                    IsFavorite = chosen.IndexOf("\\Favorites\\", StringComparison.OrdinalIgnoreCase) >= 0
                };
            }
            catch
            {
                return null;
            }
        }

        private void AddToHistory(AppSettings settings, WallpaperEntry entry)
        {
            // Keep history bounded and avoid duplicating the same file consecutively
            if (settings.History.Count > 0 && settings.CurrentHistoryIndex >= 0 && settings.CurrentHistoryIndex < settings.History.Count)
            {
                WallpaperEntry active = settings.History[settings.CurrentHistoryIndex];
                if (active != null && string.Equals(active.FilePath, entry.FilePath, StringComparison.OrdinalIgnoreCase))
                {
                    return;
                }
            }

            settings.History.Add(entry);
            while (settings.History.Count > Math.Max(settings.MaxCacheFiles, 100))
            {
                settings.History.RemoveAt(0);
            }
            settings.CurrentHistoryIndex = settings.History.Count - 1;
        }

        private void CleanupOldCache(AppSettings settings)
        {
            try
            {
                if (!Directory.Exists(settings.CacheDirectory)) return;

                DirectoryInfo dir = new DirectoryInfo(settings.CacheDirectory);
                List<FileInfo> files = dir.GetFiles("wp_*.jpg")
                    .OrderByDescending(f => f.LastWriteTimeUtc)
                    .ToList();

                if (files.Count <= settings.MaxCacheFiles) return;

                WallpaperEntry current = GetCurrentEntry(settings);
                string activePath = current != null ? Path.GetFullPath(current.FilePath) : string.Empty;

                for (int i = settings.MaxCacheFiles; i < files.Count; i++)
                {
                    try
                    {
                        if (!string.Equals(files[i].FullName, activePath, StringComparison.OrdinalIgnoreCase))
                        {
                            files[i].Delete();
                        }
                    }
                    catch
                    {
                        // Ignore files locked by Windows Explorer
                    }
                }
            }
            catch
            {
                // Ignore cleanup failure
            }
        }

        private static ImageCodecInfo GetJpegCodec()
        {
            ImageCodecInfo[] codecs = ImageCodecInfo.GetImageEncoders();
            foreach (ImageCodecInfo codec in codecs)
            {
                if (codec.FormatID == ImageFormat.Jpeg.Guid)
                {
                    return codec;
                }
            }
            return null;
        }

        private static string MakeSafeFilePart(string input)
        {
            if (string.IsNullOrEmpty(input)) return "online";
            char[] invalid = Path.GetInvalidFileNameChars();
            string s = input.Replace(" ", "_").Replace("/", "_");
            foreach (char c in invalid)
            {
                s = s.Replace(c.ToString(), "");
            }
            if (s.Length > 18) s = s.Substring(0, 18);
            return s.ToLowerInvariant();
        }
    }
}
