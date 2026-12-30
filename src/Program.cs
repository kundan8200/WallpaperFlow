using System;
using System.Drawing;
using System.IO;
using System.Net;
using System.Threading;
using System.Windows.Forms;

namespace WallpaperFlow
{
    static class Program
    {
        private const string MutexName = "Local\\WallpaperFlow_SingleInstance_Mutex";
        private const string ShowEventName = "Local\\WallpaperFlow_ShowWindow_Event";

        [STAThread]
        static int Main(string[] args)
        {
            bool startBackground = false;
            bool selfTest = false;

            if (args != null)
            {
                foreach (string arg in args)
                {
                    if (string.Equals(arg, "--background", StringComparison.OrdinalIgnoreCase) ||
                        string.Equals(arg, "-b", StringComparison.OrdinalIgnoreCase))
                    {
                        startBackground = true;
                    }
                    else if (string.Equals(arg, "--selftest", StringComparison.OrdinalIgnoreCase))
                    {
                        selfTest = true;
                    }
                }
            }

            try
            {
                NativeMethods.SetProcessDPIAware();
            }
            catch
            {
                // Ignore if unsupported
            }

            if (selfTest)
            {
                return RunSelfTest();
            }

            bool createdNew;
            using (Mutex mutex = new Mutex(true, MutexName, out createdNew))
            {
                if (!createdNew)
                {
                    // Signal existing instance to bring its window to the front
                    try
                    {
                        EventWaitHandle showEvt = EventWaitHandle.OpenExisting(ShowEventName);
                        showEvt.Set();
                        showEvt.Close();
                    }
                    catch
                    {
                        // Ignore if handle not yet created
                    }
                    return 0;
                }

                using (EventWaitHandle showEvent = new EventWaitHandle(false, EventResetMode.AutoReset, ShowEventName))
                {
                    Application.EnableVisualStyles();
                    Application.SetCompatibleTextRenderingDefault(false);

                    AppSettings settings = AppSettings.Load();
                    MainForm form = new MainForm(settings, startBackground);

                    // Listen for secondary launches asking us to restore the window
                    Thread listener = new Thread(() =>
                    {
                        while (!form.IsDisposed)
                        {
                            try
                            {
                                if (showEvent.WaitOne(500))
                                {
                                    if (!form.IsDisposed && form.IsHandleCreated)
                                    {
                                        form.BeginInvoke(new Action(() => form.ShowMainWindow()));
                                    }
                                }
                            }
                            catch
                            {
                                break;
                            }
                        }
                    });
                    listener.IsBackground = true;
                    listener.Start();

                    Application.Run(form);
                }
            }

            return 0;
        }

        private static int RunSelfTest()
        {
            try
            {
                Size res = NativeMethods.GetPrimaryScreenPhysicalResolution();
                AppSettings s = AppSettings.Load();
                s.Normalize();

                using (Icon icon = IconHelper.CreateAppIcon(64))
                {
                    if (icon == null || icon.Width != 64)
                    {
                        return 2;
                    }
                }

                string reportPath = Path.Combine(Path.GetTempPath(), "wallpaperflow_selftest.txt");
                File.WriteAllText(
                    reportPath,
                    string.Format(
                        "OK\r\nScreen: {0}x{1}\r\nInterval: {2} min\r\nSource: {3}\r\nCache: {4}\r\nAutoStart: {5}\r\n",
                        res.Width, res.Height, s.IntervalMinutes, s.SourceMode, s.CacheDirectory, s.AutoStartWithWindows));

                return 0;
            }
            catch (Exception ex)
            {
                string reportPath = Path.Combine(Path.GetTempPath(), "wallpaperflow_selftest.txt");
                File.WriteAllText(reportPath, "FAIL: " + ex.ToString());
                return 1;
            }
        }
    }
}
