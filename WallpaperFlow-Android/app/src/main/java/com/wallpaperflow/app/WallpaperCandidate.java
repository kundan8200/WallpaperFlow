package com.wallpaperflow.app;

public class WallpaperCandidate {
    public String imageUrl;
    public String thumbnailUrl;
    public String title;
    public String source;
    public String originUrl;
    public int width;
    public int height;

    public WallpaperCandidate(String imageUrl, String title, String source, String originUrl, int width, int height) {
        this(imageUrl, imageUrl, title, source, originUrl, width, height);
    }

    public WallpaperCandidate(String imageUrl, String thumbnailUrl, String title, String source, String originUrl, int width, int height) {
        this.imageUrl = imageUrl != null ? imageUrl : "";
        this.thumbnailUrl = (thumbnailUrl != null && !thumbnailUrl.isEmpty()) ? thumbnailUrl : this.imageUrl;
        this.title = title != null && !title.isEmpty() ? title : "Wallpaper";
        this.source = source != null && !source.isEmpty() ? source : "Online";
        this.originUrl = originUrl != null ? originUrl : "";
        this.width = width;
        this.height = height;
    }
}
