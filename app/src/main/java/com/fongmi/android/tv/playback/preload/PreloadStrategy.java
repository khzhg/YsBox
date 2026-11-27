package com.fongmi.android.tv.playback.preload;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.History;

import java.util.List;

/**
 * 预加载策略：决定“下一集开始该预缓存几集”。
 *
 * <p>把集数决策从 {@code VodPlaybackController} 抽出，便于按场景替换策略：
 * 当前实现 {@link AdaptivePreloadStrategy} 按“已刷集数”递增；未来可加
 * WiFi-only、按单集时长、用户开关等策略，组合后返回不同配额。</p>
 */
public interface PreloadStrategy {

    /**
     * 计算本次应预加载的集数。
     *
     * @param episodes  当前线路全部剧集
     * @param current   当前集位置（0-based）
     * @param history   播放历史（可为 null）
     * @param reversed  是否倒序播放
     * @return 应预加载的集数；0 表示不预加载；上限由实现内部约束
     */
    int resolvePreloadCount(List<Episode> episodes, int current, History history, boolean reversed);
}
