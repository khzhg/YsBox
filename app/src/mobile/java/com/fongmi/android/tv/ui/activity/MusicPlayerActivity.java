package com.fongmi.android.tv.ui.activity;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.player.lyrics.LyricsRepository;
import com.fongmi.android.tv.player.lyrics.LyricsRequest;
import com.fongmi.android.tv.player.lyrics.LyricsResult;
import com.fongmi.android.tv.databinding.ActivityMusicPlayerBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.LyricUtil;
import com.fongmi.android.tv.utils.Notify;


import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/** 音乐播放器：识别音乐格式后路由进入，ExoPlayer 播放，支持歌词 / 循环 / 选曲。 */
public class MusicPlayerActivity extends BaseActivity {

    private static final int REPEAT_OFF = 0;
    private static final int REPEAT_ONE = 1;
    private static final int REPEAT_ALL = 2;

    @Override
    protected void onCreate(android.os.Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 前台直达(waiting/分类页点音乐)：无动画，避免滑入时露出下面的详情页“闪一下”。
        boolean direct = getIntent() != null && (getIntent().getBooleanExtra("music_wait_detail", false)
                || getIntent().getBooleanExtra("music_direct", false));
        overridePendingTransition(direct ? 0 : R.anim.music_slide_in, 0);
        com.fongmi.android.tv.player.music.MusicBubbleManager.registerSiblingCallback(this, siblingCallback);
    }

