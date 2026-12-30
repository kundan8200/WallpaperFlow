using System;
using System.Collections;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Net;
using System.Text;
using System.Web.Script.Serialization;

namespace WallpaperFlow
{
    public class WallpaperSources
    {
        private const string UserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) WallpaperFlow/1.0";
        private readonly Random _random = new Random();
        private readonly HashSet<string> _seenUrls = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        private int _mixCounter = 0;

        public WallpaperSources()
        {
            ConfigureTls();
        }

        private static void ConfigureTls()
        {
            try
            {
                // TLS 1.2 (3072) required by modern HTTPS APIs on .NET Framework 4.x
                ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072;
                ServicePointManager.Expect100Continue = false;
            }
            catch
            {
                // Leave system default
            }
        }

        public List<WallpaperCandidate> FetchCandidates(AppSettings settings, Size screenSize)
        {
            List<WallpaperCandidate> results = new List<WallpaperCandidate>();

            List<WallpaperSourceMode> order = BuildSourceOrder(settings.SourceMode);
            foreach (WallpaperSourceMode mode in order)
            {
                try
                {
                    List<WallpaperCandidate> batch = FetchFromSingleSource(mode, settings, screenSize);
                    if (batch != null && batch.Count > 0)
                    {
                        results.AddRange(batch);
                        if (mode != WallpaperSourceMode.Picsum && results.Count >= 4)
                        {
                            break;
                        }
                    }
                }
                catch
                {
                    // Gracefully move to next source if one site is unreachable or rate-limited
                }
            }

            // Guarantee at least one Picsum candidate if everything else failed
            if (results.Count == 0)
            {
                results.Add(CreatePicsumCandidate(screenSize));
            }

            return ShuffleUnseenFirst(results);
        }

        private List<WallpaperSourceMode> BuildSourceOrder(WallpaperSourceMode selected)
        {
            List<WallpaperSourceMode> order = new List<WallpaperSourceMode>();
            if (selected == WallpaperSourceMode.SmartMix)
            {
                WallpaperSourceMode[] pool = new WallpaperSourceMode[]
                {
                    WallpaperSourceMode.BingDaily,
                    WallpaperSourceMode.Wallhaven,
                    WallpaperSourceMode.Reddit,
                    WallpaperSourceMode.Picsum
                };
                int start = _mixCounter % pool.Length;
                _mixCounter++;
                for (int i = 0; i < pool.Length; i++)
                {
                    order.Add(pool[(start + i) % pool.Length]);
                }
            }
            else
            {
                order.Add(selected);
                // Safe fallbacks if the chosen source fails temporarily
                if (selected != WallpaperSourceMode.BingDaily) order.Add(WallpaperSourceMode.BingDaily);
                if (selected != WallpaperSourceMode.Wallhaven) order.Add(WallpaperSourceMode.Wallhaven);
                if (selected != WallpaperSourceMode.Picsum) order.Add(WallpaperSourceMode.Picsum);
            }
            return order;
        }

        public List<WallpaperCandidate> SearchWallpapers(string query, string categoryId, int page, Size screenSize)
        {
            List<WallpaperCandidate> results = new List<WallpaperCandidate>();
            WallpaperCategory cat = WallpaperCategory.FindById(categoryId);
            string effectiveQuery = !string.IsNullOrEmpty(query) ? query.Trim() : cat.Query;
            bool isCustomQuery = !string.IsNullOrEmpty(query) && !string.Equals(query.Trim(), cat.Query, StringComparison.OrdinalIgnoreCase);

            // 1. Wallhaven (returns fast thumbnails + high-res full images)
            try
            {
                string sorting = isCustomQuery ? "relevance" : "toplist";
                List<WallpaperCandidate> wh = FetchWallhavenWallpapers(effectiveQuery, cat.WallhavenCategories, sorting, page, screenSize);
                if (wh != null && wh.Count > 0) results.AddRange(wh);
            }
            catch
            {
                // Continue to Reddit fallback
            }

            // 2. Reddit search / category browse
            if (results.Count < 12)
            {
                try
                {
                    List<WallpaperCandidate> rd = FetchRedditWallpapers(
                        cat.RedditSubreddits,
                        isCustomQuery ? effectiveQuery : string.Empty,
                        screenSize);
                    if (rd != null && rd.Count > 0) results.AddRange(rd);
                }
                catch
                {
                    // Continue to Bing fallback
                }
            }

            // 3. Bing fallback if both failed or returned empty
            if (results.Count == 0)
            {
                try
                {
                    List<WallpaperCandidate> bing = FetchBingWallpapers(screenSize);
                    if (bing != null) results.AddRange(bing);
                }
                catch { }
            }

            // Deduplicate by ImageUrl
            List<WallpaperCandidate> deduped = new List<WallpaperCandidate>();
            HashSet<string> seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            foreach (WallpaperCandidate c in results)
            {
                if (c != null && !string.IsNullOrEmpty(c.ImageUrl) && seen.Add(c.ImageUrl))
                {
                    deduped.Add(c);
                }
            }
            return deduped;
        }

