package com.wallpaperflow.app;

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
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class WallpaperSources {
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 14) WallpaperFlow/1.0";
    private final Random random = new Random();

    public List<WallpaperCandidate> fetchCandidates(PrefsManager prefs, int screenW, int screenH) {
        List<WallpaperCandidate> results = new ArrayList<>();
        WallpaperCategory cat = WallpaperCategory.findById(prefs.getCategoryId());
        String query = prefs.getTopic() != null && !prefs.getTopic().trim().isEmpty() ? prefs.getTopic().trim() : cat.query;
        List<Integer> order = buildSourceOrder(prefs.getSourceMode(), prefs.getMixCounter());

        for (int mode : order) {
            try {
                List<WallpaperCandidate> batch = fetchFromSource(mode, query, cat, screenW, screenH);
                if (batch != null && !batch.isEmpty()) {
                    results.addAll(batch);
                    if (mode != PrefsManager.SOURCE_PICSUM && results.size() >= 4) {
                        break;
                    }
                }
            } catch (Exception ignored) {
                // Move gracefully to next source
            }
        }

        if (results.isEmpty()) {
            results.add(createPicsumCandidate(screenW, screenH));
        }

        Collections.shuffle(results, random);
        return results;
    }

    public List<WallpaperCandidate> searchWallpapers(String query, String categoryId, int page, int screenW, int screenH) {
        List<WallpaperCandidate> results = new ArrayList<>();
        WallpaperCategory cat = WallpaperCategory.findById(categoryId);
        String effectiveQuery = (query != null && !query.trim().isEmpty()) ? query.trim() : cat.query;
        boolean isCustomQuery = query != null && !query.trim().isEmpty() && !query.trim().equalsIgnoreCase(cat.query);

        try {
            String sort = isCustomQuery ? "relevance" : "toplist";
            List<WallpaperCandidate> wh = fetchWallhaven(effectiveQuery, cat.wallhavenCategories, sort, page, screenW, screenH);
            if (wh != null) results.addAll(wh);
        } catch (Exception ignored) {}

        if (results.size() < 12) {
            try {
                List<WallpaperCandidate> rd = fetchReddit(cat.redditSubreddits, isCustomQuery ? effectiveQuery : "");
                if (rd != null) results.addAll(rd);
            } catch (Exception ignored) {}
        }

        if (results.isEmpty()) {
            try {
                List<WallpaperCandidate> bing = fetchBing(screenW, screenH);
                if (bing != null) results.addAll(bing);
            } catch (Exception ignored) {}
        }

        // Deduplicate by imageUrl
        List<WallpaperCandidate> deduped = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (WallpaperCandidate c : results) {
            if (c != null && c.imageUrl != null && !c.imageUrl.isEmpty() && seen.add(c.imageUrl)) {
                deduped.add(c);
            }
        }
        return deduped;
    }

    private List<Integer> buildSourceOrder(int selected, int mixCounter) {
        List<Integer> order = new ArrayList<>();
        if (selected == PrefsManager.SOURCE_SMART_MIX) {
            int[] pool = new int[]{
                    PrefsManager.SOURCE_BING,
                    PrefsManager.SOURCE_WALLHAVEN,
                    PrefsManager.SOURCE_REDDIT,
                    PrefsManager.SOURCE_PICSUM
            };
            int start = Math.abs(mixCounter) % pool.length;
            for (int i = 0; i < pool.length; i++) {
                order.add(pool[(start + i) % pool.length]);
            }
        } else {
            order.add(selected);
            if (selected != PrefsManager.SOURCE_BING) order.add(PrefsManager.SOURCE_BING);
            if (selected != PrefsManager.SOURCE_WALLHAVEN) order.add(PrefsManager.SOURCE_WALLHAVEN);
            if (selected != PrefsManager.SOURCE_PICSUM) order.add(PrefsManager.SOURCE_PICSUM);
        }
        return order;
    }

    private List<WallpaperCandidate> fetchFromSource(int mode, String topic, WallpaperCategory cat, int screenW, int screenH) throws Exception {
        switch (mode) {
            case PrefsManager.SOURCE_BING:
                return fetchBing(screenW, screenH);
            case PrefsManager.SOURCE_WALLHAVEN:
                return fetchWallhaven(topic, cat.wallhavenCategories, "random", 1 + random.nextInt(4), screenW, screenH);
            case PrefsManager.SOURCE_REDDIT:
                return fetchReddit(cat.redditSubreddits, "");
            case PrefsManager.SOURCE_PICSUM:
            default:
                List<WallpaperCandidate> list = new ArrayList<>();
                for (int i = 0; i < 3; i++) {
                    list.add(createPicsumCandidate(screenW, screenH));
                }
                return list;
        }
    }

    private List<WallpaperCandidate> fetchBing(int screenW, int screenH) throws Exception {
        List<WallpaperCandidate> list = new ArrayList<>();
        int idx = random.nextBoolean() ? 0 : 7;
        String url = "https://www.bing.com/HPImageArchive.aspx?format=js&idx=" + idx + "&n=8&mkt=en-US";
        String json = httpGetString(url, 12000);
        if (json == null || json.isEmpty()) return list;

        JSONObject root = new JSONObject(json);
        JSONArray images = root.optJSONArray("images");
        if (images == null) return list;

        for (int i = 0; i < images.length(); i++) {
            JSONObject img = images.optJSONObject(i);
            if (img == null) continue;

            String urlBase = img.optString("urlbase", "");
            String relUrl = img.optString("url", "");
            String title = img.optString("title", "");
            if (title.isEmpty()) title = img.optString("copyright", "Bing Daily Wallpaper");
            String link = img.optString("copyrightlink", "");

            String fullUrl = "";
            if (!urlBase.isEmpty()) {
                // Bing serves crisp portrait mobile wallpapers at _1080x1920.jpg!
                fullUrl = "https://www.bing.com" + urlBase + "_1080x1920.jpg";
            } else if (!relUrl.isEmpty()) {
                fullUrl = "https://www.bing.com" + relUrl;
            }
            if (fullUrl.isEmpty()) continue;

            list.add(new WallpaperCandidate(fullUrl, cleanTitle(title), "Bing Daily", link, screenW, screenH));
        }
        return list;
    }

    private List<WallpaperCandidate> fetchWallhaven(String topic, String catMask, String sorting, int page, int screenW, int screenH) throws Exception {
        List<WallpaperCandidate> list = new ArrayList<>();
        String query = topic != null ? topic.trim() : "";
        String encoded = URLEncoder.encode(query, "UTF-8");
        String mask = (catMask != null && !catMask.isEmpty()) ? catMask : "100";
        String sort = (sorting != null && !sorting.isEmpty()) ? sorting : "random";
        int p = Math.max(1, page);
        String url = "https://wallhaven.cc/api/v1/search?q=" + encoded
                + "&categories=" + mask + "&purity=100&ratios=9x16,10x16,9x19.5,9x20&atleast=720x1280&sorting=" + sort + "&page=" + p;

        String json = httpGetString(url, 15000);
        if (json == null || json.isEmpty()) return list;

        JSONObject root = new JSONObject(json);
        JSONArray data = root.optJSONArray("data");
        if (data == null || data.length() == 0) {
            // Retry without strict ratio filter so niche topics still return great photos
            String fallbackUrl = "https://wallhaven.cc/api/v1/search?q=" + encoded
                    + "&categories=" + mask + "&purity=100&sorting=" + sort + "&page=" + p;
            json = httpGetString(fallbackUrl, 15000);
            if (json == null || json.isEmpty()) return list;
            root = new JSONObject(json);
            data = root.optJSONArray("data");
            if (data == null) return list;
        }

        for (int i = 0; i < data.length(); i++) {
            JSONObject wp = data.optJSONObject(i);
            if (wp == null) continue;

            String path = wp.optString("path", "");
            if (path.isEmpty()) continue;

            String thumb = path;
            JSONObject thumbs = wp.optJSONObject("thumbs");
            if (thumbs != null) {
                String small = thumbs.optString("small", "");
                String large = thumbs.optString("large", "");
                if (!small.isEmpty()) thumb = small;
                else if (!large.isEmpty()) thumb = large;
            }

            int w = wp.optInt("dimension_x", 0);
            int h = wp.optInt("dimension_y", 0);
            String id = wp.optString("id", "");
            String pageUrl = wp.optString("url", "");
            String title = query.isEmpty()
                    ? "Wallhaven #" + id
                    : capitalize(query) + " — #" + id;

            list.add(new WallpaperCandidate(path, thumb, cleanTitle(title), "Wallhaven", pageUrl, w, h));
        }
        return list;
    }

    private List<WallpaperCandidate> fetchReddit(String subreddits, String searchQuery) throws Exception {
        List<WallpaperCandidate> list = new ArrayList<>();
        String subs = (subreddits != null && !subreddits.trim().isEmpty())
                ? subreddits.trim()
                : "Amoledbackgrounds+Verticalwallpapers+mobilewallpaper";

        String url;
        if (searchQuery != null && !searchQuery.trim().isEmpty()) {
            String encoded = URLEncoder.encode(searchQuery.trim(), "UTF-8");
            url = "https://www.reddit.com/r/" + subs + "/search.json?q=" + encoded + "&restrict_sr=1&sort=top&t=all&limit=30&raw_json=1";
        } else {
            String sort = random.nextBoolean() ? "hot.json?limit=40&raw_json=1" : "top.json?t=week&limit=40&raw_json=1";
            url = "https://www.reddit.com/r/" + subs + "/" + sort;
        }
        String json = httpGetString(url, 15000);
        if (json == null || json.isEmpty()) return list;

        JSONObject root = new JSONObject(json);
        JSONObject data = root.optJSONObject("data");
        if (data == null) return list;
        JSONArray children = data.optJSONArray("children");
        if (children == null) return list;

        for (int i = 0; i < children.length(); i++) {
            JSONObject child = children.optJSONObject(i);
            if (child == null) continue;
            JSONObject post = child.optJSONObject("data");
            if (post == null) continue;

            if (post.optBoolean("over_18", false) || post.optBoolean("stickied", false)) continue;

            String imgUrl = post.optString("url_overridden_by_dest", "");
            if (imgUrl.isEmpty()) imgUrl = post.optString("url", "");
            if (imgUrl.isEmpty()) continue;

            String lower = imgUrl.toLowerCase();
            if (!lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".png")) continue;

            int w = 0;
            int h = 0;
            String thumb = imgUrl;
            JSONObject preview = post.optJSONObject("preview");
            if (preview != null) {
                JSONArray pImgs = preview.optJSONArray("images");
                if (pImgs != null && pImgs.length() > 0) {
                    JSONObject first = pImgs.optJSONObject(0);
                    if (first != null) {
                        JSONObject src = first.optJSONObject("source");
                        if (src != null) {
                            w = src.optInt("width", 0);
                            h = src.optInt("height", 0);
                        }
                        JSONArray resArr = first.optJSONArray("resolutions");
                        if (resArr != null && resArr.length() > 0) {
                            int pick = Math.min(2, resArr.length() - 1);
                            JSONObject rObj = resArr.optJSONObject(pick);
                            if (rObj != null) {
                                String t = rObj.optString("url", "");
                                if (!t.isEmpty()) thumb = t;
                            }
                        }
                    }
                }
            }

            if (w > 0 && h > 0 && (w < 640 || h < 960 || w > h * 1.15)) continue;

            String title = post.optString("title", "Reddit Wallpaper");
            String sub = post.optString("subreddit", "Reddit");
            String permalink = post.optString("permalink", "");
            String origin = permalink.isEmpty() ? imgUrl : "https://www.reddit.com" + permalink;

            list.add(new WallpaperCandidate(imgUrl, thumb, cleanTitle(title), "r/" + sub, origin, w, h));
        }
        return list;
    }

    private WallpaperCandidate createPicsumCandidate(int screenW, int screenH) {
        int w = Math.max(720, Math.min(1440, screenW));
        int h = Math.max(1280, Math.min(3200, screenH));
        int seed = 1 + random.nextInt(1000000);
        String url = "https://picsum.photos/seed/" + seed + "/" + w + "/" + h + ".jpg";
        return new WallpaperCandidate(url, "Curated Photo #" + seed, "Picsum Photos", "https://picsum.photos/", w, h);
    }

    public String httpGetString(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;

            InputStream is = conn.getInputStream();
            BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            return sb.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public byte[] httpGetBytes(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "image/jpeg, image/png, image/*;q=0.8");

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;

            InputStream is = conn.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            int total = 0;
            int maxBytes = 20 * 1024 * 1024;
            while ((n = is.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    return null;
                }
                out.write(buf, 0, n);
            }
            is.close();
            return out.toByteArray();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String cleanTitle(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Wallpaper";
        String s = raw.replace('\r', ' ').replace('\n', ' ').trim();
        while (s.contains("  ")) s = s.replace("  ", " ");
        if (s.length() > 90) s = s.substring(0, 87) + "...";
        return s;
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        String[] words = s.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0)));
            if (w.length() > 1) sb.append(w.substring(1).toLowerCase());
        }
        return sb.toString();
    }
}
