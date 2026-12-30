using System;
using System.Drawing;
using System.Drawing.Drawing2D;

namespace WallpaperFlow
{
    public static class IconHelper
    {
        public static Icon CreateAppIcon(int size)
        {
            using (Bitmap bmp = DrawIconBitmap(size))
            {
                IntPtr hIcon = bmp.GetHicon();
                try
                {
                    using (Icon temp = Icon.FromHandle(hIcon))
                    {
                        return (Icon)temp.Clone();
                    }
                }
                finally
                {
                    NativeMethods.DestroyIcon(hIcon);
                }
            }
        }

        // Crisp 2D Anime Mt. Fuji + Sakura twilight icon
        public static Bitmap DrawIconBitmap(int size)
        {
            Bitmap bmp = new Bitmap(size, size);
            using (Graphics g = Graphics.FromImage(bmp))
            {
                g.SmoothingMode = SmoothingMode.AntiAlias;
                g.InterpolationMode = InterpolationMode.HighQualityBicubic;
                g.Clear(Color.Transparent);

                float pad = Math.Max(1f, size * 0.04f);
                RectangleF rect = new RectangleF(pad, pad, size - pad * 2f, size - pad * 2f);
                float radius = size * 0.24f;

                using (GraphicsPath bgPath = CreateRoundedRect(rect, radius))
                {
                    using (LinearGradientBrush bgBrush = new LinearGradientBrush(
                        rect,
                        Color.FromArgb(26, 14, 58),
                        Color.FromArgb(255, 79, 163),
                        LinearGradientMode.Vertical))
                    {
                        g.FillPath(bgBrush, bgPath);
                    }

                    g.SetClip(bgPath);

                    // Glowing anime sun/moon
                    float sunSize = size * 0.42f;
                    RectangleF sunRect = new RectangleF(size * 0.29f, size * 0.20f, sunSize, sunSize);
                    using (LinearGradientBrush sunBrush = new LinearGradientBrush(
                        sunRect,
                        Color.FromArgb(255, 245, 190),
                        Color.FromArgb(255, 130, 185),
                        LinearGradientMode.Vertical))
                    {
                        g.FillEllipse(sunBrush, sunRect);
                    }

                    // 2D Mt. Fuji silhouette
                    PointF[] fuji = new PointF[]
                    {
                        new PointF(-2f, size),
                        new PointF(size * 0.36f, size * 0.50f),
                        new PointF(size * 0.50f, size * 0.45f),
                        new PointF(size * 0.64f, size * 0.50f),
                        new PointF(size + 2f, size)
                    };
                    using (SolidBrush fujiBrush = new SolidBrush(Color.FromArgb(255, 22, 16, 48)))
                    {
                        g.FillPolygon(fujiBrush, fuji);
                    }

                    // Crisp cel snow cap
                    PointF[] snow = new PointF[]
                    {
                        new PointF(size * 0.37f, size * 0.56f),
                        new PointF(size * 0.45f, size * 0.47f),
                        new PointF(size * 0.55f, size * 0.47f),
                        new PointF(size * 0.63f, size * 0.56f),
                        new PointF(size * 0.53f, size * 0.59f),
                        new PointF(size * 0.47f, size * 0.54f)
                    };
                    using (SolidBrush snowBrush = new SolidBrush(Color.FromArgb(255, 255, 240, 252)))
                    {
                        g.FillPolygon(snowBrush, snow);
                    }

                    // Drifting sakura petals
                    using (SolidBrush petal = new SolidBrush(Color.FromArgb(255, 255, 195, 230)))
                    {
                        g.FillEllipse(petal, size * 0.16f, size * 0.24f, size * 0.09f, size * 0.05f);
                        g.FillEllipse(petal, size * 0.74f, size * 0.30f, size * 0.09f, size * 0.05f);
                        g.FillEllipse(petal, size * 0.20f, size * 0.70f, size * 0.07f, size * 0.04f);
                    }

                    g.ResetClip();

                    // Thick crisp 2D sakura neon border
                    using (Pen borderPen = new Pen(Color.FromArgb(255, 255, 120, 190), Math.Max(1.5f, size * 0.05f)))
                    {
                        g.DrawPath(borderPen, bgPath);
                    }
                }
            }
            return bmp;
        }

        public static GraphicsPath CreateRoundedRect(RectangleF bounds, float radius)
        {
            GraphicsPath path = new GraphicsPath();
            float d = radius * 2f;
            if (d > bounds.Width) d = bounds.Width;
            if (d > bounds.Height) d = bounds.Height;

            path.AddArc(bounds.X, bounds.Y, d, d, 180, 90);
            path.AddArc(bounds.Right - d, bounds.Y, d, d, 270, 90);
            path.AddArc(bounds.Right - d, bounds.Bottom - d, d, d, 0, 90);
            path.AddArc(bounds.X, bounds.Bottom - d, d, d, 90, 90);
            path.CloseFigure();
            return path;
        }
    }
}
