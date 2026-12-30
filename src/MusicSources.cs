using System;
using System.Collections;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Text;
using System.Web.Script.Serialization;

namespace WallpaperFlow
{
    // Full-length, legal, zero-API-key, ad-free music sources (NO 30-second previews!):
    // 1. Local MP3/M4A/WAV/WMA folders (100% full-length offline songs)
    // 2. Audius public API (full-length 1–15 min ad-free MP3 streams with full timeline)
    public class MusicSources
    {
        private const string UserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) WallpaperFlow/1.6";
        private const int MinFullTrackSeconds = 60;
        private const int MaxFullTrackSeconds = 900;

        public MusicSources()
        {
            try
            {
                ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072;
                ServicePointManager.Expect100Continue = false;
            }
            catch { }
        }

        public List<MusicTrack> SearchOnline(string query, string language, string categoryId)
        {
            List<MusicTrack> combined = new List<MusicTrack>();
            string lang = string.IsNullOrEmpty(language) ? "All" : language;
            string trimmed = (query ?? string.Empty).Trim();
            MusicCategory cat = MusicCategory.FindById(categoryId);

            try
            {
                if (!string.IsNullOrEmpty(trimmed))
                {
                    string q = BuildQuery(trimmed, lang);
                    combined.AddRange(SearchAudius(q, lang, cat.Id, 25));
                }
                else if (cat.Id == "all" && string.Equals(lang, "All", StringComparison.OrdinalIgnoreCase))
                {
                    // Balanced full-length mix across Hindi, Punjabi, and Trending English/Global
                    combined.AddRange(SearchAudius("hindi song", "Hindi", "all", 10));
                    combined.AddRange(SearchAudius("punjabi song", "Punjabi", "all", 10));
                    combined.AddRange(FetchAudiusTrending(10));
                }
                else if (cat.Id != "all" && string.Equals(lang, "All", StringComparison.OrdinalIgnoreCase))
                {
                    // Blend Hindi + Punjabi + Global tracks automatically for the selected category!
                    combined.AddRange(SearchAudius(cat.HindiQuery, "Hindi", cat.Id, 9));
                    combined.AddRange(SearchAudius(cat.PunjabiQuery, "Punjabi", cat.Id, 9));
                    combined.AddRange(SearchAudius(cat.EnglishQuery, "English", cat.Id, 9));
                    if (combined.Count < 6 && !string.IsNullOrEmpty(cat.AllQuery))
                    {
                        combined.AddRange(SearchAudius(cat.AllQuery, "English", cat.Id, 12));
                    }
                }
                else
                {
                    string catQuery = cat.GetQueryForLanguage(lang);
                    if (string.IsNullOrEmpty(catQuery)) catQuery = BuildQuery(string.Empty, lang);
                    combined.AddRange(SearchAudius(catQuery, lang, cat.Id, 22));

                    // Fallback to broader category query if language+category had few short-duration hits
                    if (combined.Count < 4 && !string.IsNullOrEmpty(cat.AllQuery))
                    {
                        combined.AddRange(SearchAudius(cat.AllQuery, lang, cat.Id, 14));
                    }
                    if (combined.Count < 4)
                    {
                        string broader = string.Equals(lang, "Hindi", StringComparison.OrdinalIgnoreCase) ? "hindi song"
                            : string.Equals(lang, "Punjabi", StringComparison.OrdinalIgnoreCase) ? "punjabi song"
                            : "english pop song";
                        combined.AddRange(SearchAudius(broader, lang, cat.Id, 12));
                    }
                }
            }
            catch { }

            // Deduplicate by ID and strictly keep full-length tracks only
            List<MusicTrack> unique = new List<MusicTrack>();
            HashSet<string> seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            foreach (MusicTrack t in combined)
            {
                if (t == null || string.IsNullOrEmpty(t.Id) || string.IsNullOrEmpty(t.StreamUrl)) continue;
                if (t.IsPreview) continue;
                if (t.DurationSeconds > 0 && (t.DurationSeconds < MinFullTrackSeconds || t.DurationSeconds > MaxFullTrackSeconds)) continue;
                if (seen.Add(t.Id))
                {
                    unique.Add(t);
                }
            }
            return unique;
        }