    /**
     * singleTop 复用实例时，用新 intent 的数据完整替换当前页数据（含旧歌名/封面/歌词/队列）。
     * 视频/新内容进音乐页走这里，确保显示的是当前这一条，不残留上一首音乐的任何数据。
     */
    private void applyNewTrackFromIntent(android.content.Intent intent) {
        mWaitingDetail = false;
        reuseFromDetailOnce = false;   // 新内容进来：绝不复用共享播放器旧源，强制换成当前内容
        url = intent.getStringExtra("url");
        if (TextUtils.isEmpty(url)) return;
        // 清掉上一首的所有元数据，避免残留旧歌名/歌手/歌词/封面/队列。
        artist = "";
        title = intent.getStringExtra("title");
        currentEpisodeName = null;
        if (TextUtils.isEmpty(title)) title = readAudioTitle(url);
        setHeaderTitle(title);
        setHeaderSub("");
        srcLrc = null;
        sPendingLrc = null;
        queueCover = "";
        queueLrc = "";
        srcCover = intent.getStringExtra("cover");
        startPosition = intent.getLongExtra("position", 0);
        siteKey = Objects.toString(intent.getStringExtra("site_key"), "");
        playFlag = Objects.toString(intent.getStringExtra("flag"), "");
        currentId = Objects.toString(intent.getStringExtra("current_id"), "");
        // 重建队列（用本次 intent 的，不用旧队列）
        onlineQueue.clear();
        try {
            String qj = sPendingQueueJson != null ? sPendingQueueJson : intent.getStringExtra("queue_json");
            sPendingQueueJson = null;
            if (!TextUtils.isEmpty(qj)) {
                org.json.JSONArray arr = new org.json.JSONArray(qj);
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.getJSONObject(i);
                    String u = o.optString("url", "");
                    String n = o.optString("name", "");
                    String p = o.optString("pic", "");
                    String l = o.optString("lrc", "");
                    if (!TextUtils.isEmpty(u)) onlineQueue.add(new String[]{u, n, p, l});
                }
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 立即换掉界面上的封面/背景，避免残留上一首的图
        try {
            mBinding.coverArt.setImageResource(R.drawable.ic_music_note);
            mBinding.bgArt.setImageDrawable(null);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (!TextUtils.isEmpty(srcCover)) applySourceCoverAndLoad();
        else applyWallpaperBackground();
        // 歌词复位，等新源解析后按当前 url 从 LyricsCache 精确加载
        lyrics = null;
        currentLyric = -1;
        try {
            mBinding.lyricText.setText(R.string.music_lyric_none);
            mBinding.lyricCurrent.setText("");
            mBinding.lyricPrev.setText("");
            mBinding.lyricNext.setText("");
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        updateNextPreview();
        setupPlayer();
        com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.applyNewTrackFromIntent url=%s title=%s queue=%s", url, title, onlineQueue.size());
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        // singleTop 复用实例：必须 setIntent，否则 url/title 等仍是旧的。
        setIntent(intent);
        // 重新打开音乐 = 新一轮播放会话：清掉“已彻底停止”标记。
        sMusicStopped = false;
        sJustReturnedToDetail = false;
        com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.onNewIntent sMusicStopped reset");
        // 「前台直达 + 后台详情」：本实例之前以等待态(music_wait_detail)启动，
        // 现在后台详情页已起播并带数据 start() 过来——本次 intent 带 url=true，据此完成起播复用。
        boolean wasWaiting = mWaitingDetail;
        String newUrl = intent.getStringExtra("url");
        boolean hasUrl = !TextUtils.isEmpty(newUrl);
        boolean waitDetail = intent.getBooleanExtra("music_wait_detail", false);
        if (waitDetail && !hasUrl) {
            // ★ 分类页新数据以等待态(music_wait_detail, 无 url)复用本实例：
            //   必须重置为新的一轮等待（读 source_key/source_id/标题/封面 + loading），
            //   绝不能被下面的 url 分支忽略掉——否则音乐页保持旧/空状态，一直等不到数据。
            applyWaitDetailIntent(intent);
        } else if (wasWaiting && hasUrl) {
            mWaitingDetail = false;
            applyDetailPlayback(intent);
        } else if (hasUrl && !android.text.TextUtils.equals(newUrl, url)) {
            // ★ 新内容(视频/其他来源)进音乐页：实例被复用，必须完整换成新数据，
            //   否则会残留上一首音乐的歌名/封面/歌词/队列， displaying 错误的旧数据。
            applyNewTrackFromIntent(intent);
        }
    }

    /** 返回键：设置面板打开时只关闭面板，不退出播放器 */
    @Override
    protected void onBackInvoked() {
        if (mBinding != null && mBinding.settingsPanel != null
                && mBinding.settingsPanel.getVisibility() == android.view.View.VISIBLE) {
            closeSettingsPanel();
            return;
        }
        super.onBackInvoked();
    }

    @Override
    public void finish() {
        com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.finish enter sLaunchedFromDetail=%s sFromDetailOrigin=%s sMusicStopped=%s url=%s pos=%s",
                sLaunchedFromDetail, sFromDetailOrigin, sMusicStopped, url, (player == null ? -1 : player.getCurrentPosition()));
        // 悬浮球“关闭”已彻底停止音乐：不向详情页交接续播，避免 url=null 重新缓冲/空进度。
        if (sMusicStopped) {
            // 注意：这里不重置 sMusicStopped。finish() 之后紧接着就是 onStop()，
            // 若此处置回 false，onStop 的“SKIP hold”就会失效，把已 clearMediaItems 的空播放器交给悬浮球。
            // 标记由下一次 initView/onNewIntent（重新打开音乐页）清除。
            sJustReturnedToDetail = false;
            sLaunchedFromDetail = false;
            sHandoffUrl = null;
            sHandoffTitle = null;
            sHandoffLrc = null;
            sHandoffCurrentId = null;
            sHandoffPos = -1L;
            sMusicSessionActive = false;  // 音乐彻底停止：结束全局会话
            com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.finish SKIP handoff (sMusicStopped)");
            super.finish();
            overridePendingTransition(0, R.anim.music_slide_out);
            stopBgKenBurns();
            stopGlow();
            if (mBinding != null && mBinding.visualizerRing != null) mBinding.visualizerRing.stop();
            return;
        }
        // 若本页是由视频详情页跳转而来，返回时告诉详情页：不要拦截音乐播放（让它自己播）
        // 注意：sFromDetailOrigin 是更持久的标记（不随 finish 清掉），两者任一为真都要交接。
        // 用持久标记兜底，避免 sLaunchedFromDetail 提前被清导致返回详情页时不续播/卡死。
        if (sLaunchedFromDetail || sFromDetailOrigin) {
            // “音乐详情页”开关关闭：直接清栈回分类页，不经过、不闪现详情页。
            // 置 sHomeCategoryOnFinish 供 finish() 末尾执行（此时还在 finish 内部，不能中途 startActivity）。
            if (!com.fongmi.android.tv.setting.Setting.isMusicReturnDetail()) {
                sHomeCategoryOnFinish = true;
                sJustReturnedToDetail = false;
            } else {
                sJustReturnedToDetail = true;
            }
            // 统一播放逻辑：返回详情页不销毁播放器，同一个 ExoPlayer 交给悬浮球继续播
            sLaunchedFromDetail = false;
            // Hand off current track + progress so the detail page resumes at the same point
            // (music player / detail playback layer / bubble stay in sync).
            try {
                // url 为空说明本页已无有效播放数据（如播放器被清空/换源中途 finish），
                // 绝不能用 null 覆盖交接字段，否则详情页 resumeFromMusicHandoff 拿到
                // handoffUrl=null + 有效 pos，进入“有进度无源”的错乱状态（日志 url=null pos=-1）。
                if (!TextUtils.isEmpty(url)) {
                    sHandoffUrl = url;
                    sHandoffTitle = title;
                    sHandoffLrc = srcLrc;
                    sHandoffCurrentId = currentId;
                    // 同时留一份持久副本：详情页消费清空 sHandoffXxx 后，悬浮球仍能用它校准当前曲
                    sLastHandoffUrl = url;
                    sLastHandoffCurrentId = currentId;
                }
                sHandoffPos = player == null ? -1L : player.getCurrentPosition();
            } catch (Throwable ignored) { sHandoffPos = -1L; }
        }
        boolean goHome = sHomeCategoryOnFinish;
        sHomeCategoryOnFinish = false;
        // 分类页直达进入的：开关关闭时不再开详情页；只有开关开启才打开对应详情页
        if (!goHome && !TextUtils.isEmpty(sOriginKey) && !TextUtils.isEmpty(sOriginId)) {
            try {
                com.fongmi.android.tv.ui.activity.VideoActivity.startDramaDetail(
                        this, sOriginKey, sOriginId, sOriginName, sOriginPic);
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        sOriginKey = null; sOriginId = null; sOriginName = null; sOriginPic = null;
        if (goHome) {
            // 直接清栈回分类页，不经过、不闪现详情页
            com.fongmi.android.tv.ui.activity.VideoActivity.backToHomeCategory(this);
        } else {
            super.finish();
            overridePendingTransition(0, R.anim.music_slide_out);
        }
        // 退出时收起所有动画
        stopBgKenBurns();
        stopGlow();
        if (mBinding != null && mBinding.visualizerRing != null) mBinding.visualizerRing.stop();
    }

    private ActivityMusicPlayerBinding mBinding;
    private ExoPlayer player;
    /** playerListener 是否已挂到当前 player（共享实例复用时避免重复注册） */
    private boolean listenerAttached = false;
    private ExoPlayer listenerOnPlayer;
    /** 悬浮球切歌回调：让悬浮球的上一首/下一首走本页面真实切歌逻辑 */
    private final com.fongmi.android.tv.player.music.MusicBubbleManager.SiblingCallback siblingCallback =
            step -> runOnUiThread(() -> playSibling(step));

    /** 全局唯一活跃播放器：任何页面/悬浮球接管时先释放它，杜绝两路声音并存 */
    private static volatile ExoPlayer sActivePlayer;
    public static volatile boolean sJustReturnedToDetail = false;
    /** “音乐详情页”开关关闭：finish() 时直接清栈回分类页（不回详情页）。 */
    private static volatile boolean sHomeCategoryOnFinish = false;
    /** 当前音乐页实例（弱引用）：悬浮球关闭时用它直接 finish，避免依赖可能永不到达的 onStart。 */
    private static java.lang.ref.WeakReference<MusicPlayerActivity> sInstance;
    /** 悬浮球“关闭”按钮已彻底停止音乐（stopAll）：此时不得再向详情页交接续播。 */
    private static volatile boolean sMusicStopped = false;
    public static volatile boolean sLaunchedFromDetail = false;
    /** 全局音乐会话：详情页↔播放页交接期间为 true。任何详情页实例据此避免释放正在播的共享播放器、
     *  避免重新注册音乐检测导致重跳播放页循环。彻底退出音乐（停止/回主页）时清除。 */
    public static volatile boolean sMusicSessionActive = false;
    private static volatile boolean sReleaseOnStop = false;
    /** 切歌代际标记：异步解析播放源回来时，只处理最新一次切歌，避免旧的慢请求覆盖新歌。 */
    private volatile int sourceGeneration = 0;
    /** 播放源预解析缓存：key=选集 id/url，value=直链+header+歌词。切歌时命中即免网络等待。 */
    private final java.util.LinkedHashMap<String, Playable> playableCache =
            new java.util.LinkedHashMap<String, Playable>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Playable> eldest) {
                    return size() > 12;   // LRU：最多缓存 12 首
                }
            };
    /** 持久标记：这首音乐是否源自视频详情页（不会被返回消费），供悬浮球重新打开时判断返回目标。 */
    public static volatile boolean sFromDetailOrigin = false;
    /** 直达入口(key/id)：退出时据此打开对应详情页 */
    public static volatile String sOriginKey = null;
    public static volatile String sOriginId = null;
    public static volatile String sOriginName = null;
    public static volatile String sOriginPic = null;
    /** Hand-off to the detail page: url + position + title of the track currently playing here. */
    public static volatile String sHandoffUrl = null;
    public static volatile String sHandoffTitle = null;
    /** 返回详情页时交接的歌词，供详情页播放层显示内嵌歌词。 */
    public static volatile String sHandoffLrc = null;
    /** 返回详情页时交接的当前集原始 id（选集 e.getUrl()），用于详情页激活到播放页正在播的那一集。 */
    public static volatile String sHandoffCurrentId = null;
    /** 最近一次交接的歌直链/当前集 id：sHandoffXxx 被详情页消费清空后仍保留，
     *  供 showBubbleForCurrent() 用真实交接曲覆盖悬浮球，避免详情页旧 player/episode 状态
     *  导致悬浮球显示成上一首（日志里 finish=第11集、showDetached=第7集的根因）。 */
    public static volatile String sLastHandoffUrl = null;
    public static volatile String sLastHandoffCurrentId = null;
    /** 进程内传递大体积队列/歌词：避免塞进 Intent 超过 Binder 1MB 限制导致 startActivity 失败。 */
    private static volatile String sPendingQueueJson = null;
    private static volatile String sPendingLrc = null;
    public static volatile long sHandoffPos = -1L;
    /** 悬浮球点退出：请求音乐播放器页面一起结束 */
    private static volatile boolean sFinishRequested = false;
    public static void requestFinish() {
        sFinishRequested = true;
    }

    /**
     * 悬浮球“关闭”按钮触发彻底停止音乐（stopAll）时调用：
     * 置位停止标记（让 onStop/finish 都不再交接续播），并立即结束音乐页，
     * 不依赖 onStart 消费 sFinishRequested——音乐页在后台时 onStart 可能永远不会到来，
     * 导致 Activity 滞留后台、标记悬挂，下次进入复用同一实例时状态脏掉。
     */
    public static void onMusicStoppedFromBubble() {
        sMusicStopped = true;
        sJustReturnedToDetail = false;
        sLaunchedFromDetail = false;
        // 彻底结束音乐会话：必须同步清掉，不能只依赖 finish()——
        // 若音乐页实例已销毁，finish 不会执行，sessionActive 残留会让详情页误判 returningFromMusic，
        // 导致音乐检测 listener 被禁用（点音乐选集不跳播放页）、startPlayback 被 SKIP（点短剧不进播放器）。
        sMusicSessionActive = false;
        sFromDetailOrigin = false;
        sHandoffUrl = null;
        sHandoffTitle = null;
        sHandoffLrc = null;
        sHandoffCurrentId = null;
        sHandoffPos = -1L;
        sFinishRequested = false;   // 走直接 finish，不再需要标记
        // 主动通知前台详情页恢复音乐检测 listener / 复位状态（详情页可能不会重新 onStart）。
        try { com.fongmi.android.tv.ui.activity.VideoActivity.onMusicSessionEnded(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        MusicPlayerActivity a = sInstance == null ? null : sInstance.get();
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        a.runOnUiThread(() -> {
            try {
                if (!a.isFinishing() && !a.isDestroyed()) a.finish();
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }

    /** 音乐页当前是否有存活且未在销毁的实例（供详情页判断音乐是否有可见出口）。 */
    public static boolean isMusicPageActive() {
        MusicPlayerActivity a = sInstance == null ? null : sInstance.get();
        return a != null && !a.isFinishing() && !a.isDestroyed();
    }

    /** 兼容旧调用名。 */
    public static void markMusicStopped() { onMusicStoppedFromBubble(); }
    private static void releaseActivePlayer(ExoPlayer except) {
        ExoPlayer old = sActivePlayer;
        if (old != null && old != except && !com.fongmi.android.tv.service.PlaybackService.isShared(old)) {
            try { old.stop(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            try { old.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        sActivePlayer = except;
    }
    /** 在线队列（从视频详情页传入的选集）：每项 {url, name}，为空时回退本地同目录文件 */
    private java.util.List<String[]> onlineQueue = new java.util.ArrayList<>();
    /** 播放器监听：抽出为字段，以便退出页面交出播放器、回来时重新挂上。 */
    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onPlaybackStateChanged(int playbackState) {
            if (playbackState == Player.STATE_READY) {
                mBinding.duration.setText(time(player.getDuration()));
            } else if (playbackState == Player.STATE_ENDED) {
                mBinding.play.setImageResource(R.drawable.ic_music_play);
                if (repeatMode == REPEAT_OFF) nextAuto();
            }
        }
        @Override
        public void onPlayerError(@Nullable androidx.media3.common.PlaybackException error) {
            // 播放失败（直链失效/源挂了/网络错误）：自动跳下一首，避免卡死在错误状态
            if (autoNext && repeatMode != REPEAT_ONE && playSibling(1)) return;
            // 没有下一首可跳：重置到可交互状态，避免按钮全部失效
            try { player.stop(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            mBinding.play.setImageResource(R.drawable.ic_music_play);
        }
        @Override
        public void onIsPlayingChanged(boolean isPlaying) {
            mBinding.play.setImageResource(isPlaying ? R.drawable.ic_music_pause : R.drawable.ic_music_play);
            if (isPlaying) {
                startVinylSpin();
                startVisualizer();
                startGlow();
                animateTonearm(true);
            } else {
                stopVinylSpin();
                mBinding.visualizerRing.stop();
                stopGlow();
                animateTonearm(false);
            }
        }
        @Override
        public void onAudioSessionIdChanged(int audioSessionId) {
            // audio session 就绪（或切换）时重新绑定频谱
            if (player != null && player.isPlaying()) startVisualizer();
        }
        @Override
        public void onMediaMetadataChanged(@Nullable MediaMetadata metadata) {
            if (metadata == null) return;
            // 全部从当前播放项的实时元数据取（不再用列表 item 名/文件大小/缓存名）：
            // 封面优先用播放器报告的实时封面。
            applyCover(metadata);
            // 主标题：剧集/有声书上下文固定显示剧名（不被 metadata 的“第N集”覆盖，
            // 保证直达与点音频进入显示一致）；纯音乐才用实时 metadata.title 覆盖文件名。
            if (!isDramaContext() && !TextUtils.isEmpty(metadata.title)) {
                String realTitle = String.valueOf(metadata.title);
                if (!realTitle.equals(title)) {
                    title = realTitle;
                    setHeaderTitle(title);
                }
            }
            String art = TextUtils.isEmpty(metadata.artist) ? "" : String.valueOf(metadata.artist);
            if (!art.isEmpty() && !art.equals(artist)) artist = art;
            // 副标题只显示歌手，不再拼“艺术家 - 专辑”
            if (!TextUtils.isEmpty(artist)) setHeaderSub(artist);
        }
    };
    /** 起始进度：从视频详情页「音频」按钮切过来时续播，0 表示从头。 */
    private long startPosition;
    private final LyricsRepository lyricsRepo = new LyricsRepository();
    private final ActivityResultLauncher<Intent> picker = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() != RESULT_OK) return;
                Intent data = result.getData();
                if (data == null) return;
                String url = data.getData() == null ? null : data.getData().toString();
                if (!TextUtils.isEmpty(url) && com.fongmi.android.tv.utils.MusicFormat.isMusic(url)) {
                    switchMusic(url);
                }
            });

    private String url;
    private String title;
    /** 当前剧集/队列项名称（如「第1集」「HD」）：短剧上下文 title 固定是剧名，
     *  历史记录要记这个集名而不是剧名。非队列场景为 null，回退用 title。 */
    private String currentEpisodeName;
    private String artist;
    /** 当前解析出的真实播放直链（与详情页 player().getUrl() 对齐，用于精确取歌词） */
    private String resolvedRealUrl;
    /** 歌词（只从 LyricsCache 精确取，与详情页同源） */
    private String srcLrc;
    private String srcCover;
    private boolean seeking;
    private boolean lyricOn = false;
    private RecyclerView.Adapter lyricAdapter;
    private LinearLayoutManager lyricLayout;
    private int lyricHighlight = -1;
    private boolean lyricUserScroll = false;
    private int repeatMode = REPEAT_OFF;
    private List<LyricUtil.Line> lyrics;
    private int currentLyric = -1;
    // 倍速档位
    private static final float[] SPEEDS = {1.0f, 1.25f, 1.5f, 2.0f, 0.75f};
    private static final String[] SPEED_LABELS = {"正常", "1.25倍", "1.5倍", "2倍", "0.75倍"};
    private int speedIndex = 0;
    private boolean shuffle = false;
    // 定时停止（分）；0 = 关
    private int sleepMinutes = 0;
    private long sleepDeadline = 0;
    /** 新 UI：自动连播下一首（设置面板开关） */
    private boolean autoNext = true;
    /** 源信息：用于把选集原始 id 解析成带 header 的直链 */
    private String siteKey = "";
    private String playFlag = "";
    private String currentId = "";
    private java.util.Map<String, String> currentHeaders = null;
    /** 队列切歌带来的封面/歌词 */
    private String queueCover = "";
    private String queueLrc = "";
    // ===== 美化：主题取色 / 动画 =====
    private int themeAccent = 0xFF4E9FFF;
    private android.animation.ObjectAnimator bgKenBurns;
    private android.animation.ObjectAnimator glowAnim;
    private android.animation.ValueAnimator lyricScrollAnim;
    // ===== 功能增强 =====
    private android.media.audiofx.BassBoost bassBoost;
    private android.media.audiofx.Virtualizer virtualizer;
    private android.media.audiofx.PresetReverb reverb;
    private long lyricOffsetMs = 0;      // 歌词校准偏移
    private long abA = -1, abB = -1;     // AB 循环点
    private int abStage = 0;             // 0=未设 1=已设A 2=已设AB
    private boolean fadingOut = false;   // 淡出标志
    private com.fongmi.android.tv.utils.MusicMediaKeys mediaKeys;
    /** 歌曲签名：title|artist，用于校准/缓存键 */
    private String lyricSig() { return (title == null ? url : title) + "|" + (artist == null ? "" : artist); }

    // ===== 断点续播：稳定 key + 切歌隔离 =====
    /**
     * 稳定的歌曲标识：在线选集用「站点+选集原始id」，直链/本地用 url。
     * 直链常带临时签名（?sign=...），每次解析 URL 都变，用 url 当 key 会导致断点失效/串歌。
     */
    private String progressSig() {
        if (!TextUtils.isEmpty(siteKey) && !TextUtils.isEmpty(currentId)) return siteKey + "|" + currentId;
        return url == null ? "" : url;
    }
    /** 保存当前进度（用稳定 key）。 */
    private void saveProgress(long position) {
        try {
            String sig = progressSig();
            if (TextUtils.isEmpty(sig) || position <= 0) return;
            com.fongmi.android.tv.utils.MusicPrefs.saveSongPosition(this, sig, position);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }
    /** 读取当前歌曲的断点（用稳定 key）。 */
    private long loadProgress() {
        try {
            String sig = progressSig();
            if (TextUtils.isEmpty(sig)) return 0;
            return com.fongmi.android.tv.utils.MusicPrefs.getSongPosition(this, sig);
        } catch (Throwable ignored) { return 0; }
    }

    public static void start(android.app.Activity activity, String url) {
        sFromDetailOrigin = false;   // 短版入口（Home/通知/本地文件等）：不来自详情页，清除残留标记
        start(activity, url, null);
    }

    public static void start(android.app.Activity activity, String url, String title) {
        start(activity, url, title, null);
    }

    public static void start(android.app.Activity activity, String url, String title, String lrc) {
        start(activity, url, title, lrc, 0);
    }

    /** 带起始进度：从视频详情页切到音乐播放器时续播，避免从头开始。 */
    public static void start(android.app.Activity activity, String url, String title, String lrc, long positionMs) {
        start(activity, url, title, lrc, positionMs, null);
    }
    /** 带封面：从视频详情页切到音乐播放器时把海报作为专辑封面带上。 */
    public static void start(android.app.Activity activity, String url, String title, String lrc, long positionMs, String cover) {
        start(activity, url, title, lrc, positionMs, cover, null);
    }
    /** 带队列：queueJson 为 [{"url":..,"name":..},..] 的选集列表。 */
    public static void start(android.app.Activity activity, String url, String title, String lrc, long positionMs, String cover, String queueJson) {
        start(activity, url, title, lrc, positionMs, cover, queueJson, null, null, null);
    }
    /** 带源信息：siteKey+flag+currentId 让选集原始 id 能被 SiteApi.playerContent 解析成直链。 */
    public static void start(android.app.Activity activity, String url, String title, String lrc, long positionMs, String cover, String queueJson, String siteKey, String flag, String currentId) {
        if (TextUtils.isEmpty(url)) return;
        // 大体积数据（整季选集队列、歌词）绝不塞进 Intent：
        // Binder 单事务上限约 1MB，5000 首队列 ≈1.3MB 会抛 TransactionTooLargeException，
        // 被上层 catch 吞掉后表现为“点音频直接退出”。改走进程内静态字段传递。
        sPendingQueueJson = TextUtils.isEmpty(queueJson) ? null : queueJson;
        sPendingLrc = TextUtils.isEmpty(lrc) ? null : lrc;
        Intent intent = new Intent(activity, MusicPlayerActivity.class);
        intent.putExtra("url", url);
        if (!TextUtils.isEmpty(title)) intent.putExtra("title", title);
        if (positionMs > 0) intent.putExtra("position", positionMs);
        if (!TextUtils.isEmpty(cover)) intent.putExtra("cover", cover);
        if (!TextUtils.isEmpty(siteKey)) intent.putExtra("site_key", siteKey);
        if (!TextUtils.isEmpty(flag)) intent.putExtra("flag", flag);
        if (!TextUtils.isEmpty(currentId)) intent.putExtra("current_id", currentId);
        activity.startActivity(intent);
    }

    /**
     * 复用实例(singleTop)收到新的“等待态”intent(music_wait_detail=true, 无 url)：
     * 从悬浮球进播放页返回、回分类页选新数据时会走这里。必须把本实例重置为新的一轮等待，
     * 清掉上一首的 url/队列/播放器引用，显示新标题/封面 + loading，等后台详情页推数据。
     */
    private void applyWaitDetailIntent(android.content.Intent intent) {
        com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.applyWaitDetailIntent sourceId=%s",
                intent.getStringExtra("source_id"));
        mWaitingDetail = true;
        isFromBubble = false;
        // 清掉上一首的所有数据，避免残留旧歌状态导致新数据进来后被旧状态干扰
        url = null;
        currentEpisodeName = null;
        title = intent.getStringExtra("title");
        sourceKey = Objects.toString(intent.getStringExtra("source_key"), "");
        sourceId = Objects.toString(intent.getStringExtra("source_id"), "");
        fromSource = !TextUtils.isEmpty(sourceId);
        if (TextUtils.isEmpty(title)) title = sourceId;
        siteKey = sourceKey;
        currentId = "";
        srcLrc = null;
        sPendingLrc = null;
        startPosition = 0;
        onlineQueue.clear();
        reuseFromDetailOnce = false;
        sHandoffUrl = null; sHandoffTitle = null; sHandoffLrc = null; sHandoffCurrentId = null; sHandoffPos = -1L;
        sLastHandoffUrl = null; sLastHandoffCurrentId = null;   // 新一轮播放：丢弃上一次交接副本
        sLastHandoffUrl = null; sLastHandoffCurrentId = null;   // 新一轮播放：丢弃上一次交接副本
        // 丢弃旧播放器：本轮等待会由后台详情页起播后复用共享播放器
        if (player != null) {
            try { player.removeListener(playerListener); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            listenerAttached = false;
            player = null;
        }
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.get().clearHeldData(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 重建界面：标题/封面/loading
        setHeaderTitle(title);
        try {
            setupLyricList();
            if (mBinding.lyricList != null) mBinding.lyricList.setVisibility(android.view.View.GONE);
            srcCover = intent.getStringExtra("cover");
            applySourceCoverAndLoad();
            bindCommonControls();
            forceDarkSkin();
            setupGestures();
            if (mBinding.sourceLoading != null) mBinding.sourceLoading.setVisibility(android.view.View.VISIBLE);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /**
     * 「前台直达 + 后台详情」：等待态实例收到后台详情页起播后的数据(intent)，
     * 读取 url/歌词/队列/源信息并 setupPlayer——因 sLaunchedFromDetail=true，
     * setupPlayer 会复用后台详情页已起播的共享 ExoPlayer，不重新加载、声音不断。
     */
    private void applyDetailPlayback(android.content.Intent intent) {
        try {
            if (mBinding != null && mBinding.sourceLoading != null) mBinding.sourceLoading.setVisibility(android.view.View.GONE);
            url = intent.getStringExtra("url");
            if (TextUtils.isEmpty(url)) return;
            String newTitle = intent.getStringExtra("title");
            if (!TextUtils.isEmpty(newTitle)) { title = newTitle; setHeaderTitle(title); }
            srcLrc = null;
            sPendingLrc = null;
            String newCover = intent.getStringExtra("cover");
            if (!TextUtils.isEmpty(newCover)) { srcCover = newCover; applySourceCoverAndLoad(); }
            startPosition = intent.getLongExtra("position", 0);
            siteKey = Objects.toString(intent.getStringExtra("site_key"), siteKey);
            playFlag = Objects.toString(intent.getStringExtra("flag"), "");
            currentId = Objects.toString(intent.getStringExtra("current_id"), "");
            try {
                String qj = sPendingQueueJson != null ? sPendingQueueJson : intent.getStringExtra("queue_json");
                sPendingQueueJson = null;
                if (!TextUtils.isEmpty(qj)) {
                    onlineQueue.clear();
                    org.json.JSONArray arr = new org.json.JSONArray(qj);
                    for (int i = 0; i < arr.length(); i++) {
                        org.json.JSONObject o = arr.getJSONObject(i);
                        String u = o.optString("url", "");
                        String n = o.optString("name", "");
                        String p = o.optString("pic", "");
                        String l = o.optString("lrc", "");
                        if (!TextUtils.isEmpty(u)) onlineQueue.add(new String[]{u, n, p, l});
                    }
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            // 等待态专用：后台详情页已把“这首音乐”起播到共享播放器，标记 setupPlayer 复用它。
            // 普通从详情页跳进来(视频/音频按钮)绝不设此标记——那时共享播放器可能还在播短剧，
            // 复用会把短剧 m3u8 当成音乐(加载错误音频的根因)。
            reuseFromDetailOnce = true;
            setupPlayer();
            com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.applyDetailPlayback url=%s queue=%s", url, onlineQueue.size());
        } catch (Throwable t) {
            com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.applyDetailPlayback error=%s", t.getMessage());
        }
    }

/**
     * 「前台直达 + 后台详情」专用：先把音乐页拉到前台，显示标题/封面 + loading，
     * 但不自己解析详情（music_wait_detail=true）——数据由后台 VideoActivity 起播后通过 start() 推过来。
     * 这样用户秒进播放页，同时后台详情页负责解析 flag/歌词/队列并起播共享播放器，返回时无缝接管。
     */
    public static void startWaitingDetail(android.app.Activity activity, String key, String id, String name, String pic) {
        Intent intent = new Intent(activity, MusicPlayerActivity.class);
        intent.putExtra("music_wait_detail", true);
        intent.putExtra("source_key", key);
        intent.putExtra("source_id", id);
        if (!TextUtils.isEmpty(name)) intent.putExtra("title", name);
        if (!TextUtils.isEmpty(pic)) intent.putExtra("cover", pic);
        // 来自后台详情页：返回时回到那个详情页，走 sJustReturnedToDetail 无缝接管
        sLaunchedFromDetail = true;
        sFromDetailOrigin = true;
        sMusicSessionActive = true;
        activity.startActivity(intent);
    }

    /**
     * 音乐直达入口：与短剧同构——只带站点 key + 原始 id + 标题 + 封面，
     * 播放器自己后台调 SiteApi.detailContent/playerContent 取直链、歌词、封面和选集队列，
     * 不再经过 VideoActivity 中转，彻底消除跨 Activity 播放交接。
     */
    public static void startBySource(android.app.Activity activity, String key, String id, String name, String pic) {
        if (TextUtils.isEmpty(key) || TextUtils.isEmpty(id)) return;
        // 底部音乐/分类直达：返回只回推荐流（Feed），不再打开详情页、不受「音乐详情页」开关影响。
        // 注意：sOriginName 仍保留供 isDramaContext() 固定标题显示；sOriginKey/Id 清空后
        // finish() 中的 startDramaDetail 分支不会触发（要求 key/id 同时非空）。
        sFromDetailOrigin = false;
        sLaunchedFromDetail = false;
        sOriginKey = null;
        sOriginId = null;
        sOriginName = name;
        sOriginPic = null;
        Intent intent = new Intent(activity, MusicPlayerActivity.class);
        intent.putExtra("source_key", key);
        intent.putExtra("source_id", id);
        if (!TextUtils.isEmpty(name)) intent.putExtra("title", name);
        if (!TextUtils.isEmpty(pic)) intent.putExtra("cover", pic);
        activity.startActivity(intent);
    }
    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityMusicPlayerBinding.inflate(getLayoutInflater());
    }

    /** 音乐播放器禁用全局壁纸透出：布局自带深色底 + 模糊封面背景，
     *  浅色壁纸透出会让白字不可读。 */
    @Override
    protected boolean customWall() {
        return false;
    }

    /** 强制纯黑窗口底：弹窗主题（DialogWhite/Frost 等）会把 window 背景改成浅色，
     *  主题色又会污染控件底色。播放器在 onCreate 最前面直接把 window 背景钉死纯黑，
     *  并禁用动态取色，保证任何主题/壁纸下都是稳定的深色沉浸页。 */
    @Override
    protected void applyDialogTheme() {
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF101014));
    }




    private boolean isFromBubble;
    /** 音乐直达：从站点原始 id 自己取详情，没有直接 url */
    private boolean fromSource = false;
    /** 前台直达等待态：已显示标题/封面，等待后台详情页起播后推数据过来。 */
    private boolean mWaitingDetail = false;
    /** 仅等待态后台详情页已起播本首音乐时为 true：允许 setupPlayer 复用共享播放器而不换源。 */
    private boolean reuseFromDetailOnce = false;
    private String sourceKey = "";
    private String sourceId = "";

    @Override
    protected void initView(@Nullable Bundle savedInstanceState) {
        isFromBubble = getIntent().getBooleanExtra("from_bubble", false);
        // ★ 每次选择/换源进播放页（非点悬浮球）先彻底销毁旧悬浮球数据，
        //   避免 setupPlayer 的 syncFromBubble 把上一次(如短剧)的旧封面/队列覆盖到新音乐。
        //   必须早于 setupPlayer（在 onCreate→initView 阶段），否则旧数据已经污染界面。
        if (!isFromBubble) {
            try {
                com.fongmi.android.tv.player.music.MusicBubbleManager mgr =
                        com.fongmi.android.tv.player.music.MusicBubbleManager.get();
                // 有独立播放器先释放它；共享播放器绝不 release（后面要用）。随后无条件清空所有数据字段。
                if (mgr.getHeldPlayer() != null && !com.fongmi.android.tv.service.PlaybackService.isShared(mgr.getHeldPlayer())) {
                    mgr.releaseHeld();       // 独立播放器：连同播放器一起释放（内部也会清数据）
                } else {
                    mgr.clearHeldData();     // 共享播放器/无播放器：只清数据，绝不释放共享实例
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        // 新一次进入播放页：记录实例（供悬浮球关闭时直接 finish），并清除“音乐已彻底停止”标记。
        sInstance = new java.lang.ref.WeakReference<>(this);
        sMusicStopped = false;
        url = getIntent().getStringExtra("url");
        sourceKey = Objects.toString(getIntent().getStringExtra("source_key"), "");
        sourceId = Objects.toString(getIntent().getStringExtra("source_id"), "");
        boolean waitDetail = getIntent().getBooleanExtra("music_wait_detail", false);
        fromSource = TextUtils.isEmpty(url) && !TextUtils.isEmpty(sourceId);
        title = getIntent().getStringExtra("title");
        if (waitDetail) {
            // 前台直达等待态：显示标题/封面 + loading，不自己解析；
            // 数据由后台 VideoActivity 起播后通过 start()/onNewIntent 推来，复用共享播放器。
            mWaitingDetail = true;
            if (TextUtils.isEmpty(title)) title = sourceId;
            setHeaderTitle(title);
            setupLyricList();
            if (mBinding.lyricList != null) mBinding.lyricList.setVisibility(android.view.View.GONE);
            srcLrc = null;
            srcCover = getIntent().getStringExtra("cover");
            siteKey = sourceKey;
            applySourceCoverAndLoad();
            bindCommonControls();
            forceDarkSkin();
            setupGestures();
            if (mBinding.sourceLoading != null) mBinding.sourceLoading.setVisibility(android.view.View.VISIBLE);
            return;
        }
        if (fromSource) {
            // 直达：还没有直链，先显示传入标题/封面，等后台取详情回来再 setupPlayer
            if (TextUtils.isEmpty(title)) title = sourceId;
            setHeaderTitle(title);
            setupLyricList();
            if (mBinding.lyricList != null) mBinding.lyricList.setVisibility(android.view.View.GONE);
            srcLrc = null; // 歌词只从 LyricsCache 取，不读 intent
            srcCover = getIntent().getStringExtra("cover");
            siteKey = sourceKey;
            applySourceCoverAndLoad();
            bindCommonControls();
            forceDarkSkin();
            setupGestures();
            if (mBinding.sourceLoading != null) mBinding.sourceLoading.setVisibility(android.view.View.VISIBLE);
            loadSourceDetail();
            return;
        }
        if (TextUtils.isEmpty(url)) { finish(); return; }
        if (TextUtils.isEmpty(title)) {
            title = readAudioTitle(url);
        }
        setHeaderTitle(title);
        setupLyricList();
        if (mBinding.lyricList != null) mBinding.lyricList.setVisibility(android.view.View.GONE);
        // 歌词只从 LyricsCache 精确取（与详情页同源），不读 intent / 静态字段。
        srcLrc = null;
        sPendingLrc = null;
        srcCover = getIntent().getStringExtra("cover");
        startPosition = getIntent().getLongExtra("position", 0);
        siteKey = Objects.toString(getIntent().getStringExtra("site_key"), "");
        playFlag = Objects.toString(getIntent().getStringExtra("flag"), "");
        currentId = Objects.toString(getIntent().getStringExtra("current_id"), "");
        // 解析在线选集队列
        try {
            String qj = sPendingQueueJson != null ? sPendingQueueJson : getIntent().getStringExtra("queue_json");
            sPendingQueueJson = null;
            if (!TextUtils.isEmpty(qj)) {
                org.json.JSONArray arr = new org.json.JSONArray(qj);
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.getJSONObject(i);
                    String u = o.optString("url", "");
                    String n = o.optString("name", "");
                    String pic = o.optString("pic", "");
                    String lrc = o.optString("lrc", "");
                    if (!TextUtils.isEmpty(u)) onlineQueue.add(new String[]{u, n, pic, lrc});
                }
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 源提供了封面：直接加载（Glide 体系）
        if (!TextUtils.isEmpty(srcCover)) {
            try {
                com.bumptech.glide.Glide.with(this)
                        .asBitmap().load(srcCover)
                        .into(new com.bumptech.glide.request.target.SimpleTarget<android.graphics.Bitmap>() {
                            @Override
                            public void onResourceReady(@androidx.annotation.NonNull android.graphics.Bitmap res,
                                    @Nullable com.bumptech.glide.request.transition.Transition<? super android.graphics.Bitmap> tr) {
                                crossfadeCover(res);
                                mBinding.bgArt.setImageBitmap(res);
                                mBinding.bgArt.setImageTintList(null);
                                applyThemeFromBitmap(res);
                                startBgKenBurns();
                                try {
                                    com.fongmi.android.tv.player.music.MusicBubbleManager.get().setCover(res);
                                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                            }
                        });
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        } else {
            // 无封面：用系统壁纸作为背景（保持深色蒙版可读）
            applyWallpaperBackground();
        }
        bindCommonControls();
        forceDarkSkin();
        setupGestures();
        setupPlayer();
    }

    /** 绑定播放器通用控件（普通路径与直达路径共用）。 */
    private void bindCommonControls() {
        mBinding.backBtn.setOnClickListener(v -> finish());
        mBinding.play.setOnClickListener(v -> toggle());
        mBinding.prev.setOnClickListener(v -> playSibling(-1));
        mBinding.next.setOnClickListener(v -> playSibling(1));
        mBinding.lyricBtn.setOnClickListener(v -> toggleFullscreenLyric());
        mBinding.repeatBtn.setOnClickListener(v -> cycleRepeat());
        mBinding.pickBtn.setOnClickListener(v -> pickMusic());
        mBinding.favBtn.setOnClickListener(v -> toggleFav());
        mBinding.shuffleBtn.setOnClickListener(v -> toggleShuffle());
        mBinding.queueBtn.setOnClickListener(v -> showQueueDialog());
        mBinding.speedBtn.setOnClickListener(v -> showSpeedDialog());
        mBinding.effectBtn.setOnClickListener(v -> showEffectDialog());
        mBinding.eqBtn.setOnClickListener(v -> showEqualizerDialog());
        mBinding.timerBtn.setOnClickListener(v -> showTimerDialog());
        mBinding.infoBtn.setOnClickListener(v -> showInfoDialog());
        mBinding.volumeBtn.setOnClickListener(v -> showVolumeDialog());
        // ===== 新 UI：设置面板（不常用功能入口） =====
        mBinding.settingsBtn.setOnClickListener(v -> openSettingsPanel());
        mBinding.settingsCloseBtn.setOnClickListener(v -> closeSettingsPanel());
        mBinding.settingsPanel.setOnClickListener(v -> closeSettingsPanel());
        // 频谱可视化开关
        mBinding.visualizerSwitch.setOnCheckedChangeListener((btn, checked) -> {
                mBinding.visualizerRing.setVisibility(checked ? android.view.View.VISIBLE : android.view.View.GONE);
                if (checked) startVisualizer(); else mBinding.visualizerRing.stop();
            });
        // 自动连播开关
        mBinding.autoNextSwitch.setOnCheckedChangeListener((btn, checked) -> autoNext = checked);
        // 频谱波动速度：点击循环切换 慢/标准/快/极快
        updateVisualizerSpeedText();
        mBinding.visualizerSpeedBtn.setOnClickListener(v -> {
            int next = (com.fongmi.android.tv.setting.PlayerSetting.getVisualizerSpeed() + 1) % 4;
            com.fongmi.android.tv.setting.PlayerSetting.putVisualizerSpeed(next);
            updateVisualizerSpeedText();
            if (player != null && player.isPlaying()) {
                mBinding.visualizerRing.stop();
                startVisualizer();
            }
        });
        // 播放页不熄屏
        mBinding.keepScreenSwitch.setChecked(getSharedPreferences("music", MODE_PRIVATE).getBoolean("keep_screen", false));
        mBinding.keepScreenSwitch.setOnCheckedChangeListener((btn, checked) -> {
            getWindow().setFlags(checked ? android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0,
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            getSharedPreferences("music", MODE_PRIVATE).edit().putBoolean("keep_screen", checked).apply();
        });
        if (mBinding.keepScreenSwitch.isChecked())
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        mBinding.lyricSettingBtn.setOnClickListener(v -> showLyricMenu());
        mBinding.lyricOffsetBtn.setOnClickListener(v -> showLyricOffsetDialog());
        mBinding.abLoopBtn.setOnClickListener(v -> toggleABLoop());
        mBinding.soundBoostBtn.setOnClickListener(v -> showSoundBoostDialog());
        mBinding.favoriteListBtn.setOnClickListener(v -> showFavoriteHistoryDialog());
        // 桌面歌词开关（保留状态）
        mBinding.desktopLyricSwitch.setOnCheckedChangeListener((btn, checked) ->
                getSharedPreferences("music", MODE_PRIVATE).edit().putBoolean("desktop_lyric", checked).apply());
        mBinding.desktopLyricSwitch.setChecked(getSharedPreferences("music", MODE_PRIVATE).getBoolean("desktop_lyric", false));
        mBinding.nextPreviewCard.setOnClickListener(v -> playSibling(1));
        mBinding.nextPlayBtn.setOnClickListener(v -> playSibling(1));
        applyAccentToUi();   // 初始就按主题色渲染，避免取色前显示 XML 写死蓝
        mBinding.lyricPanel.setOnClickListener(v -> toggleFullscreenLyric());
        mBinding.seek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && player != null && player.getDuration() > 0) {
                    long ms = progress * player.getDuration() / 100;
                    mBinding.position.setText(time(ms));
                    updateSeekBubble(seekBar, progress, ms);
                }
            }
            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {
                seeking = true;
                mBinding.seekBubble.setVisibility(android.view.View.VISIBLE);
            }
            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
                seeking = false;
                mBinding.seekBubble.setVisibility(android.view.View.GONE);
                if (player != null && player.getDuration() > 0) {
                    player.seekTo(seekBar.getProgress() * player.getDuration() / 100);
                    lyricUserScroll = false;
                    refreshLyricToCurrent();
                    try { com.fongmi.android.tv.player.music.MusicBubbleManager.get().refreshProgressNow(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                }
            }
        });
    }

    /** 加载封面（直达/普通路径共用）：有封面走 Glide，无封面用系统壁纸。 */
    private void applySourceCoverAndLoad() {
        // 封面实时取当前详情页正在加载/播放内容的封面（不用跳转时带的旧 pic、不用悬浮球缓存），
        // 这样从短剧/视频点音频进音乐页时，显示的一定是当前详情页这张，而非上一次的旧封面。
        String liveCover = null;
        try { liveCover = com.fongmi.android.tv.ui.activity.VideoActivity.getCurrentDetailCover(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (!TextUtils.isEmpty(liveCover)) srcCover = liveCover;
        if (!TextUtils.isEmpty(srcCover)) {
            try {
                com.bumptech.glide.Glide.with(this)
                        .asBitmap().load(srcCover)
                        .into(new com.bumptech.glide.request.target.SimpleTarget<android.graphics.Bitmap>() {
                            @Override
                            public void onResourceReady(@androidx.annotation.NonNull android.graphics.Bitmap res,
                                    @Nullable com.bumptech.glide.request.transition.Transition<? super android.graphics.Bitmap> tr) {
                                crossfadeCover(res);
                                mBinding.bgArt.setImageBitmap(res);
                                mBinding.bgArt.setImageTintList(null);
                                applyThemeFromBitmap(res);
                                startBgKenBurns();
                                try { com.fongmi.android.tv.player.music.MusicBubbleManager.get().setCover(res); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                            }
                        });
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        } else {
            applyWallpaperBackground();
        }
    }

    /** 直达：后台取详情 → 构建在线队列 → 回主线程起播。 */
    private void loadSourceDetail() {
        com.fongmi.android.tv.utils.Task.execute(() -> {
            com.fongmi.android.tv.bean.Result detail = null;
            try { detail = com.fongmi.android.tv.api.SiteApi.detailContent(sourceKey, sourceId); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            final com.fongmi.android.tv.bean.Result d = detail;
            runOnUiThread(() -> applySourceDetail(d));
        });
    }

    /** 把详情结果转成在线队列并把第一首设为当前播放源（主线程）。 */
    private void applySourceDetail(com.fongmi.android.tv.bean.Result detail) {
        if (mBinding.sourceLoading != null) mBinding.sourceLoading.setVisibility(android.view.View.GONE);
        try {
            com.fongmi.android.tv.bean.Vod vod = detail == null ? null : detail.getVod();
            String cover = vod == null ? "" : vod.getPic();
            if (!TextUtils.isEmpty(cover)) { srcCover = cover; applySourceCoverAndLoad(); }
            java.util.List<String[]> queue = new java.util.ArrayList<>();
            String flagName = "";
            if (vod != null) {
                for (com.fongmi.android.tv.bean.Flag flag : vod.getFlags()) {
                    if (flagName.isEmpty()) flagName = flag.getFlag();
                    for (com.fongmi.android.tv.bean.Episode ep : flag.getEpisodes()) {
                        String eu = ep.getUrl();
                        if (TextUtils.isEmpty(eu)) continue;
                        String en = TextUtils.isEmpty(ep.getName()) ? title : ep.getName();
                        queue.add(new String[]{eu, en, cover, ""});
                    }
                }
            }
            if (!queue.isEmpty()) {
                onlineQueue.addAll(queue);
                playFlag = flagName;
                currentId = queue.get(0)[0];
                url = currentId;
                // 历史记录记当前集名称（不是剧名）
                currentEpisodeName = queue.get(0).length > 1 ? queue.get(0)[1] : null;
                if (TextUtils.isEmpty(title) || title.equals(sourceId)) { title = queue.get(0)[1]; setHeaderTitle(title); }
            } else {
                // 兜底：无选集时把原始 id 当直链
                currentId = sourceId;
                url = sourceId;
                currentEpisodeName = null;
            }
        } catch (Throwable t) {
            currentId = sourceId;
            url = sourceId;
        }
        setupPlayer();
    }

    /** 运行时强制深色皮肤：不受弹窗主题/动态取色影响，
     *  把卡片、按钮、文字全部钉死为深底白字 iOS 风。 */
    private void forceDarkSkin() {
        int density = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        // 新 UI：prev/next 保持无底图标（布局已设置 selectableItemBackgroundBorderless），不覆盖
        // 歌词行文字
        int[] whites = {R.id.title, R.id.lyricCurrent, R.id.position, R.id.duration};
        for (int id : whites) {
            android.view.View v = findViewById(id);
            if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setTextColor(0xFFFFFFFF);
        }
        int[] grays = {R.id.artist, R.id.lyricPrev, R.id.lyricNext, R.id.headerSub};
        for (int id : grays) {
            android.view.View v = findViewById(id);
            if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setTextColor(0xFFB8B8C2);
        }
        if (mBinding.headerTitle != null) mBinding.headerTitle.setTextColor(0xFFFFFFFF);
        if (mBinding.lyricText != null) mBinding.lyricText.setTextColor(0xFFB9B9C4);
    }

    // ===== 新 UI：设置面板开合 =====
    private void openSettingsPanel() {
        // 设置面板背景跟随当前弹窗/胶囊背景色，不再写死 #FF1C1D26
        applySettingsSheetTheme();
        mBinding.settingsPanel.setVisibility(android.view.View.VISIBLE);
        mBinding.settingsPanel.setAlpha(0f);
        mBinding.settingsPanel.animate().alpha(1f).setDuration(200).start();
        mBinding.settingsSheet.setTranslationY(mBinding.settingsSheet.getHeight());
        mBinding.settingsSheet.animate().translationY(0f).setDuration(260)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        updateNextPreview();
    }

    /** 设置面板背景跟随胶囊风格：底色/描边与胶囊(cardColor/cardStroke)同源，仅上方圆角。 */
    private void applySettingsSheetTheme() {
        try {
            float density = getResources().getDisplayMetrics().density;
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            gd.setColor(com.fongmi.android.tv.ui.dialog.ChipThemeHelper.cardColor(this));
            gd.setCornerRadii(new float[]{24f * density, 24f * density, 24f * density, 24f * density, 0f, 0f, 0f, 0f});
            int sw = Math.max(1, Math.round(1.5f * density));
            gd.setStroke(sw, com.fongmi.android.tv.ui.dialog.ChipThemeHelper.cardStroke(this));
            mBinding.settingsSheet.setBackground(gd);
            applySettingsSheetTextTheme();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /**
     * A 方案：设置面板内文字/图标跟随浅色风格。
     * 浅色档把接近白色/浅灰的文字与图标 tint 换成深色（避免浅底白字）；
     * 蓝色系分组标题/强调色保留；切回深色档时用 tag 记录的原始色恢复。
     */
    private static final int TAG_ORIGINAL_COLOR = 0x7F050101;
    private void applySettingsSheetTextTheme() {
        // 与背景同源：明暗由「胶囊背景」决定，目标文字色用胶囊文字色
        int chipBg = com.fongmi.android.tv.ui.dialog.ChipThemeHelper.cardColor(this);
        boolean light = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.isLight(chipBg);
        applyPanelTextRecursive(mBinding.settingsSheet, light);
    }
    private void applyPanelTextRecursive(android.view.View v, boolean light) {
        if (v == null) return;
        if (v instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) v;
            Object tag = tv.getTag(TAG_ORIGINAL_COLOR);
            if (light) {
                if (tag == null) tv.setTag(TAG_ORIGINAL_COLOR, tv.getCurrentTextColor());
                int cur = tv.getCurrentTextColor();
                if (isNearWhite(cur)) tv.setTextColor(com.fongmi.android.tv.ui.dialog.ChipThemeHelper.textNormal(this));
            } else if (tag instanceof Integer) {
                tv.setTextColor((Integer) tag);
                tv.setTag(TAG_ORIGINAL_COLOR, null);
            }
        } else if (v instanceof android.widget.ImageView) {
            android.widget.ImageView iv = (android.widget.ImageView) v;
            Object tag = iv.getTag(TAG_ORIGINAL_COLOR);
            if (light) {
                if (tag == null) {
                    // 用 colorFilter 反推当前 tint 不方便，统一按浅色图标处理并记录一个标记
                    iv.setTag(TAG_ORIGINAL_COLOR, Boolean.TRUE);
                    iv.setColorFilter(com.fongmi.android.tv.ui.dialog.ChipThemeHelper.textNormal(this));
                }
            } else if (tag instanceof Boolean) {
                // 恢复面板图标默认浅色 tint（XML 中统一 #FFC9D2E0）
                iv.setColorFilter(0xFFC9D2E0);
                iv.setTag(TAG_ORIGINAL_COLOR, null);
            }
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyPanelTextRecursive(g.getChildAt(i), light);
        }
    }
    /** 亮度接近白/浅灰（中性文字/图标），需要浅底时转深；彩色强调色保留 */
    private static boolean isNearWhite(int color) {
        int r = android.graphics.Color.red(color), g = android.graphics.Color.green(color), b = android.graphics.Color.blue(color);
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        return (max - min) < 40 && (0.299 * r + 0.587 * g + 0.114 * b) > 150;
    }

    private void closeSettingsPanel() {
        mBinding.settingsSheet.animate().translationY(mBinding.settingsSheet.getHeight()).setDuration(200).start();
        mBinding.settingsPanel.animate().alpha(0f).setDuration(200).withEndAction(() ->
                mBinding.settingsPanel.setVisibility(android.view.View.GONE)).start();
    }

    /** 是否单曲（只有一个播放链接）：在线队列≤1 且本地同目录无其它音乐。
     *  单曲场景隐藏「下一首」卡片与歌词面板（单个音频通常没有歌词，显示“暂无歌词”没有意义）。 */
    private boolean isSingleTrack() {
        java.util.List<java.io.File> local = null;
        try { local = listQueue(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        int onlineN = onlineQueue == null ? 0 : onlineQueue.size();
        int localN = local == null ? 0 : local.size();
        return onlineN <= 1 && localN <= 1;
    }

    /** 依据是否单曲刷新「下一首卡片 / 歌词区」可见性。 */
    private void applySingleTrackUi() {
        boolean single = isSingleTrack();
        if (mBinding.nextPreviewCard != null)
            mBinding.nextPreviewCard.setVisibility(single ? android.view.View.GONE : android.view.View.VISIBLE);
        if (single) {
            lyricOn = false;
            mBinding.lyricPanel.setVisibility(android.view.View.GONE);
            if (mBinding.lyricList != null) mBinding.lyricList.setVisibility(android.view.View.GONE);
        }
    }

    /** 是否剧集/有声书上下文（来自详情页、分类直达、或多选集队列）：
     *  此时顶部标题固定显示剧名，不被播放器 metadata 的集名或切歌 displayName 覆盖，
     *  保证「直达」与「点音频进入」两种入口显示一致。 */
    private boolean isDramaContext() {
        if (sFromDetailOrigin || sLaunchedFromDetail) return true;
        if (!TextUtils.isEmpty(sOriginName)) return true;
        return onlineQueue != null && onlineQueue.size() > 1;
    }

    /** 无歌词时的默认显示：很多条目是有声书/音频而非歌曲，不再显示"暂无歌词"，
     *  改为显示当前标题（有意义信息）；标题为空则留空。 */
    private void setNoLyricText() {
        String t = TextUtils.isEmpty(title) ? "" : title;
        mBinding.lyricText.setText(t);
    }

    /** 更新「下一首」预览卡片：在线队列/本地目录下首曲名 */
    private void updateNextPreview() {
        try {
            if (isSingleTrack()) {
                mBinding.nextPreviewCard.setVisibility(android.view.View.GONE);
                return;
            } else {
                mBinding.nextPreviewCard.setVisibility(android.view.View.VISIBLE);
            }
            String nextName = null;
            if (onlineQueue != null && onlineQueue.size() >= 2) {
                int idx = -1;
                String key = TextUtils.isEmpty(currentId) ? url : currentId;
                for (int i = 0; i < onlineQueue.size(); i++) {
                    if (onlineQueue.get(i)[0].equals(key)) { idx = i; break; }
                }
                if (idx < 0) idx = 0;
                int next = (idx + 1) % onlineQueue.size();
                String[] nq = onlineQueue.get(next);
                nextName = nq[1];
                if (nq.length > 2 && !TextUtils.isEmpty(nq[2])) {
                    try {
                        com.bumptech.glide.Glide.with(this).load(nq[2]).centerCrop()
                                .placeholder(R.drawable.ic_music_note)
                                .error(R.drawable.ic_music_note)
                                .into(mBinding.nextCover);
                    } catch (Throwable ignored) {
                        mBinding.nextCover.setImageResource(R.drawable.ic_music_note);
                    }
                } else {
                    // 队列无封面：用当前歌曲封面兜底，避免白色空块
                    if (!TextUtils.isEmpty(srcCover)) {
                        try {
                            com.bumptech.glide.Glide.with(this).load(srcCover).centerCrop()
                                    .placeholder(R.drawable.ic_music_note)
                                    .error(R.drawable.ic_music_note)
                                    .into(mBinding.nextCover);
                        } catch (Throwable ignored) {
                            mBinding.nextCover.setImageResource(R.drawable.ic_music_note);
                        }
                    } else {
                        mBinding.nextCover.setImageResource(R.drawable.ic_music_note);
                    }
                }
            } else {
                java.util.List<java.io.File> queue = listQueue();
                if (queue != null && queue.size() >= 2) {
                    java.io.File cur = new java.io.File(url.replaceFirst("file://", "").split("[?#]")[0]);
                    int idx = queue.indexOf(cur);
                    if (idx >= 0) {
                        java.io.File nf = queue.get((idx + 1) % queue.size());
                        nextName = readAudioTitle(nf);
                    }
                }
            }
            mBinding.nextTitle.setText(android.text.TextUtils.isEmpty(nextName) ? "—" : nextName);
        } catch (Throwable ignored) {
            mBinding.nextTitle.setText("—");
        }
    }

    /**
     * 把「选集原始 id」解析成可播放的直链 + header。
     * 有 siteKey/flag 时走 spider 的 playerContent（该源需要 POST /js/play.php + Referer）；
     * 没有源信息（本地文件/直链）时原样返回。
     */
    private static class Playable {
        String url;
        Map<String, String> headers;
        String lrc;
        Playable(String url, Map<String, String> headers, String lrc) {
            this.url = url; this.headers = headers; this.lrc = lrc;
        }
    }

    private Playable resolvePlayable(String idOrUrl) {
        if (TextUtils.isEmpty(idOrUrl)) return null;
        if (TextUtils.isEmpty(siteKey)) return new Playable(idOrUrl, null, null);
        // 命中预解析缓存：直接返回，切歌零网络等待
        synchronized (playableCache) {
            Playable cached = playableCache.get(idOrUrl);
            if (cached != null) {
                // LyricsCache 有 200 条上限可能被淘汰，命中解析缓存时补写歌词，保证切歌能取到。
                if (!TextUtils.isEmpty(cached.lrc)) {
                    com.fongmi.android.tv.utils.LyricsCache.put(idOrUrl, cached.lrc);
                    if (!TextUtils.isEmpty(cached.url)) com.fongmi.android.tv.utils.LyricsCache.put(cached.url, cached.lrc);
                }
                return cached;
            }
        }
        // 网络解析失败时重试一次，降低偶发失败概率
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                com.fongmi.android.tv.bean.Result r = com.fongmi.android.tv.api.SiteApi.playerContent(siteKey, playFlag, idOrUrl);
                String real = r == null ? "" : r.getRealUrl();
                if (!TextUtils.isEmpty(real)) {
                    String lrc = r == null ? null : r.getLrc();
                    // 与 PlaybackActivity 解析播放地址时一致：把 spider 返回的 lrc 写进 LyricsCache。
                    // 详情页正是从这里精确取歌词；播放页切歌自己解析时也必须写入，否则切歌取不到。
                    if (!TextUtils.isEmpty(lrc)) {
                        com.fongmi.android.tv.utils.LyricsCache.put(idOrUrl, lrc);
                        com.fongmi.android.tv.utils.LyricsCache.put(real, lrc);
                    }
                    Playable p = new Playable(real, r == null ? null : r.getHeader(), lrc);
                    synchronized (playableCache) { playableCache.put(idOrUrl, p); }   // 缓存解析结果，供本次/下次切歌复用
                    return p;
                }
            } catch (Throwable t) {
                if (attempt == 0) { try { Thread.sleep(300); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
            }
        }
        return new Playable(idOrUrl, null, null);
    }

    /** 构造带 header 的 MediaItem：header 放进 RequestMetadata.extras，ExoPlayer DataSource 会读取。 */
    private MediaItem buildMediaItem(String playUrl, Map<String, String> headers) {
        androidx.media3.common.MediaItem.RequestMetadata.Builder rm =
                new androidx.media3.common.MediaItem.RequestMetadata.Builder().setMediaUri(android.net.Uri.parse(playUrl));
        if (headers != null) {
            android.os.Bundle extras = new android.os.Bundle();
            for (Map.Entry<String, String> h : headers.entrySet()) extras.putString(h.getKey(), h.getValue());
            rm.setExtras(extras);
        }
        return new MediaItem.Builder().setUri(playUrl).setRequestMetadata(rm.build()).build();
    }

    /** 真正设置播放源：本地/直链同步设置；在线选集后台解析（避免 UI 线程网络请求导致切歌卡）。 */
    private void applyMediaSource(String idOrUrl, long positionMs) {
        final int gen = ++sourceGeneration;
        // 无源信息（本地文件/直链）：无需网络解析，直接同步设置，保持切歌即时
        if (TextUtils.isEmpty(siteKey)) {
            applyResolvedMedia(new Playable(idOrUrl, null, null), positionMs);
            return;
        }
        // 在线选集：后台解析直链 + header + 歌词，解析期间显示 loading，避免阻塞 UI
        if (mBinding.sourceLoading != null) mBinding.sourceLoading.setVisibility(android.view.View.VISIBLE);
        com.fongmi.android.tv.utils.Task.execute(() -> {
            final Playable p = resolvePlayable(idOrUrl);
            runOnUiThread(() -> {
                if (gen != sourceGeneration) return;   // 已有更新的切歌，丢弃这次过期结果
                if (mBinding.sourceLoading != null) mBinding.sourceLoading.setVisibility(android.view.View.GONE);
                applyResolvedMedia(p, positionMs);
            });
        });
    }

    /** 主线程：把解析好的播放源真正交给播放器（含歌词优先级、封面、断点、AB 循环）。 */
    private void applyResolvedMedia(Playable p, long positionMs) {
        if (player == null) return;
        if (p == null || TextUtils.isEmpty(p.url)) p = new Playable(url, null, null);
        currentHeaders = p.headers;
        // 记录真实直链，供 LyricsCache 精确取歌词（与详情页 player().getUrl() 对齐）。
        resolvedRealUrl = p.url;
        // 歌词来源与详情页完全一致：只从 LyricsCache 精确取（由 PlaybackActivity 写缓存）。
        // 不再用 p.lrc / queueLrc / intent，避免音乐页自己解析或队列共用歌词造成串歌。
        srcLrc = resolveLyricsFromCache();
        // 封面：队列带入
        if (!TextUtils.isEmpty(queueCover)) applyQueueCover(queueCover);
        player.setMediaItem(buildMediaItem(p.url, p.headers));
        player.setPlayWhenReady(true);
        player.prepare();
        // 断点续播：无 intent 进度时读取本地保存的进度
        // 用稳定 key（站点+选集id），不能用 url：直链带临时签名，每次解析都变，会读不到/串歌
        long resume = positionMs > 0 ? positionMs : loadProgress();
        if (resume > 0) {
            long dur = player.getDuration();
            // 断点超过总时长（换了版本/时长变了）就不 seek，避免跳到结尾
            if (dur <= 0 || resume < dur - 1000) player.seekTo(resume);
        }
        // 歌词校准 + AB 循环点
        lyricOffsetMs = com.fongmi.android.tv.utils.MusicPrefs.getLyricOffset(this, lyricSig());
        long[] ab = com.fongmi.android.tv.utils.MusicPrefs.getAB(this, url);
        if (ab != null) { abA = ab[0]; abB = ab[1]; abStage = 2; }
        else { abA = -1; abB = -1; abStage = 0; }
        // 播放源就绪后再加载歌词（解析可能带来新歌词）
        if (lyricOn) loadLyric();
        // 后台预解析下一首播放源，切歌时命中缓存零等待
        preloadNextSource();
    }

    /** 后台预解析下一首的直链+header+歌词，存入 playableCache，切歌即时。 */
    private void preloadNextSource() {
        if (TextUtils.isEmpty(siteKey) || onlineQueue == null || onlineQueue.size() < 2) return;
        final int gen = sourceGeneration;
        String key = TextUtils.isEmpty(currentId) ? url : currentId;
        int idx = -1;
        for (int i = 0; i < onlineQueue.size(); i++) if (onlineQueue.get(i)[0].equals(key)) { idx = i; break; }
        if (idx < 0) return;
        final String nextId = onlineQueue.get(nextIndex(onlineQueue.size(), idx))[0];
        if (TextUtils.isEmpty(nextId)) return;
        com.fongmi.android.tv.utils.Task.execute(() -> {
            if (gen != sourceGeneration) return;   // 已切歌，放弃这次预加载
            try { resolvePlayable(nextId); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }

    private void setupPlayer() {
        // ===== 方案A：彻底统一——音乐页永远使用 PlaybackService 的共享 ExoPlayer =====
        // 详情页/音乐页/悬浮球共用同一实例，从架构上根治双声源，返回时天然无缝。
        // 确保服务已启动（onCreate 同步 setService），再取共享 player；绝不 new 独立实例。
        com.fongmi.android.tv.service.PlaybackService svc = com.fongmi.android.tv.server.Server.get().getService();
        if (svc == null) {
            try { startService(new Intent(this, com.fongmi.android.tv.service.PlaybackService.class)); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            svc = com.fongmi.android.tv.server.Server.get().getService();
        }
        ExoPlayer shared = svc == null ? null : svc.getSharedPlayer();
        if (shared != null) player = shared;
        try { com.fongmi.android.tv.service.PlaybackService.setMusicOccupied(true); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 彻底统一：不再 new ExoPlayer，也不再 retrieve 悬浮球的私有实例。
        // startService 后服务 onCreate 同步 setService，此处通常已能拿到；极端拿不到才兜底 new。
        if (player == null) player = new ExoPlayer.Builder(this).build(); // 最后兜底，正常不会走到
        releaseActivePlayer(player);   // 全局单路：先停掉任何其他实例（含旧页面残留）
        // player 实例变了：监听需要重新挂
        if (listenerAttached && listenerOnPlayer != player) listenerAttached = false;
        listenerOnPlayer = player;
        player.setRepeatMode(REPEAT_OFF == repeatMode ? Player.REPEAT_MODE_OFF : Player.REPEAT_MODE_ONE);
        // 避免对同一个共享播放器重复 addListener（从悬浮球进入会复用同一实例）
        if (!listenerAttached) { player.addListener(playerListener); listenerAttached = true; }
        // 复用已在播的播放器时，STATE_READY 回调早已发生，新挂的 listener 收不到，
        // 导致总时长/进度/播放图标保持默认（无最终时间）。这里立即用当前状态同步一次。
        try {
            mBinding.duration.setText(time(player.getDuration()));
            mBinding.position.setText(time(player.getCurrentPosition()));
            mBinding.play.setImageResource(player.isPlaying() ? R.drawable.ic_music_pause : R.drawable.ic_music_play);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 媒体按键（蓝牙耳机/系统）：先释放旧的，避免同 id session 重复创建崩溃
        if (mediaKeys != null) { try { mediaKeys.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } mediaKeys = null; }
        try { mediaKeys = new com.fongmi.android.tv.utils.MusicMediaKeys(this, player); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 从悬浮球进入：共享播放器已经在播（悬浮球交接过来的就是它），绝不重新 setMediaItem，
        // 交给 onStart 里统一的取回/续播逻辑（与详情页进入走同一条路），避免暂停卡顿。
        boolean reuse = false;
        if (isFromBubble && player != null) {
            // 从悬浮球进入：共享实例已有播放源就复用
            try { reuse = player.getMediaItemCount() > 0; } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        // 无缝对接：从详情页跳进来时，共享播放器已经由详情页起播了这首音乐。
        // 此时可能还在 buffering（未 READY），但只要已有播放源就复用，绝不重新 setMediaItem——
        // 否则刚起播的歌会被重新加载而卡断。播放器会自己缓冲到 READY 继续播。
        if (!reuse && reuseFromDetailOnce && player != null) {
            try {
                boolean hasItem = player.getMediaItemCount() > 0;
                int state = player.getPlaybackState();
                reuse = hasItem && state != androidx.media3.common.Player.STATE_IDLE;
                com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.setupPlayer fromDetail reuse=%s hasItem=%s state=%s",
                        reuse, hasItem, state);
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            reuseFromDetailOnce = false;   // 一次性消费
        }
        if (reuse) {
            // 从悬浮球进入：无论播放器是共享实例还是悬浮球托管实例，都绝不重新 setMediaItem，
            // 否则正在播的歌会重新加载而「卡断一下」。这里只同步元信息，声音由 onStart 的取回逻辑无缝接管。
            syncFromBubble();
        } else {
            // 详情页进入等常规路径：优先用选集原始 id 解析（带 header/Referer），没有则直接播放传入 url
            applyMediaSource(TextUtils.isEmpty(currentId) ? url : currentId, startPosition);
        }
        startPosition = 0;
        // 播放历史：短剧上下文记「剧名 + 选集」，普通音乐记歌名
        com.fongmi.android.tv.utils.MusicPrefs.addHistory(this, url, title, currentEpisodeName);
        // 进入播放页自动打开歌词面板。歌词加载：非复用路径由 applyResolvedMedia 在播放源
        // （含 source 解析出的歌词）就绪后触发；复用路径（悬浮球进入）没有走解析，这里补一次。
        // 单曲（只有一个音频链接）不显示“暂无歌词”：隐藏歌词面板与下一首卡片
        applySingleTrackUi();
        if (!isSingleTrack()) {
            lyricOn = true;
            mBinding.lyricPanel.setVisibility(android.view.View.VISIBLE);
            if (reuse) loadLyric();
        }
        updateNextPreview();
        syncPlayIconNow();
    }

    /** 依据播放器当前真实状态刷新播放/暂停图标（复用共享播放器时 listener 未必重放 onIsPlayingChanged） */
    private void syncPlayIconNow() {
        try {
            boolean playing = player != null && player.isPlaying();
            if (mBinding != null && mBinding.play != null) mBinding.play.setImageResource(playing ? R.drawable.ic_music_pause : R.drawable.ic_music_play);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 播放结束：单曲循环由 ExoPlayer 处理，顺序/列表循环则跳下一首（当前为单曲，即重新播放）。 */
    private void nextAuto() {
        if (player == null) return;
        // 自动连播开关关闭：只重播当前曲
        if (!autoNext) { player.seekTo(0); player.play(); return; }
        // 列表循环/顺序模式：同目录自动连播下一首；无邻居则重播
        if (repeatMode != REPEAT_ONE && playSibling(1)) return;
        player.seekTo(0);
        player.play();
    }

    private void toggle() {
        if (player == null) return;
        if (player.isPlaying()) player.pause();
        else player.play();
    }

    private void cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3;
        if (player != null) {
            player.setRepeatMode(repeatMode == REPEAT_OFF ? Player.REPEAT_MODE_OFF
                    : repeatMode == REPEAT_ONE ? Player.REPEAT_MODE_ONE
                    : Player.REPEAT_MODE_ALL);
        }
        int res = repeatMode == REPEAT_OFF ? R.string.music_repeat_off
                : repeatMode == REPEAT_ONE ? R.string.music_repeat_one
                : R.string.music_repeat_all;
        mBinding.repeatText.setText(res);
        mBinding.repeatIcon.setImageResource(repeatMode == REPEAT_ONE ? R.drawable.ic_music_repeat_one : R.drawable.ic_music_repeat);
        mBinding.repeatIcon.setColorFilter(repeatMode == REPEAT_OFF ? 0xFFFFFFFF : themeAccent);
        mBinding.repeatText.setTextColor(repeatMode == REPEAT_OFF ? 0xFFFFFFFF : themeAccent);
    }

    private void toggleLyric() {
        if (isSingleTrack()) {  // 单曲无歌词，不切换、不显示“暂无歌词”
            mBinding.lyricPanel.setVisibility(android.view.View.GONE);
            return;
        }
        lyricOn = !lyricOn;
        mBinding.lyricPanel.setVisibility(lyricOn ? android.view.View.VISIBLE : android.view.View.GONE);
        if (lyricOn && lyrics == null) {
            mBinding.lyricText.setText(R.string.music_lyric_none);
            loadLyric();
        } else if (lyricOn && lyrics != null) {
            updateLyric();
        }
    }

    /** Tap fixed panel -> show scrollable full lyric list, scroll to current line. */
    private void showScrollableLyrics() {
        if (lyrics == null || lyrics.isEmpty()) return;
        if (lyricAdapter != null) lyricAdapter.notifyDataSetChanged();
        mBinding.lyricPanel.setVisibility(android.view.View.GONE);
        mBinding.lyricList.setVisibility(android.view.View.VISIBLE);
        lyricUserScroll = false;
        int idx = Math.max(0, currentLyric);
        mBinding.lyricList.post(() -> {
            if (lyricLayout != null) centerLyricLine(idx);
        });
    }

    /** Back to fixed lyric panel. */
    private void showFixedLyrics() {
        mBinding.lyricList.setVisibility(android.view.View.GONE);
        mBinding.lyricPanel.setVisibility(android.view.View.VISIBLE);
        updateLyric();
    }

    /**
     * 歌词来源必须与详情页完全一致：只从 LyricsCache 精确匹配当前播放器的 key / url。
     * 缓存由解析播放地址时写入（PlaybackActivity 首播、音乐页 resolvePlayable 切歌），
     * 内容都是 spider playerContent 返回的 lrc。
     * 没有歌词就明确显示“暂无歌词”，不再按歌名联网搜索，避免拿到不匹配的歌词。
     */
    private String resolveLyricsFromCache() {
        String lrc = null;
        try {
            // 与详情页 loadDetailLyrics() 同源：只从 LyricsCache 精确取。
            // 详情页用 player().getKey()/getUrl()；音乐页的 player 是 ExoPlayer（无 key），
            // 这里用解析出的真实直链 resolvedRealUrl（= realUrl，PlaybackActivity 按它缓存）
            // 以及当前选集 id / 传入 url 精确匹配，绝不做模糊匹配。
            if (!android.text.TextUtils.isEmpty(resolvedRealUrl))
                lrc = com.fongmi.android.tv.utils.LyricsCache.getExact(resolvedRealUrl);
            if (android.text.TextUtils.isEmpty(lrc) && !android.text.TextUtils.isEmpty(url))
                lrc = com.fongmi.android.tv.utils.LyricsCache.getExact(url);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        return android.text.TextUtils.isEmpty(lrc) ? null : lrc;
    }

    /** Load lyric：与详情页同源，只认 PlaybackActivity 写入 LyricsCache 的歌词。 */
    private void loadLyric() {
        String lrc = resolveLyricsFromCache();
        srcLrc = lrc;
        if (!TextUtils.isEmpty(lrc)) {
            setLyricText(lrc);
            if (!lyricOn) toggleLyric();
        } else {
            // 没有歌词就明确清空，不联网、不沿用上一首/队列/intent 的歌词。
            lyrics = null;
            currentLyric = -1;
            if (mBinding != null) {
                if (mBinding.lyricText != null) mBinding.lyricText.setText(R.string.music_lyric_none);
                if (mBinding.lyricCurrent != null) mBinding.lyricCurrent.setText("");
                if (mBinding.lyricPrev != null) mBinding.lyricPrev.setText("");
                if (mBinding.lyricNext != null) mBinding.lyricNext.setText("");
                if (mBinding.lyricList != null) mBinding.lyricList.setVisibility(android.view.View.GONE);
                if (lyricAdapter != null) lyricAdapter.notifyDataSetChanged();
            }
        }
    }

    /** 使用新移植的 LyricsRepository 搜索歌词（6 大平台），失败回退旧 API。 */
    private void loadLyricViaEngine() {
        final int gen = sourceGeneration;
        final String songUrl = url;
        long dur = player == null ? 0 : player.getDuration();
        LyricsRequest req = LyricsRequest.fromTitle(
                url == null ? "" : url, url == null ? "" : url,
                title == null ? "" : title, artist == null ? "" : artist, dur);
        lyricsRepo.loadPreferWord(req, result -> {
            if (gen != sourceGeneration || !java.util.Objects.equals(songUrl, url)) return;   // 已切歌，丢弃旧歌词
            if (result != null && result.isValid() && !TextUtils.isEmpty(result.getLyrics())) {
                final String text = result.getLyrics();
                runOnUiThread(() -> {
                    if (gen != sourceGeneration || !java.util.Objects.equals(songUrl, url)) return;
                    setLyricText(text);
                });
            }
        });
    }

    // ===== 新增：歌曲信息弹窗 =====
    private void showInfoDialog() {
        StringBuilder sb = new StringBuilder();
        sb.append("歌名：").append(mBinding.headerTitle.getText()).append("\n");
        sb.append("歌手：").append(TextUtils.isEmpty(artist) ? "未知" : artist).append("\n");
        if (player != null) {
            sb.append("时长：").append(time(player.getDuration())).append("\n");
            String fmt = "未知";
            try {
                androidx.media3.common.Format f = player.getAudioFormat();
                if (f != null) {
                    if (f.sampleRate > 0) fmt = f.sampleRate + " Hz";
                    if (f.channelCount > 0) fmt += " / " + f.channelCount + " ch";
                    if (!TextUtils.isEmpty(f.sampleMimeType)) fmt += "\n         " + f.sampleMimeType;
                    if (f.bitrate > 0) fmt += " / " + (f.bitrate / 1000) + " kbps";
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            sb.append("音质：").append(fmt).append("\n");
        }
        sb.append("文件：").append(android.net.Uri.decode(url));
        com.fongmi.android.tv.ui.dialog.MusicSettingDialog.create(
                getString(R.string.music_info), sb.toString(), null)
                .positive(getString(android.R.string.ok), null)
                .show(getSupportFragmentManager(), "info");
    }

    // ===== 新增：音量弹窗 =====
    private void showVolumeDialog() {
        if (player == null) return;
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        android.widget.TextView label = new android.widget.TextView(this);
        label.setText("音量 " + Math.round(player.getVolume() * 100) + "%");
        label.setTextSize(14);
        box.addView(label);
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(100);
        bar.setProgress(Math.round(player.getVolume() * 100));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int p, boolean fromUser) {
                if (player != null) player.setVolume(p / 100f);
                label.setText("音量 " + p + "%");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) { }
        });
        box.addView(bar, new android.widget.LinearLayout.LayoutParams(-1, -2));
        com.fongmi.android.tv.ui.dialog.MusicSettingDialog.create(
                getString(R.string.music_volume), null, box)
                .positive(getString(android.R.string.ok), null)
                .show(getSupportFragmentManager(), "volume");
    }

    // ===== 新增：头部文字同步 =====
    private void setHeaderTitle(String s) {
        if (s == null) return;
        mBinding.headerTitle.setText(s);
        mBinding.title.setText(s);
        if (mediaKeys != null) mediaKeys.setMetadata(s, artist);
    }

    private void setHeaderSub(String s) {
        if (s == null) return;
        mBinding.headerSub.setText(s);
        mBinding.artist.setText(s);
    }

    // ===== 新增：黑胶旋转动画 =====
    private android.animation.ObjectAnimator vinylAnim;

    private void startVinylSpin() {
        if (mBinding.vinylPlate == null) return;
        if (vinylAnim != null && vinylAnim.isRunning()) return;
        vinylAnim = android.animation.ObjectAnimator.ofFloat(mBinding.vinylPlate, "rotation", 0f, 360f);
        vinylAnim.setDuration(20000L);
        vinylAnim.setInterpolator(new android.view.animation.LinearInterpolator());
        vinylAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        vinylAnim.start();
    }

    private void stopVinylSpin() {
        if (vinylAnim != null) {
            vinylAnim.cancel();
            vinylAnim = null;
        }
    }

    /** 启动动态频谱（绑定当前 audio session） */
    private void startVisualizer() {
        if (player == null || mBinding.visualizerRing == null) return;
        if (mBinding.visualizerRing.getVisibility() != android.view.View.VISIBLE) return;
        try { mBinding.visualizerRing.start(player.getAudioSessionId()); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 刷新频谱速度文案（慢/标准/快/极快） */
    private void updateVisualizerSpeedText() {
        String[] labels = {"慢", "标准", "快", "极快"};
        int speed = com.fongmi.android.tv.setting.PlayerSetting.getVisualizerSpeed();
        mBinding.visualizerSpeedText.setText(labels[Math.max(0, Math.min(3, speed))]);
    }

    private void setLyricText(String raw) {
        if (!TextUtils.isEmpty(raw)) com.fongmi.android.tv.utils.MusicPrefs.cacheLyric(this, lyricSig(), raw);
        // 应用保存的歌词字号
        float[] sizes = {14f, 18f, 22f, 26f};
        int ls = getSharedPreferences("music", MODE_PRIVATE).getInt("lyric_size", 1);
        float baseSize = sizes[Math.max(0, Math.min(3, ls))];
        mBinding.lyricCurrent.setTextSize(fullscreenLyric ? Math.max(24f, baseSize + 6f) : baseSize);
        lyrics = LyricUtil.parse(raw);
        // 默认固定歌词面板；若处于“唱片换歌词”模式则保持可滚动列表
        if (lyricAdapter != null) lyricAdapter.notifyDataSetChanged();
        mBinding.lyricList.setVisibility(fullscreenLyric ? android.view.View.VISIBLE : android.view.View.GONE);
        mBinding.lyricPanel.setVisibility(fullscreenLyric ? android.view.View.GONE : android.view.View.VISIBLE);
        com.fongmi.android.tv.App.post(() -> {
            if (!lyricOn) return;
            currentLyric = -1;
            updateLyric();
        });
    }

    private void refreshLyricToCurrent() {
        if (lyrics == null || lyrics.isEmpty()) return;
        long pos = (player == null ? 0 : player.getCurrentPosition()) + lyricOffsetMs;
        int idx = LyricUtil.findIndex(lyrics, pos);
        currentLyric = idx;
        if (lyricAdapter != null) lyricAdapter.notifyDataSetChanged();
        centerLyricLine(idx);
        applyFixedLyricPanel(pos, idx);
    }
    private void centerLyricLine(int idx) {
        if (lyricLayout == null || mBinding.lyricList.getHeight() <= 0) return;
        final int target = Math.max(0, idx);
        int rowH = (int) dpPx(47f);
        int offset = mBinding.lyricList.getHeight() / 2 - rowH / 2;
        mBinding.lyricList.post(() -> lyricLayout.scrollToPositionWithOffset(target, Math.max(0, offset)));
    }
    private void applyFixedLyricPanel(long pos, int idx) {
        mBinding.lyricPrev2.setVisibility(android.view.View.VISIBLE);
        mBinding.lyricNext2.setVisibility(android.view.View.VISIBLE);
        int n = lyrics.size();
        if (idx < 0) {
            mBinding.lyricPrev2.setText("");
            mBinding.lyricText.setText(n > 0 ? lyrics.get(0).text : "");
            mBinding.lyricPrev.setText(n > 1 ? lyrics.get(1).text : "");
            mBinding.lyricCurrent.setText(n > 2 ? lyrics.get(2).text : "");
            mBinding.lyricNext.setText(n > 3 ? lyrics.get(3).text : "");
            mBinding.lyricNext2.setText(n > 4 ? lyrics.get(4).text : "");
        } else {
            mBinding.lyricPrev2.setText(idx >= 3 ? lyrics.get(idx - 3).text : "");
            mBinding.lyricText.setText(idx >= 2 ? lyrics.get(idx - 2).text : "");
            mBinding.lyricPrev.setText(idx >= 1 ? lyrics.get(idx - 1).text : "");
            mBinding.lyricCurrent.setText(lyrics.get(idx).text);
            mBinding.lyricNext.setText(idx + 1 < n ? lyrics.get(idx + 1).text : "");
            mBinding.lyricNext2.setText(idx + 2 < n ? lyrics.get(idx + 2).text : "");
        }
        mBinding.lyricPrev2.setAlpha(0.42f);
        mBinding.lyricText.setAlpha(0.55f);
        mBinding.lyricPrev.setAlpha(0.72f);
        mBinding.lyricCurrent.setAlpha(1f);
        mBinding.lyricNext.setAlpha(0.72f);
        mBinding.lyricNext2.setAlpha(0.42f);
    }
    private void updateLyric() {
        // Make all six fixed lyric lines visible (layout defaults prev2/next2 to gone).
        mBinding.lyricPrev2.setVisibility(android.view.View.VISIBLE);
        mBinding.lyricNext2.setVisibility(android.view.View.VISIBLE);
        if (lyrics == null || lyrics.isEmpty()) {
            mBinding.lyricText.setText(R.string.music_lyric_none);
            mBinding.lyricCurrent.setText("");
            mBinding.lyricPrev.setText("");
            mBinding.lyricNext.setText("");
            mBinding.lyricPrev2.setText("");
            mBinding.lyricNext2.setText("");
            return;
        }
        long pos = (player == null ? 0 : player.getCurrentPosition()) + lyricOffsetMs;
        int idx = LyricUtil.findIndex(lyrics, pos);
        if (idx == currentLyric) return;
        currentLyric = idx;
        if (lyricAdapter != null && mBinding.lyricList.getVisibility() == android.view.View.VISIBLE) {
            lyricAdapter.notifyDataSetChanged();
            if (!lyricUserScroll && idx >= 0 && idx < lyrics.size()) {
                mBinding.lyricList.post(() -> centerLyricLine(idx));
            }
        }
        int n = lyrics.size();
        // 新 UI：lyricPrev = 上句（灰）、lyricText = 再上一句（更淡）、
        //        lyricCurrent = 当前句（白色加粗）、lyricNext = 下句
        if (idx < 0) {
            mBinding.lyricPrev2.setText("");
            mBinding.lyricText.setText(n > 0 ? lyrics.get(0).text : "");
            mBinding.lyricPrev.setText(n > 1 ? lyrics.get(1).text : "");
            mBinding.lyricCurrent.setText(n > 2 ? lyrics.get(2).text : "");
            mBinding.lyricNext.setText(n > 3 ? lyrics.get(3).text : "");
            mBinding.lyricNext2.setText(n > 4 ? lyrics.get(4).text : "");
        } else {
            mBinding.lyricPrev2.setText(idx >= 3 ? lyrics.get(idx - 3).text : "");
            mBinding.lyricText.setText(idx >= 2 ? lyrics.get(idx - 2).text : "");
            mBinding.lyricPrev.setText(idx >= 1 ? lyrics.get(idx - 1).text : "");
            mBinding.lyricNext.setText(idx + 1 < n ? lyrics.get(idx + 1).text : "");
            mBinding.lyricNext2.setText(idx + 2 < n ? lyrics.get(idx + 2).text : "");
            // 当前句：若有逐字数据用 Spannable，否则整行
            mBinding.lyricCurrent.setText(lyrics.get(idx).text);
        }
        // 上下句渐隐梯度：越远越淡
        mBinding.lyricPrev2.setAlpha(0.42f);
        mBinding.lyricText.setAlpha(0.55f);
        mBinding.lyricPrev.setAlpha(0.72f);
        mBinding.lyricCurrent.setAlpha(1f);
        mBinding.lyricNext.setAlpha(0.72f);
        mBinding.lyricNext2.setAlpha(0.42f);
        // 换行滚动动画：当前句轻微上移淡入
        animateLyricLineChange();
    }

    /** 收藏当前曲目（SharedPreferences 集合持久化）；❤ 变红 */
    private static final String FAV_KEY = "music_favorites";

    private boolean isFav() {
        String path = url.replaceFirst("file://", "").split("[?#]")[0];
        return getSharedPreferences("music", MODE_PRIVATE).getStringSet(FAV_KEY, new java.util.HashSet<>()).contains(path);
    }

    private void toggleFav() {
        String path = url.replaceFirst("file://", "").split("[?#]")[0];
        java.util.Set<String> set = new java.util.HashSet<>(getSharedPreferences("music", MODE_PRIVATE).getStringSet(FAV_KEY, new java.util.HashSet<>()));
        boolean added = set.add(path);
        if (!added) set.remove(path);
        getSharedPreferences("music", MODE_PRIVATE).edit().putStringSet(FAV_KEY, set).apply();
        updateFavTint();
        Notify.show(added ? R.string.music_fav_added : R.string.music_fav_removed);
    }

    /** 全屏歌词模式：隐藏唱片/控制等，只保留歌词（当前句大字号） */
    private boolean fullscreenLyric = false;

    /** Tap lyric: replace vinyl disc with scrollable full lyrics; keep top/progress/control/bottom bars. */
    private void toggleFullscreenLyric() {
        if (isSingleTrack()) {  // 单曲无歌词，忽略歌词入口
            mBinding.lyricPanel.setVisibility(android.view.View.GONE);
            if (mBinding.lyricList != null) mBinding.lyricList.setVisibility(android.view.View.GONE);
            return;
        }
        fullscreenLyric = !fullscreenLyric;
        if (fullscreenLyric && !lyricOn) toggleLyric();
        // Only hide the vinyl disc area; keep topBar, nextPreview, progress, controls and bottomBar.
        mBinding.vinylArea.setVisibility(fullscreenLyric ? android.view.View.GONE : android.view.View.VISIBLE);
        // Lyric container takes over the freed space.
        android.view.View lyricContainer = (android.view.View) mBinding.lyricPanel.getParent();
        android.widget.LinearLayout.LayoutParams lp =
                (android.widget.LinearLayout.LayoutParams) lyricContainer.getLayoutParams();
        lp.height = 0;
        lp.weight = fullscreenLyric ? 1.9f : 0.8f;
        lyricContainer.setLayoutParams(lp);
        if (fullscreenLyric) {
            // Show scrollable full lyric list, positioned at current line.
            if (lyrics == null || lyrics.isEmpty()) loadLyric();
            if (lyricAdapter != null) lyricAdapter.notifyDataSetChanged();
            mBinding.lyricPanel.setVisibility(android.view.View.GONE);
            mBinding.lyricList.setVisibility(android.view.View.VISIBLE);
            lyricUserScroll = false;
            int idx = Math.max(0, currentLyric);
            mBinding.lyricList.post(() -> {
                if (lyricLayout != null) centerLyricLine(idx);
            });
        } else {
            mBinding.lyricList.setVisibility(android.view.View.GONE);
            mBinding.lyricPanel.setVisibility(android.view.View.VISIBLE);
            updateLyric();
        }
        mBinding.lyricPanel.setOnClickListener(v -> toggleFullscreenLyric());
    }

    /** 竖排歌词：用换行模拟竖排效果（每行一个字，从右到左） */
    private boolean verticalLyric = false;
    private String lastLyricText = "";
    private void applyVerticalLyric() {
        if (!fullscreenLyric) return;
        if (verticalLyric) {
            String text = mBinding.lyricCurrent.getText().toString();
            lastLyricText = text;
            if (!TextUtils.isEmpty(text)) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < text.length(); i++) {
                    sb.append(text.charAt(i));
                    if (i < text.length() - 1) sb.append('\n');
                }
                mBinding.lyricCurrent.setText(sb.toString());
                mBinding.lyricCurrent.setTextSize(Math.min(22f, mBinding.lyricCurrent.getTextSize() / getResources().getDisplayMetrics().density));
            }
        } else {
            if (!TextUtils.isEmpty(lastLyricText)) mBinding.lyricCurrent.setText(lastLyricText);
        }
    }

    /** 随机播放开关：队列中随机跳下一首 */
    private void toggleShuffle() {
        shuffle = !shuffle;
        mBinding.shuffleIcon.setColorFilter(shuffle ? themeAccent : 0xFFFFFFFF);
    }

    /** 刷新收藏图标颜色（红=已收藏） */
    private void updateFavTint() {
        if (mBinding.favIcon != null) mBinding.favIcon.setColorFilter(isFav() ? 0xFFFF4E6A : 0xFFFFFFFF);
    }

    /** 随机/顺序取下一首索引 */
    private int nextIndex(int size, int cur) {
        if (!shuffle) return (cur + 1) % size;
        if (size < 2) return cur;
        int r;
        do { r = (int) (Math.random() * size); } while (r == cur);
        return r;
    }

    /** 播放队列面板：优先在线选集队列，回退同目录文件；当前曲目蓝色高亮，点选跳播 */
    private void showQueueDialog() {
        // 在线队列
        if (onlineQueue != null && !onlineQueue.isEmpty()) {
            java.util.List<String> names = new java.util.ArrayList<>();
            int cur = -1;
            String key = TextUtils.isEmpty(currentId) ? url : currentId;
            for (int i = 0; i < onlineQueue.size(); i++) {
                String[] item = onlineQueue.get(i);
                names.add(TextUtils.isEmpty(item[1]) ? ("第" + (i + 1) + "首") : item[1]);
                if (item[0].equals(key)) cur = i;
            }
            final int curIdx = cur;
            com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.createGrid(
                    getString(R.string.music_queue), names, curIdx,
                    idx -> {
                        String[] q = onlineQueue.get(idx);
                        switchMusic(q[0], q[1], q.length > 2 ? q[2] : "", q.length > 3 ? q[3] : "");
                    }
                    ).show(getSupportFragmentManager(), "queue");
            return;
        }
        // 回退本地
        java.util.List<java.io.File> queue = listQueue();
        if (queue == null || queue.isEmpty()) { Notify.show(R.string.music_queue); return; }
        java.util.List<String> names = new java.util.ArrayList<>();
        int cur = -1;
        String curPath = url.replaceFirst("file://", "").split("[?#]")[0];
        for (java.io.File f : queue) {
            String display = readAudioTitle(f);
            names.add(display);
            if (f.getAbsolutePath().equals(curPath)) cur = names.size() - 1;
        }
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.createGrid(
                getString(R.string.music_queue), names, cur,
                idx -> switchMusic(queue.get(idx).getAbsolutePath())).show(getSupportFragmentManager(), "queue");
    }

    /** 读取音频文件标题（ID3/元数据），读不到则回退去掉扩展名的文件名。 */
    private String readAudioTitle(java.io.File f) { return readAudioTitle(f.getAbsolutePath()); }
    private String readAudioTitle(String path) {
        String clean = path == null ? "" : path.replaceFirst("file://", "").split("[?#]")[0];
        android.media.MediaMetadataRetriever mmr = new android.media.MediaMetadataRetriever();
        try {
            mmr.setDataSource(clean);
            String t = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE);
            if (!TextUtils.isEmpty(t)) return t;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } finally {
            try { mmr.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        String n = new java.io.File(clean).getName();
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    /** 同目录音乐文件列表（按名排序）；非本地返回 null */
    private java.util.List<java.io.File> listQueue() {
        try {
            java.io.File cur = new java.io.File(url.replaceFirst("file://", "").split("[?#]")[0]);
            java.io.File folder = cur.getParentFile();
            if (folder == null || !folder.exists()) return null;
            java.io.File[] all = folder.listFiles();
            if (all == null) return null;
            java.util.List<java.io.File> queue = new java.util.ArrayList<>();
            for (java.io.File f : all) {
                if (f.isFile() && com.fongmi.android.tv.utils.MusicFormat.isMusic(f.getName())) queue.add(f);
            }
            java.util.Collections.sort(queue, java.util.Comparator.comparing(java.io.File::getName));
            return queue;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 倍速选择面板 */
    private void showSpeedDialog() {
        java.util.List<String> opts = new java.util.ArrayList<>();
        for (String label : SPEED_LABELS) opts.add(label);
        com.fongmi.android.tv.ui.dialog.MusicOptionsAlertDialog.create(
                getString(R.string.music_speed_title), opts, speedIndex,
                idx -> { speedIndex = idx; applySpeed(SPEEDS[idx]); }).show(getSupportFragmentManager(), "speed");
    }

    private String speedLabel(int idx) { return idx >= 0 && idx < SPEED_LABELS.length ? SPEED_LABELS[idx] : "正常"; }
    private void applySpeed(float speed) {
        if (player == null) return;
        player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speed));
        mBinding.speedText.setText(speedLabel(speedIndex));
        mBinding.speedText.setTextColor(speed == 1.0f ? 0xFFB8B8C2 : themeAccent);
    }

    /** 音效选择面板 */
    private void showEffectDialog() {
        java.util.List<String> opts = java.util.Arrays.asList(EFFECT_NAMES);
        com.fongmi.android.tv.ui.dialog.MusicOptionsAlertDialog.create(
                getString(R.string.music_effect), opts, effectIndex,
                idx -> applyEffect(idx)).show(getSupportFragmentManager(), "effect");
    }

    /** 定时停止选择面板 */
    private void showTimerDialog() {
        java.util.List<String> opts = java.util.Arrays.asList(
                getString(R.string.music_timer_off), "15 min", "30 min", "60 min");
        int cur = sleepMinutes == 0 ? 0 : sleepMinutes == 15 ? 1 : sleepMinutes == 30 ? 2 : 3;
        com.fongmi.android.tv.ui.dialog.MusicOptionsAlertDialog.create(
                getString(R.string.music_timer), opts, cur,
                idx -> applyTimer(new int[]{0, 15, 30, 60}[idx])).show(getSupportFragmentManager(), "timer");
    }

    private void applyTimer(int minutes) {
        sleepMinutes = minutes;
        if (sleepMinutes == 0) {
            sleepDeadline = 0;
            mBinding.timerText.setText(R.string.music_timer_off);
            mBinding.timerText.setTextColor(0xFFB8B8C2);
        } else {
            sleepDeadline = System.currentTimeMillis() + sleepMinutes * 60_000L;
            mBinding.timerText.setText(getString(R.string.music_timer) + " " + sleepMinutes + "min");
            mBinding.timerText.setTextColor(themeAccent);
        }
    }

    /** 倍速循环：1.0 → 1.25 → 1.5 → 2.0 → 0.75 → 1.0 */
    private void cycleSpeed() {
        if (player == null) return;
        speedIndex = (speedIndex + 1) % SPEEDS.length;
        float speed = SPEEDS[speedIndex];
        player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speed));
        mBinding.speedText.setText(speedLabel(speedIndex));
        mBinding.speedText.setTextColor(speed == 1.0f ? 0xFFB8B8C2 : themeAccent);
    }

    /** 音效循环：关闭 → 重低音 → 人声 → 关闭（用 ExoPlayer 系统均衡器，简单五段） */
    private android.media.audiofx.Equalizer equalizer;
    // 10 种音效：三段均衡器曲线（低/中/高），单位相对电平
    private static final String[] EFFECT_NAMES = {"关闭","重低音","流行","摇滚","爵士","古典","电子","人声","高音","轻柔"};
    // {低频档, 中频档, 高频档} 取值 -1(最低) ~ +1(最高)
    private static final int[][] EFFECT_CURVES = {
        {0,0,0},        // 关闭
        {1,0,-1},       // 重低音
        {1,1,0},        // 流行
        {1,-1,1},       // 摇滚
        {0,1,0},        // 爵士
        {1,0,1},        // 古典
        {1,-1,1},       // 电子
        {0,1,0},        // 人声
        {-1,0,1},       // 高音
        {-1,1,-1}       // 轻柔
    };
    private int effectIndex = 0;

    private void cycleEffect() {
        applyEffect((effectIndex + 1) % EFFECT_NAMES.length);
    }

    private void applyEffect(int idx) {
        effectIndex = idx;
        if (equalizer == null) {
            try {
                int session = player == null ? 0 : player.getAudioSessionId();
                equalizer = new android.media.audiofx.Equalizer(0, session);
                equalizer.setEnabled(true);
            } catch (Throwable t) {
                equalizer = null;
            }
        }
        if (equalizer == null) { Notify.show(R.string.music_effect); return; }
        int bands = equalizer.getNumberOfBands();
        short min = equalizer.getBandLevelRange()[0], max = equalizer.getBandLevelRange()[1];
        int[] curve = EFFECT_CURVES[idx % EFFECT_CURVES.length];
        for (short i = 0; i < bands; i++) {
            // 把频段分成低/中/高三段，套用曲线档位
            int zone = i * 3 / Math.max(1, bands); // 0低 1中 2高
            if (zone > 2) zone = 2;
            short level;
            if (idx == 0) level = 0; // 关闭：全部归零
            else {
                int k = curve[zone];
                level = k > 0 ? (short)(max * k / 2) : k < 0 ? (short)(min / 2) : 0;
            }
            try { equalizer.setBandLevel(i, level); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        mBinding.effectText.setText(EFFECT_NAMES[idx]);
        mBinding.effectText.setTextColor(idx == 0 ? 0xFFB8B8C2 : themeAccent);
    }

    /** 均衡器：5 段滑块实时调节（系统 Equalizer），对齐预览图均衡器入口 */
    private void showEqualizerDialog() {
        if (player == null) { Notify.show("请先播放歌曲"); return; }
        // 确保 equalizer 已绑定到当前 audio session
        if (equalizer == null) {
            try {
                equalizer = new android.media.audiofx.Equalizer(0, player.getAudioSessionId());
                equalizer.setEnabled(true);
            } catch (Throwable t) {
                Notify.show("设备不支持均衡器");
                return;
            }
        }
        final short min, max;
        final short[] bands;
        try {
            min = equalizer.getBandLevelRange()[0];
            max = equalizer.getBandLevelRange()[1];
            int n = equalizer.getNumberOfBands();
            bands = new short[n];
            for (short i = 0; i < n; i++) bands[i] = i;
        } catch (Throwable t) { Notify.show("设备不支持均衡器"); return; }

        int pad = (int) dpPx(18f);
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(pad, (int) dpPx(14f), pad, (int) dpPx(6f));
        // 不在这里画背景：MusicSettingDialog 本身已有弹窗卡片外观，
        // 再画一层圆角描边就变成"弹窗里套卡片"（图1）。文字色仍从弹窗风格取。
        int primaryTextColor = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.primaryText(this);
        int secondaryTextColor = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.secondaryText(this);
        int accentColor = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.accent(this);

        // 顶部说明：统一为「小标题 + 灰色说明」样式
        android.widget.TextView subtitle = new android.widget.TextView(this);
        subtitle.setText("向上拖动增强，向下减弱");
        subtitle.setTextColor(secondaryTextColor);
        subtitle.setTextSize(11.5f);
        box.addView(subtitle);

        android.widget.LinearLayout rows = new android.widget.LinearLayout(this);
        rows.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams rlp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = (int) dpPx(10f);
        box.addView(rows, rlp);

        for (short band : bands) {
            // 一行：频率标签(64dp) | 滑块(weight) | dB 数值(58dp 右对齐)
            android.widget.LinearLayout row = new android.widget.LinearLayout(this);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.widget.LinearLayout.LayoutParams rowLp = new android.widget.LinearLayout.LayoutParams(-1, -2);
            rowLp.topMargin = (int) dpPx(4f);
            row.setLayoutParams(rowLp);

            android.widget.TextView freq = new android.widget.TextView(this);
            String freqText;
            try {
                int hz = equalizer.getCenterFreq(band) / 1000;
                freqText = hz >= 1000 ? String.format(java.util.Locale.US, "%.1fk", hz / 1000f) : hz + "Hz";
            } catch (Throwable t) { freqText = "B" + (band + 1); }
            freq.setText(freqText);
            freq.setTextColor(primaryTextColor);
            freq.setTextSize(12f);
            row.addView(freq, new android.widget.LinearLayout.LayoutParams((int) dpPx(52f), -2));

            final int span = Math.max(1, max - min);
            android.widget.SeekBar sb = new android.widget.SeekBar(this);
            sb.setMax(span);
            int cur = 0;
            try { cur = equalizer.getBandLevel(band) - min; } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            sb.setProgress(Math.max(0, Math.min(span, cur)));
            sb.setPadding(0, 0, 0, 0);
            sb.setSplitTrack(false);
            android.widget.LinearLayout.LayoutParams sbLp =
                    new android.widget.LinearLayout.LayoutParams(0, (int) dpPx(30f), 1f);
            sbLp.leftMargin = (int) dpPx(6f);
            sbLp.rightMargin = (int) dpPx(6f);
            row.addView(sb, sbLp);

            final android.widget.TextView val = new android.widget.TextView(this);
            val.setTextColor(accentColor);
            val.setTextSize(11.5f);
            val.setGravity(android.view.Gravity.END);
            row.addView(val, new android.widget.LinearLayout.LayoutParams((int) dpPx(46f), -2));

            final short b = band;
            java.util.function.IntConsumer apply = level -> {
                try { equalizer.setBandLevel(b, (short) level); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                float db = level / 100f;
                val.setText(String.format(java.util.Locale.US, "%+.1f", db));
            };
            apply.accept(min + sb.getProgress());

            sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean fromUser) {
                    if (fromUser) apply.accept(min + p);
                }
                @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
                @Override public void onStopTrackingTouch(android.widget.SeekBar s) { }
            });
            rows.addView(row);
        }

        com.fongmi.android.tv.ui.dialog.MusicSettingDialog.create("均衡器", null, box)
                .negative("重置", (d, w) -> applyEffect(0))
                .positive("完成", null)
                .show(getSupportFragmentManager(), "equalizer");
    }

    /** 歌词设置菜单 */
    private void showLyricMenu() { showLyricSizeDialog(); }

    private void showLyricSizeDialog() {
        java.util.List<String> opts = java.util.Arrays.asList("小", "标准", "大", "特大");
        int cur = getSharedPreferences("music", MODE_PRIVATE).getInt("lyric_size", 1);
        com.fongmi.android.tv.ui.dialog.MusicOptionsAlertDialog.create("歌词字号", opts, cur,
                idx -> {
                    getSharedPreferences("music", MODE_PRIVATE).edit().putInt("lyric_size", idx).apply();
                    float[] sizes = {14f, 18f, 22f, 26f};
                    mBinding.lyricCurrent.setTextSize(sizes[idx]);
                }).show(getSupportFragmentManager(), "lyric_size");
    }

    /** 定时停止：关 → 15 → 30 → 60 → 关 */
    private void cycleSleepTimer() {
        sleepMinutes = sleepMinutes == 0 ? 15 : sleepMinutes == 15 ? 30 : sleepMinutes == 30 ? 60 : 0;
        if (sleepMinutes == 0) {
            sleepDeadline = 0;
            mBinding.timerText.setText(R.string.music_timer_off);
            mBinding.timerText.setTextColor(0xFFB8B8C2);
        } else {
            sleepDeadline = System.currentTimeMillis() + sleepMinutes * 60_000L;
            mBinding.timerText.setText(getString(R.string.music_timer) + " " + sleepMinutes + "min");
            mBinding.timerText.setTextColor(themeAccent);
        }
    }

    /** 定时到期停止播放（到期前30秒渐弱） */
    private void checkSleepTimer() {
        if (sleepDeadline <= 0) return;
        long remain = sleepDeadline - System.currentTimeMillis();
        // 到期前 30 秒启动淡出（只触发一次）
        if (remain <= 30000 && remain > 0 && !fadingOut && player != null && player.isPlaying()) {
            startFadeOut();
        }
        if (remain <= 0 && player != null && player.isPlaying() && !fadingOut) {
            player.pause();
            sleepDeadline = 0;
            sleepMinutes = 0;
            mBinding.timerText.setText(R.string.music_timer_off);
            Notify.show(R.string.music_timer_off);
        }
    }

    // ==================== 功能增强方法 ====================

    /** 歌词校准：±0.5s 微调，实时生效并持久化 */
    private void showLyricOffsetDialog() {
        java.util.List<String> opts = java.util.Arrays.asList(
                "歌词延后 2s", "歌词延后 1s", "歌词延后 0.5s", "不校准",
                "歌词提前 0.5s", "歌词提前 1s", "歌词提前 2s");
        long[] vals = {2000, 1000, 500, 0, -500, -1000, -2000};
        int cur = 3;
        for (int i = 0; i < vals.length; i++) if (vals[i] == lyricOffsetMs) { cur = i; break; }
        com.fongmi.android.tv.ui.dialog.MusicOptionsAlertDialog.create("歌词时间校准（当前 " + lyricOffsetMs + "ms）", opts, cur,
                idx -> {
                    lyricOffsetMs = vals[idx];
                    com.fongmi.android.tv.utils.MusicPrefs.saveLyricOffset(this, lyricSig(), lyricOffsetMs);
                    mBinding.lyricOffsetText.setText(lyricOffsetMs + "ms");
                    updateLyric();
                    Notify.show("已校准 " + lyricOffsetMs + "ms");
                }).show(getSupportFragmentManager(), "lyric_offset");
    }

    /** AB 循环：设 A → 设 B → 关闭 */
    private void toggleABLoop() {
        if (player == null) { Notify.show("请先播放歌曲"); return; }
        if (abStage == 2) {
            abStage = 0; abA = -1; abB = -1;
            com.fongmi.android.tv.utils.MusicPrefs.clearAB(this, url);
            mBinding.abLoopText.setText("关闭");
            mBinding.abLoopText.setTextColor(0xFF8A94A3);
            Notify.show("AB 循环已关闭");
        } else if (abStage == 0) {
            abA = player.getCurrentPosition(); abStage = 1;
            mBinding.abLoopText.setText("已设A");
            mBinding.abLoopText.setTextColor(themeAccent);
            Notify.show("已设 A 点 " + time(abA));
        } else {
            abB = player.getCurrentPosition();
            if (abB <= abA) { Notify.show("B 点需在 A 点之后"); return; }
            abStage = 2;
            com.fongmi.android.tv.utils.MusicPrefs.setAB(this, url, abA, abB);
            mBinding.abLoopText.setText("A-B " + time(abA));
            mBinding.abLoopText.setTextColor(themeAccent);
            Notify.show("AB 循环 " + time(abA) + " -> " + time(abB));
        }
    }

    /** 滑块标签 */
    private android.widget.TextView sliderLabel(String text) {
        android.widget.TextView tv = new android.widget.TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFFE6E9EF);
        tv.setTextSize(13);
        return tv;
    }

    /** seek 进度回调接口 */
    private interface IntConsumer { void accept(int v); }

    /** 简易 seek 监听（只取进度） */
    private android.widget.SeekBar.OnSeekBarChangeListener simpleSeek(IntConsumer onProgress) {
        return new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean fromUser) { if (fromUser) onProgress.accept(p); }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { }
        };
    }
    /** 音效增强：低音 / 环绕 / 混响 */
    private void showSoundBoostDialog() {
        if (player == null) { Notify.show("请先播放歌曲"); return; }
        int session = player.getAudioSessionId();
        try {
            if (bassBoost == null) { bassBoost = new android.media.audiofx.BassBoost(0, session); bassBoost.setEnabled(true); }
            if (virtualizer == null) { virtualizer = new android.media.audiofx.Virtualizer(0, session); virtualizer.setEnabled(true); }
            if (reverb == null) { reverb = new android.media.audiofx.PresetReverb(0, session); reverb.setEnabled(true); }
        } catch (Throwable t) { Notify.show("设备不支持音效增强"); return; }

        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        // 不画自定义背景：MusicSettingDialog 统一提供弹窗卡片外观，避免"弹窗里套卡片"
        // 低音
        box.addView(sliderLabel("低音增强"));
        android.widget.SeekBar bass = new android.widget.SeekBar(this);
        bass.setMax(1000);
        try { bass.setProgress(bassBoost.getRoundedStrength()); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        bass.setOnSeekBarChangeListener(simpleSeek(p -> { try { bassBoost.setStrength((short) p); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }));
        box.addView(bass, new android.widget.LinearLayout.LayoutParams(-1, -2));
        // 环绕
        box.addView(sliderLabel("环绕音效"));
        android.widget.SeekBar virt = new android.widget.SeekBar(this);
        virt.setMax(1000);
        try { virt.setProgress(virtualizer.getRoundedStrength()); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        virt.setOnSeekBarChangeListener(simpleSeek(p -> { try { virtualizer.setStrength((short) p); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }));
        box.addView(virt, new android.widget.LinearLayout.LayoutParams(-1, -2));
        // 混响预设
        box.addView(sliderLabel("混响（0无 1小房间 3大厅 5教堂）"));
        android.widget.SeekBar rev = new android.widget.SeekBar(this);
        rev.setMax(6);
        try { rev.setProgress(reverb.getPreset()); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        rev.setOnSeekBarChangeListener(simpleSeek(p -> {
            try {
                short[] presets = {android.media.audiofx.PresetReverb.PRESET_NONE,
                        android.media.audiofx.PresetReverb.PRESET_SMALLROOM,
                        android.media.audiofx.PresetReverb.PRESET_MEDIUMROOM,
                        android.media.audiofx.PresetReverb.PRESET_LARGEROOM,
                        android.media.audiofx.PresetReverb.PRESET_MEDIUMHALL,
                        android.media.audiofx.PresetReverb.PRESET_LARGEHALL,
                        android.media.audiofx.PresetReverb.PRESET_PLATE};
                reverb.setPreset(presets[Math.max(0, Math.min(6, p))]);
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }));
        box.addView(rev, new android.widget.LinearLayout.LayoutParams(-1, -2));

        com.fongmi.android.tv.ui.dialog.MusicSettingDialog.create("音效增强", null, box)
                .positive("应用", null)
                .negative("重置", (d, w) -> {
                    try { bassBoost.setStrength((short) 0); virtualizer.setStrength((short) 0); reverb.setPreset(android.media.audiofx.PresetReverb.PRESET_NONE); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                })
                .show(getSupportFragmentManager(), "soundBoost");
    }

    /** 我的收藏 / 播放历史：用现有弹窗做列表，点项直接播放 */
    private void showFavoriteHistoryDialog() {
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.List<String[]> items = new java.util.ArrayList<>();
        // url -> 显示名：优先取播放历史里记录的标题（网络直链/选集 URL 反推只会得到数字 id）
        java.util.Map<String, String> titleByUrl = new java.util.HashMap<>();
        try {
            for (String[] h : com.fongmi.android.tv.utils.MusicPrefs.getHistory(this))
                if (h != null && h.length >= 2 && !android.text.TextUtils.isEmpty(h[0]) && !android.text.TextUtils.isEmpty(h[1]))
                    titleByUrl.put(h[0], com.fongmi.android.tv.utils.MusicPrefs.historyLabel(h[1], h.length >= 3 ? h[2] : "", 24));
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        java.util.Set<String> favs = getSharedPreferences("music", MODE_PRIVATE).getStringSet(FAV_KEY, new java.util.HashSet<>());
        for (String f : favs) {
            String label = titleByUrl.get(f);
            if (android.text.TextUtils.isEmpty(label)) label = readAudioTitle(f);
            items.add(new String[]{f, label});
            names.add(label);
        }
        if (items.isEmpty()) { Notify.show("暂无收藏"); return; }
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create("我的收藏", names, -1,
                idx -> {
                    String u = items.get(idx)[0];
                    switchMusic(u, null, false);
                }).show(getSupportFragmentManager(), "fav_history");
    }

    /** 定时淡出：到期前 30 秒音量渐弱 */
    private void startFadeOut() {
        if (fadingOut || player == null) return;
        fadingOut = true;
        final float from = 1.0f;
        android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofFloat(from, 0f);
        anim.setDuration(30000L);
        anim.addUpdateListener(a -> {
            if (player != null) player.setVolume((float) a.getAnimatedValue());
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (player != null) { player.pause(); player.setVolume(1f); }
                fadingOut = false;
                sleepDeadline = 0; sleepMinutes = 0;
                mBinding.timerText.setText(R.string.music_timer_off);
                Notify.show(R.string.music_timer_off);
            }
        });
        anim.start();
    }

    /** 接入手势：唱片区左右滑切歌、双击暂停；歌词区上下滑调字号 */
    private void setupGestures() {
        final android.view.GestureDetector detector = new android.view.GestureDetector(this,
                new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onDoubleTap(android.view.MotionEvent e) { toggle(); return true; }
                    @Override public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                        if (Math.abs(vx) > Math.abs(vy) && Math.abs(vx) > 200) {
                            if (vx > 0) playSibling(-1); else playSibling(1);
                            return true;
                        }
                        return false;
                    }
                });
        mBinding.vinylArea.setOnTouchListener((v, e) -> { boolean r = detector.onTouchEvent(e); return r; });
        final android.view.GestureDetector lyricDetector = new android.view.GestureDetector(this,
                new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                        if (Math.abs(vy) > Math.abs(vx) && Math.abs(vy) > 200) {
                            int cur = getSharedPreferences("music", MODE_PRIVATE).getInt("lyric_size", 1);
                            int next = vy < 0 ? Math.min(3, cur + 1) : Math.max(0, cur - 1);
                            getSharedPreferences("music", MODE_PRIVATE).edit().putInt("lyric_size", next).apply();
                            float[] sizes = {14f, 18f, 22f, 26f};
                            mBinding.lyricCurrent.setTextSize(sizes[next]);
                            Notify.show("歌词字号：" + new String[]{"小","标准","大","特大"}[next]);
                            return true;
                        }
                        return false;
                    }
                });
        mBinding.lyricPanel.setOnTouchListener((v, e) -> lyricDetector.onTouchEvent(e));
    }

    /** 把当前在线选集队列序列化，供悬浮球→播放页往返时保留列表 */
    private String buildQueueJson() {
        if (onlineQueue == null || onlineQueue.isEmpty()) return "";
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String[] q : onlineQueue) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("url", q[0]);
                o.put("name", q.length > 1 ? q[1] : "");
                o.put("pic", q.length > 2 ? q[2] : "");
                o.put("lrc", q.length > 3 ? q[3] : "");
                arr.put(o);
            }
            return arr.toString();
        } catch (Throwable t) { return ""; }
    }

    /** 切换队列：优先在线选集，dir ±1；在线队列存在时直接切 */
    private boolean playSibling(int dir) {
        if (onlineQueue != null && onlineQueue.size() >= 2) {
            int idx = -1;
            String key = TextUtils.isEmpty(currentId) ? url : currentId;
            for (int i = 0; i < onlineQueue.size(); i++) if (onlineQueue.get(i)[0].equals(key)) { idx = i; break; }
            if (idx < 0) idx = 0;
            int next = dir > 0 ? nextIndex(onlineQueue.size(), idx) : (idx - 1 + onlineQueue.size()) % onlineQueue.size();
            // 在线选集 id 需要 playerContent 解析，同时带封面/歌词
            String[] q = onlineQueue.get(next);
            switchMusic(q[0], q[1], q.length > 2 ? q[2] : "", q.length > 3 ? q[3] : "");
            return true;
        }
        try {
            java.io.File cur = new java.io.File(url.replaceFirst("file://", "").split("[?#]")[0]);
            java.io.File folder = cur.getParentFile();
            if (folder == null || !folder.exists()) return false;
            java.io.File[] all = folder.listFiles();
            if (all == null) return false;
            java.util.List<java.io.File> queue = new java.util.ArrayList<>();
            for (java.io.File f : all) {
                if (f.isFile() && com.fongmi.android.tv.utils.MusicFormat.isMusic(f.getName())) queue.add(f);
            }
            if (queue.size() < 2) return false;
            java.util.Collections.sort(queue, java.util.Comparator.comparing(java.io.File::getName));
            int idx = queue.indexOf(cur);
            if (idx < 0) return false;
            int next = dir > 0 ? nextIndex(queue.size(), idx) : (idx - 1 + queue.size()) % queue.size();
            switchMusic(queue.get(next).getAbsolutePath(), null, false);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }


    /** 无封面时用系统壁纸填充背景（深色蒙版保证文字可读） */
    private void applyWallpaperBackground() {
        try {
            android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(this);
            android.graphics.drawable.Drawable d = wm.getDrawable();
            if (d != null) mBinding.bgArt.setImageDrawable(d);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 队列带入的封面：加载到唱片、背景、悬浮球 */
    private void applyQueueCover(String coverUrl) {
        try {
            com.bumptech.glide.Glide.with(this).asBitmap().load(coverUrl)
                    .into(new com.bumptech.glide.request.target.SimpleTarget<android.graphics.Bitmap>() {
                        @Override public void onResourceReady(@androidx.annotation.NonNull android.graphics.Bitmap res,
                                @Nullable com.bumptech.glide.request.transition.Transition<? super android.graphics.Bitmap> tr) {
                            crossfadeCover(res);
                            mBinding.bgArt.setImageBitmap(res);
                            mBinding.bgArt.setImageTintList(null);
                            applyThemeFromBitmap(res);
                            startBgKenBurns();
                            try { com.fongmi.android.tv.player.music.MusicBubbleManager.get().setCover(res); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                        }
                    });
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 封面：ID3 内嵌图（metadata.artworkData）→ 有则填满卡片，无则保持音符占位 */
    private void applyCover(@Nullable MediaMetadata metadata) {
        if (metadata == null || metadata.artworkData == null) return;
        try {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(metadata.artworkData, 0, metadata.artworkData.length);
            if (bmp != null) {
                crossfadeCover(bmp);
                mBinding.bgArt.setImageBitmap(bmp);
                mBinding.bgArt.setImageTintList(null);
                applyThemeFromBitmap(bmp);
                startBgKenBurns();
                // 同步给悬浮球：折叠态小球直接显示专辑封面
                try {
                    com.fongmi.android.tv.player.music.MusicBubbleManager.get().setCover(bmp);
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    // ==================== 美化：主题取色 / 动画 ====================

    /** Palette 从封面提取主色，联动频谱/进度条/播放键光晕/模式文字，实现一歌一色。 */
    private void applyThemeFromBitmap(android.graphics.Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return;
        try {
            androidx.palette.graphics.Palette.from(bmp).generate(p -> {
                int color = 0xFF4E9FFF;
                androidx.palette.graphics.Palette.Swatch swatch = p.getVibrantSwatch();
                if (swatch == null) swatch = p.getDominantSwatch();
                if (swatch != null) color = swatch.getRgb();
                // 保证足够亮，暗色主题下看得清
                int r = android.graphics.Color.red(color), g = android.graphics.Color.green(color), b = android.graphics.Color.blue(color);
                float[] hsv = new float[3];
                android.graphics.Color.colorToHSV(color, hsv);
                hsv[1] = Math.max(0.45f, hsv[1]);
                hsv[2] = Math.max(0.72f, hsv[2]);
                themeAccent = android.graphics.Color.HSVToColor(hsv);
                applyAccentToUi();
            });
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 把 themeAccent 应用到各控件 */
    private void applyAccentToUi() {
        if (mBinding.seek != null) {
            mBinding.seek.getProgressDrawable().setColorFilter(themeAccent, android.graphics.PorterDuff.Mode.SRC_IN);
            if (mBinding.seek.getThumb() != null) mBinding.seek.getThumb().setColorFilter(0xFFFFFFFF, android.graphics.PorterDuff.Mode.SRC_IN);
        }
        if (mBinding.playGlow != null) mBinding.playGlow.getBackground().setColorFilter(themeAccent, android.graphics.PorterDuff.Mode.SRC_IN);
        if (mBinding.nextPlayBtn != null) mBinding.nextPlayBtn.setColorFilter(themeAccent);
        if (mBinding.repeatIcon != null && repeatMode != REPEAT_OFF) mBinding.repeatIcon.setColorFilter(themeAccent);
        if (mBinding.repeatText != null && repeatMode != REPEAT_OFF) mBinding.repeatText.setTextColor(themeAccent);
        if (mBinding.shuffleIcon != null && shuffle) mBinding.shuffleIcon.setColorFilter(themeAccent);
        if (mBinding.visualizerRing != null) mBinding.visualizerRing.setAccentColor(themeAccent);
        // 悬浮球强调色跟随同一主题色
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.setAccentColor(themeAccent); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 背景 Ken Burns：缓慢放大+平移，20s 一个来回 */
    private void startBgKenBurns() {
        if (mBinding.bgArt == null) return;
        stopBgKenBurns();
        mBinding.bgArt.setScaleX(1f); mBinding.bgArt.setScaleY(1f);
        mBinding.bgArt.setTranslationX(0f); mBinding.bgArt.setTranslationY(0f);
        bgKenBurns = android.animation.ObjectAnimator.ofPropertyValuesHolder(mBinding.bgArt,
                android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.12f),
                android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 1.12f),
                android.animation.PropertyValuesHolder.ofFloat("translationX", 0f, -12f),
                android.animation.PropertyValuesHolder.ofFloat("translationY", 0f, -8f));
        bgKenBurns.setDuration(20000L);
        bgKenBurns.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        bgKenBurns.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        bgKenBurns.setInterpolator(new android.view.animation.DecelerateInterpolator());
        bgKenBurns.start();
    }

    private void stopBgKenBurns() {
        if (bgKenBurns != null) { bgKenBurns.cancel(); bgKenBurns = null; }
    }

    /** 播放键呼吸光晕 */
    private void startGlow() {
        if (mBinding.playGlow == null) return;
        stopGlow();
        mBinding.playGlow.setAlpha(0.5f);
        glowAnim = android.animation.ObjectAnimator.ofFloat(mBinding.playGlow, "alpha", 0.35f, 0.9f);
        glowAnim.setDuration(1400L);
        glowAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        glowAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        glowAnim.start();
    }

    private void stopGlow() {
        if (glowAnim != null) { glowAnim.cancel(); glowAnim = null; }
        if (mBinding.playGlow != null) mBinding.playGlow.setAlpha(0f);
    }

    /** 唱针：播放落下(0°)、暂停抬起(-26°) */
    private void animateTonearm(boolean down) {
        if (mBinding.tonearm == null) return;
        mBinding.tonearm.animate().rotation(down ? 0f : -26f).setDuration(450)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
    }

    /** 歌词换行滚动动画：整块面板轻微上移淡入 */
    private void animateLyricLineChange() {
        if (mBinding.lyricPanel == null) return;
        mBinding.lyricPanel.animate().cancel();
        mBinding.lyricPanel.setTranslationY(10f);
        mBinding.lyricPanel.setAlpha(0.75f);
        mBinding.lyricPanel.animate().translationY(0f).alpha(1f).setDuration(220)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    /** dp 转 px */
    private float dpPx(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    /** 进度气泡：跟随拖动位置显示时间 */
    private void updateSeekBubble(android.widget.SeekBar seekBar, int progress, long ms) {
        if (mBinding.seekBubble == null) return;
        mBinding.seekBubble.setText(time(ms));
        int max = Math.max(1, seekBar.getMax());
        int avail = seekBar.getWidth() - seekBar.getPaddingLeft() - seekBar.getPaddingRight();
        int x = seekBar.getPaddingLeft() + (int) (avail * progress / (float) max);
        mBinding.seekBubble.setX(Math.max(0, Math.min(seekBar.getWidth() - mBinding.seekBubble.getWidth(), x - mBinding.seekBubble.getWidth() / 2)));
    }

    /** 封面交叉淡入：切歌时淡入新封面 */
    private void crossfadeCover(android.graphics.Bitmap bmp) {
        if (mBinding.coverArt == null) return;
        mBinding.coverArt.setImageTintList(null);
        mBinding.coverArt.setAlpha(0.2f);
        mBinding.coverArt.setImageBitmap(bmp);
        mBinding.coverArt.animate().alpha(1f).setDuration(350).start();
    }

    private void pickMusic() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("audio/*")
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "application/octet-stream"})
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        picker.launch(intent);
    }

    /** 本地切歌（保留用文件名读标题的旧行为） */
    private void switchMusicLocal(String newUrl) {
        switchMusic(newUrl, null);
    }
    private void switchMusic(String newUrl) {
        switchMusic(newUrl, null);
    }
    /** 切歌：可指定展示名（在线队列传集名），避免用 URL 当标题 */
    private void switchMusic(String newUrl, String displayName) {
        switchMusic(newUrl, displayName, true);
    }
    /** 队列切歌：带封面和歌词（下一首/队列面板点击时用） */
    private void switchMusic(String newUrl, String displayName, String pic, String lrc) {
        queueCover = pic;
        queueLrc = lrc;
        switchMusic(newUrl, displayName, true);
    }
    /** isQueueId=true 表示 newUrl 是选集原始 id，需要 playerContent 解析；false 表示直链/本地 */
    private void switchMusic(String newUrl, String displayName, boolean isQueueId) {
        if (player == null) return;
        // 切歌隔离（关键）：先把【旧歌】进度存到旧歌自己的 key，再停掉进度任务。
        // 否则下面 url/currentId 改成新歌后 progressTask 还在跑，
        // 会把旧歌的播放位置写到新歌的 key 上 → 新歌一进来就 seek 到错误位置（进度条不变/开头不对）。
        try { saveProgress(player.getCurrentPosition()); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        handler.removeCallbacks(progressTask);
        // 本地切歌清理旧队列元数据（在线队列切歌由带 pic/lrc 的重载设置）
        if (!isQueueId) {
            queueCover = "";
            queueLrc = "";
            // 关键：本地/换源切歌必须清掉上一首的封面(srcCover)，否则从短剧返回后选本地音乐源，
            // 悬浮球封面仍残留短剧海报。清空后由媒体元数据/新加载的封面重新填充。
            srcCover = null;
        }
        if (isQueueId) currentId = newUrl; else currentId = "";
        url = newUrl;
        // 历史记录用集名：队列切歌带上来的 displayName 就是当前集名称（如「第1集」「HD」），
        // 短剧上下文 title 固定是剧名，历史若用 title 就会记成剧名（用户要求记集名）。
        currentEpisodeName = (isQueueId && !TextUtils.isEmpty(displayName)) ? displayName : null;
        // 剧集/有声书：顶部固定剧名，切集不把标题改成集名（灰色副标题/悬浮球才显示集名）
        if (!isDramaContext() && !TextUtils.isEmpty(displayName)) {
            title = displayName;
            setHeaderTitle(title);
        } else if (TextUtils.isEmpty(title)) {
            title = readAudioTitle(newUrl);
            setHeaderTitle(title);
        }
        lastSavePos = 0;
        // 进度条与时间先归零，避免旧歌进度残留到新歌界面
        try {
            mBinding.position.setText(time(0));
            mBinding.seek.setProgress(0);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        com.fongmi.android.tv.utils.MusicPrefs.addHistory(this, url, title, currentEpisodeName);
        lyrics = null;
        currentLyric = -1;
        // 换歌封面回占位（新封面从元数据回来再替换）
        mBinding.coverArt.setImageResource(R.drawable.ic_music_note);
        updateFavTint();
        mBinding.bgArt.setImageDrawable(null);
        // 先解析播放源（会更新 srcLrc），再加载歌词，顺序不能反
        applyMediaSource(newUrl, 0);
        // 切歌后把当前 player + 新歌信息重新挂给悬浮球：悬浮球与页面共用同一路播放，
        // 既不会残留旧歌造成双声音，悬浮球也会显示/点开后播放当前这首。
        try {
            com.fongmi.android.tv.player.music.MusicBubbleManager.get().reattach(
                    player, url, title, artist, srcLrc);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (lyricOn) {
            mBinding.lyricText.setText(R.string.music_lyric_none);
            mBinding.lyricCurrent.setText("");
            mBinding.lyricPrev.setText("");
            mBinding.lyricNext.setText("");
            // 歌词加载统一由 applyMediaSource → applyResolvedMedia 在播放源就绪后触发，避免重复加载
        }
        updateNextPreview();
        // 切歌完成，重新挂上进度任务（切歌期间已停止，防止旧进度污染新歌）
        handler.removeCallbacks(progressTask);
        handler.postDelayed(progressTask, 500);
    }

    private long lastSavePos = 0;
    private void updateProgress() {
        // 关键：无论是否可刷新都要重新调度，否则一旦走了 return 自循环就永久断掉（进度条 00:00 卡死）
        handler.removeCallbacks(progressTask);
        handler.postDelayed(progressTask, 500);
        if (player == null) return;
        long duration = player.getDuration();
        long position = player.getCurrentPosition();
        mBinding.position.setText(time(position));
        if (duration > 0) {
            int pct = (int) (100 * position / duration);
            mBinding.seek.setProgress(pct);
            // 卡拉OK式波形：随播放进度推进「已播放/未播放」分界
            if (mBinding.visualizerRing != null) mBinding.visualizerRing.setProgress(position / (float) duration);
        }
        syncPlayIconNow();   // 图标始终反映真实播放状态（修复复用播放器时图标不同步）
        // 详情页进度与悬浮球进度弧同步（两者共享同一 player）
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.get().refreshProgressNow(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        updateLyric();
        checkSleepTimer();
        checkABLoop(position);
        // 断点保存：每 5 秒写一次（用稳定 key，切歌不串）
        if (position - lastSavePos >= 5000) {
            lastSavePos = position;
            saveProgress(position);
        }
    }

    /** AB 循环：播放到 B 点跳回 A 点 */
    private void checkABLoop(long position) {
        if (abStage != 2 || abB <= 0) return;
        if (position >= abB || position < abA - 1000) {
            try { player.seekTo(abA); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
    }

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable progressTask = this::updateProgress;

    /** 初始化歌词滚动列表（RecyclerView），支持点击 seek、自动跟随高亮。 */
    private void setupLyricList() {
        if (mBinding.lyricList == null) return;
        lyricLayout = new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false);
        mBinding.lyricList.setLayoutManager(lyricLayout);
        lyricAdapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(android.view.ViewGroup parent, int viewType) {
                android.widget.TextView v = (android.widget.TextView) getLayoutInflater().inflate(R.layout.item_lyric_line, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }
            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                android.widget.TextView tv = (android.widget.TextView) holder.itemView;
                if (lyrics == null || position < 0 || position >= lyrics.size()) return;
                String text = lyrics.get(position).text;
                tv.setText(TextUtils.isEmpty(text) ? " " : text);
                boolean cur = (position == currentLyric);
                tv.setTextColor(cur ? 0xFFFFFFFF : 0xFF767684);
                tv.setTypeface(null, cur ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                if (cur) tv.setTextSize(22f); else tv.setTextSize(17f);
                tv.setOnClickListener(v -> {
                    int idx = holder.getBindingAdapterPosition();
                    if (idx < 0 || idx >= lyrics.size() || player == null) return;
                    long t = lyrics.get(idx).timeMs;
                    if (t >= 0) { player.seekTo(t); currentLyric = idx; lyricAdapter.notifyDataSetChanged(); lyricUserScroll = false; mBinding.lyricList.post(() -> centerLyricLine(idx)); }
                });
            }
            @Override
            public int getItemCount() {
                return lyrics == null ? 0 : lyrics.size();
            }
        };
        mBinding.lyricList.setAdapter(lyricAdapter);
        mBinding.lyricList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(RecyclerView rv, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING || newState == RecyclerView.SCROLL_STATE_SETTLING) {
                    lyricUserScroll = true;
                }
            }
        });
    }

    private static String time(long ms) {
        if (ms <= 0) return "00:00";
        return String.format(Locale.US, "%02d:%02d",
                TimeUnit.MILLISECONDS.toMinutes(ms),
                TimeUnit.MILLISECONDS.toSeconds(ms) % 60);
    }

    @Override
    protected void onStart() {
        super.onStart();
        // 封面实时跟随当前详情页：详情页数据可能比本页晚加载完，延迟再取一次实时封面刷新。
        try {
            mBinding.getRoot().postDelayed(() -> {
                if (isFinishing() || isDestroyed()) return;
                String live = com.fongmi.android.tv.ui.activity.VideoActivity.getCurrentDetailCover();
                if (!TextUtils.isEmpty(live) && !live.equals(srcCover)) {
                    srcCover = live;
                    applySourceCoverAndLoad();
                }
            }, 500);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 悬浮球点退出：整个音乐结束，页面一并关闭
        if (sFinishRequested) {
            sFinishRequested = false;
            finish();
            return;
        }
        // 悬浮球接管的播放器：回到页面时取回（正在播就继续，没有就正常起播）
        com.fongmi.android.tv.player.music.MusicBubbleManager bubble =
                com.fongmi.android.tv.player.music.MusicBubbleManager.get();
        // 进入音乐播放器页：悬浮球让位，以本页面为准（不释放播放器，声音连续）
        bubble.hideForPlayerPage();
        // 清除详情页注册的播放代理，悬浮球改回遥控本页面 ExoPlayer
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.setExternalControl(null); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.setDetailActive(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        try { com.fongmi.android.tv.player.music.MusicBubbleManager.registerSiblingCallback(this, siblingCallback); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 保险：若本页 player 已被释放/无效，置空后统一走取回逻辑，避免死 player 占位
        if (player != null && !player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)) player = null;
        if (player == null && bubble.hasAnyPlayer()) {
            // ★ 关键修复：本页 player 已被 onStop 交给悬浮球并置 null。此时无论是否
            //   「点悬浮球」进来（从详情页点进播放页也属于这种），都必须先把悬浮球持有的
            //   那一路取回续播。旧逻辑只在 isFromBubble 时取回，其他情况走 releaseHeld()
            //   把唯一在播的播放器销毁 → 无声/暂停（日志 onStart:2879 后 finish pos=-1）。
            String heldU = bubble.getHeldUrl();
            player = bubble.retrieve(heldU);
            if (player != null) {
                releaseActivePlayer(player);
                // 从悬浮球恢复：用悬浮球记录的队列/封面/歌词还原本页，再挂监听器。
                syncFromBubble();
                rebindPlayer();
            } else {
                // 取回失败：至少别让悬浮球继续占着一路无声播放器
                bubble.releaseHeld();
            }
        } else if (!isFromBubble && bubble.hasAnyPlayer()) {
            // 本页已有 player（新歌/换源进来的），悬浮球那一路是旧的：
            // 只清悬浮球数据，避免旧短剧封面/队列覆盖新音乐数据；播放器本体不 release。
            bubble.clearHeldData();
        }
        if (player != null) player.play();
        // 关键修复：onStop 里 removeListener 后 listenerAttached 仍为 true，
        // 从详情页返回时若 player 是复用的同一实例，setupPlayer/rebindPlayer 都不会重跑，
        // 监听器永久缺失 → onIsPlayingChanged 不再触发 → 实际在播但播放按钮停在 ▶。
        // 这里无条件重新挂载监听器（幂等：先 remove 再 add），并立即同步图标/动画。
        if (player != null) rebindPlayer();
        // play() 是异步的，延迟刷新图标确保显示暂停态（正在播放）
        handler.postDelayed(this::syncPlayIconNow, 200);
        // 去重：onStart 可能被多次调用（从悬浮球返回/配置变化），
        // 若不清理会累积多个 progressTask 循环 → 歌词/动画重复刷新（多歌声 bug）
        handler.removeCallbacks(progressTask);
        handler.post(progressTask);
    }

    @Override
    protected void onStop() {
        super.onStop();
        com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.onStop enter sReleaseOnStop=%s sJustReturnedToDetail=%s sFromDetailOrigin=%s sMusicStopped=%s player=%s",
                sReleaseOnStop, sJustReturnedToDetail, sFromDetailOrigin, sMusicStopped, player);
        // 悬浮球“关闭”已彻底停止音乐：不把播放器交给悬浮球，也不弹权限引导。
        if (sMusicStopped) {
            com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.onStop SKIP hold (sMusicStopped)");
            if (player != null) {
                try { player.removeListener(playerListener); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                if (mediaKeys != null) { mediaKeys.release(); mediaKeys = null; }
                if (sActivePlayer == player) sActivePlayer = null;
                player = null;
            }
            handler.removeCallbacks(progressTask);
            return;
        }
        handler.removeCallbacks(progressTask);
        // 退出播放页（含返回详情页）：有悬浮窗权限就把这一路 player 交给悬浮球继续播，
        // 声音不中断；详情页/分类页都通过悬浮球遥控这一路，保证单声源。没有权限则释放。
        if (player != null) {
            // Returning to video detail: stop this player so the detail playback layer can reuse it, but do NOT release it. The held player in the bubble must stay alive for seamless handoff.
            if (sReleaseOnStop) {
                com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.onStop sReleaseOnStop branch - stopping player for handoff (NOT releasing)");
                sReleaseOnStop = false;
                try { player.removeListener(playerListener); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                if (mediaKeys != null) { mediaKeys.release(); mediaKeys = null; }
                if (!com.fongmi.android.tv.service.PlaybackService.isShared(player)) {
                    try { player.stop(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                }
                try {
                    // 歌词只由 PlaybackActivity 解析播放地址时写入 LyricsCache，此处不再重复 put。
                    com.fongmi.android.tv.player.music.MusicBubbleManager.get().updateMeta(url, title, artist, srcLrc);
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                // Release any stale held player but keep the bubble UI: the detail page
                // re-attaches it (showBubbleForCurrent) and re-shows it as a remote control.
                // Do NOT call stopAll() here - it hides the bubble and races with the
                // detail page's delayed showBubbleForCurrent(), leaving it invisible.
                return;
            }
            com.fongmi.android.tv.player.music.MusicBubbleManager mgr = com.fongmi.android.tv.player.music.MusicBubbleManager.get();
            if (mgr.canDrawOverlays()) {
                try { player.removeListener(playerListener); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                if (mediaKeys != null) { mediaKeys.release(); mediaKeys = null; }
                saveProgress(player.getCurrentPosition());
                // 独立播放器方案：绝不 stop —— 这一路独立 ExoPlayer 就是唯一声源，
                // 下面 hold() 把它原样交给悬浮球继续播，声音不中断、audioSessionId 不变（音效保留）。
                // 详情页已不再 prepare/seek 空的共享播放器，因此不存在双声源，无需 stop。
                // 停掉本页动画，避免和悬浮球里的播放器重复渲染（多歌声/多动画根因）
                stopVinylSpin();
                stopGlow();
                stopBgKenBurns();
                if (mBinding != null && mBinding.visualizerRing != null) mBinding.visualizerRing.stop();
                com.fongmi.android.tv.utils.HandoffLog.log("MusicPlayer.onStop canDrawOverlays=true hold bubble player=%s shared=%s",
                        player, com.fongmi.android.tv.service.PlaybackService.isShared(player));
                // 把队列/封面/源信息一并交给悬浮球，否则从悬浮球点开后下一首/列表会丢
                // 悬浮球显示“剧名 + 选集”，始终从宿主详情页实时取，保证切集后剧名不变、蓝色选集行更新。
                String bubbleTitle = title;
                String bubbleEpisode = null;
                try {
                    String detailTitle = com.fongmi.android.tv.ui.activity.VideoActivity.getCurrentDetailTitle();
                    if (!android.text.TextUtils.isEmpty(detailTitle)) bubbleTitle = detailTitle;
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                // 选集从音乐页自己的队列算（详情页 adapter 在切集后未同步，取它会得到旧集号）
                try {
                    if (onlineQueue != null && onlineQueue.size() > 0) {
                        String key = TextUtils.isEmpty(currentId) ? url : currentId;
                        int idx = -1;
                        for (int i = 0; i < onlineQueue.size(); i++) {
                            if (onlineQueue.get(i)[0].equals(key)) { idx = i; break; }
                        }
                        if (idx < 0) idx = 0;
                        bubbleEpisode = "第 " + (idx + 1) + " 集 · 共 " + onlineQueue.size() + " 集";
                    }
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                if (android.text.TextUtils.isEmpty(bubbleEpisode)) {
                    bubbleEpisode = com.fongmi.android.tv.ui.activity.VideoActivity.getCurrentDetailEpisode();
                }
                // 灰色副标题：详情页遥控时取当前集名（随切集变化），纯音乐场景用 artist
                String bubbleArtist = artist;
                try {
                    String epName = com.fongmi.android.tv.ui.activity.VideoActivity.getCurrentDetailEpisodeName();
                    if (!android.text.TextUtils.isEmpty(epName)) bubbleArtist = epName;
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                mgr.hold(player, url, bubbleTitle, srcLrc, bubbleArtist,
                        TextUtils.isEmpty(srcCover) ? queueCover : srcCover,
                        buildQueueJson(), siteKey, playFlag,
                        TextUtils.isEmpty(currentId) ? url : currentId);
                if (!android.text.TextUtils.isEmpty(bubbleEpisode)) mgr.setEpisode(bubbleEpisode);
                player = null;   // 同一个 player 交给悬浮球，sActivePlayer 不变，保持单路
            } else {
                // 无悬浮窗权限：弹窗引导用户开启，开启后可后台播放
                try { player.removeListener(playerListener); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                if (!com.fongmi.android.tv.service.PlaybackService.isShared(player)) {
                    try { player.stop(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    try { player.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                }
                player = null;
                sActivePlayer = null;
                showOverlayPermissionDialog();
            }
        }
    }

    /** 无悬浮窗权限时引导用户去设置页开启，开启后即可后台播放/悬浮球。 */
    private void showOverlayPermissionDialog() {
        try {
            if (isFinishing() || isDestroyed()) return;
            com.fongmi.android.tv.ui.dialog.MusicSettingDialog.create("开启悬浮窗权限",
                            "退出后继续后台播放需要悬浮窗权限，是否现在去开启？", null)
                    .positive("去开启", (d, w) -> {
                        try {
                            Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:" + getPackageName()));
                            startActivity(intent);
                        } catch (Throwable e) {
                            try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); }
                            catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                        }
                    })
                    .negative("取消", null)
                    .show(getSupportFragmentManager(), "overlayPermission");
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    @Override
    protected void onDestroy() {
        // 先清实例引用：避免悬浮球关闭逻辑拿到已销毁的 Activity。
        if (sInstance != null && sInstance.get() == this) sInstance = null;
        super.onDestroy();
        com.fongmi.android.tv.player.music.MusicBubbleManager.unregisterSiblingCallback(siblingCallback);
        handler.removeCallbacks(progressTask);
        if (mediaKeys != null) { mediaKeys.release(); mediaKeys = null; }
        // 保存最终进度
        if (player != null) saveProgress(player.getCurrentPosition());
        if (player != null) {
            if (!com.fongmi.android.tv.service.PlaybackService.isShared(player)) { try { player.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
            player = null; if (sActivePlayer != null) sActivePlayer = null;
        }
        // 返回详情页时(detailActive=true)音乐仍在共享播放器上播，保留占用标志；
        // 只有彻底退出（悬浮球也没托管）才释放占用，让详情页状态机恢复。
        try {
            com.fongmi.android.tv.player.music.MusicBubbleManager mgr = com.fongmi.android.tv.player.music.MusicBubbleManager.get();
            boolean bubbleKeeps = mgr.hasAnyPlayer();
            boolean detailActive = com.fongmi.android.tv.player.music.MusicBubbleManager.isDetailActive();
            if (!bubbleKeeps && !detailActive) { com.fongmi.android.tv.service.PlaybackService.setMusicOccupied(false); sFromDetailOrigin = false; }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (bassBoost != null) { try { bassBoost.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
        if (virtualizer != null) { try { virtualizer.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
        if (reverb != null) { try { reverb.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } }
    }

    /** 取回播放器后重新挂监听与状态刷新（先移除再加，避免多实例重复监听→多歌声） */
    /** 从悬浮球同步最新歌曲信息（悬浮球自行切歌后，页面点开时要以悬浮球为准） */
    private void syncFromBubble() {
        try {
            com.fongmi.android.tv.player.music.MusicBubbleManager b =
                    com.fongmi.android.tv.player.music.MusicBubbleManager.get();
            String hu = b.getHeldUrl();
            if (!TextUtils.isEmpty(hu)) url = hu;
            if (!TextUtils.isEmpty(b.getHeldTitle())) title = b.getHeldTitle();
            if (!TextUtils.isEmpty(b.getHeldArtist())) artist = b.getHeldArtist();
            // 歌词不与悬浮球同步：只从 LyricsCache 精确取（与详情页同源），避免串歌。
            if (!TextUtils.isEmpty(b.getHeldSiteKey())) siteKey = b.getHeldSiteKey();
            if (!TextUtils.isEmpty(b.getHeldFlag())) playFlag = b.getHeldFlag();
            if (!TextUtils.isEmpty(b.getHeldCurrentId())) currentId = b.getHeldCurrentId();
            // 重建在线队列：仅当悬浮球确实持有队列时才覆盖。
            // 首次从详情页跳进来时悬浮球还没 hold 过队列（heldQueueJson 为空），
            // 此时必须保留 initView 从 intent queue_json 解析出的队列，否则队列被清空变成空列表。
            String qj = b.getHeldQueueJson();
            if (!TextUtils.isEmpty(qj)) {
                java.util.List<String[]> rebuilt = new java.util.ArrayList<>();
                org.json.JSONArray arr = new org.json.JSONArray(qj);
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.getJSONObject(i);
                    String u = o.optString("url", "");
                    String n = o.optString("name", "");
                    String pic = o.optString("pic", "");
                    String lrc = o.optString("lrc", "");
                    if (!TextUtils.isEmpty(u)) rebuilt.add(new String[]{u, n, pic, lrc});
                }
                if (!rebuilt.isEmpty()) {
                    onlineQueue.clear();
                    onlineQueue.addAll(rebuilt);
                }
            }
            // 封面
            String hc = b.getHeldCover();
            if (!TextUtils.isEmpty(hc)) {
                queueCover = hc;
                com.bumptech.glide.Glide.with(this).asBitmap().load(hc)
                        .into(new com.bumptech.glide.request.target.SimpleTarget<android.graphics.Bitmap>() {
                            @Override public void onResourceReady(android.graphics.Bitmap res,
                                    com.bumptech.glide.request.transition.Transition<? super android.graphics.Bitmap> tr) {
                                crossfadeCover(res);
                                mBinding.bgArt.setImageBitmap(res);
                                mBinding.bgArt.setImageTintList(null);
                                applyThemeFromBitmap(res);
                            }
                            @Override public void onLoadCleared(android.graphics.drawable.Drawable d) { }
                        });
            }
            // 刷新标题与歌词
            setHeaderTitle(title);
            if (lyricOn) { lyrics = null; setLyricText(srcLrc); }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void rebindPlayer() {
        if (player == null) return;
        try { player.removeListener(playerListener); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        player.addListener(playerListener);
        listenerAttached = true;
        listenerOnPlayer = player;
        try { if (mediaKeys == null) mediaKeys = new com.fongmi.android.tv.utils.MusicMediaKeys(this, player); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        mBinding.duration.setText(time(player.getDuration()));
        mBinding.position.setText(time(player.getCurrentPosition()));
        mBinding.play.setImageResource(player.isPlaying() ? R.drawable.ic_music_pause : R.drawable.ic_music_play);
        if (player.isPlaying()) { startVinylSpin(); startVisualizer(); startGlow(); animateTonearm(true); }
    }
}
