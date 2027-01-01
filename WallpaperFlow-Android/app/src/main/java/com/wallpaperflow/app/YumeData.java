package com.wallpaperflow.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// Complete YUME universe catalog:
// - 5 Live Anime Atmosphere Modes
// - 30 Unique Moods with anime palettes, taglines, atmosphere mapping & real search queries
// - 28 Indian & International Languages with curated sub-collections
// - Curated Home & Discover Shelves + Trending Searches + Popular Artists
public class YumeData {

    public static final int MODE_ANIME = 0;
    public static final int MODE_SAKURA = 1;
    public static final int MODE_RAINY = 2;
    public static final int MODE_MIDNIGHT = 3;
    public static final int MODE_FOCUS = 4;

    public static final String[] MODE_NAMES = new String[]{
            "Anime", "Sakura", "Rainy", "Midnight", "Focus"
    };
    public static final String[] MODE_EMOJIS = new String[]{
            "✨", "🌸", "🌧", "🌃", "🎧"
    };
    public static final String[] MODE_DESCS = new String[]{
            "Twilight neon orbs & drifting starlight",
            "Falling cherry blossom petals sky",
            "Moody Tokyo neon rainy street vibes",
            "Cyberpunk midnight city horizon grid",
            "Calm distraction-free dark sanctuary"
    };

    public static class MoodItem {
        public final String id;
        public final String name;
        public final String emoji;
        public final int colorStart;
        public final int colorEnd;
        public final int atmosphereMode;
        public final String tagline;
        public final String query;
        public final int artSeed;

        public MoodItem(String id, String name, String emoji, int c1, int c2, int mode, String tagline, String query, int seed) {
            this.id = id;
            this.name = name;
            this.emoji = emoji;
            this.colorStart = c1;
            this.colorEnd = c2;
            this.atmosphereMode = mode;
            this.tagline = tagline;
            this.query = query;
            this.artSeed = seed;
        }
    }

    public static class LanguageItem {
        public final String id;
        public final String name;
        public final String nativeName;
        public final String badge;
        public final boolean isIndian;
        public final String defaultQuery;
        public final int colorStart;
        public final int colorEnd;
        public final String[] collections;

        public LanguageItem(String id, String name, String nativeName, String badge, boolean isIndian,
                            String defaultQuery, int c1, int c2, String[] collections) {
            this.id = id;
            this.name = name;
            this.nativeName = nativeName;
            this.badge = badge;
            this.isIndian = isIndian;
            this.defaultQuery = defaultQuery;
            this.colorStart = c1;
            this.colorEnd = c2;
            this.collections = collections;
        }
    }

    public static class ShelfCard {
        public final String title;
        public final String subtitle;
        public final String query;
        public final String language;
        public final String moodId;
        public final int colorStart;
        public final int colorEnd;
        public final int artSeed;

        public ShelfCard(String title, String subtitle, String query, String language, String moodId, int c1, int c2, int seed) {
            this.title = title;
            this.subtitle = subtitle;
            this.query = query;
            this.language = language;
            this.moodId = moodId;
            this.colorStart = c1;
            this.colorEnd = c2;
            this.artSeed = seed;
        }
    }

