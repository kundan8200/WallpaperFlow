package com.wallpaperflow.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

// YUME Live 2D Anime Atmosphere Engine with 5 switchable modes & dynamic Mood tinting:
// Anime Mode (aurora orbs + stars), Sakura Mode (falling cherry blossom petals),
// Rainy Mode (Tokyo neon rain streaks), Midnight Mode (cyberpunk horizon grid), Focus Mode (calm minimal glow).
public class YumeAtmosphereView extends View {
    private final Paint bgPaint = new Paint();
    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path petalPath = new Path();

    private int mode = YumeData.MODE_ANIME;
    private int tintPrimary = 0xFFA855F7;
    private int tintSecondary = 0xFFEC4899;
    private boolean hasMoodTint = false;
    private boolean attached = false;
    private float phase = 0f;
    private long lastFrameMs = 0L;
    private int cachedW = 0, cachedH = 0, cachedMode = -1, cachedC1 = 0, cachedC2 = 0;

    private final float[][] stars = new float[][]{
            {0.09f, 0.06f, 2.0f}, {0.84f, 0.10f, 1.9f}, {0.42f, 0.05f, 2.4f},
            {0.91f, 0.28f, 1.5f}, {0.06f, 0.36f, 1.8f}, {0.72f, 0.19f, 1.6f},
            {0.24f, 0.15f, 1.4f}, {0.62f, 0.09f, 2.1f}, {0.16f, 0.62f, 1.6f},
            {0.82f, 0.56f, 2.2f}, {0.48f, 0.44f, 1.4f}, {0.31f, 0.78f, 1.9f},
            {0.88f, 0.84f, 2.3f}, {0.56f, 0.72f, 1.5f}
    };

    // Sakura petals: x, y, size, speedY, driftX, angle
    private final float[][] petals = new float[18][6];
    // Rain streaks: x, y, length, speedY
    private final float[][] rain = new float[34][4];

