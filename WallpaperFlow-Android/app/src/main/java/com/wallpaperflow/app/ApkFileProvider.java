package com.wallpaperflow.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;

// Minimal zero-dependency ContentProvider serving only the downloaded update APK for in-place install.
public class ApkFileProvider extends ContentProvider {
    public static final String AUTHORITY = "com.wallpaperflow.app.apkprovider";

    public static File getUpdateApkFile(Context context) {
        File dir = new File(context.getCacheDir(), "updates");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "WallpaperFlow_update.apk");
    }

    public static Uri getUpdateApkUri() {
        return Uri.parse("content://" + AUTHORITY + "/WallpaperFlow_update.apk");
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null || uri == null) throw new FileNotFoundException("Missing context");
        String seg = uri.getLastPathSegment();
        if (!"WallpaperFlow_update.apk".equals(seg)) {
            throw new FileNotFoundException("File not allowed");
        }
        File file = getUpdateApkFile(ctx);
        if (!file.exists()) {
            throw new FileNotFoundException("Update APK missing");
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