    // All 30 YUME Moods
    private static final MoodItem[] MOODS = new MoodItem[]{
            new MoodItem("happy", "Happy", "☀", 0xFFF59E0B, 0xFFEC4899, MODE_SAKURA, "Sunlit anime rooftop joy", "happy upbeat pop", 101),
            new MoodItem("sad", "Sad", "💧", 0xFF3B82F6, 0xFF312E81, MODE_RAINY, "Soft tears in twilight rain", "sad emotional ballad", 102),
            new MoodItem("romantic", "Romantic", "💖", 0xFFEC4899, 0xFFA855F7, MODE_SAKURA, "Blossom petals & warm hearts", "romantic love song", 103),
            new MoodItem("chill", "Chill", "🌙", 0xFF06B6D4, 0xFF6366F1, MODE_ANIME, "Easy breezes & slow evenings", "chill acoustic vibes", 104),
            new MoodItem("lofi", "Lo-Fi", "☕", 0xFF8B5CF6, 0xFFEC4899, MODE_RAINY, "Warm vinyl in an anime bedroom", "lofi chill beats", 105),
            new MoodItem("energetic", "Energetic", "⚡", 0xFFF97316, 0xFFEC4899, MODE_MIDNIGHT, "High-voltage shonen energy", "energetic electronic dance", 106),
            new MoodItem("angry", "Angry", "🔥", 0xFFEF4444, 0xFF7F1D1D, MODE_MIDNIGHT, "Stormy battle arc intensity", "rock metal aggressive", 107),
            new MoodItem("lonely", "Lonely", "🌌", 0xFF6366F1, 0xFF1E1B4B, MODE_RAINY, "Empty train window at 2 AM", "lonely ambient sad", 108),
            new MoodItem("motivational", "Motivational", "🚀", 0xFF14B8A6, 0xFF8B5CF6, MODE_ANIME, "Rise again, main character", "motivational epic anthem", 109),
            new MoodItem("nostalgic", "Nostalgic", "📷", 0xFFD97706, 0xFF9333EA, MODE_SAKURA, "Golden summer memories", "90s nostalgic classic", 110),
            new MoodItem("peaceful", "Peaceful", "🍃", 0xFF10B981, 0xFF0F766E, MODE_FOCUS, "Quiet shrine under soft wind", "peaceful ambient piano", 111),
            new MoodItem("sleepy", "Sleepy", "😴", 0xFF4F46E5, 0xFF1E1B4B, MODE_FOCUS, "Starry lullabies & soft clouds", "sleep calm ambient", 112),
            new MoodItem("party", "Party", "🎉", 0xFFEC4899, 0xFF06B6D4, MODE_MIDNIGHT, "Neon Tokyo club lights", "party dj remix dance", 113),
            new MoodItem("focus", "Focus", "🎯", 0xFF0EA5E9, 0xFF4F46E5, MODE_FOCUS, "Deep zone & crystal clarity", "focus instrumental study", 114),
            new MoodItem("gaming", "Gaming", "🎮", 0xFF8B5CF6, 0xFF22D3EE, MODE_MIDNIGHT, "Cyberpunk boss fight beats", "gaming phonk edm synthwave", 115),
            new MoodItem("midnight", "Midnight Vibes", "🌃", 0xFF7C3AED, 0xFF0F172A, MODE_MIDNIGHT, "Shibuya neon after midnight", "midnight synthwave night", 116),
            new MoodItem("heartbroken", "Heartbroken", "💔", 0xFFBE185D, 0xFF1E1B4B, MODE_RAINY, "Echoes of goodbye in rain", "heartbreak sad hindi", 117),
            new MoodItem("dreamy", "Dreamy", "☁", 0xFFC084FC, 0xFFF472B6, MODE_SAKURA, "Floating past pastel clouds", "dreamy shoegaze ethereal", 118),
            new MoodItem("adventure", "Adventure", "🗺", 0xFF0EA5E9, 0xFF10B981, MODE_ANIME, "Chasing horizons across worlds", "epic orchestral adventure", 119),
            new MoodItem("relaxing", "Relaxing", "🫧", 0xFF2DD4BF, 0xFF6366F1, MODE_FOCUS, "Gentle waves & soft synths", "relaxing soft acoustic", 120),
            new MoodItem("emotional", "Emotional", "🥹", 0xFFA855F7, 0xFF2563EB, MODE_RAINY, "Piano swells & anime finales", "emotional piano ballad", 121),
            new MoodItem("confident", "Confident", "👑", 0xFFF59E0B, 0xFFA855F7, MODE_MIDNIGHT, "Unstoppable aura & heavy bass", "hip hop rap confident", 122),
            new MoodItem("rainy", "Rainy Day", "🌧", 0xFF38BDF8, 0xFF334155, MODE_RAINY, "Raindrops tapping the glass", "rainy day lofi jazz", 123),
            new MoodItem("summer", "Summer Vibes", "🌺", 0xFFFB7185, 0xFFFBBF24, MODE_SAKURA, "Festival fireworks & ocean breeze", "summer tropical pop", 124),
            new MoodItem("roadtrip", "Road Trip", "🚗", 0xFFFB923C, 0xFF8B5CF6, MODE_ANIME, "Coastal highways at sunset", "road trip indie pop", 125),
            new MoodItem("love", "Love", "💘", 0xFFF43F5E, 0xFFA855F7, MODE_SAKURA, "Two headphones, one melody", "love acoustic ballad", 126),
            new MoodItem("workout", "Workout", "💪", 0xFFEF4444, 0xFF8B5CF6, MODE_MIDNIGHT, "Max adrenaline training arc", "workout gym bass trap", 127),
            new MoodItem("study", "Study", "📚", 0xFF6366F1, 0xFF06B6D4, MODE_FOCUS, "Midnight desk lamp & calm beats", "study lofi instrumental", 128),
            new MoodItem("travel", "Travel", "✈", 0xFF06B6D4, 0xFFEC4899, MODE_ANIME, "Window seat above pink clouds", "travel indie chill", 129),
            new MoodItem("nature", "Nature", "🌿", 0xFF22C55E, 0xFF0EA5E9, MODE_FOCUS, "Bamboo forests & sunlit streams", "nature flute ambient", 130)
    };

