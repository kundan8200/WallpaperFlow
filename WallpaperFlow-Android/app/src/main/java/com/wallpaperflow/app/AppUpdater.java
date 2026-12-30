package com.wallpaperflow.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class AppUpdater {
    public static final String DEFAULT_UPDATE_URL = "https://api.github.com/repos/kundan8200/WallpaperFlow/releases/latest";
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 14) WallpaperFlow/1.5";

    public static class UpdateInfo {
        public boolean hasUpdate;
        public int latestVersionCode;
        public String latestVersionName = "";
        public String downloadUrl = "";
        public String notes = "";
        public String message = "";
    }

    public static int getCurrentVersionCode(Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return (int) pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (Exception e) {
            return 1;
        }
    }

    public static String getCurrentVersionName(Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "1.5.0";
        } catch (Exception e) {
            return "1.5.0";
        }
    }

    public static UpdateInfo checkForUpdates(Context context, String urlStr) {
        UpdateInfo info = new UpdateInfo();
        int curCode = getCurrentVersionCode(context);
        String curName = getCurrentVersionName(context);

        String url = urlStr != null ? urlStr.trim() : "";
        if (url.isEmpty()) {
            info.message = "Paste your update.json URL (or GitHub releases/latest API URL) first.";
            return info;
        }
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            info.message = "URL must start with https://";
            return info;
        }

        try {
            String json = httpGetString(url, 15000);
            JSONObject root = new JSONObject(json);

            int latestCode = 0;
            String latestName = "";
            String dlUrl = "";
            String notes = "";

            if (root.has("android")) {
                JSONObject a = root.getJSONObject("android");
                latestCode = a.optInt("versionCode", 0);
                latestName = a.optString("versionName", "");
                dlUrl = a.optString("downloadUrl", "");
                notes = a.optString("notes", "");
            } else if (root.has("tag_name")) {
                latestName = root.optString("tag_name", "").replaceFirst("^[vV]", "");
                notes = root.optString("body", "");
                JSONArray assets = root.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.optJSONObject(i);
                        if (asset == null) continue;
                        String name = asset.optString("name", "");
                        if (name.toLowerCase().endsWith(".apk")) {
                            dlUrl = asset.optString("browser_download_url", "");
                            break;
                        }
                    }
                }
                if (!dlUrl.isEmpty() && !latestName.equals(curName)) {
                    latestCode = curCode + 1;
                }
            } else {
                info.message = "Unrecognized update JSON format.";
                return info;
            }

            info.latestVersionCode = latestCode;
            info.latestVersionName = latestName;
            info.downloadUrl = dlUrl;
            info.notes = notes;

            if (latestCode > curCode && !dlUrl.isEmpty()) {
                info.hasUpdate = true;
                info.message = "Update available: v" + latestName + " (current v" + curName + ")";
            } else {
                info.hasUpdate = false;
                info.message = "You're up to date (v" + curName + ").";
            }
            return info;
        } catch (Exception e) {
            info.message = "Update check failed: " + e.getMessage();
            return info;
        }
    }

    public interface ProgressListener {
        void onProgress(int percent);
    }

    public static File downloadApk(Context context, String downloadUrl, ProgressListener listener) throws Exception {
        File outFile = ApkFileProvider.getUpdateApkFile(context);
        File tmp = new File(outFile.getParentFile(), "WallpaperFlow_update.tmp");

        HttpURLConnection conn = null;
        try {
            URL url = new URL(downloadUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(25000);
            conn.setReadTimeout(45000);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code);
            }

            long totalLen = conn.getContentLength();
            InputStream is = conn.getInputStream();
            FileOutputStream fos = new FileOutputStream(tmp);
            byte[] buf = new byte[16384];
            int n;
            long total = 0;
            int lastPct = -1;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n);
                total += n;
                if (listener != null && totalLen > 0) {
                    int pct = (int) ((total * 100L) / totalLen);
                    if (pct >= lastPct + 5 || pct == 100) {
                        lastPct = pct;
                        listener.onProgress(pct);
                    }
                }
            }
            fos.flush();
            fos.close();
            is.close();
        } finally {
            if (conn != null) conn.disconnect();
        }

        if (tmp.length() < 20480) {
            tmp.delete();
            throw new Exception("Downloaded APK is too small or invalid.");
        }

        // Verify APK ZIP magic bytes ('P','K')
        FileInputStream check = new FileInputStream(tmp);
        byte[] hdr = new byte[2];
        int read = check.read(hdr);
        check.close();
        if (read != 2 || hdr[0] != 'P' || hdr[1] != 'K') {
            tmp.delete();
            throw new Exception("Downloaded file is not a valid APK.");
        }

        if (outFile.exists()) outFile.delete();
        if (!tmp.renameTo(outFile)) outFile = tmp;
        return outFile;
    }

    public static void installUpdateInPlace(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!activity.getPackageManager().canRequestPackageInstalls()) {
                Intent permIntent = new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(permIntent);
                return;
            }
        }

        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(ApkFileProvider.getUpdateApkUri(), "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(intent);
    }

    private static String httpGetString(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return sb.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
