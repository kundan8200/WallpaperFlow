package com.wallpaperflow.app;

public class MusicCategory {
    public final String id;
    public final String displayName;
    public final String allQuery;
    public final String hindiQuery;
    public final String punjabiQuery;
    public final String englishQuery;
    public final String[] keywords;

    public MusicCategory(String id, String displayName, String allQ, String hindiQ, String punjabiQ, String englishQ, String[] keywords) {
        this.id = id;
        this.displayName = displayName;
        this.allQuery = allQ;
        this.hindiQuery = hindiQ;
        this.punjabiQuery = punjabiQ;
        this.englishQuery = englishQ;
        this.keywords = keywords;
    }

    public String getQueryForLanguage(String lang) {
        if ("Hindi".equalsIgnoreCase(lang)) return hindiQuery;
        if ("Punjabi".equalsIgnoreCase(lang)) return punjabiQuery;
        if ("English".equalsIgnoreCase(lang)) return englishQuery;
        return allQuery;
    }

    private static final MusicCategory[] ALL = new MusicCategory[]{
            new MusicCategory("all", "All Vibes", "", "hindi song", "punjabi song", "english pop song", new String[]{}),
            new MusicCategory("party", "Party", "party remix", "bollywood dj", "punjabi dj", "party dance", new String[]{"party", "club", "dj", "dance", "night", "beat", "mashup"}),
            new MusicCategory("workout", "Workout", "workout", "gym hindi", "punjabi bass", "workout", new String[]{"workout", "gym", "bass", "energy", "fitness", "power", "pump"}),
            new MusicCategory("romantic", "Romantic", "romantic", "romantic hindi", "punjabi love", "love song", new String[]{"romantic", "love", "pyar", "ishq", "dil", "heart", "mohabbat"}),
            new MusicCategory("sad", "Sad", "sad song", "sad hindi", "sad punjabi", "sad ballad", new String[]{"sad", "alone", "broken", "heartbreak", "cry", "dard", "bewafa"}),
            new MusicCategory("lofi", "Lo-fi", "lofi", "lofi hindi", "lofi punjabi", "lofi chill", new String[]{"lofi", "lo-fi", "study", "slowed", "reverb"}),
            new MusicCategory("remix", "DJ / Remix", "dj remix", "hindi remix", "punjabi remix", "edm remix", new String[]{"remix", "dj", "edm", "drop", "mashup", "trap", "mix"}),
            new MusicCategory("chill", "Chill", "chill", "chill hindi", "chill punjabi", "chill acoustic", new String[]{"chill", "relax", "acoustic", "calm", "evening", "soft"}),
            new MusicCategory("dance", "Bhangra", "punjabi bhangra", "bollywood dance", "punjabi bhangra", "club dance", new String[]{"bhangra", "dhol", "dance", "groove", "nach", "disco"}),
            new MusicCategory("retro", "Retro 90s", "90s hindi", "90s hindi", "old punjabi", "90s pop", new String[]{"90s", "80s", "retro", "classic", "old", "evergreen"}),
            new MusicCategory("hiphop", "Hip-Hop", "hip hop", "desi hip hop", "punjabi rap", "hip hop", new String[]{"hip hop", "hip-hop", "rap", "trap", "drill", "freestyle"}),
            new MusicCategory("devotional", "Devotional", "bhajan", "bhajan", "shabad", "gospel", new String[]{"bhajan", "aarti", "mantra", "shabad", "kirtan", "devotional", "gospel", "shiv", "krishna"})
    };

    public static MusicCategory[] getAll() {
        return ALL;
    }

    public static MusicCategory findById(String id) {
        if (id != null && !id.isEmpty()) {
            for (MusicCategory c : ALL) {
                if (c.id.equalsIgnoreCase(id)) return c;
            }
        }
        return ALL[0];
    }

    public static String guessMood(String text, String fallbackId) {
        String s = text != null ? text.toLowerCase() : "";
        for (MusicCategory c : ALL) {
            for (String k : c.keywords) {
                if (s.contains(k)) return c.displayName;
            }
        }
        MusicCategory fb = findById(fallbackId);
        return fb.id.equals("all") ? "Mix" : fb.displayName;
    }
}
