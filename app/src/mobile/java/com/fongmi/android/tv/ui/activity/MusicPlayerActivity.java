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
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.player.lyrics.LyricsRepository;
import com.fongmi.android.tv.player.lyrics.LyricsRequest;
import com.fongmi.android.tv.player.lyrics.LyricsResult;
import com.fongmi.android.tv.databinding.ActivityMusicPlayerBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.LyricUtil;
import com.fongmi.android.tv.utils.Notify;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import com.fongmi.android.tv.ui.custom.GlowSpan;

import java.io.File;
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
        overridePendingTransition(R.anim.music_slide_in, 0);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, R.anim.music_slide_out);
        // 退出时收起所有动画
        stopBgKenBurns();
        stopGlow();
        if (mBinding != null && mBinding.visualizerRing != null) mBinding.visualizerRing.stop();
    }

    private ActivityMusicPlayerBinding mBinding;
    private ExoPlayer player;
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
            if (TextUtils.isEmpty(srcCover)) applyCover(metadata);
            // 优先保留外部传入的标题（如播放列表里的“黄昏”），只有无标题时才用文件元数据兜底
            if (TextUtils.isEmpty(title) && !TextUtils.isEmpty(metadata.title)) {
                title = String.valueOf(metadata.title);
                setHeaderTitle(title);
            }
            String art = TextUtils.isEmpty(metadata.artist) ? "" : String.valueOf(metadata.artist);
            artist = art.isEmpty() ? artist : art;
            String album = TextUtils.isEmpty(metadata.albumTitle) ? "" : String.valueOf(metadata.albumTitle);
            // 副标题只显示歌手，不再拼“艺术家 - 专辑”，避免把标题挤成超长串
            if (!TextUtils.isEmpty(artist)) setHeaderSub(artist);
        }
    };
    /** 起始进度：从视频详情页「音频」按钮切过来时续播，0 表示从头。 */
    private long startPosition;
    private final LyricsRepository lyricsRepo = new LyricsRepository();
    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build();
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
    private String artist;
    /** 源 play() 返回的歌词（lrc/lyric）与封面（cover/pic），最高优先级 */
    private String srcLrc;
    private String srcCover;
    private boolean seeking;
    private boolean lyricOn = false;
    private int repeatMode = REPEAT_OFF;
    private List<LyricUtil.Line> lyrics;
    private int currentLyric = -1;
    /** 逐字歌词：带字级时间戳的行（来自 LyricsParser.parseTimed） */
    private List<com.fongmi.android.tv.player.lyrics.LyricsLine> wordLines;
    private int currentWordLine = -1;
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

    public static void start(android.app.Activity activity, String url) {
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
        Intent intent = new Intent(activity, MusicPlayerActivity.class);
        intent.putExtra("url", url);
        if (!TextUtils.isEmpty(title)) intent.putExtra("title", title);
        if (!TextUtils.isEmpty(lrc)) intent.putExtra("lrc", lrc);
        if (positionMs > 0) intent.putExtra("position", positionMs);
        if (!TextUtils.isEmpty(cover)) intent.putExtra("cover", cover);
        if (!TextUtils.isEmpty(queueJson)) intent.putExtra("queue_json", queueJson);
        if (!TextUtils.isEmpty(siteKey)) intent.putExtra("site_key", siteKey);
        if (!TextUtils.isEmpty(flag)) intent.putExtra("flag", flag);
        if (!TextUtils.isEmpty(currentId)) intent.putExtra("current_id", currentId);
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




    @Override
    protected void initView(@Nullable Bundle savedInstanceState) {
        url = getIntent().getStringExtra("url");
        if (TextUtils.isEmpty(url)) { finish(); return; }
        title = getIntent().getStringExtra("title");
        if (TextUtils.isEmpty(title)) {
            title = readAudioTitle(url);
        }
        setHeaderTitle(title);
        srcLrc = getIntent().getStringExtra("lrc");
        srcCover = getIntent().getStringExtra("cover");
        startPosition = getIntent().getLongExtra("position", 0);
        siteKey = Objects.toString(getIntent().getStringExtra("site_key"), "");
        playFlag = Objects.toString(getIntent().getStringExtra("flag"), "");
        currentId = Objects.toString(getIntent().getStringExtra("current_id"), "");
        // 解析在线选集队列
        try {
            String qj = getIntent().getStringExtra("queue_json");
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
        } catch (Throwable ignored) { }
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
                                } catch (Throwable ignored) { }
                            }
                        });
            } catch (Throwable ignored) { }
        } else {
            // 无封面：用系统壁纸作为背景（保持深色蒙版可读）
            applyWallpaperBackground();
        }
        mBinding.backBtn.setOnClickListener(v -> finish());
        mBinding.play.setOnClickListener(v -> toggle());
        mBinding.prev.setOnClickListener(v -> playSibling(-1));
        mBinding.next.setOnClickListener(v -> playSibling(1));
        // 点歌词：进入歌词模式（隐唱片 + 多行歌词）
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
            // 重新绑定频谱让采样率/刷新率立即生效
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
        // 歌词字号设置
        mBinding.lyricSettingBtn.setOnClickListener(v -> showLyricSizeDialog());
        // 功能增强入口
        mBinding.lyricOffsetBtn.setOnClickListener(v -> showLyricOffsetDialog());
        mBinding.abLoopBtn.setOnClickListener(v -> toggleABLoop());
        mBinding.soundBoostBtn.setOnClickListener(v -> showSoundBoostDialog());
        mBinding.favoriteListBtn.setOnClickListener(v -> showFavoriteHistoryDialog());
        // 桌面歌词开关（保留状态）
        mBinding.desktopLyricSwitch.setOnCheckedChangeListener((btn, checked) ->
                getSharedPreferences("music", MODE_PRIVATE).edit().putBoolean("desktop_lyric", checked).apply());
        mBinding.desktopLyricSwitch.setChecked(getSharedPreferences("music", MODE_PRIVATE).getBoolean("desktop_lyric", false));
        // 下一首预览卡片：点击播放下一首
        mBinding.nextPreviewCard.setOnClickListener(v -> playSibling(1));
        mBinding.nextPlayBtn.setOnClickListener(v -> playSibling(1));
        // 沉浸全屏按钮：复用全屏歌词
        mBinding.fullscreenBtn.setOnClickListener(v -> toggleFullscreenLyric());
        // 点击歌词面板本体：全屏歌词/还原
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
                }
            }
        });
        forceDarkSkin();
        setupGestures();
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
        mBinding.settingsPanel.setVisibility(android.view.View.VISIBLE);
        mBinding.settingsPanel.setAlpha(0f);
        mBinding.settingsPanel.animate().alpha(1f).setDuration(200).start();
        mBinding.settingsSheet.setTranslationY(mBinding.settingsSheet.getHeight());
        mBinding.settingsSheet.animate().translationY(0f).setDuration(260)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        updateNextPreview();
    }

    private void closeSettingsPanel() {
        mBinding.settingsSheet.animate().translationY(mBinding.settingsSheet.getHeight()).setDuration(200).start();
        mBinding.settingsPanel.animate().alpha(0f).setDuration(200).withEndAction(() ->
                mBinding.settingsPanel.setVisibility(android.view.View.GONE)).start();
    }

    /** 更新「下一首」预览卡片：在线队列/本地目录下首曲名 */
    private void updateNextPreview() {
        try {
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
        // 网络解析失败时重试一次，降低偶发失败概率
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                com.fongmi.android.tv.bean.Result r = com.fongmi.android.tv.api.SiteApi.playerContent(siteKey, playFlag, idOrUrl);
                String real = r == null ? "" : r.getRealUrl();
                if (!TextUtils.isEmpty(real)) return new Playable(real, r == null ? null : r.getHeader(), r == null ? null : r.getLrc());
            } catch (Throwable t) {
                if (attempt == 0) { try { Thread.sleep(300); } catch (Throwable ignored) {} }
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

    /** 真正设置播放源：优先用选集 id 解析，失败回退到传入 url。 */
    private void applyMediaSource(String idOrUrl, long positionMs) {
        Playable p = resolvePlayable(idOrUrl);
        if (p == null || TextUtils.isEmpty(p.url)) p = new Playable(url, null, null);
        currentHeaders = p.headers;
        // 歌词优先级：队列带入 > playerContent 解析 > intent 传入
        if (!TextUtils.isEmpty(queueLrc)) srcLrc = queueLrc;
        else if (!TextUtils.isEmpty(p.lrc)) srcLrc = p.lrc;
        // 封面：队列带入
        if (!TextUtils.isEmpty(queueCover)) applyQueueCover(queueCover);
        player.setMediaItem(buildMediaItem(p.url, p.headers));
        player.setPlayWhenReady(true);
        player.prepare();
        // 断点续播：无 intent 进度时读取本地保存的进度
        long resume = positionMs > 0 ? positionMs : com.fongmi.android.tv.utils.MusicPrefs.getPosition(this, url);
        if (resume > 0) player.seekTo(resume);
        // 歌词校准 + AB 循环点
        lyricOffsetMs = com.fongmi.android.tv.utils.MusicPrefs.getLyricOffset(this, lyricSig());
        long[] ab = com.fongmi.android.tv.utils.MusicPrefs.getAB(this, url);
        if (ab != null) { abA = ab[0]; abB = ab[1]; abStage = 2; }
        else { abA = -1; abB = -1; abStage = 0; }
    }

    private void setupPlayer() {
        // 优先接管悬浮球里已有的播放器实例：全局只有一路声音，进度天然同步
        com.fongmi.android.tv.player.music.MusicBubbleManager bubble =
                com.fongmi.android.tv.player.music.MusicBubbleManager.get();
        if (bubble.hasAnyPlayer()) {
            player = bubble.retrieveAny();
        }
        if (player == null) player = new ExoPlayer.Builder(this).build();
        player.setRepeatMode(REPEAT_OFF == repeatMode ? Player.REPEAT_MODE_OFF : Player.REPEAT_MODE_ONE);
        player.addListener(playerListener);
        // 媒体按键（蓝牙耳机/系统）
        try { mediaKeys = new com.fongmi.android.tv.utils.MusicMediaKeys(this, player); } catch (Throwable ignored) {}
        // 优先用选集原始 id 解析（带 header/Referer），没有则直接播放传入 url
        applyMediaSource(TextUtils.isEmpty(currentId) ? url : currentId, startPosition);
        startPosition = 0;
        // 播放历史
        com.fongmi.android.tv.utils.MusicPrefs.addHistory(this, url, title);
        // 进入播放页自动打开歌词面板并加载歌词
        lyricOn = true;
        mBinding.lyricPanel.setVisibility(android.view.View.VISIBLE);
        loadLyric();
        updateNextPreview();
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
        mBinding.repeatIcon.setColorFilter(repeatMode == REPEAT_OFF ? 0xFFB8B8C2 : themeAccent);
        mBinding.repeatText.setTextColor(repeatMode == REPEAT_OFF ? 0xFFB8B8C2 : themeAccent);
    }

    private void toggleLyric() {
        lyricOn = !lyricOn;
        mBinding.lyricPanel.setVisibility(lyricOn ? android.view.View.VISIBLE : android.view.View.GONE);
        if (lyricOn && lyrics == null) {
            mBinding.lyricText.setText(R.string.music_lyric_none);
            loadLyric();
        } else if (lyricOn && lyrics != null) {
            updateLyric();
        }
    }

    /** 加载歌词：①本地同名 .lrc 优先；②ID3 内嵌 USLT 歌词；③网络下载兜底。 */
    private void loadLyric() {
        // 源 play() 直接返回的歌词最优先（如网易云源）
        if (!TextUtils.isEmpty(srcLrc)) { setLyricText(srcLrc); if (!lyricOn) toggleLyric(); return; }
        // 缓存歌词（离线可用）
        String cached = com.fongmi.android.tv.utils.MusicPrefs.getCachedLyric(this, lyricSig());
        if (!TextUtils.isEmpty(cached)) { setLyricText(cached); return; }
        String local = findLocalLrc();
        if (local != null) {
            try {
                setLyricText(new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get(local)), java.nio.charset.StandardCharsets.UTF_8));
                return;
            } catch (Throwable ignored) {
            }
        }
        // 优先使用 webhtv 移植的多平台歌词引擎；失败时由回调自动回退旧 API
        loadLyricViaEngine();
    }

    /** 使用新移植的 LyricsRepository 搜索歌词（6 大平台），失败回退旧 API。 */
    private void loadLyricViaEngine() {
        long dur = player == null ? 0 : player.getDuration();
        LyricsRequest req = new LyricsRequest(
                url == null ? "" : url, url == null ? "" : url,
                title == null ? "" : title, artist == null ? "" : artist,
                "", dur);
        lyricsRepo.loadPreferWord(req, result -> {
            if (result != null && result.isValid() && !TextUtils.isEmpty(result.getLyrics())) {
                setLyricText(result.getLyrics());
            } else {
                loadLyricLegacy();
            }
        });
    }

    /** 旧版在线歌词 API 兜底。 */
    private void loadLyricLegacy() {
        com.fongmi.android.tv.utils.Task.execute(() -> {
            String query = (title == null ? "" : title) + " " + (artist == null ? "" : artist);
            String[] bases = {
                    "https://api.jianzhiku.com/api/lyric?title=",
                    "https://music.xutopia.com/api/lyric?title="
            };
            for (String base : bases) {
                try {
                    Request req = new Request.Builder().url(base + java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8))
                            .get().build();
                    Response resp = http.newCall(req).execute();
                    if (resp.isSuccessful()) {
                        ResponseBody body = resp.body();
                        String text = body == null ? null : body.string();
                        if (!TextUtils.isEmpty(text) && text.contains("[")) {
                            setLyricText(text);
                            return;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            com.fongmi.android.tv.App.post(() -> Notify.show(R.string.music_lyric_fail));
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
            } catch (Throwable ignored) { }
            sb.append("音质：").append(fmt).append("\n");
        }
        sb.append("文件：").append(android.net.Uri.decode(url));
        new androidx.appcompat.app.AlertDialog.Builder(this, com.fongmi.android.tv.ui.dialog.DialogThemeHelper.getMusicDarkTheme())
                .setTitle(R.string.music_info)
                .setMessage(sb.toString())
                .setPositiveButton(android.R.string.ok, null)
                .show();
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
        new androidx.appcompat.app.AlertDialog.Builder(this, com.fongmi.android.tv.ui.dialog.DialogThemeHelper.getMusicDarkTheme())
                .setTitle(R.string.music_volume)
                .setView(box)
                .setPositiveButton(android.R.string.ok, null)
                .show();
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
        try { mBinding.visualizerRing.start(player.getAudioSessionId()); } catch (Throwable ignored) {}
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
        // 逐字行：用 LyricsParser 解析 <ms,duration>字 字级时间戳
        try {
            wordLines = com.fongmi.android.tv.player.lyrics.LyricsParser.parseTimed(raw);
        } catch (Throwable t) { wordLines = null; }
        com.fongmi.android.tv.App.post(() -> {
            if (!lyricOn) return;
            currentLyric = -1;
            currentWordLine = -1;
            updateLyric();
        });
    }

    private void updateLyric() {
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
        if (idx == currentLyric) {
            // 行未变，但仍需刷新逐字高亮
            refreshWordHighlight(pos);
            return;
        }
        currentLyric = idx;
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
        mBinding.lyricPrev2.setAlpha(0.22f);
        mBinding.lyricText.setAlpha(0.35f);
        mBinding.lyricPrev.setAlpha(0.55f);
        mBinding.lyricCurrent.setAlpha(1f);
        mBinding.lyricNext.setAlpha(0.55f);
        mBinding.lyricNext2.setAlpha(0.22f);
        // 换行滚动动画：当前句轻微上移淡入
        animateLyricLineChange();
        currentWordLine = -1;
        refreshWordHighlight(pos);
    }

    /** 逐字高亮：当前行内已唱到的字白色加粗，未唱的字灰色。 */
    private void refreshWordHighlight(long pos) {
        if (wordLines == null || wordLines.isEmpty() || lyrics == null || lyrics.isEmpty()) return;
        int idx = com.fongmi.android.tv.player.lyrics.LyricsParser.findLine(wordLines, pos);
        if (idx < 0 || idx >= wordLines.size()) return;
        com.fongmi.android.tv.player.lyrics.LyricsLine line = wordLines.get(idx);
        if (!line.hasWords()) return;
        long lineStart = line.getTimeMs();
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(line.getText());
        int cursor = 0;
        for (com.fongmi.android.tv.player.lyrics.LyricsWord w : line.getWords()) {
            int ws = line.getText().indexOf(w.getText(), cursor);
            if (ws < 0) ws = line.getText().indexOf(w.getText());
            if (ws < 0) continue;
            cursor = ws + w.getText().length();
            int we = Math.min(cursor, sb.length());
            long wordAbs = lineStart + w.getStartOffsetMs();
            boolean sung = pos >= wordAbs;
            // 逐字发光：已唱字用主题强调色（更亮），未唱字灰色
            int sungColor = lighten(themeAccent, 0.35f);
            sb.setSpan(new android.text.style.ForegroundColorSpan(sung ? sungColor : 0xFF7A7A88), ws, we, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (sung) {
                sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), ws, we, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                try { sb.setSpan(new GlowSpan(themeAccent), ws, we, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); } catch (Throwable ignored) {}
            }
        }
        mBinding.lyricCurrent.setText(sb);
        if (verticalLyric && fullscreenLyric) applyVerticalLyric();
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

    private void toggleFullscreenLyric() {
        fullscreenLyric = !fullscreenLyric;
        if (fullscreenLyric && !lyricOn) toggleLyric();
        int hide = fullscreenLyric ? android.view.View.GONE : android.view.View.VISIBLE;
        mBinding.topBar.setVisibility(hide);
        mBinding.vinylArea.setVisibility(hide);          // 唱片 + 频谱整体隐藏
        mBinding.nextPreviewCard.setVisibility(hide);
        mBinding.progressArea.setVisibility(hide);
        mBinding.controlArea.setVisibility(hide);
        mBinding.bottomBar.setVisibility(hide);
        // 背景封面毛玻璃+淡化：全屏歌词时只留模糊暗色渐变，专注文字
        mBinding.bgArt.setAlpha(fullscreenLyric ? 0.18f : 0.28f);
        try {
            if (fullscreenLyric) com.xingchen.tv.theme.FrostedGlass.blurBackground(mBinding.bgArt);
            else com.xingchen.tv.theme.FrostedGlass.clearBlur(mBinding.bgArt);
        } catch (Throwable ignored) {}
        // 歌词区占满整个屏幕，只留当前句
        android.view.View lyricContainer = (android.view.View) mBinding.lyricPanel.getParent();
        android.widget.LinearLayout.LayoutParams lp =
                (android.widget.LinearLayout.LayoutParams) lyricContainer.getLayoutParams();
        lp.height = 0;
        lp.weight = fullscreenLyric ? 1f : 0.8f;
        lp.topMargin = fullscreenLyric ? 0 : 0;
        lyricContainer.setLayoutParams(lp);
        mBinding.lyricPanel.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        mBinding.lyricPanel.setGravity(android.view.Gravity.CENTER);
        // 全屏歌词：上句/当前/下句多行都显示（只隐藏唱片/控制，不隐藏歌词行）
        mBinding.lyricText.setVisibility(android.view.View.VISIBLE);
        mBinding.lyricPrev.setVisibility(android.view.View.VISIBLE);
        mBinding.lyricNext.setVisibility(android.view.View.VISIBLE);
        mBinding.lyricPrev2.setVisibility(android.view.View.VISIBLE);
        mBinding.lyricNext2.setVisibility(android.view.View.VISIBLE);
        float[] sizes = {14f, 18f, 22f, 26f};
        int ls = getSharedPreferences("music", MODE_PRIVATE).getInt("lyric_size", 1);
        float base = sizes[Math.max(0, Math.min(3, ls))];
        mBinding.lyricPrev2.setTextSize(fullscreenLyric ? base - 2f : 11f);
        mBinding.lyricNext2.setTextSize(fullscreenLyric ? base - 2f : 11f);
        mBinding.lyricCurrent.setTextSize(fullscreenLyric ? Math.max(24f, base + 6f) : base);
        mBinding.lyricCurrent.setMaxLines(fullscreenLyric ? 12 : 2);
        mBinding.lyricPrev.setTextSize(fullscreenLyric ? base + 2f : 14f);
        mBinding.lyricText.setTextSize(fullscreenLyric ? base : 12.5f);
        mBinding.lyricNext.setTextSize(fullscreenLyric ? base + 2f : 14f);
        // 全屏时行间距拉开，多行更清晰
        mBinding.lyricCurrent.setLineSpacing(fullscreenLyric ? dpPx(8f) : 0f, 1f);
        mBinding.lyricPrev.setLineSpacing(fullscreenLyric ? dpPx(6f) : 0f, 1f);
        mBinding.lyricNext.setLineSpacing(fullscreenLyric ? dpPx(6f) : 0f, 1f);
        // 还原时恢复歌词面板原布局
        if (!fullscreenLyric) {
            mBinding.lyricPanel.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            mBinding.lyricPanel.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        }
        // 全屏歌词下点击任意处退出
        mBinding.lyricPanel.setOnClickListener(v -> toggleFullscreenLyric());
        // 全屏歌词时长按切换竖排/横排
        mBinding.lyricPanel.setOnLongClickListener(v -> {
            if (!fullscreenLyric) return false;
            verticalLyric = !verticalLyric;
            mBinding.lyricCurrent.setVerticalScrollBarEnabled(false);
            applyVerticalLyric();
            com.fongmi.android.tv.utils.Notify.show(verticalLyric ? "竖排歌词" : "横排歌词");
            return true;
        });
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
        mBinding.shuffleIcon.setColorFilter(shuffle ? themeAccent : 0xFFB8B8C2);
    }

    /** 刷新收藏图标颜色（红=已收藏） */
    private void updateFavTint() {
        if (mBinding.favIcon != null) mBinding.favIcon.setColorFilter(isFav() ? 0xFFFF4E6A : 0xFFB8B8C2);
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
            com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create(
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
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create(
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
        } catch (Throwable ignored) {
        } finally {
            try { mmr.release(); } catch (Throwable ignored) { }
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
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create(
                getString(R.string.music_speed_title), opts, speedIndex,
                idx -> { speedIndex = idx; applySpeed(SPEEDS[idx]); }).show(getSupportFragmentManager(), "speed");
    }

    private String speedLabel(int idx) { return idx >= 0 && idx < SPEED_LABELS.length ? SPEED_LABELS[idx] : "正常"; }
    private void applySpeed(float speed) {
        if (player == null) return;
        player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speed));
        mBinding.speedText.setText(speedLabel(speedIndex));
        mBinding.speedText.setTextColor(speed == 1.0f ? 0xFFB8B8C2 : 0xFF4E9FFF);
    }

    /** 音效选择面板 */
    private void showEffectDialog() {
        java.util.List<String> opts = java.util.Arrays.asList(EFFECT_NAMES);
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create(
                getString(R.string.music_effect), opts, effectIndex,
                idx -> applyEffect(idx)).show(getSupportFragmentManager(), "effect");
    }

    /** 定时停止选择面板 */
    private void showTimerDialog() {
        java.util.List<String> opts = java.util.Arrays.asList(
                getString(R.string.music_timer_off), "15 min", "30 min", "60 min");
        int cur = sleepMinutes == 0 ? 0 : sleepMinutes == 15 ? 1 : sleepMinutes == 30 ? 2 : 3;
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create(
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
            mBinding.timerText.setTextColor(0xFF4E9FFF);
        }
    }

    /** 倍速循环：1.0 → 1.25 → 1.5 → 2.0 → 0.75 → 1.0 */
    private void cycleSpeed() {
        if (player == null) return;
        speedIndex = (speedIndex + 1) % SPEEDS.length;
        float speed = SPEEDS[speedIndex];
        player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speed));
        mBinding.speedText.setText(speedLabel(speedIndex));
        mBinding.speedText.setTextColor(speed == 1.0f ? 0xFFB8B8C2 : 0xFF4E9FFF);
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
            try { equalizer.setBandLevel(i, level); } catch (Throwable ignored) { }
        }
        mBinding.effectText.setText(EFFECT_NAMES[idx]);
        mBinding.effectText.setTextColor(idx == 0 ? 0xFFB8B8C2 : 0xFF4E9FFF);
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
        // 不再使用硬编码近黑底：跟随当前弹窗风格取面板底色 + 描边，避免"黑底方块"
        int panelColor = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.surfaceColor(this);
        int strokeColor = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.divider(this);
        int primaryTextColor = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.primaryText(this);
        int secondaryTextColor = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.secondaryText(this);
        int accentColor = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.accent(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dpPx(14f));
        bg.setColor(panelColor);
        bg.setStroke((int) dpPx(1f), strokeColor);
        box.setBackground(bg);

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
            try { cur = equalizer.getBandLevel(band) - min; } catch (Throwable ignored) {}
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
                try { equalizer.setBandLevel(b, (short) level); } catch (Throwable ignored) {}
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

        new androidx.appcompat.app.AlertDialog.Builder(this, com.fongmi.android.tv.ui.dialog.DialogThemeHelper.getTheme())
                .setTitle("均衡器")
                .setView(box)
                .setNegativeButton("重置", (d, w) -> applyEffect(0))
                .setPositiveButton("完成", null)
                .show();
    }

    /** 歌词字号设置 */
    private void showLyricSizeDialog() {
        java.util.List<String> opts = java.util.Arrays.asList("小", "标准", "大", "特大");
        int cur = getSharedPreferences("music", MODE_PRIVATE).getInt("lyric_size", 1);
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create("歌词字号", opts, cur,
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
            mBinding.timerText.setTextColor(0xFF4E9FFF);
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
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create("歌词时间校准（当前 " + lyricOffsetMs + "ms）", opts, cur,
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
            mBinding.abLoopText.setTextColor(0xFF4E9FFF);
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
        // 深色底，避免白底吞浅色文字
        android.graphics.drawable.GradientDrawable sbg = new android.graphics.drawable.GradientDrawable();
        sbg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        sbg.setCornerRadius(dpPx(12f));
        sbg.setColor(0xFF171B24);
        sbg.setStroke((int) dpPx(1f), 0xFF2A3244);
        box.setBackground(sbg);
        // 低音
        box.addView(sliderLabel("低音增强"));
        android.widget.SeekBar bass = new android.widget.SeekBar(this);
        bass.setMax(1000);
        try { bass.setProgress(bassBoost.getRoundedStrength()); } catch (Throwable ignored) {}
        bass.setOnSeekBarChangeListener(simpleSeek(p -> { try { bassBoost.setStrength((short) p); } catch (Throwable ignored) {} }));
        box.addView(bass, new android.widget.LinearLayout.LayoutParams(-1, -2));
        // 环绕
        box.addView(sliderLabel("环绕音效"));
        android.widget.SeekBar virt = new android.widget.SeekBar(this);
        virt.setMax(1000);
        try { virt.setProgress(virtualizer.getRoundedStrength()); } catch (Throwable ignored) {}
        virt.setOnSeekBarChangeListener(simpleSeek(p -> { try { virtualizer.setStrength((short) p); } catch (Throwable ignored) {} }));
        box.addView(virt, new android.widget.LinearLayout.LayoutParams(-1, -2));
        // 混响预设
        box.addView(sliderLabel("混响（0无 1小房间 3大厅 5教堂）"));
        android.widget.SeekBar rev = new android.widget.SeekBar(this);
        rev.setMax(6);
        try { rev.setProgress(reverb.getPreset()); } catch (Throwable ignored) {}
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
            } catch (Throwable ignored) {}
        }));
        box.addView(rev, new android.widget.LinearLayout.LayoutParams(-1, -2));

        new androidx.appcompat.app.AlertDialog.Builder(this, com.fongmi.android.tv.ui.dialog.DialogThemeHelper.getMusicDarkTheme())
                .setTitle("音效增强")
                .setView(box)
                .setPositiveButton("应用", null)
                .setNeutralButton("重置", (d, w) -> {
                    try { bassBoost.setStrength((short) 0); virtualizer.setStrength((short) 0); reverb.setPreset(android.media.audiofx.PresetReverb.PRESET_NONE); } catch (Throwable ignored) {}
                })
                .show();
    }

    /** 我的收藏 / 播放历史：用现有弹窗做列表，点项直接播放 */
    private void showFavoriteHistoryDialog() {
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.List<String[]> items = new java.util.ArrayList<>();
        // 收藏
        java.util.Set<String> favs = getSharedPreferences("music", MODE_PRIVATE).getStringSet(FAV_KEY, new java.util.HashSet<>());
        for (String f : favs) { items.add(new String[]{f, readAudioTitle(f)}); names.add("[收藏] " + readAudioTitle(f)); }
        // 历史
        for (String[] h : com.fongmi.android.tv.utils.MusicPrefs.getHistory(this)) {
            if (!favs.contains(h[0])) { items.add(h); names.add("[历史] " + (TextUtils.isEmpty(h[1]) ? readAudioTitle(h[0]) : h[1])); }
        }
        if (items.isEmpty()) { Notify.show("暂无收藏或历史"); return; }
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create("我的收藏 / 播放历史", names, -1,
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

    /** 同目录同名 .lrc（song.mp3 → song.lrc）；找不到返回 null */
    private String findLocalLrc() {
        try {
            java.io.File f = new java.io.File(url.replaceFirst("file://", "").replaceFirst("content://", "").split("[?#]")[0]);
            String parent = f.getParent(), name = f.getName();
            if (parent == null) return null;
            java.io.File lrc = new java.io.File(parent, name.substring(name.lastIndexOf(".")) + ".lrc");
            if (lrc.exists()) return lrc.getAbsolutePath();
            java.io.File lrc2 = new java.io.File(parent, name + ".lrc");
            return lrc2.exists() ? lrc2.getAbsolutePath() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 无封面时用系统壁纸填充背景（深色蒙版保证文字可读） */
    private void applyWallpaperBackground() {
        try {
            android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(this);
            android.graphics.drawable.Drawable d = wm.getDrawable();
            if (d != null) mBinding.bgArt.setImageDrawable(d);
        } catch (Throwable ignored) {}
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
                            try { com.fongmi.android.tv.player.music.MusicBubbleManager.get().setCover(res); } catch (Throwable ignored) {}
                        }
                    });
        } catch (Throwable ignored) {}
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
                } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) {
        }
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
        } catch (Throwable ignored) {}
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

    /** 提亮颜色（发光歌词字用） */
    private static int lighten(int color, float amount) {
        return android.graphics.Color.rgb(
                Math.min(255, (int) (android.graphics.Color.red(color) + 255 * amount)),
                Math.min(255, (int) (android.graphics.Color.green(color) + 255 * amount)),
                Math.min(255, (int) (android.graphics.Color.blue(color) + 255 * amount)));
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
        // 本地切歌清理旧队列元数据（在线队列切歌由带 pic/lrc 的重载设置）
        if (!isQueueId) { queueCover = ""; queueLrc = ""; }
        if (isQueueId) currentId = newUrl; else currentId = "";
        url = newUrl;
        title = TextUtils.isEmpty(displayName) ? readAudioTitle(newUrl) : displayName;
        setHeaderTitle(title);
        lastSavePos = 0;
        com.fongmi.android.tv.utils.MusicPrefs.addHistory(this, url, title);
        lyrics = null;
        wordLines = null;
        currentLyric = -1;
        currentWordLine = -1;
        // 换歌封面回占位（新封面从元数据回来再替换）
        mBinding.coverArt.setImageResource(R.drawable.ic_music_note);
        updateFavTint();
        mBinding.bgArt.setImageDrawable(null);
        // 先解析播放源（会更新 srcLrc），再加载歌词，顺序不能反
        applyMediaSource(newUrl, 0);
        if (lyricOn) {
            mBinding.lyricText.setText(R.string.music_lyric_none);
            mBinding.lyricCurrent.setText("");
            mBinding.lyricPrev.setText("");
            mBinding.lyricNext.setText("");
            loadLyric();
        }
        updateNextPreview();
    }

    private long lastSavePos = 0;
    private void updateProgress() {
        if (player == null || seeking) return;
        long duration = player.getDuration();
        long position = player.getCurrentPosition();
        mBinding.position.setText(time(position));
        if (duration > 0) mBinding.seek.setProgress((int) (100 * position / duration));
        updateLyric();
        checkSleepTimer();
        checkABLoop(position);
        // 断点保存：每 5 秒写一次
        if (position - lastSavePos >= 5000) {
            lastSavePos = position;
            com.fongmi.android.tv.utils.MusicPrefs.savePosition(this, url, position);
        }
        handler.postDelayed(progressTask, 500);
    }

    /** AB 循环：播放到 B 点跳回 A 点 */
    private void checkABLoop(long position) {
        if (abStage != 2 || abB <= 0) return;
        if (position >= abB || position < abA - 1000) {
            try { player.seekTo(abA); } catch (Throwable ignored) {}
        }
    }

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable progressTask = this::updateProgress;

    private static String time(long ms) {
        if (ms <= 0) return "00:00";
        return String.format(Locale.US, "%02d:%02d",
                TimeUnit.MILLISECONDS.toMinutes(ms),
                TimeUnit.MILLISECONDS.toSeconds(ms) % 60);
    }

    @Override
    protected void onStart() {
        super.onStart();
        // 悬浮球接管的播放器：回到页面时取回（正在播就继续，没有就正常起播）
        com.fongmi.android.tv.player.music.MusicBubbleManager bubble =
                com.fongmi.android.tv.player.music.MusicBubbleManager.get();
        if (player == null && bubble.hasPlayer(url)) {
            // 悬浮球里就是这首：取回来继续播
            player = bubble.retrieve(url);
            if (player != null) rebindPlayer();
        } else if (bubble.hasAnyPlayer()) {
            // 页面自己要播（可能是另一首歌）：释放悬浮球遗留播放器，避免两路声音同时响
            bubble.releaseHeld();
        }
        if (player != null) player.play();
        // 去重：onStart 可能被多次调用（从悬浮球返回/配置变化），
        // 若不清理会累积多个 progressTask 循环 → 歌词/动画重复刷新（多歌声 bug）
        handler.removeCallbacks(progressTask);
        handler.post(progressTask);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(progressTask);
        // 退出播放页：有悬浮窗权限才交给悬浮球后台播；没有权限就真正退出并释放
        if (player != null) {
            com.fongmi.android.tv.player.music.MusicBubbleManager mgr = com.fongmi.android.tv.player.music.MusicBubbleManager.get();
            if (mgr.canDrawOverlays()) {
                try { player.removeListener(playerListener); } catch (Throwable ignored) { }
                if (mediaKeys != null) { mediaKeys.release(); mediaKeys = null; }
                com.fongmi.android.tv.utils.MusicPrefs.savePosition(this, url, player.getCurrentPosition());
                // 停掉本页动画，避免和悬浮球里的播放器重复渲染（多歌声/多动画根因）
                stopVinylSpin();
                stopGlow();
                stopBgKenBurns();
                if (mBinding != null && mBinding.visualizerRing != null) mBinding.visualizerRing.stop();
                // 把队列/封面/源信息一并交给悬浮球，否则从悬浮球点开后下一首/列表会丢
                mgr.hold(player, url, title, srcLrc, artist,
                        TextUtils.isEmpty(srcCover) ? queueCover : srcCover,
                        buildQueueJson(), siteKey, playFlag,
                        TextUtils.isEmpty(currentId) ? url : currentId);
                player = null;
            } else {
                // 无悬浮窗权限：弹窗引导用户开启，开启后可后台播放
                try { player.removeListener(playerListener); } catch (Throwable ignored) { }
                try { player.stop(); } catch (Throwable ignored) { }
                try { player.release(); } catch (Throwable ignored) { }
                player = null;
                showOverlayPermissionDialog();
            }
        }
    }

    /** 无悬浮窗权限时引导用户去设置页开启，开启后即可后台播放/悬浮球。 */
    private void showOverlayPermissionDialog() {
        try {
            if (isFinishing() || isDestroyed()) return;
            new android.app.AlertDialog.Builder(this)
                    .setTitle("开启悬浮窗权限")
                    .setMessage("退出后继续后台播放需要悬浮窗权限，是否现在去开启？")
                    .setPositiveButton("去开启", (d, w) -> {
                        try {
                            Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:" + getPackageName()));
                            startActivity(intent);
                        } catch (Throwable e) {
                            try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); }
                            catch (Throwable ignored) { }
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } catch (Throwable ignored) { }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(progressTask);
        if (mediaKeys != null) { mediaKeys.release(); mediaKeys = null; }
        // 保存最终进度
        if (player != null) com.fongmi.android.tv.utils.MusicPrefs.savePosition(this, url, player.getCurrentPosition());
        if (player != null) { player.release(); player = null; }
        if (bassBoost != null) { try { bassBoost.release(); } catch (Throwable ignored) {} }
        if (virtualizer != null) { try { virtualizer.release(); } catch (Throwable ignored) {} }
        if (reverb != null) { try { reverb.release(); } catch (Throwable ignored) {} }
    }

    /** 取回播放器后重新挂监听与状态刷新（先移除再加，避免多实例重复监听→多歌声） */
    private void rebindPlayer() {
        if (player == null) return;
        try { player.removeListener(playerListener); } catch (Throwable ignored) {}
        player.addListener(playerListener);
        try { if (mediaKeys == null) mediaKeys = new com.fongmi.android.tv.utils.MusicMediaKeys(this, player); } catch (Throwable ignored) {}
        mBinding.duration.setText(time(player.getDuration()));
        mBinding.position.setText(time(player.getCurrentPosition()));
        mBinding.play.setImageResource(player.isPlaying() ? R.drawable.ic_music_pause : R.drawable.ic_music_play);
        if (player.isPlaying()) { startVinylSpin(); startVisualizer(); startGlow(); animateTonearm(true); }
    }
}