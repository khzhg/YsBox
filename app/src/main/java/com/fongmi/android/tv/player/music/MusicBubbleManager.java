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

import androidx.media3.common.MediaItem;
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
    /** 悬浮球切歌回调：由 MusicPlayerActivity 注册，让悬浮球的上一首/下一首走页面真实切歌逻辑 */
    public interface SiblingCallback { void onSibling(int step); }

    /** 播放控制代理：悬浮球不关心播放源是 ExoPlayer 还是详情页 PlayerManager */
    public interface PlaybackControl {
        boolean isPlaying();
        void play();
        void pause();
        void seekTo(long ms);
        long getPosition();
        long getDuration();
        void stop();
    }
    private static volatile PlaybackControl externalControl = null;
    /**
     * 详情页前台状态：带 owner 实例，避免多个 VideoActivity(详情/短剧)实例的 onStop 互相清零。
     * 只有 owner 自己(或明确指定者)才能清除；读取时校验 owner 未销毁，杜绝静态 boolean 串扰。
     */
    private static volatile Object detailActiveOwner = null;
    private static volatile boolean detailActive = false;
    /** 常驻模式：一旦显示过就锁定，只有手动关闭/退出软件才能隐藏。 */
    private boolean sticky = false;
    /** 设置悬浮球强调色（音乐页封面取色后调用），并刷新已显示的 UI。 */
    public static void setAccentColor(int color) {
        MusicBubbleManager mgr = get();
        mgr.accentColor = color;
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[2] = Math.min(1f, hsv[2] + 0.12f);   // 稍亮一档用于发光
        mgr.accentColorLight = Color.HSVToColor(hsv);
        if (mgr.showing) {
            try { mgr.refreshProgressArc(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            try { mgr.applyAccentToViews(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
    }
    /** 把强调色刷到悬浮球各控件（视图已创建时调用）。 */
    private void applyAccentToViews() {
        if (episodeText != null) episodeText.setTextColor(accentColor);
        if (playBtn != null) playBtn.setColorFilter(accentColor);
        if (collapsedBtn != null && collapsedBtn.getBackground() instanceof GradientDrawable) {
            ((GradientDrawable) collapsedBtn.getBackground()).setStroke(dp(2), accentColor);
        }
    }

    public static void setDetailActive(Object owner, boolean active) {
        if (active) {
            detailActiveOwner = owner;
            detailActive = true;
        } else {
            // 只有当前 owner 本人（或 owner 为空时）才能清除，防止旧详情页 onStop 误清新详情页
            if (detailActiveOwner == null || detailActiveOwner == owner) {
                detailActive = false;
                detailActiveOwner = null;
            }
        }
    }
    /** 兼容旧调用（无 owner）：true 时 owner 置空；false 时强制清除（音乐页前台必然已离开详情页） */
    public static void setDetailActive(boolean active) {
        if (active) setDetailActive(null, true);
        else { detailActive = false; detailActiveOwner = null; }
    }
    public static boolean isDetailActive() {
        if (!detailActive) return false;
        // owner 若已销毁则视为无效
        Object o = detailActiveOwner;
        if (o instanceof android.app.Activity) {
            try { if (((android.app.Activity) o).isFinishing() || ((android.app.Activity) o).isDestroyed()) return false; } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        return true;
    }
    /** 详情页注册：让悬浮球遥控详情页播放层（传 null 恢复为悬浮球自带 ExoPlayer） */
    public static void setExternalControl(PlaybackControl c) {
        externalControl = c;
        try { get().refreshProgressArc(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }
    private static volatile SiblingCallback sSiblingCallback;
    private final WindowManager windowManager;
    private final Context appContext;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View bubbleView;
    private WindowManager.LayoutParams params;
    private boolean showing;
    private boolean expanded;
    /** 悬浮球强调色：默认跟随胶囊描边色，音乐页取到封面主题色后可覆盖。 */
    private static int sDefaultAccent = 0xFF4E9FFF;
    private static int sDefaultAccentLight = 0xFF6E7BFF;
    static {
        // 默认取当前胶囊描边色，详情页等不经音乐页取色的场景也能跟随风格
        try {
            int c = com.fongmi.android.tv.ui.dialog.ChipThemeHelper.cardStroke(com.fongmi.android.tv.App.get());
            if (c != 0) {
                sDefaultAccent = c;
                float[] hsv = new float[3];
                Color.colorToHSV(c, hsv);
                hsv[2] = Math.min(1f, hsv[2] + 0.12f);
                sDefaultAccentLight = Color.HSVToColor(hsv);
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }
    private int accentColor = sDefaultAccent;
    private int accentColorLight = sDefaultAccentLight;
    /** 正在拖动悬浮球：用于抑制拖动时的长按弹窗 */
    private boolean bubbleDragging;

    private ExoPlayer heldPlayer;
    /** 悬浮球给持有的播放器挂的“播放结束自动下一首”监听；换播放器/取回时移除，避免重复触发 */
    private androidx.media3.common.Player.Listener heldPlayerListener;
    private ExoPlayer heldListenerPlayer;
    /** 防止 STATE_ENDED 连续回调导致连跳两首 */
    private volatile boolean autoNextGuard = false;
    private String heldUrl;
    private String heldTitle;
    private String heldArtist;
    /** 选集信息（详情页遥控音乐时显示，如“第3集 / 共1342集”） */
    private String heldEpisode;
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
    private TextView episodeText;
    private ImageView playBtn;
    private android.widget.SeekBar seekBar;
    private boolean seeking = false;
    private LinearLayout expandedBar;
    private FrameLayout collapsedBtn;
    private Bitmap coverBitmap;

    private final Runnable collapseTask = () -> { if (showing && expanded) collapse(); };
    // 进度弧定时刷新
    private final Runnable progressTask = new Runnable() {
        @Override
        public void run() {
            if (showing && !expanded) {
                refreshProgressArc();
                // 折叠态封面也要像唱片一样转：refreshSeekBar 只在展开态调用，
                // 原先折叠态从不触发 updateCoverSpin，导致封面永远不转。
                updateCoverSpin(isPlayingNow());
            }
            if (showing && expanded) refreshSeekBar();
            handler.postDelayed(this, 500);
        }
    };

    /** 当前播放源是否正在播放（externalControl 优先，其次悬浮球自带 player） */
    private boolean isPlayingNow() {
        try {
            PlaybackControl ctrl = externalControl;
            if (ctrl != null) return ctrl.isPlaying();
            return heldPlayer != null && heldPlayer.isPlaying();
        } catch (Throwable ignored) { return false; }
    }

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
        if (this.heldPlayer != null && this.heldPlayer != player) {
            detachAutoNextListener(this.heldPlayer);
            safeRelease(this.heldPlayer);
        }
        this.heldPlayer = player;
        this.heldUrl = url;
        this.heldTitle = title;
        this.heldLrc = lrc;
        this.heldArtist = artist;
        // ★ 不清 heldEpisode：音乐页 onStop hold 时宿主仍是详情页，选集信息需保留。
        //   纯音乐直达场景本来就没设置过选集（为 null），无需在这里清。
        attachAutoNextListener(player);
        if (heldPlayer != null && !heldPlayer.isPlaying()) heldPlayer.play();
        showBubble();
        syncKeepAlive(true);
    }

    /**
     * 悬浮球后台播放时，音乐页 onStop 已移除它的 Player.Listener，播放结束无人触发下一首。
     * 这里给悬浮球持有的播放器补一个 STATE_ENDED 监听，结束自动切下一首。
     */
    private void attachAutoNextListener(ExoPlayer player) {
        if (player == null || player == heldListenerPlayer) return;
        detachAutoNextListener(heldListenerPlayer);
        heldPlayerListener = new androidx.media3.common.Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState != androidx.media3.common.Player.STATE_ENDED) return;
                if (autoNextGuard) return;
                autoNextGuard = true;
                com.fongmi.android.tv.utils.HandoffLog.log("Bubble.autoNext STATE_ENDED -> switchByQueue(1)");
                // 悬浮球自行切下一首（不经页面 siblingCallback，页面此时 player 已交出）
                playNextFromBubble();
                // 给新曲起播留时间再解锁，防止结束态连续回调连跳
                handler.postDelayed(() -> autoNextGuard = false, 1200);
            }
        };
        try { player.addListener(heldPlayerListener); heldListenerPlayer = player; }
        catch (Throwable ignored) { heldPlayerListener = null; heldListenerPlayer = null; }
    }

    private void detachAutoNextListener(ExoPlayer player) {
        if (player != null && heldPlayerListener != null) {
            try { player.removeListener(heldPlayerListener); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        heldPlayerListener = null;
        heldListenerPlayer = null;
    }

    /** 悬浮球自动/手动下一首：直接在悬浮球内切歌（避免走页面已失效的 player） */
    private void playNextFromBubble() {
        if (heldPlayer == null) return;
        switchByQueue(1);
    }

    /** 显示悬浮球但不托管播放器：用于详情页场景，播放由 externalControl(PlayerManager) 负责 */
    public void showDetached(String url, String title, String artist, String lrc,
                             String cover, String queueJson, String siteKey, String flag, String currentId) {
        com.fongmi.android.tv.utils.HandoffLog.log("Bubble.showDetached url=%s canDraw=%s", url, canDrawOverlays());
        this.heldUrl = url;
        this.heldTitle = title;
        this.heldArtist = artist;
        this.heldLrc = lrc;
        this.heldCover = cover;
        this.heldQueueJson = queueJson;
        this.heldSiteKey = siteKey;
        this.heldFlag = flag;
        this.heldCurrentId = currentId;
        showBubble();
        if (showing) {
            applyExpandedText();
            refreshProgressArc();
        }
    }

    public ExoPlayer retrieve(String url) {
        hideBubble();
        syncKeepAlive(false);   // 交给页面：PlaybackService 前台接管，撤销悬浮球保活
        ExoPlayer p = heldPlayer;
        detachAutoNextListener(p);   // 页面接管后会挂自己的 listener，避免双重触发下一首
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
        syncKeepAlive(false);   // 交给页面：PlaybackService 前台接管
        ExoPlayer p = heldPlayer;
        detachAutoNextListener(p);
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
        this.heldEpisode = null;
    }

    /** 页面切歌后重挂：把同一个 player + 新歌信息交给悬浮球，保证悬浮球/页面共用一路播放且信息同步 */
    public void reattach(ExoPlayer player, String url, String title, String artist, String lrc) {
        ExoPlayer old = this.heldPlayer;
        this.heldPlayer = player;
        this.heldUrl = url;
        this.heldTitle = title;
        this.heldArtist = artist;
        this.heldLrc = lrc;
        this.heldEpisode = null;   // 音乐播放：不显示剧集选集信息
        if (old != null && old != player) { detachAutoNextListener(old); safeRelease(old); }
        attachAutoNextListener(player);
        if (player != null && !player.isPlaying()) { try { player.play(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
        // 若悬浮球正在显示，刷新标题/歌手/封面信息；未显示则不动（由 onStop 的 hold 负责显示）
        if (showing) {
            if (titleText != null) titleText.setText(android.text.TextUtils.isEmpty(title) ? "正在播放" : title);
            if (artistText != null) artistText.setText(android.text.TextUtils.isEmpty(artist) ? "" : artist);
        }
    }

    /** 是否持有任意播放器（不论歌曲） */
    public boolean hasAnyPlayer() { return heldPlayer != null; }

    /** 页面即将自己起播：释放遗留在悬浮球的旧播放器，避免两路声音同时响 */
    public void releaseHeld() {
        if (heldPlayer != null) { safeRelease(heldPlayer); heldPlayer = null; }
        // ★ 彻底销毁旧悬浮球数据：url/标题/封面/歌词/队列/源信息全部清空。
        // 否则换源进音乐页时 syncFromBubble()/showBubbleForCurrent() 会用上一首(如短剧)的
        // 旧封面/旧队列覆盖当前新音乐的数据，表现为“标题是新歌、封面还是短剧”。
        heldUrl = null;
        heldTitle = null;
        heldArtist = null;
        heldEpisode = null;
heldLrc = null;
        heldCover = null;
        heldQueueJson = null;
        heldSiteKey = null;
        heldFlag = null;
        heldCurrentId = null;
        heldPosition = 0;
        hideBubble();
    }

    /** 当前注册的切歌回调及其 owner：只有 owner 本人能注销，读取时校验 owner 未销毁，避免实例间互相覆盖 */
    private static volatile Object sSiblingOwner = null;
    public static void registerSiblingCallback(SiblingCallback cb) { registerSiblingCallback(null, cb); }
    public static void registerSiblingCallback(Object owner, SiblingCallback cb) {
        sSiblingOwner = owner;
        sSiblingCallback = cb;
    }
    public static void unregisterSiblingCallback(SiblingCallback cb) {
        // 无 owner 的兼容注销：只要 callback 匹配就清（音乐页 onDestroy 用）
        unregisterSiblingCallback(null, cb);
    }
    public static void unregisterSiblingCallback(Object owner, SiblingCallback cb) {
        if (sSiblingCallback != cb) return;
        // 带 owner 时严格校验；owner 为空(兼容旧调用)则直接清
        if (owner != null && sSiblingOwner != null && sSiblingOwner != owner) return;
        sSiblingCallback = null;
        sSiblingOwner = null;
    }
    /** 取当前有效 callback：owner 已销毁则视为无 callback */
    private static SiblingCallback currentSiblingCallback() {
        SiblingCallback cb = sSiblingCallback;
        if (cb == null) return null;
        Object o = sSiblingOwner;
        if (o instanceof android.app.Activity) {
            try { if (((android.app.Activity) o).isFinishing() || ((android.app.Activity) o).isDestroyed()) return null; } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        return cb;
    }

    public ExoPlayer getHeldPlayer() { return heldPlayer; }

    public String getHeldTitle() { return heldTitle; }

    public String getHeldLrc() { return heldLrc; }

    public String getHeldUrl() { return heldUrl; }

    public String getHeldArtist() { return heldArtist; }
    /** 设置悬浮球选集信息（详情页遥控音乐时调用；音乐页可传 null 清空） */
    public void setEpisode(String episode) {
        this.heldEpisode = episode;
        if (showing) applyExpandedText();
    }
    /** 设置悬浮球标题（详情页遥控时统一显示剧名） */
    public void setTitle(String t) {
        this.heldTitle = t;
        if (showing) applyExpandedText();
    }
    /** 设置悬浮球灰色副标题（详情页遥控时显示当前集名，切集实时更新） */
    public void setArtist(String a) {
        this.heldArtist = a;
        if (showing) applyExpandedText();
    }
    public String getHeldQueueJson() { return heldQueueJson; }

    public String getHeldSiteKey() { return heldSiteKey; }

    public String getHeldFlag() { return heldFlag; }

    public String getHeldCurrentId() { return heldCurrentId; }

    public String getHeldCover() { return heldCover; }

    public void stopAll() {
        // 彻底退出音乐：先移除自动下一首监听，避免 stop() 触发 STATE_ENDED 误切歌
        detachAutoNextListener(heldPlayer);
        // 共享播放器也要真正停止（safeRelease 会跳过共享实例，这里单独处理）
        ExoPlayer p = heldPlayer;
        if (p != null) {
            if (com.fongmi.android.tv.service.PlaybackService.isShared(p)) {
                try { p.stop(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                try { p.clearMediaItems(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            } else {
                safeRelease(p);
            }
        }
        heldPlayer = null;
        heldUrl = null;
        heldPosition = 0;
        // 清除音乐占用，让播放服务回到普通视频状态
        try { com.fongmi.android.tv.service.PlaybackService.setMusicOccupied(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 通知音乐页：置停止标记并立即 finish（不等 onStart，避免后台时标记悬挂）。
        try { com.fongmi.android.tv.ui.activity.MusicPlayerActivity.onMusicStoppedFromBubble(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        hideBubble();
        // stop() 在部分机型上是异步生效的，立即撤销保活可能看到 isPlaying() 仍为 true。
        // 延后一拍再撤，避免通知栏闪一下。
        syncKeepAlive(false);
        try {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                try { syncKeepAlive(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }, 300);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /**
     * 只清空悬浮球持有的数据(url/title/cover/queue/player 引用)，不释放共享播放器。
     * 用于换源进音乐页：共享 ExoPlayer 还要继续用，但上一首(如短剧)的旧元数据必须销毁，
     * 否则 syncFromBubble 会把旧封面/队列覆盖到新音乐上。
     */
    public void clearHeldData() {
        heldPlayer = null;
        heldUrl = null;
        heldTitle = null;
        heldArtist = null;
        heldEpisode = null;
        heldLrc = null;
        heldCover = null;
        heldQueueJson = null;
        heldSiteKey = null;
        heldFlag = null;
        heldCurrentId = null;
        heldPosition = 0;
        hideBubble();
    }

    /** Release the held player only, keep the bubble UI as-is (used when detail page takes over audio). */
    public void releaseHeldPlayerOnly() {
        safeRelease(heldPlayer);
        heldPlayer = null;
        syncKeepAlive(false);
    }

    /**
     * 前台保活同步：悬浮球自带 ExoPlayer 播放时启动前台服务，
     * 否则（暂停/释放/交给详情页播放层）撤销，避免多余常驻通知。
     */
    private void syncKeepAlive(boolean wantAlive) {
        try {
            boolean alive = wantAlive && heldPlayer != null && heldPlayer.isPlaying();
            if (alive) {
                com.fongmi.android.tv.service.MusicPlaybackKeepAlive.start(
                        appContext, heldTitle, heldArtist, true);
            } else {
                com.fongmi.android.tv.service.MusicPlaybackKeepAlive.stop(appContext);
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 播放/暂停切换后刷新保活状态（悬浮球 playBtn 调用）。 */
    private void syncKeepAliveNow() {
        try {
            boolean alive = heldPlayer != null && heldPlayer.isPlaying();
            if (alive) {
                com.fongmi.android.tv.service.MusicPlaybackKeepAlive.start(
                        appContext, heldTitle, heldArtist, true);
            } else {
                com.fongmi.android.tv.service.MusicPlaybackKeepAlive.stop(appContext);
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void safeRelease(ExoPlayer p) {
        if (p == null) return;
        // 统一播放：共享播放器由 PlaybackService 持有，任何页面/悬浮球都不得 release 它
        if (com.fongmi.android.tv.service.PlaybackService.isShared(p)) return;
        try { p.stop(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try { p.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    public boolean isShowing() { return showing; }
    /** Hide bubble UI only, keep player (music page takes over). */
    public void hide() { hideBubble(); }
    /** 音乐/短剧播放页占用前台时强制隐藏悬浮球（sticky 常驻也要让位），播放器不释放。 */
    public void hideForPlayerPage() {
        hideBubble(true);
    }

    public boolean canDrawOverlays() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(appContext);
        }
        return true;
    }

    private void showBubble() {
        com.fongmi.android.tv.utils.HandoffLog.log("Bubble.showBubble enter showing=%s canDraw=%s caller=%s",
                showing, canDrawOverlays(), who());
        if (showing) {
            // 悬浮球已显示：hold/showDetached 可能刚更新了 title/选集，刷新一次文本
            applyExpandedText();
            return;
        }
        if (!canDrawOverlays()) return;
        if (bubbleView == null) bubbleView = createBubbleView();
        try {
            windowManager.addView(bubbleView, params);
            showing = true;
            com.fongmi.android.tv.utils.HandoffLog.log("Bubble.showBubble addView OK showing=true");
            sticky = true;   // 常驻：显示一次后保持存在

            collapse();
            refreshProgressArc();
            updateCoverSpin(isPlayingNow());   // 显示即可让封面转起来，不必等 1 秒后的 tick
            handler.removeCallbacks(progressTask);
            handler.postDelayed(progressTask, 1000);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void hideBubble() {
        hideBubble(false);
    }

    /** Force = true 时才真正隐藏（手动关闭 / 退出软件）。否则常驻模式下一律忽略。 */
    private void hideBubble(boolean force) {
        com.fongmi.android.tv.utils.HandoffLog.log("Bubble.hideBubble enter force=%s sticky=%s showing=%s caller=%s",
                force, sticky, showing, who());
        if (!force && sticky) return;   // 常驻：非强制隐藏一律忽略
        handler.removeCallbacks(collapseTask);
        handler.removeCallbacks(progressTask);
        if (coverSpin != null) { coverSpin.cancel(); coverSpin = null; }
        if (!showing || bubbleView == null) return;
        try { windowManager.removeView(bubbleView); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        showing = false;
    }

    /** 手动关闭悬浮球 / 退出软件：解除常驻并隐藏。 */
    /** 返回直接调用者（类:行），供交接日志定位。 */
    private static String who() {
        try {
            StackTraceElement[] st = new Throwable().getStackTrace();
            for (StackTraceElement e : st) {
                String c = e.getClassName();
                if (c.endsWith("MusicBubbleManager")) continue;
                return c.substring(c.lastIndexOf(46) + 1) + "." + e.getMethodName() + ":" + e.getLineNumber();
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        return "?";
    }

    public void closeBubble() {
        com.fongmi.android.tv.utils.HandoffLog.log("Bubble.closeBubble CALLED caller=%s", who());
        sticky = false;
        hideBubble(true);
    }

    /**
     * 用户主动关闭悬浮球。
     * ★ 详情页在前台时(detailActive=true)：只隐藏悬浮球 UI，绝不能 stopAll——
     *   此时悬浮球持有的就是详情页正在播的共享 ExoPlayer，stopAll 会把它 stop/clear，
     *   导致详情页也跟着不播了。用户意图只是"关掉悬浮球这个控件"。
     * 只有软件在后台(详情页不可见)时，关闭悬浮球才代表"退出播放"，才真正 stopAll。
     */
    private void dismissBubbleByUser() {
        boolean detailForeground = false;
        try { detailForeground = isDetailActive(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        com.fongmi.android.tv.utils.HandoffLog.log("Bubble.dismissBubbleByUser detailForeground=%s", detailForeground);
        if (detailForeground) {
            // 详情页在前台：只关闭悬浮球 UI，共享播放器继续供详情页播放
            closeBubble();
        } else {
            // 软件在后台：真正退出播放
            stopAll();
            closeBubble();
        }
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
        // 取消长按菜单时的系统震动反馈：Android 对 View 长按默认会震动一下，
        // 关闭 haptic 后长按只弹菜单、不再震手。
        collapseWrap.setHapticFeedbackEnabled(false);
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
        ballBg.setStroke(dp(2), accentColor);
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
        // 选集信息（详情页遥控音乐时显示，如“第3集 / 共1342集”）
        episodeText = new TextView(appContext);
        episodeText.setText(TextUtils.isEmpty(heldEpisode) ? "" : heldEpisode);
        episodeText.setTextColor(accentColor);
        episodeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        episodeText.setSingleLine(true);
        episodeText.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        episodeText.setMarqueeRepeatLimit(-1);
        episodeText.setHorizontallyScrolling(true);
        episodeText.setSelected(true);
        LinearLayout.LayoutParams lpEpisode = new LinearLayout.LayoutParams(-1, -2);
        lpEpisode.topMargin = dp(1);
        textBox.addView(episodeText, lpEpisode);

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
        playBtn.setColorFilter(accentColor);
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
        lpBar.gravity = Gravity.CENTER | Gravity.TOP;
        root.addView(expandedBar, lpBar);
        // progress bar shown under expanded capsule (controls the active playback source)
        seekBar = new android.widget.SeekBar(appContext);
        seekBar.setMax(1000);
        seekBar.setVisibility(View.GONE);
        seekBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) { }
            public void onStartTrackingTouch(android.widget.SeekBar sb) { seeking = true; handler.removeCallbacks(collapseTask); }
            public void onStopTrackingTouch(android.widget.SeekBar sb) {
                seeking = false;
                long dur = 0;
                try { dur = externalControl != null ? externalControl.getDuration() : (heldPlayer != null ? heldPlayer.getDuration() : 0); } catch (Throwable e) { com.fongmi.android.tv.utils.SilentCatch.on(e); }
                long target = dur * sb.getProgress() / 1000L;
                try { if (externalControl != null) externalControl.seekTo(target); else if (heldPlayer != null) heldPlayer.seekTo(target); } catch (Throwable e) { com.fongmi.android.tv.utils.SilentCatch.on(e); }
                scheduleCollapse();
            }
        });
        FrameLayout.LayoutParams lpSeek = new FrameLayout.LayoutParams(dp(220), dp(16));
        lpSeek.gravity = Gravity.CENTER | Gravity.BOTTOM;
        lpSeek.bottomMargin = dp(2);
        root.addView(seekBar, lpSeek);

        // ============ 事件 ============
        collapseWrap.setOnTouchListener(makeDragListener(() -> expand()));
        View.OnClickListener openPlayer = v -> openPlayer();
        coverBig.setOnClickListener(openPlayer);
        titleText.setOnClickListener(openPlayer);
        playBtn.setOnClickListener(v -> togglePlay());
        prevBtn.setOnClickListener(v -> playSibling(-1));
        nextBtn.setOnClickListener(v -> playSibling(1));
        closeBtn.setOnClickListener(v -> dismissBubbleByUser());
        expandedBar.setOnTouchListener(makeDragListener(null));

        // 长按菜单（拖动中不弹窗）
        collapseWrap.setOnLongClickListener(v -> {
            if (bubbleDragging) return true;
            showQuickMenu();
            return true;
        });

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

    private static int withAlpha(int color, float mul) {
        return Color.argb(Math.round(Color.alpha(color) * mul), Color.red(color), Color.green(color), Color.blue(color));
    }
    private GradientDrawable blueCircleBg() {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(withAlpha(accentColor, 0.17f));
        return d;
    }

    /** 供详情页在 seek / 进度变化时立即同步悬浮球进度弧（共享同一 player） */
    public void refreshProgressNow() {
        handler.post(this::refreshProgressArc);
    }

    /** 刷新折叠态进度弧 */
    private void refreshProgressArc() {
        if (ringView == null) return;
        float p = 0f;
        PlaybackControl ctrl = externalControl;
        try {
            long dur = ctrl != null ? ctrl.getDuration() : (heldPlayer != null ? heldPlayer.getDuration() : 0);
            long pos = ctrl != null ? ctrl.getPosition() : (heldPlayer != null ? heldPlayer.getCurrentPosition() : 0);
            if (dur > 0) p = (float) pos / (float) dur;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        ringView.setProgress(p);
    }

    /** 刷新展开态进度条（跟随当前播放源） */
    private void refreshSeekBar() {
        updatePlayIcon();
        if (seekBar == null || seeking) return;
        try {
            long dur = externalControl != null ? externalControl.getDuration() : (heldPlayer != null ? heldPlayer.getDuration() : 0);
            long pos = externalControl != null ? externalControl.getPosition() : (heldPlayer != null ? heldPlayer.getCurrentPosition() : 0);
            if (dur > 0) seekBar.setProgress((int) (1000L * pos / dur));
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 长按快捷菜单 */
    private void showQuickMenu() {
        String[] items = new String[]{"打开播放器", "暂停 / 继续", "下一个", "隐藏悬浮球"};
        // 用系统 AlertDialog：appContext 无 AppCompat 主题，用 AppCompat Builder 会解析到 0x0 布局而崩溃
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(appContext, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: openPlayer(); break;
                        case 1: togglePlay(); break;
                        case 2: playSibling(1); break;
                        case 3: dismissBubbleByUser(); break;
                    }
                })
                .create();
        // 悬浮球由 appContext 创建，没有 Activity token；用 overlay window 类型才能显示
        try {
            android.view.Window w = dialog.getWindow();
            if (w != null) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
                    w.setType(android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
                else w.setType(android.view.WindowManager.LayoutParams.TYPE_PHONE);
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try { dialog.show(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 上一首/下一首：按悬浮球当前模式选正确路径。
     *  ★ 详情页在前台(detailActive=true)：走详情页 callback(checkNext/checkPrev 选集)。
     *  ★ 悬浮球自带播放器(heldPlayer!=null，音乐页已退后台)：必须用悬浮球队列自行切歌，
     *    绝不能走 sSiblingCallback——那个 callback 可能是详情页/音乐页残留(音乐页 onStop 不注销)，
     *    会调到已失效页面的 playSibling(player=null) 导致切集无反应。
     */
    private void playSibling(int step) {
        boolean detailForeground = false;
        try { detailForeground = isDetailActive(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (detailForeground && externalControl != null) {
            // 详情页遥控模式：交给详情页选集（只取当前有效且 owner 未销毁的 callback）
            SiblingCallback cb = currentSiblingCallback();
            if (cb != null) { try { cb.onSibling(step); return; } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
        }
        // 悬浮球自带播放器模式 / 详情页不可见：用悬浮球队列自行切歌
        com.fongmi.android.tv.utils.HandoffLog.log("Bubble.playSibling step=%s detailForeground=%s heldPlayer=%s -> switchByQueue", step, detailForeground, heldPlayer != null);
        switchByQueue(step);
    }

    /** 用悬浮球携带的队列切歌：解析 JSON 队列 -> 定位当前 -> 解析新歌直链 -> 换源播放并更新 meta */
    private void switchByQueue(int step) {
        // 遥控详情页模式：没有自带播放器，切歌应走 sibling callback，这里只做保护性返回
        if (heldPlayer == null) return;
        if (TextUtils.isEmpty(heldQueueJson)) {
            // 本地文件队列：按同目录音乐文件切换
            switchLocalFile(step);
            return;
        }
        final org.json.JSONArray arr;
        try { arr = new org.json.JSONArray(heldQueueJson); } catch (Throwable t) { return; }
        final int size = arr.length();
        if (size < 2) return;
        String key = TextUtils.isEmpty(heldCurrentId) ? heldUrl : heldCurrentId;
        int idx = -1;
        for (int i = 0; i < size; i++) {
            try {
                if (arr.getJSONObject(i).optString("url").equals(key)) { idx = i; break; }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        if (idx < 0) idx = 0;
        int next = step > 0 ? (idx + 1) % size : (idx - 1 + size) % size;
        final org.json.JSONObject item;
        final String newId, newName, newPic, newLrc;
        try {
            item = arr.getJSONObject(next);
            newId = item.optString("url");
            newName = item.optString("name");
            newPic = item.optString("pic");
            newLrc = item.optString("lrc");
        } catch (Throwable t) { return; }
        if (TextUtils.isEmpty(newId)) return;
        // 解析直链可能耗时，放线程池（避免频繁切歌创建大量短命线程）
        com.fongmi.android.tv.utils.Task.execute(() -> {
            String realUrl = newId;
            java.util.Map<String, String> header = null;
            try {
                if (!TextUtils.isEmpty(heldSiteKey)) {
                    com.fongmi.android.tv.bean.Result r =
                            com.fongmi.android.tv.api.SiteApi.playerContent(heldSiteKey, heldFlag, newId);
                    if (r != null && !TextUtils.isEmpty(r.getRealUrl())) {
                        realUrl = r.getRealUrl();
                        header = r.getHeader();
                    }
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            final String playUrl = realUrl;
            final java.util.Map<String, String> playHeader = header;
            handler.post(() -> {
                try {
                    heldPlayer.setMediaItem(buildMediaItem(playUrl, playHeader));
                    heldPlayer.setPlayWhenReady(true);
                    heldPlayer.prepare();
                } catch (Throwable ignored) { return; }
                // 更新悬浮球记录的信息
                heldUrl = playUrl;
                heldCurrentId = newId;
                // ★ 标题保持剧名不变（不随切集改成选集名）；只更新蓝色选集行。
                heldLrc = TextUtils.isEmpty(newLrc) ? heldLrc : newLrc;
                // 选集行 + 灰色副标题：用同一个 newId 位置算，保证两行始终一致、不错位。
                // 蓝色行“第 N 集 · 共 M 集”，灰色行显示该集名称。
                try {
                    if (heldQueueJson != null && !TextUtils.isEmpty(newId)) {
                        org.json.JSONArray epArr = new org.json.JSONArray(heldQueueJson);
                        for (int i = 0; i < epArr.length(); i++) {
                            org.json.JSONObject o = epArr.getJSONObject(i);
                            if (newId.equals(o.optString("url"))) {
                                heldEpisode = "第 " + (i + 1) + " 集 · 共 " + epArr.length() + " 集";
                                String epName = o.optString("name");
                                heldArtist = TextUtils.isEmpty(epName) ? null : epName;
                                break;
                            }
                        }
                    }
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                if (showing) applyExpandedText();
                // 封面：异步加载
                if (!TextUtils.isEmpty(newPic)) {
                    try {
                        com.bumptech.glide.Glide.with(appContext).asBitmap().load(newPic)
                                .into(new com.bumptech.glide.request.target.SimpleTarget<Bitmap>() {
                                    @Override public void onResourceReady(Bitmap res,
                                            com.bumptech.glide.request.transition.Transition<? super Bitmap> tr) {
                                        setCover(res);
                                    }
                                    @Override public void onLoadCleared(android.graphics.drawable.Drawable d) { }
                                });
                    } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                }
            });
        });
    }
    /** 本地文件队列：按当前文件同目录的音乐文件排序切换 */
    private void switchLocalFile(int step) {
        if (heldPlayer == null || TextUtils.isEmpty(heldUrl)) return;
        try {
            java.io.File cur = new java.io.File(heldUrl.replaceFirst("file://", "").split("[?#]")[0]);
            java.io.File folder = cur.getParentFile();
            if (folder == null || !folder.exists()) return;
            java.io.File[] all = folder.listFiles();
            if (all == null) return;
            java.util.List<java.io.File> q = new java.util.ArrayList<>();
            for (java.io.File f : all) {
                if (f.isFile() && com.fongmi.android.tv.utils.MusicFormat.isMusic(f.getName())) q.add(f);
            }
            if (q.size() < 2) return;
            java.util.Collections.sort(q, java.util.Comparator.comparing(java.io.File::getName));
            int idx = q.indexOf(cur);
            if (idx < 0) return;
            int next = step > 0 ? (idx + 1) % q.size() : (idx - 1 + q.size()) % q.size();
            java.io.File nf = q.get(next);
            heldPlayer.setMediaItem(buildMediaItem(nf.getAbsolutePath(), null));
            heldPlayer.setPlayWhenReady(true);
            heldPlayer.prepare();
            heldUrl = nf.getAbsolutePath();
            heldTitle = nf.getName();
            if (titleText != null) titleText.setText(nf.getName());
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 构造带 header 的 MediaItem */
    private MediaItem buildMediaItem(String playUrl, java.util.Map<String, String> headers) {
        MediaItem.RequestMetadata.Builder rm =
                new MediaItem.RequestMetadata.Builder().setMediaUri(android.net.Uri.parse(playUrl));
        if (headers != null && !headers.isEmpty()) {
            android.os.Bundle extras = new android.os.Bundle();
            for (java.util.Map.Entry<String, String> h : headers.entrySet()) extras.putString(h.getKey(), h.getValue());
            rm.setExtras(extras);
        }
        return new MediaItem.Builder().setUri(playUrl).setRequestMetadata(rm.build()).build();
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
                        bubbleDragging = false;
                        handler.removeCallbacks(collapseTask);
                        return false;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) { moved = true; bubbleDragging = true; }
                        if (moved) {
                            params.x = startX + (int) dx;
                            params.y = Math.max(0, startY + (int) dy);
                            try { windowManager.updateViewLayout(bubbleView, params); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                        }
                        return moved;
                    case MotionEvent.ACTION_UP:
                        if (moved) snapToEdge();
                        else if (clickAction != null) clickAction.run();
                        bubbleDragging = false;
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
            try { windowManager.updateViewLayout(bubbleView, params); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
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
        if (seekBar != null) { seekBar.setVisibility(View.VISIBLE); refreshSeekBar(); }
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
                try { windowManager.updateViewLayout(bubbleView, params); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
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
        if (episodeText != null) {
            String e = TextUtils.isEmpty(heldEpisode) ? "" : heldEpisode;
            episodeText.setText(e);
            episodeText.setVisibility(TextUtils.isEmpty(e) ? View.GONE : View.VISIBLE);
        }
    }

    private void collapse() {
        if (!showing) return;
        expanded = false;
        expandedBar.setVisibility(View.GONE);
        if (seekBar != null) seekBar.setVisibility(View.GONE);
        collapsedBtn.setVisibility(View.VISIBLE);
        if (ringView != null) ringView.setVisibility(View.VISIBLE);
        handler.removeCallbacks(collapseTask);
        refreshProgressArc();
        updateCoverSpin(isPlayingNow());   // 回到折叠态：封面重新按播放状态转/停
    }

    private void scheduleCollapse() {
        handler.removeCallbacks(collapseTask);
        handler.postDelayed(collapseTask, 5000);
    }

    private void togglePlay() {
        PlaybackControl ctrl = externalControl;
        if (ctrl == null && heldPlayer == null) return;
        try {
            boolean playing = ctrl != null ? ctrl.isPlaying() : heldPlayer.isPlaying();
            if (playing) { if (ctrl != null) ctrl.pause(); else heldPlayer.pause(); }
            else { if (ctrl != null) ctrl.play(); else heldPlayer.play(); }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        updatePlayIcon();
        // 悬浮球自带播放器：按播放/暂停同步前台保活，保证后台继续播
        if (ctrl == null) syncKeepAliveNow();
        scheduleCollapse();
    }

    private android.animation.ObjectAnimator coverSpin;
    /** 封面像唱片一样旋转：播放开始/继续，暂停时停在当前角度 */
    private void updateCoverSpin(boolean playing) {
        if (coverSmall == null) return;
        if (playing) {
            if (coverSpin == null) {
                coverSpin = android.animation.ObjectAnimator.ofFloat(coverSmall, "rotation", 0f, 360f);
                coverSpin.setDuration(12000L);
                coverSpin.setInterpolator(new android.view.animation.LinearInterpolator());
                coverSpin.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            }
            if (!coverSpin.isStarted()) coverSpin.start();
            else if (coverSpin.isPaused()) coverSpin.resume();
        } else {
            if (coverSpin != null && coverSpin.isRunning()) coverSpin.pause();
        }
    }

    private void updatePlayIcon() {
        if (playBtn == null) return;
        boolean playing = false;
        try { playing = externalControl != null ? externalControl.isPlaying() : (heldPlayer != null && heldPlayer.isPlaying()); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        playBtn.setImageResource(playing ? R.drawable.ic_music_pause : R.drawable.ic_music_play);
        updateCoverSpin(playing);
    }

    private void openPlayer() {
        // 点击悬浮球打开音乐播放器：隐藏悬浮球；若这首歌来自详情页，返回时回到详情页。
        // 用前台 Activity 作为 context 启动（去掉 NEW_TASK），使音乐页入当前栈，finish 后自然回上一页。
        try {
            // 进音乐页时隐藏悬浮球（音乐页 onStart 也会再 hide 一次，保证立即消失）
            hideBubble();
            // 悬浮球只属于音乐：sFromDetailOrigin 持久记录这首歌是否源自视频详情页
            // （detailActive 在详情页 onStop 时已被清掉，不可靠），返回时据此回到详情页。
            if (com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sFromDetailOrigin) {
                com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sLaunchedFromDetail = true;
            }
            android.app.Activity top = com.fongmi.android.tv.App.activity();
            Intent intent = new Intent(appContext, MusicPlayerActivity.class);
            intent.putExtra("from_bubble", true);
            intent.putExtra("url", heldUrl);
            if (heldTitle != null) intent.putExtra("title", heldTitle);
            if (heldArtist != null) intent.putExtra("artist", heldArtist);
            if (heldLrc != null) intent.putExtra("lrc", heldLrc);
            try {
                heldPosition = externalControl != null ? externalControl.getPosition() : (heldPlayer != null ? heldPlayer.getCurrentPosition() : 0);
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            if (heldPosition > 0) intent.putExtra("position", heldPosition);
            if (!android.text.TextUtils.isEmpty(heldCover)) intent.putExtra("cover", heldCover);
            if (!android.text.TextUtils.isEmpty(heldQueueJson)) intent.putExtra("queue_json", heldQueueJson);
            if (!android.text.TextUtils.isEmpty(heldSiteKey)) intent.putExtra("site_key", heldSiteKey);
            if (!android.text.TextUtils.isEmpty(heldFlag)) intent.putExtra("flag", heldFlag);
            if (!android.text.TextUtils.isEmpty(heldCurrentId)) intent.putExtra("current_id", heldCurrentId);
            if (top != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                top.startActivity(intent);
            } else {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                appContext.startActivity(intent);
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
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
                paint.setColor(MusicBubbleManager.get().accentColor);
                canvas.drawArc(oval, -90, 360 * progress, false, paint);
            }
        }
    }
}
