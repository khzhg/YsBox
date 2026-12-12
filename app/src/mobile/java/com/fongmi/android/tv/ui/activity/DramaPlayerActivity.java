package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.text.TextUtils;

/**
 * 独立短剧播放器。
 *
 * 设计：直接继承 VideoActivity，完整复用其短剧模式（short_drama=true）的全部能力，
 * 功能与旧版短剧播放器 100% 一致：
 *   线路切换 / 画质切换 / 投屏 / 倍速 / 追剧收藏 / 分享 / 锁屏 /
 *   简介展开 / 更多菜单 / 上下集预览 / 下一集预缓存 / 内嵌歌词 /
 *   手势（拖动进度、亮度、音量、双击、长按倍速）/ 进度记忆 / 返回详情页
 *
 * 进页即全屏：short_drama=true 会让 VideoActivity 置 mShortDramaMode，
 * 并在 onServiceConnected() 里自动 enterFullscreen()，不闪详情页。
 */
public class DramaPlayerActivity extends VideoActivity {

    public static void start(Activity activity, String key, String id, String name) {
        start(activity, key, id, name, null);
    }

    public static void start(Activity activity, String key, String id, String name, String pic) {
        start(activity, key, id, name, pic, false);
    }

    /** 带画质数据的启动（详情页「短剧」图标进入时传当前画质 Result JSON） */
    public static void start(Activity activity, String key, String id, String name, String pic, boolean adoptPlayback, String qualityJson) {
        startInternal(activity, key, id, name, pic, adoptPlayback, false, qualityJson);
    }

