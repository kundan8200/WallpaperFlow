package com.wallpaperflow.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

// On-device Spotify-style Smart Radio recommendation algorithm.
public class MusicRecommender {
    private static final String PREF = "wallpaperflow_music_taste";
    private final SharedPreferences prefs;
    private final Random random = new Random();

    public MusicRecommender(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public boolean isSmartRadioEnabled() {
        return prefs.getBoolean("smart_radio", true);
    }

    public void setSmartRadioEnabled(boolean enabled) {
        prefs.edit().putBoolean("smart_radio", enabled).apply();
    }

    public int getRepeatMode() {
        return prefs.getInt("repeat_mode", 1); // 0=Off, 1=All, 2=One
    }

    public void setRepeatMode(int mode) {
        prefs.edit().putInt("repeat_mode", mode % 3).apply();
    }

    public boolean isLiked(MusicTrack track) {
        if (track == null || track.id == null || track.id.isEmpty()) return false;
        return getStringList("liked_ids").contains(track.id);
    }

    public boolean toggleLike(MusicTrack track) {
        if (track == null || track.id == null || track.id.isEmpty()) return false;
        List<String> liked = getStringList("liked_ids");
        List<MusicTrack> cache = getLikedTracks();
        boolean nowLiked;

        if (liked.contains(track.id)) {
            liked.remove(track.id);
            removeLikedTrack(cache, track.id);
            adjustDoubleMap("artist_scores", track.artist, -1.5);
            adjustDoubleMap("lang_scores", track.language, -0.5);
            nowLiked = false;
        } else {
            liked.add(track.id);
            removeLikedTrack(cache, track.id);
            cache.add(0, track);
            adjustDoubleMap("artist_scores", track.artist, 3.0);
            adjustDoubleMap("lang_scores", track.language, 1.5);
            nowLiked = true;
        }
        saveStringList("liked_ids", liked);
        saveLikedTracks(cache);
        return nowLiked;
    }

    public List<MusicTrack> getLikedTracks() {
        List<MusicTrack> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("liked_tracks", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                MusicTrack t = MusicTrack.fromJson(arr.optJSONObject(i));
                if (t != null && !t.streamUrl.isEmpty()) list.add(t);
            }
        } catch (Exception ignored) {}
        return list;
    }

    public void recordPlayStart(MusicTrack track) {
        if (track == null || track.id.isEmpty()) return;
        List<String> recent = getStringList("recent_ids");
        recent.remove(track.id);
        recent.add(0, track.id);
        while (recent.size() > 25) recent.remove(recent.size() - 1);
        saveStringList("recent_ids", recent);
    }

    public void recordPlayCompleted(MusicTrack track) {
        if (track == null || track.id.isEmpty()) return;
        adjustDoubleMap("play_counts", track.id, 1.0);
        adjustDoubleMap("artist_scores", track.artist, 1.4);
        adjustDoubleMap("lang_scores", track.language, 0.8);
    }

    public void recordEarlySkip(MusicTrack track) {
        if (track == null || track.id.isEmpty()) return;
        adjustDoubleMap("skip_counts", track.id, 1.0);
        adjustDoubleMap("artist_scores", track.artist, -1.0);
        adjustDoubleMap("lang_scores", track.language, -0.3);
    }

    public List<MusicTrack> rankTracks(List<MusicTrack> tracks, MusicTrack current) {
        final Map<String, Double> scores = new HashMap<>();
        String curArtist = current != null && current.artist != null ? current.artist : "";
        for (MusicTrack t : tracks) {
            if (t != null && !scores.containsKey(t.id)) {
                scores.put(t.id, computeScore(t, curArtist));
            }
        }
        List<MusicTrack> copy = new ArrayList<>(tracks);
        Collections.sort(copy, new Comparator<MusicTrack>() {
            @Override
            public int compare(MusicTrack a, MusicTrack b) {
                double sa = (a != null && scores.containsKey(a.id)) ? scores.get(a.id) : 0.0;
                double sb = (b != null && scores.containsKey(b.id)) ? scores.get(b.id) : 0.0;
                return Double.compare(sb, sa);
            }
        });
        return copy;
    }