        public List<MusicTrack> LoadLocalLibrary(List<string> folders)
        {
            List<MusicTrack> tracks = new List<MusicTrack>();
            if (folders == null) return tracks;

            string[] exts = new string[] { ".mp3", ".m4a", ".wav", ".wma" };
            HashSet<string> seenPaths = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

            foreach (string folder in folders)
            {
                if (string.IsNullOrEmpty(folder) || !Directory.Exists(folder)) continue;
                try
                {
                    string[] files = Directory.GetFiles(folder, "*.*", SearchOption.AllDirectories);
                    foreach (string file in files)
                    {
                        if (tracks.Count >= 400) break;
                        string ext = Path.GetExtension(file).ToLowerInvariant();
                        bool supported = false;
                        foreach (string allowed in exts)
                        {
                            if (ext == allowed) { supported = true; break; }
                        }
                        if (!supported || !seenPaths.Add(file)) continue;

                        string fileName = Path.GetFileNameWithoutExtension(file);
                        string artist = "Local Library";
                        string title = fileName;
                        int dashIdx = fileName.IndexOf(" - ");
                        if (dashIdx > 1 && dashIdx < fileName.Length - 3)
                        {
                            artist = fileName.Substring(0, dashIdx).Trim();
                            title = fileName.Substring(dashIdx + 3).Trim();
                        }

                        string detectedLang = GuessLanguage(file + " " + title + " " + artist, "Other");
                        string detectedMood = MusicCategory.GuessMood(file + " " + title + " " + artist, "all");

                        tracks.Add(new MusicTrack
                        {
                            Id = "local:" + file.ToLowerInvariant().GetHashCode().ToString("X"),
                            Title = title,
                            Artist = artist,
                            Album = new DirectoryInfo(Path.GetDirectoryName(file)).Name,
                            Language = detectedLang,
                            Mood = detectedMood,
                            StreamUrl = file,
                            ArtworkUrl = string.Empty,
                            DurationSeconds = 0,
                            Source = "Local",
                            IsPreview = false,
                            IsLocal = true
                        });
                    }
                }
                catch { }
            }
            return tracks;
        }

        private List<MusicTrack> FetchAudiusTrending(int maxCount)
        {
            return FetchAudiusEndpoint("/v1/tracks/trending?app_name=WallpaperFlow", "English", "all", maxCount);
        }

        private List<MusicTrack> SearchAudius(string query, string defaultLanguage, string categoryId, int maxCount)
        {
            string encoded = Uri.EscapeDataString(query);
            return FetchAudiusEndpoint("/v1/tracks/search?query=" + encoded + "&app_name=WallpaperFlow", defaultLanguage, categoryId, maxCount);
        }

        private List<MusicTrack> FetchAudiusEndpoint(string relativePath, string defaultLanguage, string categoryId, int maxCount)
        {
            List<MusicTrack> list = new List<MusicTrack>();
            string[] hosts = new string[]
            {
                "https://api.audius.co",
                "https://discoveryprovider.audius.co"
            };

            string json = string.Empty;
            string activeHost = hosts[0];
            foreach (string host in hosts)
            {
                try
                {
                    string url = host + relativePath;
                    json = HttpGetString(url, 12000);
                    if (!string.IsNullOrEmpty(json) && json.Contains("\"data\""))
                    {
                        activeHost = host;
                        break;
                    }
                }
                catch { }
            }

            if (string.IsNullOrEmpty(json)) return list;

            Dictionary<string, object> root = ParseJsonObject(json);
            if (root == null || !root.ContainsKey("data")) return list;
            ArrayList data = root["data"] as ArrayList;
            if (data == null) return list;

            int count = 0;
            foreach (object obj in data)
            {
                if (count >= maxCount) break;
                Dictionary<string, object> item = obj as Dictionary<string, object>;
                if (item == null) continue;

                string id = GetString(item, "id");
                string title = GetString(item, "title");
                int dur = GetInt(item, "duration");
                if (string.IsNullOrEmpty(id) || string.IsNullOrEmpty(title)) continue;
                if (dur < MinFullTrackSeconds || dur > MaxFullTrackSeconds) continue;

                string artist = "Audius Artist";
                if (item.ContainsKey("user"))
                {
                    Dictionary<string, object> user = item["user"] as Dictionary<string, object>;
                    if (user != null)
                    {
                        string uName = GetString(user, "name");
                        if (!string.IsNullOrEmpty(uName)) artist = uName;
                    }
                }

                string artwork = string.Empty;
                if (item.ContainsKey("artwork"))
                {
                    Dictionary<string, object> art = item["artwork"] as Dictionary<string, object>;
                    if (art != null)
                    {
                        artwork = GetString(art, "480x480");
                        if (string.IsNullOrEmpty(artwork)) artwork = GetString(art, "150x150");
                    }
                }

                string lang = GuessLanguage(title + " " + artist, defaultLanguage == "All" ? "English" : defaultLanguage);
                string mood = MusicCategory.GuessMood(title + " " + artist + " " + GetString(item, "genre"), categoryId);

                list.Add(new MusicTrack
                {
                    Id = "audius:" + id,
                    Title = CleanText(title),
                    Artist = CleanText(artist),
                    Album = GetString(item, "genre"),
                    Language = lang,
                    Mood = mood,
                    StreamUrl = activeHost + "/v1/tracks/" + Uri.EscapeDataString(id) + "/stream?app_name=WallpaperFlow",
                    ArtworkUrl = artwork,
                    DurationSeconds = dur,
                    Source = "Audius",
                    IsPreview = false,
                    IsLocal = false
                });
                count++;
            }
            return list;
        }

