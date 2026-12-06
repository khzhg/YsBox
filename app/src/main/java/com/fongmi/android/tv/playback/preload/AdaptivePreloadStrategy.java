package com.fongmi.android.tv.playback.preload;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.utils.NetworkUtil;
import com.github.catvod.utils.Prefers;

import java.util.List;

/**
 * 自适应预加载策略：按“已刷集数”递增，叠加网络与用户开关约束。
 *
 * <ul>
 *   <li>已刷 1 集 → 预下 2 集（试探）；</li>
 *   <li>已刷 2 集 → 预下 5 集（判定连刷）；</li>
 *   <li>已刷 ≥ 5 集 → 预下全部剩余集（确认连刷）；</li>
 *   <li>移动数据 → 只预下 1 集（省流量），除非用户手动开启全量预下。</li>
 * </ul>
 */
public class AdaptivePreloadStrategy implements PreloadStrategy {

    /** 已刷 1 集时预缓存集数（试探）。 */
    private static final int STAGE_1 = 2;
    /** 已刷 2 集时预缓存集数（连刷）。 */
    private static final int STAGE_2 = 5;
    /** 已刷达到该集数后预缓存全部剩余集。 */
    private static final int STAGE_ALL_AT = 5;
    /** 单次预加载硬上限，防极端长剧一口气发上千个解析请求把源站打挂/触发风控。 */
    private static final int MAX_EPISODES = 20;
    /** 移动数据（非免费网络）时只预下 1 集。 */
    private static final int METERED_STAGE = 1;

    /** 用户是否允许在移动数据下也大额预下（默认 false，省流量）。 */
    private static final String KEY_PRELOAD_ON_METERED = "preload_on_metered";

    @Override
    public int resolvePreloadCount(List<Episode> episodes, int current, History history, boolean reversed) {
        if (episodes == null || episodes.isEmpty()) return 0;
        int remaining = reversed ? (current + 1) : (episodes.size() - current - 1);
        if (remaining <= 0) return 0;
        // 流量控制：移动数据默认只预下 1 集，除非用户显式放行
        if (!isUnmeteredAllowed()) return Math.min(METERED_STAGE, remaining);
        int watched = reversed ? (episodes.size() - current) : (current + 1);
        int want;
        if (watched >= STAGE_ALL_AT) want = remaining;
        else if (watched >= 2) want = STAGE_2;
        else want = STAGE_1;
        return Math.min(want, Math.min(remaining, MAX_EPISODES));
    }

    private boolean isUnmeteredAllowed() {
        if (Prefers.getBoolean(KEY_PRELOAD_ON_METERED, false)) return true;
        return NetworkUtil.isUnmetered();
    }
}