        private List<WallpaperCandidate> FetchFromSingleSource(WallpaperSourceMode mode, AppSettings settings, Size screenSize)
        {
            WallpaperCategory cat = WallpaperCategory.FindById(settings.CategoryId);
            string query = !string.IsNullOrEmpty(settings.SearchQuery) ? settings.SearchQuery : cat.Query;
            string subs = !string.IsNullOrEmpty(settings.RedditSubreddits) ? settings.RedditSubreddits : cat.RedditSubreddits;

            switch (mode)
            {
                case WallpaperSourceMode.BingDaily:
                    return FetchBingWallpapers(screenSize);
                case WallpaperSourceMode.Wallhaven:
                    return FetchWallhavenWallpapers(query, cat.WallhavenCategories, "random", _random.Next(1, 5), screenSize);
                case WallpaperSourceMode.Reddit:
                    return FetchRedditWallpapers(subs, string.Empty, screenSize);
                case WallpaperSourceMode.Picsum:
                default:
                    List<WallpaperCandidate> list = new List<WallpaperCandidate>();
                    for (int i = 0; i < 3; i++)
                    {
                        list.Add(CreatePicsumCandidate(screenSize));
                    }
                    return list;
            }
        }

        private List<WallpaperCandidate> FetchBingWallpapers(Size screenSize)
        {
            List<WallpaperCandidate> list = new List<WallpaperCandidate>();
            int idx = _random.Next(0, 2) == 0 ? 0 : 7;
            string url = string.Format("https://www.bing.com/HPImageArchive.aspx?format=js&idx={0}&n=8&mkt=en-US", idx);
            string json = HttpGetString(url, 12000);
            if (string.IsNullOrEmpty(json)) return list;

            Dictionary<string, object> root = ParseJsonObject(json);
            if (root == null || !root.ContainsKey("images")) return list;

            ArrayList images = root["images"] as ArrayList;
            if (images == null) return list;

            foreach (object item in images)
            {
                Dictionary<string, object> img = item as Dictionary<string, object>;
                if (img == null) continue;

                string urlBase = GetString(img, "urlbase");
                string relUrl = GetString(img, "url");
                string title = GetString(img, "title");
                string copyright = GetString(img, "copyright");
                string copyrightLink = GetString(img, "copyrightlink");

                string fullUrl = string.Empty;
                string thumbUrl = string.Empty;
                if (!string.IsNullOrEmpty(urlBase))
                {
                    // Request UHD when screen exceeds 1080p, otherwise crisp 1920x1080
                    string variant = (screenSize.Width > 1920 || screenSize.Height > 1080) ? "_UHD.jpg" : "_1920x1080.jpg";
                    fullUrl = "https://www.bing.com" + urlBase + variant;
                    thumbUrl = "https://www.bing.com" + urlBase + "_640x360.jpg";
                }
                else if (!string.IsNullOrEmpty(relUrl))
                {
                    fullUrl = "https://www.bing.com" + relUrl;
                    thumbUrl = fullUrl;
                }

                if (string.IsNullOrEmpty(fullUrl)) continue;

                string displayTitle = !string.IsNullOrEmpty(title) ? title : copyright;
                if (string.IsNullOrEmpty(displayTitle)) displayTitle = "Bing Daily Wallpaper";

                list.Add(new WallpaperCandidate
                {
                    ImageUrl = fullUrl,
                    ThumbnailUrl = thumbUrl,
                    Title = CleanTitle(displayTitle),
                    Source = "Bing Daily",
                    OriginUrl = copyrightLink,
                    Width = screenSize.Width,
                    Height = screenSize.Height
                });
            }

            return list;
        }

