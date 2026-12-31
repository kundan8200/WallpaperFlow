using System;
using System.IO;
using System.Web.Script.Serialization;

namespace WallpaperFlow
{
    public class AppSettings
    {
        public string UpdateUrl { get; set; }
        public bool AutoStartWithWindows { get; set; }
        public bool MinimizeToTray { get; set; }

        public AppSettings()
        {
            UpdateUrl = AppUpdater.DefaultUpdateUrl;
            AutoStartWithWindows = false;
            MinimizeToTray = true;
        }

        public static string GetAppDataDirectory()
        {
            string baseDir = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
            string dir = Path.Combine(baseDir, "WallpaperFlow");
            if (!Directory.Exists(dir)) Directory.CreateDirectory(dir);
            return dir;
        }

        public static string GetSettingsPath()
        {
            return Path.Combine(GetAppDataDirectory(), "settings.json");
        }

        public static AppSettings Load()
        {
            try
            {
                string path = GetSettingsPath();
                if (File.Exists(path))
                {
                    JavaScriptSerializer ser = new JavaScriptSerializer();
                    AppSettings loaded = ser.Deserialize<AppSettings>(File.ReadAllText(path));
                    if (loaded != null)
                    {
                        loaded.Normalize();
                        return loaded;
                    }
                }
            }
            catch { }
            return new AppSettings();
        }

        public void Save()
        {
            try
            {
                Normalize();
                JavaScriptSerializer ser = new JavaScriptSerializer();
                File.WriteAllText(GetSettingsPath(), ser.Serialize(this));
            }
            catch { }
        }

        public void Normalize()
        {
            if (string.IsNullOrEmpty(UpdateUrl)) UpdateUrl = AppUpdater.DefaultUpdateUrl;
        }
    }
}
