using System;

namespace WallpaperFlow
{
    public class MusicCategory
    {
        public string Id { get; set; }
        public string DisplayName { get; set; }
        public string AllQuery { get; set; }
        public string HindiQuery { get; set; }
        public string PunjabiQuery { get; set; }
        public string GujaratiQuery { get; set; }
        public string EnglishQuery { get; set; }
        public string[] Keywords { get; set; }

        public MusicCategory(string id, string displayName, string allQ, string hindiQ, string punjabiQ, string gujaratiQ, string englishQ, string[] keywords)
        {
            Id = id;
            DisplayName = displayName;
            AllQuery = allQ;
            HindiQuery = hindiQ;
            PunjabiQuery = punjabiQ;
            GujaratiQuery = gujaratiQ;
            EnglishQuery = englishQ;
            Keywords = keywords;
        }

        public string GetQueryForLanguage(string language)
        {
            if (string.Equals(language, "Hindi", StringComparison.OrdinalIgnoreCase)) return HindiQuery;
            if (string.Equals(language, "Punjabi", StringComparison.OrdinalIgnoreCase)) return PunjabiQuery;
            if (string.Equals(language, "Gujarati", StringComparison.OrdinalIgnoreCase)) return GujaratiQuery;
            if (string.Equals(language, "English", StringComparison.OrdinalIgnoreCase)) return EnglishQuery;
            return AllQuery;
        }

        public static MusicCategory[] GetAll()
        {
            return new MusicCategory[]
            {
                new MusicCategory("all", "All Vibes", "", "hindi song", "punjabi song", "gujarati", "english pop song", new string[] { }),
                new MusicCategory("party", "Party", "party remix", "bollywood dj", "punjabi dj", "dandiya", "party dance", new string[] { "party", "club", "dj", "dance", "night", "beat", "mashup" }),
                new MusicCategory("garba", "Garba / Dandiya", "dandiya", "dandiya", "bhangra", "gujarati", "dance", new string[] { "garba", "dandiya", "navratri", "ras", "raas", "dayro", "sanedo" }),
                new MusicCategory("workout", "Workout", "workout", "gym hindi", "punjabi bass", "gujarati dj", "workout", new string[] { "workout", "gym", "bass", "energy", "fitness", "power", "pump" }),
                new MusicCategory("romantic", "Romantic", "romantic", "romantic hindi", "punjabi love", "gujarati love", "love song", new string[] { "romantic", "love", "pyar", "ishq", "dil", "heart", "mohabbat", "prem" }),
                new MusicCategory("sad", "Sad", "sad song", "sad hindi", "sad punjabi", "gujarati sad", "sad ballad", new string[] { "sad", "alone", "broken", "heartbreak", "cry", "dard", "bewafa", "judaai" }),
                new MusicCategory("lofi", "Lo-fi", "lofi", "lofi hindi", "lofi punjabi", "gujarati lofi", "lofi chill", new string[] { "lofi", "lo-fi", "study", "slowed", "reverb" }),
                new MusicCategory("remix", "DJ / Remix", "dj remix", "hindi remix", "punjabi remix", "gujarati remix", "edm remix", new string[] { "remix", "dj", "edm", "drop", "mashup", "trap", "mix" }),
                new MusicCategory("chill", "Chill", "chill", "chill hindi", "chill punjabi", "gujarati", "chill acoustic", new string[] { "chill", "relax", "acoustic", "calm", "evening", "soft" }),
                new MusicCategory("dance", "Bhangra / Dance", "punjabi bhangra", "bollywood dance", "punjabi bhangra", "dandiya", "club dance", new string[] { "bhangra", "dhol", "dance", "groove", "nach", "disco" }),
                new MusicCategory("retro", "Retro 90s", "90s hindi", "90s hindi", "old punjabi", "gujarati", "90s pop", new string[] { "90s", "80s", "retro", "classic", "old", "evergreen" }),
                new MusicCategory("hiphop", "Hip-Hop", "hip hop", "desi hip hop", "punjabi rap", "gujarati", "hip hop", new string[] { "hip hop", "hip-hop", "rap", "trap", "drill", "freestyle" }),
                new MusicCategory("devotional", "Devotional", "bhajan", "bhajan", "shabad", "gujarati bhajan", "gospel", new string[] { "bhajan", "aarti", "mantra", "shabad", "kirtan", "devotional", "gospel", "shiv", "krishna", "mataji", "ambe" })
            };
        }

        public static MusicCategory FindById(string id)
        {
            MusicCategory[] all = GetAll();
            if (!string.IsNullOrEmpty(id))
            {
                foreach (MusicCategory c in all)
                {
                    if (string.Equals(c.Id, id, StringComparison.OrdinalIgnoreCase)) return c;
                }
            }
            return all[0];
        }

        public static string GuessMood(string text, string fallbackId)
        {
            string s = (text ?? string.Empty).ToLowerInvariant();
            foreach (MusicCategory c in GetAll())
            {
                if (c.Keywords == null) continue;
                foreach (string k in c.Keywords)
                {
                    if (s.Contains(k)) return c.DisplayName;
                }
            }
            MusicCategory fb = FindById(fallbackId);
            return fb.Id == "all" ? "Mix" : fb.DisplayName;
        }
    }
}
