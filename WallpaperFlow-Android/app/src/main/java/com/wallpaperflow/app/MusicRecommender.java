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
import java.util.UUID;

// On-device Smart Radio recommender + Playlists, Recently Played, EQ, Speed & Shuffle prefs.
public class MusicRecommender {
    private static final String PREF = "wallpaperflow_music_taste";
    private final SharedPreferences prefs;
    private final Random random = new Random();

    public static class Playlist {
        public String id;
        public String name;
        public List<MusicTrack> tracks = new ArrayList<>();

        public Playlist(String id, String name) {
            this.id = id != null && !id.isEmpty() ? id : UUID.randomUUID().toString();
            this.name = name != null && !name.isEmpty() ? name : "My Playlist";
        }
    }

    public MusicRecommender(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public boolean isSmartRadioEnabled() { return prefs.getBoolean("smart_radio", true); }
    public void setSmartRadioEnabled(boolean enabled) { prefs.edit().putBoolean("smart_radio", enabled).apply(); }

    public boolean isShuffleEnabled() { return prefs.getBoolean("shuffle", false); }
    public void setShuffleEnabled(boolean enabled) { prefs.edit().putBoolean("shuffle", enabled).apply(); }

    public int getRepeatMode() { return prefs.getInt("repeat_mode", 1); }
    public void setRepeatMode(int mode) { prefs.edit().putInt("repeat_mode", mode % 3).apply(); }

    public float getPlaybackSpeed() { return prefs.getFloat("playback_speed", 1.0f); }
    public void setPlaybackSpeed(float spd) { prefs.edit().putFloat("playback_speed", Math.max(0.5f, Math.min(2.0f, spd))).apply(); }

    public int getEqPresetIndex() { return prefs.getInt("eq_preset", 0); }
    public void setEqPresetIndex(int idx) { prefs.edit().putInt("eq_preset", Math.max(0, idx)).apply(); }

    public int getBassBoostStrength() { return prefs.getInt("bass_boost", 250); }
    public void setBassBoostStrength(int strength) { prefs.edit().putInt("bass_boost", Math.max(0, Math.min(1000, strength))).apply(); }

    // Playlists CRUD
    public List<Playlist> getPlaylists() {
        List<Playlist> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("playlists_json", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Playlist pl = new Playlist(o.optString("id", ""), o.optString("name", "My Playlist"));
                JSONArray tracks = o.optJSONArray("tracks");
                if (tracks != null) {
                    for (int j = 0; j < tracks.length(); j++) {
                        MusicTrack t = MusicTrack.fromJson(tracks.optJSONObject(j));
                        if (t != null && !t.streamUrl.isEmpty()) pl.tracks.add(t);
                    }
                }
                list.add(pl);
            }
        } catch (Exception ignored) {}
        return list;
    }

