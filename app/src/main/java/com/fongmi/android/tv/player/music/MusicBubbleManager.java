package com.fongmi.android.tv.player.music;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.media3.exoplayer.ExoPlayer;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.ui.activity.MusicPlayerActivity;

/**
 * 音乐悬浮球（新版）：
 * 折叠态 = 圆形专辑封面（52dp）+ 蓝色进度弧 + 外发光环；
 * 展开态 = 胶囊卡（封面 + 歌名/歌手 + 进度线 + 上一首/暂停/下一首 + 关闭）；
 * 支持拖动、松手自动贴边、长按菜单。
 */
public class MusicBubbleManager {
    private static volatile MusicBubbleManager sInstance;
    private final WindowManager windowManager;
    private final Context appContext;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View bubbleView;
    private WindowManager.LayoutParams params;
    private boolean showing;
    private boolean expanded;

    private ExoPlayer heldPlayer;
    private String heldUrl;
    private String heldTitle;
    private String heldArtist;
    private String heldLrc;
    private long heldPosition;
    // 队列与源信息：从悬浮球点开时必须带回去，否则下一首/封面/列表全丢
    private String heldCover;
    private String heldQueueJson;
    private String heldSiteKey;
    private String heldFlag;
    private String heldCurrentId;

    private ImageView coverSmall;   // 折叠态封面
    private ImageView coverBig;     // 展开态封面
    private TextView titleText;
    private TextView artistText;
    private ImageView playBtn;
    private LinearLayout expandedBar;
    private FrameLayout collapsedBtn;
    private Bitmap coverBitmap;

    private final Runnable collapseTask = () -> { if (showing && expanded) collapse(); };
    // 进度弧定时刷新
    private final Runnable progressTask = new Runnable() {
        @Override
        public void run() {
            if (showing && !expanded) refreshProgressArc();
            handler.postDelayed(this, 1000);
        }
    };

    private MusicBubbleManager() {
        appContext = App.get();
        windowManager = (WindowManager) appContext.getSystemService(Context.WINDOW_SERVICE);
    }

    public static MusicBubbleManager get() {
        if (sInstance == null) {
            synchronized (MusicBubbleManager.class) {
                if (sInstance == null) sInstance = new MusicBubbleManager();
            }
        }
        return sInstance;
    }

    public void hold(ExoPlayer player, String url, String title, String lrc) {
        hold(player, url, title, lrc, null);
    }

    /** 完整版：防止从悬浮球回到播放页时丢失队列/封面/源信息 */
    public void hold(ExoPlayer player, String url, String title, String lrc, String artist,
                     String cover, String queueJson, String siteKey, String flag, String currentId) {
        this.heldCover = cover;
        this.heldQueueJson = queueJson;
        this.heldSiteKey = siteKey;
        this.heldFlag = flag;
        this.heldCurrentId = currentId;
        hold(player, url, title, lrc, artist);
    }

    public void hold(ExoPlayer player, String url, String title, String lrc, String artist) {
        // 换播放器时必须释放旧的，否则新旧两个 ExoPlayer 同时出声（双声源根因）
        if (this.heldPlayer != null && this.heldPlayer != player) safeRelease(this.heldPlayer);
        this.heldPlayer = player;
        this.heldUrl = url;
        this.heldTitle = title;
        this.heldLrc = lrc;
        this.heldArtist = artist;
        if (heldPlayer != null && !heldPlayer.isPlaying()) heldPlayer.play();
        showBubble();
    }

    public ExoPlayer retrieve(String url) {
        hideBubble();
        ExoPlayer p = heldPlayer;
        heldPlayer = null;
        if (p != null && url != null && !url.equals(heldUrl)) {
            safeRelease(p);
            return null;
        }
        return p;
    }

    public boolean hasPlayer(String url) {
        return heldPlayer != null && url != null && url.equals(heldUrl);
    }

    /** 无条件取回持有的播放器（页面接管，用于换歌/同步进度） */
    public ExoPlayer retrieveAny() {
        hideBubble();
        ExoPlayer p = heldPlayer;
        heldPlayer = null;
        heldUrl = null;
        return p;
    }

    /** 只更新悬浮球记录的信息（页面切歌时同步） */
    public void updateMeta(String url, String title, String artist, String lrc) {
        this.heldUrl = url;
        this.heldTitle = title;
        this.heldArtist = artist;
        this.heldLrc = lrc;
    }

    /** 是否持有任意播放器（不论歌曲） */
    public boolean hasAnyPlayer() { return heldPlayer != null; }

