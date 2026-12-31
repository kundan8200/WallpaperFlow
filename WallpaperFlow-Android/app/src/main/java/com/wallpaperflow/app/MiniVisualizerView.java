package com.wallpaperflow.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

// Animated dancing equalizer bars inside the Now Playing glass card.
public class MiniVisualizerView extends View {
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean playing = false;
    private float phase = 0f;

    public MiniVisualizerView(Context context) { super(context); }
    public MiniVisualizerView(Context context, AttributeSet attrs) { super(context, attrs); }
    public MiniVisualizerView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); }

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

        int bars = 5;
        float gap = w * 0.08f;
        float barW = (w - gap * (bars - 1)) / bars;

        barPaint.setShader(new LinearGradient(0, 0, 0, h, 0xFF4BE8FF, 0xFFFF5DB1, Shader.TileMode.CLAMP));

        for (int i = 0; i < bars; i++) {
            float ratio;
            if (playing) {
                float wave = (float) (0.5 + 0.5 * Math.sin(phase * 1.4 + i * 1.15));
                float wave2 = (float) (0.5 + 0.5 * Math.cos(phase * 0.9 + i * 0.7));
                ratio = 0.22f + 0.78f * (wave * 0.65f + wave2 * 0.35f);
            } else {
                ratio = 0.22f;
            }
            float bh = Math.max(barW, h * ratio);
            float left = i * (barW + gap);
            rect.set(left, h - bh, left + barW, h);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, barPaint);
        }

        if (playing) {
            phase += 0.28f;
            postInvalidateDelayed(45L);
        }
    }
}