    public MusicTrack pickNextTrack(List<MusicTrack> pool, MusicTrack current, String languageFilter) {
        if (pool == null || pool.isEmpty()) return null;

        List<MusicTrack> filtered = new ArrayList<>();
        for (MusicTrack t : pool) {
            if (t == null || t.streamUrl.isEmpty()) continue;
            if (languageFilter == null || languageFilter.equalsIgnoreCase("All")
                    || languageFilter.equalsIgnoreCase("Liked")
                    || languageFilter.equalsIgnoreCase("Local")
                    || t.language.equalsIgnoreCase(languageFilter)) {
                filtered.add(t);
            }
        }
        if (filtered.isEmpty()) filtered = new ArrayList<>(pool);
        if (filtered.size() == 1) return filtered.get(0);

        String curId = current != null ? current.id : "";
        String curArtist = current != null ? current.artist : "";
        MusicTrack best = null;
        double bestScore = -1e9;

        for (MusicTrack c : filtered) {
            if (c.id.equals(curId)) continue;
            double s = computeScore(c, curArtist);
            if (s > bestScore) {
                bestScore = s;
                best = c;
            }
        }
        return best != null ? best : filtered.get(0);
    }

    private double computeScore(MusicTrack t, String currentArtist) {
        double score = 1.0;
        if (isLiked(t)) score += 3.2;

        double langAff = getDoubleFromMap("lang_scores", t.language);
        score += Math.max(-2.0, Math.min(5.0, langAff * 0.45));

        double artAff = getDoubleFromMap("artist_scores", t.artist);
        score += Math.max(-3.0, Math.min(6.0, artAff * 0.55));

        double plays = getDoubleFromMap("play_counts", t.id);
        double skips = getDoubleFromMap("skip_counts", t.id);
        score += Math.log(1.0 + plays) * 0.8;
        score -= Math.min(5.0, skips * 1.4);

        if (!t.isPreview) score += 0.9;

        if (!currentArtist.isEmpty() && t.artist.equalsIgnoreCase(currentArtist)) {
            score -= 3.2;
        }

        List<String> recent = getStringList("recent_ids");
        int rIdx = recent.indexOf(t.id);
        if (rIdx >= 0) {
            score -= Math.max(0.6, 5.0 - (rIdx * 0.25));
        }

        score += random.nextDouble() * 0.95;
        return score;
    }

    private void removeLikedTrack(List<MusicTrack> cache, String id) {
        for (int i = cache.size() - 1; i >= 0; i--) {
            if (id.equals(cache.get(i).id)) cache.remove(i);
        }
    }

    private void saveLikedTracks(List<MusicTrack> cache) {
        JSONArray arr = new JSONArray();
        for (MusicTrack t : cache) arr.put(t.toJson());
        prefs.edit().putString("liked_tracks", arr.toString()).apply();
    }

    private List<String> getStringList(String key) {
        List<String> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(key, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!s.isEmpty()) list.add(s);
            }
        } catch (Exception ignored) {}
        return list;
    }

    private void saveStringList(String key, List<String> list) {
        JSONArray arr = new JSONArray();
        for (String s : list) arr.put(s);
        prefs.edit().putString(key, arr.toString()).apply();
    }

    private double getDoubleFromMap(String prefKey, String mapKey) {
        if (mapKey == null || mapKey.isEmpty()) return 0.0;
        try {
            JSONObject o = new JSONObject(prefs.getString(prefKey, "{}"));
            return o.optDouble(mapKey.toLowerCase(), 0.0);
        } catch (Exception e) {
            return 0.0;
        }
    }

    private void adjustDoubleMap(String prefKey, String mapKey, double delta) {
        if (mapKey == null || mapKey.isEmpty()) return;
        try {
            JSONObject o = new JSONObject(prefs.getString(prefKey, "{}"));
            String k = mapKey.toLowerCase();
            double updated = Math.max(-10.0, Math.min(30.0, o.optDouble(k, 0.0) + delta));
            o.put(k, updated);
            prefs.edit().putString(prefKey, o.toString()).apply();
        } catch (Exception ignored) {}
    }
}
