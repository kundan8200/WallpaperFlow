package com.wallpaperflow.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

// Animated drifting aurora background that gives frosted glass cards rich depth and glow.
public class AuroraGlassView extends View {
    private final Paint bgPaint = new Paint();
    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean attached = false;
    private float phase = 0f;
    private long lastFrameMs = 0L;

    private final float[][] stars = new float[][]{
            {0.12f, 0.08f, 2.2f}, {0.82f, 0.12f, 1.8f}, {0.45f, 0.05f, 2.5f},
            {0.92f, 0.34f, 1.6f}, {0.07f, 0.42f, 2.0f}, {0.72f, 0.62f, 2.2f},
            {0.22f, 0.78f, 1.9f}, {0.88f, 0.85f, 2.4f}, {0.56f, 0.28f, 1.5f}
    };

    public AuroraGlassView(Context context) { super(context); }
    public AuroraGlassView(Context context, AttributeSet attrs) { super(context, attrs); }
    public AuroraGlassView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); }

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

        long now = android.os.SystemClock.uptimeMillis();
        if (lastFrameMs > 0) {
            float dt = Math.min(0.08f, (now - lastFrameMs) / 1000f);
            phase += dt * 0.48f;
        }
        lastFrameMs = now;

        // Deep twilight glass base gradient
        bgPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF0A081A, 0xFF150E36, 0xFF0B142C},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, bgPaint);

        // Drifting Sakura Pink Orb
        float x1 = w * (0.22f + 0.14f * (float) Math.sin(phase));
        float y1 = h * (0.18f + 0.09f * (float) Math.cos(phase * 0.7f));
        float r1 = w * 0.68f;
        orbPaint.setShader(new RadialGradient(x1, y1, r1, 0x6BFF4FA3, 0x00FF4FA3, Shader.TileMode.CLAMP));
        canvas.drawCircle(x1, y1, r1, orbPaint);

        // Drifting Electric Cyan Orb
        float x2 = w * (0.80f + 0.13f * (float) Math.cos(phase * 0.85f));
        float y2 = h * (0.48f + 0.12f * (float) Math.sin(phase * 0.6f));
        float r2 = w * 0.62f;
        orbPaint.setShader(new RadialGradient(x2, y2, r2, 0x5538E8FF, 0x0038E8FF, Shader.TileMode.CLAMP));
        canvas.drawCircle(x2, y2, r2, orbPaint);

        // Drifting Violet / Mint Orb
        float x3 = w * (0.38f + 0.18f * (float) Math.sin(phase * 0.5f + 1.8f));
        float y3 = h * (0.84f + 0.08f * (float) Math.cos(phase * 0.8f));
        float r3 = w * 0.66f;
        orbPaint.setShader(new RadialGradient(x3, y3, r3, 0x5A7C4DFF, 0x007C4DFF, Shader.TileMode.CLAMP));
        canvas.drawCircle(x3, y3, r3, orbPaint);

        // Twinkling anime stars
        for (int i = 0; i < stars.length; i++) {
            float alpha = 0.25f + 0.55f * (0.5f + 0.5f * (float) Math.sin(phase * 3.0f + i * 1.4f));
            starPaint.setColor(((int) (alpha * 255) << 24) | 0xFFF4FE);
            canvas.drawCircle(stars[i][0] * w, stars[i][1] * h, stars[i][2] * getResources().getDisplayMetrics().density, starPaint);
        }

        // Smooth 30fps gentle animation (very battery-friendly!)
        if (attached && getWindowVisibility() == VISIBLE) {
            postInvalidateDelayed(33L);
        }
    }
}
