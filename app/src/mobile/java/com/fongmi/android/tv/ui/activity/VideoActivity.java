package com.fongmi.android.tv.ui.activity;


import com.fongmi.android.tv.ui.dialog.DialogThemeHelper;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.content.pm.ActivityInfo;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import android.graphics.drawable.Drawable;
import android.net.TrafficStats;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.format.Formatter;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.C;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.PlayerSeekView;
import androidx.media3.ui.PlayerView;
import androidx.transition.ChangeBounds;
import androidx.transition.TransitionManager;
import androidx.viewbinding.ViewBinding;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.transition.Transition;
import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.DanmakuApi;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.hk.HkDetailBridge;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Danmaku;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Keep;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Sub;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.ActivityVideoBinding;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.event.CastEvent;
import com.fongmi.android.tv.event.PlaySourceUpdateEvent;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.exception.ExtractException;
import com.fongmi.android.tv.impl.CustomTarget;
import com.fongmi.android.tv.model.VideoViewModel;
import com.fongmi.android.tv.playback.PlaybackAction;
import com.fongmi.android.tv.playback.PlaybackIntent;
import com.fongmi.android.tv.playback.PlaybackOrientation;
import com.fongmi.android.tv.playback.PlaybackReset;
import com.fongmi.android.tv.playback.PlaybackResult;
import com.fongmi.android.tv.playback.vod.VodDetailResult;
import com.fongmi.android.tv.playback.vod.VodPlayRequest;
import com.fongmi.android.tv.playback.vod.VodPlaybackController;
import com.fongmi.android.tv.playback.vod.VodPlaybackHost;
import com.fongmi.android.tv.playback.vod.VodPlaybackMedia;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.player.lyrics.LyricsController;
import com.fongmi.android.tv.ui.custom.LyricsOverlayView;
import com.fongmi.android.tv.player.media.PlaySpec;
import com.fongmi.android.tv.service.PlaybackService;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.SpeedSetting;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.adapter.FlagAdapter;
import com.fongmi.android.tv.ui.adapter.QualityAdapter;
import com.fongmi.android.tv.ui.adapter.QuickAdapter;
import com.fongmi.android.tv.ui.base.ViewType;
import com.fongmi.android.tv.ui.custom.CustomKeyDown;
import com.fongmi.android.tv.ui.custom.CustomMovement;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.fongmi.android.tv.ui.dialog.CastDialog;
import com.fongmi.android.tv.ui.dialog.ChapterDialog;
import com.fongmi.android.tv.ui.dialog.ControlDialog;
import com.fongmi.android.tv.ui.dialog.DanmakuDialog;
import com.fongmi.android.tv.ui.dialog.EditionDialog;
import com.fongmi.android.tv.ui.dialog.EpisodeGridDialog;
import com.fongmi.android.tv.ui.dialog.EpisodeListDialog;
import com.fongmi.android.tv.ui.dialog.InfoDialog;
import com.fongmi.android.tv.ui.dialog.ParseDialog;
import com.fongmi.android.tv.ui.dialog.QuickSearchDialog;
import com.fongmi.android.tv.ui.dialog.PlayerEngineDialog;
import com.fongmi.android.tv.ui.dialog.ReceiveDialog;
import com.fongmi.android.tv.ui.dialog.SpeedSettingDialog;
import com.fongmi.android.tv.ui.dialog.TrackDialog;
import com.fongmi.android.tv.utils.Clock;
import com.fongmi.android.tv.utils.FileChooser;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PiP;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Sniffer;
import com.fongmi.android.tv.utils.Timer;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.fongmi.android.tv.utils.Task;
import com.fongmi.android.tv.utils.Traffic;
import com.fongmi.android.tv.utils.UrlUtil;
import com.fongmi.android.tv.utils.Util;
import com.fongmi.android.tv.utils.download.DownloadManager;
import com.google.common.util.concurrent.FluentFuture;
import com.google.common.util.concurrent.ListenableFutureTask;
import com.google.common.util.concurrent.MoreExecutors;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

public class VideoActivity extends PlaybackActivity implements Clock.Callback, CustomKeyDown.Listener, ControlDialog.Listener, ParseDialog.Listener, VodPlaybackHost, FlagAdapter.OnClickListener, EpisodeAdapter.OnClickListener, QualityAdapter.OnClickListener, QuickAdapter.OnClickListener, CastDialog.Listener, InfoDialog.Listener {

    private ActivityVideoBinding mBinding;
    private VideoViewModel mViewModel;
    private VodPlaybackController mVod;
    /** 当前详情 Vod：漫画/小说分流时需要从中取书名与章节列表。 */
    private com.fongmi.android.tv.bean.Vod mCurrentVod;
    /**
     * 已经改道去阅读器的地址。
     * <p>
     * 归因：playback LiveData 是粘性的，observeForever 会在每次
     * 回到详情页（Activity 重建 / service 重就绪）时重放最后一次结果，
     * 若不记录就会反复分流、反复跳阅读器。
     * 这里按完整地址去重：同一集只分流一次；切集 / 切线路时地址变了，自然重新生效。
     */
    private static final java.util.Set<String> mDivertedUrls = new java.util.HashSet<>();
    /**
     * 已经处理过的播放请求（key|flag|id）。
     * <p>
     * 归因：observeForever 在 Activity 重建、service 重就绪、从播放器/
     * 阅读器返回时都会重放最后一次结果；若不记录，
     * 就会反复起播 / 反复跳阅读器，形成循环进入。
     * 放 static 是为了存活 Activity 重建（旋转屏、回收后回来）。
     */
    private static final java.util.Set<String> sConsumedPlayback =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
    private FlagAdapter mFlagAdapter;
    private com.fongmi.android.tv.player.music.MusicBubbleManager.SiblingCallback bubbleSibling = null;
    private com.fongmi.android.tv.player.PlayerManager.OnMusicDetectedListener musicListener = null;
    private volatile boolean musicJumped = false;
    /** 从音乐页返回的交接窗口内抑制详情页自动下一集，避免音乐没播完就切歌 */
    private volatile boolean suppressingAutoNext = false;
    /** 本次 onStart 是否由音乐页返回触发（供延迟任务判断，避免局部变量捕获问题） */
    private volatile boolean returningFromMusic = false;

    private EpisodeAdapter mEpisodeAdapter;
    private QualityAdapter mQualityAdapter;
    private QuickAdapter mQuickAdapter;
    private QuickSearchDialog mQuickSearchDialog;
    private String mQuickSearchKeyword;
    private ViewGroup.LayoutParams mFrameParams;
    private ValueAnimator mAnimator;
    private CustomKeyDown mKeyDown;
    private Clock mClock;
    private PiP mPiP;
    private Runnable mR1;
    private Runnable mR2;
    private Runnable mR3;
    private Runnable mR4;
    private Runnable mShortUiHide;
    /** 短剧控制层（顶栏/侧边栏/底栏）当前是否可见。 */
    private boolean shortControlsVisible = true;
    private History mHistory;
    private boolean fullscreen;
    /** 短剧模式：进页即全屏，详情到达后自动起播（与普通视频同一套播放链，仅省掉详情停留）。 */
    private boolean mShortDramaMode;
    /** 短剧推荐流(feed)模式：抖音式第一层——上下滑切「作品」，点击进入第二层切「集数」。 */
    private boolean mFeedMode;
    /** feed 作品列表 */
    private java.util.List<com.fongmi.android.tv.bean.Vod> mFeedVods = new java.util.ArrayList<>();
    private int mFeedIndex = 0;
    /** E: 短剧 feed 分页状态 */
    private com.fongmi.android.tv.bean.Class mFeedCurrentClass;
    private int mFeedPage = 1;
    private boolean mFeedLoadingMore = false;
    private boolean mFeedNoMore = false;
    /** 当前短剧播放器是否由 feed 第一层（作品流）点击进入：决定返回时回 feed 还是回详情页。 */
    private boolean mPlayerFromFeed = false;
    /** 从短剧播放器返回详情页：详情加载完成后按历史记录续播（集数+进度）。 */
    public static volatile boolean sJustReturnedFromDrama = false;
    /** 从独立短剧播放器返回底部 feed：feed 页 onStart 只重挂共享播放器，不改详情页形态。 */
    public static volatile boolean sJustReturnedToFeed = false;
    /** onStart 时服务未就绪，延迟到 onServiceConnected 再重挂 feed 播放器。 */
    private boolean pendingReattachFeedPlayer = false;
    /**
     * 播放页(短剧/音乐)退出时置位：对应的“返回详情页”开关已关闭，
     * 背后的详情页一旦 onStart 恢复前台就立即 finish 自己，直接回到列表。
     * 一次性消费，避免影响后续新开的详情页。
     */
    public static volatile boolean sFinishDetailOnReturn = false;
    /** 本次详情页要接管上一页仍在播的共享播放器（一次性，消费后置 false）。 */
    private boolean adoptPlaybackOnce = false;
    private boolean stayOnDetailOnce = false;
    /** 返回详情页时识别为短剧：仅用于把视频区加高，不进短剧全屏模式。 */
    private boolean shortDramaShape = false;
    /** 功能栏短剧图标进入的同Activity短剧模式：返回时退出短剧模式回详情页，保活播放器。 */
    private boolean dramaModeFromFunc = false;
    /** 服务未就绪时挂起的接管请求，在 onServiceConnected 补开。 */
    private boolean pendingAdoptOnServiceReady = false;
    // ★ 从短剧返回详情页：不接管共享 player，强制详情页重新从历史进度起播（避免 MPV 接管黑屏）。
    private boolean forceReparseOnReturn = false;
    /** 音乐直达：同短剧进页即全屏，数据走完整详情流程，播放结果识别为音乐后自动跳音乐页。 */
    private boolean mMusicDirect;
    /** 小说直达：本页作为后台保活详情页，前台阅读器由 launchWaitingNovelReader 拉起。 */
    private boolean novelDirect;
    /** 漫画直达：本页作为后台保活详情页，前台漫画阅读器由 launchWaitingComicReader 拉起。 */
    private boolean comicDirect;
    /** 选集直达在 Service 未就绪时挂起，连接完成后再跑（对齐 xingchen 的 deferPlayRequest）。 */
    private boolean mPendingHkDirect;

    /**
     * 播放器是否存活（对齐海阔 8.83 PlayerChooser.hasPlayer）：为 true 时小程序点播放
     * 走 EventBus 原地换源、不新开页面；多实例交叠时只有属主实例的 onDestroy 会清标志。
     */
    public static volatile boolean hasPlayer = false;
    private static volatile VideoActivity sPlayerOwner;
    /** 详情页选集网格列数：固定 4 列，保证每排 4 个且等宽对齐 */
    private static final int EPISODE_SPAN_COUNT = 2;

