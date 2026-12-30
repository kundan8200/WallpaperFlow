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
                        Color.FromArgb(20, 32, 64),
                        Color.FromArgb(56, 128, 224),
                        LinearGradientMode.ForwardDiagonal))
                    {
                        g.FillPath(bgBrush, bgPath);
                    }

                    g.SetClip(bgPath);

                    // Glowing sun/moon circle
                    float sunSize = size * 0.26f;
                    RectangleF sunRect = new RectangleF(size * 0.58f, size * 0.18f, sunSize, sunSize);
                    using (LinearGradientBrush sunBrush = new LinearGradientBrush(
                        sunRect,
                        Color.FromArgb(255, 224, 130),
                        Color.FromArgb(255, 148, 86),
                        LinearGradientMode.Vertical))
                    {
                        g.FillEllipse(sunBrush, sunRect);
                    }

                    // Far mountain
                    PointF[] farMountain = new PointF[]
                    {
                        new PointF(0, size * 0.78f),
                        new PointF(size * 0.34f, size * 0.42f),
                        new PointF(size * 0.68f, size * 0.78f),
                        new PointF(size * 0.68f, size),
                        new PointF(0, size)
                    };
                    using (SolidBrush farBrush = new SolidBrush(Color.FromArgb(220, 15, 23, 42)))
                    {
                        g.FillPolygon(farBrush, farMountain);
                    }

                    // Near mountain
                    PointF[] nearMountain = new PointF[]
                    {
                        new PointF(size * 0.32f, size),
                        new PointF(size * 0.68f, size * 0.50f),
                        new PointF(size * 1.05f, size * 0.90f),
                        new PointF(size * 1.05f, size)
                    };
                    using (SolidBrush nearBrush = new SolidBrush(Color.FromArgb(245, 30, 58, 98)))
                    {
                        g.FillPolygon(nearBrush, nearMountain);
                    }

                    // Subtle accent rim glow at bottom
                    using (LinearGradientBrush rim = new LinearGradientBrush(
                        new RectangleF(0, size * 0.75f, size, size * 0.25f),
                        Color.FromArgb(0, 99, 179, 237),
                        Color.FromArgb(140, 56, 189, 248),
                        LinearGradientMode.Vertical))
                    {
                        g.FillRectangle(rim, new RectangleF(0, size * 0.75f, size, size * 0.25f));
                    }

                    g.ResetClip();

                    using (Pen borderPen = new Pen(Color.FromArgb(130, 180, 220, 255), Math.Max(1f, size * 0.03f)))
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
