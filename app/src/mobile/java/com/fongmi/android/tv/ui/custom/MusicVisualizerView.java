package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.SweepGradient;
import android.media.audiofx.Visualizer;
import android.util.AttributeSet;
import android.view.View;

/**
 * 音乐环形动态频谱：唱片外圈一圈蓝色跳动光柱。
 * 播放时持续动画：优先用系统 Visualizer 的真实波形；
 * 若音频捕获不可用（无 RECORD_AUDIO 权限 / session 不开放 / 构造失败），
 * 自动退化为多正弦波模拟，保证一定有可见的波纹律动。
 */
public class MusicVisualizerView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Visualizer visualizer;
    private byte[] waveform;
    private final float[] levels = new float[72];
    private int accent = 0xFF4E9FFF;
    private SweepGradient gradient;
    /** 是否正在播放（驱动动画） */
    private boolean running = false;
    /** 真实音频采集是否可用 */
    private boolean audioOk = false;
    private long phase;
    private static final float RADIUS_DP = 116f;
    private static final float BAR_MAX_DP = 26f;

    public MusicVisualizerView(Context c) { super(c); init(); }
    public MusicVisualizerView(Context c, AttributeSet a) { super(c, a); init(); }

    private void init() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    /** 由封面主色驱动渐变环颜色 */
    public void setAccentColor(int color) {
        accent = color;
        buildGradient();
        postInvalidate();
    }

    private void buildGradient() {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        if (cx <= 0 || cy <= 0) return;
        int light = lighten(accent, 0.3f);
        int dark = darken(accent, 0.35f);
        int[] colors = {accent, light, accent, dark, accent};
        float[] pos = {0f, 0.25f, 0.5f, 0.75f, 1f};
        gradient = new SweepGradient(cx, cy, colors, pos);
        paint.setShader(gradient);
        fillPaint.setShader(gradient);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        buildGradient();
    }

    private static int lighten(int c, float a) {
        return Color.rgb(Math.min(255, (int)(Color.red(c) + 255*a)),
                Math.min(255, (int)(Color.green(c) + 255*a)), Math.min(255, (int)(Color.blue(c) + 255*a)));
    }
    private static int darken(int c, float a) {
        return Color.rgb((int)(Color.red(c) * (1-a)), (int)(Color.green(c) * (1-a)), (int)(Color.blue(c) * (1-a)));
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    /** 采样率：随设置档位提升（0 慢 ~ 3 极快） */
    private int captureRate() {
        int speed = com.fongmi.android.tv.setting.PlayerSetting.getVisualizerSpeed();
        float factor = speed >= 3 ? 1.0f : speed == 2 ? 0.75f : speed == 1 ? 0.5f : 0.3f;
        return Math.max(1, (int) (Visualizer.getMaxCaptureRate() * factor));
    }

    /** 平滑系数：档位越高，新数据占比越大，跳动越灵敏 */
    private float smoothOld() {
        int speed = com.fongmi.android.tv.setting.PlayerSetting.getVisualizerSpeed();
        return speed >= 3 ? 0.15f : speed == 2 ? 0.3f : speed == 1 ? 0.45f : 0.6f;
    }

    /** 重绘间隔：档位越高刷新越快 */
    private long frameDelayMs() {
        int speed = com.fongmi.android.tv.setting.PlayerSetting.getVisualizerSpeed();
        return speed >= 3 ? 16 : speed == 2 ? 24 : speed == 1 ? 33 : 50;
    }

    /** 播放开始：绑定 audio session 采集；无论采集是否成功都开启动画 */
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
        } catch (Throwable ignored) {
            audioOk = false;
        }
        running = true;
        postInvalidate();
    }

    public void stop() {
        running = false;
        audioOk = false;
        if (visualizer != null) {
            try { visualizer.setEnabled(false); visualizer.release(); } catch (Throwable ignored) {}
            visualizer = null;
        }
        waveform = null;
        postInvalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        // 自适应：把最大外径（基础半径+柱长）限制在画布内，避免柱子被裁掉
        float maxOuter = Math.min(cx, cy) - dp(2f);
        float wantRadius = dp(RADIUS_DP);
        float maxBar = dp(BAR_MAX_DP);
        float radius = Math.min(wantRadius, maxOuter - maxBar - dp(4f));
        if (radius < dp(60f)) radius = Math.max(dp(40f), maxOuter - maxBar - dp(2f));
        float barScale = Math.max(0.35f, Math.min(1f, (maxOuter - radius - dp(4f)) / Math.max(1f, maxBar)));
        int n = levels.length;
        if (running) phase += 1;

        // 1) 计算每一段波形半径（平滑）
        float[] outer = new float[n];
        float keep = smoothOld();
        for (int i = 0; i < n; i++) {
            float target;
            if (audioOk && waveform != null && waveform.length > 8) {
                int start = (int) ((float) i / n * waveform.length);
                int span = Math.max(1, waveform.length / n);
                int peak = 0;
                for (int k = 0; k < span; k++) {
                    int idx = (start + k) % waveform.length;
                    peak = Math.max(peak, Math.abs(waveform[idx] - 128));
                }
                target = Math.min(1f, peak / 70f);
            } else {
                double a = phase * 0.055;
                double t = (double) i / n * Math.PI * 2;
                double v = Math.sin(t * 5 + a) * 0.5 + Math.sin(t * 3 - a * 0.7) * 0.3 + Math.sin(t * 9 + a * 1.3) * 0.2;
                double breathe = 0.75 + 0.25 * Math.sin(a * 0.5);
                target = (float) Math.max(0.05, (v * 0.5 + 0.5) * breathe);
            }
            levels[i] = levels[i] * keep + target * (1f - keep);
            outer[i] = radius + dp(3f) + levels[i] * dp(BAR_MAX_DP) * barScale;
        }

        // 2) 画连续闭合波形环（外轮廓 + 内圆 retro 反向形成环带）
        Path band = new Path();
        float innerR = radius - dp(2f);
        for (int i = 0; i <= n; i++) {
            int idx = i % n;
            float ang = (float) (Math.PI * 2 * i / n - Math.PI / 2);
            float x = cx + (float) Math.cos(ang) * outer[idx];
            float y = cy + (float) Math.sin(ang) * outer[idx];
            if (i == 0) band.moveTo(x, y); else band.lineTo(x, y);
        }
        band.close();
        // 内圈用偶数奇数规则挖空
        band.addCircle(cx, cy, innerR, android.graphics.Path.Direction.CCW);
        band.setFillType(Path.FillType.EVEN_ODD);
        // 环带：沿半径方向渐变（内暗外亮），叠一层让渐变更明显
        android.graphics.LinearGradient lg = new android.graphics.LinearGradient(
                cx, cy - radius, cx, cy - radius - dp(BAR_MAX_DP) * barScale,
                new int[]{darken(accent, 0.55f), accent, lighten(accent, 0.35f)},
                new float[]{0f, 0.55f, 1f}, android.graphics.Shader.TileMode.CLAMP);
        android.graphics.Paint gradFill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        gradFill.setStyle(android.graphics.Paint.Style.FILL);
        gradFill.setShader(lg);
        gradFill.setAlpha(190);
        canvas.drawPath(band, gradFill);

        // 3) 描边：连续的波形曲线（渐变色）
        Path outline = new Path();
        for (int i = 0; i <= n; i++) {
            int idx = i % n;
            float ang = (float) (Math.PI * 2 * i / n - Math.PI / 2);
            float x = cx + (float) Math.cos(ang) * outer[idx];
            float y = cy + (float) Math.sin(ang) * outer[idx];
            if (i == 0) outline.moveTo(x, y); else outline.lineTo(x, y);
        }
        // 外层光晕（半透明粗描边）
        paint.setAlpha(60);
        paint.setStrokeWidth(dp(6f));
        canvas.drawPath(outline, paint);
        // 主描边（细亮线，渐变着色）
        paint.setAlpha(255);
        paint.setStrokeWidth(Math.max(1.5f, dp(2.2f)));
        canvas.drawPath(outline, paint);

        if (running) postInvalidateDelayed(frameDelayMs());
    }

    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); stop(); }
}