    /** 超大选集串的进程内停放仓（Intent 只带 ref，避免 Binder 事务超限）。 */
    private static final int HK_EPISODES_INLINE_MAX = 100_000;
    private static final java.util.concurrent.atomic.AtomicInteger HK_EPISODES_SEQ = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.Map<String, String> HK_EPISODES_STORE =
            java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, String>(8, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 4;
                }
            });

    private static void parkHkEpisodes(String ref, String json) {
        HK_EPISODES_STORE.put(ref, json);
    }

    // ===== 短剧专用播放 UI（抖音式竖屏播放器）=====

    /** 短剧 UI 根层；非短剧模式恒为 null，所有短剧逻辑以它为开关。 */
    private View mShortUi;
    /** 进入画中画前短剧 UI 是否可见，退出画中画时据此恢复，避免详情页错叠短剧层。 */
    private boolean shortUiVisibleBeforePip;
    private View mSdBottom;
    private android.widget.ImageView mSdPrev;
    private android.widget.ImageView mSdNext;
    private TextView mSdPrevLabel;
    private TextView mSdNextLabel;
    private TextView mSdTitle;
    private TextView mSdEpisode;
    /** 详情页播放层内嵌歌词 */
    private LyricsController detailLyrics;
    private final android.os.Handler detailLyricsHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable detailLyricsTask = this::tickDetailLyrics;
    /** 当前封面图加载目标：换图/销毁时先 clear 再释放，避免 Glide 回调写旧封面。 */
    private CustomTarget<Drawable> mArtworkTarget;
    private TextView mSdSpeed;
    private TextView mSdEpisodes;
    private TextView mSdCategory;
    private TextView mSdChangeSource;
    /** 当前站点的分类列表（HomeActivity 进入时传入，供短剧内切换分类） */
    private java.util.List<com.fongmi.android.tv.bean.Class> mSdClasses = new java.util.ArrayList<>();
    private View mSdShare;
    private TextView mSdPlayHint;
    private android.widget.SeekBar mSdProgress;
    private View mSdKeep;
    private View mSdLock;
    private android.widget.ImageView mSdKeepIcon;
    private android.widget.ImageView mSdLockIcon;
    private TextView mSdDesc;
    private View mSdDescBtn;
    private TextView mSdResolution;
    private android.widget.LinearLayout mSdRow1;
    private android.widget.LinearLayout mSdRow2;
    private TextView mSdTimeCur;
    private TextView mSdTimeTotal;
    private View mSdQualityBtn;
    private View mSdFlagBtn;
    /** 短剧右侧功能栏（投屏/倍速/清晰度/追剧/分享/锁定/更多），5秒自动隐藏、双击呼出。 */
    private View mSdRail;
    private View mSdSpeedBtn;
    private android.view.ViewGroup mSdLyricSlot;
    /** 相邻集预览层已加载的封面 URL，同一 URL 不重复请求 Glide（避免切集白闪）。 */
    private String mSdPreviewPicUrl;
    /** 短剧倍速档位：1.0 → 1.5 → 2.0 → 1.0。 */
    private static final float[] SD_SPEEDS = {1.0f, 1.5f, 2.0f};
    /** 短剧单集时长上限：短剧单集普遍 1~3 分钟，放宽到 8 分钟以覆盖横屏短剧。 */
    private static final long SHORT_DRAMA_MAX_EPISODE_MS = 8 * 60 * 1000L;
    /** 横屏短片要判成短剧，至少要有这么多集（防预告片/花絮被误套短剧 UI）。 */
    private int mSdSpeedIndex;
    private boolean useParse;
    private boolean rotate;
    private final java.text.SimpleDateFormat mOsdClock = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault());
    private long mOsdRxBytes;
    private long mOsdRxTime;
    private String mOsdSpeed = "0 B/s";

    public static void push(FragmentActivity activity, String text) {
        Uri uri = UrlUtil.uri(text);
        if (FileChooser.isValid(activity, uri)) file(activity, FileChooser.getPathFromUri(uri));
        else if (com.fongmi.android.tv.utils.MusicFormat.isMusic(Sniffer.getUrl(text))) {
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.start(activity, Sniffer.getUrl(text));
            return;
        }
        else start(activity, Sniffer.getUrl(text));
    }

    public static void file(FragmentActivity activity, String path) {
        if (TextUtils.isEmpty(path)) return;
        // 音乐格式：路由到音乐播放器（不进视频播放器）
        if (com.fongmi.android.tv.utils.MusicFormat.isMusic(path)) {
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.start(activity, path);
            return;
        }
        String name = new File(path).getName();
        start(activity, SiteApi.PUSH, "file://" + path, name);
    }

    /** Compatibility overload for dialogs/callers that still pass a Uri. */
    public static void file(FragmentActivity activity, Uri fileUri) {
        if (fileUri == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (com.fongmi.android.tv.utils.MusicFormat.isMusic(fileUri)) {
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.start(activity, fileUri.toString());
            return;
        }
        start(activity, SiteApi.PUSH, fileUri.toString(), FileUtil.getDisplayName(fileUri));
    }

    public static void cast(Activity activity, History history) {
        start(activity, history.getSiteKey(), history.getVodId(), history.getVodName(), history.getVodPic());
    }

    public static void collect(Activity activity, String key, String id, String name, String pic) {
        start(activity, key, id, name, pic, null, true);
    }

    public static void collect(Activity activity, String key, String id, String name, String pic, String wallPic) {
        start(activity, key, id, name, pic, null, true);
    }

    public static void start(Activity activity, String url) {
        start(activity, SiteApi.PUSH, url, url);
    }

    public static void start(Activity activity, String key, String id, String name) {
        start(activity, key, id, name, null);
    }

    public static void start(Activity activity, String key, String id, String name, String pic) {
        start(activity, key, id, name, pic, null);
    }

    public static void start(Activity activity, String key, String id, String name, String pic, String mark) {
        start(activity, key, id, name, pic, mark, false);
    }

    public static void start(Activity activity, String key, String id, String name, String pic, String mark, boolean collect) {
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("collect", collect);
        intent.putExtra("mark", mark);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        activity.startActivity(intent);
    }

    /** 短剧入口：进播放器后直接全屏播放（不闪详情页），识别规则见 ShortDramaHelper。 */
    public static void startShortDrama(Activity activity, String key, String id, String name, String pic) {
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        intent.putExtra("short_drama", true);
        // 保活型直达短剧：返回时退出短剧模式回本页详情页，保活播放器、不新开详情页
        intent.putExtra("short_drama_keep_alive", true);
        activity.startActivity(intent);
    }

    /**
     * 短剧推荐流(feed)入口：抖音式第一层。
     * 上下滑切「作品」（自动播放每个作品第一集），点击进入第二层 DramaPlayerActivity 切「集数」。
     */
    public static void startShortDramaFeed(Activity activity, String key, java.util.List<com.fongmi.android.tv.bean.Vod> vods) {
        startShortDramaFeed(activity, key, vods, "");
    }
    public static void startShortDramaFeed(Activity activity, String key, java.util.List<com.fongmi.android.tv.bean.Vod> vods, String className) {
        startShortDramaFeed(activity, key, vods, className, null);
    }
    public static void startShortDramaFeed(Activity activity, String key, java.util.List<com.fongmi.android.tv.bean.Vod> vods, String className, java.util.List<com.fongmi.android.tv.bean.Class> classes) {
        if (activity == null || vods == null || vods.isEmpty()) return;
        Intent intent = new Intent(activity, VideoActivity.class);
        com.fongmi.android.tv.bean.Vod first = vods.get(0);
        intent.putExtra("name", first.getName());
        intent.putExtra("pic", first.getPic());
        intent.putExtra("key", key);
        intent.putExtra("id", first.getId());
        intent.putExtra("short_drama", true);
        intent.putExtra("short_drama_feed", true);
        if (className != null) intent.putExtra("sd_class_name", className);
        if (classes != null) intent.putExtra("sd_classes", new com.google.gson.Gson().toJson(classes));
        try {
            intent.putExtra("feed_vods", new com.google.gson.Gson().toJson(vods));
        } catch (Throwable ignored) {
            com.fongmi.android.tv.utils.SilentCatch.on(ignored);
        }
        activity.startActivity(intent);
    }

    /**
     * 小说直达（与音乐同构）：分类页点小说条目时启动本详情页，本页在 initView 早期
     * 同步拉起前台小说阅读器（用户立即看到阅读页，不闪详情页），自己留在后台走完整详情流程。
     * 返回时阅读器 finish 自然回到本详情页（栈回退），不新开详情页。
     */
    public static void startNovelDirect(Activity activity, String key, String id, String name, String pic) {
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        intent.putExtra("novel_direct", true);
        intent.putExtra("novel_bg_launch", true);
        activity.startActivity(intent);
    }

    /**
     * 漫画直达（与小说同构）：分类页点漫画条目时启动本详情页，本页在 checkId 早期
     * 同步拉起前台漫画阅读器（用户立即看到漫画页，不闪详情页），自己留在后台走完整详情流程。
     * 返回时阅读器 finish 自然回到本详情页（栈回退），不新开详情页。
     */
    public static void startComicDirect(Activity activity, String key, String id, String name, String pic) {
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        intent.putExtra("comic_direct", true);
        intent.putExtra("comic_bg_launch", true);
        activity.startActivity(intent);
    }

    /**
     * 「返回详情页」开关关闭时统一调用：直接清栈回到分类页（HomeActivity），
     * 不经过、不闪现中间的视频详情页。
     *
     * <p>用 CLEAR_TOP|SINGLE_TOP 把栈中已有的 HomeActivity 拉回前台并清掉其上所有
     * 详情页/阅读器/播放器实例；HomeActivity 是 singleTop，不会重建。
     * 这比"置静态标志让详情页 onStart 自杀"可靠：不依赖各页面返回键路径和生命周期时序，
     * 也避免了标志残留导致"第一次有详情页、后面没有"的错乱。
     */
    public static void backToHomeCategory(android.content.Context context) {
        if (context == null) return;
        try {
            com.fongmi.android.tv.utils.HandoffLog.log("backToHomeCategory CALLED context=%s", context.getClass().getSimpleName());
            Intent intent = new Intent(context, HomeActivity.class);
            // CLEAR_TOP|SINGLE_TOP：把 HomeActivity 之上的详情页/覆盖层全部清掉，
            // 同时因为 HomeActivity 是 singleTop 且已在栈底，系统只调 onNewIntent 而不重建，
            // 分类页保留原状态、不刷新。（CLEAR_TASK|NEW_TASK 会销毁重建 → 出现"刷新一下才出来"）
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            context.startActivity(intent);
            if (context instanceof android.app.Activity) {
                ((android.app.Activity) context).overridePendingTransition(0, 0);
            }
            com.fongmi.android.tv.utils.HandoffLog.log("backToHomeCategory DONE");
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 从独立短剧播放器返回：只打开详情页，不自动进入短剧全屏播放。 */
    public static void startDramaDetail(Activity activity, String key, String id, String name, String pic) {
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        intent.putExtra("drama_return_detail", true);
        activity.startActivity(intent);
    }

    /**
     * 音乐入口分流：与短剧同构——进入 VideoActivity 走完整详情流程（数据层拿 flag/选集），
     * UI 层按短剧方式进页即全屏、不停留详情页；播放结果由已有的 onMusicDetectedListener
     * 识别为音乐后自动切音乐播放器（带队列/歌词/封面/进度，退出自然返回本页）。
     * 这样每首都用 siteKey+flag 解析、歌词进 LyricsCache，彻底解决直达页无 flag 的问题。
     */
    public static void startMusic(Activity activity, String key, String id, String name, String pic) {
        // 告知播放器：本次播放结果强制按音乐处理（直链无扩展名也能触发 onMusicDetected）
        try { com.fongmi.android.tv.player.PlayerManager.setForceMusicOnce(true); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        intent.putExtra("music_direct", true);
        activity.startActivity(intent);
    }

    /**
     * 音乐「前台直达 + 后台详情」入口：
     * 分类页点音乐时调用。详情页带 music_bg_launch 标记启动，它在 checkId() 早期先把音乐页拉到
     * 前台（用户立即看到播放页，不闪详情页），自己留在后台走完整详情流程解析并起播共享播放器；
     * 起播后由 onMusicDetectedListener 把数据推给前台音乐页复用同一路 ExoPlayer。
     * 返回时音乐页 finish 回到后台这个详情页，走 sJustReturnedToDetail 无缝接管，不新开详情页。
     */
    public static void startMusicBackground(Activity activity, String key, String id, String name, String pic) {
        try { com.fongmi.android.tv.player.PlayerManager.setForceMusicOnce(true); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 只启动详情页；它在 checkId() 最早期会先把音乐页拉到前台(显示标题/封面 loading)，
        // 自己留在后台解析并起播共享播放器。返回时音乐页 finish 自然回到这个后台详情页，
        // 走 sJustReturnedToDetail 无缝接管，不新开详情页。
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        intent.putExtra("music_direct", true);
        intent.putExtra("music_bg_launch", true);
        activity.startActivity(intent);
    }

    /**
     * 详情页在后台解析期间，先把音乐页拉到前台显示"标题/封面 + loading"。
     * 音乐页带 music_wait_detail=true，不自己解析；等本页起播后 onMusicDetectedListener
     * 会调 openMusicWithUrl → MusicPlayerActivity.start 把数据带给这个已存在的实例复用共享播放器。
     */
    private void launchWaitingMusicPlayer() {
        String name = getIntent().getStringExtra("name");
        String pic = getIntent().getStringExtra("pic");
        String key = getIntent().getStringExtra("key");
        String id = getIntent().getStringExtra("id");
        com.fongmi.android.tv.ui.activity.MusicPlayerActivity.startWaitingDetail(this, key, id, name, pic);
    }

    /** 小说直达：同步拉起前台阅读器；阅读器自己后台拉详情，本页留在栈里供返回。 */
    private void launchWaitingNovelReader() {
        String name = getIntent().getStringExtra("name");
        String pic = getIntent().getStringExtra("pic");
        String key = getIntent().getStringExtra("key");
        String id = getIntent().getStringExtra("id");
        com.fongmi.android.tv.utils.NovelDirectLauncher.launch(this, key, id, name, pic);
    }

    /** 漫画直达：同步拉起前台漫画阅读器；阅读器自己后台拉章节图片，本页留在栈里供返回。 */
    private void launchWaitingComicReader() {
        String name = getIntent().getStringExtra("name");
        String pic = getIntent().getStringExtra("pic");
        String key = getIntent().getStringExtra("key");
        String id = getIntent().getStringExtra("id");
        com.fongmi.android.tv.utils.ComicDirectLauncher.launch(this, key, id, name, pic);
    }

    /** 海阔短剧入口：点条目直接进短剧播放器（进页全屏播放）。 */
    public static void startHkShortDrama(Activity activity, String ruleTitle, String itemUrl, String name, String pic) {
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("key", HkDetailBridge.siteKey(ruleTitle));
        intent.putExtra("id", itemUrl);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("hk_rule", ruleTitle);
        intent.putExtra("hk_item_url", itemUrl);
        intent.putExtra("short_drama", true);
        activity.startActivity(intent);
    }
    /** 海阔分支入口：单页点条目打开详情页（key 命名空间 hk_&lt;规则名&gt;）。 */
    public static void startHk(Activity activity, String ruleTitle, String itemUrl, String name, String pic) {
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("key", HkDetailBridge.siteKey(ruleTitle));
        intent.putExtra("id", itemUrl);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("hk_rule", ruleTitle);
        intent.putExtra("hk_item_url", itemUrl);
        activity.startActivity(intent);
    }

    /** 从 Intent/当前引擎补规则名，避免 ruleTitle 为空时生成 hk_ 空 key 导致播放器无法解析。 */
    private static String normalizeHkRule(Activity activity, String ruleTitle) {
        if (!android.text.TextUtils.isEmpty(ruleTitle)) return ruleTitle;
        try {
            Intent in = activity == null ? null : activity.getIntent();
            String fromIntent = in == null ? "" : in.getStringExtra("hk_rule");
            if (!android.text.TextUtils.isEmpty(fromIntent)) return fromIntent;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try {
            String last = com.github.catvod.utils.Prefers.getString("hk_last_router_title", "");
            if (!android.text.TextUtils.isEmpty(last)) return last;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        return "";
    }

    /**
     * 把当前详情页已解析好的选集（mFlagAdapter）打包成 playHkDirect 需要的 JSON：
     * {"flags":[{"name":线路名,"episodes":[{"name":集名,"url":集URL},...]},...]}
     * 小程序进短剧时带上它，短剧页即可走与「点选集」相同的直达起播链路，避免重新拉详情失败黑屏。
     */
    private String buildCurrentHkEpisodesJson() {
        try {
            if (mFlagAdapter == null) return "";
            java.util.List<Flag> flags = mFlagAdapter.getItems();
            if (flags == null || flags.isEmpty()) return "";
            org.json.JSONObject root = new org.json.JSONObject();
            org.json.JSONArray flagsArr = new org.json.JSONArray();
            for (Flag f : flags) {
                if (f == null || f.getEpisodes() == null || f.getEpisodes().isEmpty()) continue;
                org.json.JSONObject fo = new org.json.JSONObject();
                fo.put("name", f.getFlag() == null ? "默认" : f.getFlag());
                org.json.JSONArray epsArr = new org.json.JSONArray();
                for (com.fongmi.android.tv.bean.Episode e : f.getEpisodes()) {
                    if (e == null) continue;
                    String url = e.getUrl();
                    if (url == null || url.isEmpty()) continue;
                    org.json.JSONObject eo = new org.json.JSONObject();
                    eo.put("name", e.getName() == null ? "" : e.getName());
                    eo.put("url", url);
                    epsArr.put(eo);
                }
                if (epsArr.length() == 0) continue;
                fo.put("episodes", epsArr);
                flagsArr.put(fo);
            }
            if (flagsArr.length() == 0) return "";
            root.put("flags", flagsArr);
            return root.toString();
        } catch (Throwable t) {
            com.fongmi.android.tv.utils.SilentCatch.on(t);
            return "";
        }
    }

    /** 海阔选集直达播放：跳过详情页，播放链走 SiteApi.playerContent 的 hk_ 拦截。 */
    public static void startHkPlay(Activity activity, String ruleTitle, String lineName, String episodeUrl, String episodeName, String name, String pic) {
        startHkPlay(activity, ruleTitle, lineName, episodeUrl, episodeName, name, pic, "", 0);
    }

    public static void startHkPlay(Activity activity, String ruleTitle, String lineName, String episodeUrl, String episodeName, String name, String pic, String episodesJson, int selIdx) {
        startHkPlay(activity, ruleTitle, lineName, episodeUrl, episodeName, name, pic, episodesJson, selIdx, false);
    }

    /** 海阔选集直达播放，额外带短剧模式标记。 */
    public static void startHkPlay(Activity activity, String ruleTitle, String lineName, String episodeUrl, String episodeName, String name, String pic, String episodesJson, int selIdx, boolean shortDrama) {
        ruleTitle = normalizeHkRule(activity, ruleTitle);
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("key", HkDetailBridge.siteKey(ruleTitle));
        intent.putExtra("id", episodeUrl);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("hk_rule", ruleTitle);
        intent.putExtra("hk_line", lineName);
        intent.putExtra("hk_episode", episodeName);
        intent.putExtra("hk_direct_play", true);
        intent.putExtra("short_drama", shortDrama);
        // 选集串过大会把 startActivity 的 Binder 事务撑爆：大的先停进程内仓、Intent 只带凭据。
        if (episodesJson != null && episodesJson.length() > HK_EPISODES_INLINE_MAX) {
            String ref = "e" + HK_EPISODES_SEQ.incrementAndGet();
            parkHkEpisodes(ref, episodesJson);
            intent.putExtra("hk_episodes", "");
            intent.putExtra("hk_episodes_ref", ref);
        } else {
            intent.putExtra("hk_episodes", episodesJson == null ? "" : episodesJson);
        }
        intent.putExtra("hk_episode_idx", selIdx);
        // 播放器已存活：原地换源，不新开页面（对齐海阔 8.83 PlayerChooser.hasPlayer）
        if (hasPlayer) {
            PlaySourceUpdateEvent.post(activity, intent);
            return;
        }
        activity.startActivity(intent);
    }

    private String getName() {
        return Objects.toString(getIntent().getStringExtra("name"), "");
    }

    /** 小说详情页封面覆盖层：盖住播放器 loading，只显示封面（小说不是视频，不起播）。 */
    private android.widget.ImageView coverMarkersView;

    /** novelDirect 详情页：在视频区加一张封面 ImageView 盖住播放器，并隐藏播放控件/loading。 */
    private void setupNovelDirectCover() {
        if (mBinding == null || mBinding.video == null) return;
        mBinding.video.post(() -> {
            if (isFinishing() || mBinding == null || mBinding.video == null) return;
            try {
                // 隐藏播放器与其控件层，避免 spinner / 0KB/s / 控制条透出
                if (mBinding.player != null) mBinding.player.setVisibility(android.view.View.GONE);
                if (mBinding.video.findViewById(com.fongmi.android.tv.R.id.widget) != null) mBinding.video.findViewById(com.fongmi.android.tv.R.id.widget).setVisibility(android.view.View.GONE);
                if (mBinding.video.findViewById(com.fongmi.android.tv.R.id.control) != null) mBinding.video.findViewById(com.fongmi.android.tv.R.id.control).setVisibility(android.view.View.GONE);
                if (mBinding.osd != null) mBinding.osd.setVisibility(android.view.View.GONE);
                // 加封面 ImageView 覆盖整个 video 容器
                if (coverMarkersView == null) {
                    coverMarkersView = new android.widget.ImageView(this);
                    coverMarkersView.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                    coverMarkersView.setBackgroundColor(0xFF000000);
                    android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT);
                    mBinding.video.addView(coverMarkersView, lp);
                }
                String pic = getPic();
                if (!android.text.TextUtils.isEmpty(pic)) {
                    com.bumptech.glide.Glide.with(this).load(pic).into(coverMarkersView);
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }

    private String getPic() {
        return Objects.toString(getIntent().getStringExtra("pic"), "");
    }

    private String getMark() {
        return Objects.toString(getIntent().getStringExtra("mark"), "");
    }

    private String getKey() {
        return Objects.toString(getIntent().getStringExtra("key"), "");
    }

    private String getId() {
        return Objects.toString(getIntent().getStringExtra("id"), "");
    }

    private boolean isSameVideo(Intent intent) {
        String key = Objects.toString(intent.getStringExtra("key"), "");
        String id = Objects.toString(intent.getStringExtra("id"), "");
        return TextUtils.equals(key, getKey()) && TextUtils.equals(id, getId());
    }

    @Override
    public String getHistoryKey() {
        return getKey().concat(AppDatabase.SYMBOL).concat(getId()).concat(AppDatabase.SYMBOL) + VodConfig.getCid();
    }

    private Site getSite() {
        return VodConfig.get().getSite(getKey());
    }

    private int getScale() {
        return mHistory != null && mHistory.getScale() != -1 ? mHistory.getScale() : PlayerSetting.getScale();
    }

    private void setScale(int scale) {
        mVod.setScale(scale);
        mBinding.player.setResizeMode(scale);
        mBinding.control.action.scale.setText(ResUtil.getStringArray(R.array.select_scale)[scale]);
    }

    @Override
    public boolean isFromCollect() {
        return getIntent().getBooleanExtra("collect", false);
    }

    private boolean isAutoRotate() {
        return Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
    }

    private boolean isLand() {
        return mBinding.getRoot().getTag().equals("land");
    }

    private boolean isPort() {
        return mBinding.getRoot().getTag().equals("port");
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityVideoBinding.inflate(getLayoutInflater());
    }

    /** 详情卡片与线路胶囊同受「胶囊背景」设置控制：同源底色/描边/圆角，
        切换设置后 RefreshEvent.theme() 重建 Activity 即自动刷新。 */
    private void applyCardSurface() {
        int normal = com.fongmi.android.tv.ui.dialog.ChipThemeHelper.cardColor();
        int stroke = com.fongmi.android.tv.ui.dialog.ChipThemeHelper.cardStroke();
        int px = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        mBinding.hero.setCardBackgroundColor(normal);
        mBinding.hero.setStrokeColor(stroke);
        mBinding.hero.setStrokeWidth(px);
        mBinding.funcBar.setBackground(com.fongmi.android.tv.ui.dialog.ChipThemeHelper.background(this, 16f));
        // 剧名下的站点胶囊（影探sv2 | APP）：背景与线路胶囊同源（胶囊底色+描边），
        // 文字用当前弹窗强调色，不再写死 ?attr/colorSurface 白底。
        if (mBinding.siteChip != null && mBinding.siteChip.getBackground() != null) {
            android.graphics.drawable.GradientDrawable siteBg = new android.graphics.drawable.GradientDrawable();
            siteBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            siteBg.setCornerRadius(20 * getResources().getDisplayMetrics().density);
            siteBg.setColor(normal);
            siteBg.setStroke(px, stroke);
            mBinding.siteChip.setBackground(siteBg);
        }
        setTextColorIfFound(R.id.site, com.fongmi.android.tv.ui.dialog.DialogThemeHelper.accent(this));
        // 文字/图标色由「胶囊文字色」统一控制（跟随档/自定义档/各胶囊档各自取色），
        // 保证详情页卡片与功能栏文字跟线路胶囊同源，不再写死深/白。
        int chipText = com.fongmi.android.tv.ui.dialog.ChipThemeHelper.textNormal(this);
        tintFuncBar(mBinding.funcBar, chipText, chipText);
        setTextColorIfFound(R.id.name, chipText);
        setTextColorIfFound(R.id.remark, chipText);
        setTextColorIfFound(R.id.other, chipText);
        setTextColorIfFound(R.id.director, chipText);
        setTextColorIfFound(R.id.actor, chipText);
        setTextColorIfFound(R.id.content, chipText);
    }

    /** 递归给功能栏的图标与文字染色（浅底深、深底白）；图标用 colorFilter 统一着色。 */
    /** funcBar 图标颜色：与胶囊文字色同源，切收藏/弹幕图标后重新染色用。 */
    private int funcIconColor() {
        return com.fongmi.android.tv.ui.dialog.ChipThemeHelper.textNormal(this);
    }

    private void tintFuncBar(View v, int iconColor, int textColor) {
        if (v == null) return;
        if (v instanceof android.widget.ImageView) {
            ((android.widget.ImageView) v).setColorFilter(iconColor, android.graphics.PorterDuff.Mode.SRC_IN);
        } else if (v instanceof android.widget.TextView) {
            ((android.widget.TextView) v).setTextColor(textColor);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) tintFuncBar(g.getChildAt(i), iconColor, textColor);
        }
    }

    private void setTextColorIfFound(int id, int color) {
        View v = findViewById(id);
        if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setTextColor(color);
    }

    @Override
    protected PlaybackService.NavigationCallback getNavigationCallback() {
        return mNavigationCallback;
    }

    @Override
    protected PlayerView getPlayerView() {
        return mBinding.player;
    }

    @Override
    protected PlayerSeekView getSeekView() {
        return mBinding.control.seek;
    }

    @Override
    protected void onServiceConnected() {
        mVod.onPlaybackServiceReady();
        checkLand();
        // 音乐入口以普通竖屏详情页中转（检测出音乐后自动跳播放页），不进全屏。
        if (mShortDramaMode && !isFullscreen() && !stayOnDetailOnce) enterFullscreen();
        // onCreate 阶段 player 可能还没建，预下配置要到服务就绪后再落一次
        applyShortDramaPreload();
        if (mPendingHkDirect) {
            mPendingHkDirect = false;
            playHkDirect();
        }
        // 返回底部 feed 时服务才连上：补做播放器重挂，避免 feed 停在暂停态。
        if (pendingReattachFeedPlayer) {
            pendingReattachFeedPlayer = false;
            try {
                if (mFeedMode && player() != null && player().hasPlaySpec()) {
                    syncPlayerView(player().getPlayer());
                    setStop(false);
                    hideProgress();
                    if (!player().isPlaying()) player().play();
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        // 从短剧播放器返回：onStart 时服务可能还没连上，到这里补开接管开关，
        // 否则 shouldAdoptPlaybackSession() 会因 service()==null 直接返回 false，退回重新起播。
        if (pendingAdoptOnServiceReady) {
            pendingAdoptOnServiceReady = false;
            try {
                if (service() != null && player() != null && player().hasPlaySpec()
                        && (com.fongmi.android.tv.service.PlaybackService.isHandingOffToDetail()
                            || (player().getKey() != null && player().getKey().equals(getHistoryKey())))) {
                    adoptPlaybackOnce = true;
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
    }

    /** 播放器已存活时的原地换源：收到小程序播放请求就直接在本实例重跑播放链。 */
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlaySourceUpdated(PlaySourceUpdateEvent event) {
        if (isFinishing() || isDestroyed()) return;
        Intent intent = event == null ? null : event.intent();
        if (intent == null) return;
        if (!TextUtils.equals(intent.getStringExtra("id"), getIntent().getStringExtra("id"))) {
            saveHistory(true);
            mVod.reset();
        }
        setIntent(intent);
        updateNavigationKey();
        checkControl();
        setOrient();
        checkId();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (TextUtils.isEmpty(intent.getStringExtra("id")) || isSameVideo(intent)) return;
        mBinding.swipeLayout.setRefreshing(true);
        saveHistory(true);
        mVod.reset();
        setIntent(intent);
        updateNavigationKey();
        checkControl();
        setOrient();
        checkId();
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        super.initView(savedInstanceState);
        ViewCompat.setOnApplyWindowInsetsListener(mBinding.getRoot(), (v, insets) -> setStatusBar(insets));
        mKeyDown = CustomKeyDown.create(this, mBinding.player);
        mFrameParams = mBinding.video.getLayoutParams();
        // 详情页播放层内嵌歌词：卡拉OK两行模式（与音乐播放器三行样式区分）
        try {
            mBinding.detailLyrics.setTwoLineMode(true);
            detailLyrics = new LyricsController(mBinding.detailLyrics);
        } catch (Throwable ignored) { detailLyrics = null; }
        mBinding.progressLayout.showProgress();
        mBinding.swipeLayout.setEnabled(false);
        mClock = Clock.create();
        mR1 = this::hideControl;
        mR2 = this::setTraffic;
        mR3 = this::setOrient;
        mR4 = this::showEmpty;
        mShortUiHide = this::hideShortControls;
        mPiP = new PiP();
        checkDanmakuImg();
        setRecyclerView();
        setVideoView();
        applyCardSurface();
        setViewModel();
        showProgress();
        setAnimator();
        checkId();
    }

    @Override
    @SuppressLint("ClickableViewAccessibility")
    protected void initEvent() {
        mBinding.name.setOnClickListener(view -> onName());
        mBinding.name.setSelected(true);
        mBinding.download.setOnClickListener(view -> onDownload());
        mBinding.more.setOnClickListener(view -> onMore());
        mBinding.actor.setOnClickListener(view -> onActor());
        mBinding.content.setOnClickListener(view -> onContent());
        mBinding.remark.setOnClickListener(view -> mBinding.remark.setMaxLines(mBinding.remark.getMaxLines() == 1 ? Integer.MAX_VALUE : 1));
        mBinding.reverse.setOnClickListener(view -> onReverse());
        mBinding.director.setOnClickListener(view -> onDirector());
        mBinding.name.setOnLongClickListener(view -> onChange());
        mBinding.content.setOnLongClickListener(view -> onCopy());
        mBinding.control.back.setOnClickListener(view -> onBack());
        mBinding.cast.setOnClickListener(view -> onCast());
        mBinding.funcAudio.setTag("1");
        mBinding.funcAudio.setOnClickListener(view -> onAudio());
        mBinding.funcRotate.setOnClickListener(view -> onRotate());
        mBinding.info.setOnClickListener(view -> onInfo());
        mBinding.keep.setOnClickListener(view -> onKeep());
        mBinding.control.play.setOnClickListener(view -> checkPlay());
        mBinding.control.next.setOnClickListener(view -> checkNext());
        mBinding.control.prev.setOnClickListener(view -> checkPrev());
        mBinding.setting.setOnClickListener(view -> onSetting());
        mBinding.control.title.setOnLongClickListener(view -> onChange());
        mBinding.control.title.setSelected(true);
        mBinding.control.right.lock.setOnClickListener(view -> onLock());
        mBinding.control.right.rotate.setOnClickListener(view -> onRotate());
        mBinding.danmakuToggle.setOnClickListener(view -> onDanmakuShow());
        mBinding.control.action.text.setOnClickListener(this::onTrack);
        mBinding.control.action.audio.setOnClickListener(this::onTrack);
        mBinding.control.action.video.setOnClickListener(this::onTrack);
        mBinding.control.action.scale.setOnClickListener(view -> onScale());
        mBinding.control.action.speed.setOnClickListener(view -> onSpeed());
        mBinding.control.action.reset.setOnClickListener(view -> onReset());
        mBinding.control.action.replay.setOnClickListener(view -> onReplay());
        mBinding.control.action.parse.setOnClickListener(view -> onParse());
        mBinding.control.action.player.setOnClickListener(view -> onPlayer());
        mBinding.control.action.decode.setOnClickListener(view -> onDecode());
        mBinding.control.action.ending.setOnClickListener(view -> onEnding());
        mBinding.control.action.repeat.setOnClickListener(view -> onRepeat());
        mBinding.control.action.opening.setOnClickListener(view -> onOpening());
        mBinding.control.action.danmaku.setOnClickListener(view -> onDanmaku());
        mBinding.control.action.edition.setOnClickListener(view -> onEdition());
        mBinding.control.action.chapter.setOnClickListener(view -> onChapter());
        mBinding.control.action.episodes.setOnClickListener(view -> onEpisodes());
        mBinding.control.action.speed.setOnLongClickListener(view -> onSpeedLong());
        mBinding.control.action.ending.setOnLongClickListener(view -> onEndingReset());
        mBinding.control.action.opening.setOnLongClickListener(view -> onOpeningReset());
        mBinding.video.setOnTouchListener((view, event) -> mKeyDown.onTouchEvent(event));
        mBinding.control.action.getRoot().setOnTouchListener(this::onActionTouch);
        mBinding.swipeLayout.setOnRefreshListener(this::onSwipeRefresh);
    }

    private WindowInsetsCompat setStatusBar(WindowInsetsCompat insets) {
        int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
        ViewGroup.LayoutParams lp = mBinding.statusBar.getLayoutParams();
        lp.height = top;
        mBinding.statusBar.setLayoutParams(lp);
        return insets;
    }

    private void setRecyclerView() {
        mBinding.flag.setHasFixedSize(true);
        mBinding.flag.setItemAnimator(null);
        mBinding.flag.addItemDecoration(new SpaceItemDecoration(8));
        mBinding.flag.setAdapter(mFlagAdapter = new FlagAdapter(this).detailMode());
        mBinding.quick.setAdapter(mQuickAdapter = new QuickAdapter(this));
        // 选集：Flexbox 自动换行 + 胶囊等宽对齐（每行列数随屏宽/胶囊宽自动算，不写死）
        mBinding.episode.setHasFixedSize(false);
        mBinding.episode.setItemAnimator(null);
        com.google.android.flexbox.FlexboxLayoutManager episodeLm = new com.google.android.flexbox.FlexboxLayoutManager(this, com.google.android.flexbox.FlexDirection.ROW);
        episodeLm.setFlexWrap(com.google.android.flexbox.FlexWrap.WRAP);
        // 不用 SPACE_AROUND：它会把不满的末行也分散到左中右。
        // 改用「胶囊宽度精确铺满满行」，满行左右对齐，末行自然靠左不分散。
        mBinding.episode.setLayoutManager(episodeLm);
        mBinding.episode.setAdapter(mEpisodeAdapter = new EpisodeAdapter(this, ViewType.GRID).detailMode().autoWidth());
        mBinding.quality.setHasFixedSize(true);
        mBinding.quality.setItemAnimator(null);
        mBinding.quality.addItemDecoration(new SpaceItemDecoration(8));
        mBinding.quality.setAdapter(mQualityAdapter = new QualityAdapter(this).detailMode());
    }

    private void setVideoView() {
        PlayerEngineDialog.setText(mBinding.control.action.player);
        mBinding.control.action.danmaku.setVisibility(DanmakuSetting.isLoad() ? View.VISIBLE : View.GONE);
        mBinding.video.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> mPiP.update(this, view));
    }

    private void setVideoView(boolean isInPictureInPictureMode) {
        if (isInPictureInPictureMode) {
            mBinding.osd.setVisibility(View.GONE);
            mBinding.video.setLayoutParams(new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT));
        } else {
            mBinding.video.setLayoutParams(mFrameParams);
        }
    }

    private void setAnimator() {
        mAnimator = new ValueAnimator();
        mAnimator.setInterpolator(new DecelerateInterpolator());
        mAnimator.addUpdateListener(animation -> {
            if (isLand() || isFullscreen() || isInPictureInPictureMode()) return;
            mFrameParams.height = (int) animation.getAnimatedValue();
            mBinding.video.setLayoutParams(mFrameParams);
        });
    }

    private void setPlaybackMode() {
        PlaybackAction.setPlaybackMode(player(), mBinding.control.action.player, mBinding.control.action.decode);
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(VideoViewModel.class);
        mVod = mViewModel.createPlaybackController(this);
        observeWhenServiceReady(mViewModel.getDetail(), this::onDetailObserved);
        observeWhenServiceReady(mViewModel.getSearch(), this::onSearchObserved);
        observeWhenServiceReady(mViewModel.getPreload(), this::onPreloadObserved);
        observeWhenServiceReady(mViewModel.getPlayback(), this::onPlaybackObserved);
    }

    private void onDetailObserved(VodDetailResult result) {
        try {
            if (result != null && result.result() != null && result.result().getVod() != null) {
                mCurrentVod = result.result().getVod();
                com.fongmi.android.tv.utils.HandoffLog.log("Detail.load name=%s key=%s id=%s flags=%s", mCurrentVod.getName(), getKey(), getId(), mCurrentVod.getFlags() == null ? 0 : mCurrentVod.getFlags().size());
            } else {
                com.fongmi.android.tv.utils.HandoffLog.log("Detail.load EMPTY key=%s id=%s", getKey(), getId());
            }
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.HandoffLog.log("Detail.load ERROR %s", e);
        }
        mVod.onDetailResult(result);
    }

    private void onPlaybackObserved(PlaybackResult<VodPlayRequest> result) {
        // 同一个播放请求只处理一次：防 LiveData 粘性重放
        // 导致“退出播放器/阅读器 → 回详情页 → 又自动进入”的循环。
        String key = playbackKeyOf(result);
        if (key != null && sConsumedPlayback.contains(key)) return;
        if (key != null) sConsumedPlayback.add(key);

        // 播放链接含小说标识（pics: 等）：播放层只显示封面，盖住播放器/转圈；随后自动跳阅读器。
        try {
            com.fongmi.android.tv.bean.Result rr = result == null ? null : result.result();
            String playUrl = (rr == null || rr.getUrl() == null) ? null : rr.getUrl().v();
            if (!android.text.TextUtils.isEmpty(playUrl)
                    && com.fongmi.android.tv.utils.CoverMarkersSetting.matches(playUrl)) {
                com.fongmi.android.tv.utils.HandoffLog.log("Detail.coverMarker HIT url=%s markers=%s", playUrl,
                        com.fongmi.android.tv.utils.CoverMarkersSetting.getMarkers());
                setupNovelDirectCover();
            } else {
                com.fongmi.android.tv.utils.HandoffLog.log("Detail.coverMarker MISS url=%s", playUrl);
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }

        if (routeToReaderIfNeeded(result)) return;
        mVod.onPlaybackResult(result);
    }

    /**
     * 播放请求标识：key|flag|id。
     */
    private String playbackKeyOf(PlaybackResult<VodPlayRequest> result) {
        try {
            if (result == null || result.request() == null) return null;
            VodPlayRequest q = result.request();
            return q.getKey() + "|" + q.getFlag() + "|" + q.getId();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 用户手动点集：清掉记录，允许重新进入阅读器 / 重新起播。 */
    private void resetPlaybackGuards() {
        sConsumedPlayback.clear();
        mDivertedUrls.clear();
    }

    /**
     * 漫画/小说分流：判别层识别出非视频内容就改道去阅读器，
     * 不进播放器。判别结果为空时一律走原流程，宁可漏认不可错认。
     */
    private boolean routeToReaderIfNeeded(PlaybackResult<VodPlayRequest> result) {
        try {
            if (result == null || result.result() == null) return false;
            com.fongmi.android.tv.bean.Result r = result.result();

            // 已经因这个地址跳过一次：直接当作已消费，不再重复进入。
            // （覆盖 LiveData 粘性重放 / Activity 重建 / 从阅读器返回的场景）
            String divertKey = divertKeyOf(r);
            if (divertKey != null && mDivertedUrls.contains(divertKey)) return true;

            // ① 先看协议前缀（影视+ 同款）：novel:// / pics:// / manga://
            // 传入原始请求 id（章节地址 bid@@cid@@章名）用于定位当前章节；
            // 不能拿 novel:// 载荷去匹配章节地址，那永远匹配不上、index 恒为 0，
            // 表现就是"不管点哪个目录/章节，进来都是第一章"。
            String requestId = result.request() == null ? "" : result.request().getId();
            com.fongmi.android.tv.read.ReadingSession byScheme = buildSessionFromScheme(r, requestId);
            if (byScheme != null) {
                com.fongmi.android.tv.utils.HandoffLog.log("Detail.routeToReader byScheme startPage=%s chapters=%s flag=%s", byScheme.startPage, byScheme.chapters == null ? 0 : byScheme.chapters.size(), byScheme.playFlag);
                if (divertKey != null) mDivertedUrls.add(divertKey);
                // 改道后必须收掉本页的加载态并结束本次播放请求，
                // 否则详情页会一直停在转圈（本次修改前就是这样卡住的）。
                closeLoadingAfterDivert();
                com.fongmi.android.tv.read.ReadingRouter
                        .openReadingWithStartPage(this, byScheme, byScheme.startPage);
                return true;
            }

            // ② 再看判别层已经写入的会话（海阙小程序链）
            com.fongmi.android.tv.read.ReadingSession session =
                    com.fongmi.android.tv.read.ReadingGate.extract(r);
            if (session == null) return false;
            if (divertKey != null) mDivertedUrls.add(divertKey);
            closeLoadingAfterDivert();
            com.fongmi.android.tv.read.ReadingRouter.openReadingWithStartPage(this, session, session.startPage);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 取去重用的地址标识：当前播放地址 + 线路名。
     */
    private String divertKeyOf(com.fongmi.android.tv.bean.Result r) {
        try {
            String u = r.getUrl() == null ? null : r.getUrl().v();
            if (TextUtils.isEmpty(u)) return null;
            String f = r.getFlag();
            return u.trim() + "|" + (f == null ? "" : f);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private com.fongmi.android.tv.read.ReadingSession buildSessionFromScheme(com.fongmi.android.tv.bean.Result r, String requestId) {
        String url = null;
        try {
            url = r.getUrl() == null ? null : r.getUrl().v();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (url == null) return null;
        String u = url.trim();
        if (!u.startsWith("novel://") && !u.startsWith("pics://") && !u.startsWith("manga://")) return null;

        java.util.List<com.fongmi.android.tv.read.ReadingSession.Chapter> chapters =
                new java.util.ArrayList<>();
        String bookTitle = "";
        int index = 0;

        com.fongmi.android.tv.bean.Vod vod = mCurrentVod;
        if (vod != null) {
            bookTitle = vod.getName() == null ? "" : vod.getName();
            // 找当前集所在的那条线路（旁路不干扰）
            com.fongmi.android.tv.bean.Flag active = findActiveFlag(vod, r.getFlag());
            if (active != null && active.getEpisodes() != null) {
                java.util.List<com.fongmi.android.tv.bean.Episode> eps = active.getEpisodes();
                for (int i = 0; i < eps.size(); i++) {
                    com.fongmi.android.tv.bean.Episode ep = eps.get(i);
                    chapters.add(new com.fongmi.android.tv.read.ReadingSession.Chapter(
                            ep.getName(), ep.getUrl()));
                }
                // 用原始请求 id（章节地址）定位；u 是 novel:// 载荷，匹配不上章节地址。
                // requestId 为空时退回按章名从 novel:// 载荷的 title 里找。
                index = indexOfEpisode(eps, requestId);
                if (index == 0 && !TextUtils.isEmpty(requestId)) {
                    // 请求 id 精确匹配失败时再按章名匹配，兼容有些站点 id 带后缀的情况
                    String epName = episodeNameFromPayload(u);
                    if (!TextUtils.isEmpty(epName)) index = indexOfEpisodeByName(eps, epName);
                }
            }
        }
        com.fongmi.android.tv.read.ReadingSession session =
                com.fongmi.android.tv.read.ReadingGate.fromScheme(
                        u, getKey(), getSite() == null ? "" : getSite().getName(),
                        bookTitle, chapters, index);
        if (session != null) {
            // 懒取正文需要线路名（playerContent 的 flag 参数）
            String f = r.getFlag();
            session.playFlag = f == null ? "" : f;
        }
        return session;
    }

    private com.fongmi.android.tv.bean.Flag findActiveFlag(com.fongmi.android.tv.bean.Vod vod, String flagName) {
        try {
            java.util.List<com.fongmi.android.tv.bean.Flag> flags = vod.getFlags();
            if (flags == null || flags.isEmpty()) return null;
            if (flagName != null && !flagName.isEmpty()) {
                for (com.fongmi.android.tv.bean.Flag f : flags) {
                    if (flagName.equals(f.getFlag())) return f;
                }
            }
            return flags.get(0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private int indexOfEpisode(java.util.List<com.fongmi.android.tv.bean.Episode> eps, String url) {
        if (eps == null || TextUtils.isEmpty(url)) return 0;
        for (int i = 0; i < eps.size(); i++) {
            if (url.equals(eps.get(i).getUrl())) return i;
        }
        return 0;
    }

    /** 从 novel://{...} 载荷里取 title，作为章节名兜底定位键。 */
    private String episodeNameFromPayload(String u) {
        try {
            if (u == null || !u.startsWith("novel://")) return "";
            String json = u.substring("novel://".length()).trim();
            org.json.JSONObject o = new org.json.JSONObject(json);
            return o.optString("title", "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** 按章节名精确定位；找不到返回 0。 */
    private int indexOfEpisodeByName(java.util.List<com.fongmi.android.tv.bean.Episode> eps, String name) {
        if (eps == null || TextUtils.isEmpty(name)) return 0;
        for (int i = 0; i < eps.size(); i++) {
            if (name.equals(eps.get(i).getName())) return i;
        }
        return 0;
    }

    /**
     * 改道去阅读器后收尾，避免详情页卡在加载态。
     *
     * <p>这次播放请求已经被阅读器“消费”掉了，不会再回来走
     * {@code mVod.onPlaybackResult()}，所以控制器里的 pending 请求要主动清掉，
     * 本页的转圈提示也要收起来——不然回详情页时进度圈一直转，
     * 这就是“小说详情页卡住”的成因。</p>
     */
    private void closeLoadingAfterDivert() {
        try {
            mVod.cancelPendingPlayback();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try {
            mBinding.progressLayout.showContent();
            mBinding.swipeLayout.setEnabled(true);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void onPreloadObserved(PlaybackResult<VodPlayRequest> result) {
        mVod.onPreloadResult(result);
    }

    private void onSearchObserved(Result result) {
        mVod.onSearchResult(result);
    }

    @Override
    public String getVodKey() {
        return getKey();
    }

    @Override
    public String getVodId() {
        return getId();
    }

    @Override
    public void setVodId(String id) {
        getIntent().putExtra("id", id);
    }

    @Override
    public String getVodName() {
        String name = mBinding.name.getText().toString();
        return name.isEmpty() ? getName() : name;
    }

    @Override
    public String getVodPic() {
        return getPic();
    }

    @Override
    public String getVodMark() {
        return getMark();
    }

    @Override
    public boolean isSiteChangeable() {
        return getSite().isChangeable();
    }

    @Override
    public boolean isHostFinishing() {
        return isFinishing() || isDestroyed();
    }

    @Override
    public boolean isPlayerEmpty() {
        PlayerManager player = player();
        return player == null || player.isEmpty();
    }

    @Override
    public boolean hasPlaybackSession() {
        // 从短剧返回：本次不接管，让 VodPlaybackController 从历史进度重新起播（避开 MPV 接管黑屏）。
        if (forceReparseOnReturn) return false;
        return service() != null && isOwner() && player().hasPlaySpec();
    }

    /**
     * 是否接管上一页的共享播放器。
     *
     * <p>仅当本次是「从短剧播放器返回详情页」且共享播放器确实还在播同一部剧时才接管。
     * 接管后详情页不重发播放请求，直接复用那一路 ExoPlayer，实现无缝续播。</p>
     */
    @Override
    public boolean shouldAdoptPlaybackSession() {
        if (!adoptPlaybackOnce) return false;
        adoptPlaybackOnce = false;
        try {
            PlaybackService s = service();
            if (s == null) return false;
            if (player() == null || !player().hasPlaySpec()) return false;
            // 交接窗口内（详情页↔短剧播放器互跳）允许接管：这两页的 key 形式不同——
            // 详情页 historyKey 是 key|vodId|cid，正在播的 player key 是选集 URL 生成的，
            // 强制相等会误判为"不接管"，而 hasPlaybackSession() 又挡掉重新起播 → 黑屏。
            // 交接窗口由发起方 setHandingOffToDetail(true) 开启，仅覆盖同一部剧的页面切换，
            // 不会串剧；非交接场景仍要求 key 严格相等，防止误接管别的剧。
            if (com.fongmi.android.tv.service.PlaybackService.isHandingOffToDetail()) return true;
            // 必须是同一部剧（player 的 key 与详情页历史 key 一致），否则接管会串剧
            String pk = player().getKey();
            return pk != null && pk.equals(getHistoryKey());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 接管完成：把详情页的 PlayerView 挂到仍在播放的共享 player 上，并同步播放状态。
     *
     * <p>关键：这里只 setPlayer，绝不调 prepare/seekTo/play——
     * 共享 ExoPlayer 正在正常播放，任何重新 prepare 都会造成缓冲卡顿甚至 0KB/s 卡死。</p>
     */
    @Override
    public void onPlaybackSessionAdopted() {
        com.fongmi.android.tv.utils.HandoffLog.force("Detail.adopted ENTER player=%s playerEmpty=%s viewPlayer=%s shortDrama=%s",
                player() == null ? "null" : String.valueOf(player().getPlayer()),
                player() == null ? "null" : String.valueOf(player().isEmpty()),
                String.valueOf(getPlayerView().getPlayer()), mShortDramaMode);
        // 交接完成，关闭保护窗口
        try { com.fongmi.android.tv.service.PlaybackService.setHandingOffToDetail(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 已接管正在播的播放器：此刻声源是本页(短剧/视频)，不是音乐。
        // 必须清掉 musicOccupied，否则 onTimeChanged() 开头的 isMusicOccupied() 守卫会
        // 让短剧进度条永远不刷新(从音乐页返回后点短剧图标进播放页，进度条不动就是这个原因)。
        try { com.fongmi.android.tv.service.PlaybackService.setMusicOccupied(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try {
            setStop(false);
            syncPlayerView(player().getPlayer());
            com.fongmi.android.tv.utils.HandoffLog.force("Detail.adopted AFTER sync viewPlayer=%s playing=%s",
                    String.valueOf(getPlayerView().getPlayer()),
                    player() == null ? "null" : String.valueOf(player().isPlaying()));
            changeHeight();
            setPlaybackMode();
            updateShortProgress();
            // 接管后立即刷一次短剧 UI 信息(进度/标题/集数)，不依赖首次 onTimeChanged。
            if (mShortDramaMode) refreshShortDramaInfo();
            hideProgress();
            checkControl();
            loadDetailLyrics();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    @Override
    public boolean isFullscreenForPlayback() {
        return isFullscreen();
    }

    @Override
    public boolean isLivePlayback() {
        return service() != null && isOwner() && player().isLive();
    }

    @Override
    public boolean canTrackPlaybackProgress() {
        return service() != null && isOwner() && player().isVod();
    }

    @Override
    public boolean canPreloadNext() {
        if (service() == null || !isOwner()) return false;
        // 短剧模式强制开启下一集预加载（短集整集预下，收益极大）；
        // Prefers 开关绕开，引擎类型由 PlayerManager.preload() 内部二次守卫。
        if (mShortDramaMode) return player() != null;
        return player().canPreloadNext();
    }

    // ===== 短剧专用播放器：竖滑翻页（上一集/下一集）=====

    @Override
    public boolean isPageSwipeEnabled() {
        return mShortDramaMode && isFullscreen();
    }

    @Override
    public boolean canPageUp() {
        // feed 模式：上划 = 下一个作品
        if (mFeedMode) return mFeedIndex < mFeedVods.size() - 1;
        // 上划 = 下一集（抖音式）：需要存在下一集
        return mEpisodeAdapter != null
                && mEpisodeAdapter.getPosition() < mEpisodeAdapter.getItemCount() - 1;
    }

    @Override
    public boolean canPageDown() {
        // feed 模式：下划 = 上一个作品
        if (mFeedMode) return mFeedIndex > 0;
        // 下划 = 上一集（抖音式）：需要存在上一集
        return mEpisodeAdapter != null && mEpisodeAdapter.getPosition() > 0;
    }

    /** 短剧翻页：feed 模式切「作品」，普通短剧切「集数」。 */
    @Override
    public void onPageCommit(boolean up) {
        if (mFeedMode) {
            int next = mFeedIndex + (up ? 1 : -1);
            if (next >= 0 && next < mFeedVods.size()) {
                mFeedIndex = next;
                switchFeedVod(next);
            }
            if (up && mFeedIndex >= mFeedVods.size() - 2) maybeFeedLoadMore();
        } else {
            if (up) mVod.nextEpisode(true);
            else mVod.prevEpisode(true);
        }
        if (mBinding != null) mBinding.player.setTranslationY(0f);
    }

    /** feed 模式：切到列表中的另一个作品，改 intent 的 key/id/name/pic 后重新拉详情起播第一集。 */
    private void switchFeedVod(int index) {
        try {
            com.fongmi.android.tv.bean.Vod v = mFeedVods.get(index);
            getIntent().putExtra("id", v.getId());
            getIntent().putExtra("name", v.getName());
            getIntent().putExtra("pic", v.getPic());
            if (mVod != null) mVod.reset();
            checkId();
            preloadAdjacentCovers(index);
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.SilentCatch.on(e);
        }
    }
    /** G: 预加载相邻作品封面，上下滑切不白屏 */
    private void preloadAdjacentCovers(int index) {
        try {
            int[] deltas = {1, -1};
            for (int d : deltas) {
                int k = index + d;
                if (k < 0 || k >= mFeedVods.size()) continue;
                String pic = mFeedVods.get(k).getPic();
                if (android.text.TextUtils.isEmpty(pic)) continue;
                com.bumptech.glide.Glide.with(VideoActivity.this).load(pic)
                        .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.ALL)
                        .preload();
            }
        } catch (Throwable ignored) {
            com.fongmi.android.tv.utils.SilentCatch.on(ignored);
        }
    }
    /** E: 滑到短剧 feed 末尾自动加载下一页 */
    private void maybeFeedLoadMore() {
        if (mFeedCurrentClass == null || mFeedLoadingMore || mFeedNoMore) return;
        mFeedLoadingMore = true;
        final int page = mFeedPage + 1;
        final com.fongmi.android.tv.bean.Class cls = mFeedCurrentClass;
        com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
            final java.util.List<com.fongmi.android.tv.bean.Vod> list = new java.util.ArrayList<>();
            try {
                java.util.HashMap<String, String> extend = new java.util.HashMap<>();
                if (cls.getFilters() != null) {
                    for (com.fongmi.android.tv.bean.Filter f : cls.getFilters()) {
                        if (f == null || f.getInit() == null) continue;
                        extend.put(f.getKey(), f.setSelected(f.getInit()));
                    }
                }
                com.fongmi.android.tv.bean.Result cat = com.fongmi.android.tv.api.SiteApi.categoryContent(getKey(), cls.getTypeId(), String.valueOf(page), true, extend);
                if (cat != null && cat.getList() != null) {
                    for (com.fongmi.android.tv.bean.Vod v : cat.getList()) {
                        if (v == null || v.isAction() || v.isActionTag() || v.isFolder()) continue;
                        if (android.text.TextUtils.isEmpty(v.getId())) continue;
                        if (feedIndexById(v.getId()) >= 0) continue;
                        list.add(v);
                    }
                }
            } catch (Throwable e) {
                com.fongmi.android.tv.utils.SilentCatch.on(e);
            }
            final java.util.List<com.fongmi.android.tv.bean.Vod> got = list;
            App.post(() -> {
                mFeedLoadingMore = false;
                if (got.isEmpty()) { mFeedNoMore = true; return; }
                mFeedPage = page;
                mFeedVods.addAll(got);
            });
        });
    }
    private int feedIndexById(String id) {
        for (int i = 0; i < mFeedVods.size(); i++) {
            if (id.equals(mFeedVods.get(i).getId())) return i;
        }
        return -1;
    }

    /** 翻页拖动：播放器跟手位移，上下同时露出相邻集封面预览。 */
    @Override
    public void onPageDrag(float dy) {
        if (mShortUi == null) return;
        int height = mBinding.video.getHeight();
        if (height <= 0) return;
        mBinding.player.setTranslationY(dy);
        float alpha = Math.min(0.92f, Math.abs(dy) / (float) height);
        boolean down = dy > 0;
        // 下划 = 下一集（canPageDown = 有下一集）；上划 = 上一集（canPageUp = 有上一集）
        if (down && canPageDown()) {
            mSdPrev.setVisibility(View.VISIBLE);
            mSdPrev.setTranslationY(dy - height);
            mSdPrev.setAlpha(alpha);
            showSdPreviewLabel(mSdPrevLabel, shortAdjacentName(1), alpha);
        } else {
            mSdPrev.setVisibility(View.GONE);
            hideSdPreviewLabel(mSdPrevLabel);
        }
        if (!down && canPageUp()) {
            mSdNext.setVisibility(View.VISIBLE);
            mSdNext.setTranslationY(dy + height);
            mSdNext.setAlpha(alpha);
            showSdPreviewLabel(mSdNextLabel, shortAdjacentName(-1), alpha);
        } else {
            mSdNext.setVisibility(View.GONE);
            hideSdPreviewLabel(mSdNextLabel);
        }
    }

    private void showSdPreviewLabel(TextView label, String name, float alpha) {
        if (label == null) return;
        if (TextUtils.isEmpty(name)) {
            label.setVisibility(View.GONE);
            return;
        }
        label.setText(name);
        label.setVisibility(View.VISIBLE);
        label.setAlpha(Math.min(1f, alpha * 1.4f));
    }

    private void hideSdPreviewLabel(TextView label) {
        if (label != null) label.setVisibility(View.GONE);
    }

    /** 翻页手势未切集时回弹到 0，宿主播放器 translationY 复位。 */
    @Override
    public void onPageDragEnd(boolean committed) {
        if (mBinding != null) mBinding.player.setTranslationY(0f);
        if (mSdPrev != null) mSdPrev.setVisibility(View.GONE);
        if (mSdNext != null) mSdNext.setVisibility(View.GONE);
        hideSdPreviewLabel(mSdPrevLabel);
        hideSdPreviewLabel(mSdNextLabel);
    }

    /**
     * 翻页手势收尾（带方向）：上划唤出右侧功能栏。
     *
     * <p>呼出侧边栏与切集互不冲突：切集与否（committed）都照常呼出，
     * 切集动画由 CustomKeyDown.settlePage 自行完成，这里只负责弹栏。</p>
     */
    @Override
    public void onPageDragEnd(boolean committed, boolean up) {
        onPageDragEnd(committed);
        if (!up || mShortUi == null) return;
        // 上划：呼出右侧栏（锁定态也可呼出，便于点解锁）
        showShortRail();
    }

    // ===== 短剧专用 UI：抖音式竖屏播放器 =====

    /** 挂载短剧专用 UI（只做一次）；非短剧模式直接返回。 */
    private void setupShortDramaOverlay() {
        // 音乐直达绝不装短剧 UI（含 checkId/maybePromote/旋转等所有调用入口）
        if (mMusicDirect || !mShortDramaMode || mShortUi != null || mBinding == null) return;
        mShortUi = getLayoutInflater().inflate(R.layout.view_short_drama_ui, mBinding.video, false);
        // 短剧 UI 必须在最上层：线路/清晰度面板(control)在其下方，否则被盖住点不到
        mBinding.video.addView(mShortUi, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mSdRail = mShortUi.findViewById(R.id.sdRail);
        mSdBottom = mShortUi.findViewById(R.id.sdBottom);
        mSdPrev = mShortUi.findViewById(R.id.sdPreviewPrev);
        mSdNext = mShortUi.findViewById(R.id.sdPreviewNext);
        mSdPrevLabel = mShortUi.findViewById(R.id.sdPreviewPrevLabel);
        mSdNextLabel = mShortUi.findViewById(R.id.sdPreviewNextLabel);
        mSdTitle = mShortUi.findViewById(R.id.sdTitle);
        mSdEpisode = mShortUi.findViewById(R.id.sdEpisode);
        mSdSpeed = mShortUi.findViewById(R.id.sdSpeed);
        mSdEpisodes = mShortUi.findViewById(R.id.sdEpisodes);
        mSdCategory = mShortUi.findViewById(R.id.sdCategory);
        if (mSdCategory != null) mSdCategory.setOnClickListener(v -> showShortCategoryDialog());
        mSdShare = mShortUi.findViewById(R.id.sdShare);
        mSdPlayHint = mShortUi.findViewById(R.id.sdPlayHint);
        mSdProgress = mShortUi.findViewById(R.id.sdProgress);
        bindShortSeek();
        mSdKeep = mShortUi.findViewById(R.id.sdKeep);
        mSdLock = mShortUi.findViewById(R.id.sdLock);
        mSdKeepIcon = mShortUi.findViewById(R.id.sdKeepIcon);
        mSdLockIcon = mShortUi.findViewById(R.id.sdLockIcon);
        mSdDesc = mShortUi.findViewById(R.id.sdDesc);
        mSdResolution = mShortUi.findViewById(R.id.sdResolution);
        mSdTimeCur = mShortUi.findViewById(R.id.sdTimeCur);
        mSdTimeTotal = mShortUi.findViewById(R.id.sdTimeTotal);
        // 集数文本(纯信息，不点击)；选集胶囊(独立按钮)点击弹选集面板
        if (mSdEpisodes != null) mSdEpisodes.setOnClickListener(v -> onMore());
        if (stayOnDetailOnce) mShortUi.setVisibility(View.GONE);
        mSdSpeedBtn = mShortUi.findViewById(R.id.sdSpeedBtn);
        if (mSdSpeedBtn != null) mSdSpeedBtn.setOnClickListener(v -> cycleShortSpeed());
        mSdKeep.setOnClickListener(v -> onKeep());
        mSdShare.setOnClickListener(v -> shareShortDrama());
        mSdLock.setOnClickListener(v -> onLock());
        View sdBack = mShortUi.findViewById(R.id.sdBack);
        if (sdBack != null) sdBack.setOnClickListener(v -> performBack());
        View sdCast = mShortUi.findViewById(R.id.sdCastBtn);
        if (sdCast != null) sdCast.setOnClickListener(v -> showShortCast());
        mSdQualityBtn = mShortUi.findViewById(R.id.sdQualityChip);
        if (mSdQualityBtn != null) mSdQualityBtn.setOnClickListener(v -> onQuality());
        mSdFlagBtn = mShortUi.findViewById(R.id.sdFlagChip);
        if (mSdFlagBtn != null) mSdFlagBtn.setOnClickListener(v -> onFlag());
        View sdMore = mShortUi.findViewById(R.id.sdMoreBtn);
        if (sdMore != null) sdMore.setOnClickListener(v -> onSetting());
        mSdDescBtn = mShortUi.findViewById(R.id.sdDescBtn);
        if (mSdDescBtn != null) mSdDescBtn.setOnClickListener(v -> toggleShortDesc());
        mSdRow1 = mShortUi.findViewById(R.id.sdRow1);
        mSdRow2 = mShortUi.findViewById(R.id.sdRow2);
        // 换源入口：显示为当前站源名称（点击弹换源对话框）；只在 feed 推荐页显示
        mSdChangeSource = mShortUi.findViewById(R.id.sdChangeSourceChip);
        if (mSdChangeSource != null) {
            mSdChangeSource.setVisibility(mFeedMode ? View.VISIBLE : View.GONE);
            mSdChangeSource.setOnClickListener(v -> showShortSourceDialog());
        }
        // 短剧歌词：把详情页歌词视图移到标题上方的槽里，字号缩小
        mSdLyricSlot = mShortUi.findViewById(R.id.sdLyricSlot);
        try {
            if (mSdLyricSlot != null && mBinding.detailLyrics != null) {
                android.view.ViewGroup oldParent = (android.view.ViewGroup) mBinding.detailLyrics.getParent();
                if (oldParent != null) oldParent.removeView(mBinding.detailLyrics);
                mSdLyricSlot.addView(mBinding.detailLyrics, new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                mBinding.detailLyrics.setShortDramaMode(true);
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 横屏那套控制层在短剧模式永不出现
        mBinding.control.getRoot().setVisibility(View.GONE);
        // 按外观设置套用短剧 UI 风格（紫粉配色/站源渐变徽章/大号集数/集数加选集）
        applyShortDramaUiStyle();
        // 短剧整集预下：下一集按整集时长预加载，切集不再等转圈
        applyShortDramaPreload();
        checkKeepImg();
        updateShortDramaLockUi();
        refreshShortDramaInfo();
        // 接管模式不重新解析：从进入参数恢复画质数据，保证画质胶囊显示可点
        try {
            String qJson = getIntent().getStringExtra("sd_quality_json");
            if (!android.text.TextUtils.isEmpty(qJson)) {
                com.fongmi.android.tv.bean.Result qResult = com.fongmi.android.tv.bean.Result.fromJson(qJson);
                if (qResult != null && qResult.getUrl() != null && !qResult.getUrl().getValues().isEmpty()) {
                    if (mQualityAdapter != null) mQualityAdapter.addAll(qResult);
                }
            }
        } catch (Throwable e) { com.fongmi.android.tv.utils.SilentCatch.on(e); }
        // 从详情页切短剧：画质数据此前已渲染，这里按当前结果补设短剧画质胶囊
        applyShortQualityChip(mQualityAdapter == null ? null : mQualityAdapter.getResult());
        relayoutShortDramaRows();
        // 短剧右侧栏：默认显示，5 秒后自动隐藏（停留详情页时不启动）
        if (!stayOnDetailOnce) showShortRail();
    }

    /**
     * 按外观设置给短剧 UI 换肤：紫粉配色/站源渐变徽章/大号集数/集数加选集。
     * 只调整现有视图的视觉属性（背景/胶囊/标题色/文案），不替换布局，保证所有 id 与交互不变。
     */
    private void applyShortDramaUiStyle() {
        if (mShortUi == null) return;
        int style = com.fongmi.android.tv.setting.Setting.getShortDramaUiStyle();
        try {
            // 四风格（均4字）：0=紫粉配色 1=站源徽章 2=琥珀金橙 3=薄荷青蓝
            int dp = (int) getResources().getDisplayMetrics().density;

            // 行1/行2 的元素顺序与分类默认可见已在布局 XML 中固定，
            // 这里只负责视觉样式（高亮/字号），不再动态搬运 view，避免状态丢失。

            // ── 集数样式 ──
            if (mSdEpisode != null) {
                mSdEpisode.setTypeface(null, android.graphics.Typeface.BOLD);
                mSdEpisode.setTextColor(0xFFFFFFFF);
                mSdEpisode.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
                mSdEpisode.setBackground(null);
            }

            // ── 站源胶囊样式 ──
            if (mSdChangeSource != null) {
                int srcBg;
                switch (style) {
                    case 0: srcBg = R.drawable.sd_hl_purple; break;
                    case 1: srcBg = R.drawable.sd_hl_badge; break;
                    case 2: srcBg = R.drawable.sd_hl_amber; break;
                    case 3: srcBg = R.drawable.sd_chip_minimal; break;
                    default: srcBg = R.drawable.sd_hl_purple; break;
                }
                mSdChangeSource.setBackgroundResource(srcBg);
                mSdChangeSource.setTextColor(0xFFFFFFFF);
                mSdChangeSource.setTypeface(null, android.graphics.Typeface.BOLD);
                mSdChangeSource.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
                mSdChangeSource.setPadding(9 * dp, 3 * dp, 9 * dp, 3 * dp);
            }

            // ── 分类高亮 ──
            if (mSdCategory != null) {
                int catBg;
                switch (style) {
                    case 1: catBg = R.drawable.sd_hl_badge; break;
                    case 2: catBg = R.drawable.sd_hl_amber; break;
                    case 3: catBg = R.drawable.sd_chip_minimal; break;
                    default: catBg = R.drawable.sd_hl_purple; break;
                }
                mSdCategory.setBackgroundResource(catBg);
                mSdCategory.setTextColor(0xFFFFFFFF);
            }

            // ── 选集胶囊：品红高亮 ──
            if (mSdEpisodes != null) {
                int epStyleBg;
                switch (style) {
                    case 1: epStyleBg = R.drawable.sd_hl_badge; break;
                    case 2: epStyleBg = R.drawable.sd_hl_amber; break;
                    case 3: epStyleBg = R.drawable.sd_chip_minimal; break;
                    default: epStyleBg = R.drawable.sd_chip_accent; break;
                }
                mSdEpisodes.setBackgroundResource(epStyleBg);
            }

            // ── 进度条品红 ──
            if (mSdProgress != null) {
                try {
                    android.widget.SeekBar sb = (android.widget.SeekBar) mSdProgress;
                    sb.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFFE2C55));
                    sb.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFE2C55));
                } catch (Throwable ignored) {}
            }

            // ── 底部蒙层 ──
            if (mSdBottom != null) {
                mSdBottom.setBackgroundResource(R.drawable.sd_bottom_scrim);
                int pd = (int) (18 * getResources().getDisplayMetrics().density);
                mSdBottom.setPadding(mSdBottom.getPaddingLeft(), mSdBottom.getPaddingTop(), mSdBottom.getPaddingRight(), pd);
            }

            // 站源文本：纯站名
            updateSdSourceText(style);
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.SilentCatch.on(e);
        }
    }
    /** 合并源胶囊文本：站名 | 短剧 ▾ */
    private void updateSdSourceText(int style) {
        if (mSdChangeSource == null) return;
        String srcName = "";
        try {
            com.fongmi.android.tv.bean.Site st = getSite();
            if (st != null) srcName = st.getName();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (android.text.TextUtils.isEmpty(srcName)) srcName = "换源";
        mSdChangeSource.setText(srcName);
    }
    /**
     * 下一集整集预缓存：短剧单集通常 1~3 分钟，按整集时长预下（30 分钟足够覆盖），
     * 切集直接命中缓存不转圈。onCreate 阶段播放服务可能未就绪（player 为 null），
     * 由 onServiceConnected 再落一次，保证配置不丢。
     */
    private void applyShortDramaPreload() {
        if (!mShortDramaMode) return;
        PlayerManager player = player();
        if (player != null) player.setNextEpisodePreloadDuration(30 * 60 * 1000L);
    }

    /** 短剧分享：直接分享当前集地址。 */
    private void shareShortDrama() {
        PlayerManager player = player();
        if (player == null || TextUtils.isEmpty(player.getUrl())) return;
        onShare(getName(), player.getUrl(), player.getHeaders());
    }

    /** 短剧投屏：复用项目 DLNA 投屏对话框 */
    private void showShortCast() {
        onCast();
    }

    /** 短剧清晰度：切换清晰度面板显隐 */
    private void onQuality() {
        if (mBinding == null || mBinding.quality == null) return;
        if (mShortUi != null) {
            showShortQualityDialog();
            return;
        }
        boolean show = mBinding.quality.getVisibility() != View.VISIBLE;
        setQualityVisible(show);
        if (show) mBinding.flag.setVisibility(View.GONE);
    }

    /** 短剧线路：切换线路面板显隐 */
    private void onFlag() {
        if (mBinding == null || mBinding.flag == null) return;
        if (mShortUi != null) {
            showShortFlagDialog();
            return;
        }
        boolean show = mBinding.flag.getVisibility() != View.VISIBLE;
        mBinding.flag.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) setQualityVisible(false);
    }

    /** 短剧进度条拖动：拖动中暂停刷新，松手 seek 到目标位置 */
    private boolean sdSeeking = false;
    private void bindShortSeek() {
        if (mSdProgress == null) return;
        mSdProgress.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                PlayerManager pm = player();
                if (pm == null) return;
                long duration = pm.getDuration();
                if (duration <= 0) return;
                if (mSdTimeCur != null) mSdTimeCur.setText(sdFormatTime(duration * progress / 1000));
            }
            @Override
            public void onStartTrackingTouch(android.widget.SeekBar sb) {
                sdSeeking = true;
            }
            @Override
            public void onStopTrackingTouch(android.widget.SeekBar sb) {
                sdSeeking = false;
                PlayerManager pm = player();
                if (pm == null) return;
                long duration = pm.getDuration();
                if (duration > 0) pm.seekTo(duration * sb.getProgress() / 1000);
            }
        });
        // 原生 SeekBar 只支持拖动，单击（不移动）无响应。
        // 这里补上「点击任意位置直接跳到该位置」：按下即按X坐标换算进度并 seek，同时吃掉事件避免滑块跳到触摸点。
        mSdProgress.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                PlayerManager pm = player();
                long duration = pm == null ? 0 : pm.getDuration();
                if (duration > 0) {
                    // 扣除左右padding，按可用宽度换算百分比
                    float x = ev.getX() - v.getPaddingLeft();
                    float usable = v.getWidth() - v.getPaddingLeft() - v.getPaddingRight();
                    if (usable <= 0) return false;
                    int progress = (int) (Math.max(0f, Math.min(1f, x / usable)) * mSdProgress.getMax());
                    mSdProgress.setProgress(progress);
                    if (mSdTimeCur != null) mSdTimeCur.setText(sdFormatTime(duration * progress / 1000));
                    pm.seekTo(duration * progress / mSdProgress.getMax());
                }
                return true;
            }
            // 拿起时也按最新位置 seek，兼容按住拖动滑到别处再松开的情况
            if (ev.getAction() == android.view.MotionEvent.ACTION_UP) {
                PlayerManager pm = player();
                long duration = pm == null ? 0 : pm.getDuration();
                if (duration > 0) {
                    float x = ev.getX() - v.getPaddingLeft();
                    float usable = v.getWidth() - v.getPaddingLeft() - v.getPaddingRight();
                    if (usable > 0) {
                        int progress = (int) (Math.max(0f, Math.min(1f, x / usable)) * mSdProgress.getMax());
                        mSdProgress.setProgress(progress);
                        if (mSdTimeCur != null) mSdTimeCur.setText(sdFormatTime(duration * progress / 1000));
                        pm.seekTo(duration * progress / mSdProgress.getMax());
                    }
                }
                v.performClick();
                return true;
            }
            return true;
        });
    }


    /** 短剧线路：与筛选弹窗同款底部胶囊弹层 */
    private void showShortFlagDialog() {
        if (mFlagAdapter == null) return;
        java.util.List<Flag> list = mFlagAdapter.getItems();
        if (list == null || list.isEmpty()) return;
        Flag cur = mFlagAdapter.getActivated();
        java.util.List<com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item> items = new java.util.ArrayList<>();
        int check = 0;
        for (int i = 0; i < list.size(); i++) {
            Flag f = list.get(i);
            String nm = (f == null || f.getFlag() == null) ? "" : f.getFlag();
            boolean sel = cur != null && cur.equals(f);
            if (sel) check = i;
            items.add(new com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item(nm, sel));
        }
        final int def = check;
        com.fongmi.android.tv.ui.dialog.SimpleChipDialog.create()
                .setTitle("选择线路")
                .setItems(items)
                .setOnPick(i -> {
                    if (i == def) return;
                    Flag f = list.get(i);
                    if (f != null) onItemClick(f);
                })
                .show(getSupportFragmentManager(), null);
    }

    /** 短剧换源：列出同类短剧源，选中后用当前剧名在新源搜索并原地换源播放 */
    private void showShortSourceDialog() {
        java.util.List<com.fongmi.android.tv.bean.Site> sources =
                com.fongmi.android.tv.utils.SiteKindHelper.groupByKind().get(com.fongmi.android.tv.utils.SiteKindHelper.DRAMA);
        if (sources == null || sources.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("暂无其它短剧源");
            return;
        }
        final String curKey = getKey();
        java.util.List<com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item> items = new java.util.ArrayList<>();
        final java.util.List<com.fongmi.android.tv.bean.Site> pickable = new java.util.ArrayList<>();
        for (com.fongmi.android.tv.bean.Site s : sources) {
            if (s == null || android.text.TextUtils.isEmpty(s.getKey())) continue;
            pickable.add(s);
            items.add(new com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item(s.getName(), s.getKey().equals(curKey)));
        }
        if (pickable.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("暂无其它短剧源");
            return;
        }
        com.fongmi.android.tv.ui.dialog.SimpleChipDialog.create()
                .setTitle("切换短剧源")
                .setItems(items)
                .setOnPick(i -> {
                    if (i < 0 || i >= pickable.size()) return;
                    com.fongmi.android.tv.bean.Site target = pickable.get(i);
                    if (target.getKey().equals(curKey)) return;
                    doShortSourceSwitch(target);
                })
                .show(getSupportFragmentManager(), null);
    }

    /** 换源：直接切到新源的推荐页（拉新源首页，播第一个作品），不按剧名搜索 */
    /** 短剧内切换分类：弹该站分类列表，选中后请求该分类替换当前 feed 并起播第一集 */
    private void showShortCategoryDialog() {
        if (mSdClasses == null || mSdClasses.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("暂无其它分类");
            return;
        }
        final String curName = mSdCategory == null ? "" : mSdCategory.getText().toString();
        java.util.List<com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item> items = new java.util.ArrayList<>();
        final java.util.List<com.fongmi.android.tv.bean.Class> pickable = new java.util.ArrayList<>();
        for (com.fongmi.android.tv.bean.Class c : mSdClasses) {
            if (c == null || android.text.TextUtils.isEmpty(c.getTypeId())) continue;
            pickable.add(c);
            items.add(new com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item(c.getTypeName(), c.getTypeName().equals(curName)));
        }
        if (pickable.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("暂无其它分类");
            return;
        }
        com.fongmi.android.tv.ui.dialog.SimpleChipDialog.create()
                .setTitle("切换分类")
                .setItems(items)
                .setOnPick(i -> {
                    if (i < 0 || i >= pickable.size()) return;
                    com.fongmi.android.tv.bean.Class target = pickable.get(i);
                    if (target.getTypeName().equals(curName)) return;
                    switchShortCategory(target);
                })
                .show(getSupportFragmentManager(), null);
    }

    /** 请求分类内容：替换当前 feed 并起播第一集（短剧按剧集播放） */
    private void switchShortCategory(com.fongmi.android.tv.bean.Class target) {
        final String catName = target.getTypeName();
        com.fongmi.android.tv.utils.Notify.show("正在切换到 " + catName + "…");
        com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
            final java.util.List<com.fongmi.android.tv.bean.Vod> list = new java.util.ArrayList<>();
            try {
                java.util.HashMap<String, String> extend = new java.util.HashMap<>();
                if (target.getFilters() != null) {
                    for (com.fongmi.android.tv.bean.Filter f : target.getFilters()) {
                        if (f == null || f.getInit() == null) continue;
                        extend.put(f.getKey(), f.setSelected(f.getInit()));
                    }
                }
                com.fongmi.android.tv.bean.Result cat = com.fongmi.android.tv.api.SiteApi.categoryContent(getKey(), target.getTypeId(), "1", true, extend);
                if (cat != null && cat.getList() != null) {
                    for (com.fongmi.android.tv.bean.Vod v : cat.getList()) {
                        if (v == null || v.isAction() || v.isActionTag() || v.isFolder()) continue;
                        if (android.text.TextUtils.isEmpty(v.getId())) continue;
                        list.add(v);
                    }
                }
            } catch (Throwable e) {
                com.fongmi.android.tv.utils.SilentCatch.on(e);
            }
            App.post(() -> {
                if (list.isEmpty()) {
                    com.fongmi.android.tv.utils.Notify.show("该分类暂无内容");
                    return;
                }
                try {
                    com.fongmi.android.tv.bean.Vod first = list.get(0);
                    getIntent().putExtra("id", first.getId());
                    getIntent().putExtra("name", first.getName());
                    getIntent().putExtra("pic", first.getPic());
                    getIntent().putExtra("sd_class_name", catName);
                    mFeedCurrentClass = target;
                    mFeedPage = 1;
                    mFeedLoadingMore = false;
                    mFeedNoMore = false;
                    mFeedVods = list;
                    mFeedIndex = 0;
                    if (mVod != null) mVod.reset();
                    checkId();
                } catch (Throwable e) {
                    com.fongmi.android.tv.utils.SilentCatch.on(e);
                    com.fongmi.android.tv.utils.Notify.show("切换失败");
                }
            });
        });
    }

    private void doShortSourceSwitch(com.fongmi.android.tv.bean.Site site) {
        com.fongmi.android.tv.utils.Notify.show("正在切换到 " + site.getName() + "…");
        com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
            final java.util.List<com.fongmi.android.tv.bean.Vod> newFeed = new java.util.ArrayList<>();
            try {
                com.fongmi.android.tv.bean.Result home = com.fongmi.android.tv.api.SiteApi.homeContent(site);
                if (home != null && home.getList() != null) {
                    for (com.fongmi.android.tv.bean.Vod v : home.getList()) {
                        if (v == null || v.isAction() || v.isActionTag() || v.isFolder()) continue;
                        if (android.text.TextUtils.isEmpty(v.getId())) continue;
                        newFeed.add(v);
                    }
                }
            } catch (Throwable e) {
                com.fongmi.android.tv.utils.SilentCatch.on(e);
            }
            App.post(() -> {
                if (newFeed.isEmpty()) {
                    com.fongmi.android.tv.utils.Notify.show("该源暂无内容");
                    return;
                }
                try {
                    com.fongmi.android.tv.bean.Vod first = newFeed.get(0);
                    getIntent().putExtra("key", site.getKey());
                    getIntent().putExtra("id", first.getId());
                    getIntent().putExtra("name", first.getName());
                    getIntent().putExtra("pic", first.getPic());
                    // 换成新源的推荐流
                    if (mFeedMode) {
                        mFeedVods = newFeed;
                        mFeedIndex = 0;
                    }
                    if (mVod != null) mVod.reset();
                    checkId();
                } catch (Throwable e) {
                    com.fongmi.android.tv.utils.SilentCatch.on(e);
                    com.fongmi.android.tv.utils.Notify.show("切换失败");
                }
            });
        });
    }

    /** 短剧画质：与筛选弹窗同款底部胶囊弹层 */
    private void showShortQualityDialog() {
        com.fongmi.android.tv.bean.Result result = mQualityAdapter == null ? null : mQualityAdapter.getResult();
        if (result == null || result.getUrl() == null) return;
        java.util.List<com.fongmi.android.tv.bean.Value> names = result.getUrl().getValues();
        if (names == null || names.isEmpty()) return;
        int cur = result.getUrl().getPosition();
        java.util.List<com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item> items = new java.util.ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            com.fongmi.android.tv.bean.Value v = names.get(i);
            String nm = (v == null || v.getN() == null) ? "" : v.getN();
            items.add(new com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item(nm, i == cur));
        }
        com.fongmi.android.tv.ui.dialog.SimpleChipDialog.create()
                .setTitle("选择画质")
                .setItems(items)
                .setOnPick(i -> {
                    if (i == cur) return;
                    result.getUrl().set(i);
                    if (mSdQualityBtn != null && i < names.size()) {
                        String nm = names.get(i).getN();
                        ((android.widget.TextView) mSdQualityBtn).setText(nm == null || nm.isEmpty() ? "画质" : nm);
                    }
                    onItemClick(result);
                })
                .show(getSupportFragmentManager(), null);
    }

    /** 短剧简介：2行/全部 切换 */
    private boolean sdDescExpanded = false;
    private void toggleShortDesc() {
        if (mSdDesc == null) return;
        sdDescExpanded = !sdDescExpanded;
        mSdDesc.setMaxLines(sdDescExpanded ? Integer.MAX_VALUE : 2);
        if (mSdDescBtn instanceof TextView) ((TextView) mSdDescBtn).setText(sdDescExpanded ? "收起" : "简介");
    }

    /** 锁定态：只留解锁按钮，其余短剧 UI 全部收起（抖音式防误触）。 */
    private void updateShortDramaLockUi() {
        if (mShortUi == null) return;
        boolean locked = isLock();
        if (mSdBottom != null) mSdBottom.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (mSdEpisode != null) mSdEpisode.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (mSdEpisodes != null) mSdEpisodes.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (mSdSpeedBtn != null) mSdSpeedBtn.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (mSdKeep != null) mSdKeep.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (mSdShare != null) mSdShare.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (mSdLock != null) {
            mSdLock.setVisibility(View.VISIBLE);
            if (mSdLockIcon != null) mSdLockIcon.setImageResource(locked ? R.drawable.ic_control_lock_on : R.drawable.ic_control_lock_off);
        }
        // 锁定：右侧栏保持常显，撤销待执行的自动隐藏，避免无意义的后台唤醒
        if (locked && mSdRail != null) {
            App.removeCallbacks(mShortUiHide);
            mSdRail.setVisibility(View.VISIBLE);
            shortControlsVisible = true;
        }
    }

    /** 显示短剧右侧栏并重新开始 5 秒自动隐藏计时。 */
    private void showShortRail() {
        if (mShortUi == null || mSdRail == null) return;
        mSdRail.setVisibility(View.VISIBLE);
        shortControlsVisible = true;
        scheduleShortRailHide();
    }
    /**
     * 5 秒无操作自动隐藏短剧右侧栏（锁定态不隐藏，保证能点解锁按钮）。
     *
     * <p>锁定态下直接保持可见并停止重复调度：旧写法在锁定态里再 schedule 一次，
     * 会形成每 5 秒自唤醒一次的死循环（直到 onDestroy），白白耗电。</p>
     */
    private void hideShortControls() {
        if (mShortUi == null || mSdRail == null) return;
        if (isLock()) {
            mSdRail.setVisibility(View.VISIBLE);
            shortControlsVisible = true;
            App.removeCallbacks(mShortUiHide);
            return;
        }
        mSdRail.setVisibility(View.GONE);
        shortControlsVisible = false;
    }
    private void scheduleShortRailHide() {
        App.removeCallbacks(mShortUiHide);
        App.post(mShortUiHide, Constant.INTERVAL_HIDE);
    }
    /** 相邻集名称（offset=-1 上一集，+1 下一集），越界返回空串。 */
    private String shortAdjacentName(int offset) {
        if (mEpisodeAdapter == null) return "";
        java.util.List<Episode> items = mEpisodeAdapter.getItems();
        int position = mEpisodeAdapter.getPosition() + offset;
        if (position < 0 || position >= items.size()) return "";
        String name = items.get(position).getName();
        return TextUtils.isEmpty(name) ? "" : name;
    }

    /** 短剧细进度条：跟随播放位置刷新。 */
    private void updateShortProgress() {
        PlayerManager player = player();
        if (mSdProgress == null || player == null) return;
        if (sdSeeking) return;
        long position = Math.max(0, player.getPosition());
        long duration = player.getDuration();
        mSdProgress.setProgress(duration <= 0 ? 0 : (int) Math.min(1000, position * 1000 / duration));
        if (mSdTimeCur != null) mSdTimeCur.setText(sdFormatTime(position));
        if (mSdTimeTotal != null) mSdTimeTotal.setText(sdFormatTime(duration));
    }

    /** 毫秒 → mm:ss （时长未知显示 --:--） */
    private static String sdFormatTime(long ms) {
        if (ms <= 0) return "--:--";
        long total = ms / 1000;
        long min = total / 60;
        long sec = total % 60;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", min, sec);
    }

    /** 倍速档位轮转 1.0x → 1.5x → 2.0x。 */
    private void cycleShortSpeed() {
        if (player() == null || player().isEmpty()) return;
        mSdSpeedIndex = (mSdSpeedIndex + 1) % SD_SPEEDS.length;
        float speed = SD_SPEEDS[mSdSpeedIndex];
        player().setSpeed(speed);
        mSdSpeed.setText(String.format(java.util.Locale.ROOT, "%.1fx", speed));
    }

    /** 标题、集数、预览封面随选集变化刷新。 */
    private void refreshShortDramaInfo() {
        if (mShortUi == null) return;
        String title = getName();
        if (TextUtils.isEmpty(title) && mBinding.name.getText() != null) {
            title = mBinding.name.getText().toString();
        }
        mSdTitle.setText(title);
        int count = mEpisodeAdapter == null ? 0 : mEpisodeAdapter.getItemCount();
        int pos = mEpisodeAdapter == null ? -1 : mEpisodeAdapter.getPosition();
        // 选集：胶囊固定显示"选集"（点击弹选集列表）；集数文本显示第 X 集 · 共 Y 集
        if (mSdEpisodes != null) {
            mSdEpisodes.setText("选集");
        }
        if (mSdEpisode != null) {
            if (count > 0 && pos >= 0) {
                mSdEpisode.setText("第 " + (pos + 1) + " 集 · 共 " + count + " 集");
            } else {
                mSdEpisode.setText("");
            }
        }
        // 分类：优先取进入时传入的分类名（HomeActivity 随机分类）；其次 feed 当前项；再其次详情 vod
        if (mSdCategory != null) {
            String cat = getIntent().getStringExtra("sd_class_name");
            if (android.text.TextUtils.isEmpty(cat) && mFeedMode && mFeedIndex >= 0 && mFeedIndex < mFeedVods.size()) {
                cat = mFeedVods.get(mFeedIndex).getTypeName();
            }
            if (android.text.TextUtils.isEmpty(cat) && mCurrentVod != null) {
                cat = mCurrentVod.getTypeName();
            }
            if (!android.text.TextUtils.isEmpty(cat) && !"全部".equals(cat) && !"home".equalsIgnoreCase(cat)) {
                mSdCategory.setText(cat);
                mSdCategory.setVisibility(View.VISIBLE);
            } else {
                mSdCategory.setVisibility(View.GONE);
            }
        }
        // 换源入口：合并源胶囊文本（站名 | 短剧 ▾），点击弹换源对话框
        if (mSdChangeSource != null) {
            int sdStyle = com.fongmi.android.tv.setting.Setting.getShortDramaUiStyle();
            updateSdSourceText(sdStyle);
        }
        mSdSpeed.setText(String.format(java.util.Locale.ROOT, "%.1fx", SD_SPEEDS[mSdSpeedIndex]));
        updateShortResolution();
        // 短剧歌词槽：不读歌词缓存，只看线条实例是否真的在播歌词
        if (mSdLyricSlot != null) {
            boolean hasLrc = detailLyrics != null && detailLyrics.getLines() != null && !detailLyrics.getLines().isEmpty();
            if (mSdLyricSlot.getVisibility() != (hasLrc ? View.VISIBLE : View.GONE)) {
                mSdLyricSlot.setVisibility(hasLrc ? View.VISIBLE : View.GONE);
            }
        }
        // 简介
        if (mSdDesc != null) {
            String desc = mCurrentVod == null ? "" : mCurrentVod.getContent();
            if (!TextUtils.isEmpty(desc)) {
                desc = android.text.Html.fromHtml(desc).toString().trim();
                mSdDesc.setText(desc);
                mSdDesc.setVisibility(View.VISIBLE);   // 默认展开（布局 maxLines=2）
                if (mSdDescBtn != null) mSdDescBtn.setVisibility(View.VISIBLE);
            } else {
                mSdDesc.setVisibility(View.GONE);
                if (mSdDescBtn != null) mSdDescBtn.setVisibility(View.GONE);
            }
        }
        relayoutShortDramaRows();
        updateShortProgress();
        String pic = getPic();
        if (!TextUtils.isEmpty(pic) && !pic.equals(mSdPreviewPicUrl)) {
            mSdPreviewPicUrl = pic;
            try {
                com.bumptech.glide.Glide.with(this).load(pic).into(mSdPrev);
                com.bumptech.glide.Glide.with(this).load(pic).into(mSdNext);
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
    }

    /** 点按画面：播放/暂停，并闪一下对应图标（抖音同款交互）。 */
    private void toggleShortPlayback() {
        if (player() == null) return;
        if (player().isEmpty()) {
            checkPlay();
            return;
        }
        if (player().isPlaying()) {
            player().pause();
            flashShortPlayHint("▶");
        } else {
            player().play();
            flashShortPlayHint("❚❚");
        }
    }

    private void flashShortPlayHint(String icon) {
        if (mSdPlayHint == null) return;
        mSdPlayHint.setText(icon);
        mSdPlayHint.animate().cancel();
        mSdPlayHint.setAlpha(1f);
        mSdPlayHint.animate().alpha(0f).setDuration(700).setStartDelay(200).start();
    }

    @Override
    public long getPlayerPosition() {
        PlayerManager player = player();
        return player == null ? 0 : player.getPosition();
    }

    @Override
    public long getPlayerDuration() {
        PlayerManager player = player();
        return player == null ? 0 : player.getDuration();
    }

    @Override
    public void usePushId(String id) {
        getIntent().putExtra("key", SiteApi.PUSH).putExtra("id", id);
    }

    @Override
    public void requestDetail(String key, String id) {
        mViewModel.detailContent(key, id);
    }

    @Override
    public void onBeforePlaybackRequest() {
        resetPlaybackGuards();
    }

    @Override
    public void requestPlayer(VodPlayRequest request) {
        mViewModel.playerContent(request);
        showProgress();
    }

    @Override
    public void requestPreload(VodPlayRequest request) {
        mViewModel.preloadContent(request);
    }

    @Override
    public void requestSearch(List<Site> sites, String keyword) {
        mQuickAdapter.clear();
        mViewModel.searchContent(sites, keyword, true);
    }

    @Override
    public void prepareSource(Vod item) {
        getIntent().putExtra("key", item.getSiteKey());
        getIntent().putExtra("pic", item.getPic());
        getIntent().putExtra("id", item.getId());
        mBinding.swipeLayout.setRefreshing(true);
        mBinding.swipeLayout.setEnabled(false);
        mBinding.scroll.scrollTo(0, 0);
        mClock.setCallback(null);
        updateNavigationKey();
        PlayerManager player = player();
        if (player != null) {
            player.reset();
            player.stop();
        }
        checkControl();
    }

    @Override
    public void stopPlaybackForRefresh() {
        PlayerManager player = player();
        if (player != null) {
            player.stop();
            player.clear();
        }
        mClock.setCallback(null);
        checkControl();
    }

    @Override
    public void resetPlaybackForError(String msg) {
        mBinding.swipeLayout.setEnabled(true);
        PlayerManager player = player();
        if (player != null) PlaybackReset.afterError(player, () -> mClock.setCallback(null));
        showError(msg);
    }

    @Override
    public void replay(long position) {
        PlayerManager player = player();
        if (player != null) player.replay(position);
    }

    /** 详情页播放时显示悬浮球（遥控器），带上队列/封面/源信息 */
    /** Resume the detail playback layer at the progress handed over by the music page. */
    private void resumeFromMusicHandoff() {
        com.fongmi.android.tv.utils.HandoffLog.log("Detail.resumeFromMusicHandoff enter");
        suppressingAutoNext = true;
        mBinding.getRoot().postDelayed(() -> suppressingAutoNext = false, 5000);
        try {
            final String handoffUrl = com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sHandoffUrl;
            final long handoffPos = com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sHandoffPos;
            final String handoffCurrentId = com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sHandoffCurrentId;
            // 歌词只由 PlaybackActivity 解析播放地址时写入 LyricsCache；此处不再把交接歌词写入缓存。
            // 播放页里切过集：把详情页选集 UI 激活到播放页正在播的那一集（只更新 UI，不重新播放）。
            // 返回时选集列表可能还没渲染完，做带重试的延迟同步；用局部 id，不依赖静态字段。
            if (!TextUtils.isEmpty(handoffCurrentId)) {
                final String syncId = handoffCurrentId;
                final int[] syncTry = {0};
                final Runnable[] syncTask = new Runnable[1];
                syncTask[0] = () -> {
                    if (isFinishing() || isDestroyed() || syncTry[0] > 20) return;
                    syncTry[0]++;
                    boolean changed = false;
                    try {
                        if (mEpisodeAdapter != null) {
                            for (com.fongmi.android.tv.bean.Episode ep : mEpisodeAdapter.getItems()) {
                                if (ep == null) continue;
                                if (syncId.equals(ep.getUrl()) || syncId.equals(ep.getName())) {
                                    for (com.fongmi.android.tv.bean.Episode other : mEpisodeAdapter.getItems())
                                        if (other != null) other.deselect();
                                    ep.setSelected(true);
                                    renderEpisodeSelection(ep);
                                    changed = true;
                                    break;
                                }
                            }
                        }
                    } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    if (!changed) mBinding.getRoot().postDelayed(syncTask[0], 200);
                    else com.fongmi.android.tv.utils.HandoffLog.log("Detail.resume syncEpisode handoffId=%s try=%s", syncId, syncTry[0]);
                };
                mBinding.getRoot().postDelayed(syncTask[0], 300);
            }
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sHandoffUrl = null;
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sHandoffTitle = null;
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sHandoffLrc = null;
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sHandoffCurrentId = null;
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sHandoffPos = -1L;
            if (handoffPos < 0) return;
            // The music page called stop() before leaving, which leaves the player in STATE_IDLE.
            // play() does nothing in IDLE, so wait until the controller is ready, then
            // prepare() -> seekTo(pos) -> play() to actually keep playing at the same point.
            final int[] tries = {0};
            final Runnable[] task = new Runnable[1];
            task[0] = () -> {
                try {
                    if (isFinishing() || isDestroyed() || tries[0] > 20) return;
                    tries[0]++;
                    com.fongmi.android.tv.player.PlayerManager p = player();
                    if (p == null) { mBinding.getRoot().postDelayed(task[0], 200); return; }
                    // 关键：音乐页返回时共享 ExoPlayer 已在正常播放这首音乐。
                    // 此时绝不能 prepare/seek/play，否则会重新缓冲导致卡顿。只同步 UI 即可。
                    boolean alreadyPlaying = false;
                    try {
                        androidx.media3.common.Player base = p.getPlayer();
                        alreadyPlaying = base != null && base.isPlaying()
                                && base.getPlaybackState() == androidx.media3.common.Player.STATE_READY;
                    } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    com.fongmi.android.tv.utils.HandoffLog.log("Detail.resume task alreadyPlaying=%s url=%s tries=%s",
                            alreadyPlaying, p.getUrl(), tries[0]);
                    if (alreadyPlaying) {
                        setStop(false);
                        loadDetailLyrics();
                        return;
                    }
                    if (TextUtils.isEmpty(p.getUrl())) { mBinding.getRoot().postDelayed(task[0], 200); return; }
                    if (controller() == null) { mBinding.getRoot().postDelayed(task[0], 200); return; }
                    if (isIdle() && !p.isEmpty()) {
                        try { p.getPlayer().prepare(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                        try { controller().prepare(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    }
                    long durH = 0;
                    try { durH = p.getDuration(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    long targetH = handoffPos;
                    if (durH > 0 && targetH >= durH - 2000) targetH = 0;
                    try { p.seekTo(targetH); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    try { controller().seekTo(targetH); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    try { p.play(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    try { controller().play(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    setStop(false);
                    // 播放已恢复：主动加载歌词（此时 onPrepare 不一定会再次触发）
                    loadDetailLyrics();
                } catch (Throwable e) {
                    mBinding.getRoot().postDelayed(task[0], 200);
                }
            };
            mBinding.getRoot().postDelayed(task[0], 300);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void showBubbleForCurrent() {
        // 从音乐页返回：详情页 player.getUrl()/选集激活态可能还停留在旧集（共享 ExoPlayer 已在播交接曲，
        // 但 PlayerManager 的 url 字段没同步），导致悬浮球显示成上一首。用交接的 currentId 校准当前曲。
        com.fongmi.android.tv.bean.Episode handoffEp = null;
        if (returningFromMusic && !TextUtils.isEmpty(com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sLastHandoffCurrentId)) {
            String hid = com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sLastHandoffCurrentId;
            try {
                if (mEpisodeAdapter != null) {
                    for (com.fongmi.android.tv.bean.Episode e : mEpisodeAdapter.getItems())
                        if (e != null && (hid.equals(e.getUrl()) || hid.equals(e.getName()))) { handoffEp = e; break; }
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        try {
            com.fongmi.android.tv.player.PlayerManager pm = player();
            String url = pm == null ? null : pm.getUrl();
            // Returning from the music page the detail playback layer may have no url yet
            // (the playback request is de-duplicated), so fall back to the bubble held track.
            if (TextUtils.isEmpty(url)) url = com.fongmi.android.tv.player.music.MusicBubbleManager.get().getHeldUrl();
            // 交接曲优先：用真实在播的那一集直链覆盖详情页缓存的旧 url
            if (handoffEp != null && !TextUtils.isEmpty(handoffEp.getUrl())) url = handoffEp.getUrl();
            if (TextUtils.isEmpty(url)) return;
            String name = getVodName();
            try {
                if (handoffEp != null && !TextUtils.isEmpty(handoffEp.getName())) {
                    // 从音乐页返回：标题用交接曲那一集
                    name = handoffEp.getName();
                } else if (mEpisodeAdapter != null) {
                    com.fongmi.android.tv.bean.Episode ep = mEpisodeAdapter.getActivated();
                    if (ep != null && !TextUtils.isEmpty(ep.getName())) name = ep.getName();
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            String lrc = "";
            try { lrc = com.fongmi.android.tv.utils.LyricsCache.get(pm == null ? getKey() : pm.getKey()); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            if (TextUtils.isEmpty(lrc)) { try { lrc = com.fongmi.android.tv.player.music.MusicBubbleManager.get().getHeldLrc(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
            String cover = getPic();
            // 封面优先用悬浮球已持有的、当前歌曲自己的封面（来自音乐页/上一首专辑图）；
            // 否则会把当前详情页（可能是短剧页）的海报误当成歌曲封面，悬浮球就显示成短剧封面。
            try {
                String heldCover = com.fongmi.android.tv.player.music.MusicBubbleManager.get().getHeldCover();
                if (!TextUtils.isEmpty(heldCover)) cover = heldCover;
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            String queueJson = "";
            String queueFlag = "";
            String currentId = "";
            try {
                if (mEpisodeAdapter != null) {
                    org.json.JSONArray arr = new org.json.JSONArray();
                    java.util.List<com.fongmi.android.tv.bean.Episode> eps = mEpisodeAdapter.getItems();
                    for (com.fongmi.android.tv.bean.Episode e : eps) {
                        if (e == null) continue;
                        org.json.JSONObject o = new org.json.JSONObject();
                        o.put("url", e.getUrl());
                        o.put("name", e.getName());
                        o.put("pic", TextUtils.isEmpty(cover) ? "" : cover);
                        o.put("lrc", "");
                        arr.put(o);
                    }
                    queueJson = arr.toString();
                    // 从音乐页返回：队列定位也用交接曲，保证悬浮球下一首从正确位置开始
                    if (handoffEp != null) currentId = handoffEp.getUrl();
                    else {
                        com.fongmi.android.tv.bean.Episode act = mEpisodeAdapter.getActivated();
                        if (act != null) currentId = act.getUrl();
                    }
                }
                if (mFlagAdapter != null) {
                    com.fongmi.android.tv.bean.Flag f = mFlagAdapter.getActivated();
                    if (f != null) queueFlag = f.getFlag();
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            com.fongmi.android.tv.player.music.MusicBubbleManager mgr =
                    com.fongmi.android.tv.player.music.MusicBubbleManager.get();
            mgr.showDetached(
                    url, name, TextUtils.isEmpty(getKey()) ? null : getKey(), lrc,
                    cover, queueJson, getKey(), queueFlag, TextUtils.isEmpty(currentId) ? url : currentId);
            // 悬浮球标题旁显示选集信息：当前集名 / 共 N 集
            try {
                if (mEpisodeAdapter != null) {
                    com.fongmi.android.tv.bean.Episode act = mEpisodeAdapter.getActivated();
                    int total = mEpisodeAdapter.getItemCount();
                    if (act != null && total > 0) {
                        String epName = TextUtils.isEmpty(act.getName()) ? "" : act.getName();
                        mgr.setEpisode(epName + " / 共" + total + "集");
                    } else {
                        mgr.setEpisode(null);
                    }
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 把当前详情页的剧名+选集信息刷到已显示的悬浮球，与直达播放页返回保持一致。 */
    private void refreshBubbleEpisode() {
        try {
            com.fongmi.android.tv.player.music.MusicBubbleManager mgr =
                    com.fongmi.android.tv.player.music.MusicBubbleManager.get();
            if (!mgr.isShowing()) return;
            if (mEpisodeAdapter == null) return;
            com.fongmi.android.tv.bean.Episode act = mEpisodeAdapter.getActivated();
            int total = mEpisodeAdapter.getItemCount();
            int pos = mEpisodeAdapter.getPosition();
            // 标题统一为剧名（不是选集名），与直达播放页返回一致
            String vodName = getVodName();
            if (!TextUtils.isEmpty(vodName)) mgr.setTitle(vodName);
            if (act != null && total > 0 && pos >= 0) {
                mgr.setEpisode("第 " + (pos + 1) + " 集 · 共 " + total + " 集");
                // 灰色副标题显示当前集名（如“第4集”），切集时实时更新
                if (!TextUtils.isEmpty(act.getName())) mgr.setArtist(act.getName());
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 播放链接是音乐：停掉本页播放，直接进音乐播放器（保留队列/封面/歌词/进度） */
    private void openMusicWithUrl(String musicUrl) {
        musicJumped = true;
        try { com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sLaunchedFromDetail = true;
                com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sFromDetailOrigin = true;
                com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sMusicSessionActive = true;
                com.fongmi.android.tv.service.PlaybackService.setMusicOccupied(true); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 统一播放：音乐页复用共享 ExoPlayer，此处绝不能 stop，否则会把即将播放的音乐一起停掉
        try {
            String name = getVodName();
            // 标题一律用当前详情的实时剧名，不再用 episode 名（很多源是“02.mp4【570MB】”这种文件名/大小）。
            // 每首具体歌名由音乐页从播放器 MediaMetadata 实时取。
            String lrc = "";
            try { lrc = com.fongmi.android.tv.utils.LyricsCache.get(getHistoryKey()); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            String cover = getPic();
            // 若悬浮球已持有当前歌曲封面，优先用它，避免把详情页/短剧海报当歌曲封面。
            try {
                String heldCover = com.fongmi.android.tv.player.music.MusicBubbleManager.get().getHeldCover();
                if (!TextUtils.isEmpty(heldCover)) cover = heldCover;
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            String queueJson = "";
            String queueFlag = "";
            String currentId = "";
            try {
                if (mEpisodeAdapter != null) {
                    org.json.JSONArray arr = new org.json.JSONArray();
                    java.util.List<com.fongmi.android.tv.bean.Episode> eps = mEpisodeAdapter.getItems();
                    for (com.fongmi.android.tv.bean.Episode e : eps) {
                        if (e == null) continue;
                        org.json.JSONObject o = new org.json.JSONObject();
                        o.put("url", e.getUrl());
                        o.put("name", e.getName());
                        o.put("pic", TextUtils.isEmpty(cover) ? "" : cover);
                        o.put("lrc", "");
                        arr.put(o);
                    }
                    queueJson = arr.toString();
                    com.fongmi.android.tv.utils.HandoffLog.log("Detail.openMusicWithUrl queueSize=%s", arr.length());
                    com.fongmi.android.tv.bean.Episode act = mEpisodeAdapter.getActivated();
                    if (act != null) currentId = act.getUrl();
                }
                if (mFlagAdapter != null) {
                    com.fongmi.android.tv.bean.Flag f = mFlagAdapter.getActivated();
                    if (f != null) queueFlag = f.getFlag();
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.start(this, musicUrl, name, lrc,
                    0, cover, queueJson, getKey(), queueFlag,
                    TextUtils.isEmpty(currentId) ? musicUrl : currentId);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 让音乐悬浮球遥控详情页播放层（声音由 PlaybackService 的 PlayerManager 发出） */
    private void attachBubbleControl() {
        try {
            final com.fongmi.android.tv.player.PlayerManager pm = player();
            if (pm == null) return;
            com.fongmi.android.tv.player.music.MusicBubbleManager.setExternalControl(
                new com.fongmi.android.tv.player.music.MusicBubbleManager.PlaybackControl() {
                    public boolean isPlaying() { try { return pm.isPlaying(); } catch (Throwable e) { return false; } }
                    public void play() { try { pm.play(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
                    public void pause() { try { pm.pause(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
                    public void seekTo(long ms) { try { pm.seekTo(ms); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
                    public long getPosition() { try { return pm.getPosition(); } catch (Throwable e) { return 0; } }
                    public long getDuration() { try { return pm.getDuration(); } catch (Throwable e) { return 0; } }
                    public void stop() { try { pm.stop(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
                });
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    @Override
    public void startPlayback(Result result, boolean useParse, long startPositionMs, MediaMetadata metadata) {
        // 只有「从音乐播放器返回原详情页」且共享播放器已经在正常播放时，才跳过重复 startPlayer，
        // 否则会重新 setMediaItem 造成卡断。
        // 注意：不能仅凭 sMusicSessionActive 跳过——有悬浮球时新打开的音乐详情页正处于返回态
        // 之前（returningFromMusic=false），若被跳过，音乐源不会起播、检测不到，会落进短剧/视频层。
        if (returningFromMusic) {
            try {
                androidx.media3.common.Player base = player() == null ? null : player().getPlayer();
                if (base != null && base.isPlaying() && base.getPlaybackState() == androidx.media3.common.Player.STATE_READY) {
                    com.fongmi.android.tv.utils.HandoffLog.log("Detail.startPlayback SKIP startPlayer (returningFromMusic & already playing)");
                    return;
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        // 普通视频按视频播放器播放，不显示音乐悬浮球；只有音乐跳转/从音乐页返回的场景才需要悬浮球遥控。
        startPlayer(getHistoryKey(), result, useParse, getSite().getTimeout(), startPositionMs, metadata);
        // 只有从音乐页返回(onStart 延迟任务)才显示悬浮球；这里处理新播放：
        // musicJumped 会跳到音乐播放器；其它情况都是视频，强制关闭音乐悬浮球。
        com.fongmi.android.tv.utils.HandoffLog.log("Detail.startPlayback musicJumped=%s returningFromMusic=%s",
                musicJumped, returningFromMusic);
        if (!musicJumped) {
            try {
                com.fongmi.android.tv.player.music.MusicBubbleManager mgr = com.fongmi.android.tv.player.music.MusicBubbleManager.get();
                if (returningFromMusic) {
                    // 从音乐页返回：悬浮球是详情页刚显示出来遥控播放的，绝不能关掉或清 control。
                    // delayed300 已调过 attachBubbleControl，这里完全放手。
                    com.fongmi.android.tv.utils.HandoffLog.log("Detail.startPlayback SKIP closeBubble (returningFromMusic)");
                } else {
                    com.fongmi.android.tv.utils.HandoffLog.log("Detail.startPlayback CALL closeBubble (returningFromMusic=%s)", returningFromMusic);
                    mgr.setExternalControl(null);
                    mgr.closeBubble();
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
    }

    @Override
    public boolean preloadPlayback(Result result, long startPositionMs, MediaMetadata metadata) {
        PlayerManager player = player();
        return player != null && player.preload(PlaySpec.from(result, getHistoryKey(), metadata), startPositionMs);
    }

    /**
     * 短剧多集预加载：把已解析好的多集地址一次性提交到引擎队列。
     *
     * <p>与单集 {@link #preloadPlayback} 并行使用：单集保证“下一集立刻可用”，
     * 批量补齐后续 10 集，切集时直接从磁盘缓存命中。</p>
     */
    public boolean preloadPlaybackBatch(java.util.List<Result> results, java.util.List<Episode> episodes) {
        PlayerManager player = player();
        if (player == null || results == null || results.isEmpty()) return false;
        java.util.List<PlaySpec> specs = new java.util.ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            Result result = results.get(i);
            Episode episode = episodes != null && i < episodes.size() ? episodes.get(i) : null;
            if (result == null || (episode != null && episode.isSelected())) continue;
            MediaMetadata metadata = VodPlaybackMedia.metadata(mHistory, episode);
            specs.add(PlaySpec.from(result, getHistoryKey(), metadata));
        }
        return !specs.isEmpty() && player.preloadBatch(specs);
    }

    @Override
    public void clearPreload() {
        if (service() != null && isOwner()) player().clearPreload();
    }

    @Override
    public void loadDanmaku(Result result, History history, Episode episode) {
        PlayerManager player = player();
        if (player == null) return;
        VodPlaybackMedia.searchDanmaku(result, history, episode, player::setDanmaku, player::addDanmaku);
    }

    @Override
    public void renderDetail(Vod item, History history) {
        mHistory = history;
        mBinding.swipeLayout.setRefreshing(false);
        mBinding.progressLayout.showContent();
        mBinding.name.setText(item.getName());
        // 封面优先用列表/intent 传入的 pic（播放层就是用它，正确）；
        // 部分漫画源 detailContent 返回的 pic 是 pics:// 章节图串，会加载出错图。
        String cover = getPic();
        if (android.text.TextUtils.isEmpty(cover)) cover = item.getPic();
        ImgUtil.load(item.getName(), cover, mBinding.poster, true, item.getTypeName());
        refreshPlaying();
        App.removeCallbacks(mR4);
        setArtwork(cover);
        checkKeepImg();
        setText(item);
        updateKeep();
    }

    @Override
    public void renderVodUpdate(Vod item) {
        if (!item.getId().isEmpty()) updateNavigationKey();
        renderVodMetadata(item.getName(), item.getPic());
        setText(item);
    }

    private void renderVodMetadata(String name, String pic) {
        if (name.isEmpty() && pic.isEmpty()) return;
        if (!name.isEmpty()) mBinding.name.setText(name);
        if (!pic.isEmpty()) setArtwork();
        updateKeep();
    }

    @Override
    public void renderEmptyDetail() {
        showEmpty();
    }

    @Override
    public void renderFallbackName(String name) {
        mBinding.name.setText(name);
    }

    @Override
    public void renderFlags(List<Flag> items) {
        mBinding.flag.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        mFlagAdapter.addAll(items);
        // 短剧：底部线路胶囊多条线路才显示；详情页线路列表无论几条都显示
        if (mSdFlagBtn != null) {
            mSdFlagBtn.setVisibility(items.size() > 1 ? View.VISIBLE : View.GONE);
        }
        relayoutShortDramaRows();
    }

    @Override
    public void renderEpisodes(List<Episode> items) {
        setEpisodeAdapter(items);
        refreshShortDramaInfo();
    }

    @Override
    public void renderFlagSelection(Flag item) {
        notifyItemChanged(mBinding.flag, mFlagAdapter);
        scrollToPosition(mBinding.flag, mFlagAdapter.getPosition());
    }

    @Override
    public void renderEpisodeSelection(Episode item) {
        notifyItemChanged(mBinding.episode, mEpisodeAdapter);
        scrollToPosition(mBinding.episode, mEpisodeAdapter.getPosition());
        refreshShortDramaInfo();
        refreshPlaying();
    }

    @Override
    public void renderReverseEpisodes(List<Episode> items, boolean scroll) {
        setEpisodeAdapter(items);
        if (scroll) scrollToPosition(mBinding.episode, mEpisodeAdapter.getPosition());
    }

    @Override
    public void renderQuality(Result result, boolean visible) {
        mBinding.swipeLayout.setRefreshing(false);
        mQualityAdapter.addAll(result);
        applyShortQualityChip(result);
        setQualityVisible(mShortDramaMode ? false : visible);
    }
    /** 按当前画质数据设置短剧画质胶囊（从详情页切短剧/短剧入口共用）。 */
    private void applyShortQualityChip(com.fongmi.android.tv.bean.Result result) {
        if (mSdQualityBtn == null) return;
        // 没有实际画质（空画质或仅一个无名字的占位项）就不显示画质胶囊
        boolean hasQuality = false;
        if (result != null && result.getUrl() != null && result.getUrl().getValues() != null) {
            java.util.List<com.fongmi.android.tv.bean.Value> qvs = result.getUrl().getValues();
            if (qvs.size() > 1) hasQuality = true;
            else if (qvs.size() == 1) {
                String n0 = qvs.get(0) == null ? "" : qvs.get(0).getN();
                hasQuality = !android.text.TextUtils.isEmpty(n0);
            }
        }
        mSdQualityBtn.setVisibility(hasQuality ? View.VISIBLE : View.GONE);
        if (hasQuality) {
            try {
                String q = result.getUrl().getValues().get(result.getUrl().getPosition()).getN();
                ((android.widget.TextView) mSdQualityBtn).setText(q == null || q.isEmpty() ? "画质" : q);
            } catch (Throwable ignored) { ((android.widget.TextView) mSdQualityBtn).setText("画质"); }
        }
        relayoutShortDramaRows();
    }

    @Override
    public void renderQualityVisible(boolean visible) {
        setQualityVisible(visible);
    }

    @Override
    public void renderSources(List<Vod> items) {
        mQuickAdapter.addAll(items);
        mBinding.quick.setVisibility(mQuickAdapter.isEmpty() ? View.GONE : View.VISIBLE);
        if (isQuickSearchVisible()) mQuickSearchDialog.addAll(items);
    }

    @Override
    public void renderHistory(History history) {
        mHistory = history;
        mBinding.control.action.opening.setText(history.getOpening() <= 0 ? getString(R.string.play_op) : Util.timeMs(history.getOpening()));
        mBinding.control.action.ending.setText(history.getEnding() <= 0 ? getString(R.string.play_ed) : Util.timeMs(history.getEnding()));
        PlayerManager player = player();
        if (player != null) player.setSpeed(SpeedSetting.getPlayback());
        setScale(getScale());
    }

    @Override
    public void renderUseParse(boolean useParse) {
        setUseParse(useParse);
        mBinding.control.action.parse.setVisibility(isUseParse() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void renderArtwork(String url) {
        setArtwork(url);
    }

    @Override
    public void renderDescription(String desc) {
        setText(mBinding.content, 0, desc);
    }

    @Override
    public void renderPlaybackMetadata(MediaMetadata metadata) {
        if (service() != null && isOwner()) player().setMetadata(metadata);
        // 顶栏标题/分辨率统一由 updateOsd 同步（与屏显同源），元数据回调不再写入
    }

    @Override
    public void onDetailFallbackScheduled() {
        App.post(mR4, 10000);
    }

    @Override
    public void onDetailFallbackCancelled() {
        App.removeCallbacks(mR4);
    }

    @Override
    public void onSearchStarted(String keyword) {
    }

    @Override
    public void onSearchResult() {
        App.removeCallbacks(mR4);
    }

    @Override
    public void showDetailMessage(String msg) {
        Notify.show(msg);
    }

    @Override
    public void showSwitchLine(Flag flag) {
        Notify.show(getString(R.string.play_switch_flag, flag.getFlag()));
    }

    @Override
    public void showSwitchSource(Vod item) {
        Notify.show(getString(R.string.play_switch_site, item.getSiteName()));
    }
    @Override
    public void showSwitchSource(Vod item, String reason) {
        if (reason == null || reason.isEmpty()) { showSwitchSource(item); return; }
        Notify.show(getString(R.string.play_switch_site_reason, reason, item.getSiteName()));
    }
    @Override
    public void showEpisodeReady(Episode item) {
        // 短剧刷集不提示
        if (mShortDramaMode) return;
        Notify.show(getString(R.string.play_ready, item.getName()));
    }

    @Override
    public void showNoNext(boolean reversed) {
        if (mShortDramaMode) return;
        Notify.show(reversed ? R.string.error_play_prev : R.string.error_play_next);
    }

    @Override
    public void showNoPrev(boolean reversed) {
        if (mShortDramaMode) return;
        Notify.show(reversed ? R.string.error_play_next : R.string.error_play_prev);
    }

    @Override
    public void finishVod() {
        finish();
    }

    private void checkId() {
        // 短剧推荐流(feed)：解析作品列表，强制进短剧全屏模式
        if (getIntent().getBooleanExtra("short_drama_feed", false)) {
            mFeedMode = true;
            try {
                String clsJson = getIntent().getStringExtra("sd_classes");
                if (!android.text.TextUtils.isEmpty(clsJson)) {
                    com.fongmi.android.tv.bean.Class[] clsArr = new com.google.gson.Gson().fromJson(clsJson, com.fongmi.android.tv.bean.Class[].class);
                    if (clsArr != null) mSdClasses = new java.util.ArrayList<>(java.util.Arrays.asList(clsArr));
                }
                String feedJson = getIntent().getStringExtra("feed_vods");
                if (feedJson != null) {
                    com.fongmi.android.tv.bean.Vod[] arr = new com.google.gson.Gson().fromJson(feedJson, com.fongmi.android.tv.bean.Vod[].class);
                    if (arr != null) mFeedVods = new java.util.ArrayList<>(java.util.Arrays.asList(arr));
                }
                String sdCat = getIntent().getStringExtra("sd_class_name");
                if (!android.text.TextUtils.isEmpty(sdCat)) {
                    for (com.fongmi.android.tv.bean.Class c : mSdClasses) {
                        if (c != null && sdCat.equals(c.getTypeName())) { mFeedCurrentClass = c; break; }
                    }
                }
            } catch (Throwable e) {
                com.fongmi.android.tv.utils.SilentCatch.on(e);
            }
        }
        mMusicDirect = getIntent().getBooleanExtra("music_direct", false);
        // 小说直达：分类页已判定为小说，本页只做后台解析，禁止被短剧/音乐误判抢走
        novelDirect = getIntent().getBooleanExtra("novel_direct", false);
        // 漫画直达：分类页已判定为漫画，同上，只做后台解析
        comicDirect = getIntent().getBooleanExtra("comic_direct", false);
        if (novelDirect || comicDirect) {
            mShortDramaMode = false;
            shortDramaShape = false;
        }
        // 「前台直达 + 后台详情」：本详情页刚被启动、还在前台的第一时间把音乐页拉到前台，
        // 让用户立即看到播放页(标题/封面 + loading)，本页退到后台继续解析起播共享播放器。
        // 音乐页带 music_wait_detail=true，不会自己重复解析；本页起播后由 onMusicDetectedListener 推数据给它复用。
        if (mMusicDirect && getIntent().getBooleanExtra("music_bg_launch", false)) {
            // 音乐页启动后会盖在本页之上，本页自然退到后台；返回时音乐页 finish 自然回到本详情页。
            // ★ 必须同步立即启动：用 post 会等到本页首帧绘制后才起音乐页，用户会先看到详情页闪一下。
            //   在 initView(checkId) 阶段直接 startActivity，音乐页在本页可见前就已在前台，杜绝闪烁。
            try { launchWaitingMusicPlayer(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        if (getIntent().getBooleanExtra("drama_return_detail", false)) {
            stayOnDetailOnce = true;
            shortDramaShape = !getKey().startsWith("hk_") && com.fongmi.android.tv.utils.ShortDramaHelper.isPluginShortDramaBySite(getKey());
        }
        // 从独立短剧播放器返回：本次只停在详情页，不自动进短剧全屏播放
        boolean dramaReturnDetail = getIntent().getBooleanExtra("drama_return_detail", false);
        mShortDramaMode = getIntent().getBooleanExtra("short_drama", false)
                || (!dramaReturnDetail && !getKey().startsWith("hk_") && com.fongmi.android.tv.utils.ShortDramaHelper.isPluginShortDramaBySite(getKey()));
        // 音乐入口优先：same site 可能同时命中短剧插件判断，但列表已判定为音乐，
        // 这里必须强制关掉短剧模式，否则会错误进入短剧播放器。
        if (mMusicDirect) mShortDramaMode = false;
        // 小说直达优先：分类页已判定为小说，强制关掉短剧模式，避免被短剧播放器抢走
        if (novelDirect) mShortDramaMode = false;
        // 漫画直达优先：同上
        if (comicDirect) mShortDramaMode = false;
        // 短剧详情页视频区高度统一 40%（与普通详情页同一布局，只是竖屏剧画面更高）
        if (mShortDramaMode) shortDramaShape = true;
        if (mShortDramaMode) {
            getIntent().putExtra("short_drama", true);
            // 保活型直达短剧：标记为本页短剧模式，返回时退出短剧模式回本页详情页（保活、不新开页）
            if (getIntent().getBooleanExtra("short_drama_keep_alive", false)) dramaModeFromFunc = true;
            // 短剧统一竖屏：横屏视频也套进竖屏播放器
            setRequestedOrientation(PlaybackOrientation.getEnterFullscreenOrientation(true));
        }
        setupShortDramaOverlay();
        // 音乐入口：不再进页即全屏。保留 music_direct 仅用于强制音乐检测 + 屏蔽短剧误判，
        // 页面以普通竖屏详情页形态加载，检测出音乐后由 onMusicDetectedListener 跳播放页。
        // （原 here-enterFullscreen 会导致横屏中转 + 视频层加载音频源显示 0KB/s 加载圈）
        // 初始就把视频区高度按短剧/普通定死（40%/30%），不依赖视频加载后动态跳变
        applyInitialVideoHeight();
        if (getIntent().getBooleanExtra("hk_direct_play", false)) {
            playHkDirect();
            return;
        }
        // 小说直达：与音乐同构，本页留在后台走完整详情流程，同步拉起前台小说阅读器；
        // 阅读器自己后台拉详情渲染，返回时自然回到本详情页（栈回退）。
        if (novelDirect) {
            try { setupNovelDirectCover(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            if (getIntent().getBooleanExtra("novel_bg_launch", false)) {
                try { launchWaitingNovelReader(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }
        }
        // 漫画直达：与小说同构，本页留在后台走完整详情流程，同步拉起前台漫画阅读器
        if (comicDirect) {
            try { setupNovelDirectCover(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            if (getIntent().getBooleanExtra("comic_bg_launch", false)) {
                try { launchWaitingComicReader(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }
        }
        mVod.checkId();
    }

    /**
     * 海阔选集直达：用 intent 里的选集列表合成详情，随即播放选中集。
     * 支持两种载荷（与海阔 PlayerChooser 同口径）：
     * 扁平 [{name,url,pic}] 单线路；{flags:[{name,episodes:[...]}]} 多线路（按线路名选中）。
     */
    private void playHkDirect() {
        showProgress();
        // 播放器服务未就绪时先挂起：与 xingchen playDirect 同口径，避免在 onCreate 里对空 player 跑详情/选集链
        if (service() == null) {
            mPendingHkDirect = true;
            return;
        }
        mPendingHkDirect = false;
        // 代理形态的加密内容先预热（其它规则内部 no-op）
        com.fongmi.android.tv.api.hk.HkProxyPrewarm.prewarm(getKey(), getId());
        String lineName = Objects.toString(getIntent().getStringExtra("hk_line"), "");
        int idx = getIntent().getIntExtra("hk_episode_idx", 0);
        java.util.List<Flag> flags = new java.util.ArrayList<>();
        int selectedFlag = 0;
        try {
            String json = Objects.toString(getIntent().getStringExtra("hk_episodes"), "");
            String ref = Objects.toString(getIntent().getStringExtra("hk_episodes_ref"), "");
            if (!ref.isEmpty()) {
                String parked = HK_EPISODES_STORE.get(ref);
                if (parked != null) json = parked;
                else if (TextUtils.isEmpty(json)) {
                    // 仓里取不到（进程重启/已被淘汰）不许静默无集
                    android.widget.Toast.makeText(this, "选集数据已失效，请返回重新打开", android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            String t = json == null ? "" : json.trim();
            if (t.startsWith("{")) {
                org.json.JSONObject root = new org.json.JSONObject(t);
                org.json.JSONArray arr = root.optJSONArray("flags");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        org.json.JSONObject fo = arr.optJSONObject(i);
                        if (fo == null) continue;
                        String fname = fo.optString("name", "线路" + (i + 1));
                        Flag flag = new Flag(fname);
                        org.json.JSONArray eps = fo.optJSONArray("episodes");
                        if (eps != null) {
                            for (int j = 0; j < eps.length(); j++) {
                                org.json.JSONObject o = eps.optJSONObject(j);
                                if (o == null) continue;
                                String url = o.optString("url", "");
                                if (TextUtils.isEmpty(url)) continue;
                                String nm = o.optString("name", "");
                                boolean fallbackName = TextUtils.isEmpty(nm);
                                if (fallbackName) nm = String.format(java.util.Locale.getDefault(), "%02d", flag.getEpisodes().size() + 1);
                                Episode ep = Episode.create(nm, url);
                                if (fallbackName) ep.setNumberName(true);
                                flag.getEpisodes().add(ep);
                            }
                        }
                        if (flag.getEpisodes().isEmpty()) continue;
                        flags.add(flag);
                        if (TextUtils.equals(fname, lineName)) selectedFlag = i;
                    }
                }
            } else {
                Flag flag = new Flag(TextUtils.isEmpty(lineName) ? "默认" : lineName);
                org.json.JSONArray arr = new org.json.JSONArray(TextUtils.isEmpty(t) ? "[]" : t);
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String url = o.optString("url", "");
                    if (TextUtils.isEmpty(url)) continue;
                    String nm = o.optString("name", "");
                    boolean fallbackName = TextUtils.isEmpty(nm);
                    if (fallbackName) nm = String.format(java.util.Locale.getDefault(), "%02d", flag.getEpisodes().size() + 1);
                    Episode ep = Episode.create(nm, url);
                    if (fallbackName) ep.setNumberName(true);
                    flag.getEpisodes().add(ep);
                }
                if (!flag.getEpisodes().isEmpty()) flags.add(flag);
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (flags.isEmpty()) {
            Flag flag = new Flag(TextUtils.isEmpty(lineName) ? "默认" : lineName);
            flag.getEpisodes().add(Episode.create(getName(), getId()));
            flags.add(flag);
        }
        if (selectedFlag < 0 || selectedFlag >= flags.size()) selectedFlag = 0;
        Flag active = flags.get(selectedFlag);
        if (active.getEpisodes().isEmpty()) active.getEpisodes().add(Episode.create(getName(), getId()));
        Vod vod = new Vod();
        vod.setId(getId());
        vod.setName(getName());
        vod.setPic(getPic());
        vod.setFlags(flags);
        // 直连会话：只画详情/选集，不跑 restoreDetail/seamless 自动点火，全程只发一次解析请求
        // 注意：detailLoaded 的 directSession 分支已修复，会主动渲染第一路选集
        mVod.beginDirectSession();
        try {
            mVod.onDetailResult(new VodDetailResult(getKey(), getId(), Result.vod(vod)));
            // 多线路或选中的不是第一路时，显式切到目标线路
            if (flags.size() > 1 || selectedFlag > 0) mVod.selectFlag(active);
            // 直连固定播 intent 里的 getId()：按 URL 命中选集，命中不了才退回 idx
            int target = -1;
            for (int i = 0; i < active.getEpisodes().size(); i++) {
                if (TextUtils.equals(active.getEpisodes().get(i).getUrl(), getId())) {
                    target = i;
                    break;
                }
            }
            if (target < 0) target = idx >= 0 && idx < active.getEpisodes().size() ? idx : 0;
            // 接管模式：小程序从详情页进短剧，选集已用 hk_episodes 构建好，
            // 但播放器要复用共享播放器实现无缝——这里只选中集、不重新解析起播，
            // 直接把本页 PlayerView 挂到仍在播放的共享播放器上。
            if (getIntent().getBooleanExtra("adopt_playback", false)) {
                VodPlayRequest direct = mVod.selectDirectEpisode(active.getEpisodes().get(target));
                // 若共享播放器确实还在播，直接挂载实现无缝；否则回退到正常起播。
                boolean adopted = false;
                try {
                    if (service() != null && player() != null && player().hasPlaySpec()) {
                        adoptPlaybackOnce = true;
                        onPlaybackSessionAdopted();
                        adopted = true;
                    }
                } catch (Throwable t) {
                    com.fongmi.android.tv.utils.SilentCatch.on(t);
                }
                if (!adopted && direct != null) playDirect(direct);
            } else {
                VodPlayRequest direct = mVod.selectDirectEpisode(active.getEpisodes().get(target));
                if (direct != null) playDirect(direct);
            }
        } finally {
            mVod.endDirectSession();
        }
    }

    /** 与 xingchen playDirect 同款：直连解析并投递，不经 ViewModel 的取消/覆盖调度。 */
    private void playDirect(VodPlayRequest request) {
        Task.execute(() -> {
            ListenableFutureTask<Result> task = ListenableFutureTask.create(
                    () -> SiteApi.playerContent(request.getKey(), request.getFlag(), request.getId()));
            FluentFuture<Result> future = FluentFuture.from(task)
                    .withTimeout(Constant.TIMEOUT_VOD, TimeUnit.MILLISECONDS, Task.scheduler());
            future.addCallback(Task.<Result>callback(
                    result -> App.post(() -> deliverDirectResult(request, result)),
                    error -> App.post(() -> deliverDirectResult(request, toErrorResult(error)))),
                    MoreExecutors.directExecutor());
            task.run();
        });
    }

    private static Result toErrorResult(Throwable error) {
        if (error instanceof ExtractException) return Result.error(error.getMessage());
        return Result.error(error.getMessage() != null ? error.getMessage() : "播放失败，请重试");
    }

    private void deliverDirectResult(VodPlayRequest request, Result result) {
        if (isFinishing() || isDestroyed() || service() == null) return;
        try {
            com.fongmi.android.tv.read.ReadingSession session =
                    com.fongmi.android.tv.read.ReadingGate.extract(result);
            if (session != null) {
                com.fongmi.android.tv.read.ReadingRouter.openReadingWithStartPage(this, session, session.startPage);
                return;
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        mVod.onPlaybackResult(new PlaybackResult<>(request, result));
    }

    private void checkLand() {
        if (isPort() && ResUtil.isLand(this)) enterFullscreen();
    }

    private void showEmpty() {
        showError(getString(R.string.error_detail));
        mBinding.swipeLayout.setEnabled(true);
        mBinding.progressLayout.showEmpty();
    }

    private void setText(Vod item) {
        setText(mBinding.site, 0, getSite().getName());
        setText(mBinding.director, R.string.detail_director, value(item.getDirector()));
        setText(mBinding.actor, R.string.detail_actor, value(item.getActor()));
        setText(mBinding.content, R.string.detail_content, value(item.getContent()));
        // 备注 / 年份 / 地区 / 类型 合并为一行：全部带前缀，年份只出现一次，空数据显示「暂无」
        String year = "0".equals(item.getYear()) ? "" : item.getYear();
        String remark = getString(R.string.detail_remark, value(item.getRemarks()))
                + " · " + getString(R.string.detail_year, value(year))
                + " · " + getString(R.string.detail_area, value(item.getArea()))
                + " · " + getString(R.string.detail_type, value(item.getTypeName()));
        mBinding.remark.setText(remark);
        mBinding.other.setVisibility(View.GONE);
    }
    /** 空数据显示「暂无」 */
    private String value(String text) {
        return TextUtils.isEmpty(text) ? getString(R.string.detail_none) : text;
    }

    private void setText(TextView view, int resId, String text) {
        if (TextUtils.isEmpty(text) && !TextUtils.isEmpty(view.getText())) return;
        view.setText(Sniffer.buildClickable(resId > 0 ? getString(resId, text) : text, this::clickableSpan), TextView.BufferType.SPANNABLE);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        if (view == mBinding.content) setContentVisible();
        view.setLinkTextColor(Color.WHITE);
        CustomMovement.bind(view);
    }

    private void setContentVisible() {
        mBinding.contentLayout.setVisibility(mBinding.content.getVisibility());
    }

    private ClickableSpan clickableSpan(Result result) {
        return new ClickableSpan() {
            @Override
            public void onClick(@NonNull View view) {
                FolderActivity.start(getActivity(), getKey(), result);
                ((TextView) view).setMaxLines(Integer.MAX_VALUE);
                setRedirect(true);
            }
        };
    }

    private void setOther(TextView view, Vod item) {
        StringBuilder sb = new StringBuilder();
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (!item.getArea().isEmpty()) parts.add(item.getArea());
        if (!item.getTypeName().isEmpty()) parts.add(item.getTypeName());
        sb.append(android.text.TextUtils.join(" · ", parts));
        view.setVisibility(sb.length() == 0 ? View.GONE : View.VISIBLE);
        view.setText(sb.toString());
    }

    @Override
    public void onItemClick(Flag item) {
        resetPlaybackGuards();
        mVod.selectFlag(item);
    }

    @Override
    public void onItemClick(Episode item) {
        boolean entered = shouldEnterFullscreen(item);
        resetPlaybackGuards();
        mVod.selectEpisode(item);
    }

    @Override
    public void onItemClick(Result result) {
        resetPlaybackGuards();
        mVod.selectQuality(result);
    }

    @Override
    public void onItemClick(Vod item) {
        mVod.selectSource(item);
    }
    /** 详情页选集分页 tab：点击滚动定位到对应集（逻辑分页，不改变 EpisodeAdapter）。 */
    private static final int EPISODE_TAB_SIZE = 20;
    private void setupEpisodeTabs(java.util.List<com.fongmi.android.tv.bean.Episode> items) {
        com.google.android.material.tabs.TabLayout tabs = mBinding.episodeTabs;
        if (tabs == null) return;
        if (items == null || items.size() < EPISODE_TAB_SIZE) {
            tabs.setVisibility(View.GONE);
            return;
        }
        tabs.setVisibility(View.VISIBLE);
        tabs.removeAllTabs();
        int pageCount = (items.size() + EPISODE_TAB_SIZE - 1) / EPISODE_TAB_SIZE;
        for (int p = 0; p < pageCount; p++) {
            int start = p * EPISODE_TAB_SIZE + 1;
            int end = Math.min(items.size(), (p + 1) * EPISODE_TAB_SIZE);
            com.google.android.material.tabs.TabLayout.Tab tab = tabs.newTab().setText(start + " - " + end);
            tabs.addTab(tab);
        }
        // 定位到当前播放集所在页
        int cur = mEpisodeAdapter == null ? 0 : mEpisodeAdapter.getPosition();
        int curPage = Math.min(pageCount - 1, Math.max(0, cur / EPISODE_TAB_SIZE));
        tabs.selectTab(tabs.getTabAt(curPage), true);
        // 点击 tab：滚动列表到该页第一集
        tabs.clearOnTabSelectedListeners();
        tabs.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab tab) {
                int pos = tab.getPosition() * EPISODE_TAB_SIZE;
                try { mBinding.episode.scrollToPosition(Math.min(pos, items.size() - 1)); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }
            @Override public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab tab) { }
            @Override public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab tab) {
                int pos = tab.getPosition() * EPISODE_TAB_SIZE;
                try { mBinding.episode.scrollToPosition(Math.min(pos, items.size() - 1)); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }
        });
    }
    private void setEpisodeAdapter(List<Episode> items) {
        mBinding.control.action.episodes.setVisibility(items.size() < 2 ? View.GONE : View.VISIBLE);
        mBinding.control.next.setVisibility(items.size() < 2 ? View.GONE : View.VISIBLE);
        mBinding.control.prev.setVisibility(items.size() < 2 ? View.GONE : View.VISIBLE);
        mBinding.reverse.setVisibility(items.size() < 2 ? View.GONE : View.VISIBLE);
        mBinding.episode.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        mBinding.download.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        mBinding.more.setVisibility(items.size() < 10 ? View.GONE : View.VISIBLE);
        // 选集>=2 用等宽胶囊（多列对齐）；仅1集时按文字自适应，避免固定宽度留白
        mEpisodeAdapter.setFixedChipWidth(items.size() >= 2);
        mEpisodeAdapter.addAll(items);
        setupEpisodeTabs(items);
        refreshShortDramaInfo();
        refreshPlaying();
        // 选集到位后补一次短剧判定（onSizeChanged 可能先于详情到达，时长/集数当时还取不到）
        maybePromoteShortDrama();
    }

    private void refreshPlaying() {
        if (mEpisodeAdapter == null || mEpisodeAdapter.isEmpty()) {
            mBinding.playing.setVisibility(View.GONE);
            return;
        }
        mBinding.playing.setVisibility(View.VISIBLE);
        mBinding.playing.setText(getString(R.string.detail_playing, mEpisodeAdapter.getPosition() + 1));
    }

    private void setQualityVisible(boolean visible) {
        mBinding.qualityTitle.setVisibility(visible ? View.VISIBLE : View.GONE);
        mBinding.quality.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void onName() {
        String name = mBinding.name.getText().toString();
        Notify.show(getString(R.string.detail_search, name));
        showQuickSearch(name);
        mVod.search(name);
    }

    private void showQuickSearch(String keyword) {
        mQuickSearchKeyword = TextUtils.isEmpty(mQuickSearchKeyword) ? keyword : mQuickSearchKeyword;
        mQuickSearchDialog = QuickSearchDialog.create()
                .title(getString(R.string.detail_search, mQuickSearchKeyword))
                .keyword(mQuickSearchKeyword)
                .listener(this)
                .searchListener(this::onQuickSearch)
                .items(mQuickAdapter.getItems());
        mQuickSearchDialog.show(this);
    }

    private void onQuickSearch(String keyword) {
        mQuickSearchKeyword = keyword;
        mVod.search(keyword);
    }

    private boolean isQuickSearchVisible() {
        return mQuickSearchDialog != null && mQuickSearchDialog.isActive();
    }

    private void onDownload() {
        String url = service() != null && isOwner() && player() != null ? player().getUrl() : null;
        if (TextUtils.isEmpty(url)) {
            Notify.show(R.string.detail_download_play_first);
            return;
        }
        if (!DownloadManager.isSupported(url)) {
            Notify.show(R.string.detail_download_unsupported);
            return;
        }
        Map<String, String> headers = player().getHeaders();
        String name = getVodName();
        if (mEpisodeAdapter.getItemCount() > 0) {
            Episode episode = mEpisodeAdapter.getActivated();
            if (episode != null && !episode.getName().isEmpty()) name += " - " + episode.getName();
        }
        final String link = url;
        final String fileName = name;
        final Map<String, String> requestHeaders = headers;
        DialogThemeHelper.builder(this).setTitle(R.string.detail_download).setMessage(getString(R.string.detail_download_confirm, fileName)).setNegativeButton(R.string.dialog_negative, null).setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
            DownloadManager.get().add(link, fileName, requestHeaders);
            Notify.show(R.string.detail_download_added);
        }).show();
    }

    private void onMore() {
        // 小程序短剧无历史记录对象时 mHistory 为 null，需空值保护，否则点选集胶囊直接崩溃
        boolean revSort = mHistory != null && mHistory.isRevSort();
        EpisodeGridDialog.create().reverse(revSort).shortDrama(false).episodes(mEpisodeAdapter.getItems()).show(this);
    }

    /** 短剧「更多」功能菜单：只放右侧/底部没有的功能 */
    private void showShortMoreMenu() {
        java.util.List<String> items = java.util.Arrays.asList(
                "下载本集", "画面比例",
                com.fongmi.android.tv.setting.DanmakuSetting.isShow() ? "关闭弹幕" : "开启弹幕",
                "弹幕设置", "视频信息", "切换解码", "重置播放", "复制播放地址");
        com.fongmi.android.tv.ui.dialog.MusicOptionsAlertDialog.create("更多功能", items, -1, which -> {
            switch (which) {
                case 0: onDownload(); break;
                case 1: onScale(); break;
                case 2: onDanmakuShow(); break;
                case 3: onDanmaku(); break;
                case 4: onInfo(); break;
                case 5: onDecode(); break;
                case 6: onReset(); break;
                case 7: onCopy(); break;
            }
        }).show(getSupportFragmentManager(), "short_more");
    }

    private void onActor() {
        mBinding.actor.setMaxLines(mBinding.actor.getMaxLines() == 1 ? Integer.MAX_VALUE : 1);
    }

    private void onDirector() {
        mBinding.director.setMaxLines(mBinding.director.getMaxLines() == 1 ? Integer.MAX_VALUE : 1);
    }

    private void onContent() {
        mBinding.content.setMaxLines(mBinding.content.getMaxLines() == 1 ? Integer.MAX_VALUE : 1);
    }

    private void onReverse() {
        mVod.setRevSort(mHistory == null || !mHistory.isRevSort());
        mVod.reverseEpisode(false);
    }

    private boolean onChange() {
        mVod.manualSwitchSource();
        return true;
    }

    private boolean onCopy() {
        Util.copy(mBinding.content.getText().toString());
        return true;
    }

    private void onBack() {
        if (isFullscreen()) exitFullscreen();
        else finish();
    }

    /** 功能条图标常显后，数据未就绪时点击给提示而不是崩溃。 */
    private void onNoData() {
        Notify.show(R.string.error_detail);
    }

    private void onCast() {
        // 无播放器或无播放链接时，提示暂无播放数据，不再弹投屏对话框报错
        if (player() == null || android.text.TextUtils.isEmpty(player().getUrl())) { onNoData(); return; }
        CastDialog.create(player()).history(mHistory).show(this);
    }

    private void onInfo() {
        // 与其他功能图标一致：无播放器或无播放链接时提示暂无，不再弹空详情/崩溃
        if (player() == null || android.text.TextUtils.isEmpty(player().getUrl())) { onNoData(); return; }
        InfoDialog.create(player()).show(this);
    }

    private void onKeep() {
        // 功能条常显后需防空：详情未加载完成时没有 mHistory，收藏会 NPE
        if (mHistory == null) { onNoData(); return; }
        Keep keep = Keep.find(getHistoryKey());
        Notify.show(keep != null ? R.string.keep_del : R.string.keep_add);
        if (keep != null) keep.delete();
        else createKeep();
        checkKeepImg();
    }

    private void checkPlay() {
        setR1Callback();
        if (player().isPlaying()) onPaused();
        else if (player().isEmpty()) onRefresh();
        else onPlay();
    }

private void checkNext() {
        checkNext(true);
    }
    private void checkNext(boolean notify) {
        setR1Callback();
        mVod.nextEpisode(notify);
        refreshBubbleEpisode();
    }
    private void checkPrev() {
        setR1Callback();
        mVod.prevEpisode(true);
        refreshBubbleEpisode();
    }
    private void onSetting() {
        if (player() == null) { onNoData(); return; }
        ControlDialog.create().parent(mBinding).parse(isUseParse()).player(player()).show(this);
    }

    private void onLock() {
        setLock(!isLock());
        setRequestedOrientation(getLockOrient());
        mKeyDown.setLock(isLock());
        checkLockImg();
        if (mShortDramaMode) updateShortDramaLockUi();
        else showControl();
    }

    private void onRotate() {
        // 功能栏「短剧」图标：原地进入短剧模式（与分类页直达同构），不再新开 DramaPlayerActivity。
        // 结构对齐 A：共用本页 PlayerView/Surface，进出短剧只切 UI 形态，播放器零交接，无黑屏空窗。
        // （feed 二层路径 startFromFeed 与小程序 hk 直达仍走 DramaPlayerActivity，不受影响。）
        if (mBinding == null || (mHistory == null && player() == null)) {
            onNoData();
            return;
        }
        setR1Callback();
        String key = getKey();
        String id = getId();
        if (TextUtils.isEmpty(key) || TextUtils.isEmpty(id)) {
            onNoData();
            return;
        }
        // 落库当前集数+进度：退出短剧回详情时历史进度与现在一致。
        try { saveProgressNow(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 与 feed 点击进入共用同一套逻辑（enterShortDramaPlayer），仅返回去向不同（回详情页）
        enterShortDramaPlayer(false);
    }

    /** 退出功能图标进入的短剧模式，回到同一个详情页（播放器保活，不finish、不传数据）。 */
    private void exitDramaModeToDetail() {
        dramaModeFromFunc = false;
        mShortDramaMode = false;
        getIntent().putExtra("short_drama", false);
        getIntent().putExtra("short_drama_keep_alive", false);
        if (isLock()) { setLock(false); if (mKeyDown != null) mKeyDown.setLock(false); }
        if (mShortUi != null) { mShortUi.setVisibility(View.GONE); }
        releaseShortDramaPreload();
        releaseSdPreviewCover();
        App.removeCallbacks(mShortUiHide);
        exitFullscreen();
        checkLockImg();
        // 原地切换补丁：短剧模式下视频高度被改成 40% 短剧形态，退出全屏后
        // mFrameParams 恢复的是旧值，这里重新按 30% 详情形态定高，防止高度残留。
        try { applyInitialVideoHeight(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 播放器继续播，不 pause、不 stop、不重新起播；只把UI切回详情页视图
    }
    /**
     * 统一入口：原地进入短剧播放器。
     * feed 第一层点击 ＆ 详情页短剧图标 共用这同一套逻辑——不新开 Activity、不交接播放器，零黑屏。
     * 两路唯一差别是「返回去向」：fromFeed=true 返回回 feed 作品流；false 返回回详情页。
     *
     * @param fromFeed true=从 feed 作品流点击进入；false=从详情页短剧图标进入
     */
    private void enterShortDramaPlayer(boolean fromFeed) {
        if (mBinding == null) return;
        // ── 两路共用的进入动作 ──
        mShortDramaMode = true;
        getIntent().putExtra("short_drama", true);
        // 仅详情页图标进入时标记 keep_alive（重建后仍回详情页）；feed 进入不标记，否则返回会误去详情页
        getIntent().putExtra("short_drama_keep_alive", !fromFeed);
        if (mShortUi == null) setupShortDramaOverlay();
        applyShortDramaPreload();
        // 换源胶囊只在 feed 作品流层显示
        if (mSdChangeSource != null) mSdChangeSource.setVisibility(View.GONE);
        // ── 唯一差别：返回去向 ──
        mPlayerFromFeed = fromFeed;
        dramaModeFromFunc = !fromFeed;
        if (fromFeed) mFeedMode = false; // 从作品流进入 → 切集模式
        // ── 两路共用的收尾：刷新短剧UI + 进全屏 ──
        refreshShortDramaInfo();
        relayoutShortDramaRows();
        enterShortDramaFullscreen();
        com.fongmi.android.tv.utils.HandoffLog.force("ShortDrama.enterInPlace fromFeed=%s id=%s ep=%d",
                fromFeed, getId(), mEpisodeAdapter == null ? -1 : mEpisodeAdapter.getPosition());
    }
    /**
     * 短剧播放器（由 feed 进入）→ 返回 feed 作品流第一层。原地恢复，不 finish、播放器继续播。
     */
    private void exitShortDramaPlayerToFeed() {
        mPlayerFromFeed = false;
        mFeedMode = true;
        getIntent().putExtra("from_feed", true);
        if (mSdChangeSource != null) mSdChangeSource.setVisibility(View.VISIBLE);
        // 作品索引对齐到正在播的这部，上滑切下一部不跳位
        int idx = findFeedIndexById(getId());
        if (idx >= 0) mFeedIndex = idx;
        if (isLock()) { setLock(false); if (mKeyDown != null) mKeyDown.setLock(false); }
        refreshShortDramaInfo();
        relayoutShortDramaRows();
        showShortRail();
        com.fongmi.android.tv.utils.HandoffLog.force("ShortDrama.exitToFeed id=%s index=%d", getId(), mFeedIndex);
    }
    /** 按 id 在 feed 列表里找作品下标，找不到返回 -1。 */
    private int findFeedIndexById(String id) {
        if (id == null || mFeedVods == null) return -1;
        for (int i = 0; i < mFeedVods.size(); i++) {
            if (id.equals(mFeedVods.get(i).getId())) return i;
        }
        return -1;
    }

    /** 短剧模式全屏播放（对齐原生短剧进入路径：全屏容器 + 竖屏方向锁定）。 */
    private void enterShortDramaFullscreen() {
        // 不再因 player 状态拦截短剧 UI：播放走 PlaybackService 托管时，
        // player()/isEmpty() 可能在切源瞬间短暂不可用，导致点了短剧图标却没反应。
        // 短剧 UI 与视频层绑定，player 稍后就绪会自然接到同一 PlayerView。
        if (mShortUi == null) return;
        if (!isFullscreen()) enterFullscreen();
        if (mShortUi != null) mShortUi.setVisibility(View.VISIBLE);
        showShortRail();
        setRequestedOrientation(PlaybackOrientation.getEnterFullscreenOrientation(true));
    }

    private void onTrack(View view) {
        if (player() == null) { onNoData(); return; }
        TrackDialog.create().type(Integer.parseInt(view.getTag().toString())).player(player()).view(mBinding.player.getSubtitleView()).show(this);
        hideControl();
    }

    /** 详情页点击「音频」：把当前正在播放的音频直链交给音乐播放器。
     *  先把本页播放停掉、并把当前进度带过去，避免两个播放器同时出声且从头播。 */
    private void onAudio() {
if (player() == null) { onNoData(); return; }
        String url = player().getUrl();
        if (TextUtils.isEmpty(url)) { onNoData(); return; }
        long position = 0;
        try { position = player().getPosition(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 取回 spider 解析时缓存的 lrc 歌词（按解析 key 索引）
        String lrc = com.fongmi.android.tv.utils.LyricsCache.get(player().getKey());
        if (TextUtils.isEmpty(lrc)) lrc = com.fongmi.android.tv.utils.LyricsCache.get(url);
        // 歌名优先用当前选集名（如“黄昏”），其次是剧名，避免把整段标题塞进音乐页
        String name = getVodName();
        try {
            if (mEpisodeAdapter != null) {
                com.fongmi.android.tv.bean.Episode ep = mEpisodeAdapter.getActivated();
                if (ep != null && !TextUtils.isEmpty(ep.getName())) name = ep.getName();
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 封面：若当前正在播的是音乐且悬浮球已持有歌曲封面，用歌曲封面；
        // 否则用剧集海报（从视频/短剧「音频」按钮进来时，海报就是这部剧的图）。
        String cover = getPic();
        try {
            String heldCover = com.fongmi.android.tv.player.music.MusicBubbleManager.get().getHeldCover();
            if (!TextUtils.isEmpty(heldCover) && com.fongmi.android.tv.service.PlaybackService.isMusicOccupied()) cover = heldCover;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 选集队列：把剧集列表(名称+选集原始url)编码成 JSON 传给音乐播放器。
        // ★ 关键：选集的 url 是 spider 的原始 id（如 base64 串），不是直链；
        //   音乐播放器需要用 siteKey+flag 调 SiteApi.playerContent 才能解析出真实直链+header。
        String queueJson = "";
        String queueFlag = "";
        try {
            if (mEpisodeAdapter != null) {
                org.json.JSONArray arr = new org.json.JSONArray();
                java.util.List<com.fongmi.android.tv.bean.Episode> eps = mEpisodeAdapter.getItems();
                for (com.fongmi.android.tv.bean.Episode e : eps) {
                    if (e == null) continue;
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("url", e.getUrl());
                    o.put("name", e.getName());
                    // 每集的封面用剧集海报兜底；歌词优先取该集缓存（若源已解析）
                    String epPic = TextUtils.isEmpty(getPic()) ? "" : getPic();
                    String epLrc = "";
                    try {
                        epLrc = com.fongmi.android.tv.utils.LyricsCache.get(e.getUrl());
                        if (TextUtils.isEmpty(epLrc)) epLrc = com.fongmi.android.tv.utils.LyricsCache.get(e.getName());
                    } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    o.put("pic", TextUtils.isEmpty(epPic) ? "" : epPic);
                    o.put("lrc", TextUtils.isEmpty(epLrc) ? "" : epLrc);
                    arr.put(o);
                }
                queueJson = arr.toString();
            }
            if (mFlagAdapter != null) {
                com.fongmi.android.tv.bean.Flag flag = mFlagAdapter.getActivated();
                if (flag != null) queueFlag = flag.getFlag();
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        String siteKey = getKey();
        // 当前集在选集队列中的原始 id：用激活选集的 url，供音乐播放器定位/解析
        String currentId = "";
        try {
            com.fongmi.android.tv.bean.Episode ep = mEpisodeAdapter == null ? null : mEpisodeAdapter.getActivated();
            if (ep != null) currentId = ep.getUrl();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 统一播放：音乐页复用同一个 ExoPlayer，此处不 pause/stop，交由音乐页接管同一实例
        try { com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sLaunchedFromDetail = true;
                com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sFromDetailOrigin = true;
                com.fongmi.android.tv.service.PlaybackService.setMusicOccupied(true); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        com.fongmi.android.tv.ui.activity.MusicPlayerActivity.start(this, url, name, lrc, position, cover, queueJson, siteKey, queueFlag, currentId);
    }

    private void onEdition() {
        EditionDialog.create().player(player()).show(this);
        hideControl();
    }

    private void onChapter() {
        ChapterDialog.create().player(player()).show(this);
        hideControl();
    }

    private void onDanmaku() {
        if (player() == null) { onNoData(); return; }
        DanmakuDialog.create().player(player()).show(this);
        hideControl();
    }

    private void onDanmakuShow() {
        DanmakuSetting.putShow(!DanmakuSetting.isShow());
        checkDanmakuImg();
        // 弹幕按钮常显，无播放器时只改设置不碰 player
        if (player() != null) syncDanmakuEnabled();
    }

    private void onRepeat() {
        player().setRepeatOne(!player().isRepeatOne());
        mBinding.control.action.repeat.setSelected(player().isRepeatOne());
    }

    @Override
    public void onRepeatModeChanged(int repeatMode) {
        mBinding.control.action.repeat.setSelected(player().isRepeatOne());
    }

    private void onScale() {
        String[] array = ResUtil.getStringArray(R.array.select_scale);
        if (mKeyDown.getScale() != 1.0f) mKeyDown.resetScale();
        DialogThemeHelper.builder(this).setTitle(R.string.player_scale).setSingleChoiceItems(array, getScale(), (dialog, which) -> {
            setScale(which);
            setR1Callback();
            dialog.dismiss();
        }).show();
    }

    private void onSpeed() {
        SpeedSettingDialog.create().player(player()).save(true).show(this);
        hideControl();
    }

    private boolean onSpeedLong() {
        SpeedSetting.putPlayback(PlaybackAction.toggleSpeed(player(), mBinding.widget.message));
        setR1Callback();
        return true;
    }

    private void onReset() {
        onRefresh();
    }

    private void onParse() {
        ParseDialog.create().show(this);
        hideControl();
    }

    private void onReplay() {
        mVod.replay();
    }

    private void onRefresh() {
        mVod.refresh();
    }

    private void onDecode() {
        mClock.setCallback(null);
        player().toggleDecode();
        setR1Callback();
    }

    private void onEnding() {
        long position = player().getPosition();
        long duration = player().getDuration();
        if (player().canSetEnding(position, duration)) setEnding(duration - position);
        setR1Callback();
    }

    private boolean onEndingReset() {
        setR1Callback();
        setEnding(0);
        return true;
    }

    private void setEnding(long ending) {
        mVod.setEnding(ending);
        mBinding.control.action.ending.setText(ending <= 0 || mHistory == null ? getString(R.string.play_ed) : Util.timeMs(mHistory.getEnding()));
    }

    private void onOpening() {
        long position = player().getPosition();
        long duration = player().getDuration();
        if (player().canSetOpening(position, duration)) setOpening(position);
        setR1Callback();
    }

    private boolean onOpeningReset() {
        setR1Callback();
        setOpening(0);
        return true;
    }

    private void setOpening(long opening) {
        mVod.setOpening(opening);
        mBinding.control.action.opening.setText(opening <= 0 || mHistory == null ? getString(R.string.play_op) : Util.timeMs(mHistory.getOpening()));
    }

    private void onEpisodes() {
        EpisodeListDialog.create().flags(mFlagAdapter.getItems()).reverse(mHistory != null && mHistory.isRevSort()).show(this);
    }

    private void onPlayer() {
        PlayerEngineDialog.show(this, mBinding.control.action.player, player());
        hideControl();
    }

    private boolean onActionTouch(View v, MotionEvent e) {
        setR1Callback();
        return false;
    }

    private void onSwipeRefresh() {
        if (mBinding.progressLayout.isEmpty()) mVod.requestDetail();
        else mVod.refresh();
    }

    private boolean shouldEnterFullscreen(Episode item) {
        boolean enter = !isFullscreen() && (mShortDramaMode || item.isSelected());
        if (enter) enterFullscreen();
        return enter;
    }

    private void enterFullscreen() {
        if (isFullscreen()) return;
        setFullscreen(true);
        // 短剧统一竖屏：抖音式竖屏播放器，横屏拍摄的短剧也套进竖屏容器（不等播放器尺寸）
        boolean portrait = mShortDramaMode || player().isPortrait();
        if (isLand() && !player().isPortrait()) setTransition();
        mBinding.video.setLayoutParams(new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT));
        setRequestedOrientation(PlaybackOrientation.getEnterFullscreenOrientation(portrait));
        mBinding.control.title.setVisibility(View.INVISIBLE);
        mBinding.control.size.setVisibility(View.GONE);
        setRotate(portrait);
        mKeyDown.resetScale();
        App.post(mR3, 2000);
        hideControl();
    }

    private void exitFullscreen() {
        if (!isFullscreen()) return;
        setFullscreen(false);
        if (isLand() && !player().isPortrait()) setTransition();
        setRequestedOrientation(PlaybackOrientation.getExitFullscreenOrientation(isPort()));
        mBinding.episode.postDelayed(() -> mBinding.episode.scrollToPosition(mEpisodeAdapter.getPosition()), 100);
        mBinding.control.title.setVisibility(View.INVISIBLE);
        mBinding.control.size.setVisibility(View.GONE);
        mBinding.video.setLayoutParams(mFrameParams);
        mKeyDown.resetScale();
        App.post(mR3, 2000);
        setRotate(false);
        hideControl();
    }

    private void setTransition() {
        ChangeBounds transition = new ChangeBounds();
        transition.setDuration(150);
        ViewGroup parent = (ViewGroup) mBinding.video.getParent();
        TransitionManager.beginDelayedTransition(parent, transition);
    }

    private int getLockOrient() {
        return PlaybackOrientation.getLockOrientation(this, isLock(), isRotate(), isPort() && isAutoRotate());
    }

    private void showProgress() {
        mBinding.progress.getRoot().setVisibility(View.VISIBLE);
        App.post(mR2, 0);
        hideError();
    }

    private void hideProgress() {
        mBinding.progress.getRoot().setVisibility(View.GONE);
        App.removeCallbacks(mR2);
        Traffic.reset();
    }

    private void showError(String text) {
        PlaybackAction.hideSpeedHint(mBinding.widget.message);
        mBinding.widget.error.setVisibility(View.VISIBLE);
        mBinding.widget.error.setText(text);
        hideProgress();
    }

    private void hideError() {
        mBinding.widget.error.setVisibility(View.GONE);
        mBinding.widget.error.setText("");
    }

    private void syncDanmakuEnabled() {
        player().setDanmakuEnabled(DanmakuSetting.isShow());
    }

    private void hideDanmaku() {
        player().setDanmakuEnabled(false);
    }

    private void showControl() {
        // 短剧UI真正可见(VISIBLE)时才用专用UI；详情页形态(已GONE)应和普通详情页一样弹控制层
        if (mShortUi != null && mShortUi.getVisibility() == View.VISIBLE) return;
        if (service() == null || isInPictureInPictureMode()) return;
        // 功能条图标常显：无弹幕源时也保留按钮，点击切换弹幕总开关（锁屏时仍隐藏）
        mBinding.danmakuToggle.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        mBinding.setting.setVisibility(View.VISIBLE);
        mBinding.control.right.rotate.setVisibility(isFullscreen() && !isLock() ? View.VISIBLE : View.GONE);
        mBinding.keep.setVisibility(View.VISIBLE);
        mBinding.control.action.getRoot().setVisibility(isFullscreen() ? View.VISIBLE : View.GONE);
        mBinding.control.right.lock.setVisibility(isFullscreen() ? View.VISIBLE : View.GONE);
        mBinding.control.action.parse.setVisibility(isUseParse() ? View.VISIBLE : View.GONE);
        mBinding.info.setVisibility(View.VISIBLE);
        mBinding.cast.setVisibility(View.VISIBLE);
        mBinding.control.center.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        mBinding.control.bottom.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        // 返回箭头取消：详情页用左滑/系统返回，控制层不再显示
        mBinding.control.back.setVisibility(View.GONE);
        mBinding.control.top.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        mBinding.control.getRoot().setVisibility(View.VISIBLE);
        setR1Callback();
        updateOsd();
    }

    private void hideControl() {
        mBinding.control.getRoot().setVisibility(View.GONE);
        App.removeCallbacks(mR1);
        updateOsd();
    }

    private void dismissDialogs() {
        for (Fragment fragment : getSupportFragmentManager().getFragments()) if (fragment instanceof DialogFragment dialog) dialog.dismiss();
    }

    private void setTraffic() {
        Traffic.setSpeed(mBinding.progress.traffic);
        App.post(mR2, 1000);
    }

    private void setOrient() {
        if (isPort() && isAutoRotate()) setRequestedOrientation(PlaybackOrientation.getPortAutoRotateOrientation());
        if (isLand() && isAutoRotate()) setRequestedOrientation(PlaybackOrientation.getLandAutoRotateOrientation());
    }

    private void setR1Callback() {
        if (isScrubbing()) return;
        App.post(mR1, Constant.INTERVAL_HIDE);
    }

    @Override
    protected void onScrubbingChanged(boolean scrubbing) {
        if (scrubbing) App.removeCallbacks(mR1);
        else if (isVisible(mBinding.control.getRoot())) setR1Callback();
    }

    private void setArtwork(String url) {
        if (mHistory != null) mHistory.setVodPic(url);
        setArtwork();
    }


    private void setArtwork() {
        // 实时获取：每次都重新加载；先释放上一个加载目标，避免旧回调晚到覆盖新封面。
        releaseArtworkTarget();
        final CustomTarget<Drawable> target = new CustomTarget<>() {
            @Override
            public void onResourceReady(@NonNull Drawable resource, @Nullable Transition<? super Drawable> transition) {
                try { mBinding.player.setDefaultArtwork(resource); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }

            @Override
            public void onLoadCleared(@Nullable Drawable placeholder) {
                try { mBinding.player.setDefaultArtwork(placeholder); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }

            @Override
            public void onLoadFailed(@Nullable Drawable errorDrawable) {
                try { mBinding.player.setDefaultArtwork(errorDrawable); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }
        };
        mArtworkTarget = target;
        try {
            String pic = mHistory == null ? null : mHistory.getVodPic();
            if (pic != null && !pic.isEmpty()) ImgUtil.load(this, pic, target);
        } catch (Throwable ignored) {
            mArtworkTarget = null;
        }
    }

    /**
     * 释放短剧预加载数据：清空播放器预加载队列、把预下时长回落默认。
     *
     * <p>短剧整集预下会占用 PreloadManager 队列 + 磁盘 SimpleCache；
     * 退出短剧/页面销毁时若不清理，队列里残留的多集 URL 和解析结果会一直占内存。</p>
     */
    private void releaseShortDramaPreload() {
        try {
            PlayerManager pm = player();
            if (pm == null) return;
            pm.setNextEpisodePreloadDuration(10_000L);
            pm.clearPreload();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 释放短剧相邻集预览封面：清空 ImageView 并复位 URL 标记，避免旧图残留。 */
    private void releaseSdPreviewCover() {
        mSdPreviewPicUrl = null;
        try { if (mSdPrev != null) Glide.with(this).clear(mSdPrev); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try { if (mSdNext != null) Glide.with(this).clear(mSdNext); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 释放封面加载目标：Glide.clear 会回调 onLoadCleared 并释放持有的 Drawable。 */
    private void releaseArtworkTarget() {
        if (mArtworkTarget == null) return;
        try { Glide.with(this).clear(mArtworkTarget); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        mArtworkTarget = null;
    }

    private void saveHistory(boolean exit) {
        PlaybackService service = service();
        boolean owner = service != null && getPlaybackKey().equals(service.player().getKey());
        long position = owner ? service.player().getPosition() : C.TIME_UNSET;
        long duration = owner ? service.player().getDuration() : C.TIME_UNSET;
        if (mVod != null) mVod.saveHistory(exit, System.currentTimeMillis(), position, duration);
    }

    /** 立即把当前集数+进度落库（短剧返回详情页前调用，避开 onStart/onDestroy 竞态）。 */
    protected void saveProgressNow() {
        try { saveHistory(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void checkControl() {
        if (isVisible(mBinding.control.getRoot())) showControl();
    }

    private void checkKeepImg() {
        // funcBar（浅色底）用深色版图标；短剧 mSdKeep（深色底）用原白色图标
        int icon = Keep.find(getHistoryKey()) == null ? R.drawable.ic_func_keep_off_w : R.drawable.ic_func_keep_on_w;
        mBinding.keepImg.setImageResource(icon);
        mBinding.keepImg.setColorFilter(funcIconColor(), android.graphics.PorterDuff.Mode.SRC_IN);
        if (mSdKeepIcon != null) mSdKeepIcon.setImageResource(Keep.find(getHistoryKey()) == null ? R.drawable.ic_control_keep_off : R.drawable.ic_control_keep_on);
    }

    private void checkLockImg() {
        mBinding.control.right.lock.setImageResource(isLock() ? R.drawable.ic_control_lock_on : R.drawable.ic_control_lock_off);
    }

    private void checkDanmakuImg() {
        mBinding.danmakuToggleImg.setImageResource(DanmakuSetting.isShow() ? R.drawable.ic_func_danmaku_on_w : R.drawable.ic_func_danmaku_off_w);
        mBinding.danmakuToggleImg.setColorFilter(funcIconColor(), android.graphics.PorterDuff.Mode.SRC_IN);
    }

    private void createKeep() {
        if (mHistory == null) return;
        Keep keep = new Keep();
        keep.setKey(getHistoryKey());
        keep.setCid(VodConfig.getCid());
        keep.setVodPic(mHistory.getVodPic());
        keep.setVodName(mHistory.getVodName());
        keep.setSiteName(getSite().getName());
        keep.setCreateTime(System.currentTimeMillis());
        keep.save();
    }

    private void updateKeep() {
        if (mHistory == null) return;
        Keep keep = Keep.find(getHistoryKey());
        if (keep != null) {
            keep.setVodName(mHistory.getVodName());
            keep.setVodPic(mHistory.getVodPic());
            keep.save();
        }
    }

    private final PlaybackService.NavigationCallback mNavigationCallback = new PlaybackService.NavigationCallback() {
        @Override
        public void onNext() {
            checkNext();
        }

        @Override
        public void onPrev() {
            checkPrev();
        }

        @Override
        public void onStop() {
            finish();
        }

        @Override
        public void onReplay() {
            VideoActivity.this.onReplay();
        }

        @Override
        public void onAudio() {
            Util.moveToBackground(VideoActivity.this);
            setAudioOnly(true);
        }
    };

    @Override
    protected String getPlaybackKey() {
        return getHistoryKey();
    }

    @Override
    protected void onPrepare() {
        setPlaybackMode();
        checkControl();
        loadDetailLyrics();
    }

    /** 详情页播放层加载歌词：优先取 spider 缓存的 lrc，叠加到播放视图上。 */
    private void loadDetailLyrics() {
        if (detailLyrics == null || player() == null) return;
        // 只有从音乐播放器返回时才在详情页显示歌词；普通视频源没有歌词，一律不显示，
        // 避免 LyricsCache 模糊匹配/悬浮球残留把上一首歌的歌词串到视频上。
        if (!returningFromMusic) { hideDetailLyrics(); return; }
        try {
            String key = player().getKey();
            String url = player().getUrl();
            String lrc = null;
            // 只认音乐页交接来的歌词（精确 key），不做模糊匹配、不取悬浮球残留
            if (!android.text.TextUtils.isEmpty(key)) lrc = com.fongmi.android.tv.utils.LyricsCache.getExact(key);
            if (android.text.TextUtils.isEmpty(lrc) && !android.text.TextUtils.isEmpty(url)) lrc = com.fongmi.android.tv.utils.LyricsCache.getExact(url);
            if (android.text.TextUtils.isEmpty(lrc)) { hideDetailLyrics(); return; }
            long dur = player().getDuration();
            long pos = player().getPosition();
            String title = getVodName() == null ? "" : getVodName();
            boolean ok = detailLyrics.setInlineLyrics(url == null ? "" : url, title, "", lrc, dur, pos);
            if (ok) {
                mBinding.detailLyrics.setVisibility(android.view.View.VISIBLE);
                detailLyricsHandler.removeCallbacks(detailLyricsTask);
                detailLyricsHandler.postDelayed(detailLyricsTask, 300);
            } else hideDetailLyrics();
        } catch (Throwable e) {
            hideDetailLyrics();
        }
    }

    private void hideDetailLyrics() {
        try { mBinding.detailLyrics.setVisibility(android.view.View.GONE); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        detailLyricsHandler.removeCallbacks(detailLyricsTask);
    }

    private void tickDetailLyrics() {
        if (detailLyrics == null || player() == null) { hideDetailLyrics(); return; }
        try {
            detailLyrics.update(player());
            detailLyricsHandler.postDelayed(detailLyricsTask, 300);
        } catch (Throwable e) {
            hideDetailLyrics();
        }
    }

    @Override
    protected void onDecodeChanged() {
        setPlaybackMode();
    }

    @Override
    protected void onTracksChanged() {
        setTrackVisible();
    }

    @Override
    protected void onMediaOptionsChanged() {
        setMediaOptionVisible();
    }

    @Override
    protected void onError(String msg) {
        mVod.playbackError(msg);
    }

    @Override
    protected void onReclaim() {
        mVod.refresh();
    }

    @Override
    protected void onStateChanged(int state) {
        switch (state) {
            case Player.STATE_BUFFERING:
                showProgress();
                mClock.setCallback(null);
                break;
            case Player.STATE_READY:
                hideProgress();
                if (com.fongmi.android.tv.service.PlaybackService.isMusicOccupied()) break;
                checkControl();
                player().reset();
                mClock.setCallback(this);
                break;
            case Player.STATE_ENDED:
                hideProgress();
                if (suppressingAutoNext || com.fongmi.android.tv.service.PlaybackService.isMusicOccupied()) break;
                setR1Callback();
                mVod.playbackEnded();
                updatePlayControl(false);
                mClock.setCallback(null);
                mBinding.osd.setVisibility(View.GONE);
                break;
        }
    }

    @Override
    protected void onPlayingChanged(boolean isPlaying) {
        if (isPlaying || isPaused()) updatePlayControl(isPlaying);
        // 暂停/恢复瞬间屏显立即重算：控制层已弹时点暂停（不经过 showControl/hideControl），
        // 否则屏显进度行/标题保持播放中状态直到下一次秒级刷新
        updateOsd();
    }

    private void updatePlayControl(boolean isPlaying) {
        mBinding.control.play.setImageResource(isPlaying ? androidx.media3.ui.R.drawable.exo_icon_pause : androidx.media3.ui.R.drawable.exo_icon_play);
        mPiP.update(this, isPlaying);
    }

    @Override
    protected void onSizeChanged(VideoSize size) {
        changeHeight();
        checkOrientation();
        maybePromoteShortDrama();
        updateShortResolution();
        updateOsd();
    }

    /** 短剧UI底部简介旁的分辨率显示（替代顶部OSD）。 */
    private void updateShortResolution() {
        if (mSdResolution == null) return;
        // checkId 早期(setupShortDramaOverlay)调用时播放器尚未就绪，player() 可能为 null。
        com.fongmi.android.tv.player.PlayerManager pm = player();
        if (pm == null) {
            mSdResolution.setVisibility(View.GONE);
        } else {
            int w = pm.getVideoWidth();
            int h = pm.getVideoHeight();
            if (w > 0 && h > 0) {
                mSdResolution.setText(w + "×" + h);
                mSdResolution.setVisibility(View.VISIBLE);
            } else {
                mSdResolution.setVisibility(View.GONE);
            }
        }
        relayoutShortDramaRows();
    }
    /**
     * 短剧两行胶囊重排：
     * 非 feed 模式（无站源/分类）→ 简介放第一行；无画质/线路时分辨率也放第一行，
     * 有画质或线路时画质/线路留在第二行、分辨率放第二行最后。
     * feed 模式保持原有两行布局。
     */
    private void relayoutShortDramaRows() {
        if (mSdRow1 == null || mSdRow2 == null || mShortUi == null) return;
        // feed 模式：分类移到第二行第一个；非 feed 模式分类留在第一行
        if (mFeedMode) {
            moveToRowStart(mSdCategory, mSdRow2);
        } else if (mSdCategory != null) {
            android.view.ViewGroup.LayoutParams lp = mSdCategory.getLayoutParams();
            if (lp instanceof android.view.ViewGroup.MarginLayoutParams && ((android.view.ViewGroup.MarginLayoutParams) lp).getMarginStart() == 0) {
                ((android.view.ViewGroup.MarginLayoutParams) lp).setMarginStart((int) (6 * getResources().getDisplayMetrics().density));
                mSdCategory.setLayoutParams(lp);
            }
            if (mSdCategory.getParent() != mSdRow1) moveToRowEnd(mSdCategory, mSdRow1);
        }
        boolean hasQuality = mSdQualityBtn != null && mSdQualityBtn.getVisibility() == View.VISIBLE;
        boolean hasFlag = mSdFlagBtn != null && mSdFlagBtn.getVisibility() == View.VISIBLE;
        boolean hasExtra = hasQuality || hasFlag;
        // 简介：非 feed → 第一行；feed → 第二行
        moveToRowEnd(mSdDescBtn, mFeedMode ? mSdRow2 : mSdRow1);
        // 分辨率：无画质无线路(且非feed) → 第一行；否则第二行且放最后
        moveToRowEnd(mSdResolution, (!mFeedMode && !hasExtra) ? mSdRow1 : mSdRow2);
    }
    /** 把 view 移到目标行的第一个（左侧 margin 归零，与第一行首元素左对齐）。 */
    private void moveToRowStart(android.view.View v, android.widget.LinearLayout target) {
        if (v == null || target == null) return;
        android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof android.view.ViewGroup.MarginLayoutParams) {
            ((android.view.ViewGroup.MarginLayoutParams) lp).setMarginStart(0);
            v.setLayoutParams(lp);
        }
        if (v.getParent() == target && target.indexOfChild(v) == 0) return;
        android.view.ViewGroup parent = (android.view.ViewGroup) v.getParent();
        if (parent != null) parent.removeView(v);
        target.addView(v, 0);
    }
    /** 把 view 移到目标行的末尾（已在末尾则不重复操作，保证幂等）。 */
    private void moveToRowEnd(android.view.View v, android.widget.LinearLayout target) {
        if (v == null || target == null) return;
        if (v.getParent() == target && target.indexOfChild(v) == target.getChildCount() - 1) return;
        android.view.ViewGroup parent = (android.view.ViewGroup) v.getParent();
        if (parent != null) parent.removeView(v);
        target.addView(v, target.getChildCount());
    }
    /**
     * 判定短剧：只按标题/片名是否命中短剧关键词，不再用时长/集数判断。
     */
    private void maybePromoteShortDrama() {
        if (mShortDramaMode || mMusicDirect || stayOnDetailOnce) return;
        String title = getVodName();
        if (!com.fongmi.android.tv.utils.ShortDramaHelper.isShortDramaName(title)) return;
        mShortDramaMode = true;
        getIntent().putExtra("short_drama", true);
        if (!isFullscreen()) enterFullscreen();
        setupShortDramaOverlay();
        applyShortDramaPreload();
        refreshShortDramaInfo();
    }


    @Override
    public void onTimeChanged(long time) {
        if (com.fongmi.android.tv.service.PlaybackService.isMusicOccupied()) return;
        if (!isOwner() || !player().isVod()) return;
        long position = player().getPosition();
        long duration = player().getDuration();
        if (position < 0 || duration <= 0) return;
        if (!suppressingAutoNext) mVod.onTimeChanged(time, position, duration);
        if (mShortDramaMode) updateShortProgress();
        updateOsd();
    }

    /** 屏显标题：标题 + 当前集数；集数名与标题相同（含集名即片名）时不再追加。 */
    private String getOsdTitle() {
        String title = mBinding.name.getText() == null ? "" : mBinding.name.getText().toString();
        if (mEpisodeAdapter == null || mEpisodeAdapter.getItemCount() <= 0) return title;
        Episode ep = mEpisodeAdapter.getActivated();
        String epName = ep == null ? "" : ep.getName();
        if (TextUtils.isEmpty(epName)) return title;
        // 集名与标题相同或互相包含时只显示一个，避免「标题 · 标题-4K」
        if (TextUtils.isEmpty(title) || epName.equalsIgnoreCase(title) || epName.contains(title) || title.contains(epName)) {
            return TextUtils.isEmpty(title) ? epName : title;
        }
        return title + " · " + epName;
    }

    private void updateOsd() {
        // 画中画不显示屏显；短剧UI(VISIBLE)有自己的底部信息栏，顶部OSD不显示(分辨率在简介旁)。
        boolean shortUiVisible = mShortUi != null && mShortUi.getVisibility() == View.VISIBLE;
        if (isInPictureInPictureMode() || shortUiVisible) {
            mBinding.osd.setVisibility(View.GONE);
            return;
        }
        boolean controlUp = mBinding.control.getRoot().getVisibility() == View.VISIBLE;
        // 短剧UI VISIBLE 时顶部OSD永久隐藏(已在上面return)，此处不再强制 controlUp，
        // 让详情页形态(GONE)按普通详情页规则由控制层/开关决定是否显示OSD。
        boolean masterOn = PlayerSetting.isOsdEnabled();
        if (!controlUp && !masterOn) {
            mBinding.osd.setVisibility(View.GONE);
            return;
        }
        long position = Math.max(0, player().getPosition());
        long duration = player().getDuration();
        String osdTitle = getOsdTitle();
        int videoWidth = player().getVideoWidth();
        int videoHeight = player().getVideoHeight();
        int percent = duration > 0 ? (int) Math.min(100, position * 100 / duration) : 0;
        updateTraffic();
        // 控制层弹起：标题+分辨率固定显示在屏显位置（无视开关，避免顶栏叠影）；
        // 控制层收起：按各开关显示
        StringBuilder info = new StringBuilder();
        boolean showRes = videoWidth > 0 && videoHeight > 0 && (controlUp || (masterOn && PlayerSetting.isOsdResolution()));
        if (showRes) info.append(getString(R.string.osd_resolution, videoWidth, videoHeight));
        if (masterOn && PlayerSetting.isOsdDiagnostics()) {
            String engine = PlayerSetting.isExo() ? "EXO" : "IJK";
            if (info.length() > 0) info.append(" · ");
            info.append(getString(R.string.osd_diagnostics, engine + " · " + PlayerSetting.getBuffer() + " ms"));
        }
        boolean showTitle = !TextUtils.isEmpty(osdTitle) && (controlUp || (masterOn && PlayerSetting.isOsdTitle()));
        mBinding.osdTitle.setText(osdTitle);
        mBinding.osdTitle.setVisibility(showTitle ? View.VISIBLE : View.GONE);
        mBinding.osdInfo.setText(info);
        mBinding.osdInfo.setVisibility(info.length() == 0 ? View.GONE : View.VISIBLE);
        mBinding.osdTime.setText(mOsdClock.format(new Date()));
        mBinding.osdTime.setVisibility(masterOn && PlayerSetting.isOsdTime() ? View.VISIBLE : View.GONE);
        mBinding.osdSpeed.setText(mOsdSpeed);
        mBinding.osdSpeed.setVisibility(masterOn && PlayerSetting.isOsdTraffic() ? View.VISIBLE : View.GONE);
        // 控制层弹起时屏显细进度行让位给可拖动的控制条
        boolean showProgress = masterOn && !controlUp && PlayerSetting.isOsdProgress() && duration > 0 && mBinding.osdProgressRow != null;
        mBinding.osdProgressRow.setVisibility(showProgress ? View.VISIBLE : View.GONE);
        if (showProgress) {
            mBinding.osdPosition.setText(Util.timeMs(position));
            mBinding.osdDuration.setText(Util.timeMs(duration));
            mBinding.osdMini.setProgress(percent);
        }
        boolean anyVisible = showTitle || info.length() > 0 || (masterOn && (PlayerSetting.isOsdTime() || PlayerSetting.isOsdTraffic())) || showProgress;
        mBinding.osd.setVisibility(anyVisible ? View.VISIBLE : View.GONE);
    }
    private void updateTraffic() {
        long now = SystemClock.elapsedRealtime();
        long rx = TrafficStats.getTotalRxBytes();
        if (mOsdRxTime > 0 && now > mOsdRxTime && rx >= mOsdRxBytes) {
            long speed = (rx - mOsdRxBytes) * 1000 / (now - mOsdRxTime);
            mOsdSpeed = Formatter.formatShortFileSize(this, speed) + "/s";
        }
        mOsdRxBytes = rx;
        mOsdRxTime = now;
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onCastEvent(CastEvent event) {
        if (isRedirect()) return;
        ReceiveDialog.create().event(event).show(this);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onRefreshEvent(RefreshEvent event) {
        if (isRedirect()) return;
        if (event.getType() == RefreshEvent.Type.DETAIL) mVod.requestDetail();
        else if (event.getType() == RefreshEvent.Type.PLAYER) mVod.refresh();
        else if (event.getType() == RefreshEvent.Type.VOD) mVod.updateVod(event.getVod());
        else if (event.getType() == RefreshEvent.Type.SUBTITLE) player().setSub(Sub.from(event.getPath()));
        else if (event.getType() == RefreshEvent.Type.DANMAKU) player().setDanmaku(Danmaku.from(event.getPath()));
    }

    @Override
    protected long startPositionMs() {
        return mVod == null ? C.TIME_UNSET : mVod.startPositionMs();
    }

    private void checkOrientation() {
        // 短剧强制竖屏：抖音式竖屏播放器，不随视频宽高翻转成横屏
        if (mShortDramaMode) {
            if (isFullscreen() && !isRotate()) {
                setRequestedOrientation(PlaybackOrientation.getPortraitVideoSizeOrientation());
                setRotate(true);
            }
            return;
        }
        if (isFullscreen() && !isRotate() && player().isPortrait()) {
            setRequestedOrientation(PlaybackOrientation.getPortraitVideoSizeOrientation());
            setRotate(true);
        } else if (isFullscreen() && isRotate() && player().isLandscape()) {
            setRequestedOrientation(PlaybackOrientation.getLandscapeVideoSizeOrientation());
            setRotate(false);
        }
    }

    /**
     * 初始就把详情页视频区高度定死（不依赖视频尺寸回调，避免加载后跳变）。
     * 短剧与普通详情页统一为屏高30%。同步更新 mFrameParams，退出全屏恢复时也用这个值。
     */
    private void applyInitialVideoHeight() {
        if (mBinding == null || mBinding.video == null) return;
        if (isLand() || isFullscreen() || isInPictureInPictureMode()) return;
        float ratio = 0.30f; // 短剧详情页播放层高度与普通详情页一致（统一 30%）
        int h = (int) (ResUtil.getScreenHeight() * ratio);
        ViewGroup.LayoutParams lp = mBinding.video.getLayoutParams();
        if (lp == null) return;
        lp.height = h;
        mBinding.video.setLayoutParams(lp);
        mFrameParams = lp;
    }
    private void changeHeight() {
        // 高度已在 checkId() 里按短剧40%/普通30%定死，加载后不再动态改，避免跳变。
        return;
    }

    private void setTrackVisible() {
        PlaybackAction.setTracks(player(), mBinding.control.action.text, mBinding.control.action.audio, mBinding.control.action.video);
    }

    private void setMediaOptionVisible() {
        PlaybackAction.setMediaOptions(player(), mBinding.control.action.edition, mBinding.control.action.chapter);
    }

    private void onPaused() {
        controller().pause();
    }

    private void onPlay() {
        if (mHistory != null && isEnded()) controller().seekTo(mHistory.getOpening());
        if (!player().isEmpty() && isIdle()) controller().prepare();
        controller().play();
    }

    private boolean isFullscreen() {
        return fullscreen;
    }

    private void setFullscreen(boolean fullscreen) {
        Util.toggleFullscreen(this, this.fullscreen = fullscreen);
        // 短剧UI只在全屏播放器形态显示；退出全屏回到40%详情页时立即隐藏，
        // 避免标题/选集/简介/进度条叠在详情页视频区上(无论返回键/旋转/接管哪条路径)。
        if (!fullscreen && mShortUi != null) mShortUi.setVisibility(View.GONE);
    }

    public boolean isUseParse() {
        return useParse;
    }

    public void setUseParse(boolean useParse) {
        this.useParse = useParse;
    }

    public boolean isRotate() {
        return rotate;
    }

    public void setRotate(boolean rotate) {
        this.rotate = rotate;
        if (fullscreen && !rotate) setPadding(mBinding.control.getRoot());
        else noPadding(mBinding.control.getRoot());
    }

    private void notifyItemChanged(RecyclerView view, RecyclerView.Adapter<?> adapter) {
        view.post(() -> adapter.notifyItemRangeChanged(0, adapter.getItemCount()));
    }

    private void scrollToPosition(RecyclerView view, int position) {
        view.post(() -> view.scrollToPosition(position));
    }

    @Override
    public void onCasted() {
        player().stop();
    }

    @Override
    public void onScale(int tag) {
        mKeyDown.resetScale();
        setScale(tag);
    }

    @Override
    public void onParse(Parse item) {
        mVod.selectParse(item);
    }

    @Override
    public void onSpeedUp() {
        if (!player().isPlaying()) return;
        PlaybackAction.startSpeedPress(player(), mBinding.widget.message);
    }

    @Override
    public void onSpeedEnd() {
        PlaybackAction.hideSpeedHint(mBinding.widget.message);
        player().setSpeed(SpeedSetting.getPlayback());
    }

    @Override
    public void onBright(int progress) {
        mBinding.widget.bright.setVisibility(View.VISIBLE);
        mBinding.widget.brightProgress.setProgress(progress);
        if (progress < 35) mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_low);
        else if (progress < 70) mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_medium);
        else mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_high);
    }

    @Override
    public void onVolume(int progress) {
        mBinding.widget.volume.setVisibility(View.VISIBLE);
        mBinding.widget.volumeProgress.setProgress(progress);
        if (progress < 35) mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_low);
        else if (progress < 70) mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_medium);
        else mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_high);
    }

    @Override
    public void onFlingUp() {
        if (mEpisodeAdapter.getItemCount() == 1) onRefresh();
        else mVod.nextEpisode(true);
    }

    @Override
    public void onFlingDown() {
        if (mEpisodeAdapter.getItemCount() == 1) onRefresh();
        else mVod.prevEpisode(true);
    }

    @Override
    public void onSeeking(long time) {
        mBinding.widget.action.setImageResource(time > 0 ? R.drawable.ic_widget_forward : R.drawable.ic_widget_rewind);
        mBinding.widget.time.setText(player().getPositionTime(time));
        mBinding.widget.seek.setVisibility(View.VISIBLE);
        hideProgress();
    }

    @Override
    public void onSeekEnd(long time) {
        seekTo(time);
    }

    @Override
    public void onSingleTap() {
        if (mFeedMode && mShortUi != null && mShortUi.getVisibility() == View.VISIBLE) {
            // feed 第一层点击 → 进入短剧播放器（与详情页图标完全同一套逻辑，仅返回去向不同）
            enterShortDramaPlayer(true);
            return;
        }
        if (mShortUi != null && mShortUi.getVisibility() == View.VISIBLE) {
            // 锁定态点画面不切播放/暂停，只能点解锁按钮
            if (isLock()) { if (shortControlsVisible) scheduleShortRailHide(); return; }
            // 短剧：单击=播放/暂停 + 呼出右侧功能栏（双击同样出侧栏）。
            toggleShortPlayback();
            showShortRail();
            return;
        }
        if (isVisible(mBinding.control.getRoot())) hideControl();
        else showControl();
    }

    @Override
    public void onDoubleTap() {
        if (mShortUi != null && mShortUi.getVisibility() == View.VISIBLE) {
            // 短剧：双击取消动作（单击已承担播放/暂停+显示侧栏），不再呼出侧栏。
            return;
        }
        if (isLock()) return;
        if (!isFullscreen()) {
            enterFullscreen();
        } else if (player().isPlaying()) {
            showControl();
            onPaused();
        } else {
            hideControl();
            onPlay();
        }
    }

    @Override
    public void onTouchEnd() {
        mBinding.widget.seek.setVisibility(View.GONE);
        mBinding.widget.bright.setVisibility(View.GONE);
        mBinding.widget.volume.setVisibility(View.GONE);
        PlaybackAction.hideSpeedHint(mBinding.widget.message);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && requestCode == 1001) PlaybackIntent.onExternalResult(data, service()::dispatchNext, controller()::seekTo);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (isRedirect()) return;
        if (isLock()) App.post(this::onLock, 500);
        if (service() != null && player().haveTrack(C.TRACK_TYPE_VIDEO)) mPiP.enter(this, player().getVideoWidth(), player().getVideoHeight(), getScale());
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPictureInPictureMode, @NonNull Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig);
        if (!isBindingOwner()) return;
        if (inPictureInPictureMode) onEnterPictureInPicture();
        else onExitPictureInPicture();
    }

    private void onEnterPictureInPicture() {
        // 记录进入画中画前短剧 UI 是否可见：普通详情页形态下短剧 UI 本就隐藏，
        // 退出时不能无条件恢复，否则短剧文字层会叠在详情页视频上（点击画中画放大后错乱）。
        shortUiVisibleBeforePip = mShortUi != null && mShortUi.getVisibility() == View.VISIBLE;
        if (!isFullscreen()) setVideoView(true);
        dismissDialogs();
        hideControl();
        hideDanmaku();
        // 短剧 UI 在画中画里必须整层隐藏，否则按钮/文字会随窗口放大
        if (mShortUi != null) mShortUi.setVisibility(View.GONE);
    }
    private void onExitPictureInPicture() {
        if (!isFullscreen()) setVideoView(false);
        syncDanmakuEnabled();
        if (mShortUi != null && shortUiVisibleBeforePip) {
            // 仅当进入画中画前短剧 UI 本来就可见时才恢复；普通详情页保持隐藏
            mShortUi.setVisibility(View.VISIBLE);
            showShortRail();
            updateShortDramaLockUi();
            refreshShortDramaInfo();
        }
        if (isStop()) finish();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // 短剧固定竖屏：系统旋转/自动旋转都不改变页面方向
        if (mShortDramaMode) {
            if (isFullscreen()) Util.hideSystemUI(this);
            return;
        }
        if (isAutoRotate() && isPort() && newConfig.orientation == Configuration.ORIENTATION_PORTRAIT && !isRotate() && !isLock()) exitFullscreen();
        if (isAutoRotate() && isPort() && newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE) enterFullscreen();
        if (isFullscreen()) Util.hideSystemUI(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (isFullscreen() && hasFocus && !Util.isFullscreen(this)) Util.hideSystemUI(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 暴力兜底：从独立短剧播放器返回 feed 后，Drama 页的 onPause/onStop/onDestroy
        // 发生在 feed.onStart/onResume 之后，可能把刚接管的共享播放器又暂停掉。
        // 这里延迟 500ms（等 Drama 全部销毁完），若仍是 feed 模式且播放器被暂停，强制恢复。
        if (mFeedMode || sJustReturnedToFeed) {
            mBinding.getRoot().postDelayed(() -> {
                if (isFinishing() || isDestroyed()) return;
                try {
                    if ((mFeedMode || sJustReturnedToFeed) && service() != null && player() != null
                            && player().hasPlaySpec() && !player().isPlaying()) {
                        syncPlayerView(player().getPlayer());
                        setStop(false);
                        player().play();
                        hideProgress();
                    }
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }, 500);
        }
    }
    @Override
    protected void onStart() {
        super.onStart();
        // 旧方案：置静态标志让详情页 onStart 自杀——已废弃。
        // 现在各播放页/阅读器返回时直接 backToHomeCategory() 清栈回分类页，
        // 不依赖这里的标志消费，避免残留标志误杀新开的详情页。
        sFinishDetailOnReturn = false;
        sPlayerOwner = this;
        hasPlayer = true;
        mClock.stop().start();
        setAudioOnly(false);
        setStop(false);
        // 统一播放逻辑：从音乐页返回时不销毁播放器，音乐页/悬浮球共用的那一路 ExoPlayer 继续播，
        // 不再走 PlayerManager 重新 prepare/seek，消除停顿并避免误触发详情页自动下一集。
        boolean justReturned = false;
        try { justReturned = com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sJustReturnedToDetail; } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 从短剧播放器返回：同样保留共享播放器（不要 releaseHeldPlayerOnly），
        // 否则详情页播放层拿不到刚才那一路 ExoPlayer，表现为“播放状态没同步”。
        boolean justReturnedFromDrama = false;
        // 从独立短剧播放器返回底部 feed：只重新挂载仍在播的共享播放器，不改 UI 形态。
        if (sJustReturnedToFeed && mFeedMode) {
            sJustReturnedToFeed = false;
            try {
                if (service() != null && player() != null && player().hasPlaySpec()) {
                    syncPlayerView(player().getPlayer());
                    setStop(false);
                    hideProgress();
                    // 兜底：若共享播放器在返回过程中被暂停，主动恢复播放
                    if (!player().isPlaying()) player().play();
                } else {
                    pendingReattachFeedPlayer = true;
                }
            } catch (Throwable ignored) { pendingReattachFeedPlayer = true; com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            // 交接窗口不在这里关闭：Drama 页 onStop/onDestroy 发生在 feed.onStart 之后，
            // 必须由 Drama.onDestroy 收尾关闭，否则那边 pause/shutdown 会生效导致暂停。
        }
        // ★ 不再依赖 drama_return_detail intent flag：DramaPlayerActivity 返回时统一 finish()
        //   回到后台原详情页(不打该 flag)，若仍要求 flag，标志无人消费会残留，且无缝接管逻辑失效。
        //   sJustReturnedFromDrama 唯一设置者是短剧播放器返回，当前页只要不是短剧播放器自身，
        //   就是合法的接管目标，直接消费即可。
        if (sJustReturnedFromDrama && !(this instanceof com.fongmi.android.tv.ui.activity.DramaPlayerActivity)) {
            sJustReturnedFromDrama = false;
            // 短剧返回与音乐返回互斥：清掉可能残留的音乐返回标记，避免串扰。
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sJustReturnedToDetail = false;
justReturnedFromDrama = true;
            justReturned = true;
            // 短剧站点详情页与普通详情页同一套布局，仅视频区高度按短剧定死 40%。
            // 播放器返回不打 drama_return_detail flag，这里按站点补判，保证高度与首次进页一致。
            try {
                shortDramaShape = !getKey().startsWith("hk_")
                        && com.fongmi.android.tv.utils.ShortDramaHelper.isPluginShortDramaBySite(getKey());
                applyInitialVideoHeight();
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            // 从短剧播放器返回后是普通详情页形态：只保留 40% 视频区高度，
            // 必须隐藏短剧专用UI(标题/选集/简介/进度条)，否则会叠在详情页视频区上。
            if (mShortUi != null) mShortUi.setVisibility(View.GONE);
            // ★ 无缝接管：不 stop/clear、不重新解析，复用短剧页仍在播的共享播放器。
            // 置标志由后续 loadDetail/onPlaybackSessionAdopted 消费（与 HEAD 一致）。
            try {
                com.fongmi.android.tv.utils.HandoffLog.force("Detail.retFromDrama hasPlaySpec=%s player=%s viewPlayer=%s",
                        player() != null && player().hasPlaySpec(),
                        player() == null ? "null" : String.valueOf(player().getPlayer()),
                        String.valueOf(getPlayerView().getPlayer()));
                if (service() != null && player() != null && player().hasPlaySpec()) {
                    adoptPlaybackOnce = true;
                } else {
                    pendingAdoptOnServiceReady = true;
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            // 高度改为 30% 会触发 surface 重建；layout 结束后再补绑一次，防止绑到旧 surface 导致黑屏。
            mBinding.getRoot().post(() -> {
                try {
                    com.fongmi.android.tv.utils.HandoffLog.force("Detail.retFromDrama.post sync viewPlayerBefore=%s hasPlaySpec=%s",
                            String.valueOf(getPlayerView().getPlayer()), player() != null && player().hasPlaySpec());
                    if (service() != null && player() != null && player().hasPlaySpec()) {
                        syncPlayerView(player().getPlayer());
                        hideProgress();
                    }
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            });
            mBinding.getRoot().postDelayed(() -> {
                try { com.fongmi.android.tv.service.PlaybackService.setHandingOffToDetail(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }, 2000);
        }
        // 从详情页「短剧」图标进入独立短剧播放器：接管本页正在播的共享 ExoPlayer，
        // 不重新解析起播（否则会缓冲卡顿，无法无缝）。与「从短剧返回详情页」走同一套接管机制。
        if (getIntent().getBooleanExtra("adopt_playback", false)) {
            // 不设 justReturned（那是音乐返回态），只开接管开关，避免误触发音乐歌词/悬浮球逻辑。
            try {
                if (service() != null && player() != null && player().hasPlaySpec()) {
                    adoptPlaybackOnce = true;
                } else {
                    pendingAdoptOnServiceReady = true;
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            mBinding.getRoot().postDelayed(() -> {
                try { com.fongmi.android.tv.service.PlaybackService.setHandingOffToDetail(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }, 2000);
        }
        boolean sessionActive = com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sMusicSessionActive;
        // 静态标志 sMusicSessionActive 可能因进程/时序被重置，但悬浮球还持有活跃播放器并在显示，
        // 这也是一个真实存在的音乐会话。用事实来源兜底，避免误关正在播放的音乐悬浮球。
        try {
            com.fongmi.android.tv.player.music.MusicBubbleManager mgr = com.fongmi.android.tv.player.music.MusicBubbleManager.get();
            if (!sessionActive && (mgr.hasAnyPlayer() || mgr.isShowing())) sessionActive = true;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 只有真正「从音乐播放器返回原详情页」才算 returningFromMusic。
        // 不能把「有悬浮球(sMusicSessionActive)」也算进来：那样在悬浮球播放期间新打开的音乐
        // 详情页会被误判为返回态，禁用音乐检测 listener，导致音乐内容不跳音乐播放页、
        // 反而落进短剧播放器、封面显示成视频截帧。
        returningFromMusic = justReturned && !justReturnedFromDrama;
        com.fongmi.android.tv.utils.HandoffLog.log("Detail.onStart justReturned=%s justReturnedFromDrama=%s returningFromMusic=%s sessionActive=%s",
                justReturned, justReturnedFromDrama, returningFromMusic, sessionActive);
        // 全局音乐会话期间绝不释放悬浮球/共享播放器——否则新详情页实例会把正在播的播放器释放，
        // 造成返回后卡断 + 重跳播放页循环。只有非音乐会话的普通详情页才清理。
        if (!justReturned && !sessionActive) {
            try {
                com.fongmi.android.tv.player.music.MusicBubbleManager mgr = com.fongmi.android.tv.player.music.MusicBubbleManager.get();
                mgr.releaseHeldPlayerOnly();
                // 普通视频详情页不显示音乐悬浮球，按视频播放器走
                mgr.setExternalControl(null);
                mgr.closeBubble();
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        musicJumped = false;
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.setDetailActive(this, true); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 注册音乐直链检测：只有「从音乐播放器返回原详情页」才禁用（音乐已在共享播放器上播，
        // 重复检测会导致重跳循环）；有悬浮球但新打开的详情页必须正常注册，否则音乐内容检测不到、
        // 不跳音乐播放页，会落进短剧播放器/视频层。
        try {
            // ★ 只有真正从音乐页返回(returningFromMusic)才走音乐交接。
            //   短剧返回时 justReturned 也为 true，但绝不能走这里：
            //   否则会误清 sJustReturnedToDetail、禁用音乐检测 listener(短剧返回后点音乐不跳播放页)、
            //   还错调 resumeFromMusicHandoff 读音乐交接数据，造成串扰。
            if (returningFromMusic) {
                com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sJustReturnedToDetail = false;
                com.fongmi.android.tv.player.PlayerManager.setOnMusicDetectedListener(null);
                musicJumped = false;
                // 恢复从音乐页交接的进度：让详情页 playback 层从同一位置继续播，
                // 否则共享播放器停在 IDLE，详情页显示 0KB/s、音乐停止。
                resumeFromMusicHandoff();
                // 悬浮球不再遥控详情页：音乐由详情页 playback 层接管
                com.fongmi.android.tv.player.music.MusicBubbleManager.setExternalControl(null);
            } else {
                // 短剧返回/普通详情：注册音乐检测，保证点音乐选集能跳播放页
                registerMusicDetectedListener();
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 延迟让悬浮球显示当前详情页歌曲（等播放服务就绪）
        mBinding.getRoot().postDelayed(() -> {
            if (isFinishing()) return;
            // 只有从音乐播放器返回时才显示悬浮球；普通视频播放不显示，按视频播放器走。
            com.fongmi.android.tv.utils.HandoffLog.log("Detail.delayed300 returningFromMusic=%s finishing=%s",
                    returningFromMusic, isFinishing());
            if (returningFromMusic) {
                com.fongmi.android.tv.utils.HandoffLog.log("Detail.delayed300 CALL showBubbleForCurrent");
                attachBubbleControl();
                showBubbleForCurrent();
                loadDetailLyrics();
            }
            // ★ 悬浮球已显示（含音乐页 onStop hold 的场景，returningFromMusic=false）时，
            //   同样要把当前详情页选集信息刷到悬浮球，否则标题有了、选集行空白。
            refreshBubbleEpisode();
            // 音乐页 onStop hold 可能在本页 onStart 之后 ~500ms 才发生，晚于本次 300ms。
            // 再延迟一次，确保刷新在 hold 之后，覆盖 hold 对悬浮球信息的最后一次写入。
            mBinding.getRoot().postDelayed(() -> refreshBubbleEpisode(), 700);
        }, 300);
        // 详情页注册悬浮球切歌回调：悬浮球上一首/下一首走详情页选集
        try {
            bubbleSibling = step -> runOnUiThread(() -> { if (step > 0) checkNext(); else checkPrev(); });
            com.fongmi.android.tv.player.music.MusicBubbleManager.registerSiblingCallback(this, bubbleSibling);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 注册音乐直链检测 listener（点音乐选集自动跳播放器）。 */
    private void registerMusicDetectedListener() {
        musicListener = (url, headers) -> {
            musicJumped = true;
            runOnUiThread(() -> openMusicWithUrl(url));
        };
        com.fongmi.android.tv.player.PlayerManager.setOnMusicDetectedListener(musicListener);
    }

    /**
     * 音乐页/悬浮球实时取“当前详情页正在加载/播放内容”的封面。
     * 不用跳转时 intent 里带的旧 pic，也不依赖悬浮球缓存，始终以详情页当前 Vod 为准。
     */
    public static String getCurrentDetailCover() {
        VideoActivity a = sPlayerOwner;
        if (a == null) return null;
        try {
            if (a.mCurrentVod != null && !TextUtils.isEmpty(a.mCurrentVod.getPic())) return a.mCurrentVod.getPic();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try { return a.getPic(); } catch (Throwable ignored) { return null; }
    }
    /** 供音乐页 onStop hold 悬浮球时取宿主详情页的剧名（始终显示剧名，不随选集变化）。 */
    public static String getCurrentDetailTitle() {
        VideoActivity a = sPlayerOwner;
        if (a == null) return null;
        try { return a.getVodName(); } catch (Throwable ignored) { return null; }
    }
    /** 供音乐页 onStop hold 悬浮球时取宿主详情页的选集信息（第N集 · 共N集）。 */
    public static String getCurrentDetailEpisode() {
        VideoActivity a = sPlayerOwner;
        if (a == null) return null;
        try {
            if (a.mEpisodeAdapter == null) return null;
            int total = a.mEpisodeAdapter.getItemCount();
            int pos = a.mEpisodeAdapter.getPosition();
            if (total > 0 && pos >= 0) return "第 " + (pos + 1) + " 集 · 共 " + total + " 集";
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        return null;
    }
    /** 供音乐页 hold 悬浮球时取宿主详情页当前集名（灰色副标题，随切集变化）。 */
    public static String getCurrentDetailEpisodeName() {
        VideoActivity a = sPlayerOwner;
        if (a == null) return null;
        try {
            if (a.mEpisodeAdapter == null) return null;
            com.fongmi.android.tv.bean.Episode ep = a.mEpisodeAdapter.getActivated();
            if (ep != null) return ep.getName();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        return null;
    }

    /**
     * 悬浮球彻底退出（stopAll）时由 MusicPlayerActivity 主动回调：
     * 详情页可能一直在前台、不会重新 onStart，必须在这里恢复音乐检测 listener 和相关状态，
     * 否则点音乐选集不跳播放页、点短剧因音乐会话标志残留被 SKIP。
     */
    public static void onMusicSessionEnded() {
        VideoActivity a = sPlayerOwner;
        if (a == null) return;
        a.runOnUiThread(() -> {
            try {
                if (a.isFinishing() || a.isDestroyed()) return;
                a.returningFromMusic = false;
                a.musicJumped = false;
                // 音乐已停：隐藏详情页内嵌歌词，去掉悬浮球遥控。
                a.hideDetailLyrics();
                com.fongmi.android.tv.player.music.MusicBubbleManager.setExternalControl(null);
                // 恢复音乐检测 listener，使本次点音乐选集能直达播放页。
                a.registerMusicDetectedListener();
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }

    @Override
    protected void onStop() {
        super.onStop();
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.setDetailActive(this, false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 方案二兜底：清除「无可见出口的孤儿音乐会话」。
        // 场景：详情页里起播音乐 → 无悬浮窗权限导致球没显示 → 退出详情页。
        // 此时 musicOccupied=true 让暂停/停止逻辑全部跳过，但用户既看不到球也看不到音乐页，
        // 声音却一直在响。这里确认三个出口都没有，就主动结束会话并停播。
        cleanupOrphanMusicSession();
        // 只有真正离场（不再前台）才放掉存活标志；本实例仍是属主时才许清。
        // 音乐会话期间保留 sPlayerOwner，音乐页要实时从这里取当前详情页封面。
        if (sPlayerOwner == this && !com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sMusicSessionActive) {
            hasPlayer = false;
            sPlayerOwner = null;
        }
        saveHistory(false);
        if (PlayerSetting.isBackgroundOff()) mClock.stop();
        // 跳播放页后清掉音乐检测 listener，避免播放页/悬浮球的起播再次触发 openMusicWithUrl 循环。
        if (musicJumped) {
            try { com.fongmi.android.tv.player.PlayerManager.setOnMusicDetectedListener(null); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        // 音乐会话期间（含跳播放页），详情页离场不 setStop，保住共享播放器让播放页/悬浮球继续播。
        if (!isAudioOnly() && !com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sMusicSessionActive) setStop(true);
    }

    /**
     * 方案二兜底：清理「孤儿音乐会话」——音乐标记为占用，但没有任何可见出口。
     *
     * <p>可见出口有三个：悬浮球在显示、音乐页在前台、详情页处于音乐态（detailActive）。
     * 只要有一个存在就说明用户仍能控制/看到音乐，不能停。三者全无则判定为孤儿：
     * 典型是详情页里起播音乐但没有悬浮窗权限，球没显示、音乐页也没打开，退出后声音残留。</p>
     */
    private void cleanupOrphanMusicSession() {
        try {
            if (!com.fongmi.android.tv.service.PlaybackService.isMusicOccupied()) return;
            // 会话未激活时不必管（可能只是瞬时占用）
            if (!com.fongmi.android.tv.ui.activity.MusicPlayerActivity.sMusicSessionActive) return;
            // 交接窗口期：播放器正要交给新详情页，不能误杀
            if (com.fongmi.android.tv.service.PlaybackService.isHandingOffToDetail()) return;
            com.fongmi.android.tv.player.music.MusicBubbleManager mgr =
                    com.fongmi.android.tv.player.music.MusicBubbleManager.get();
            boolean bubbleVisible = mgr.isShowing();
            boolean bubbleHolds = mgr.hasAnyPlayer();
            boolean musicPageActive = com.fongmi.android.tv.ui.activity.MusicPlayerActivity.isMusicPageActive();
            boolean detailActive = com.fongmi.android.tv.player.music.MusicBubbleManager.isDetailActive();
            // 只要还有任一可见/可交互出口，就不清理
            if (bubbleVisible || bubbleHolds || musicPageActive || detailActive) return;
            // 三个出口全无：结束会话、清占用、停播放
            com.fongmi.android.tv.utils.HandoffLog.log("Video.cleanupOrphanMusicSession: no visible outlet, stop orphan music");
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.onMusicStoppedFromBubble();
        } catch (Throwable e) {
            try { com.fongmi.android.tv.utils.HandoffLog.log("Video.cleanupOrphanMusicSession err=%s", e); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
    }

    /** 统一的返回入口：短剧返回按钮和遥控器返回键都走这里，子类（如 DramaPlayerActivity）可重写。 */
    protected void performBack() {
        onBackInvoked();
    }

    @Override
    protected void onBackInvoked() {
        // 由 feed 作品流进入的短剧播放器：返回原地回到 feed 第一层（播放器保活，不退出）
        if (mPlayerFromFeed && mShortUi != null) {
            mViewModel.stopSearch();
            exitShortDramaPlayerToFeed();
            return;
        }
        // 功能栏短剧图标进入的同Activity短剧模式
        if (mShortUi != null && dramaModeFromFunc) {
            mViewModel.stopSearch();
            // “短剧详情页”开关关闭：不退回详情页，直接清栈回分类页
            try {
                if (!com.fongmi.android.tv.setting.Setting.isDramaReturnDetail()) {
                    com.fongmi.android.tv.utils.HandoffLog.log("VideoActivity.dramaMode back -> home (switch off)");
                    backToHomeCategory(this);
                    return;
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            exitDramaModeToDetail();
            return;
        }
        // 短剧专用播放器：返回直接退出（竖屏全屏没有"退出全屏"这一层）
        if (mShortUi != null) {
            mViewModel.stopSearch();
            super.onBackInvoked();
            return;
        }
        if (isVisible(mBinding.control.getRoot())) {
            hideControl();
        } else if (isFullscreen() && !isLock()) {
            exitFullscreen();
        } else if (!isLock()) {
            mViewModel.stopSearch();
            if (isTaskRoot()) startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            super.onBackInvoked();
        }
    }

    @Override
    protected void onDestroy() {
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.unregisterSiblingCallback(this, bubbleSibling); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try { com.fongmi.android.tv.player.PlayerManager.setOnMusicDetectedListener(null); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.setExternalControl(null); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 注意：不在此隐藏悬浮球。详情页销毁时若音乐仍在播，悬浮球应继续常驻（可在其它页面继续控制）；
        // 原 hide() 走 hideBubble(force=false)，在 sticky=true 时常驻保护会直接忽略，属无效调用，已移除。
        if (mShortDramaMode && player() != null) player().setNextEpisodePreloadDuration(10_000L);
        mClock.release();
        saveHistory(true);
        Timer.get().reset();
        DanmakuApi.cancel();
        RefreshEvent.keep();
        App.removeCallbacks(mR1, mR2, mR3, mR4);
        App.removeCallbacks(mShortUiHide);
        detailLyricsHandler.removeCallbacks(detailLyricsTask);
        if (detailLyrics != null) { try { detailLyrics.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } detailLyrics = null; }
        releaseShortDramaPreload();
        releaseSdPreviewCover();
        releaseArtworkTarget();
        super.onDestroy();
    }
}