    // 16 Indian + 12 International Languages = 28 Languages (with English prominently featured)
    private static final LanguageItem[] LANGUAGES = new LanguageItem[]{
            // Indian Languages
            new LanguageItem("hindi", "Hindi", "हिन्दी", "IN", true, "hindi song", 0xFFEC4899, 0xFFA855F7,
                    new String[]{"Bollywood Hits", "Romantic Songs", "Sad Songs", "Old Classics", "Trending Hindi", "Party Songs"}),
            new LanguageItem("english", "English", "English", "GL", true, "english pop song", 0xFF3B82F6, 0xFF8B5CF6,
                    new String[]{"Pop", "Rock", "Hip-Hop", "EDM", "Romantic", "Sad Songs"}),
            new LanguageItem("gujarati", "Gujarati", "ગુજરાતી", "IN", true, "gujarati", 0xFFF59E0B, 0xFFEC4899,
                    new String[]{"Gujarati Garba", "Gujarati Folk", "Gujarati Romantic", "Gujarati Trending", "Gujarati Classics", "Gujarati Devotional"}),
            new LanguageItem("punjabi", "Punjabi", "ਪੰਜਾਬੀ", "IN", true, "punjabi song", 0xFFF97316, 0xFF8B5CF6,
                    new String[]{"Punjabi Hits", "Bhangra", "Punjabi Love Songs", "Punjabi Sad Songs", "Trending Punjabi"}),
            new LanguageItem("marathi", "Marathi", "मराठी", "IN", true, "marathi song", 0xFFEF4444, 0xFFA855F7,
                    new String[]{"Marathi Hits", "Lavani", "Romantic Marathi", "Marathi Classics"}),
            new LanguageItem("tamil", "Tamil", "தமிழ்", "IN", true, "tamil song", 0xFF06B6D4, 0xFF8B5CF6,
                    new String[]{"Kollywood Hits", "Tamil Romantic", "Tamil Melody", "Tamil Party"}),
            new LanguageItem("telugu", "Telugu", "తెలుగు", "IN", true, "telugu song", 0xFF10B981, 0xFF3B82F6,
                    new String[]{"Tollywood Hits", "Telugu Love", "Telugu Mass Beats", "Telugu Classics"}),
            new LanguageItem("malayalam", "Malayalam", "മലയാളം", "IN", true, "malayalam song", 0xFF14B8A6, 0xFF8B5CF6,
                    new String[]{"Mollywood Hits", "Malayalam Melody", "Romantic Malayalam", "Folk"}),
            new LanguageItem("kannada", "Kannada", "ಕನ್ನಡ", "IN", true, "kannada song", 0xFFF59E0B, 0xFFEF4444,
                    new String[]{"Sandalwood Hits", "Kannada Love", "Kannada Classics", "Trending"}),
            new LanguageItem("bengali", "Bengali", "বাংলা", "IN", true, "bengali song", 0xFFEC4899, 0xFF6366F1,
                    new String[]{"Bangla Hits", "Rabindra Sangeet", "Bengali Romantic", "Folk"}),
            new LanguageItem("bhojpuri", "Bhojpuri", "भोजपुरी", "IN", true, "bhojpuri song", 0xFFFB923C, 0xFFEC4899,
                    new String[]{"Bhojpuri Hits", "Party Beats", "Romantic", "Folk"}),
            new LanguageItem("haryanvi", "Haryanvi", "हरियाणवी", "IN", true, "haryanvi song", 0xFFA855F7, 0xFF06B6D4,
                    new String[]{"Haryanvi Hits", "DJ Bass", "Trending Haryanvi", "Folk"}),
            new LanguageItem("assamese", "Assamese", "অসমীয়া", "IN", true, "assamese song", 0xFF22C55E, 0xFF0EA5E9,
                    new String[]{"Bihu Beats", "Assamese Hits", "Romantic", "Folk"}),
            new LanguageItem("odia", "Odia", "ଓଡ଼ିଆ", "IN", true, "odia song", 0xFF8B5CF6, 0xFFF43F5E,
                    new String[]{"Odia Hits", "Romantic", "Devotional", "Folk"}),
            new LanguageItem("urdu", "Urdu", "اردو", "IN", true, "urdu ghazal", 0xFF6366F1, 0xFFEC4899,
                    new String[]{"Ghazals", "Qawwali", "Romantic Urdu", "Sufi"}),
            new LanguageItem("rajasthani", "Rajasthani", "राजस्थानी", "IN", true, "rajasthani folk", 0xFFF59E0B, 0xFFBE185D,
                    new String[]{"Folk Classics", "Ghoomar", "Rajasthani DJ", "Devotional"}),

            // International Languages
            new LanguageItem("japanese", "Japanese", "日本語", "JP", false, "anime opening jpop", 0xFFEC4899, 0xFF6366F1,
                    new String[]{"J-Pop", "Anime Openings", "Anime Endings", "Japanese Lo-Fi"}),
            new LanguageItem("korean", "Korean", "한국어", "KR", false, "kpop korean", 0xFFA855F7, 0xFF06B6D4,
                    new String[]{"K-Pop", "Korean Ballads", "Korean Romantic", "OST Vibes"}),
            new LanguageItem("spanish", "Spanish", "Español", "ES", false, "spanish latin pop", 0xFFF97316, 0xFFEC4899,
                    new String[]{"Latin Pop", "Reggaeton", "Romantic", "Acoustic"}),
            new LanguageItem("french", "French", "Français", "FR", false, "french pop lofi", 0xFF3B82F6, 0xFFEC4899,
                    new String[]{"French Pop", "Chanson", "French Lo-Fi", "Chill"}),
            new LanguageItem("german", "German", "Deutsch", "DE", false, "german pop edm", 0xFF6366F1, 0xFF14B8A6,
                    new String[]{"German Pop", "Techno", "Rap", "Chill"}),
            new LanguageItem("arabic", "Arabic", "العربية", "AR", false, "arabic music", 0xFFF59E0B, 0xFF8B5CF6,
                    new String[]{"Arabic Pop", "Oud Chill", "Romantic", "Dance"}),
            new LanguageItem("portuguese", "Portuguese", "Português", "PT", false, "brazilian portuguese music", 0xFF10B981, 0xFFF59E0B,
                    new String[]{"Bossa Nova", "Brazilian Pop", "Funk", "Chill"}),
            new LanguageItem("chinese", "Chinese", "中文", "CN", false, "chinese cpop", 0xFFEF4444, 0xFFA855F7,
                    new String[]{"C-Pop", "Mandopop", "Chinese Lo-Fi", "Classical"}),
            new LanguageItem("italian", "Italian", "Italiano", "IT", false, "italian pop", 0xFF22C55E, 0xFFEC4899,
                    new String[]{"Italian Pop", "Romantic", "Indie", "Classics"}),
            new LanguageItem("turkish", "Turkish", "Türkçe", "TR", false, "turkish pop", 0xFF06B6D4, 0xFFEC4899,
                    new String[]{"Turkish Pop", "Deep House", "Acoustic", "Folk"}),
            new LanguageItem("russian", "Russian", "Русский", "RU", false, "russian phonk pop", 0xFF7C3AED, 0xFF0EA5E9,
                    new String[]{"Phonk", "Russian Pop", "Rock", "Night Drive"}),
            new LanguageItem("thai", "Thai", "ไทย", "TH", false, "thai pop indie", 0xFFEC4899, 0xFF14B8A6,
                    new String[]{"T-Pop", "Thai Indie", "Romantic", "Chill"})
    };