        private static string BuildQuery(string rawQuery, string language)
        {
            string q = (rawQuery ?? string.Empty).Trim();
            if (!string.IsNullOrEmpty(q))
            {
                if (string.Equals(language, "Hindi", StringComparison.OrdinalIgnoreCase) && q.IndexOf("hindi", StringComparison.OrdinalIgnoreCase) < 0)
                    return q + " hindi";
                if (string.Equals(language, "Punjabi", StringComparison.OrdinalIgnoreCase) && q.IndexOf("punjabi", StringComparison.OrdinalIgnoreCase) < 0)
                    return q + " punjabi";
                return q;
            }

            if (string.Equals(language, "Hindi", StringComparison.OrdinalIgnoreCase)) return "hindi song";
            if (string.Equals(language, "Punjabi", StringComparison.OrdinalIgnoreCase)) return "punjabi song";
            if (string.Equals(language, "English", StringComparison.OrdinalIgnoreCase)) return "english pop song";
            return "hindi punjabi english";
        }

        public static string GuessLanguage(string text, string fallback)
        {
            string s = (text ?? string.Empty).ToLowerInvariant();
            string[] punjabiKeys = new string[] { "punjabi", "diljit", "sidhu", "moosewala", "karan aujla", "ap dhillon", "shubh", "bhangra", "jatt", "ammy virk", "hardy sandhu", "b praak" };
            foreach (string k in punjabiKeys) if (s.Contains(k)) return "Punjabi";

            string[] hindiKeys = new string[] { "hindi", "bollywood", "arijit", "shreya", "jubin", "atif", "pritam", "neha kakkar", "armaan", "darshan", "sonu nigam", "kk ", "rahman", "kishore", "lata" };
            foreach (string k in hindiKeys) if (s.Contains(k)) return "Hindi";

            if (string.IsNullOrEmpty(fallback) || fallback == "All") return "English";
            return fallback;
        }

        public byte[] DownloadBytes(string url, int timeoutMs)
        {
            return DownloadBytesWithProgress(url, timeoutMs, null, null);
        }

        public string SaveTrackToDownloads(MusicTrack track, Action<int> onProgress)
        {
            if (track == null || string.IsNullOrEmpty(track.StreamUrl)) return null;

            string userMusic = Environment.GetFolderPath(Environment.SpecialFolder.MyMusic);
            if (string.IsNullOrEmpty(userMusic)) userMusic = AppSettings.GetAppDataDirectory();
            string downloadsDir = Path.Combine(userMusic, "WallpaperFlow Downloads");
            if (!Directory.Exists(downloadsDir)) Directory.CreateDirectory(downloadsDir);

            string ext = (track.Source == "iTunes" || track.StreamUrl.IndexOf(".m4a", StringComparison.OrdinalIgnoreCase) >= 0) ? ".m4a" : ".mp3";
            if (track.IsLocal && File.Exists(track.StreamUrl))
            {
                ext = Path.GetExtension(track.StreamUrl);
            }

            string rawName = string.IsNullOrEmpty(track.Artist) || track.Artist == "Local Library"
                ? track.Title
                : track.Artist + " - " + track.Title;
            foreach (char c in Path.GetInvalidFileNameChars()) rawName = rawName.Replace(c.ToString(), "");
            rawName = rawName.Trim();
            if (string.IsNullOrEmpty(rawName)) rawName = "track_" + DateTime.Now.ToString("yyyyMMdd_HHmmss");
            if (rawName.Length > 80) rawName = rawName.Substring(0, 80).Trim();

            string destPath = Path.Combine(downloadsDir, rawName + ext);

            if (track.IsLocal)
            {
                if (!File.Exists(track.StreamUrl)) return null;
                if (!string.Equals(Path.GetFullPath(track.StreamUrl), Path.GetFullPath(destPath), StringComparison.OrdinalIgnoreCase))
                {
                    File.Copy(track.StreamUrl, destPath, true);
                }
                return destPath;
            }

            string cached = DownloadTrackToCache(track, onProgress, null);
            if (string.IsNullOrEmpty(cached) || !File.Exists(cached)) return null;
            File.Copy(cached, destPath, true);
            return destPath;
        }

