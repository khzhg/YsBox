package com.fongmi.android.tv.ui.custom;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.style.ReplacementSpan;

/** 歌词逐字发光 Span：给文字绘制一层柔和外发光。 */
public class GlowSpan extends ReplacementSpan {

    private final int color;

    public GlowSpan(int color) { this.color = color; }

    @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        return (int) paint.measureText(text, start, end);
    }

    @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
                               int top, int y, int bottom, Paint paint) {
        paint.setShadowLayer(8f, 0f, 0f, color);
        canvas.drawText(text, start, end, x, y, paint);
        paint.setShadowLayer(0f, 0f, 0f, 0);
    }
}