        private List<WallpaperCandidate> FetchWallhavenWallpapers(string query, string categoriesMask, string sorting, int page, Size screenSize)
        {
            List<WallpaperCandidate> list = new List<WallpaperCandidate>();
            int minW = Math.Max(1280, Math.Min(1920, screenSize.Width));
            int minH = Math.Max(720, Math.Min(1080, screenSize.Height));
            if (page < 1) page = 1;
            string catMask = string.IsNullOrEmpty(categoriesMask) ? "100" : categoriesMask;
            string sortMode = string.IsNullOrEmpty(sorting) ? "random" : sorting;
            string encodedQuery = Uri.EscapeDataString((query ?? string.Empty).Trim());

            string url = string.Format(
                "https://wallhaven.cc/api/v1/search?q={0}&categories={1}&purity=100&atleast={2}x{3}&ratios=16x9,16x10&sorting={4}&page={5}",
                encodedQuery, catMask, minW, minH, sortMode, page);

            string json = HttpGetString(url, 15000);
            if (string.IsNullOrEmpty(json)) return list;

            Dictionary<string, object> root = ParseJsonObject(json);
            if (root == null || !root.ContainsKey("data")) return list;

            ArrayList data = root["data"] as ArrayList;
            if (data == null || data.Count == 0)
            {
                // Retry without strict ratio/min-size filter for rare queries
                string relaxedUrl = string.Format(
                    "https://wallhaven.cc/api/v1/search?q={0}&categories={1}&purity=100&sorting={2}&page={3}",
                    encodedQuery, catMask, sortMode, page);
                json = HttpGetString(relaxedUrl, 15000);
                if (string.IsNullOrEmpty(json)) return list;
                root = ParseJsonObject(json);
                if (root == null || !root.ContainsKey("data")) return list;
                data = root["data"] as ArrayList;
                if (data == null) return list;
            }

            foreach (object item in data)
            {
                Dictionary<string, object> wp = item as Dictionary<string, object>;
                if (wp == null) continue;

                string path = GetString(wp, "path");
                if (string.IsNullOrEmpty(path)) continue;

                string thumbUrl = path;
                if (wp.ContainsKey("thumbs"))
                {
                    Dictionary<string, object> thumbs = wp["thumbs"] as Dictionary<string, object>;
                    if (thumbs != null)
                    {
                        string small = GetString(thumbs, "small");
                        string large = GetString(thumbs, "large");
                        if (!string.IsNullOrEmpty(small)) thumbUrl = small;
                        else if (!string.IsNullOrEmpty(large)) thumbUrl = large;
                    }
                }

                int w = GetInt(wp, "dimension_x");
                int h = GetInt(wp, "dimension_y");
                string id = GetString(wp, "id");
                string pageUrl = GetString(wp, "url");
                string category = GetString(wp, "category");

                string title = string.IsNullOrEmpty(query)
                    ? string.Format("Wallhaven {0} ({1})", id, category)
                    : string.Format("{0} — #{1}", CapitalizeWords(query), id);

                list.Add(new WallpaperCandidate
                {
                    ImageUrl = path,
                    ThumbnailUrl = thumbUrl,
                    Title = CleanTitle(title),
                    Source = "Wallhaven",
                    OriginUrl = pageUrl,
                    Width = w,
                    Height = h
                });
            }

            return list;
        }

