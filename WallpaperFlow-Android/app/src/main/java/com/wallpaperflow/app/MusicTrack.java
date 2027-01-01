package com.wallpaperflow.app;

import org.json.JSONObject;
import java.net.URLEncoder;
import java.util.Locale;

public class MusicTrack {
    public String id = "";
    public String title = "Unknown Track";
    public String artist = "Unknown Artist";
    public String album = "";
    public String language = "Unknown"; // Hindi, English, Punjabi, Gujarati, Japanese, etc.
    public String mood = "Mix";
    public String streamUrl = "";
    public String artworkUrl = "";
    public int durationSeconds = 0;
    public String source = "Local";
    public boolean isPreview = false;
    public boolean isLocal = false;

    // v4.1.0 unified search & discovery fields
    public String playbackType = "FULL"; // FULL, PREVIEW, METADATA, VIDEO
    public String lyricSnippet = "";
    public int matchPercent = 0;
    public String releaseYear = "";
    public String videoId = "";
    public String channelTitle = "";
    public boolean isOfficial = false;

    public boolean isPlayableAudio() {
        return !isLocal ? (streamUrl != null && !streamUrl.isEmpty() && !"METADATA".equalsIgnoreCase(playbackType) && !"VIDEO".equalsIgnoreCase(playbackType))
                : (streamUrl != null && !streamUrl.isEmpty());
    }

    public String getBadgeText() {
        String dur = "";
        if (durationSeconds > 0) {
            dur = String.format(Locale.US, "%d:%02d • ", durationSeconds / 60, durationSeconds % 60);
        }
        if (isLocal) return dur + "LOCAL • FULL";
        if ("VIDEO".equalsIgnoreCase(playbackType)) return dur + "YOUTUBE VIDEO" + (isOfficial ? " • OFFICIAL" : "");
        if ("METADATA".equalsIgnoreCase(playbackType)) return dur + "METADATA ONLY";
        if ("Archive".equalsIgnoreCase(source)) return dur + "ARCHIVE • HQ MP3";
        if ("Jamendo".equalsIgnoreCase(source)) return dur + "JAMENDO • HQ";
        if ("Audius".equalsIgnoreCase(source)) return dur + "AUDIUS • 320K HQ";
        if (isPreview) return dur + "PREVIEW";
        return dur + "FULL • HQ";
    }

    public String getSpotifySearchUrl() {
        try {
            return "https://open.spotify.com/search/" + URLEncoder.encode((title + " " + artist).trim(), "UTF-8");
        } catch (Exception e) {
            return "https://open.spotify.com/";
        }
    }

    public String getYouTubeSearchUrl() {
        try {
            return "https://www.youtube.com/results?search_query=" + URLEncoder.encode((title + " " + artist + " official audio").trim(), "UTF-8");
        } catch (Exception e) {
            return "https://www.youtube.com/";
        }
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("title", title);
            o.put("artist", artist);
            o.put("album", album);
            o.put("language", language);
            o.put("mood", mood);
            o.put("streamUrl", streamUrl);
            o.put("artworkUrl", artworkUrl);
            o.put("durationSeconds", durationSeconds);
            o.put("source", source);
            o.put("isPreview", isPreview);
            o.put("isLocal", isLocal);
            o.put("playbackType", playbackType);
            o.put("releaseYear", releaseYear);
        } catch (Exception ignored) {}
        return o;
    }

    public static MusicTrack fromJson(JSONObject o) {
        if (o == null) return null;
        MusicTrack t = new MusicTrack();
        t.id = o.optString("id", "");
        t.title = o.optString("title", "Unknown Track");
        t.artist = o.optString("artist", "Unknown Artist");
        t.album = o.optString("album", "");
        t.language = o.optString("language", "Unknown");
        t.mood = o.optString("mood", "Mix");
        t.streamUrl = o.optString("streamUrl", "");
        t.artworkUrl = o.optString("artworkUrl", "");
        t.durationSeconds = o.optInt("durationSeconds", 0);
        t.source = o.optString("source", "Online");
        t.isPreview = o.optBoolean("isPreview", false);
        t.isLocal = o.optBoolean("isLocal", false);
        t.playbackType = o.optString("playbackType", "FULL");
        t.releaseYear = o.optString("releaseYear", "");
        return t;
    }
}
