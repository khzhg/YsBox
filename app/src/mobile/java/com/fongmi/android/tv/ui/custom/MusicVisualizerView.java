package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.audiofx.Visualizer;
import android.util.AttributeSet;
import android.view.View;

/**
 * 音频可视化：卡拉OK式波形条。
 * 一排竖条随音乐律动；从左到右按播放进度区分「已播放」(实心主题色) 与
 * 「未播放」(半透明)，交界处有一个高亮推进点，效果与卡拉OK逐字高亮一致。
 * 优先用系统 Visualizer 真实波形；不可用时退化为多正弦模拟。
 */
public class MusicVisualizerView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Visualizer visualizer;
    private byte[] waveform;
    private final float[] levels = new float[56];
    private int accent = 0xFF4E9FFF;
    private boolean running = false;
    private boolean audioOk = false;
    private long phase;
    /** 播放进度 0..1（卡拉OK推进位置） */
    private float progress = 0f;

    public MusicVisualizerView(Context c) { super(c); init(); }
    public MusicVisualizerView(Context c, AttributeSet a) { super(c, a); init(); }

    private void init() {
        paint.setStyle(Paint.Style.FILL);
    }

    public void setAccentColor(int color) { accent = color; postInvalidate(); }

    /** 由播放器进度驱动：0..1 */
    public void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        postInvalidate();
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private int captureRate() {
        int speed = com.fongmi.android.tv.setting.PlayerSetting.getVisualizerSpeed();
        float f = speed >= 3 ? 1.0f : speed == 2 ? 0.75f : speed == 1 ? 0.5f : 0.3f;
        return Math.max(1, (int) (Visualizer.getMaxCaptureRate() * f));
    }
    private float smoothOld() {
        int speed = com.fongmi.android.tv.setting.PlayerSetting.getVisualizerSpeed();
        return speed >= 3 ? 0.15f : speed == 2 ? 0.3f : speed == 1 ? 0.45f : 0.6f;
    }
    private long frameDelayMs() {
        int speed = com.fongmi.android.tv.setting.PlayerSetting.getVisualizerSpeed();
        return speed >= 3 ? 16 : speed == 2 ? 24 : speed == 1 ? 33 : 50;
    }

    public void start(int audioSessionId) {
        stop();
        audioOk = false;
        try {
            visualizer = new Visualizer(audioSessionId);
            visualizer.setCaptureSize(Visualizer.getCaptureSizeRange()[0]);
            visualizer.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override public void onWaveFormDataCapture(Visualizer v, byte[] wf, int sr) { waveform = wf; }
                @Override public void onFftDataCapture(Visualizer v, byte[] fft, int sr) { }
            }, captureRate(), true, false);
            visualizer.setEnabled(true);
            audioOk = true;
        } catch (Throwable ignored) { audioOk = false; }
        running = true;
        postInvalidate();
    }

    public void stop() {
        running = false;
        audioOk = false;
        if (visualizer != null) {
            try { visualizer.setEnabled(false); visualizer.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            visualizer = null;
        }
        waveform = null;
        for (int i = 0; i < levels.length; i++) levels[i] = 0f;
        postInvalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        int n = levels.length;
        float gap = dp(3f);
        float barW = Math.max(dp(2f), (w - gap * (n - 1)) / n);
        float maxH = h * 0.92f;
        float mid = h / 2f;
        float keep = running ? smoothOld() : 0f;
        if (running) phase += 1;

        int played = accent;                       // 已播放：主题色实心
        int unplayed = withAlpha(accent, 0.28f);   // 未播放：半透明
        int head = lighten(accent, 0.45f);         // 推进点：亮色

        int progressBar = Math.round(progress * n);
        for (int i = 0; i < n; i++) {
            float target = 0f;
            if (running) {
                if (audioOk && waveform != null && waveform.length > 8) {
                    int start = (int) ((float) i / n * waveform.length);
                    int span = Math.max(1, waveform.length / n);
                    int peak = 0;
                    for (int k = 0; k < span; k++) peak = Math.max(peak, Math.abs(waveform[(start + k) % waveform.length] - 128));
                    target = Math.min(1f, peak / 64f);
                } else {
                    double t = (double) i / n * Math.PI * 2;
                    double a = phase * 0.06;
                    double v = Math.sin(t * 4 + a) * 0.5 + Math.sin(t * 7 - a * 0.8) * 0.3 + Math.sin(t * 11 + a * 1.2) * 0.2;
                    target = (float) Math.max(0.08, (v * 0.5 + 0.5) * (0.7 + 0.3 * Math.sin(a * 0.4)));
                }
            }
            levels[i] = levels[i] * keep + target * (1f - keep);
            float bh = Math.max(dp(2f), levels[i] * maxH);
            float cx = i * (barW + gap) + barW / 2f;
            int color = i <= progressBar ? played : unplayed;
            if (i == progressBar) color = head;
            paint.setColor(color);
            canvas.drawRoundRect(cx - barW / 2f, mid - bh / 2f, cx + barW / 2f, mid + bh / 2f,
                    barW / 2f, barW / 2f, paint);
        }
        if (running) postInvalidateDelayed(frameDelayMs());
    }

    private static int withAlpha(int c, float mul) {
        return Color.argb(Math.round(Color.alpha(c) * mul), Color.red(c), Color.green(c), Color.blue(c));
    }
    private static int lighten(int c, float a) {
        return Color.rgb(Math.min(255, (int)(Color.red(c) + 255*a)),
                Math.min(255, (int)(Color.green(c) + 255*a)), Math.min(255, (int)(Color.blue(c) + 255*a)));
    }

    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); stop(); }
}