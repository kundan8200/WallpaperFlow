package com.wallpaperflow.app;

public class WallpaperCategory {
    public final String id;
    public final String displayName;
    public final String query;
    public final String redditSubreddits;
    public final String wallhavenCategories;

    public WallpaperCategory(String id, String displayName, String query, String redditSubreddits, String wallhavenCategories) {
        this.id = id;
        this.displayName = displayName;
        this.query = query;
        this.redditSubreddits = redditSubreddits;
        this.wallhavenCategories = wallhavenCategories;
    }

    private static final WallpaperCategory[] ALL = new WallpaperCategory[]{
            new WallpaperCategory("all", "All", "nature landscape", "Amoledbackgrounds+Verticalwallpapers+mobilewallpaper", "110"),
            new WallpaperCategory("nature", "Nature", "nature landscape", "EarthPorn+Verticalwallpapers", "100"),
            new WallpaperCategory("space", "Space", "space galaxy nebula", "spaceporn+Amoledbackgrounds", "100"),
            new WallpaperCategory("dark", "AMOLED", "dark amoled black", "Amoledbackgrounds+darkwallpapers", "100"),
            new WallpaperCategory("minimal", "Minimal", "minimalist minimal", "minimalwallpaper+Amoledbackgrounds", "100"),
            new WallpaperCategory("mountains", "Mountains", "mountains peaks", "EarthPorn+Verticalwallpapers", "100"),
            new WallpaperCategory("city", "City", "city cyberpunk neon", "CityPorn+cyberpunk", "100"),
            new WallpaperCategory("ocean", "Ocean", "ocean beach waves", "waterporn+mobilewallpaper", "100"),
            new WallpaperCategory("cars", "Cars", "supercar sports car", "carporn+Verticalwallpapers", "100"),
            new WallpaperCategory("abstract", "Abstract", "abstract geometric art", "abstractwallpaper+Amoledbackgrounds", "100"),
            new WallpaperCategory("anime", "Anime", "anime scenery", "Animewallpaper+Moescape", "010"),
            new WallpaperCategory("architecture", "Architecture", "modern architecture", "ArchitecturePorn+mobilewallpaper", "100")
    };

    public static WallpaperCategory[] getAll() {
        return ALL;
    }

    public static WallpaperCategory findById(String id) {
        if (id != null && !id.isEmpty()) {
            for (WallpaperCategory c : ALL) {
                if (c.id.equalsIgnoreCase(id)) return c;
            }
        }
        return ALL[0];
    }
}
