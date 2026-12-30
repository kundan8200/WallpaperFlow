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
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 14) WallpaperFlow/1.6";
    private static final int MIN_FULL_SECONDS = 60;
    private static final int MAX_FULL_SECONDS = 900;

    public List<MusicTrack> searchOnline(String query, String language, String categoryId) {
        List<MusicTrack> combined = new ArrayList<>();
        String lang = (language == null || language.isEmpty()) ? "All" : language;
        String trimmed = query != null ? query.trim() : "";
        MusicCategory cat = MusicCategory.findById(categoryId);

        try {
            if (!trimmed.isEmpty()) {
                String q = buildQuery(trimmed, lang);
                combined.addAll(searchAudius(q, lang, cat.id, 25));
            } else if (cat.id.equals("all") && lang.equalsIgnoreCase("All")) {
                // Balanced full-length mix across Hindi, Punjabi & Trending English/Global
                combined.addAll(searchAudius("hindi song", "Hindi", "all", 10));
                combined.addAll(searchAudius("punjabi song", "Punjabi", "all", 10));
                combined.addAll(fetchAudiusTrending(10));
            } else if (!cat.id.equals("all") && lang.equalsIgnoreCase("All")) {
                // Automatically blend Hindi + Punjabi + Global full-length songs for the chosen category!
                combined.addAll(searchAudius(cat.hindiQuery, "Hindi", cat.id, 9));
                combined.addAll(searchAudius(cat.punjabiQuery, "Punjabi", cat.id, 9));
                combined.addAll(searchAudius(cat.englishQuery, "English", cat.id, 9));
                if (combined.size() < 6 && !cat.allQuery.isEmpty()) {
                    combined.addAll(searchAudius(cat.allQuery, "English", cat.id, 12));
                }
            } else {
                String catQuery = cat.getQueryForLanguage(lang);
                if (catQuery == null || catQuery.isEmpty()) catQuery = buildQuery("", lang);
                combined.addAll(searchAudius(catQuery, lang, cat.id, 22));
                if (combined.size() < 4 && !cat.allQuery.isEmpty()) {
                    combined.addAll(searchAudius(cat.allQuery, lang, cat.id, 14));
                }
                if (combined.size() < 4) {
                    String broader = lang.equalsIgnoreCase("Hindi") ? "hindi song"
                            : lang.equalsIgnoreCase("Punjabi") ? "punjabi song"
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
        return unique;
    }

    public List<MusicTrack> loadLocalAudio(Context context) {
        List<MusicTrack> list = new ArrayList<>();
        try {
            ContentResolver cr = context.getContentResolver();
            Uri uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
            String[] proj = new String[]{
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.DATA
            };
            String sel = MediaStore.Audio.Media.IS_MUSIC + "!=0";
            Cursor c = cr.query(uri, proj, sel, null, MediaStore.Audio.Media.DATE_ADDED + " DESC");
            if (c != null) {
                int count = 0;
                while (c.moveToNext() && count < 250) {
                    long id = c.getLong(0);
                    String title = c.getString(1);
                    String artist = c.getString(2);
                    String album = c.getString(3);
                    long durMs = c.getLong(4);
                    String data = c.getString(5);

                    if (durMs < 15000) continue; // Skip short ringtones/alerts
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
                values.put(MediaStore.Audio.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_MUSIC + "/WallpaperFlow");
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
                return "Music/WallpaperFlow/" + displayName;
            } else {
                java.io.File dir = new java.io.File(
                        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC),
                        "WallpaperFlow");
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
        if (lang.equalsIgnoreCase("English")) return "english pop song";
        return "hindi punjabi english";
    }

    public static String guessLanguage(String text, String fallback) {
        String s = (text != null ? text : "").toLowerCase();
        String[] punjabi = new String[]{"punjabi", "diljit", "sidhu", "moosewala", "karan aujla", "ap dhillon", "shubh", "bhangra", "jatt", "ammy virk", "b praak"};
        for (String k : punjabi) if (s.contains(k)) return "Punjabi";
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