    public YumeAtmosphereView(Context context) { super(context); initParticles(); }
    public YumeAtmosphereView(Context context, AttributeSet attrs) { super(context, attrs); initParticles(); }
    public YumeAtmosphereView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); initParticles(); }

    private void initParticles() {
        java.util.Random r = new java.util.Random(42L);
        for (int i = 0; i < petals.length; i++) {
            petals[i][0] = r.nextFloat();
            petals[i][1] = r.nextFloat();
            petals[i][2] = 6f + r.nextFloat() * 7f;
            petals[i][3] = 0.05f + r.nextFloat() * 0.07f;
            petals[i][4] = 0.02f + r.nextFloat() * 0.04f;
            petals[i][5] = r.nextFloat() * 360f;
        }
        for (int i = 0; i < rain.length; i++) {
            rain[i][0] = r.nextFloat();
            rain[i][1] = r.nextFloat();
            rain[i][2] = 28f + r.nextFloat() * 44f;
            rain[i][3] = 0.55f + r.nextFloat() * 0.65f;
        }
    }

    public void setMode(int newMode) {
        this.mode = newMode;
        this.hasMoodTint = false;
        this.cachedMode = -1;
        invalidate();
    }

    public int getMode() { return mode; }

    public void setMoodColors(int primary, int secondary, int suggestedMode) {
        this.tintPrimary = primary;
        this.tintSecondary = secondary;
        this.hasMoodTint = true;
        if (suggestedMode >= 0) this.mode = suggestedMode;
        this.cachedMode = -1;
        invalidate();
    }

    public void clearMoodTint(int baseMode) {
        this.hasMoodTint = false;
        this.mode = baseMode;
        this.cachedMode = -1;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        lastFrameMs = 0L;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && attached) {
            lastFrameMs = 0L;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long now = SystemClock.uptimeMillis();
        float dt = 0.033f;
        if (lastFrameMs > 0) {
            dt = Math.min(0.08f, (now - lastFrameMs) / 1000f);
            phase += dt * (mode == YumeData.MODE_FOCUS ? 0.22f : 0.52f);
        }
        lastFrameMs = now;

        int c1 = hasMoodTint ? tintPrimary : (mode == YumeData.MODE_SAKURA ? 0xFFEC4899 : mode == YumeData.MODE_RAINY ? 0xFF38BDF8 : mode == YumeData.MODE_MIDNIGHT ? 0xFF8B5CF6 : 0xFFA855F7);
        int c2 = hasMoodTint ? tintSecondary : (mode == YumeData.MODE_SAKURA ? 0xFFA855F7 : mode == YumeData.MODE_RAINY ? 0xFF6366F1 : mode == YumeData.MODE_MIDNIGHT ? 0xFFEC4899 : 0xFFEC4899);

        if (w != cachedW || h != cachedH || mode != cachedMode || c1 != cachedC1 || c2 != cachedC2) {
            cachedW = w; cachedH = h; cachedMode = mode; cachedC1 = c1; cachedC2 = c2;
            int top = mode == YumeData.MODE_SAKURA ? 0xFF190C24 : mode == YumeData.MODE_RAINY ? 0xFF070B18 : mode == YumeData.MODE_FOCUS ? 0xFF090812 : 0xFF090812;
            int mid = mode == YumeData.MODE_SAKURA ? 0xFF231032 : mode == YumeData.MODE_RAINY ? 0xFF0F1330 : mode == YumeData.MODE_MIDNIGHT ? 0xFF170B33 : mode == YumeData.MODE_FOCUS ? 0xFF0E0B1A : 0xFF140D2A;
            int bot = 0xFF090812;
            bgPaint.setShader(new LinearGradient(0, 0, w, h, new int[]{top, mid, bot}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0, 0, w, h, bgPaint);

        float dens = getResources().getDisplayMetrics().density;

        // Ambient glowing orbs (present in all modes, calmer in Focus mode)
        float alphaScale = (mode == YumeData.MODE_FOCUS) ? 0.32f : 1.0f;
        drawOrb(canvas,
                w * (0.20f + 0.14f * (float) Math.sin(phase)),
                h * (0.16f + 0.08f * (float) Math.cos(phase * 0.7f)),
                w * 0.72f,
                withAlpha(c1, (int) (0x58 * alphaScale)));
        drawOrb(canvas,
                w * (0.82f + 0.12f * (float) Math.cos(phase * 0.85f)),
                h * (0.46f + 0.10f * (float) Math.sin(phase * 0.6f)),
                w * 0.66f,
                withAlpha(c2, (int) (0x48 * alphaScale)));
        if (mode != YumeData.MODE_FOCUS) {
            drawOrb(canvas,
                    w * (0.40f + 0.16f * (float) Math.sin(phase * 0.5f + 1.8f)),
                    h * (0.86f + 0.06f * (float) Math.cos(phase * 0.8f)),
                    w * 0.68f,
                    withAlpha(0xFF4BE8FF, mode == YumeData.MODE_MIDNIGHT || mode == YumeData.MODE_RAINY ? 0x3C : 0x26));
        }

        // Mode-specific 2D anime atmosphere layer
        if (mode == YumeData.MODE_ANIME || mode == YumeData.MODE_MIDNIGHT) {
            // Twinkling stars
            for (int i = 0; i < stars.length; i++) {
                float a = 0.20f + 0.65f * (0.5f + 0.5f * (float) Math.sin(phase * 2.8f + i * 1.35f));
                starPaint.setColor(withAlpha(0xFFFCE7F3, (int) (a * 255)));
                canvas.drawCircle(stars[i][0] * w, stars[i][1] * h, stars[i][2] * dens, starPaint);
            }
        }

        if (mode == YumeData.MODE_MIDNIGHT) {
            // Subtle cyberpunk Tokyo perspective grid at bottom horizon
            gridPaint.setStrokeWidth(1.0f * dens);
            gridPaint.setColor(withAlpha(c1, 0x30));
            float horizonY = h * 0.66f;
            canvas.drawLine(0, horizonY, w, horizonY, gridPaint);
            for (int i = -4; i <= 4; i++) {
                float bx = w * 0.5f + i * w * 0.22f;
                canvas.drawLine(w * 0.5f + i * w * 0.05f, horizonY, bx, h, gridPaint);
            }
            float scroll = (phase * 0.22f) % 1f;
            for (int r = 0; r < 6; r++) {
                float t = ((r / 6f) + scroll) % 1f;
                float y = horizonY + (t * t) * (h - horizonY);
                gridPaint.setColor(withAlpha(c2, (int) (0x18 + 0x28 * t)));
                canvas.drawLine(0, y, w, y, gridPaint);
            }
        }

        if (mode == YumeData.MODE_SAKURA) {
            // Animated falling cherry blossom petals
            for (int i = 0; i < petals.length; i++) {
                petals[i][1] += petals[i][3] * dt;
                petals[i][0] += (petals[i][4] + 0.025f * (float) Math.sin(phase * 1.4f + i)) * dt;
                petals[i][5] += 36f * dt;
                if (petals[i][1] > 1.06f) { petals[i][1] = -0.05f; petals[i][0] = ((i * 0.17f) + phase * 0.03f) % 1f; }
                if (petals[i][0] > 1.08f) petals[i][0] = -0.06f;

                float px = petals[i][0] * w;
                float py = petals[i][1] * h;
                float s = petals[i][2] * dens * 0.72f;
                canvas.save();
                canvas.translate(px, py);
                canvas.rotate(petals[i][5]);
                petalPath.reset();
                petalPath.moveTo(0, -s);
                petalPath.quadTo(s * 1.1f, -s * 0.2f, 0, s);
                petalPath.quadTo(-s * 1.1f, -s * 0.2f, 0, -s);
                fxPaint.setStyle(Paint.Style.FILL);
                fxPaint.setColor((i % 2 == 0) ? 0xAAFFB7DC : 0x88FF7EC4);
                canvas.drawPath(petalPath, fxPaint);
                canvas.restore();
            }
        }

        if (mode == YumeData.MODE_RAINY) {
            // Slanted Tokyo neon rain streaks
            fxPaint.setStyle(Paint.Style.STROKE);
            fxPaint.setStrokeCap(Paint.Cap.ROUND);
            fxPaint.setStrokeWidth(1.3f * dens);
            for (int i = 0; i < rain.length; i++) {
                rain[i][1] += rain[i][3] * dt;
                rain[i][0] -= rain[i][3] * 0.16f * dt;
                if (rain[i][1] > 1.05f) {
                    rain[i][1] = -0.08f;
                    rain[i][0] = (i * 0.073f + phase * 0.07f) % 1.15f;
                }
                float x = rain[i][0] * w;
                float y = rain[i][1] * h;
                float len = rain[i][2] * dens * 0.75f;
                fxPaint.setColor((i % 3 == 0) ? 0x554BE8FF : 0x44C4B5FD);
                canvas.drawLine(x, y, x - len * 0.22f, y + len, fxPaint);
            }
            fxPaint.setStyle(Paint.Style.FILL);
        }

        if (attached && getWindowVisibility() == VISIBLE) {
            postInvalidateDelayed(mode == YumeData.MODE_FOCUS ? 60L : 33L);
        }
    }

    private void drawOrb(Canvas canvas, float x, float y, float radius, int color) {
        orbPaint.setShader(new RadialGradient(x, y, radius, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, radius, orbPaint);
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}