    public static final String[] TRENDING_SEARCHES = new String[]{
            "Anime Opening", "Arijit Singh", "Gujarati Garba", "Diljit Dosanjh",
            "Lo-Fi Chill", "K-Pop", "Kesariya", "Japanese Lo-Fi",
            "Punjabi Party", "Midnight Synthwave", "Romantic Hindi", "Dandiya"
    };

    public static final String[] POPULAR_ARTISTS = new String[]{
            "Arijit Singh", "Shreya Ghoshal", "Diljit Dosanjh", "Aditya Gadhvi",
            "AP Dhillon", "Karan Aujla", "YOASOBI", "A.R. Rahman",
            "Neha Kakkar", "Kinjal Dave", "Jubin Nautiyal", "The Weeknd"
    };

    public static MoodItem[] getAllMoods() { return MOODS; }

    public static MoodItem findMood(String id) {
        if (id != null) {
            for (MoodItem m : MOODS) if (m.id.equalsIgnoreCase(id)) return m;
        }
        return MOODS[0];
    }

    public static LanguageItem[] getAllLanguages() { return LANGUAGES; }

    public static List<LanguageItem> getIndianLanguages() {
        List<LanguageItem> out = new ArrayList<>();
        for (LanguageItem l : LANGUAGES) if (l.isIndian) out.add(l);
        return out;
    }

