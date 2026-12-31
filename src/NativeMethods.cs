using System;
using System.Runtime.InteropServices;
using Microsoft.Win32;

namespace WallpaperFlow
{
    public static class NativeMethods
    {
        private const string RunRegistryPath = @"Software\Microsoft\Windows\CurrentVersion\Run";
        private const string RunValueName = "WallpaperFlowMusic";

        [DllImport("user32.dll")]
        public static extern bool SetProcessDPIAware();

        [DllImport("user32.dll", SetLastError = true)]
        public static extern bool DestroyIcon(IntPtr hIcon);

        public static bool SetAutoStart(bool enable, string exePath)
        {
            try
            {
                RegistryKey key = Registry.CurrentUser.OpenSubKey(RunRegistryPath, true);
                if (key == null) return false;

                if (enable)
                {
                    key.SetValue(RunValueName, "\"" + exePath + "\" --background");
                }
                else if (key.GetValue(RunValueName) != null)
                {
                    key.DeleteValue(RunValueName, false);
                }

                // Clean up legacy wallpaper auto-start entry if present
                if (key.GetValue("WallpaperFlow") != null)
                {
                    key.DeleteValue("WallpaperFlow", false);
                }

                key.Close();
                return true;
            }
            catch
            {
                return false;
            }
        }
    }
}