        private List<WallpaperCandidate> FetchRedditWallpapers(string subreddits, string searchQuery, Size screenSize)
        {
            List<WallpaperCandidate> list = new List<WallpaperCandidate>();
            string cleanedSubs = (subreddits ?? "wallpapers+EarthPorn").Trim().Trim('/');
            if (string.IsNullOrEmpty(cleanedSubs)) cleanedSubs = "wallpapers+EarthPorn";

            string url;
            if (!string.IsNullOrEmpty(searchQuery))
            {
                string encoded = Uri.EscapeDataString(searchQuery.Trim());
                url = string.Format("https://www.reddit.com/r/{0}/search.json?q={1}&restrict_sr=1&sort=top&t=all&limit=30&raw_json=1", cleanedSubs, encoded);
            }
            else
            {
                string[] sorts = new string[] { "hot", "top" };
                string sort = sorts[_random.Next(sorts.Length)];
                url = sort == "top"
                    ? string.Format("https://www.reddit.com/r/{0}/top.json?t=week&limit=40&raw_json=1", cleanedSubs)
                    : string.Format("https://www.reddit.com/r/{0}/hot.json?limit=40&raw_json=1", cleanedSubs);
            }

            string json = HttpGetString(url, 15000);
            if (string.IsNullOrEmpty(json)) return list;

            Dictionary<string, object> root = ParseJsonObject(json);
            if (root == null || !root.ContainsKey("data")) return list;

            Dictionary<string, object> rootData = root["data"] as Dictionary<string, object>;
            if (rootData == null || !rootData.ContainsKey("children")) return list;

            ArrayList children = rootData["children"] as ArrayList;
            if (children == null) return list;

            foreach (object childObj in children)
            {
                Dictionary<string, object> child = childObj as Dictionary<string, object>;
                if (child == null || !child.ContainsKey("data")) continue;

                Dictionary<string, object> post = child["data"] as Dictionary<string, object>;
                if (post == null) continue;

                if (GetBool(post, "over_18") || GetBool(post, "stickied")) continue;

                string imgUrl = GetString(post, "url_overridden_by_dest");
                if (string.IsNullOrEmpty(imgUrl)) imgUrl = GetString(post, "url");
                if (string.IsNullOrEmpty(imgUrl)) continue;

                string lower = imgUrl.ToLowerInvariant();
                if (!lower.EndsWith(".jpg") && !lower.EndsWith(".jpeg") && !lower.EndsWith(".png"))
                {
                    continue;
                }

                // Prefer landscape high-res using Reddit's preview metadata when present
                int w = 0;
                int h = 0;
                string thumbUrl = string.Empty;
                Dictionary<string, object> preview = post.ContainsKey("preview") ? post["preview"] as Dictionary<string, object> : null;
                if (preview != null && preview.ContainsKey("images"))
                {
                    ArrayList pImgs = preview["images"] as ArrayList;
                    if (pImgs != null && pImgs.Count > 0)
                    {
                        Dictionary<string, object> firstImg = pImgs[0] as Dictionary<string, object>;
                        if (firstImg != null)
                        {
                            if (firstImg.ContainsKey("source"))
                            {
                                Dictionary<string, object> src = firstImg["source"] as Dictionary<string, object>;
                                if (src != null)
                                {
                                    w = GetInt(src, "width");
                                    h = GetInt(src, "height");
                                }
                            }
                            if (firstImg.ContainsKey("resolutions"))
                            {
                                ArrayList resList = firstImg["resolutions"] as ArrayList;
                                if (resList != null && resList.Count > 0)
                                {
                                    int pick = Math.Min(2, resList.Count - 1);
                                    Dictionary<string, object> rObj = resList[pick] as Dictionary<string, object>;
                                    if (rObj != null) thumbUrl = GetString(rObj, "url");
                                }
                            }
                        }
                    }
                }
                if (string.IsNullOrEmpty(thumbUrl)) thumbUrl = imgUrl;

                if (w > 0 && h > 0)
                {
                    double ratio = (double)w / (double)h;
                    if (w < 1280 || h < 720 || ratio < 1.25 || ratio > 2.6) continue;
                }

                string title = GetString(post, "title");
                string sub = GetString(post, "subreddit");
                string permalink = GetString(post, "permalink");

                list.Add(new WallpaperCandidate
                {
                    ImageUrl = imgUrl,
                    ThumbnailUrl = thumbUrl,
                    Title = CleanTitle(title),
                    Source = string.IsNullOrEmpty(sub) ? "Reddit" : "r/" + sub,
                    OriginUrl = string.IsNullOrEmpty(permalink) ? imgUrl : "https://www.reddit.com" + permalink,
                    Width = w,
                    Height = h
                });
            }

            return list;
        }

        private WallpaperCandidate CreatePicsumCandidate(Size screenSize)
        {
            int w = Math.Max(1280, screenSize.Width);
            int h = Math.Max(720, screenSize.Height);
            int seed = _random.Next(1, 1000000);
            string url = string.Format("https://picsum.photos/seed/{0}/{1}/{2}.jpg", seed, w, h);
            return new WallpaperCandidate
            {
                ImageUrl = url,
                ThumbnailUrl = string.Format("https://picsum.photos/seed/{0}/480/270.jpg", seed),
                Title = string.Format("Curated Photo #{0}", seed),
                Source = "Picsum Photos",
                OriginUrl = "https://picsum.photos/",
                Width = w,
                Height = h
            };
        }

        public void MarkSeen(string url)
        {
            if (string.IsNullOrEmpty(url)) return;
            if (_seenUrls.Count > 300)
            {
                _seenUrls.Clear();
            }
            _seenUrls.Add(url);
        }

