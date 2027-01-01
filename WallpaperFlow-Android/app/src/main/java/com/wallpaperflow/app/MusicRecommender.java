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

// On-device YUME Recommendation Engine + Playlists, Mood Mixes, Followed Artists,
// Preferred Languages, Search History, Profile, Atmosphere Mode, EQ & Playback prefs.
public class MusicRecommender {
    private static final String PREF = "wallpaperflow_music_taste";
    private final SharedPreferences prefs;
    private final Random random = new Random();

    public static class Playlist {
        public String id;
        public String name;
        public String description;
        public List<MusicTrack> tracks = new ArrayList<>();

        public Playlist(String id, String name) {
            this(id, name, "");
        }

        public Playlist(String id, String name, String description) {
            this.id = id != null && !id.isEmpty() ? id : UUID.randomUUID().toString();
            this.name = name != null && !name.isEmpty() ? name : "My Playlist";
            this.description = description != null ? description : "";
        }
    }

    public static class MoodMix {
        public String id;
        public String name;
        public List<String> moodIds = new ArrayList<>();

        public MoodMix(String id, String name, List<String> moodIds) {
            this.id = id != null && !id.isEmpty() ? id : UUID.randomUUID().toString();
            this.name = name != null && !name.isEmpty() ? name : "My Mood Mix";
            if (moodIds != null) this.moodIds.addAll(moodIds);
        }
    }

