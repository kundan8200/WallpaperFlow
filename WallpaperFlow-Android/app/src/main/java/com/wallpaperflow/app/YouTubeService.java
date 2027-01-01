package com.wallpaperflow.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

// Authorized YouTube Data API v3 Music Video discovery + official embed URL builder.
// NEVER extracts YouTube audio or bypasses playback restrictions!
public class YouTubeService {

    public static class VideoSearchResult {
        public final List<MusicTrack> videos = new ArrayList<>();
        public String error = "";
        public boolean missingApiKey = false;
    }

    public VideoSearchResult searchMusicVideos(String query, String apiKey, int maxResults) {
        VideoSearchResult res = new VideoSearchResult();
        if (apiKey == null || apiKey.trim().isEmpty()) {
            res.missingApiKey = true;
            res.error = "Add a free YouTube Data API v3 key in Settings → Sources to load live embedded music videos.";
            return res;
        }
        String q = query != null ? query.trim() : "";
        if (q.isEmpty()) return res;

        try {
            String url = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&videoCategoryId=10"
                    + "&videoEmbeddable=true&maxResults=" + Math.max(1, Math.min(15, maxResults))
                    + "&q=" + URLEncoder.encode(q, "UTF-8")
                    + "&key=" + URLEncoder.encode(apiKey.trim(), "UTF-8");
            String json = MusicSources.httpGetStatic(url, 10000);
            if (json == null || json.isEmpty()) {
                res.error = "YouTube API returned no response (check API key quota or network).";
                return res;
            }
            JSONObject root = new JSONObject(json);
            if (root.has("error")) {
                res.error = root.optJSONObject("error").optString("message", "YouTube API error");
                return res;
            }
            JSONArray items = root.optJSONArray("items");
            if (items == null) return res;

            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                JSONObject idObj = item.optJSONObject("id");
                JSONObject snip = item.optJSONObject("snippet");
                if (idObj == null || snip == null) continue;
                String videoId = idObj.optString("videoId", "");
                String title = snip.optString("title", "");
                String channel = snip.optString("channelTitle", "");
                if (videoId.isEmpty() || title.isEmpty()) continue;

                String thumb = "";
                JSONObject thumbs = snip.optJSONObject("thumbnails");
                if (thumbs != null) {
                    if (thumbs.has("high")) thumb = thumbs.getJSONObject("high").optString("url", "");
                    else if (thumbs.has("medium")) thumb = thumbs.getJSONObject("medium").optString("url", "");
                    else if (thumbs.has("default")) thumb = thumbs.getJSONObject("default").optString("url", "");
                }

                MusicTrack t = new MusicTrack();
                t.id = "yt:" + videoId;
                t.videoId = videoId;
                t.title = decodeHtml(title);
                t.artist = decodeHtml(channel);
                t.channelTitle = t.artist;
                t.artworkUrl = thumb;
                t.source = "YouTube";
                t.playbackType = "VIDEO";
                t.language = MusicSources.guessLanguage(t.title + " " + t.artist, "Unknown");
                String low = (t.title + " " + t.channelTitle).toLowerCase();
                t.isOfficial = low.contains("official music video") || low.contains("official video")
                        || low.contains("official audio") || low.contains("vevo") || low.contains("t-series")
                        || low.contains("sony music") || low.contains("zee music");
                res.videos.add(t);
            }
        } catch (Exception e) {
            res.error = "YouTube search failed: " + e.getMessage();
        }
        return res;
    }

    public static String getOfficialEmbedUrl(String videoId) {
        return "https://www.youtube-nocookie.com/embed/" + videoId + "?autoplay=1&rel=0&modestbranding=1";
    }

    private static String decodeHtml(String s) {
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">");
    }
}
