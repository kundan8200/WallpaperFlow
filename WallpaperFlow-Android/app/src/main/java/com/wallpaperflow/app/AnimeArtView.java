package com.wallpaperflow.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

// Original procedural 2D anime-inspired artwork card renderer (no copyrighted characters).
// Renders twilight skies, moon/sun glow, Mt. Fuji / Tokyo skyline / cloud silhouettes, stars & petals.
public class AnimeArtView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    private int colorStart = 0xFFA855F7;
    private int colorEnd = 0xFFEC4899;
    private int seed = 101;
    private float cornerRadiusDp = 14f;
    private String labelEmoji = "";

    public AnimeArtView(Context context) { super(context); }
    public AnimeArtView(Context context, AttributeSet attrs) { super(context, attrs); }
    public AnimeArtView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); }

    public void configure(int c1, int c2, int seed, float cornerDp, String emoji) {
        this.colorStart = c1;
        this.colorEnd = c2;
        this.seed = Math.abs(seed);
        this.cornerRadiusDp = cornerDp;
        this.labelEmoji = emoji != null ? emoji : "";
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float r = cornerRadiusDp * d;

        path.reset();
        rect.set(0, 0, w, h);
        path.addRoundRect(rect, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);

        // Sky gradient
        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{darken(colorStart, 0.55f), colorStart, colorEnd},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, paint);
        paint.setShader(null);

        // Glowing moon / anime sunset orb
        float mx = w * (0.28f + (seed % 5) * 0.11f);
        float my = h * (0.24f + (seed % 3) * 0.08f);
        float mr = Math.min(w, h) * 0.24f;
        paint.setShader(new RadialGradient(mx, my, mr * 2.1f, 0x99FFF7ED, 0x00FFF7ED, Shader.TileMode.CLAMP));
        canvas.drawCircle(mx, my, mr * 2.1f, paint);
        paint.setShader(null);
        paint.setColor((seed % 2 == 0) ? 0xEEFFF7ED : 0xEEFFE4F2);
        canvas.drawCircle(mx, my, mr * 0.62f, paint);

        // Stylized silhouette horizon (varies by seed: Mt. Fuji / Tokyo skyline / layered hills)
        int style = seed % 3;
        paint.setColor(0xD80B0818);
        if (style == 0) {
            // Mt. Fuji inspired cone
            path.reset();
            path.moveTo(-4, h + 2);
            path.lineTo(w * 0.34f, h * 0.56f);
            path.lineTo(w * 0.50f, h * 0.44f);
            path.lineTo(w * 0.66f, h * 0.56f);
            path.lineTo(w + 4, h + 2);
            path.close();
            canvas.drawPath(path, paint);
            paint.setColor(0x88FCE7F3);
            path.reset();
            path.moveTo(w * 0.42f, h * 0.52f);
            path.lineTo(w * 0.50f, h * 0.44f);
            path.lineTo(w * 0.58f, h * 0.52f);
            path.lineTo(w * 0.53f, h * 0.54f);
            path.lineTo(w * 0.47f, h * 0.50f);
            path.close();
            canvas.drawPath(path, paint);
        } else if (style == 1) {
            // Tokyo neon skyline blocks
            float bw = w / 7f;
            float[] heights = new float[]{0.64f, 0.50f, 0.68f, 0.42f, 0.58f, 0.48f, 0.66f};
            for (int i = 0; i < heights.length; i++) {
                float top = h * heights[(i + seed) % heights.length];
                canvas.drawRect(i * bw, top, (i + 1) * bw - 1, h, paint);
                // Tiny neon window specks
                paint.setColor(0x88FFFFFF);
                canvas.drawCircle(i * bw + bw * 0.35f, top + 8 * d, 1.3f * d, paint);
                canvas.drawCircle(i * bw + bw * 0.65f, top + 15 * d, 1.3f * d, paint);
                paint.setColor(0xD80B0818);
            }
        } else {
            // Dreamy rolling night clouds & anime hills
            paint.setColor(0x44FFFFFF);
            canvas.drawCircle(w * 0.25f, h * 0.62f, w * 0.26f, paint);
            canvas.drawCircle(w * 0.72f, h * 0.66f, w * 0.30f, paint);
            paint.setColor(0xCC0D091D);
            canvas.drawCircle(w * 0.15f, h * 1.02f, w * 0.48f, paint);
            canvas.drawCircle(w * 0.85f, h * 1.06f, w * 0.52f, paint);
        }

        // Sparkles & sakura petals
        paint.setColor(0xCCFFFFFF);
        canvas.drawCircle(w * 0.16f, h * 0.18f, 1.8f * d, paint);
        canvas.drawCircle(w * 0.80f, h * 0.16f, 2.2f * d, paint);
        canvas.drawCircle(w * 0.68f, h * 0.38f, 1.4f * d, paint);
        paint.setColor(0x99FFB7DC);
        canvas.drawOval(new RectF(w * 0.12f, h * 0.40f, w * 0.18f, h * 0.44f), paint);
        canvas.drawOval(new RectF(w * 0.78f, h * 0.30f, w * 0.85f, h * 0.34f), paint);

        if (!labelEmoji.isEmpty()) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(Math.min(w, h) * 0.30f);
            paint.setColor(0xFFFFFFFF);
            canvas.drawText(labelEmoji, w * 0.5f, h * 0.62f, paint);
        }

        // Subtle glass border
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.0f * d);
        paint.setColor(0x55FFFFFF);
        canvas.drawRoundRect(new RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f), r, r, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.restore();
    }

    private static int darken(int color, float factor) {
        int r = (int) (((color >> 16) & 0xFF) * factor);
        int g = (int) (((color >> 8) & 0xFF) * factor);
        int b = (int) ((color & 0xFF) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
