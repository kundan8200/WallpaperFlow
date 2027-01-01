package com.wallpaperflow.app;

// Backwards-compatible category helper aligned with YUME's 30-mood universe.
public class MusicCategory {
    public final String id;
    public final String displayName;
    public final String allQuery;
    public final String hindiQuery;
    public final String punjabiQuery;
    public final String gujaratiQuery;
    public final String englishQuery;
    public final String[] keywords;

    public MusicCategory(String id, String displayName, String allQ, String hindiQ, String punjabiQ, String gujaratiQ, String englishQ, String[] keywords) {
        this.id = id;
        this.displayName = displayName;
        this.allQuery = allQ;
        this.hindiQuery = hindiQ;
        this.punjabiQuery = punjabiQ;
        this.gujaratiQuery = gujaratiQ;
        this.englishQuery = englishQ;
        this.keywords = keywords;
    }

    public String getQueryForLanguage(String lang) {
        if ("Hindi".equalsIgnoreCase(lang)) return hindiQuery;
        if ("Punjabi".equalsIgnoreCase(lang)) return punjabiQuery;
        if ("Gujarati".equalsIgnoreCase(lang)) return gujaratiQuery;
        if ("English".equalsIgnoreCase(lang)) return englishQuery;
        YumeData.LanguageItem li = YumeData.findLanguage(lang);
        if (li != null && li.name.equalsIgnoreCase(lang)) {
            return (allQuery == null || allQuery.isEmpty()) ? li.defaultQuery : (li.name.toLowerCase() + " " + allQuery);
        }
        return allQuery;
    }

    private static final MusicCategory[] ALL = new MusicCategory[]{
            new MusicCategory("all", "All Vibes", "", "hindi song", "punjabi song", "gujarati", "english pop song", new String[]{}),
            new MusicCategory("party", "Party", "party remix", "bollywood dj", "punjabi dj", "dandiya", "party dance", new String[]{"party", "club", "dj", "dance", "night", "beat", "mashup"}),
            new MusicCategory("garba", "Garba / Dandiya", "dandiya", "dandiya", "bhangra", "gujarati", "dance", new String[]{"garba", "dandiya", "navratri", "ras", "raas", "dayro", "sanedo"}),
            new MusicCategory("workout", "Workout", "workout", "gym hindi", "punjabi bass", "gujarati dj", "workout", new String[]{"workout", "gym", "bass", "energy", "fitness", "power", "pump"}),
            new MusicCategory("romantic", "Romantic", "romantic", "romantic hindi", "punjabi love", "gujarati love", "love song", new String[]{"romantic", "love", "pyar", "ishq", "dil", "heart", "mohabbat", "prem"}),
            new MusicCategory("sad", "Sad", "sad song", "sad hindi", "sad punjabi", "gujarati sad", "sad ballad", new String[]{"sad", "alone", "broken", "heartbreak", "cry", "dard", "bewafa", "judaai"}),
            new MusicCategory("lofi", "Lo-Fi", "lofi", "lofi hindi", "lofi punjabi", "gujarati lofi", "lofi chill", new String[]{"lofi", "lo-fi", "study", "slowed", "reverb"}),
            new MusicCategory("anime", "Anime OST", "anime opening", "anime hindi", "anime remix", "anime", "anime soundtrack", new String[]{"anime", "jpop", "j-pop", "ost", "opening", "ending", "tokyo", "sakura"}),
            new MusicCategory("remix", "DJ / Remix", "dj remix", "hindi remix", "punjabi remix", "gujarati remix", "edm remix", new String[]{"remix", "dj", "edm", "drop", "mashup", "trap", "mix"}),
            new MusicCategory("chill", "Chill", "chill", "chill hindi", "chill punjabi", "gujarati", "chill acoustic", new String[]{"chill", "relax", "acoustic", "calm", "evening", "soft"}),
            new MusicCategory("dance", "Bhangra", "punjabi bhangra", "bollywood dance", "punjabi bhangra", "dandiya", "club dance", new String[]{"bhangra", "dhol", "dance", "groove", "nach", "disco"}),
            new MusicCategory("retro", "Retro 90s", "90s hindi", "90s hindi", "old punjabi", "gujarati", "90s pop", new String[]{"90s", "80s", "retro", "classic", "old", "evergreen"}),
            new MusicCategory("hiphop", "Hip-Hop", "hip hop", "desi hip hop", "punjabi rap", "gujarati", "hip hop", new String[]{"hip hop", "hip-hop", "rap", "trap", "drill", "freestyle"}),
            new MusicCategory("devotional", "Devotional", "bhajan", "bhajan", "shabad", "gujarati bhajan", "gospel", new String[]{"bhajan", "aarti", "mantra", "shabad", "kirtan", "devotional", "gospel", "shiv", "krishna", "mataji", "ambe"})
    };

    public static MusicCategory[] getAll() { return ALL; }

    public static MusicCategory findById(String id) {
        if (id != null && !id.isEmpty()) {
            for (MusicCategory c : ALL) if (c.id.equalsIgnoreCase(id)) return c;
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
        if (fallbackId != null && !fallbackId.isEmpty() && !fallbackId.equals("all")) {
            YumeData.MoodItem mi = YumeData.findMood(fallbackId);
            if (mi != null && mi.id.equalsIgnoreCase(fallbackId)) return mi.name;
        }
        MusicCategory fb = findById(fallbackId);
        return fb.id.equals("all") ? "Mix" : fb.displayName;
    }
}
