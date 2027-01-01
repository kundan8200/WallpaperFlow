package com.wallpaperflow.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class PrefsManager {
    private static final String PREFS_NAME = "wallpaperflow_prefs";

    public static final int SOURCE_SMART_MIX = 0;
    public static final int SOURCE_BING = 1;
    public static final int SOURCE_WALLHAVEN = 2;
    public static final int SOURCE_REDDIT = 3;
    public static final int SOURCE_PICSUM = 4;

    public static final int TARGET_BOTH = 0;
    public static final int TARGET_HOME = 1;
    public static final int TARGET_LOCK = 2;

    private final SharedPreferences prefs;

    public static class HistoryItem {
        public String filePath;
        public String title;
        public String source;
        public int width;
        public int height;
        public String savedAt;
        public boolean favorite;

        public JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("filePath", filePath);
                obj.put("title", title);
                obj.put("source", source);
                obj.put("width", width);
                obj.put("height", height);
                obj.put("savedAt", savedAt);
                obj.put("favorite", favorite);
            } catch (Exception ignored) {}
            return obj;
        }

        public static HistoryItem fromJson(JSONObject obj) {
            if (obj == null) return null;
            HistoryItem item = new HistoryItem();
            item.filePath = obj.optString("filePath", "");
            item.title = obj.optString("title", "Wallpaper");
            item.source = obj.optString("source", "Online");
            item.width = obj.optInt("width", 0);
            item.height = obj.optInt("height", 0);
            item.savedAt = obj.optString("savedAt", "");
            item.favorite = obj.optBoolean("favorite", false);
            return item;
        }
    }

    public PrefsManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public int getIntervalMinutes() {
        return Math.max(1, prefs.getInt("interval_minutes", 5));
    }

    public void setIntervalMinutes(int minutes) {
        prefs.edit().putInt("interval_minutes", Math.max(1, Math.min(1440, minutes))).apply();
    }

    public int getSourceMode() {
        return prefs.getInt("source_mode", SOURCE_SMART_MIX);
    }

    public void setSourceMode(int mode) {
        prefs.edit().putInt("source_mode", mode).apply();
    }

    public int getTargetScreen() {
        return prefs.getInt("target_screen", TARGET_BOTH);
    }

    public void setTargetScreen(int target) {
        prefs.edit().putInt("target_screen", target).apply();
    }

    public String getCategoryId() {
        return prefs.getString("category_id", "all");
    }

    public void setCategoryId(String categoryId) {
        prefs.edit().putString("category_id", categoryId != null ? categoryId : "all").apply();
    }

    public String getTopic() {
        return prefs.getString("topic", "nature landscape");
    }

    public void setTopic(String topic) {
        prefs.edit().putString("topic", topic != null ? topic.trim() : "").apply();
    }

    public boolean isAutoStartEnabled() {
        return prefs.getBoolean("auto_start", true);
    }

    public void setAutoStartEnabled(boolean enabled) {
        prefs.edit().putBoolean("auto_start", enabled).apply();
    }

    public boolean isChangeOnBootEnabled() {
        return prefs.getBoolean("change_on_boot", true);
    }

    public void setChangeOnBootEnabled(boolean enabled) {
        prefs.edit().putBoolean("change_on_boot", enabled).apply();
    }

    public boolean isKeepAliveEnabled() {
        return prefs.getBoolean("keep_alive", true);
    }

    public void setKeepAliveEnabled(boolean enabled) {
        prefs.edit().putBoolean("keep_alive", enabled).apply();
    }

    public boolean isNotifyEnabled() {
        return prefs.getBoolean("notify_on_change", false);
    }

    public void setNotifyEnabled(boolean enabled) {
        prefs.edit().putBoolean("notify_on_change", enabled).apply();
    }

    public boolean isPaused() {
        return prefs.getBoolean("is_paused", false);
    }

    public void setPaused(boolean paused) {
        prefs.edit().putBoolean("is_paused", paused).apply();
    }

    public long getNextChangeMillis() {
        return prefs.getLong("next_change_ms", 0L);
    }

    public void setNextChangeMillis(long timeMs) {
        prefs.edit().putLong("next_change_ms", timeMs).apply();
    }

    public int getMixCounter() {
        int val = prefs.getInt("mix_counter", 0);
        prefs.edit().putInt("mix_counter", val + 1).apply();
        return val;
    }

    public int getHistoryIndex() {
        return prefs.getInt("history_index", -1);
    }

    public void setHistoryIndex(int idx) {
        prefs.edit().putInt("history_index", idx).apply();
    }

    public List<HistoryItem> getHistory() {
        List<HistoryItem> list = new ArrayList<>();
        String raw = prefs.getString("history_json", "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                HistoryItem item = HistoryItem.fromJson(arr.optJSONObject(i));
                if (item != null) {
                    list.add(item);
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    public void saveHistory(List<HistoryItem> list, int activeIndex) {
        JSONArray arr = new JSONArray();
        for (HistoryItem item : list) {
            arr.put(item.toJson());
        }
        prefs.edit()
                .putString("history_json", arr.toString())
                .putInt("history_index", activeIndex)
                .apply();
    }

    public HistoryItem getCurrentItem() {
        List<HistoryItem> list = getHistory();
        if (list.isEmpty()) return null;
        int idx = getHistoryIndex();
        if (idx < 0 || idx >= list.size()) idx = list.size() - 1;
        HistoryItem item = list.get(idx);
        if (item != null && item.filePath != null && new File(item.filePath).exists()) {
            return item;
        }
        return null;
    }

    public String getLastStatus() {
        return prefs.getString("last_status", "Ready");
    }

    public String getUpdateUrl() {
        String url = prefs.getString("update_url", AppUpdater.DEFAULT_UPDATE_URL);
        return (url == null || url.trim().isEmpty()) ? AppUpdater.DEFAULT_UPDATE_URL : url;
    }

    public void setUpdateUrl(String url) {
        prefs.edit().putString("update_url", url != null ? url.trim() : "").apply();
    }

    public String getJamendoClientId() {
        return prefs.getString("jamendo_client_id", "");
    }

    public void setJamendoClientId(String id) {
        prefs.edit().putString("jamendo_client_id", id != null ? id.trim() : "").apply();
    }

    public String getYouTubeApiKey() {
        return prefs.getString("youtube_api_key", "");
    }

    public void setYouTubeApiKey(String key) {
        prefs.edit().putString("youtube_api_key", key != null ? key.trim() : "").apply();
    }

    public void setLastStatus(String status) {
        prefs.edit().putString("last_status", status != null ? status : "Ready").apply();
    }
}
