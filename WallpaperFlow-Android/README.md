# WallpaperFlow for Android

A proper native Android app (`.apk`) that automatically downloads fresh portrait wallpapers from online sites, sets them as your **Home Screen**, **Lock Screen**, or **Both**, restarts automatically after phone reboot, and switches wallpapers every **5 min, 10 min**, or any custom interval.

## How to Install on Your Phone

1. Send **`WallpaperFlow.apk`** to your Android phone (WhatsApp, Telegram, USB cable, Google Drive, or Nearby Share / Quick Share).
2. Tap **`WallpaperFlow.apk`** on your phone.
3. If Android asks, enable **"Install unknown apps"** for your Files / browser app, then tap **Install**.
4. Open **WallpaperFlow** — it automatically fetches your first portrait wallpaper and starts rotating every **5 minutes**.
5. *(Recommended for Samsung / Xiaomi / OnePlus / Vivo / Oppo)*: Tap **"Allow Unrestricted Background Battery"** inside the app so Android never pauses the 5-minute timer.

## Features

- **Portrait-matched online sources (no API keys required):**
  - **Smart Mix** (cycles all sources below)
  - **Bing Daily** (vertical `1080×1920` wallpapers)
  - **Wallhaven** (SFW portrait wallpapers with topic search & chips like `nature`, `space`, `minimal`, `amoled`, `city`, `ocean`)
  - **Reddit** (`r/Amoledbackgrounds`, `r/Verticalwallpapers`, `r/mobilewallpaper`)
  - **Picsum Photos** (matched to your phone's exact resolution)
- **Home / Lock / Both** screen selection
- **Auto-start after phone restart** (`BOOT_COMPLETED` receiver)
- **Background keep-alive mode** so **5m / 10m** intervals work reliably even on Android 12–15
- **Offline fallback cache** + **Favorites** + **Previous / Next** history

## Rebuilding the APK

```powershell
powershell -ExecutionPolicy Bypass -File .\build-apk.ps1
```
