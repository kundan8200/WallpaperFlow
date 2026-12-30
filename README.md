# WallpaperFlow (Windows PC + Android APK)

A lightweight, ad-free suite for **Windows PC** and **Android** combining:
- **Automatic Online Wallpaper Changer** (5 min / 10 min / custom interval, starts automatically after restart)
- **Wallpaper Search & 12 Categories** with live thumbnail browsing & Download button
- **Ad-Free Music Library & Smart Radio Player** (Hindi, English, Punjabi, Liked & Local MP3/M4A files) with Spotify-style recommendation scoring & Download button
- **Direct In-Place Online App Updates** (no uninstall needed, preserves all settings & favorites)

---

## Features

### Wallpaper Automation
- **Windows PC (`WallpaperFlow.exe`)**:
  - Single native `.exe` compiled with Windows' built-in .NET compiler (zero external runtime needed).
  - Auto-starts silently in the system tray on boot (`HKCU\Software\Microsoft\Windows\CurrentVersion\Run`).
  - Sleep/wake aware, offline cache fallback, Favorites folder, fit styles, and one-click Download to `Pictures\WallpaperFlow\`.
- **Android (`WallpaperFlow.apk`)**:
  - Native portrait-matched APK (`minSdk 26`, `targetSdk 34`).
  - Supports **Home Screen**, **Lock Screen**, or **Both**.
  - `AlarmManager` + optional foreground keep-alive service for accurate **5m / 10m** timers + `BOOT_COMPLETED` reboot auto-start.
  - One-tap Download to Gallery (`Pictures/WallpaperFlow/`).

### Online Wallpaper Sources (No API Keys)
- **Smart Mix**, **Bing Daily**, **Wallhaven**, **Reddit**, and **Picsum Photos**.
- 12 categories: `All`, `Nature`, `Space`, `Dark / AMOLED`, `Minimal`, `Mountains`, `City / Cyberpunk`, `Ocean`, `Cars`, `Abstract`, `Anime`, `Architecture`.

### Music Library & Smart Radio (Ad-Free)
- Filter by `All`, `Hindi`, `English`, `Punjabi`, `♥ Liked`, and `My Files`.
- Legal, ad-free playback sources:
  - **Local MP3/M4A/WAV files** (full-length offline songs)
  - **Audius public API** (full-length ad-free streams)
  - **iTunes Search API** (official 30-sec previews with album art + `Spotify ↗` link)
- On-device **Smart Radio** recommender learns from likes, completed plays, early skips, language affinity, artist affinity, recency cooldown, and artist diversity.
- Cached local download-before-play pipeline prevents 302 redirect and MIME playback errors.

### Direct In-Place Online Updates
Both apps are pre-configured to check the **GitHub Releases API URL**:
```text
https://api.github.com/repos/kundan8200/WallpaperFlow/releases/latest
```
or a hosted **`update-manifest.json`** URL.
- **PC**: Replaces `WallpaperFlow.exe` in place and restarts automatically.
- **Android**: Opens Android's native in-place package installer via `ApkFileProvider` (keep the same signing keystore so updates never require uninstalling!).

---

## Building From Source

### Windows PC
```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

### Android APK
```powershell
powershell -ExecutionPolicy Bypass -File .\WallpaperFlow-Android\build-apk.ps1
```
*(Build tools & keystore are cached in `%LOCALAPPDATA%\WallpaperFlowBuild\` so OneDrive and git stay clean.)*

---

## Publishing a Release on GitHub

1. Create a new repository on GitHub (e.g. `WallpaperFlow`).
2. Push this repo:
   ```powershell
   git remote add origin https://github.com/kundan8200/WallpaperFlow.git
   git branch -M main
   git push -u origin main
   ```
3. Push a version tag (or run `.\publish-release.ps1 -Tag v1.5.0` if GitHub CLI is installed), and upload:
   - `WallpaperFlow.exe`
   - `WallpaperFlow-Android\WallpaperFlow.apk`
   - `update-manifest.json`
4. Open the **Check Online Update** dialog in either app — it's already pre-filled with `https://api.github.com/repos/kundan8200/WallpaperFlow/releases/latest`!

> **Important:** Back up `%LOCALAPPDATA%\WallpaperFlowBuild\wallpaperflow.keystore` privately. Never commit your keystore to GitHub. Future Android APKs must be signed with that same keystore to update without uninstalling.