    public static List<LanguageItem> getInternationalLanguages() {
        List<LanguageItem> out = new ArrayList<>();
        for (LanguageItem l : LANGUAGES) if (!l.isIndian) out.add(l);
        return out;
    }

    public static LanguageItem findLanguage(String nameOrId) {
        if (nameOrId != null) {
            for (LanguageItem l : LANGUAGES) {
                if (l.id.equalsIgnoreCase(nameOrId) || l.name.equalsIgnoreCase(nameOrId)) return l;
            }
        }
        return LANGUAGES[0];
    }

    public static List<ShelfCard> getHomeFeaturedPlaylists() {
        return Arrays.asList(
                new ShelfCard("Tokyo Neon Night", "Synthwave • J-Pop • Late Vibes", "tokyo neon synthwave jpop", "Japanese", "midnight", 0xFFA855F7, 0xFF06B6D4, 201),
                new ShelfCard("Sakura Rain Lo-Fi", "Study • Peaceful • Anime Beats", "lofi rain anime chill", "Japanese", "lofi", 0xFFEC4899, 0xFF6366F1, 202),
                new ShelfCard("Navratri Garba Night", "Gujarati • Dandiya • Folk", "gujarati garba dandiya", "Gujarati", "party", 0xFFF59E0B, 0xFFEC4899, 203),
                new ShelfCard("Bollywood Sunset", "Hindi • Romantic • Soulful", "romantic hindi bollywood", "Hindi", "romantic", 0xFFF43F5E, 0xFFA855F7, 204),
                new ShelfCard("Punjabi Highway", "Bhangra • Bass • Energy", "punjabi bhangra hits", "Punjabi", "energetic", 0xFFF97316, 0xFF8B5CF6, 205),
                new ShelfCard("Anime Openings Mix", "Epic • Shonen • High Energy", "anime opening jrock", "Japanese", "adventure", 0xFF8B5CF6, 0xFFEC4899, 206)
        );
    }

    public static List<ShelfCard> getDiscoverCharts() {
        return Arrays.asList(
                new ShelfCard("Trending Worldwide", "Top global HQ tracks", "pop trending", "All", "happy", 0xFFA855F7, 0xFFEC4899, 301),
                new ShelfCard("Trending India", "Hindi & Desi chartbusters", "hindi bollywood trending", "Hindi", "party", 0xFFEC4899, 0xFFF59E0B, 302),
                new ShelfCard("Trending Gujarat", "Garba, Folk & Dayro", "gujarati garba", "Gujarati", "party", 0xFFF59E0B, 0xFFEF4444, 303),
                new ShelfCard("Trending Punjab", "Punjabi rap & bhangra", "punjabi song", "Punjabi", "energetic", 0xFFF97316, 0xFF8B5CF6, 304),
                new ShelfCard("Anime Soundtracks", "Openings, Endings & OSTs", "anime soundtrack", "Japanese", "dreamy", 0xFF8B5CF6, 0xFF4BE8FF, 305),
                new ShelfCard("English Pop", "Global pop & EDM", "english pop song", "English", "happy", 0xFF3B82F6, 0xFF06B6D4, 306),
                new ShelfCard("Japanese Music", "J-Pop & Tokyo Lo-Fi", "jpop japanese", "Japanese", "chill", 0xFFEC4899, 0xFF6366F1, 307),
                new ShelfCard("Korean Music", "K-Pop & K-Drama Ballads", "kpop korean", "Korean", "romantic", 0xFFC084FC, 0xFF22D3EE, 308)
        );
    }

    public static String getDynamicGreeting(String userName) {
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String g;
        if (hour < 5) g = "Midnight Vibes";
        else if (hour < 12) g = "Good Morning";
        else if (hour < 17) g = "Good Afternoon";
        else if (hour < 21) g = "Good Evening";
        else g = "Late Night Mode";
        String n = (userName != null && !userName.trim().isEmpty()) ? (", " + userName.trim()) : "";
        return g + n + " ✦";
    }
}
