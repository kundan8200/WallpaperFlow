package com.wallpaperflow.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

// Dedicated Lyrics-to-Song search engine (LRCLIB + read-only iTunes metadata resolution).
// Respects copyright: returns ONLY short 1–2 line matching snippets — never dumps full copyrighted lyrics!
public class LyricsService {
    private static final Map<String, String> SNIPPET_CACHE = new HashMap<>();

    public static class LyricsSearchResult {
        public final List<MusicTrack> matches = new ArrayList<>();
        public String diagnostics = "";
    }

    public LyricsSearchResult searchByLyrics(final String phrase, final MusicSources sources) {
        final LyricsSearchResult out = new LyricsSearchResult();
        final String clean = phrase != null ? phrase.trim() : "";
        if (clean.isEmpty()) return out;

        final List<String> diag = Collections.synchronizedList(new ArrayList<String>());
        ExecutorService exec = Executors.newFixedThreadPool(3);
        try {
            Future<List<MusicTrack>> itunesGlobal = exec.submit(new Callable<List<MusicTrack>>() {
                @Override public List<MusicTrack> call() {
                    try {
                        List<MusicTrack> res = sources.fetchCatalogMetadata(clean, "US", 6);
                        diag.add("Catalog-GL:" + res.size());
                        return res;
                    } catch (Exception e) {
                        diag.add("Catalog-GL:err");
                        return new ArrayList<>();
                    }
                }
            });
            Future<List<MusicTrack>> itunesIn = exec.submit(new Callable<List<MusicTrack>>() {
                @Override public List<MusicTrack> call() {
                    try {
                        List<MusicTrack> res = sources.fetchCatalogMetadata(clean, "IN", 6);
                        diag.add("Catalog-IN:" + res.size());
                        return res;
                    } catch (Exception e) {
                        diag.add("Catalog-IN:err");
                        return new ArrayList<>();
                    }
                }
            });
            Future<List<MusicTrack>> lrcSearch = exec.submit(new Callable<List<MusicTrack>>() {
                @Override public List<MusicTrack> call() {
                    try {
                        List<MusicTrack> res = searchLrclibTracks(clean, 8);
                        diag.add("LRCLIB:" + res.size());
                        return res;
                    } catch (Exception e) {
                        diag.add("LRCLIB:err");
                        return new ArrayList<>();
                    }
                }
            });

            List<MusicTrack> candidates = new ArrayList<>();
            Set<String> seenKeys = new HashSet<>();
            try { mergeCandidates(candidates, seenKeys, itunesIn.get()); } catch (Exception ignored) {}
            try { mergeCandidates(candidates, seenKeys, itunesGlobal.get()); } catch (Exception ignored) {}
            try { mergeCandidates(candidates, seenKeys, lrcSearch.get()); } catch (Exception ignored) {}

            // Verify up to top 6 candidates against LRCLIB for short matching lyric snippet + relevance,
            // AND try to resolve real full-length playable audio from Audius/Archive/Jamendo!
            int limit = Math.min(candidates.size(), 6);
            for (int i = 0; i < limit; i++) {
                MusicTrack meta = candidates.get(i);
                String snippet = meta.lyricSnippet;
                int matchPct = 0;

                if (snippet == null || snippet.isEmpty()) {
                    LrcHit hit = fetchMatchingSnippet(meta.title, meta.artist, clean);
                    if (hit != null) {
                        snippet = hit.snippet;
                        matchPct = hit.matchPercent;
                        if (meta.durationSeconds == 0 && hit.duration > 0) meta.durationSeconds = hit.duration;
                    }
                } else {
                    matchPct = computeTokenOverlapPercent(snippet, clean);
                }

                if (matchPct == 0) {
                    // Fallback score from title/artist overlap (handles title-based lyric queries)
                    double rel = MusicSources.computeRelevanceScore(meta, clean);
                    matchPct = Math.min(82, Math.max(35, (int) Math.round(rel * 0.65)));
                }
                if (snippet == null || snippet.isEmpty()) {
                    snippet = "Matched catalog entry for \"" + clean + "\"";
                }

                // Resolve FULL playable audio if legitimately available (Audius / Archive / Jamendo)
                MusicTrack playable = sources.findPlayableMatch(meta.title, meta.artist, meta.language);
                if (playable != null) {
                    playable.lyricSnippet = snippet;
                    playable.matchPercent = Math.min(99, matchPct + 4);
                    if (playable.artworkUrl.isEmpty() && !meta.artworkUrl.isEmpty()) playable.artworkUrl = meta.artworkUrl;
                    if (playable.language.equals("Unknown")) playable.language = meta.language;
                    out.matches.add(playable);
                } else {
                    meta.playbackType = "METADATA";
                    meta.streamUrl = "";
                    meta.lyricSnippet = snippet;
                    meta.matchPercent = matchPct;
                    out.matches.add(meta);
                }
            }

            Collections.sort(out.matches, new Comparator<MusicTrack>() {
                @Override public int compare(MusicTrack a, MusicTrack b) {
                    int c = Integer.compare(b.matchPercent, a.matchPercent);
                    if (c != 0) return c;
                    return Boolean.compare(b.isPlayableAudio(), a.isPlayableAudio());
                }
            });
        } finally {
            exec.shutdownNow();
        }

        StringBuilder sb = new StringBuilder();
        for (String d : diag) { if (sb.length() > 0) sb.append(" • "); sb.append(d); }
        out.diagnostics = sb.toString();
        return out;
    }