    /** 页面即将自己起播：释放遗留在悬浮球的旧播放器，避免两路声音同时响 */
    public void releaseHeld() {
        if (heldPlayer != null) { safeRelease(heldPlayer); heldPlayer = null; }
        hideBubble();
    }

    public String getHeldTitle() { return heldTitle; }

    public String getHeldLrc() { return heldLrc; }

    public void stopAll() {
        safeRelease(heldPlayer);
        heldPlayer = null;
        hideBubble();
    }

    private void safeRelease(ExoPlayer p) {
        if (p == null) return;
        try { p.stop(); } catch (Throwable ignored) { }
        try { p.release(); } catch (Throwable ignored) { }
    }

    public boolean isShowing() { return showing; }

    public boolean canDrawOverlays() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(appContext);
        }
        return true;
    }

    private void showBubble() {
        if (showing || !canDrawOverlays()) return;
        if (bubbleView == null) bubbleView = createBubbleView();
        try {
            windowManager.addView(bubbleView, params);
            showing = true;
            collapse();
            refreshProgressArc();
            handler.removeCallbacks(progressTask);
            handler.postDelayed(progressTask, 1000);
        } catch (Throwable ignored) { }
    }

    private void hideBubble() {
        handler.removeCallbacks(collapseTask);
        handler.removeCallbacks(progressTask);
        if (!showing || bubbleView == null) return;
        try { windowManager.removeView(bubbleView); } catch (Throwable ignored) { }
        showing = false;
    }

    /** 设置专辑封面（供播放页加载后调用） */
    public void setCover(Bitmap bmp) {
        this.coverBitmap = bmp;
        applyCoverTo(coverSmall, bmp);
        applyCoverTo(coverBig, bmp);
    }

    private void applyCoverTo(ImageView iv, Bitmap bmp) {
        if (iv == null) return;
        if (bmp != null) {
            iv.setImageBitmap(bmp);
            iv.setColorFilter(null);
            iv.setPadding(0, 0, 0, 0);
        } else {
            iv.setImageResource(R.drawable.ic_music_note);
            iv.setColorFilter(0xFFFFFFFF);
            int p = dp(14);
            iv.setPadding(p, p, p, p);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private View createBubbleView() {
        FrameLayout root = new FrameLayout(appContext);

        // ============ 折叠态：圆形专辑封面球 ============
        FrameLayout collapseWrap = new FrameLayout(appContext);
        int wrapSize = dp(68);   // 包含外环
        int ballSize = dp(52);

        // 外层发光进度弧
        ProgressRingView ring = new ProgressRingView(appContext);
        FrameLayout.LayoutParams lpRing = new FrameLayout.LayoutParams(wrapSize, wrapSize);
        lpRing.gravity = Gravity.CENTER;
        collapseWrap.addView(ring, lpRing);

        collapsedBtn = new FrameLayout(appContext);
        GradientDrawable ballBg = new GradientDrawable();
        ballBg.setShape(GradientDrawable.OVAL);
        ballBg.setColor(0xFF14181F);
        ballBg.setStroke(dp(2), 0xFF4E9FFF);
        collapsedBtn.setBackground(ballBg);
        collapsedBtn.setClipToOutline(true);
        collapsedBtn.setElevation(dp(6));

        coverSmall = new ImageView(appContext);
        coverSmall.setImageResource(R.drawable.ic_music_note);
        coverSmall.setColorFilter(0xFFFFFFFF);
        coverSmall.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int pad = dp(14);
        coverSmall.setPadding(pad, pad, pad, pad);
        if (coverBitmap != null) applyCoverTo(coverSmall, coverBitmap);
        collapsedBtn.addView(coverSmall, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout.LayoutParams lpBall = new FrameLayout.LayoutParams(ballSize, ballSize);
        lpBall.gravity = Gravity.CENTER;
        collapseWrap.addView(collapsedBtn, lpBall);

        FrameLayout.LayoutParams lpWrap = new FrameLayout.LayoutParams(wrapSize, wrapSize);
        lpWrap.gravity = Gravity.CENTER;
        root.addView(collapseWrap, lpWrap);

        // ============ 展开态：胶囊卡 ============
        expandedBar = new LinearLayout(appContext);
        expandedBar.setOrientation(LinearLayout.HORIZONTAL);
        expandedBar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable capBg = new GradientDrawable();
        capBg.setShape(GradientDrawable.RECTANGLE);
        capBg.setCornerRadius(dp(39));
        capBg.setColor(0xFF14181F);
        capBg.setStroke(dp(1), 0xFF2A3546);
        expandedBar.setBackground(capBg);
        expandedBar.setElevation(dp(10));
        expandedBar.setVisibility(View.GONE);
        expandedBar.setPadding(dp(7), dp(6), dp(10), dp(6));

        // 展开态封面（圆形）
        coverBig = new ImageView(appContext);
        coverBig.setImageResource(R.drawable.ic_music_note);
        coverBig.setColorFilter(0xFFFFFFFF);
        coverBig.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable bigCircle = new GradientDrawable();
        bigCircle.setShape(GradientDrawable.OVAL);
        bigCircle.setColor(0xFF2A2A36);
        coverBig.setBackground(bigCircle);
        coverBig.setClipToOutline(true);
        int bigPad = dp(8);
        coverBig.setPadding(bigPad, bigPad, bigPad, bigPad);
        if (coverBitmap != null) applyCoverTo(coverBig, coverBitmap);
        LinearLayout.LayoutParams lpCover = new LinearLayout.LayoutParams(dp(46), dp(46));
        expandedBar.addView(coverBig, lpCover);

        // 中间文字区：歌名 + 歌手 + 进度线
        LinearLayout textBox = new LinearLayout(appContext);
        textBox.setOrientation(LinearLayout.VERTICAL);
        textBox.setGravity(Gravity.CENTER_VERTICAL);
        // 固定文字区宽度，不能用 weight：父容器是 wrap_content，weight 会把宽度重算成 0 导致文字不显示
        LinearLayout.LayoutParams lpBox = new LinearLayout.LayoutParams(dp(112), -1);
        lpBox.setMargins(dp(10), 0, dp(6), 0);

        titleText = new TextView(appContext);
        titleText.setText(TextUtils.isEmpty(heldTitle) ? "正在播放" : heldTitle);
        titleText.setTextColor(0xFFFFFFFF);
        titleText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        titleText.setSingleLine(true);
        // 歌名过长：跑马灯滚动，而不是截断省略号
        titleText.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        titleText.setMarqueeRepeatLimit(-1);
        titleText.setHorizontallyScrolling(true);
        titleText.setFocusable(true);
        titleText.setFocusableInTouchMode(true);
        titleText.setSelected(true);
        textBox.addView(titleText, new LinearLayout.LayoutParams(-1, -2));

        artistText = new TextView(appContext);
        artistText.setText(TextUtils.isEmpty(heldArtist) ? "" : heldArtist);
        artistText.setTextColor(0xFF7E8A9C);
        artistText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        artistText.setSingleLine(true);
        artistText.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        artistText.setMarqueeRepeatLimit(-1);
        artistText.setHorizontallyScrolling(true);
        artistText.setSelected(true);
        LinearLayout.LayoutParams lpArtist = new LinearLayout.LayoutParams(-1, -2);
        lpArtist.topMargin = dp(2);
        textBox.addView(artistText, lpArtist);

        expandedBar.addView(textBox, lpBox);

        // 上一首
        ImageView prevBtn = new ImageView(appContext);
        prevBtn.setImageResource(R.drawable.ic_music_prev);
        prevBtn.setColorFilter(0xFFD8E0EA);
        prevBtn.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams lpPrev = new LinearLayout.LayoutParams(dp(30), dp(30));
        expandedBar.addView(prevBtn, lpPrev);

        // 播放/暂停（蓝色圆形高亮）
        playBtn = new ImageView(appContext);
        playBtn.setImageResource(R.drawable.ic_music_pause);
        playBtn.setColorFilter(0xFF4E9FFF);
        playBtn.setBackground(blueCircleBg());
        playBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams lpPlay = new LinearLayout.LayoutParams(dp(34), dp(34));
        lpPlay.setMargins(dp(2), 0, dp(2), 0);
        expandedBar.addView(playBtn, lpPlay);

        // 下一首
        ImageView nextBtn = new ImageView(appContext);
        nextBtn.setImageResource(R.drawable.ic_music_next);
        nextBtn.setColorFilter(0xFFD8E0EA);
        nextBtn.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams lpNext = new LinearLayout.LayoutParams(dp(30), dp(30));
        expandedBar.addView(nextBtn, lpNext);

        // 关闭
        ImageView closeBtn = new ImageView(appContext);
        closeBtn.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
        closeBtn.setColorFilter(0xFF6B7684);
        closeBtn.setPadding(dp(7), dp(7), dp(7), dp(7));
        LinearLayout.LayoutParams lpClose = new LinearLayout.LayoutParams(dp(28), dp(28));
        lpClose.setMargins(dp(2), 0, 0, 0);
        expandedBar.addView(closeBtn, lpClose);

        FrameLayout.LayoutParams lpBar = new FrameLayout.LayoutParams(-2, dp(62));
        lpBar.gravity = Gravity.CENTER;
        root.addView(expandedBar, lpBar);

        // ============ 事件 ============
        collapseWrap.setOnTouchListener(makeDragListener(() -> expand()));
        View.OnClickListener openPlayer = v -> openPlayer();
        coverBig.setOnClickListener(openPlayer);
        titleText.setOnClickListener(openPlayer);
        playBtn.setOnClickListener(v -> togglePlay());
        prevBtn.setOnClickListener(v -> playSibling(-1));
        nextBtn.setOnClickListener(v -> playSibling(1));
        closeBtn.setOnClickListener(v -> stopAll());
        expandedBar.setOnTouchListener(makeDragListener(null));

        // 长按菜单
        collapseWrap.setOnLongClickListener(v -> { showQuickMenu(); return true; });

        // WindowManager 参数
        params = new WindowManager.LayoutParams();
        params.width = WindowManager.LayoutParams.WRAP_CONTENT;
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = appContext.getResources().getDisplayMetrics().widthPixels - dp(84);
        params.y = dp(220);
        params.format = PixelFormat.TRANSLUCENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            params.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        else params.type = WindowManager.LayoutParams.TYPE_PHONE;
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;

        this.ringView = ring;
        return root;
    }

    private ProgressRingView ringView;

    private GradientDrawable blueCircleBg() {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(0x2B4E9FFF);
        return d;
    }

    /** 刷新折叠态进度弧 */
    private void refreshProgressArc() {
        if (ringView == null) return;
        float p = 0f;
        if (heldPlayer != null) {
            try {
                long dur = heldPlayer.getDuration();
                long pos = heldPlayer.getCurrentPosition();
                if (dur > 0) p = (float) pos / (float) dur;
            } catch (Throwable ignored) { }
        }
        ringView.setProgress(p);
    }

    /** 长按快捷菜单 */
    private void showQuickMenu() {
        String[] items = new String[]{"打开播放器", "暂停 / 继续", "下一首", "隐藏悬浮球"};
        new androidx.appcompat.app.AlertDialog.Builder(appContext, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: openPlayer(); break;
                        case 1: togglePlay(); break;
                        case 2: playSibling(1); break;
                        case 3: stopAll(); break;
                    }
                })
                .show();
    }

    /** 上一首/下一首（委托回 Activity 不可行，这里仅作简单切歌占位） */
    private void playSibling(int step) {
        if (heldPlayer == null) return;
        try {
            if (step > 0) heldPlayer.seekToNextMediaItem();
            else heldPlayer.seekToPreviousMediaItem();
        } catch (Throwable ignored) { }
    }

    /** 拖动监听器；clickAction 为 null 时拖动释放不触发点击 */
    private View.OnTouchListener makeDragListener(Runnable clickAction) {
        return new View.OnTouchListener() {
            private float downX, downY;
            private int startX, startY;
            private boolean moved;
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getRawX(); downY = event.getRawY();
                        startX = params.x; startY = params.y; moved = false;
                        handler.removeCallbacks(collapseTask);
                        return false;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true;
                        if (moved) {
                            params.x = startX + (int) dx;
                            params.y = Math.max(0, startY + (int) dy);
                            try { windowManager.updateViewLayout(bubbleView, params); } catch (Throwable ignored) { }
                        }
                        return moved;
                    case MotionEvent.ACTION_UP:
                        if (moved) snapToEdge();
                        else if (clickAction != null) clickAction.run();
                        if (expanded) scheduleCollapse();
                        return moved;
                    default:
                        return false;
                }
            }
        };
    }

    /** 松手自动贴边 */
    private void snapToEdge() {
        if (bubbleView == null) return;
        int screenW = appContext.getResources().getDisplayMetrics().widthPixels;
        int curW = bubbleView.getWidth();
        if (curW <= 0) curW = dp(68);
        int cx = params.x + curW / 2;
        int targetX = cx < screenW / 2 ? dp(8) : screenW - curW - dp(8);
        int fromX = params.x;
        android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofInt(fromX, targetX);
        anim.setDuration(220);
        anim.addUpdateListener(a -> {
            params.x = (int) a.getAnimatedValue();
            try { windowManager.updateViewLayout(bubbleView, params); } catch (Throwable ignored) { }
        });
        anim.start();
    }

    private void expand() {
        if (!showing) return;
        expanded = true;
        collapsedBtn.setVisibility(View.GONE);
        if (ringView != null) ringView.setVisibility(View.GONE);
        // 展开态靠右对齐，避免超出屏幕
        expandedBar.setVisibility(View.VISIBLE);
        updatePlayIcon();
        applyExpandedText();
        scheduleCollapse();
        // 展开后贴到右侧，保证胶囊完整可见
        handler.postDelayed(() -> {
            if (!expanded || bubbleView == null) return;
            int screenW = appContext.getResources().getDisplayMetrics().widthPixels;
            int w = bubbleView.getWidth();
            if (w > 0 && params.x + w > screenW) {
                params.x = Math.max(0, screenW - w - dp(8));
                try { windowManager.updateViewLayout(bubbleView, params); } catch (Throwable ignored) { }
            }
        }, 60);
    }

    private void applyExpandedText() {
        if (titleText != null) {
            titleText.setText(TextUtils.isEmpty(heldTitle) ? "正在播放" : heldTitle);
        }
        if (artistText != null) {
            String a = TextUtils.isEmpty(heldArtist) ? "" : heldArtist;
            artistText.setText(a);
            artistText.setVisibility(TextUtils.isEmpty(a) ? View.GONE : View.VISIBLE);
        }
    }

    private void collapse() {
        if (!showing) return;
        expanded = false;
        expandedBar.setVisibility(View.GONE);
        collapsedBtn.setVisibility(View.VISIBLE);
        if (ringView != null) ringView.setVisibility(View.VISIBLE);
        handler.removeCallbacks(collapseTask);
        refreshProgressArc();
    }

    private void scheduleCollapse() {
        handler.removeCallbacks(collapseTask);
        handler.postDelayed(collapseTask, 5000);
    }

    private void togglePlay() {
        if (heldPlayer == null) return;
        if (heldPlayer.isPlaying()) heldPlayer.pause(); else heldPlayer.play();
        updatePlayIcon();
        scheduleCollapse();
    }

    private void updatePlayIcon() {
        if (playBtn == null) return;
        boolean playing = heldPlayer != null && heldPlayer.isPlaying();
        playBtn.setImageResource(playing ? R.drawable.ic_music_pause : R.drawable.ic_music_play);
    }

    private void openPlayer() {
        try {
            Intent intent = new Intent(appContext, MusicPlayerActivity.class);
            intent.putExtra("url", heldUrl);
            if (heldTitle != null) intent.putExtra("title", heldTitle);
            if (heldArtist != null) intent.putExtra("artist", heldArtist);
            if (heldLrc != null) intent.putExtra("lrc", heldLrc);
            if (heldPlayer != null) {
                try { heldPosition = heldPlayer.getCurrentPosition(); } catch (Throwable ignored) { }
            }
            if (heldPosition > 0) intent.putExtra("position", heldPosition);
            if (!android.text.TextUtils.isEmpty(heldCover)) intent.putExtra("cover", heldCover);
            if (!android.text.TextUtils.isEmpty(heldQueueJson)) intent.putExtra("queue_json", heldQueueJson);
            if (!android.text.TextUtils.isEmpty(heldSiteKey)) intent.putExtra("site_key", heldSiteKey);
            if (!android.text.TextUtils.isEmpty(heldFlag)) intent.putExtra("flag", heldFlag);
            if (!android.text.TextUtils.isEmpty(heldCurrentId)) intent.putExtra("current_id", heldCurrentId);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            appContext.startActivity(intent);
        } catch (Throwable ignored) { }
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                appContext.getResources().getDisplayMetrics());
    }

    /** 专辑封面外圈进度弧 */
    private static class ProgressRingView extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF oval = new android.graphics.RectF();
        private float progress = 0f;

        ProgressRingView(Context ctx) {
            super(ctx);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        }

        void setProgress(float p) {
            this.progress = Math.max(0f, Math.min(1f, p));
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            float stroke = getResources().getDisplayMetrics().density * 2f;
            float pad = stroke + getResources().getDisplayMetrics().density * 2f;
            oval.set(pad, pad, getWidth() - pad, getHeight() - pad);
            // 底色环
            paint.setColor(0x22FFFFFF);
            paint.setStrokeWidth(stroke);
            canvas.drawArc(oval, 0, 360, false, paint);
            // 进度弧（从顶部顺时针）
            if (progress > 0f) {
                paint.setColor(0xFF4E9FFF);
                canvas.drawArc(oval, -90, 360 * progress, false, paint);
            }
        }
    }
}
