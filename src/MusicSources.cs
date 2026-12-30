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
        private const string UserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) WallpaperFlow/2.3";
        private const int MinFullTrackSeconds = 60;
        private const int MaxFullTrackSeconds = 900;

        public string LastCorrectedQuery { get; private set; }
        public string JamendoClientId { get; set; }

        public MusicSources()
        {
            LastCorrectedQuery = string.Empty;
            JamendoClientId = string.Empty;
            try
            {
                ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072;
                ServicePointManager.Expect100Continue = false;
            }
            catch { }
        }

        public List<MusicTrack> SearchOnline(string query, string language, string categoryId)
        {
            LastCorrectedQuery = string.Empty;
            List<MusicTrack> combined = new List<MusicTrack>();
            string lang = string.IsNullOrEmpty(language) ? "All" : language;
            string trimmed = (query ?? string.Empty).Trim();
            MusicCategory cat = MusicCategory.FindById(categoryId);

            try
            {
                if (!string.IsNullOrEmpty(trimmed))
                {
                    // Multi-pass smart fuzzy search (NO artificial "hindi"/"punjabi" suffix!)
                    // 1. Direct query on Audius
                    combined.AddRange(SearchAudius(trimmed, lang, cat.Id, 16));

                    // 2. Spell-correction & related artist hints (metadata only — ZERO 30s previews added!)
                    List<string> hints = FetchSpellAndRelatedHints(trimmed, lang);
                    string primaryCorrected = string.Empty;
                    int hintCalls = 0;
                    foreach (string hint in hints)
                    {
                        if (hintCalls >= 3) break;
                        if (string.IsNullOrEmpty(hint)) continue;
                        if (string.Equals(hint, trimmed, StringComparison.OrdinalIgnoreCase)) continue;

                        if (string.IsNullOrEmpty(primaryCorrected))
                        {
                            primaryCorrected = hint;
                        }
                        combined.AddRange(SearchAudius(hint, lang, cat.Id, 12));
                        hintCalls++;
                    }

                    if (!string.IsNullOrEmpty(primaryCorrected) &&
                        FuzzySimilarity(primaryCorrected, trimmed) < 0.92)
                    {
                        LastCorrectedQuery = primaryCorrected;
                    }

                    // 3. Fallback: try individual longest keyword if still sparse
                    if (combined.Count < 4)
                    {
                        string[] words = trimmed.Split(new char[] { ' ', '-', '_' }, StringSplitOptions.RemoveEmptyEntries);
                        string longest = string.Empty;
                        foreach (string w in words)
                        {
                            if (w.Length > longest.Length) longest = w;
                        }
                        if (!string.IsNullOrEmpty(longest) && longest.Length >= 3)
                        {
                            combined.AddRange(SearchAudius(longest, lang, cat.Id, 14));
                        }
                    }

                    // 4. Multi-website expansion: Archive.org (Netlabels/Open Music) + Jamendo (if configured)
                    try
                    {
                        string archQ = !string.IsNullOrEmpty(primaryCorrected) ? primaryCorrected : trimmed;
                        combined.AddRange(SearchArchiveOrg(archQ, lang, cat.Id, 6));
                    }
                    catch { }

                    if (!string.IsNullOrEmpty(JamendoClientId))
                    {
                        try
                        {
                            string jamQ = !string.IsNullOrEmpty(primaryCorrected) ? primaryCorrected : trimmed;
                            combined.AddRange(SearchJamendo(jamQ, lang, cat.Id, 8));
                        }
                        catch { }
                    }

                    // 5. Final fallback: never return an empty screen if Audius is reachable
                    if (combined.Count == 0)
                    {
                        string broader = string.Equals(lang, "Hindi", StringComparison.OrdinalIgnoreCase) ? "hindi song"
                            : string.Equals(lang, "Punjabi", StringComparison.OrdinalIgnoreCase) ? "punjabi song"
                            : string.Equals(lang, "Gujarati", StringComparison.OrdinalIgnoreCase) ? "gujarati"
                            : "english pop song";
                        combined.AddRange(SearchAudius(broader, lang, cat.Id, 12));
                    }
                }
                else if (cat.Id == "all" && string.Equals(lang, "All", StringComparison.OrdinalIgnoreCase))
                {
                    // Balanced full-length mix across Hindi, Punjabi, Gujarati, Audius Trending & Archive.org
                    combined.AddRange(SearchAudius("hindi song", "Hindi", "all", 8));
                    combined.AddRange(SearchAudius("punjabi song", "Punjabi", "all", 7));
                    combined.AddRange(SearchAudius("gujarati", "Gujarati", "all", 7));
                    combined.AddRange(FetchAudiusTrending(6));
                    try { combined.AddRange(SearchArchiveOrg("dance music", "English", "all", 4)); } catch { }
                    if (!string.IsNullOrEmpty(JamendoClientId))
                    {
                        try { combined.AddRange(SearchJamendo("pop", "English", "all", 6)); } catch { }
                    }
                }
                else if (cat.Id != "all" && string.Equals(lang, "All", StringComparison.OrdinalIgnoreCase))
                {
                    // Blend Hindi + Punjabi + Gujarati + Global tracks automatically across websites!
                    combined.AddRange(SearchAudius(cat.HindiQuery, "Hindi", cat.Id, 7));
                    combined.AddRange(SearchAudius(cat.PunjabiQuery, "Punjabi", cat.Id, 6));
                    combined.AddRange(SearchAudius(cat.GujaratiQuery, "Gujarati", cat.Id, 6));
                    combined.AddRange(SearchAudius(cat.EnglishQuery, "English", cat.Id, 6));
                    try { combined.AddRange(SearchArchiveOrg(cat.AllQuery, "English", cat.Id, 4)); } catch { }
                    if (!string.IsNullOrEmpty(JamendoClientId))
                    {
                        try { combined.AddRange(SearchJamendo(cat.AllQuery, "English", cat.Id, 6)); } catch { }
                    }
                    if (combined.Count < 6 && !string.IsNullOrEmpty(cat.AllQuery))
                    {
                        combined.AddRange(SearchAudius(cat.AllQuery, "English", cat.Id, 12));
                    }
                }
                else
                {
                    string catQuery = cat.GetQueryForLanguage(lang);
                    if (string.IsNullOrEmpty(catQuery)) catQuery = BuildQuery(string.Empty, lang);
                    combined.AddRange(SearchAudius(catQuery, lang, cat.Id, 18));
                    if (string.Equals(lang, "Gujarati", StringComparison.OrdinalIgnoreCase) && combined.Count < 8)
                    {
                        combined.AddRange(SearchAudius("dandiya", "Gujarati", cat.Id, 10));
                        combined.AddRange(SearchAudius("gujarati", "Gujarati", cat.Id, 10));
                    }
                    try { combined.AddRange(SearchArchiveOrg(catQuery, lang, cat.Id, 5)); } catch { }
                    if (!string.IsNullOrEmpty(JamendoClientId))
                    {
                        try { combined.AddRange(SearchJamendo(catQuery, lang, cat.Id, 6)); } catch { }
                    }
                    if (combined.Count < 4 && !string.IsNullOrEmpty(cat.AllQuery))
                    {
                        combined.AddRange(SearchAudius(cat.AllQuery, lang, cat.Id, 14));
                    }
                    if (combined.Count < 4)
                    {
                        string broader = string.Equals(lang, "Hindi", StringComparison.OrdinalIgnoreCase) ? "hindi song"
                            : string.Equals(lang, "Punjabi", StringComparison.OrdinalIgnoreCase) ? "punjabi song"
                            : string.Equals(lang, "Gujarati", StringComparison.OrdinalIgnoreCase) ? "gujarati"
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

            if (!string.IsNullOrEmpty(trimmed))
            {
                string rankTarget = !string.IsNullOrEmpty(LastCorrectedQuery) ? LastCorrectedQuery : trimmed;
                RankByFuzzyRelevance(unique, trimmed, rankTarget);
            }

            return unique;
        }

        // Uses iTunes Search strictly as a read-only spell-correction & related-artist hint lookup.
        // Zero 30s previews are ever added to the playable track list.
        private List<string> FetchSpellAndRelatedHints(string rawQuery, string language)
        {
            List<string> hints = new List<string>();
            HashSet<string> seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            try
            {
                string encoded = Uri.EscapeDataString(rawQuery);
                string country = (string.Equals(language, "English", StringComparison.OrdinalIgnoreCase)) ? "US" : "IN";
                string url = string.Format("https://itunes.apple.com/search?term={0}&media=music&entity=song&country={1}&limit=5", encoded, country);
                string json = HttpGetString(url, 7000);
                if (string.IsNullOrEmpty(json)) return hints;

                Dictionary<string, object> root = ParseJsonObject(json);
                if (root == null || !root.ContainsKey("results")) return hints;
                ArrayList results = root["results"] as ArrayList;
                if (results == null) return hints;

                string primaryArtist = string.Empty;
                foreach (object obj in results)
                {
                    Dictionary<string, object> item = obj as Dictionary<string, object>;
                    if (item == null) continue;
                    string trackName = StripParenthetical(GetString(item, "trackName"));
                    string artistName = GetString(item, "artistName");
                    int ampIdx = artistName.IndexOfAny(new char[] { ',', '&' });
                    string mainArtist = ampIdx > 0 ? artistName.Substring(0, ampIdx).Trim() : artistName.Trim();

                    if (!string.IsNullOrEmpty(trackName) && seen.Add(trackName))
                    {
                        hints.Add(trackName);
                    }
                    if (string.IsNullOrEmpty(primaryArtist) && !string.IsNullOrEmpty(mainArtist))
                    {
                        primaryArtist = mainArtist;
                    }
                    if (hints.Count >= 2) break;
                }

                if (!string.IsNullOrEmpty(primaryArtist))
                {
                    if (hints.Count > 0)
                    {
                        string combo = hints[0] + " " + primaryArtist;
                        if (seen.Add(combo)) hints.Insert(1, combo);
                    }
                    if (seen.Add(primaryArtist)) hints.Add(primaryArtist);
                }
            }
            catch { }
            return hints;
        }

        private static string StripParenthetical(string s)
        {
            if (string.IsNullOrEmpty(s)) return string.Empty;
            int idx = s.IndexOf('(');
            if (idx > 2) s = s.Substring(0, idx);
            int br = s.IndexOf('[');
            if (br > 2) s = s.Substring(0, br);
            return s.Trim();
        }

        public static void RankByFuzzyRelevance(List<MusicTrack> tracks, string rawQuery, string correctedQuery)
        {
            if (tracks == null || tracks.Count <= 1) return;
            Dictionary<string, double> scores = new Dictionary<string, double>(StringComparer.OrdinalIgnoreCase);
            foreach (MusicTrack t in tracks)
            {
                if (t == null || scores.ContainsKey(t.Id)) continue;
                double s1 = ComputeRelevanceScore(t, rawQuery);
                double s2 = string.IsNullOrEmpty(correctedQuery) ? 0 : ComputeRelevanceScore(t, correctedQuery);
                scores[t.Id] = Math.Max(s1, s2 * 0.98);
            }
            tracks.Sort((a, b) =>
            {
                double sa = (a != null && scores.ContainsKey(a.Id)) ? scores[a.Id] : 0;
                double sb = (b != null && scores.ContainsKey(b.Id)) ? scores[b.Id] : 0;
                return sb.CompareTo(sa);
            });
        }

        public static double ComputeRelevanceScore(MusicTrack t, string query)
        {
            if (t == null || string.IsNullOrEmpty(query)) return 0;
            string q = NormalizeForMatch(query);
            string title = NormalizeForMatch(t.Title);
            string artist = NormalizeForMatch(t.Artist);
            string combined = (title + " " + artist).Trim();

            double score = 0;
            if (title == q) score += 100;
            else if (title.StartsWith(q)) score += 70;
            else if (title.Contains(q)) score += 55;
            else if (combined.Contains(q)) score += 40;

            string[] qTokens = q.Split(new char[] { ' ' }, StringSplitOptions.RemoveEmptyEntries);
            string[] tTokens = combined.Split(new char[] { ' ' }, StringSplitOptions.RemoveEmptyEntries);
            if (qTokens.Length > 0 && tTokens.Length > 0)
            {
                double tokenSum = 0;
                foreach (string qt in qTokens)
                {
                    double bestTok = 0;
                    foreach (string tt in tTokens)
                    {
                        if (tt == qt) { bestTok = 1.0; break; }
                        if (tt.StartsWith(qt) || qt.StartsWith(tt)) bestTok = Math.Max(bestTok, 0.85);
                        else bestTok = Math.Max(bestTok, FuzzySimilarity(qt, tt));
                    }
                    tokenSum += bestTok;
                }
                score += (tokenSum / qTokens.Length) * 45.0;
            }

            score += FuzzySimilarity(q, title) * 20.0;
            return score;
        }

        public static double FuzzySimilarity(string a, string b)
        {
            string s1 = NormalizeForMatch(a);
            string s2 = NormalizeForMatch(b);
            if (s1.Length == 0 || s2.Length == 0) return 0;
            if (s1 == s2) return 1.0;
            int maxLen = Math.Max(s1.Length, s2.Length);
            if (maxLen > 48)
            {
                s1 = s1.Length > 48 ? s1.Substring(0, 48) : s1;
                s2 = s2.Length > 48 ? s2.Substring(0, 48) : s2;
                maxLen = Math.Max(s1.Length, s2.Length);
            }
            int dist = LevenshteinDistance(s1, s2);
            return Math.Max(0.0, 1.0 - ((double)dist / maxLen));
        }

        private static string NormalizeForMatch(string s)
        {
            if (string.IsNullOrEmpty(s)) return string.Empty;
            StringBuilder sb = new StringBuilder(s.Length);
            bool lastSpace = true;
            foreach (char ch in s.ToLowerInvariant())
            {
                if (char.IsLetterOrDigit(ch))
                {
                    sb.Append(ch);
                    lastSpace = false;
                }
                else if (!lastSpace)
                {
                    sb.Append(' ');
                    lastSpace = true;
                }
            }
            return sb.ToString().Trim();
        }

        private static int LevenshteinDistance(string s, string t)
        {
            int n = s.Length;
            int m = t.Length;
            int[] prev = new int[m + 1];
            int[] curr = new int[m + 1];
            for (int j = 0; j <= m; j++) prev[j] = j;
            for (int i = 1; i <= n; i++)
            {
                curr[0] = i;
                char sc = s[i - 1];
                for (int j = 1; j <= m; j++)
                {
                    int cost = (sc == t[j - 1]) ? 0 : 1;
                    int del = prev[j] + 1;
                    int ins = curr[j - 1] + 1;
                    int sub = prev[j - 1] + cost;
                    curr[j] = Math.Min(Math.Min(del, ins), sub);
                }
                int[] tmp = prev;
                prev = curr;
                curr = tmp;
            }
            return prev[m];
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
                        if (IsCallRecordingOrVoiceMemo(file)) continue;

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

        // Internet Archive Music (collection: audio_music OR netlabels) — full-length legal MP3s
        private static bool IsCallRecordingOrVoiceMemo(string fullPath)
        {
            if (string.IsNullOrEmpty(fullPath)) return false;
            string p = fullPath.ToLowerInvariant().Replace('\\', '/');
            string fileName = Path.GetFileName(fullPath).ToLowerInvariant();

            string[] blockedPaths = new string[]
            {
                "/call", "call_rec", "callrec", "call rec", "call-rec", "callrecording", "call_recording",
                "record/call", "records/call", "recordings/call", "call log", "calllog",
                "sound_recorder", "soundrecorder", "sound recorder",
                "voice_recorder", "voicerecorder", "voice recorder",
                "voice_memo", "voicememo", "voice memo", "voicenotes", "voice notes",
                "cubeacr", "cube_acr", "truecaller", "whatsapp voice", "whatsapp audio",
                "phone_record", "telephony", "/recordings/", "/recorder/"
            };
            foreach (string bp in blockedPaths)
            {
                if (p.Contains(bp)) return true;
            }

            if (fileName.StartsWith("call_") || fileName.StartsWith("call-") || fileName.StartsWith("call ")
                || fileName.StartsWith("rec_") || fileName.StartsWith("recording_")
                || fileName.StartsWith("ptt-") || fileName.StartsWith("cr_"))
            {
                return true;
            }
            return false;
        }

        private List<MusicTrack> SearchArchiveOrg(string query, string defaultLanguage, string categoryId, int maxCount)
        {
            List<MusicTrack> list = new List<MusicTrack>();
            string q = (query ?? string.Empty).Trim();
            if (string.IsNullOrEmpty(q)) q = "music";
            string rawSearch = string.Format("mediatype:audio AND collection:(audio_music OR netlabels) AND ({0}) AND format:MP3", q);
            string url = "https://archive.org/advancedsearch.php?q=" + Uri.EscapeDataString(rawSearch)
                + "&fl[]=identifier,title,creator&rows=6&output=json";

            string json = HttpGetString(url, 8000);
            if (string.IsNullOrEmpty(json)) return list;

            Dictionary<string, object> root = ParseJsonObject(json);
            if (root == null || !root.ContainsKey("response")) return list;
            Dictionary<string, object> resp = root["response"] as Dictionary<string, object>;
            if (resp == null || !resp.ContainsKey("docs")) return list;
            ArrayList docs = resp["docs"] as ArrayList;
            if (docs == null) return list;

            int checkedItems = 0;
            foreach (object obj in docs)
            {
                if (list.Count >= maxCount || checkedItems >= 3) break;
                Dictionary<string, object> doc = obj as Dictionary<string, object>;
                if (doc == null) continue;

                string identifier = GetString(doc, "identifier");
                string itemTitle = GetString(doc, "title");
                string creator = GetString(doc, "creator");
                if (string.IsNullOrEmpty(identifier) || string.IsNullOrEmpty(itemTitle)) continue;

                string lower = (identifier + " " + itemTitle).ToLowerInvariant();
                if (lower.Contains("none legible") || lower.Contains("news") || lower.Contains("podcast") ||
                    lower.Contains("episode") || lower.Contains("interview") || identifier.StartsWith("78_"))
                {
                    continue;
                }

                checkedItems++;
                try
                {
                    string metaJson = HttpGetString("https://archive.org/metadata/" + Uri.EscapeDataString(identifier), 7000);
                    if (string.IsNullOrEmpty(metaJson)) continue;
                    Dictionary<string, object> meta = ParseJsonObject(metaJson);
                    if (meta == null || !meta.ContainsKey("files")) continue;
                    ArrayList files = meta["files"] as ArrayList;
                    if (files == null) continue;

                    foreach (object fObj in files)
                    {
                        if (list.Count >= maxCount) break;
                        Dictionary<string, object> f = fObj as Dictionary<string, object>;
                        if (f == null) continue;
                        string fname = GetString(f, "name");
                        if (!fname.EndsWith(".mp3", StringComparison.OrdinalIgnoreCase)) continue;
                        string sourceType = GetString(f, "source");
                        if (!string.IsNullOrEmpty(sourceType) && !string.Equals(sourceType, "original", StringComparison.OrdinalIgnoreCase)) continue;

                        double durD = 0;
                        double.TryParse(GetString(f, "length"), System.Globalization.NumberStyles.Any, System.Globalization.CultureInfo.InvariantCulture, out durD);
                        int dur = (int)Math.Round(durD);
                        if (dur < MinFullTrackSeconds || dur > MaxFullTrackSeconds) continue;

                        string trackTitle = Path.GetFileNameWithoutExtension(fname);
                        if (trackTitle.Length < 3) trackTitle = itemTitle;
                        string artist = string.IsNullOrEmpty(creator) ? "Internet Archive" : creator;
                        string streamUrl = "https://archive.org/download/" + Uri.EscapeDataString(identifier) + "/" + Uri.EscapeDataString(fname);

                        list.Add(new MusicTrack
                        {
                            Id = "archive:" + (identifier + "/" + fname).GetHashCode().ToString("X"),
                            Title = CleanText(trackTitle),
                            Artist = CleanText(artist),
                            Album = CleanText(itemTitle),
                            Language = GuessLanguage(trackTitle + " " + artist, defaultLanguage == "All" ? "English" : defaultLanguage),
                            Mood = MusicCategory.GuessMood(trackTitle + " " + itemTitle, categoryId),
                            StreamUrl = streamUrl,
                            ArtworkUrl = "https://archive.org/services/img/" + Uri.EscapeDataString(identifier),
                            DurationSeconds = dur,
                            Source = "Archive",
                            IsPreview = false,
                            IsLocal = false
                        });
                        break; // Take the best track per release so variety stays high
                    }
                }
                catch { }
            }
            return list;
        }

        // Jamendo Music API (optional free key from developer.jamendo.com — 600,000+ original full tracks)
        private List<MusicTrack> SearchJamendo(string query, string defaultLanguage, string categoryId, int maxCount)
        {
            List<MusicTrack> list = new List<MusicTrack>();
            if (string.IsNullOrEmpty(JamendoClientId)) return list;
            string q = Uri.EscapeDataString((query ?? string.Empty).Trim());
            string url = string.Format(
                "https://api.jamendo.com/v3.0/tracks/?client_id={0}&format=json&limit={1}&search={2}&audioformat=mp32",
                Uri.EscapeDataString(JamendoClientId.Trim()), maxCount, q);

            string json = HttpGetString(url, 8000);
            if (string.IsNullOrEmpty(json)) return list;
            Dictionary<string, object> root = ParseJsonObject(json);
            if (root == null || !root.ContainsKey("results")) return list;
            ArrayList results = root["results"] as ArrayList;
            if (results == null) return list;

            foreach (object obj in results)
            {
                Dictionary<string, object> item = obj as Dictionary<string, object>;
                if (item == null) continue;
                string id = GetString(item, "id");
                string title = GetString(item, "name");
                string artist = GetString(item, "artist_name");
                string audioUrl = GetString(item, "audio");
                int dur = GetInt(item, "duration");
                if (string.IsNullOrEmpty(id) || string.IsNullOrEmpty(audioUrl)) continue;
                if (dur > 0 && (dur < MinFullTrackSeconds || dur > MaxFullTrackSeconds)) continue;

                list.Add(new MusicTrack
                {
                    Id = "jamendo:" + id,
                    Title = CleanText(title),
                    Artist = CleanText(artist),
                    Album = CleanText(GetString(item, "album_name")),
                    Language = GuessLanguage(title + " " + artist, defaultLanguage == "All" ? "English" : defaultLanguage),
                    Mood = MusicCategory.GuessMood(title + " " + artist, categoryId),
                    StreamUrl = audioUrl,
                    ArtworkUrl = GetString(item, "album_image"),
                    DurationSeconds = dur,
                    Source = "Jamendo",
                    IsPreview = false,
                    IsLocal = false
                });
            }
            return list;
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
            if (string.Equals(language, "Gujarati", StringComparison.OrdinalIgnoreCase)) return "gujarati";
            if (string.Equals(language, "English", StringComparison.OrdinalIgnoreCase)) return "english pop song";
            return "hindi punjabi gujarati english";
        }

        public static string GuessLanguage(string text, string fallback)
        {
            string s = (text ?? string.Empty).ToLowerInvariant();
            string[] gujaratiKeys = new string[] { "gujarati", "garba", "dandiya", "navratri", "dayro", "sanedo", "aditya gadhvi", "kinjal dave", "jignesh kaviraj", "geeta rabari", "kirtidan", "osman mir", "falguni pathak", "jigardan", "gujju" };
            foreach (string k in gujaratiKeys) if (s.Contains(k)) return "Gujarati";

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
