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
        if (activity == null || TextUtils.isEmpty(key) || TextUtils.isEmpty(id)) return;
        Intent intent = new Intent(activity, DramaPlayerActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("pic", pic);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        // 走 VideoActivity 的短剧模式：全屏 UI + 全套功能
        intent.putExtra("short_drama", true);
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

    private void backToDetail() {
        try {
            String key = getIntent().getStringExtra("key");
            String id = getIntent().getStringExtra("id");
            String name = getIntent().getStringExtra("name");
            String pic = getIntent().getStringExtra("pic");
            // 先把当前集数+播放进度落库：新详情页 onStart 早于本页 onDestroy，
            // 若等 onDestroy 才保存，新页读到的是过期进度。
            saveProgressNow();
            // 开启交接窗口：本页 finish 时 onStop/onDestroy 不得 pause/clear 共享播放器，
            // 由新详情页原样接管，保证声音和进度不中断。
            com.fongmi.android.tv.service.PlaybackService.setHandingOffToDetail(true);
            if (!TextUtils.isEmpty(key) && !TextUtils.isEmpty(id)) {
                // 告知新详情页：本次是从短剧播放器返回，详情加载完成后按历史续播
                VideoActivity.sJustReturnedFromDrama = true;
                // startDramaDetail：打开详情页，但不再自动进入短剧全屏
                VideoActivity.startDramaDetail(DramaPlayerActivity.this, key, id, name, pic);
            }
        } catch (Throwable ignored) { }
        super.onBackInvoked();
    }
}
