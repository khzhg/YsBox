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

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** 音乐播放器：识别音乐格式后路由进入，ExoPlayer 播放，支持歌词 / 循环 / 选曲。 */
public class MusicPlayerActivity extends BaseActivity {

    private static final int REPEAT_OFF = 0;
    private static final int REPEAT_ONE = 1;
    private static final int REPEAT_ALL = 2;

    private ActivityMusicPlayerBinding mBinding;
    private ExoPlayer player;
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
    // 倍速档位
    private static final float[] SPEEDS = {1.0f, 1.25f, 1.5f, 2.0f, 0.75f};
    private int speedIndex = 0;
    private boolean shuffle = false;
    // 定时停止（分）；0 = 关
    private int sleepMinutes = 0;
    private long sleepDeadline = 0;

    public static void start(android.app.Activity activity, String url) {
        start(activity, url, null);
    }

    public static void start(android.app.Activity activity, String url, String title) {
        start(activity, url, title, null);
    }

    public static void start(android.app.Activity activity, String url, String title, String lrc) {
        if (TextUtils.isEmpty(url)) return;
        Intent intent = new Intent(activity, MusicPlayerActivity.class);
        intent.putExtra("url", url);
        if (!TextUtils.isEmpty(title)) intent.putExtra("title", title);
        if (!TextUtils.isEmpty(lrc)) intent.putExtra("lrc", lrc);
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
            title = new File(url).getName();
            int dot = title.lastIndexOf('.');
            if (dot > 0) title = title.substring(0, dot);
        }
        mBinding.title.setText(title);
        srcLrc = getIntent().getStringExtra("lrc");
        srcCover = getIntent().getStringExtra("cover");
        // 源提供了封面：直接加载（Glide 体系）
        if (!TextUtils.isEmpty(srcCover)) {
            try {
                com.bumptech.glide.Glide.with(this).load(srcCover).centerCrop().into(mBinding.coverArt);
                com.bumptech.glide.Glide.with(this).load(srcCover).centerCrop().into(mBinding.bgArt);
            } catch (Throwable ignored) { }
        }
        mBinding.toolbar.setNavigationOnClickListener(v -> finish());
        mBinding.play.setOnClickListener(v -> toggle());
        mBinding.prev.setOnClickListener(v -> playSibling(-1));
        mBinding.next.setOnClickListener(v -> playSibling(1));
        mBinding.lyricBtn.setOnClickListener(v -> toggleLyric());
        mBinding.repeatBtn.setOnClickListener(v -> cycleRepeat());
        mBinding.pickBtn.setOnClickListener(v -> pickMusic());
        mBinding.favBtn.setOnClickListener(v -> toggleFav());
        mBinding.fullBtn.setOnClickListener(v -> toggleFullscreenLyric());
        mBinding.shuffleBtn.setOnClickListener(v -> toggleShuffle());
        mBinding.queueBtn.setOnClickListener(v -> showQueueDialog());
        mBinding.speedBtn.setOnClickListener(v -> showSpeedDialog());
        mBinding.effectBtn.setOnClickListener(v -> showEffectDialog());
        mBinding.timerBtn.setOnClickListener(v -> showTimerDialog());
        mBinding.seek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && player != null && player.getDuration() > 0) {
                    mBinding.position.setText(time(progress * player.getDuration() / 100));
                }
            }
            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) { seeking = true; }
            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
                seeking = false;
                if (player != null && player.getDuration() > 0) {
                    player.seekTo(seekBar.getProgress() * player.getDuration() / 100);
                }
            }
        });
        forceDarkSkin();
        setupPlayer();
    }

    /** 运行时强制深色皮肤：不受弹窗主题/动态取色影响，
     *  把卡片、按钮、文字全部钉死为深底白字 iOS 风。 */
    private void forceDarkSkin() {
        android.content.Context ctx = this;
        int density = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        // 分组卡：深灰蓝底 + 14dp 圆角
        android.graphics.drawable.GradientDrawable card = new android.graphics.drawable.GradientDrawable();
        card.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        card.setCornerRadius(14f * density);
        card.setColor(0xE61C1C22);
        // 圆形按钮底：同色
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(0xE61C1C22);
        // 操作行：ios_card 同款底 + 14dp 圆角（与设置页一致）
        for (int id : new int[]{R.id.cover, R.id.lyricPanel}) {
            android.view.View v = findViewById(id);
            if (v != null) v.setBackground(card);
        }
        for (int id : new int[]{R.id.prev, R.id.play, R.id.next}) {
            android.view.View v = findViewById(id);
            if (v != null) v.setBackground(circle);
        }
        // 歌词行文字
        int[] whites = {R.id.title, R.id.lyricText, R.id.position, R.id.duration};
        for (int id : whites) {
            android.view.View v = findViewById(id);
            if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setTextColor(0xFFFFFFFF);
        }
        int[] grays = {R.id.artist, R.id.lyricPrev, R.id.lyricNext};
        for (int id : grays) {
            android.view.View v = findViewById(id);
            if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setTextColor(0xFFB8B8C2);
        }
        mBinding.toolbar.setTitleTextColor(0xFFFFFFFF);
        if (mBinding.toolbar.getNavigationIcon() != null)
            mBinding.toolbar.getNavigationIcon().setTint(0xFFFFFFFF);
    }

    private void setupPlayer() {
        player = new ExoPlayer.Builder(this).build();
        player.setRepeatMode(REPEAT_OFF == repeatMode ? Player.REPEAT_MODE_OFF : Player.REPEAT_MODE_ONE);
        player.addListener(new Player.Listener() {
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
            }
            @Override
            public void onMediaMetadataChanged(@Nullable MediaMetadata metadata) {
                if (metadata == null) return;
                if (TextUtils.isEmpty(srcCover)) applyCover(metadata);
                if (!TextUtils.isEmpty(metadata.title)) mBinding.title.setText(metadata.title);
                String art = TextUtils.isEmpty(metadata.artist) ? "" : String.valueOf(metadata.artist);
                artist = art.isEmpty() ? artist : art;
                String album = TextUtils.isEmpty(metadata.albumTitle) ? "" : String.valueOf(metadata.albumTitle);
                if (!TextUtils.isEmpty(album)) mBinding.artist.setText(art.isEmpty() ? album : art + " - " + album);
                else if (!TextUtils.isEmpty(art)) mBinding.artist.setText(art);
            }
        });
        player.setMediaItem(MediaItem.fromUri(url));
        player.setPlayWhenReady(true);
        player.prepare();
        // 进入播放页自动打开歌词面板并加载歌词
        lyricOn = true;
        mBinding.lyricPanel.setVisibility(android.view.View.VISIBLE);
        loadLyric();
    }

    /** 播放结束：单曲循环由 ExoPlayer 处理，顺序/列表循环则跳下一首（当前为单曲，即重新播放）。 */
    private void nextAuto() {
        if (player == null) return;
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
        mBinding.repeatIcon.setColorFilter(repeatMode == REPEAT_OFF ? 0xFFB8B8C2 : 0xFF4E9FFF);
        mBinding.repeatText.setTextColor(repeatMode == REPEAT_OFF ? 0xFFB8B8C2 : 0xFF4E9FFF);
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

    private void setLyricText(String raw) {
        lyrics = LyricUtil.parse(raw);
        com.fongmi.android.tv.App.post(() -> {
            if (!lyricOn) return;
            updateLyric();
        });
    }

    private void updateLyric() {
        if (lyrics == null || lyrics.isEmpty()) {
            mBinding.lyricText.setText(R.string.music_lyric_none);
            mBinding.lyricPrev.setText("");
            mBinding.lyricNext.setText("");
            return;
        }
        int idx = LyricUtil.findIndex(lyrics, player == null ? 0 : player.getCurrentPosition());
        if (idx == currentLyric) return;
        currentLyric = idx;
        if (idx < 0) {
            mBinding.lyricPrev.setText("");
            mBinding.lyricText.setText(lyrics.get(0).text);
            mBinding.lyricNext.setText(lyrics.size() > 1 ? lyrics.get(1).text : "");
        } else {
            mBinding.lyricPrev.setText(lyrics.get(idx - 1).text);
            mBinding.lyricText.setText(lyrics.get(idx).text);
            mBinding.lyricNext.setText(idx + 1 < lyrics.size() ? lyrics.get(idx + 1).text : "");
        }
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
        mBinding.favBtn.setColorFilter(added ? 0xFFFF4E6A : 0xFFB8B8C2);
        Notify.show(added ? R.string.music_fav_added : R.string.music_fav_removed);
    }

    /** 全屏歌词模式：歌词面板铺满下半屏并加粗放大，再点还原 */
    private boolean fullscreenLyric = false;

    private void toggleFullscreenLyric() {
        fullscreenLyric = !fullscreenLyric;
        if (fullscreenLyric && !lyricOn) toggleLyric();
        if (!lyricOn) return;
        mBinding.lyricPanel.getLayoutParams().height = fullscreenLyric ? 0 : (int) (200 * getResources().getDisplayMetrics().density);
        mBinding.lyricPanel.getLayoutParams().height = fullscreenLyric ? android.view.ViewGroup.LayoutParams.MATCH_PARENT : (int) (200 * getResources().getDisplayMetrics().density);
        mBinding.lyricText.setTextSize(fullscreenLyric ? 24f : 17f);
        mBinding.lyricText.setMaxLines(fullscreenLyric ? 6 : 2);
        mBinding.fullBtn.setColorFilter(fullscreenLyric ? 0xFF4E9FFF : 0xFFB8B8C2);
    }

    /** 随机播放开关：队列中随机跳下一首 */
    private void toggleShuffle() {
        shuffle = !shuffle;
        mBinding.shuffleBtn.setColorFilter(shuffle ? 0xFF4E9FFF : 0xFFB8B8C2);
    }

    /** 随机/顺序取下一首索引 */
    private int nextIndex(int size, int cur) {
        if (!shuffle) return (cur + 1) % size;
        if (size < 2) return cur;
        int r;
        do { r = (int) (Math.random() * size); } while (r == cur);
        return r;
    }

    /** 播放队列面板：同目录全部曲目，当前曲目蓝色高亮，点选跳播 */
    private void showQueueDialog() {
        java.util.List<java.io.File> queue = listQueue();
        if (queue == null || queue.isEmpty()) { Notify.show(R.string.music_queue); return; }
        java.util.List<String> names = new java.util.ArrayList<>();
        int cur = -1;
        String curPath = url.replaceFirst("file://", "").split("[?#]")[0];
        for (java.io.File f : queue) {
            String n = f.getName();
            int dot = n.lastIndexOf('.');
            names.add(dot > 0 ? n.substring(0, dot) : n);
            if (f.getAbsolutePath().equals(curPath)) cur = names.size() - 1;
        }
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create(
                getString(R.string.music_queue), names, cur,
                idx -> switchMusic(queue.get(idx).getAbsolutePath())).show(getSupportFragmentManager(), "queue");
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
        for (float sp : SPEEDS) opts.add(String.valueOf(sp) + "x");
        com.fongmi.android.tv.ui.dialog.MusicOptionsDialog.create(
                getString(R.string.music_speed_title), opts, speedIndex,
                idx -> { speedIndex = idx; applySpeed(SPEEDS[idx]); }).show(getSupportFragmentManager(), "speed");
    }

    private void applySpeed(float speed) {
        if (player == null) return;
        player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speed));
        mBinding.speedText.setText(String.valueOf(speed) + "x");
        mBinding.speedText.setTextColor(speed == 1.0f ? 0xFFB8B8C2 : 0xFF4E9FFF);
    }

    /** 音效选择面板 */
    private void showEffectDialog() {
        java.util.List<String> opts = java.util.Arrays.asList(
                getString(R.string.music_effect_off), getString(R.string.music_effect_bass), getString(R.string.music_effect_vocal));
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
        mBinding.speedText.setText(String.valueOf(speed) + "x");
        mBinding.speedText.setTextColor(speed == 1.0f ? 0xFFB8B8C2 : 0xFF4E9FFF);
    }

    /** 音效循环：关闭 → 重低音 → 人声 → 关闭（用 ExoPlayer 系统均衡器，简单五段） */
    private android.media.audiofx.Equalizer equalizer;
    private int effectIndex = 0;

    private void cycleEffect() {
        applyEffect((effectIndex + 1) % 3);
    }

    private void applyEffect(int idx) {
        effectIndex = idx; // 0关 1重低音 2人声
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
        for (short i = 0; i < bands; i++) {
            short level = 0;
            if (effectIndex == 1) {
                // 重低音：低频拉满，高频略降
                if (i < bands / 3) level = max;
                else if (i >= 2 * bands / 3) level = (short) (min / 2);
            } else if (effectIndex == 2) {
                // 人声：中频提升，两端略降
                if (i >= bands / 3 && i < 2 * bands / 3) level = (short) (max / 2);
                else level = (short) (min / 3);
            }
            try { equalizer.setBandLevel(i, level); } catch (Throwable ignored) { }
        }
        int res = effectIndex == 0 ? R.string.music_effect_off
                : effectIndex == 1 ? R.string.music_effect_bass
                : R.string.music_effect_vocal;
        mBinding.effectText.setText(res);
        mBinding.effectText.setTextColor(effectIndex == 0 ? 0xFFB8B8C2 : 0xFF4E9FFF);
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

    /** 定时到期停止播放 */
    private void checkSleepTimer() {
        if (sleepDeadline <= 0) return;
        if (System.currentTimeMillis() >= sleepDeadline && player != null && player.isPlaying()) {
            player.pause();
            sleepDeadline = 0;
            sleepMinutes = 0;
            mBinding.timerText.setText(R.string.music_timer_off);
            Notify.show(R.string.music_timer_off);
        }
    }

    /** 同目录队列：dir ±1 切上/下一首音乐文件；无邻居返回 false */
    private boolean playSibling(int dir) {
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
            switchMusic(queue.get(next).getAbsolutePath());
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

    /** 封面：ID3 内嵌图（metadata.artworkData）→ 有则填满卡片，无则保持音符占位 */
    private void applyCover(@Nullable MediaMetadata metadata) {
        if (metadata == null || metadata.artworkData == null) return;
        try {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(metadata.artworkData, 0, metadata.artworkData.length);
            if (bmp != null) {
                mBinding.coverArt.setImageBitmap(bmp);
                mBinding.coverArt.setImageTintList(null);
                mBinding.bgArt.setImageBitmap(bmp);
                mBinding.bgArt.setImageTintList(null);
            }
        } catch (Throwable ignored) {
        }
    }

    private void pickMusic() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("audio/*")
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "application/octet-stream"})
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        picker.launch(intent);
    }

    private void switchMusic(String newUrl) {
        url = newUrl;
        title = new File(newUrl).getName();
        int dot = title.lastIndexOf('.');
        if (dot > 0) title = title.substring(0, dot);
        mBinding.title.setText(title);
        lyrics = null;
        currentLyric = -1;
        if (lyricOn) {
            mBinding.lyricText.setText(R.string.music_lyric_none);
            mBinding.lyricPrev.setText("");
            mBinding.lyricNext.setText("");
            loadLyric();
        }
        // 换歌封面回占位（新封面从元数据回来再替换）
        mBinding.coverArt.setImageResource(R.drawable.ic_music_note);
        // 收藏状态跟随
        mBinding.favBtn.setColorFilter(isFav() ? 0xFFFF4E6A : 0xFFB8B8C2);
        // 收藏状态跟随
        mBinding.favBtn.setColorFilter(isFav() ? 0xFFFF4E6A : 0xFFB8B8C2);
        mBinding.bgArt.setImageDrawable(null);
        player.setMediaItem(MediaItem.fromUri(newUrl));
        player.setPlayWhenReady(true);
        player.prepare();
    }

    private void updateProgress() {
        if (player == null || seeking) return;
        long duration = player.getDuration();
        long position = player.getCurrentPosition();
        mBinding.position.setText(time(position));
        if (duration > 0) mBinding.seek.setProgress((int) (100 * position / duration));
        updateLyric();
        checkSleepTimer();
        handler.postDelayed(progressTask, 500);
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
        if (player != null) player.play();
        handler.post(progressTask);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(progressTask);
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(progressTask);
        if (player != null) { player.release(); player = null; }
    }
}