    private static void mergeCandidates(List<MusicTrack> dst, Set<String> seen, List<MusicTrack> src) {
        if (src == null) return;
        for (MusicTrack t : src) {
            if (t == null || t.title.isEmpty()) continue;
            String key = MusicSources.dedupKey(t.title, t.artist);
            if (seen.add(key)) dst.add(t);
        }
    }

    private List<MusicTrack> searchLrclibTracks(String query, int maxCount) throws Exception {
        List<MusicTrack> list = new ArrayList<>();
        String url = "https://lrclib.net/api/search?q=" + URLEncoder.encode(query, "UTF-8");
        String json = MusicSources.httpGetStatic(url, 8000);
        if (json == null || json.isEmpty()) return list;

        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length() && list.size() < maxCount; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String title = o.optString("trackName", "");
            String artist = o.optString("artistName", "");
            if (title.isEmpty()) continue;

            MusicTrack t = new MusicTrack();
            t.id = "lrc:" + o.optInt("id", i);
            t.title = title;
            t.artist = artist.isEmpty() ? "Unknown Artist" : artist;
            t.album = o.optString("albumName", "");
            t.durationSeconds = (int) Math.round(o.optDouble("duration", 0));
            t.source = "LRCLIB";
            t.playbackType = "METADATA";
            t.language = MusicSources.guessLanguage(title + " " + artist, "Unknown");

            String plain = o.optString("plainLyrics", "");
            if (!plain.isEmpty()) {
                String snip = extractMatchingSnippet(plain, query);
                if (!snip.isEmpty()) {
                    t.lyricSnippet = snip;
                    t.matchPercent = computeTokenOverlapPercent(plain, query);
                }
            }
            list.add(t);
        }
        return list;
    }

    private static class LrcHit {
        String snippet = "";
        int matchPercent = 0;
        int duration = 0;
    }

    private LrcHit fetchMatchingSnippet(String title, String artist, String phrase) {
        String primaryArtist = artist != null ? artist.split("[,&]")[0].trim() : "";
        String cleanTitle = MusicSources.stripParentheticalPublic(title);
        String cacheKey = (cleanTitle + "|" + primaryArtist + "|" + phrase).toLowerCase();
        synchronized (SNIPPET_CACHE) {
            if (SNIPPET_CACHE.containsKey(cacheKey)) {
                String cached = SNIPPET_CACHE.get(cacheKey);
                if (cached == null || cached.isEmpty()) return null;
                LrcHit h = new LrcHit();
                h.snippet = cached;
                h.matchPercent = computeTokenOverlapPercent(cached, phrase);
                return h;
            }
        }
        try {
            String url = "https://lrclib.net/api/get?track_name=" + URLEncoder.encode(cleanTitle, "UTF-8")
                    + "&artist_name=" + URLEncoder.encode(primaryArtist, "UTF-8");
            String json = MusicSources.httpGetStatic(url, 7000);
            if (json == null || json.isEmpty()) {
                synchronized (SNIPPET_CACHE) { SNIPPET_CACHE.put(cacheKey, ""); }
                return null;
            }
            JSONObject o = new JSONObject(json);
            String plain = o.optString("plainLyrics", "");
            if (plain.isEmpty()) return null;

            String snip = extractMatchingSnippet(plain, phrase);
            int pct = computeTokenOverlapPercent(plain, phrase);
            if (snip.isEmpty()) {
                String[] lines = plain.split("\n");
                for (String ln : lines) {
                    if (ln.trim().length() > 8) { snip = ln.trim(); break; }
                }
                if (pct < 40) pct = 52;
            }
            synchronized (SNIPPET_CACHE) {
                if (SNIPPET_CACHE.size() > 80) SNIPPET_CACHE.clear();
                SNIPPET_CACHE.put(cacheKey, snip);
            }
            LrcHit h = new LrcHit();
            h.snippet = snip;
            h.matchPercent = pct;
            h.duration = (int) Math.round(o.optDouble("duration", 0));
            return h;
        } catch (Exception e) {
            return null;
        }
    }

    // Extracts ONLY 1–2 short matching lines (respects copyright, never exposes full lyrics!).
    public static String extractMatchingSnippet(String plainLyrics, String phrase) {
        if (plainLyrics == null || plainLyrics.isEmpty() || phrase == null || phrase.isEmpty()) return "";
        String[] lines = plainLyrics.split("\n");
        String[] tokens = phrase.toLowerCase().replaceAll("[^a-z0-9\\s]", " ").trim().split("\\s+");
        String bestLine = "";
        int bestHits = 0;
        int bestIdx = -1;

        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i].trim();
            if (ln.length() < 4) continue;
            String low = ln.toLowerCase();
            int hits = 0;
            for (String tok : tokens) if (tok.length() >= 2 && low.contains(tok)) hits++;
            if (low.contains(phrase.toLowerCase().trim())) hits += 10;
            if (hits > bestHits) { bestHits = hits; bestLine = ln; bestIdx = i; }
        }
        if (bestHits <= 0) return "";
        String result = bestLine;
        if (bestIdx >= 0 && bestIdx + 1 < lines.length) {
            String next = lines[bestIdx + 1].trim();
            if (!next.isEmpty() && next.length() <= 68 && result.length() <= 64) {
                result = result + " / " + next;
            }
        }
        if (result.length() > 110) result = result.substring(0, 107) + "...";
        return result;
    }

    private static int computeTokenOverlapPercent(String text, String phrase) {
        String lowText = text != null ? text.toLowerCase() : "";
        String lowPhrase = phrase != null ? phrase.toLowerCase().trim() : "";
        if (lowText.isEmpty() || lowPhrase.isEmpty()) return 0;
        if (lowText.contains(lowPhrase)) return 96;
        String[] tokens = lowPhrase.replaceAll("[^a-z0-9\\s]", " ").trim().split("\\s+");
        if (tokens.length == 0) return 0;
        int matched = 0;
        for (String tok : tokens) {
            if (tok.length() >= 2 && lowText.contains(tok)) matched++;
        }
        if (matched == 0) return 0;
        return Math.min(92, Math.max(40, (matched * 92) / tokens.length));
    }
}
