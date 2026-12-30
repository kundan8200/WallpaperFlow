using System;
using System.Drawing;
using System.IO;
using System.Runtime.InteropServices;
using System.Windows.Forms;
using Microsoft.Win32;

namespace WallpaperFlow
{
    public static class NativeMethods
    {
        private const int SPI_SETDESKWALLPAPER = 0x0014;
        private const int SPIF_UPDATEINIFILE = 0x01;
        private const int SPIF_SENDWININICHANGE = 0x02;
        private const int ENUM_CURRENT_SETTINGS = -1;

        private const string RunRegistryPath = @"Software\Microsoft\Windows\CurrentVersion\Run";
        private const string RunValueName = "WallpaperFlow";

        [DllImport("user32.dll", CharSet = CharSet.Auto, SetLastError = true)]
        private static extern int SystemParametersInfo(int uAction, int uParam, string lpvParam, int fuWinIni);

        [DllImport("user32.dll")]
        public static extern bool SetProcessDPIAware();

        [DllImport("user32.dll", CharSet = CharSet.Auto)]
        private static extern bool EnumDisplaySettings(string lpszDeviceName, int iModeNum, ref DEVMODE lpDevMode);

        [DllImport("user32.dll", SetLastError = true)]
        public static extern bool DestroyIcon(IntPtr hIcon);

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Auto)]
        private struct DEVMODE
        {
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)]
            public string dmDeviceName;
            public short dmSpecVersion;
            public short dmDriverVersion;
            public short dmSize;
            public short dmDriverExtra;
            public int dmFields;
            public int dmPositionX;
            public int dmPositionY;
            public int dmDisplayOrientation;
            public int dmDisplayFixedOutput;
            public short dmColor;
            public short dmDuplex;
            public short dmYResolution;
            public short dmTTOption;
            public short dmCollate;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)]
            public string dmFormName;
            public short dmLogPixels;
            public int dmBitsPerPel;
            public int dmPelsWidth;
            public int dmPelsHeight;
            public int dmDisplayFlags;
            public int dmDisplayFrequency;
            public int dmICMMethod;
            public int dmICMIntent;
            public int dmMediaType;
            public int dmDitherType;
            public int dmReserved1;
            public int dmReserved2;
            public int dmPanningWidth;
            public int dmPanningHeight;
        }

        public static Size GetPrimaryScreenPhysicalResolution()
        {
            try
            {
                DEVMODE dm = new DEVMODE();
                dm.dmSize = (short)Marshal.SizeOf(typeof(DEVMODE));
                if (EnumDisplaySettings(null, ENUM_CURRENT_SETTINGS, ref dm) && dm.dmPelsWidth > 0 && dm.dmPelsHeight > 0)
                {
                    return new Size(dm.dmPelsWidth, dm.dmPelsHeight);
                }
            }
            catch
            {
                // Fallback below
            }

            Rectangle bounds = Screen.PrimaryScreen.Bounds;
            return new Size(Math.Max(1280, bounds.Width), Math.Max(720, bounds.Height));
        }

        public static bool SetDesktopWallpaper(string imagePath, WallpaperFitStyle fitStyle)
        {
            if (string.IsNullOrEmpty(imagePath) || !File.Exists(imagePath))
            {
                return false;
            }

            try
            {
                RegistryKey key = Registry.CurrentUser.OpenSubKey(@"Control Panel\Desktop", true);
                if (key != null)
                {
                    string wallpaperStyle = "10"; // Fill
                    string tileWallpaper = "0";

                    switch (fitStyle)
                    {
                        case WallpaperFitStyle.Fill:
                            wallpaperStyle = "10";
                            tileWallpaper = "0";
                            break;
                        case WallpaperFitStyle.Fit:
                            wallpaperStyle = "6";
                            tileWallpaper = "0";
                            break;
                        case WallpaperFitStyle.Stretch:
                            wallpaperStyle = "2";
                            tileWallpaper = "0";
                            break;
                        case WallpaperFitStyle.Tile:
                            wallpaperStyle = "0";
                            tileWallpaper = "1";
                            break;
                        case WallpaperFitStyle.Center:
                            wallpaperStyle = "0";
                            tileWallpaper = "0";
                            break;
                    }

                    key.SetValue("WallpaperStyle", wallpaperStyle);
                    key.SetValue("TileWallpaper", tileWallpaper);
                    key.Close();
                }

                string fullPath = Path.GetFullPath(imagePath);
                int result = SystemParametersInfo(SPI_SETDESKWALLPAPER, 0, fullPath, SPIF_UPDATEINIFILE | SPIF_SENDWININICHANGE);
                return result != 0;
            }
            catch
            {
                return false;
            }
        }

        public static bool IsAutoStartEnabled()
        {
            try
            {
                RegistryKey key = Registry.CurrentUser.OpenSubKey(RunRegistryPath, false);
                if (key == null) return false;
                object val = key.GetValue(RunValueName);
                key.Close();
                return val != null && !string.IsNullOrEmpty(val.ToString());
            }
            catch
            {
                return false;
            }
        }

        public static bool SetAutoStart(bool enable, string exePath)
        {
            try
            {
                RegistryKey key = Registry.CurrentUser.OpenSubKey(RunRegistryPath, true);
                if (key == null) return false;

                if (enable)
                {
                    string command = "\"" + exePath + "\" --background";
                    key.SetValue(RunValueName, command);
                }
                else
                {
                    if (key.GetValue(RunValueName) != null)
                    {
                        key.DeleteValue(RunValueName, false);
                    }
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