        private List<WallpaperCandidate> ShuffleUnseenFirst(List<WallpaperCandidate> items)
        {
            List<WallpaperCandidate> unseen = new List<WallpaperCandidate>();
            List<WallpaperCandidate> seen = new List<WallpaperCandidate>();

            foreach (WallpaperCandidate c in items)
            {
                if (c == null || string.IsNullOrEmpty(c.ImageUrl)) continue;
                if (_seenUrls.Contains(c.ImageUrl))
                    seen.Add(c);
                else
                    unseen.Add(c);
            }

            ShuffleInPlace(unseen);
            ShuffleInPlace(seen);
            unseen.AddRange(seen);
            return unseen;
        }

        private void ShuffleInPlace(List<WallpaperCandidate> list)
        {
            for (int i = list.Count - 1; i > 0; i--)
            {
                int j = _random.Next(i + 1);
                WallpaperCandidate tmp = list[i];
                list[i] = list[j];
                list[j] = tmp;
            }
        }

        public string HttpGetString(string url, int timeoutMs)
        {
            HttpWebRequest request = (HttpWebRequest)WebRequest.Create(url);
            request.Method = "GET";
            request.UserAgent = UserAgent;
            request.Accept = "application/json, text/plain, */*";
            request.Timeout = timeoutMs;
            request.ReadWriteTimeout = timeoutMs;
            request.AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate;

            using (HttpWebResponse response = (HttpWebResponse)request.GetResponse())
            using (Stream stream = response.GetResponseStream())
            using (StreamReader reader = new StreamReader(stream, Encoding.UTF8))
            {
                return reader.ReadToEnd();
            }
        }

        public byte[] HttpGetBytes(string url, int timeoutMs)
        {
            HttpWebRequest request = (HttpWebRequest)WebRequest.Create(url);
            request.Method = "GET";
            request.UserAgent = UserAgent;
            request.Accept = "image/jpeg, image/png, image/webp, image/*;q=0.8";
            request.Timeout = timeoutMs;
            request.ReadWriteTimeout = timeoutMs;
            request.AllowAutoRedirect = true;

            using (HttpWebResponse response = (HttpWebResponse)request.GetResponse())
            using (Stream stream = response.GetResponseStream())
            using (MemoryStream ms = new MemoryStream())
            {
                byte[] buffer = new byte[16384];
                int read;
                int total = 0;
                const int maxBytes = 25 * 1024 * 1024; // 25 MB safety limit
                while ((read = stream.Read(buffer, 0, buffer.Length)) > 0)
                {
                    total += read;
                    if (total > maxBytes)
                    {
                        throw new InvalidDataException("Image exceeded size limit.");
                    }
                    ms.Write(buffer, 0, read);
                }
                return ms.ToArray();
            }
        }

        private static Dictionary<string, object> ParseJsonObject(string json)
        {
            JavaScriptSerializer serializer = new JavaScriptSerializer();
            serializer.MaxJsonLength = int.MaxValue;
            return serializer.Deserialize<Dictionary<string, object>>(json);
        }

        private static string GetString(Dictionary<string, object> dict, string key)
        {
            object val;
            if (dict.TryGetValue(key, out val) && val != null)
            {
                return val.ToString();
            }
            return string.Empty;
        }

        private static int GetInt(Dictionary<string, object> dict, string key)
        {
            object val;
            if (dict.TryGetValue(key, out val) && val != null)
            {
                int parsed;
                if (int.TryParse(val.ToString(), out parsed)) return parsed;
            }
            return 0;
        }

        private static bool GetBool(Dictionary<string, object> dict, string key)
        {
            object val;
            if (dict.TryGetValue(key, out val) && val != null)
            {
                bool parsed;
                if (bool.TryParse(val.ToString(), out parsed)) return parsed;
            }
            return false;
        }

        private static string CleanTitle(string raw)
        {
            if (string.IsNullOrEmpty(raw)) return "Wallpaper";
            string s = raw.Replace("\r", " ").Replace("\n", " ").Trim();
            while (s.Contains("  ")) s = s.Replace("  ", " ");
            if (s.Length > 110) s = s.Substring(0, 107) + "...";
            return s;
        }

        private static string CapitalizeWords(string input)
        {
            if (string.IsNullOrEmpty(input)) return string.Empty;
            string[] parts = input.Trim().Split(new char[] { ' ' }, StringSplitOptions.RemoveEmptyEntries);
            for (int i = 0; i < parts.Length; i++)
            {
                string p = parts[i];
                if (p.Length > 1)
                    parts[i] = char.ToUpper(p[0]) + p.Substring(1).ToLower();
                else
                    parts[i] = p.ToUpper();
            }
            return string.Join(" ", parts);
        }
    }
}
