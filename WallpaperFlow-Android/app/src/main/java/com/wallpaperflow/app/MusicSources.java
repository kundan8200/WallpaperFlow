package com.wallpaperflow.app;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Full-length, legal, ad-free, zero-API-key music library sources for Android (NO 30-second previews!):
// 1. Phone MediaStore local MP3/M4A/FLAC songs (100% full-length offline)
// 2. Audius public API (full-length 1–15 min ad-free MP3 streams with full timeline)
public class MusicSources {
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 14) YUME/4.0";
    private static final int MIN_FULL_SECONDS = 60;
    private static final int MAX_FULL_SECONDS = 900;

    private volatile String lastCorrectedQuery = "";
    private volatile String jamendoClientId = "";

    public String getLastCorrectedQuery() {
        return lastCorrectedQuery;
    }

    public void setJamendoClientId(String id) {
        this.jamendoClientId = id != null ? id.trim() : "";
    }

    // Paginated All-Songs loader (supports scalable Load More beyond 25/50 songs!)
    public List<MusicTrack> searchOnlinePaged(String query, String language, int page) {
        List<MusicTrack> out = new ArrayList<>();
        String q = (query != null && !query.trim().isEmpty()) ? query.trim()
                : (language != null && !language.equalsIgnoreCase("All") ? YumeData.findLanguage(language).defaultQuery : "pop");
        String lang = (language == null || language.isEmpty()) ? "All" : language;
        int safePage = Math.max(0, page);
        try {
            String encoded = URLEncoder.encode(q, "UTF-8");
            String path = "/v1/tracks/search?query=" + encoded + "&app_name=YUME&limit=30&offset=" + (safePage * 30);
            out.addAll(fetchAudiusEndpoint(path, lang, "all", 30));
        } catch (Exception ignored) {}
        if (safePage > 0 && out.isEmpty()) {
            // Pull another mood/language slice from Archive.org for extra depth
            try { out.addAll(searchArchiveOrg(q + " " + (safePage + 1), lang, "all", 8)); } catch (Exception ignored) {}
        } else if (safePage == 0) {
            try { out.addAll(searchArchiveOrg(q, lang, "all", 6)); } catch (Exception ignored) {}
            if (jamendoClientId != null && !jamendoClientId.isEmpty()) {
                try { out.addAll(searchJamendo(q, lang, "all", 10)); } catch (Exception ignored) {}
            }
        }
        List<MusicTrack> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MusicTrack t : out) {
            if (t == null || t.id.isEmpty() || t.streamUrl.isEmpty() || t.isPreview) continue;
            if (t.durationSeconds > 0 && (t.durationSeconds < MIN_FULL_SECONDS || t.durationSeconds > MAX_FULL_SECONDS)) continue;
            if (seen.add(t.id)) unique.add(t);
        }
        return unique;
    }

    public List<MusicTrack> searchOnline(String query, String language, String categoryId) {
        lastCorrectedQuery = "";
        List<MusicTrack> combined = new ArrayList<>();
        String lang = (language == null || language.isEmpty()) ? "All" : language;
        String trimmed = query != null ? query.trim() : "";
        MusicCategory cat = MusicCategory.findById(categoryId);

        try {
            if (!trimmed.isEmpty()) {
                // Multi-pass fuzzy search (NO artificial "hindi"/"punjabi" suffix!)
                // 1. Direct query on Audius
                combined.addAll(searchAudius(trimmed, lang, cat.id, 16));

                // 2. Spell-correction & related-artist hints (metadata ONLY — ZERO 30s previews added!)
                List<String> hints = fetchSpellAndRelatedHints(trimmed, lang);
                String primaryCorrected = "";
                int hintCalls = 0;
                for (String hint : hints) {
                    if (hintCalls >= 3) break;
                    if (hint == null || hint.isEmpty() || hint.equalsIgnoreCase(trimmed)) continue;
                    if (primaryCorrected.isEmpty()) primaryCorrected = hint;
                    combined.addAll(searchAudius(hint, lang, cat.id, 12));
                    hintCalls++;
                }

                if (!primaryCorrected.isEmpty() && fuzzySimilarity(primaryCorrected, trimmed) < 0.92) {
                    lastCorrectedQuery = primaryCorrected;
                }

                // 3. Longest keyword fallback if still sparse
                if (combined.size() < 4) {
                    String[] words = trimmed.split("[\\s\\-_]+");
                    String longest = "";
                    for (String w : words) {
                        if (w.length() > longest.length()) longest = w;
                    }
                    if (longest.length() >= 3) {
                        combined.addAll(searchAudius(longest, lang, cat.id, 14));
                    }
                }

                // 4. Multi-website expansion: Archive.org (Netlabels/Open Music) + Jamendo (if configured)
                try {
                    String archQ = !primaryCorrected.isEmpty() ? primaryCorrected : trimmed;
                    combined.addAll(searchArchiveOrg(archQ, lang, cat.id, 6));
                } catch (Exception ignored) {}

                if (jamendoClientId != null && !jamendoClientId.isEmpty()) {
                    try {
                        String jamQ = !primaryCorrected.isEmpty() ? primaryCorrected : trimmed;
                        combined.addAll(searchJamendo(jamQ, lang, cat.id, 8));
                    } catch (Exception ignored) {}
                }

                // 5. Final fallback so search never shows an empty list
                if (combined.isEmpty()) {
                    String broader = lang.equalsIgnoreCase("Hindi") ? "hindi song"
                            : lang.equalsIgnoreCase("Punjabi") ? "punjabi song"
                            : lang.equalsIgnoreCase("Gujarati") ? "gujarati"
                            : "english pop song";
                    combined.addAll(searchAudius(broader, lang, cat.id, 12));
                }
            } else if (cat.id.equals("all") && lang.equalsIgnoreCase("All")) {
                combined.addAll(searchAudius("hindi song", "Hindi", "all", 8));
                combined.addAll(searchAudius("punjabi song", "Punjabi", "all", 7));
                combined.addAll(searchAudius("gujarati", "Gujarati", "all", 7));
                combined.addAll(fetchAudiusTrending(6));
                try { combined.addAll(searchArchiveOrg("dance music", "English", "all", 4)); } catch (Exception ignored) {}
                if (jamendoClientId != null && !jamendoClientId.isEmpty()) {
                    try { combined.addAll(searchJamendo("pop", "English", "all", 6)); } catch (Exception ignored) {}
                }
            } else if (!cat.id.equals("all") && lang.equalsIgnoreCase("All")) {
                combined.addAll(searchAudius(cat.hindiQuery, "Hindi", cat.id, 7));
                combined.addAll(searchAudius(cat.punjabiQuery, "Punjabi", cat.id, 6));
                combined.addAll(searchAudius(cat.gujaratiQuery, "Gujarati", cat.id, 6));
                combined.addAll(searchAudius(cat.englishQuery, "English", cat.id, 6));
                try { combined.addAll(searchArchiveOrg(cat.allQuery, "English", cat.id, 4)); } catch (Exception ignored) {}
                if (jamendoClientId != null && !jamendoClientId.isEmpty()) {
                    try { combined.addAll(searchJamendo(cat.allQuery, "English", cat.id, 6)); } catch (Exception ignored) {}
                }
                if (combined.size() < 6 && !cat.allQuery.isEmpty()) {
                    combined.addAll(searchAudius(cat.allQuery, "English", cat.id, 12));
                }
            } else {
                String catQuery = cat.getQueryForLanguage(lang);
                if (catQuery == null || catQuery.isEmpty()) catQuery = buildQuery("", lang);
                combined.addAll(searchAudius(catQuery, lang, cat.id, 18));
                if ("Gujarati".equalsIgnoreCase(lang) && combined.size() < 8) {
                    combined.addAll(searchAudius("dandiya", "Gujarati", cat.id, 10));
                    combined.addAll(searchAudius("gujarati", "Gujarati", cat.id, 10));
                }
                try { combined.addAll(searchArchiveOrg(catQuery, lang, cat.id, 5)); } catch (Exception ignored) {}
                if (jamendoClientId != null && !jamendoClientId.isEmpty()) {
                    try { combined.addAll(searchJamendo(catQuery, lang, cat.id, 6)); } catch (Exception ignored) {}
                }
                if (combined.size() < 4 && !cat.allQuery.isEmpty()) {
                    combined.addAll(searchAudius(cat.allQuery, lang, cat.id, 14));
                }
                if (combined.size() < 4) {
                    String broader = lang.equalsIgnoreCase("Hindi") ? "hindi song"
                            : lang.equalsIgnoreCase("Punjabi") ? "punjabi song"
                            : lang.equalsIgnoreCase("Gujarati") ? "gujarati"
                            : "english pop song";
                    combined.addAll(searchAudius(broader, lang, cat.id, 12));
                }
            }
        } catch (Exception ignored) {}

        List<MusicTrack> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MusicTrack t : combined) {
            if (t == null || t.id.isEmpty() || t.streamUrl.isEmpty() || t.isPreview) continue;
            if (t.durationSeconds > 0 && (t.durationSeconds < MIN_FULL_SECONDS || t.durationSeconds > MAX_FULL_SECONDS)) continue;
            if (seen.add(t.id)) {
                unique.add(t);
            }
        }

        if (!trimmed.isEmpty()) {
            String target = !lastCorrectedQuery.isEmpty() ? lastCorrectedQuery : trimmed;
            rankByFuzzyRelevance(unique, trimmed, target);
        }

        return unique;
    }

    // Uses iTunes Search strictly as a read-only spell-correction & related-artist hint lookup.
    // ZERO 30-second previews are ever added to the playable track list.
    private List<String> fetchSpellAndRelatedHints(String rawQuery, String language) {
        List<String> hints = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try {
            String encoded = URLEncoder.encode(rawQuery, "UTF-8");
            String country = "English".equalsIgnoreCase(language) ? "US" : "IN";
            String url = "https://itunes.apple.com/search?term=" + encoded + "&media=music&entity=song&country=" + country + "&limit=5";
            String json = httpGetString(url, 7000);
            if (json == null || json.isEmpty()) return hints;

            JSONObject root = new JSONObject(json);
            JSONArray results = root.optJSONArray("results");
            if (results == null) return hints;

            String primaryArtist = "";
            for (int i = 0; i < results.length(); i++) {
                JSONObject item = results.optJSONObject(i);
                if (item == null) continue;
                String trackName = stripParenthetical(item.optString("trackName", ""));
                String artistName = item.optString("artistName", "");
                String mainArtist = artistName.split("[,&]")[0].trim();

                if (!trackName.isEmpty() && seen.add(trackName.toLowerCase())) {
                    hints.add(trackName);
                }
                if (primaryArtist.isEmpty() && !mainArtist.isEmpty()) {
                    primaryArtist = mainArtist;
                }
                if (hints.size() >= 2) break;
            }

            if (!primaryArtist.isEmpty()) {
                if (!hints.isEmpty()) {
                    String combo = hints.get(0) + " " + primaryArtist;
                    if (seen.add(combo.toLowerCase())) hints.add(1, combo);
                }
                if (seen.add(primaryArtist.toLowerCase())) hints.add(primaryArtist);
            }
        } catch (Exception ignored) {}
        return hints;
    }

    private static String stripParenthetical(String s) {
        if (s == null || s.isEmpty()) return "";
        int p = s.indexOf('(');
        if (p > 2) s = s.substring(0, p);
        int b = s.indexOf('[');
        if (b > 2) s = s.substring(0, b);
        return s.trim();
    }

    public static void rankByFuzzyRelevance(List<MusicTrack> tracks, final String rawQuery, final String correctedQuery) {
        if (tracks == null || tracks.size() <= 1) return;
        final java.util.Map<String, Double> scores = new java.util.HashMap<>();
        for (MusicTrack t : tracks) {
            if (t == null || scores.containsKey(t.id)) continue;
            double s1 = computeRelevanceScore(t, rawQuery);
            double s2 = (correctedQuery != null && !correctedQuery.isEmpty()) ? computeRelevanceScore(t, correctedQuery) : 0.0;
            scores.put(t.id, Math.max(s1, s2 * 0.98));
        }
        java.util.Collections.sort(tracks, new java.util.Comparator<MusicTrack>() {
            @Override
            public int compare(MusicTrack a, MusicTrack b) {
                double sa = (a != null && scores.containsKey(a.id)) ? scores.get(a.id) : 0.0;
                double sb = (b != null && scores.containsKey(b.id)) ? scores.get(b.id) : 0.0;
                return Double.compare(sb, sa);
            }
        });
    }

    public static double computeRelevanceScore(MusicTrack t, String query) {
        if (t == null || query == null || query.isEmpty()) return 0.0;
        String q = normalizeForMatch(query);
        String title = normalizeForMatch(t.title);
        String artist = normalizeForMatch(t.artist);
        String combined = (title + " " + artist).trim();

        double score = 0.0;
        if (title.equals(q)) score += 100.0;
        else if (title.startsWith(q)) score += 70.0;
        else if (title.contains(q)) score += 55.0;
        else if (combined.contains(q)) score += 40.0;

        String[] qTokens = q.split("\\s+");
        String[] tTokens = combined.split("\\s+");
        if (qTokens.length > 0 && tTokens.length > 0) {
            double sum = 0.0;
            for (String qt : qTokens) {
                double best = 0.0;
                for (String tt : tTokens) {
                    if (tt.equals(qt)) { best = 1.0; break; }
                    if (tt.startsWith(qt) || qt.startsWith(tt)) best = Math.max(best, 0.85);
                    else best = Math.max(best, fuzzySimilarity(qt, tt));
                }
                sum += best;
            }
            score += (sum / qTokens.length) * 45.0;
        }
        score += fuzzySimilarity(q, title) * 20.0;
        return score;
    }

    public static double fuzzySimilarity(String a, String b) {
        String s1 = normalizeForMatch(a);
        String s2 = normalizeForMatch(b);
        if (s1.isEmpty() || s2.isEmpty()) return 0.0;
        if (s1.equals(s2)) return 1.0;
        if (s1.length() > 48) s1 = s1.substring(0, 48);
        if (s2.length() > 48) s2 = s2.substring(0, 48);
        int maxLen = Math.max(s1.length(), s2.length());
        int dist = levenshtein(s1, s2);
        return Math.max(0.0, 1.0 - ((double) dist / maxLen));
    }

    private static String normalizeForMatch(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(s.length());
        boolean lastSpace = true;
        for (int i = 0; i < s.length(); i++) {
            char ch = Character.toLowerCase(s.charAt(i));
            if (Character.isLetterOrDigit(ch)) {
                sb.append(ch);
                lastSpace = false;
            } else if (!lastSpace) {
                sb.append(' ');
                lastSpace = true;
            }
        }
        return sb.toString().trim();
    }

    private static int levenshtein(String s, String t) {
        int n = s.length();
        int m = t.length();
        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            char sc = s.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                int cost = (sc == t.charAt(j - 1)) ? 0 : 1;
                int del = prev[j] + 1;
                int ins = curr[j - 1] + 1;
                int sub = prev[j - 1] + cost;
                curr[j] = Math.min(Math.min(del, ins), sub);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[m];
    }

    public List<MusicTrack> loadLocalAudio(Context context) {
        List<MusicTrack> list = new ArrayList<>();
        try {
            ContentResolver cr = context.getContentResolver();
            Uri uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
            List<String> projList = new ArrayList<>();
            projList.add(MediaStore.Audio.Media._ID);
            projList.add(MediaStore.Audio.Media.TITLE);
            projList.add(MediaStore.Audio.Media.ARTIST);
            projList.add(MediaStore.Audio.Media.ALBUM);
            projList.add(MediaStore.Audio.Media.DURATION);
            projList.add(MediaStore.Audio.Media.DATA);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                projList.add(MediaStore.Audio.Media.RELATIVE_PATH);
            }
            String[] proj = projList.toArray(new String[0]);

            // Exclude ringtones, alarms, notifications, and podcasts at query level
            String sel = MediaStore.Audio.Media.IS_MUSIC + "!=0"
                    + " AND " + MediaStore.Audio.Media.IS_RINGTONE + "=0"
                    + " AND " + MediaStore.Audio.Media.IS_ALARM + "=0"
                    + " AND " + MediaStore.Audio.Media.IS_NOTIFICATION + "=0";
            Cursor c = cr.query(uri, proj, sel, null, MediaStore.Audio.Media.DATE_ADDED + " DESC");
            if (c != null) {
                int relIdx = -1;
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    relIdx = c.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH);
                }
                int count = 0;
                while (c.moveToNext() && count < 250) {
                    long id = c.getLong(0);
                    String title = c.getString(1);
                    String artist = c.getString(2);
                    String album = c.getString(3);
                    long durMs = c.getLong(4);
                    String data = c.getString(5);
                    String relPath = (relIdx >= 0) ? c.getString(relIdx) : "";

                    if (durMs < 30000) continue; // Skip short alerts/voice clips

                    // Strictly block call recordings, voice memos, and recorder folders!
                    if (isCallRecordingOrVoiceMemo(data, relPath, title, album)) {
                        continue;
                    }

                    MusicTrack t = new MusicTrack();
                    t.id = "local:" + id;
                    t.title = (title != null && !title.isEmpty()) ? title : "Audio Track";
                    t.artist = (artist != null && !artist.equals("<unknown>")) ? artist : "Local Library";
                    t.album = album != null ? album : "";
                    t.durationSeconds = (int) (durMs / 1000L);
                    t.streamUrl = (data != null && !data.isEmpty())
                            ? data
                            : Uri.withAppendedPath(uri, String.valueOf(id)).toString();
                    t.language = guessLanguage((data != null ? data : "") + " " + t.title + " " + t.artist, "Other");
                    t.mood = MusicCategory.guessMood((data != null ? data : "") + " " + t.title + " " + t.artist, "all");
                    t.source = "Local";
                    t.isLocal = true;
                    t.isPreview = false;
                    list.add(t);
                    count++;
                }
                c.close();
            }
        } catch (Exception ignored) {}
        return list;
    }

    public static boolean isCallRecordingOrVoiceMemo(String fullPath, String relPath, String title, String album) {
        String p = ((fullPath != null ? fullPath : "") + " " + (relPath != null ? relPath : "")).toLowerCase().replace('\\', '/');
        String meta = ((title != null ? title : "") + " " + (album != null ? album : "")).toLowerCase();
        String combined = p + " " + meta;

        // Block known call recording & voice recorder directories/apps across Samsung, Xiaomi, OnePlus, Realme, Oppo, Vivo, etc.
        String[] blockedPaths = new String[]{
                "/call", "call_rec", "callrec", "call rec", "call-rec", "callrecording", "call_recording",
                "record/call", "records/call", "recordings/call", "call log", "calllog",
                "sound_recorder", "soundrecorder", "sound recorder",
                "voice_recorder", "voicerecorder", "voice recorder",
                "voice_memo", "voicememo", "voice memo", "voicenotes", "voice notes",
                "miui/sound_recorder", "recordings/", "/record/", "/recorder/",
                "cubeacr", "cube_acr", "acr/", "callu", "truecaller",
                "whatsapp voice", "whatsapp audio", "ptt-", "audiorecord", "phone_record", "telephony"
        };
        for (String bp : blockedPaths) {
            if (p.contains(bp)) return true;
        }

        // Block filenames/albums typical of call recordings & voice notes
        String[] blockedMeta = new String[]{
                "call recording", "call_recording", "call record", "call_rec",
                "voice recording", "voice memo", "sound recorder", "auto call", "incoming call", "outgoing call"
        };
        for (String bm : blockedMeta) {
            if (combined.contains(bm)) return true;
        }

        // Block phone-number-based filenames (e.g. "+919876543210_...", "9876543210-2026...")
        String t = (title != null ? title : "").trim();
        if (t.matches(".*(\\+\\d{1,3}[\\s\\-]?)?\\d{8,13}.*")) {
            // Allow normal 4-digit years (like 2024/2026); block 8+ consecutive digits typical of phone numbers / timestamps
            if (t.toLowerCase().contains("call") || t.toLowerCase().contains("rec") || t.matches("^\\+?\\d[\\d\\s\\-_()]{7,}.*")) {
                return true;
            }
        }
        String fileLower = "";
        if (fullPath != null && !fullPath.isEmpty()) {
            int slash = Math.max(fullPath.lastIndexOf('/'), fullPath.lastIndexOf('\\'));
            fileLower = (slash >= 0 ? fullPath.substring(slash + 1) : fullPath).toLowerCase();
        }
        if (fileLower.startsWith("call_") || fileLower.startsWith("call-") || fileLower.startsWith("call ")
                || fileLower.startsWith("rec_") || fileLower.startsWith("recording_") || fileLower.startsWith("ptt-")
                || fileLower.startsWith("cr_") || fileLower.matches("^\\+?\\d{8,}.*")) {
            return true;
        }

        return false;
    }

    // Internet Archive Music (collection: audio_music OR netlabels) — full-length legal MP3s
    private List<MusicTrack> searchArchiveOrg(String query, String defaultLang, String categoryId, int maxCount) {
        List<MusicTrack> list = new ArrayList<>();
        try {
            String q = (query != null && !query.trim().isEmpty()) ? query.trim() : "music";
            String raw = "mediatype:audio AND collection:(audio_music OR netlabels) AND (" + q + ") AND format:MP3";
            String url = "https://archive.org/advancedsearch.php?q=" + URLEncoder.encode(raw, "UTF-8")
                    + "&fl[]=identifier,title,creator&rows=6&output=json";
            String json = httpGetString(url, 8000);
            if (json == null || json.isEmpty()) return list;

            JSONObject root = new JSONObject(json);
            JSONObject resp = root.optJSONObject("response");
            if (resp == null) return list;
            JSONArray docs = resp.optJSONArray("docs");
            if (docs == null) return list;

            int checked = 0;
            for (int i = 0; i < docs.length() && list.size() < maxCount && checked < 3; i++) {
                JSONObject doc = docs.optJSONObject(i);
                if (doc == null) continue;
                String identifier = doc.optString("identifier", "");
                String itemTitle = doc.optString("title", "");
                String creator = doc.optString("creator", "");
                if (identifier.isEmpty() || itemTitle.isEmpty()) continue;

                String lower = (identifier + " " + itemTitle).toLowerCase();
                if (lower.contains("none legible") || lower.contains("news") || lower.contains("podcast")
                        || lower.contains("episode") || lower.contains("interview") || identifier.startsWith("78_")) {
                    continue;
                }

                checked++;
                try {
                    String metaJson = httpGetString("https://archive.org/metadata/" + URLEncoder.encode(identifier, "UTF-8"), 7000);
                    if (metaJson == null || metaJson.isEmpty()) continue;
                    JSONObject meta = new JSONObject(metaJson);
                    JSONArray files = meta.optJSONArray("files");
                    if (files == null) continue;

                    for (int j = 0; j < files.length() && list.size() < maxCount; j++) {
                        JSONObject f = files.optJSONObject(j);
                        if (f == null) continue;
                        String fname = f.optString("name", "");
                        if (!fname.toLowerCase().endsWith(".mp3")) continue;
                        String srcType = f.optString("source", "");
                        if (!srcType.isEmpty() && !srcType.equalsIgnoreCase("original")) continue;

                        double durD = 0;
                        try { durD = Double.parseDouble(f.optString("length", "0")); } catch (Exception ignored) {}
                        int dur = (int) Math.round(durD);
                        if (dur < MIN_FULL_SECONDS || dur > MAX_FULL_SECONDS) continue;

                        String title = fname.replaceAll("\\.[mM][pP]3$", "");
                        if (title.length() < 3) title = itemTitle;
                        String artist = creator.isEmpty() ? "Internet Archive" : creator;
                        String encFile = URLEncoder.encode(fname, "UTF-8").replace("+", "%20");
                        String streamUrl = "https://archive.org/download/" + URLEncoder.encode(identifier, "UTF-8") + "/" + encFile;

                        MusicTrack t = new MusicTrack();
                        t.id = "archive:" + Integer.toHexString((identifier + "/" + fname).hashCode());
                        t.title = cleanText(title);
                        t.artist = cleanText(artist);
                        t.album = cleanText(itemTitle);
                        t.language = guessLanguage(title + " " + artist, defaultLang.equals("All") ? "English" : defaultLang);
                        t.mood = MusicCategory.guessMood(title + " " + itemTitle, categoryId);
                        t.streamUrl = streamUrl;
                        t.artworkUrl = "https://archive.org/services/img/" + URLEncoder.encode(identifier, "UTF-8");
                        t.durationSeconds = dur;
                        t.source = "Archive";
                        t.isPreview = false;
                        t.isLocal = false;
                        list.add(t);
                        break;
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        return list;
    }

    // Jamendo Music API (optional free key from developer.jamendo.com — 600,000+ original full tracks)
    private List<MusicTrack> searchJamendo(String query, String defaultLang, String categoryId, int maxCount) {
        List<MusicTrack> list = new ArrayList<>();
        if (jamendoClientId == null || jamendoClientId.isEmpty()) return list;
        try {
            String url = "https://api.jamendo.com/v3.0/tracks/?client_id="
                    + URLEncoder.encode(jamendoClientId, "UTF-8")
                    + "&format=json&limit=" + maxCount
                    + "&search=" + URLEncoder.encode(query != null ? query.trim() : "", "UTF-8")
                    + "&audioformat=mp32";
            String json = httpGetString(url, 8000);
            if (json == null || json.isEmpty()) return list;
            JSONObject root = new JSONObject(json);
            JSONArray results = root.optJSONArray("results");
            if (results == null) return list;

            for (int i = 0; i < results.length(); i++) {
                JSONObject item = results.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "");
                String audioUrl = item.optString("audio", "");
                int dur = item.optInt("duration", 0);
                if (id.isEmpty() || audioUrl.isEmpty()) continue;
                if (dur > 0 && (dur < MIN_FULL_SECONDS || dur > MAX_FULL_SECONDS)) continue;

                MusicTrack t = new MusicTrack();
                t.id = "jamendo:" + id;
                t.title = cleanText(item.optString("name", "Track"));
                t.artist = cleanText(item.optString("artist_name", "Jamendo Artist"));
                t.album = cleanText(item.optString("album_name", ""));
                t.language = guessLanguage(t.title + " " + t.artist, defaultLang.equals("All") ? "English" : defaultLang);
                t.mood = MusicCategory.guessMood(t.title + " " + t.artist, categoryId);
                t.streamUrl = audioUrl;
                t.artworkUrl = item.optString("album_image", "");
                t.durationSeconds = dur;
                t.source = "Jamendo";
                t.isPreview = false;
                t.isLocal = false;
                list.add(t);
            }
        } catch (Exception ignored) {}
        return list;
    }

    private List<MusicTrack> fetchAudiusTrending(int maxCount) throws Exception {
        return fetchAudiusEndpoint("/v1/tracks/trending?app_name=WallpaperFlow", "English", "all", maxCount);
    }

    private List<MusicTrack> searchAudius(String query, String defaultLang, String categoryId, int maxCount) throws Exception {
        String encoded = URLEncoder.encode(query, "UTF-8");
        return fetchAudiusEndpoint("/v1/tracks/search?query=" + encoded + "&app_name=WallpaperFlow", defaultLang, categoryId, maxCount);
    }

    private List<MusicTrack> fetchAudiusEndpoint(String relativePath, String defaultLang, String categoryId, int maxCount) throws Exception {
        List<MusicTrack> list = new ArrayList<>();
        String[] hosts = new String[]{"https://api.audius.co", "https://discoveryprovider.audius.co"};
        String json = null;
        String activeHost = hosts[0];

        for (String host : hosts) {
            try {
                String res = httpGetString(host + relativePath, 12000);
                if (res != null && res.contains("\"data\"")) {
                    json = res;
                    activeHost = host;
                    break;
                }
            } catch (Exception ignored) {}
        }
        if (json == null) return list;

        JSONObject root = new JSONObject(json);
        JSONArray data = root.optJSONArray("data");
        if (data == null) return list;

        int added = 0;
        for (int i = 0; i < data.length() && added < maxCount; i++) {
            JSONObject item = data.optJSONObject(i);
            if (item == null) continue;
            String id = item.optString("id", "");
            String title = item.optString("title", "");
            int dur = item.optInt("duration", 0);
            if (id.isEmpty() || title.isEmpty()) continue;
            if (dur < MIN_FULL_SECONDS || dur > MAX_FULL_SECONDS) continue;

            String artist = "Audius Artist";
            JSONObject user = item.optJSONObject("user");
            if (user != null) {
                String uName = user.optString("name", "");
                if (!uName.isEmpty()) artist = uName;
            }

            String art = "";
            JSONObject artObj = item.optJSONObject("artwork");
            if (artObj != null) {
                art = artObj.optString("480x480", artObj.optString("150x150", ""));
            }

            MusicTrack t = new MusicTrack();
            t.id = "audius:" + id;
            t.title = cleanText(title);
            t.artist = cleanText(artist);
            t.album = item.optString("genre", "");
            t.language = guessLanguage(title + " " + artist, defaultLang.equals("All") ? "English" : defaultLang);
            t.mood = MusicCategory.guessMood(title + " " + artist + " " + item.optString("genre", ""), categoryId);
            t.streamUrl = activeHost + "/v1/tracks/" + URLEncoder.encode(id, "UTF-8") + "/stream?app_name=WallpaperFlow";
            t.artworkUrl = art;
            t.durationSeconds = dur;
            t.source = "Audius";
            t.isPreview = false;
            t.isLocal = false;
            list.add(t);
            added++;
        }
        return list;
    }

    public String saveTrackToPublicMusic(Context context, MusicTrack track) {
        if (track == null || track.streamUrl == null || track.streamUrl.isEmpty()) return null;
        try {
            java.io.File srcFile = downloadTrackToCache(context, track);
            if (srcFile == null || !srcFile.exists()) return null;

            String ext = ("iTunes".equals(track.source) || track.streamUrl.toLowerCase().contains(".m4a")) ? ".m4a" : ".mp3";
            String mime = ext.equals(".m4a") ? "audio/mp4" : "audio/mpeg";
            String raw = (track.artist != null && !track.artist.isEmpty() && !track.artist.equals("Local Library"))
                    ? (track.artist + " - " + track.title)
                    : track.title;
            raw = raw.replaceAll("[^a-zA-Z0-9 ._-]", "").trim();
            if (raw.isEmpty()) raw = "song_" + System.currentTimeMillis();
            if (raw.length() > 75) raw = raw.substring(0, 75).trim();
            String displayName = raw + ext;

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                android.content.ContentValues values = new android.content.ContentValues();
                values.put(MediaStore.Audio.Media.DISPLAY_NAME, displayName);
                values.put(MediaStore.Audio.Media.TITLE, track.title);
                values.put(MediaStore.Audio.Media.ARTIST, track.artist);
                values.put(MediaStore.Audio.Media.MIME_TYPE, mime);
                values.put(MediaStore.Audio.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_MUSIC + "/YUME");
                values.put(MediaStore.Audio.Media.IS_PENDING, 1);

                ContentResolver cr = context.getContentResolver();
                Uri itemUri = cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values);
                if (itemUri == null) return null;

                java.io.OutputStream os = cr.openOutputStream(itemUri);
                java.io.FileInputStream fis = new java.io.FileInputStream(srcFile);
                byte[] buf = new byte[16384];
                int n;
                while ((n = fis.read(buf)) != -1) os.write(buf, 0, n);
                fis.close();
                os.flush();
                os.close();

                values.clear();
                values.put(MediaStore.Audio.Media.IS_PENDING, 0);
                cr.update(itemUri, values, null, null);
                return "Music/YUME/" + displayName;
            } else {
                java.io.File dir = new java.io.File(
                        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC),
                        "YUME");
                if (!dir.exists()) dir.mkdirs();
                java.io.File dst = new java.io.File(dir, displayName);
                java.io.FileInputStream fis = new java.io.FileInputStream(srcFile);
                java.io.FileOutputStream fos = new java.io.FileOutputStream(dst);
                byte[] buf = new byte[16384];
                int n;
                while ((n = fis.read(buf)) != -1) fos.write(buf, 0, n);
                fis.close();
                fos.flush();
                fos.close();
                return dst.getAbsolutePath();
            }
        } catch (Exception e) {
            return null;
        }
    }

    public java.io.File downloadTrackToCache(Context context, MusicTrack track) {
        if (track == null || track.streamUrl == null || track.streamUrl.isEmpty()) return null;
        if (track.isLocal) {
            java.io.File f = new java.io.File(track.streamUrl);
            return f.exists() ? f : null;
        }
        try {
            java.io.File cacheDir = new java.io.File(context.getCacheDir(), "audio_cache");
            if (!cacheDir.exists()) cacheDir.mkdirs();

            String ext = ("iTunes".equals(track.source) || track.streamUrl.toLowerCase().contains(".m4a")) ? ".m4a" : ".mp3";
            String safeId = track.id.replaceAll("[^a-zA-Z0-9_]", "_");
            if (safeId.length() > 40) safeId = safeId.substring(0, 40);
            java.io.File outFile = new java.io.File(cacheDir, safeId + ext);

            if (outFile.exists() && outFile.length() > 15000) {
                outFile.setLastModified(System.currentTimeMillis());
                return outFile;
            }

            String finalUrl = resolveFinalUrl(track.streamUrl, 12000);
            byte[] bytes = downloadBytes(finalUrl, 40000);
            if (bytes == null || bytes.length < 10000) return null;

            java.io.File tmp = new java.io.File(cacheDir, safeId + ext + ".tmp");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp);
            fos.write(bytes);
            fos.flush();
            fos.close();

            if (outFile.exists()) outFile.delete();
            if (!tmp.renameTo(outFile)) outFile = tmp;

            cleanupCache(cacheDir, 10, outFile.getAbsolutePath());
            return outFile;
        } catch (Exception e) {
            return null;
        }
    }

    private String resolveFinalUrl(String startUrl, int timeoutMs) {
        String current = startUrl;
        for (int hops = 0; hops < 5; hops++) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(current);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setRequestProperty("User-Agent", USER_AGENT);
                int code = conn.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = conn.getHeaderField("Location");
                    if (loc != null && !loc.isEmpty()) {
                        current = new URL(url, loc).toString();
                        continue;
                    }
                }
                break;
            } catch (Exception e) {
                break;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return current;
    }

    private static void cleanupCache(java.io.File dir, int maxFiles, String keepPath) {
        java.io.File[] files = dir.listFiles();
        if (files == null || files.length <= maxFiles) return;
        java.util.Arrays.sort(files, new java.util.Comparator<java.io.File>() {
            @Override
            public int compare(java.io.File a, java.io.File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        for (int i = maxFiles; i < files.length; i++) {
            if (!files[i].getAbsolutePath().equals(keepPath)) files[i].delete();
        }
    }

    public byte[] downloadBytes(String urlStr, int timeoutMs) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return null;
            InputStream is = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            int total = 0;
            while ((n = is.read(buf)) != -1) {
                total += n;
                if (total > 28 * 1024 * 1024) break;
                out.write(buf, 0, n);
            }
            is.close();
            return out.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String httpGetString(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return sb.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String buildQuery(String raw, String lang) {
        String q = raw != null ? raw.trim() : "";
        if (!q.isEmpty()) {
            if (lang.equalsIgnoreCase("Hindi") && !q.toLowerCase().contains("hindi")) return q + " hindi";
            if (lang.equalsIgnoreCase("Punjabi") && !q.toLowerCase().contains("punjabi")) return q + " punjabi";
            return q;
        }
        if (lang.equalsIgnoreCase("Hindi")) return "hindi song";
        if (lang.equalsIgnoreCase("Punjabi")) return "punjabi song";
        if (lang.equalsIgnoreCase("Gujarati")) return "gujarati";
        if (lang.equalsIgnoreCase("English")) return "english pop song";
        return "hindi punjabi gujarati english";
    }

    public static String guessLanguage(String text, String fallback) {
        String s = (text != null ? text : "").toLowerCase();
        String[] gujarati = new String[]{"gujarati", "garba", "dandiya", "navratri", "dayro", "sanedo", "aditya gadhvi", "kinjal dave", "jignesh kaviraj", "geeta rabari", "kirtidan", "osman mir", "falguni pathak", "jigardan", "gujju"};
        for (String k : gujarati) if (s.contains(k)) return "Gujarati";
        String[] punjabi = new String[]{"punjabi", "diljit", "sidhu", "moosewala", "karan aujla", "ap dhillon", "shubh", "bhangra", "jatt", "ammy virk", "b praak"};
        for (String k : punjabi) if (s.contains(k)) return "Punjabi";
        String[] japanese = new String[]{"japanese", "jpop", "j-pop", "anime", "yoasobi", "lisa", "kenshi", "radwimps", "ado", "ost", "tokyo", "naruto", "demon slayer", "jujutsu", "attack on titan"};
        for (String k : japanese) if (s.contains(k)) return "Japanese";
        String[] korean = new String[]{"korean", "kpop", "k-pop", "bts", "blackpink", "newjeans", "stray kids", "iu", "twice", "kdrama", "seoul"};
        for (String k : korean) if (s.contains(k)) return "Korean";
        String[] marathi = new String[]{"marathi", "lavani", "ajay atul", "shreya"};
        for (String k : marathi) if (s.contains(k)) return "Marathi";
        String[] tamil = new String[]{"tamil", "kollywood", "anirudh", "yuvan", "ilaiyaraaja"};
        for (String k : tamil) if (s.contains(k)) return "Tamil";
        String[] telugu = new String[]{"telugu", "tollywood", "devi sri prasad", "thaman"};
        for (String k : telugu) if (s.contains(k)) return "Telugu";
        String[] bengali = new String[]{"bengali", "bangla", "rabindra"};
        for (String k : bengali) if (s.contains(k)) return "Bengali";
        String[] spanish = new String[]{"spanish", "reggaeton", "bad bunny", "latin"};
        for (String k : spanish) if (s.contains(k)) return "Spanish";
        String[] hindi = new String[]{"hindi", "bollywood", "arijit", "shreya", "jubin", "atif", "pritam", "neha kakkar", "armaan", "darshan", "sonu nigam", "rahman", "kishore", "lata"};
        for (String k : hindi) if (s.contains(k)) return "Hindi";
        if (fallback == null || fallback.equals("All")) return "English";
        return fallback;
    }

    private static String cleanText(String s) {
        if (s == null) return "";
        s = s.replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&");
        int under = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '_') under++;
        if (under >= 3) s = s.replace('_', ' ');
        s = s.replace('\r', ' ').replace('\n', ' ').trim();
        while (s.contains("  ")) s = s.replace("  ", " ");
        if (s.length() > 64) s = s.substring(0, 61) + "...";
        return s;
    }
}
