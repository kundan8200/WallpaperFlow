using System;
using System.Drawing;
using System.IO;
using System.Threading;
using System.Windows.Forms;

namespace WallpaperFlow
{
    static class Program
    {
        private const string MutexName = "Local\\WallpaperFlow_Music_SingleInstance_Mutex";
        private const string ShowEventName = "Local\\WallpaperFlow_Music_ShowWindow_Event";

        [STAThread]
        static int Main(string[] args)
        {
            bool startBackground = false;
            bool selfTest = false;

            if (args != null)
            {
                foreach (string arg in args)
                {
                    if (string.Equals(arg, "--background", StringComparison.OrdinalIgnoreCase)) startBackground = true;
                    else if (string.Equals(arg, "--selftest", StringComparison.OrdinalIgnoreCase)) selfTest = true;
                }
            }

            try { NativeMethods.SetProcessDPIAware(); } catch { }

            if (selfTest)
            {
                try
                {
                    AppSettings s = AppSettings.Load();
                    MusicTasteProfile p = MusicTasteProfile.Load();
                    using (Icon icon = IconHelper.CreateAppIcon(64))
                    {
                        if (icon == null) return 2;
                    }
                    File.WriteAllText(
                        Path.Combine(Path.GetTempPath(), "wallpaperflow_selftest.txt"),
                        string.Format("OK\r\nVersion: {0}\r\nMode: MusicOnly\r\nPlaylists: {1}\r\nLiked: {2}\r\n",
                            AppUpdater.CurrentVersion, p.Playlists.Count, p.LikedTracksCache.Count));
                    return 0;
                }
                catch (Exception ex)
                {
                    File.WriteAllText(Path.Combine(Path.GetTempPath(), "wallpaperflow_selftest.txt"), "FAIL: " + ex.ToString());
                    return 1;
                }
            }

            bool createdNew;
            using (Mutex mutex = new Mutex(true, MutexName, out createdNew))
            {
                if (!createdNew)
                {
                    try
                    {
                        EventWaitHandle evt = EventWaitHandle.OpenExisting(ShowEventName);
                        evt.Set();
                        evt.Close();
                    }
                    catch { }
                    return 0;
                }

                using (EventWaitHandle showEvent = new EventWaitHandle(false, EventResetMode.AutoReset, ShowEventName))
                {
                    Application.EnableVisualStyles();
                    Application.SetCompatibleTextRenderingDefault(false);

                    AppSettings settings = AppSettings.Load();
                    MainForm form = new MainForm(settings, startBackground);

                    Thread listener = new Thread(() =>
                    {
                        while (!form.IsDisposed)
                        {
                            try
                            {
                                if (showEvent.WaitOne(500) && !form.IsDisposed && form.IsHandleCreated)
                                {
                                    form.BeginInvoke(new Action(() => form.ShowMainWindow()));
                                }
                            }
                            catch { break; }
                        }
                    });
                    listener.IsBackground = true;
                    listener.Start();

                    Application.Run(form);
                }
            }
            return 0;
        }
    }
}
