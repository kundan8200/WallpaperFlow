package com.wallpaperflow.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

// Animated dancing neon equalizer visualizer (5 bars in Mini Player, 24 bars in Full-Screen Player).
public class MiniVisualizerView extends View {
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint peakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean playing = false;
    private float phase = 0f;
    private int barCount = 5;
    private int cachedH = 0;

    public MiniVisualizerView(Context context) { super(context); }
    public MiniVisualizerView(Context context, AttributeSet attrs) { super(context, attrs); }
    public MiniVisualizerView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); }

    public void setBarCount(int count) {
        this.barCount = Math.max(3, Math.min(36, count));
        invalidate();
    }

    public void setPlaying(boolean isPlaying) {
        if (this.playing != isPlaying) {
            this.playing = isPlaying;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float gap = barCount > 10 ? (w * 0.015f) : (w * 0.09f);
        float barW = Math.max(2f, (w - gap * (barCount - 1)) / barCount);

        if (h != cachedH) {
            cachedH = h;
            barPaint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{0xFF4BE8FF, 0xFFEC4899, 0xFFA855F7},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            peakPaint.setColor(0xDDFFFFFF);
        }

        for (int i = 0; i < barCount; i++) {
            float ratio;
            if (playing) {
                float wave = (float) (0.5 + 0.5 * Math.sin(phase * 1.45 + i * (barCount > 10 ? 0.58 : 1.15)));
                float wave2 = (float) (0.5 + 0.5 * Math.cos(phase * 0.92 + i * 0.72));
                float centerBoost = barCount > 10 ? (0.75f + 0.25f * (float) Math.sin((i / (float) barCount) * Math.PI)) : 1f;
                ratio = (0.16f + 0.80f * (wave * 0.62f + wave2 * 0.38f)) * centerBoost;
            } else {
                ratio = barCount > 10 ? (0.12f + 0.08f * (float) Math.sin(i * 0.7f)) : 0.22f;
            }
            float bh = Math.max(barW, h * ratio);
            float left = i * (barW + gap);
            float top = h - bh;
            rect.set(left, top, left + barW, h);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, barPaint);
            if (playing && barCount > 10 && bh > barW * 2.5f) {
                canvas.drawCircle(left + barW / 2f, Math.max(barW / 2f, top - barW * 0.9f), barW * 0.42f, peakPaint);
            }
        }

        if (playing && getWindowVisibility() == VISIBLE) {
            phase += 0.28f;
            postInvalidateDelayed(45L);
        }
    }
}