        public string DownloadTrackToCache(MusicTrack track, Action<int> onProgress, Func<bool> isCancelled)
        {
            if (track == null || string.IsNullOrEmpty(track.StreamUrl)) return null;
            if (track.IsLocal) return File.Exists(track.StreamUrl) ? track.StreamUrl : null;

            string cacheDir = Path.Combine(AppSettings.GetAppDataDirectory(), "AudioCache");
            if (!Directory.Exists(cacheDir)) Directory.CreateDirectory(cacheDir);

            string ext = (track.Source == "iTunes" || track.StreamUrl.IndexOf(".m4a", StringComparison.OrdinalIgnoreCase) >= 0) ? ".m4a" : ".mp3";
            string safeId = (track.Id ?? "track").Replace(":", "_").Replace("/", "_").Replace("\\", "_");
            foreach (char c in Path.GetInvalidFileNameChars()) safeId = safeId.Replace(c.ToString(), "");
            if (safeId.Length > 40) safeId = safeId.Substring(0, 40);
            string targetFile = Path.Combine(cacheDir, safeId + ext);

            if (File.Exists(targetFile) && new FileInfo(targetFile).Length > 20000)
            {
                try { File.SetLastWriteTimeUtc(targetFile, DateTime.UtcNow); } catch { }
                return targetFile;
            }

            // Follow redirects cleanly (crucial for Audius 302 signed URLs!)
            string resolvedUrl = ResolveFinalUrl(track.StreamUrl, 12000);
            byte[] bytes = DownloadBytesWithProgress(resolvedUrl, 45000, onProgress, isCancelled);
            if (isCancelled != null && isCancelled()) return null;
            if (bytes == null || bytes.Length < 10000) return null;

            string tempFile = targetFile + ".tmp";
            File.WriteAllBytes(tempFile, bytes);
            if (File.Exists(targetFile))
            {
                try { File.Delete(targetFile); } catch { targetFile = tempFile; }
            }
            if (!string.Equals(tempFile, targetFile, StringComparison.OrdinalIgnoreCase))
            {
                File.Move(tempFile, targetFile);
            }

            CleanupAudioCache(cacheDir, 15, targetFile);
            return targetFile;
        }

        private string ResolveFinalUrl(string startUrl, int timeoutMs)
        {
            string current = startUrl;
            for (int hops = 0; hops < 5; hops++)
            {
                HttpWebRequest req = (HttpWebRequest)WebRequest.Create(current);
                req.Method = "GET";
                req.UserAgent = UserAgent;
                req.AllowAutoRedirect = false;
                req.Timeout = timeoutMs;
                req.ReadWriteTimeout = timeoutMs;
                try
                {
                    using (HttpWebResponse resp = (HttpWebResponse)req.GetResponse())
                    {
                        int code = (int)resp.StatusCode;
                        if (code >= 300 && code < 400)
                        {
                            string loc = resp.Headers["Location"];
                            if (!string.IsNullOrEmpty(loc))
                            {
                                current = new Uri(new Uri(current), loc).AbsoluteUri;
                                continue;
                            }
                        }
                        break;
                    }
                }
                catch (WebException ex)
                {
                    HttpWebResponse errResp = ex.Response as HttpWebResponse;
                    if (errResp != null)
                    {
                        int code = (int)errResp.StatusCode;
                        string loc = errResp.Headers["Location"];
                        errResp.Close();
                        if (code >= 300 && code < 400 && !string.IsNullOrEmpty(loc))
                        {
                            current = new Uri(new Uri(current), loc).AbsoluteUri;
                            continue;
                        }
                    }
                    break;
                }
            }
            return current;
        }