    public MusicRecommender(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    // ---- Profile & Atmosphere ----
    public String getUserName() { return prefs.getString("yume_user_name", ""); }
    public void setUserName(String name) { prefs.edit().putString("yume_user_name", name != null ? name.trim() : "").apply(); }

    public String getAvatarEmoji() { return prefs.getString("yume_avatar_emoji", "🎧"); }
    public void setAvatarEmoji(String emoji) { prefs.edit().putString("yume_avatar_emoji", emoji != null ? emoji : "🎧").apply(); }

    public int getAtmosphereMode() { return prefs.getInt("yume_atmosphere_mode", YumeData.MODE_ANIME); }
    public void setAtmosphereMode(int mode) { prefs.edit().putInt("yume_atmosphere_mode", Math.max(0, Math.min(4, mode))).apply(); }

    // ---- Playback Prefs ----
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

    // ---- Preferred Languages (multi-select persisted) ----
    public List<String> getPreferredLanguages() {
        List<String> list = getStringList("preferred_languages");
        if (list.isEmpty()) {
            list.add("Hindi");
            list.add("English");
            list.add("Gujarati");
            list.add("Punjabi");
            list.add("Japanese");
        }
        return list;
    }

    public void setPreferredLanguages(List<String> langs) {
        saveStringList("preferred_languages", langs != null ? langs : new ArrayList<String>());
    }

    public boolean togglePreferredLanguage(String lang) {
        List<String> list = getStringList("preferred_languages");
        if (list.isEmpty()) list.addAll(getPreferredLanguages());
        boolean added;
        if (list.contains(lang)) { list.remove(lang); added = false; }
        else { list.add(lang); added = true; }
        saveStringList("preferred_languages", list);
        return added;
    }

    // ---- Recent Search History ----
    public List<String> getRecentSearches() { return getStringList("recent_searches"); }

    public void addRecentSearch(String q) {
        if (q == null || q.trim().isEmpty()) return;
        String clean = q.trim();
        List<String> list = getStringList("recent_searches");
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).equalsIgnoreCase(clean)) list.remove(i);
        }
        list.add(0, clean);
        while (list.size() > 12) list.remove(list.size() - 1);
        saveStringList("recent_searches", list);
    }

    public void clearRecentSearches() {
        saveStringList("recent_searches", new ArrayList<String>());
    }

    // ---- Followed Artists ----
    public List<String> getFollowedArtists() { return getStringList("followed_artists"); }

    public boolean isArtistFollowed(String artist) {
        if (artist == null || artist.trim().isEmpty()) return false;
        for (String a : getFollowedArtists()) if (a.equalsIgnoreCase(artist.trim())) return true;
        return false;
    }

    public boolean toggleFollowArtist(String artist) {
        if (artist == null || artist.trim().isEmpty()) return false;
        String clean = artist.trim();
        List<String> list = getFollowedArtists();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).equalsIgnoreCase(clean)) {
                list.remove(i);
                saveStringList("followed_artists", list);
                adjustDoubleMap("artist_scores", clean, -2.5);
                return false;
            }
        }
        list.add(0, clean);
        saveStringList("followed_artists", list);
        adjustDoubleMap("artist_scores", clean, 3.5);
        return true;
    }

    // ---- Saved Mood Mixes ----
    public List<MoodMix> getMoodMixes() {
        List<MoodMix> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("mood_mixes_json", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                List<String> ids = new ArrayList<>();
                JSONArray mArr = o.optJSONArray("moodIds");
                if (mArr != null) {
                    for (int j = 0; j < mArr.length(); j++) ids.add(mArr.optString(j, ""));
                }
                list.add(new MoodMix(o.optString("id", ""), o.optString("name", "My Mood Mix"), ids));
            }
        } catch (Exception ignored) {}
        return list;
    }

    private void saveMoodMixes(List<MoodMix> mixes) {
        JSONArray arr = new JSONArray();
        for (MoodMix mm : mixes) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", mm.id);
                o.put("name", mm.name);
                JSONArray mArr = new JSONArray();
                for (String id : mm.moodIds) mArr.put(id);
                o.put("moodIds", mArr);
                arr.put(o);
            } catch (Exception ignored) {}
        }
        prefs.edit().putString("mood_mixes_json", arr.toString()).apply();
    }

    public MoodMix saveMoodMix(String name, List<String> moodIds) {
        List<MoodMix> all = getMoodMixes();
        MoodMix mm = new MoodMix(UUID.randomUUID().toString(), name.trim(), moodIds);
        all.add(0, mm);
        saveMoodMixes(all);
        return mm;
    }

    public void renameMoodMix(String id, String newName) {
        List<MoodMix> all = getMoodMixes();
        for (MoodMix mm : all) if (mm.id.equals(id)) { mm.name = newName.trim(); break; }
        saveMoodMixes(all);
    }

    public void deleteMoodMix(String id) {
        List<MoodMix> all = getMoodMixes();
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).id.equals(id)) all.remove(i);
        saveMoodMixes(all);
    }

    // ---- Playlists CRUD (create, rename, edit desc, reorder, delete) ----
    public List<Playlist> getPlaylists() {
        List<Playlist> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("playlists_json", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Playlist pl = new Playlist(o.optString("id", ""), o.optString("name", "My Playlist"), o.optString("description", ""));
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
                o.put("description", pl.description != null ? pl.description : "");
                JSONArray tArr = new JSONArray();
                for (MusicTrack t : pl.tracks) tArr.put(t.toJson());
                o.put("tracks", tArr);
                arr.put(o);
            } catch (Exception ignored) {}
        }
        prefs.edit().putString("playlists_json", arr.toString()).apply();
    }

    public Playlist createPlaylist(String name) { return createPlaylist(name, ""); }

    public Playlist createPlaylist(String name, String description) {
        List<Playlist> all = getPlaylists();
        Playlist pl = new Playlist(UUID.randomUUID().toString(), name.trim(), description != null ? description.trim() : "");
        all.add(pl);
        savePlaylists(all);
        return pl;
    }

    public void updatePlaylistMeta(String id, String newName, String newDesc) {
        List<Playlist> all = getPlaylists();
        for (Playlist pl : all) {
            if (pl.id.equals(id)) {
                if (newName != null && !newName.trim().isEmpty()) pl.name = newName.trim();
                if (newDesc != null) pl.description = newDesc.trim();
                break;
            }
        }
        savePlaylists(all);
    }

    public void deletePlaylist(String id) {
        List<Playlist> all = getPlaylists();
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).id.equals(id)) all.remove(i);
        savePlaylists(all);
    }

    public void addTrackToPlaylist(String playlistId, MusicTrack track) {
        if (track == null) return;
        List<Playlist> all = getPlaylists();
        for (Playlist pl : all) {
            if (pl.id.equals(playlistId)) {
                boolean exists = false;
                for (MusicTrack existing : pl.tracks) if (existing.id.equals(track.id)) { exists = true; break; }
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

    public void moveTrackInPlaylist(String playlistId, int index, int delta) {
        List<Playlist> all = getPlaylists();
        for (Playlist pl : all) {
            if (pl.id.equals(playlistId)) {
                int target = index + delta;
                if (index >= 0 && index < pl.tracks.size() && target >= 0 && target < pl.tracks.size()) {
                    MusicTrack t = pl.tracks.remove(index);
                    pl.tracks.add(target, t);
                }
                break;
            }
        }
        savePlaylists(all);
    }

    // ---- Likes & History ----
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

    public void clearHistory() {
        saveStringList("recent_ids", new ArrayList<String>());
        saveTrackList("recent_tracks_cache", new ArrayList<MusicTrack>());
    }

    public void resetRecommendations() {
        prefs.edit()
                .putString("artist_scores", "{}")
                .putString("lang_scores", "{}")
                .putString("play_counts", "{}")
                .putString("skip_counts", "{}")
                .apply();
    }

    public void recordPlayStart(MusicTrack track) {
        if (track == null || track.id.isEmpty()) return;
        List<String> recent = getStringList("recent_ids");
        recent.remove(track.id);
        recent.add(0, track.id);
        while (recent.size() > 40) recent.remove(recent.size() - 1);
        saveStringList("recent_ids", recent);

        List<MusicTrack> rTracks = loadTrackList("recent_tracks_cache");
        removeTrackById(rTracks, track.id);
        rTracks.add(0, track);
        while (rTracks.size() > 50) rTracks.remove(rTracks.size() - 1);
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
        if (isArtistFollowed(t.artist)) score += 2.2;
        if (getPreferredLanguages().contains(t.language)) score += 1.0;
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
