using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Net;
using System.Text;
using System.Web.Script.Serialization;

namespace WallpaperFlow
{
    public class UpdateInfo
    {
        public bool HasUpdate { get; set; }
        public string LatestVersion { get; set; }
        public string DownloadUrl { get; set; }
        public string ReleaseNotes { get; set; }
        public string Message { get; set; }
    }

    public static class AppUpdater
    {
        public const string CurrentVersion = "2.3.0";
        public const string DefaultUpdateUrl = "https://api.github.com/repos/kundan8200/WallpaperFlow/releases/latest";
        private const string UserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) WallpaperFlow/2.3";

        public static UpdateInfo CheckForUpdates(string manifestOrRepoUrl)
        {
            UpdateInfo info = new UpdateInfo();
            info.HasUpdate = false;
            info.LatestVersion = CurrentVersion;

            string url = (manifestOrRepoUrl ?? string.Empty).Trim();
            if (string.IsNullOrEmpty(url))
            {
                info.Message = "Paste your update.json URL (or GitHub repo release API URL) first.";
                return info;
            }

            if (!url.StartsWith("https://", StringComparison.OrdinalIgnoreCase) &&
                !url.StartsWith("http://", StringComparison.OrdinalIgnoreCase))
            {
                info.Message = "Update URL must start with https://";
                return info;
            }

            try
            {
                ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072;
                string json = HttpGetString(url, 15000);
                JavaScriptSerializer ser = new JavaScriptSerializer();
                ser.MaxJsonLength = int.MaxValue;
                Dictionary<string, object> root = ser.Deserialize<Dictionary<string, object>>(json);
                if (root == null)
                {
                    info.Message = "Invalid update manifest response.";
                    return info;
                }

                string latestVer = string.Empty;
                string downloadUrl = string.Empty;
                string notes = string.Empty;

                // Format 1: Custom WallpaperFlow update-manifest.json
                if (root.ContainsKey("pc") && root["pc"] is Dictionary<string, object>)
                {
                    Dictionary<string, object> pc = (Dictionary<string, object>)root["pc"];
                    latestVer = GetString(pc, "version");
                    downloadUrl = GetString(pc, "downloadUrl");
                    notes = GetString(pc, "notes");
                }
                // Format 2: GitHub Releases latest API (https://api.github.com/repos/OWNER/REPO/releases/latest)
                else if (root.ContainsKey("tag_name"))
                {
                    latestVer = GetString(root, "tag_name").TrimStart('v', 'V');
                    notes = GetString(root, "body");
                    if (root.ContainsKey("assets") && root["assets"] is ArrayList)
                    {
                        ArrayList assets = (ArrayList)root["assets"];
                        foreach (object item in assets)
                        {
                            Dictionary<string, object> asset = item as Dictionary<string, object>;
                            if (asset == null) continue;
                            string name = GetString(asset, "name");
                            if (name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase))
                            {
                                downloadUrl = GetString(asset, "browser_download_url");
                                break;
                            }
                        }
                    }
                }
                else
                {
                    info.Message = "Unrecognized update JSON format.";
                    return info;
                }

                if (string.IsNullOrEmpty(latestVer))
                {
                    info.Message = "No version found in update feed.";
                    return info;
                }

                info.LatestVersion = latestVer;
                info.DownloadUrl = downloadUrl;
                info.ReleaseNotes = notes;

                if (CompareVersions(latestVer, CurrentVersion) > 0 && !string.IsNullOrEmpty(downloadUrl))
                {
                    info.HasUpdate = true;
                    info.Message = string.Format("Update available: v{0} (current v{1})", latestVer, CurrentVersion);
                }
                else
                {
                    info.HasUpdate = false;
                    info.Message = string.Format("You're up to date (v{0}).", CurrentVersion);
                }
                return info;
            }
            catch (Exception ex)
            {
                info.Message = "Update check failed: " + ex.Message;
                return info;
            }
        }

        public static string DownloadUpdateExe(string downloadUrl, Action<int> onProgress)
        {
            if (string.IsNullOrEmpty(downloadUrl)) return null;

            ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072;
            string updatesDir = Path.Combine(AppSettings.GetAppDataDirectory(), "Updates");
            if (!Directory.Exists(updatesDir)) Directory.CreateDirectory(updatesDir);
            string targetExe = Path.Combine(updatesDir, "WallpaperFlow_new.exe");
            string tmpExe = targetExe + ".tmp";

            HttpWebRequest req = (HttpWebRequest)WebRequest.Create(downloadUrl);
            req.Method = "GET";
            req.UserAgent = UserAgent;
            req.AllowAutoRedirect = true;
            req.Timeout = 45000;
            req.ReadWriteTimeout = 45000;

            using (HttpWebResponse resp = (HttpWebResponse)req.GetResponse())
            using (Stream stream = resp.GetResponseStream())
            using (FileStream fs = new FileStream(tmpExe, FileMode.Create, FileAccess.Write))
            {
                long totalLen = resp.ContentLength;
                byte[] buf = new byte[32768];
                int n;
                long total = 0;
                int lastPct = -1;
                while ((n = stream.Read(buf, 0, buf.Length)) > 0)
                {
                    fs.Write(buf, 0, n);
                    total += n;
                    if (onProgress != null && totalLen > 0)
                    {
                        int pct = (int)((total * 100L) / totalLen);
                        if (pct >= lastPct + 4 || pct == 100)
                        {
                            lastPct = pct;
                            onProgress(pct);
                        }
                    }
                }
            }

            // Basic PE executable validation ("MZ" magic header + minimum size)
            FileInfo fi = new FileInfo(tmpExe);
            if (!fi.Exists || fi.Length < 20480)
            {
                try { File.Delete(tmpExe); } catch { }
                throw new InvalidDataException("Downloaded file is too small or invalid.");
            }
            byte[] header = new byte[2];
            using (FileStream check = File.OpenRead(tmpExe))
            {
                check.Read(header, 0, 2);
            }
            if (header[0] != (byte)'M' || header[1] != (byte)'Z')
            {
                try { File.Delete(tmpExe); } catch { }
                throw new InvalidDataException("Downloaded file is not a valid Windows executable.");
            }

            if (File.Exists(targetExe)) File.Delete(targetExe);
            File.Move(tmpExe, targetExe);
            return targetExe;
        }

        public static void ApplyUpdateAndRestart(string newExePath, string currentExePath)
        {
            string updatesDir = Path.GetDirectoryName(newExePath);
            string batPath = Path.Combine(updatesDir, "apply_update.bat");

            StringBuilder sb = new StringBuilder();
            sb.AppendLine("@echo off");
            sb.AppendLine("timeout /t 2 /nobreak >nul");
            sb.AppendLine(":retry");
            sb.AppendLine(string.Format("copy /Y \"{0}\" \"{1}\" >nul 2>&1", newExePath, currentExePath));
            sb.AppendLine("if errorlevel 1 (");
            sb.AppendLine("  timeout /t 1 /nobreak >nul");
            sb.AppendLine("  goto retry");
            sb.AppendLine(")");
            sb.AppendLine(string.Format("start \"\" \"{0}\"", currentExePath));
            sb.AppendLine(string.Format("del /Q \"{0}\" >nul 2>&1", newExePath));
            sb.AppendLine("del /Q \"%~f0\" >nul 2>&1");

            File.WriteAllText(batPath, sb.ToString(), Encoding.Default);

            ProcessStartInfo psi = new ProcessStartInfo();
            psi.FileName = batPath;
            psi.CreateNoWindow = true;
            psi.UseShellExecute = false;
            psi.WindowStyle = ProcessWindowStyle.Hidden;
            Process.Start(psi);
        }

        private static int CompareVersions(string a, string b)
        {
            int[] pa = ParseVersionParts(a);
            int[] pb = ParseVersionParts(b);
            for (int i = 0; i < 3; i++)
            {
                if (pa[i] != pb[i]) return pa[i].CompareTo(pb[i]);
            }
            return 0;
        }

        private static int[] ParseVersionParts(string v)
        {
            int[] res = new int[] { 0, 0, 0 };
            if (string.IsNullOrEmpty(v)) return res;
            string clean = v.Trim().TrimStart('v', 'V');
            string[] parts = clean.Split('.');
            for (int i = 0; i < Math.Min(3, parts.Length); i++)
            {
                int n;
                if (int.TryParse(parts[i], out n)) res[i] = n;
            }
            return res;
        }

        private static string HttpGetString(string url, int timeoutMs)
        {
            HttpWebRequest req = (HttpWebRequest)WebRequest.Create(url);
            req.Method = "GET";
            req.UserAgent = UserAgent;
            req.Accept = "application/json, text/plain, */*";
            req.Timeout = timeoutMs;
            req.ReadWriteTimeout = timeoutMs;
            req.AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate;
            using (HttpWebResponse resp = (HttpWebResponse)req.GetResponse())
            using (Stream s = resp.GetResponseStream())
            using (StreamReader r = new StreamReader(s, Encoding.UTF8))
            {
                return r.ReadToEnd();
            }
        }

        private static string GetString(Dictionary<string, object> dict, string key)
        {
            object val;
            if (dict.TryGetValue(key, out val) && val != null) return val.ToString();
            return string.Empty;
        }
    }
}