        private byte[] DownloadBytesWithProgress(string url, int timeoutMs, Action<int> onProgress, Func<bool> isCancelled)
        {
            HttpWebRequest req = (HttpWebRequest)WebRequest.Create(url);
            req.Method = "GET";
            req.UserAgent = UserAgent;
            req.Timeout = timeoutMs;
            req.ReadWriteTimeout = timeoutMs;
            req.AllowAutoRedirect = true;
            using (HttpWebResponse resp = (HttpWebResponse)req.GetResponse())
            using (Stream stream = resp.GetResponseStream())
            using (MemoryStream ms = new MemoryStream())
            {
                long totalLen = resp.ContentLength;
                byte[] buf = new byte[32768];
                int n;
                long total = 0;
                int lastPct = -1;
                while ((n = stream.Read(buf, 0, buf.Length)) > 0)
                {
                    if (isCancelled != null && isCancelled()) return null;
                    total += n;
                    if (total > 35 * 1024 * 1024) break;
                    ms.Write(buf, 0, n);
                    if (onProgress != null && totalLen > 0)
                    {
                        int pct = (int)((total * 100L) / totalLen);
                        if (pct >= lastPct + 5 || pct == 100)
                        {
                            lastPct = pct;
                            onProgress(pct);
                        }
                    }
                }
                return ms.ToArray();
            }
        }

        private static void CleanupAudioCache(string cacheDir, int keepMax, string activeFile)
        {
            try
            {
                DirectoryInfo di = new DirectoryInfo(cacheDir);
                FileInfo[] files = di.GetFiles();
                if (files.Length <= keepMax) return;
                Array.Sort(files, (a, b) => b.LastWriteTimeUtc.CompareTo(a.LastWriteTimeUtc));
                for (int i = keepMax; i < files.Length; i++)
                {
                    if (!string.Equals(files[i].FullName, activeFile, StringComparison.OrdinalIgnoreCase))
                    {
                        try { files[i].Delete(); } catch { }
                    }
                }
            }
            catch { }
        }

        private string HttpGetString(string url, int timeoutMs)
        {
            HttpWebRequest req = (HttpWebRequest)WebRequest.Create(url);
            req.Method = "GET";
            req.UserAgent = UserAgent;
            req.Accept = "application/json, text/plain, */*";
            req.Timeout = timeoutMs;
            req.ReadWriteTimeout = timeoutMs;
            req.AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate;
            using (HttpWebResponse resp = (HttpWebResponse)req.GetResponse())
            using (Stream stream = resp.GetResponseStream())
            using (StreamReader reader = new StreamReader(stream, Encoding.UTF8))
            {
                return reader.ReadToEnd();
            }
        }

        private static Dictionary<string, object> ParseJsonObject(string json)
        {
            JavaScriptSerializer ser = new JavaScriptSerializer();
            ser.MaxJsonLength = int.MaxValue;
            return ser.Deserialize<Dictionary<string, object>>(json);
        }

        private static string GetString(Dictionary<string, object> dict, string key)
        {
            object val;
            if (dict.TryGetValue(key, out val) && val != null) return val.ToString();
            return string.Empty;
        }

        private static int GetInt(Dictionary<string, object> dict, string key)
        {
            object val;
            if (dict.TryGetValue(key, out val) && val != null)
            {
                int n;
                if (int.TryParse(val.ToString(), out n)) return n;
            }
            return 0;
        }

        private static string CleanText(string s)
        {
            if (string.IsNullOrEmpty(s)) return string.Empty;
            s = s.Replace("&quot;", "\"").Replace("&#39;", "'").Replace("&amp;", "&");
            int underCount = 0;
            for (int i = 0; i < s.Length; i++) if (s[i] == '_') underCount++;
            if (underCount >= 3) s = s.Replace('_', ' ');
            s = s.Replace("\r", " ").Replace("\n", " ").Trim();
            while (s.Contains("  ")) s = s.Replace("  ", " ");
            if (s.Length > 70) s = s.Substring(0, 67) + "...";
            return s;
        }
    }
}