    public void savePlaylists(List<Playlist> playlists) {
        JSONArray arr = new JSONArray();
        for (Playlist pl : playlists) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", pl.id);
                o.put("name", pl.name);
                JSONArray tArr = new JSONArray();
                for (MusicTrack t : pl.tracks) tArr.put(t.toJson());
                o.put("tracks", tArr);
                arr.put(o);
            } catch (Exception ignored) {}
        }
        prefs.edit().putString("playlists_json", arr.toString()).apply();
    }

    public Playlist createPlaylist(String name) {
        List<Playlist> all = getPlaylists();
        Playlist pl = new Playlist(UUID.randomUUID().toString(), name.trim());
        all.add(pl);
        savePlaylists(all);
        return pl;
    }

    public void deletePlaylist(String id) {
        List<Playlist> all = getPlaylists();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).id.equals(id)) all.remove(i);
        }
        savePlaylists(all);
    }

    public void addTrackToPlaylist(String playlistId, MusicTrack track) {
        if (track == null) return;
        List<Playlist> all = getPlaylists();
        for (Playlist pl : all) {
            if (pl.id.equals(playlistId)) {
                boolean exists = false;
                for (MusicTrack existing : pl.tracks) {
                    if (existing.id.equals(track.id)) { exists = true; break; }
                }
                if (!exists) pl.tracks.add(track);
                break;
            }
        }
        savePlaylists(all);
    }

    public void removeTrackFromPlaylist(String playlistId, String trackId) {
        List<Playlist> all = getPlaylists();
        for (Playlist pl : all) {
            if (pl.id.equals(playlistId)) {
                for (int i = pl.tracks.size() - 1; i >= 0; i--) {
                    if (pl.tracks.get(i).id.equals(trackId)) pl.tracks.remove(i);
                }
                break;
            }
        }
        savePlaylists(all);
    }

    // Likes
    public boolean isLiked(MusicTrack track) {
        return track != null && track.id != null && !track.id.isEmpty() && getStringList("liked_ids").contains(track.id);
    }

    public boolean toggleLike(MusicTrack track) {
        if (track == null || track.id == null || track.id.isEmpty()) return false;
        List<String> liked = getStringList("liked_ids");
        List<MusicTrack> cache = getLikedTracks();
        boolean nowLiked;
        if (liked.contains(track.id)) {
            liked.remove(track.id);
            removeTrackById(cache, track.id);
            adjustDoubleMap("artist_scores", track.artist, -1.5);
            adjustDoubleMap("lang_scores", track.language, -0.5);
            nowLiked = false;
        } else {
            liked.add(track.id);
            removeTrackById(cache, track.id);
            cache.add(0, track);
            adjustDoubleMap("artist_scores", track.artist, 3.0);
            adjustDoubleMap("lang_scores", track.language, 1.5);
            nowLiked = true;
        }
        saveStringList("liked_ids", liked);
        saveTrackList("liked_tracks", cache);
        return nowLiked;
    }

    public List<MusicTrack> getLikedTracks() { return loadTrackList("liked_tracks"); }
    public List<MusicTrack> getRecentTracks() { return loadTrackList("recent_tracks_cache"); }

    public void recordPlayStart(MusicTrack track) {
        if (track == null || track.id.isEmpty()) return;
        List<String> recent = getStringList("recent_ids");
        recent.remove(track.id);
        recent.add(0, track.id);
        while (recent.size() > 30) recent.remove(recent.size() - 1);
        saveStringList("recent_ids", recent);

        List<MusicTrack> rTracks = loadTrackList("recent_tracks_cache");
        removeTrackById(rTracks, track.id);
        rTracks.add(0, track);
        while (rTracks.size() > 35) rTracks.remove(rTracks.size() - 1);
        saveTrackList("recent_tracks_cache", rTracks);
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
            if (t != null && !scores.containsKey(t.id)) scores.put(t.id, computeScore(t, curArtist));
        }
        List<MusicTrack> copy = new ArrayList<>(tracks);
        Collections.sort(copy, new Comparator<MusicTrack>() {
            @Override
            public int compare(MusicTrack a, MusicTrack b) {
                return Double.compare(scores.get(b.id), scores.get(a.id));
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
                    || languageFilter.equalsIgnoreCase("Liked") || languageFilter.equalsIgnoreCase("Local")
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
            if (s > bestScore) { bestScore = s; best = c; }
        }
        return best != null ? best : filtered.get(0);
    }

    private double computeScore(MusicTrack t, String currentArtist) {
        double score = 1.0;
        if (isLiked(t)) score += 3.2;
        score += Math.max(-2.0, Math.min(5.0, getDoubleFromMap("lang_scores", t.language) * 0.45));
        score += Math.max(-3.0, Math.min(6.0, getDoubleFromMap("artist_scores", t.artist) * 0.55));
        score += Math.log(1.0 + getDoubleFromMap("play_counts", t.id)) * 0.8;
        score -= Math.min(5.0, getDoubleFromMap("skip_counts", t.id) * 1.4);
        if (!t.isPreview) score += 0.9;
        if (!currentArtist.isEmpty() && t.artist.equalsIgnoreCase(currentArtist)) score -= 3.2;
        int rIdx = getStringList("recent_ids").indexOf(t.id);
        if (rIdx >= 0) score -= Math.max(0.6, 5.0 - (rIdx * 0.25));
        score += random.nextDouble() * 0.95;
        return score;
    }

    private List<MusicTrack> loadTrackList(String key) {
        List<MusicTrack> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(key, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                MusicTrack t = MusicTrack.fromJson(arr.optJSONObject(i));
                if (t != null && !t.streamUrl.isEmpty()) list.add(t);
            }
        } catch (Exception ignored) {}
        return list;
    }

    private void saveTrackList(String key, List<MusicTrack> list) {
        JSONArray arr = new JSONArray();
        for (MusicTrack t : list) arr.put(t.toJson());
        prefs.edit().putString(key, arr.toString()).apply();
    }

    private void removeTrackById(List<MusicTrack> list, String id) {
        for (int i = list.size() - 1; i >= 0; i--) if (id.equals(list.get(i).id)) list.remove(i);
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
        try { return new JSONObject(prefs.getString(prefKey, "{}")).optDouble(mapKey.toLowerCase(), 0.0); }
        catch (Exception e) { return 0.0; }
    }

    private void adjustDoubleMap(String prefKey, String mapKey, double delta) {
        if (mapKey == null || mapKey.isEmpty()) return;
        try {
            JSONObject o = new JSONObject(prefs.getString(prefKey, "{}"));
            String k = mapKey.toLowerCase();
            o.put(k, Math.max(-10.0, Math.min(30.0, o.optDouble(k, 0.0) + delta)));
            prefs.edit().putString(prefKey, o.toString()).apply();
        } catch (Exception ignored) {}
    }
}