    /** 小程序从详情页进短剧：携带已解析好的选集，走 hk 直达起播链路。 */
    public static void start(Activity activity, String key, String id, String name, String pic, boolean adoptPlayback, String qualityJson,
                             String hkEpisodesJson, String hkLine, String hkRule, int hkEpisodeIdx) {
        Intent intent = new Intent(activity, DramaPlayerActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        intent.putExtra("short_drama", true);
        intent.putExtra("adopt_playback", adoptPlayback);
        if (qualityJson != null && !qualityJson.isEmpty()) intent.putExtra("sd_quality_json", qualityJson);
        // 小程序选集直达参数：始终走 playHkDirect 构建选集 state。
        // 接管时 playHkDirect 内部只选集不起播（由 adopt_playback 判定），复用共享播放器实现无缝。
        intent.putExtra("hk_direct_play", true);
        intent.putExtra("hk_episodes", hkEpisodesJson);
        intent.putExtra("hk_line", hkLine);
        intent.putExtra("hk_rule", hkRule);
        intent.putExtra("hk_episode_idx", hkEpisodeIdx);
        activity.startActivity(intent);
    }

    /** 从短剧 feed 进入：带画质数据 */
    public static void startFromFeed(Activity activity, String key, String id, String name, String pic, String qualityJson) {
        startInternal(activity, key, id, name, pic, true, true, qualityJson);
    }

    /** 从短剧 feed 进入：返回时直接回 feed，不走详情页接管。 */
    public static void startFromFeed(Activity activity, String key, String id, String name, String pic) {
        startFromFeed(activity, key, id, name, pic, null);
    }

    /** 从详情页「短剧」图标进入：adoptPlayback=true 表示接管详情页正在播的共享播放器，不重新起播(无缝)。 */
    public static void start(Activity activity, String key, String id, String name, String pic, boolean adoptPlayback) {
        start(activity, key, id, name, pic, adoptPlayback, null);
    }

    private static void startInternal(Activity activity, String key, String id, String name, String pic, boolean adoptPlayback, boolean fromFeed, String qualityJson) {
        if (activity == null || TextUtils.isEmpty(key) || TextUtils.isEmpty(id)) return;
        Intent intent = new Intent(activity, DramaPlayerActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        // 走 VideoActivity 的短剧模式：全屏 UI + 全套功能
        intent.putExtra("short_drama", true);
        // 接管详情页正在播的共享 ExoPlayer：新页 onStart 据此设 adoptPlaybackOnce，只 setPlayer 不 prepare/seek。
        intent.putExtra("adopt_playback", adoptPlayback);
        intent.putExtra("from_feed", fromFeed);
        if (qualityJson != null && !qualityJson.isEmpty()) intent.putExtra("sd_quality_json", qualityJson);
        if (adoptPlayback) {
            // 交接窗口：本页 onStop 不得 stop/clear/pause 共享播放器，由新页原样接管。
            try { com.fongmi.android.tv.service.PlaybackService.setHandingOffToDetail(true); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        activity.startActivity(intent);
    }

    /**
     * 返回：先回到详情页（而不是直接回列表）。
     * 与旧版短剧播放器行为一致，用户从列表点进短剧后能看到剧集详情再决定继续或退出。
     */
    /** 短剧播放器返回按钮：回详情页。 */
    @Override
    protected void performBack() {
        backToDetail();
    }

    /** 遥控器/系统返回键：回详情页。 */
    @Override
    protected void onBackInvoked() {
        backToDetail();
    }

    @Override
    protected void onDestroy() {
        // 返回交接窗口的收尾：本页 onStop(onPause) / onDestroy 中对共享播放器的
        // pause/shutdown/release 都发生在 super.onDestroy 之前或此处，必须等它们全部
        // 被 handoff 标志挡住后，才关闭窗口，让后台 feed 页已接管的播放器继续播。
        super.onDestroy();
        com.fongmi.android.tv.App.post(() -> {
            try { com.fongmi.android.tv.service.PlaybackService.setHandingOffToDetail(false); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }, 500);
    }

    private void backToDetail() {
        // 从短剧 feed 进入：直接 finish 回到后台 feed（VideoActivity 的 mFeedMode 仍完整保留），
        // 不走详情页接管逻辑（sJustReturnedFromDrama），否则 feed 会被改成详情页形态。
        if (getIntent().getBooleanExtra("from_feed", false)) {
            try { saveProgressNow(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            // 返回底部 feed：开交接窗口，防止本页 onStop 暂停共享播放器（否则 feed 回前台是暂停态）；
            // 打专用标记让 feed 页 onStart 只重新挂载播放器，不改 UI 形态。
            try {
                com.fongmi.android.tv.service.PlaybackService.setHandingOffToDetail(true);
                VideoActivity.sJustReturnedToFeed = true;
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            finish();
            return;
        }
        // “短剧详情页”开关关闭：直接清栈回分类页，不经过、不闪现详情页
        if (!com.fongmi.android.tv.setting.Setting.isDramaReturnDetail()) {
            VideoActivity.backToHomeCategory(this);
            return;
        }
        try {
            saveProgressNow();
            // 开启交接窗口：本页 finish 时 onStop/onDestroy 不得 pause/clear 共享播放器，
            // 由详情页原样接管，保证声音和进度不中断。
            com.fongmi.android.tv.service.PlaybackService.setHandingOffToDetail(true);
            // ★ DramaPlayerActivity 全项目唯一入口是详情页「短剧」图标(onRotate)，背后必有原详情页活着。
            //   返回只需 finish 让原详情页上前台接管，绝不能 startDramaDetail 新开详情页——
            //   否则音乐返回后 musicOccupied 残留导致 adopt_playback=false 时，每返回一次就多压一层
            //   详情页，出现“返回还是详情页、再返回还是详情页”的死循环。
            //   (adopt_playback 只代表是否接管播放器，不能代表背后有无详情页，绝不用它判断新开页。)
            VideoActivity.sJustReturnedFromDrama = true;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // ★ 直接 finish 本播放页，回到后台原详情页/列表。
        // 不能再调 super.onBackInvoked()：父类 VideoActivity.onBackInvoked() 在短剧模式
        // (mShortUi != null && dramaModeFromFunc) 时只 exitDramaModeToDetail() 不 finish，
        // 导致本播放页不关闭，出现“返回后还是详情页/再返回还是详情页”的死循环。
        finish();
    }
}
