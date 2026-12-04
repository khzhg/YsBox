package com.fongmi.android.tv.setting;

import android.graphics.Color;
import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.utils.Task;
import com.github.catvod.utils.Prefers;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class SiteHealthStore {

    private static final String KEY = "site_health";
    private static final long SAVE_DELAY = 2000;
    private static final long RETAIN_MS = TimeUnit.DAYS.toMillis(90);
    private static final int COLOR_GOOD = Color.parseColor("#0B8043");
    private static final int COLOR_WARN = Color.parseColor("#FFD54F");
    private static final int COLOR_BAD = Color.parseColor("#FF5252");
    private static final int COLOR_UNKNOWN = Color.parseColor("#80FFFFFF");
    private static final Type TYPE = new TypeToken<Map<String, Health>>() {}.getType();
    private static final Runnable SAVE = () -> Task.execute(SiteHealthStore::saveNow);

    private static final Map<String, Health> items = new LinkedHashMap<>();
    /** 正在自检的站点 key 集合（仅内存，用于 UI 显示"检测中"） */
    private static final java.util.Set<String> checking = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
    private static boolean loaded;
    private static boolean dirty;

    /** home 首屏检测：无数据直接判 BAD，后续步骤不再进行 */
    public static void recordHome(Site site, boolean success, long cost) {
        if (skip(site)) return;
        synchronized (SiteHealthStore.class) {
            Health health = get(site.getKey());
            health.updatedAt = System.currentTimeMillis();
            health.lastHomeOk = success;
            health.lastHomeTime = health.updatedAt;
            health.lastHomeCost = Math.max(0, cost);
            if (success) {
                health.homeSuccess++;
                health.lastHomeSuccessAt = health.updatedAt;
            } else {
                health.homeFail++;
                health.lastHomeFailAt = health.updatedAt;
            }
            markDirty();
        }
    }

    /** homeVod：home 有数据后的轮播/视频列表检测 */
    public static void recordHomeVod(Site site, boolean success, long cost) {
        if (skip(site)) return;
        synchronized (SiteHealthStore.class) {
            Health health = get(site.getKey());
            health.updatedAt = System.currentTimeMillis();
            health.lastHomeVodOk = success;
            health.lastHomeVodTime = health.updatedAt;
            health.lastHomeVodCost = Math.max(0, cost);
            if (success) {
                health.homeVodSuccess++;
                health.lastHomeVodSuccessAt = health.updatedAt;
            } else {
                health.homeVodFail++;
                health.lastHomeVodFailAt = health.updatedAt;
            }
            markDirty();
        }
    }

    /** 标记/查询站点是否正在自检 */
    public static void setChecking(String key, boolean value) {
        if (TextUtils.isEmpty(key)) return;
        if (value) checking.add(key);
        else checking.remove(key);
    }

    public static boolean isChecking(Site site) {
        return site != null && checking.contains(site.getKey());
    }

    /** 自检缓存是否有效（1 天内视为有效，无需重复自检） */
    private static final long CHECK_CACHE_MS = java.util.concurrent.TimeUnit.DAYS.toMillis(1);

    public static boolean isCheckFresh(Site site) {
        if (skip(site)) return false;
        synchronized (SiteHealthStore.class) {
            Health h = find(site.getKey());
            return h != null && h.lastCheckTime > 0 && System.currentTimeMillis() - h.lastCheckTime < CHECK_CACHE_MS;
        }
    }

    /** 自检每一步完成：更新最近一次自检时间与各步骤结果（仅自检调用，普通搜索不计入） */
    public static void markCheckStep(String key, String step, boolean success) {
        if (TextUtils.isEmpty(key)) return;
        synchronized (SiteHealthStore.class) {
            Health h = get(key);
            h.lastCheckTime = System.currentTimeMillis();
            h.updatedAt = h.lastCheckTime;
            switch (step) {
                case "home": h.lastHomeOk = success; break;
                case "homeVod": h.lastHomeVodOk = success; break;
                case "detail": h.lastDetailOk = success; break;
                case "search": h.lastSearchOk = success; break;
                case "play": h.lastPlayOk = success; break;
                default: break;
            }
            markDirty();
        }
    }

    /** 最近一次自检的完整状态文本，用于 UI 提示 */
    public static String getStatusText(Site site) {
        if (skip(site)) return "";
        synchronized (SiteHealthStore.class) {
            Health h = find(site.getKey());
            if (h == null || h.lastCheckTime <= 0) return "";
            StringBuilder sb = new StringBuilder();
            sb.append(h.lastHomeOk ? "首页✓" : "首页✗");
            if (h.lastHomeOk) {
                sb.append(" · ").append(h.lastHomeVodOk ? "轮播✓" : "轮播✗")
                  .append(" · ").append(h.lastDetailOk ? "详情✓" : "详情✗")
                  .append(" · ").append(h.lastSearchOk ? "搜索✓" : "搜索✗")
                  .append(" · ").append(h.lastPlayOk ? "播放✓" : "播放✗");
            }
            return sb.toString();
        }
    }

    public static void recordSearch(Site site, boolean success, int count, long cost, String error) {
        if (skip(site)) return;
        synchronized (SiteHealthStore.class) {
            Health health = get(site.getKey());
            health.updatedAt = System.currentTimeMillis();
            health.lastSearchCost = Math.max(0, cost);
            health.lastSearchCount = Math.max(0, count);
            if (success) {
                health.searchSuccess++;
                health.lastSearchSuccessAt = health.updatedAt;
            } else {
                health.searchFail++;
                health.lastSearchFailAt = health.updatedAt;
                health.lastSearchError = trim(error);
            }
            markDirty();
        }
    }

    public static void recordDetail(String key, boolean success, long cost, String error) {
        if (skip(key)) return;
        synchronized (SiteHealthStore.class) {
            Health health = get(key);
            health.updatedAt = System.currentTimeMillis();
            health.lastDetailCost = Math.max(0, cost);
            if (success) {
                health.detailSuccess++;
                health.lastDetailSuccessAt = health.updatedAt;
            } else {
                health.detailFail++;
                health.lastDetailFailAt = health.updatedAt;
                health.lastDetailError = trim(error);
            }
            markDirty();
        }
    }

    public static void recordPlay(String key, boolean success, String error) {
        if (skip(key)) return;
        synchronized (SiteHealthStore.class) {
            Health health = get(key);
            health.updatedAt = System.currentTimeMillis();
            if (success) {
                health.playSuccess++;
                health.lastPlaySuccessAt = health.updatedAt;
            } else {
                health.playFail++;
                health.lastPlayFailAt = health.updatedAt;
                health.lastPlayError = trim(error);
            }
            markDirty();
        }
    }

    public static void sortSites(List<Site> sites) {
        if (!Setting.isSiteHealthSort()) return;
        if (sites == null || sites.size() < 2) return;
        sites.sort((a, b) -> Double.compare(score(b.getKey()), score(a.getKey())));
    }

    public static void sortVods(List<Vod> vods) {
        if (!Setting.isSiteHealthSort()) return;
        if (vods == null || vods.size() < 2) return;
        vods.sort(SiteHealthStore::compareVods);
    }

    public static int compareVods(Vod a, Vod b) {
        if (!Setting.isSiteHealthSort()) return 0;
        return Double.compare(score(b.getSiteKey()), score(a.getSiteKey()));
    }

    public static void clear() {
        synchronized (SiteHealthStore.class) {
            ensureLoaded();
            items.clear();
            dirty = false;
        }
        App.removeCallbacks(SAVE);
        Prefers.remove(KEY);
    }

    public static int getColor(Site site) {
        Status status = getStatus(site);
        if (status == Status.GOOD) return COLOR_GOOD;
        if (status == Status.WARN) return COLOR_WARN;
        if (status == Status.BAD) return COLOR_BAD;
        return COLOR_UNKNOWN;
    }

    public static void flush() {
        App.removeCallbacks(SAVE);
        Task.execute(SiteHealthStore::saveNow);
    }

    private static Status getStatus(Site site) {
        if (skip(site)) return Status.UNKNOWN;
        synchronized (SiteHealthStore.class) {
            Health h = find(site.getKey());
            if (h == null) return Status.UNKNOWN;
            // 优先使用自检结果：分级判定，home 是必要条件
            if (h.lastCheckTime > 0) {
                if (!h.lastHomeOk) return Status.BAD;          // home 无数据，整站判坏
                if (h.lastPlayOk) return Status.GOOD;           // 全链路通过
                int passed = 0;
                if (h.lastHomeVodOk) passed++;
                if (h.lastDetailOk) passed++;
                if (h.lastSearchOk) passed++;
                if (passed >= 2) return Status.GOOD;
                return Status.WARN;                             // home 正常但后续多项失败
            }
            // 兼容没有自检数据的旧记录：沿用历史搜索统计
            if (h.total() == 0) return Status.UNKNOWN;
            double score = h.score();
            if (score >= 20) return Status.GOOD;
            if (score <= -20) return Status.BAD;
            return Status.WARN;
        }
    }

    private static double score(String key) {
        if (skip(key)) return 0;
        synchronized (SiteHealthStore.class) {
            Health health = find(key);
            return health == null ? 0 : health.score();
        }
    }

    private static Health get(String siteKey) {
        ensureLoaded();
        String key = key(siteKey);
        Health health = items.get(key);
        if (health == null) items.put(key, health = new Health());
        return health;
    }

    private static Health find(String siteKey) {
        ensureLoaded();
        return items.get(key(siteKey));
    }

    private static String key(String siteKey) {
        return VodConfig.getCid() + ":" + siteKey;
    }

    private static boolean skip(Site site) {
        return site == null || skip(site.getKey());
    }

    private static boolean skip(String key) {
        return TextUtils.isEmpty(key) || SiteApi.PUSH.equals(key);
    }

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        try {
            Map<String, Health> restored = App.gson().fromJson(Prefers.getString(KEY), TYPE);
            if (restored != null) items.putAll(restored);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private static void markDirty() {
        dirty = true;
        App.post(SAVE, SAVE_DELAY);
    }

    private static void saveNow() {
        Map<String, Health> copy;
        synchronized (SiteHealthStore.class) {
            ensureLoaded();
            if (!dirty) return;
            prune();
            copy = new LinkedHashMap<>(items);
            dirty = false;
        }
        Prefers.put(KEY, App.gson().toJson(copy));
    }

    private static void prune() {
        long expire = System.currentTimeMillis() - RETAIN_MS;
        items.entrySet().removeIf(entry -> entry.getValue().updatedAt > 0 && entry.getValue().updatedAt < expire);
    }

    private static String trim(String text) {
        if (TextUtils.isEmpty(text)) return "";
        return text.length() <= 120 ? text : text.substring(0, 120);
    }

    private enum Status {GOOD, WARN, BAD, UNKNOWN}

    public static class Health {

        private int searchSuccess;
        private int searchFail;
        private int detailSuccess;
        private int detailFail;
        private int playSuccess;
        private int playFail;
        private int lastSearchCount;
        private long lastSearchCost;
        private long lastDetailCost;
        private long lastSearchSuccessAt;
        private long lastSearchFailAt;
        private long lastDetailSuccessAt;
        private long lastDetailFailAt;
        private long lastPlaySuccessAt;
        private long lastPlayFailAt;
        private long updatedAt;

        // ---- 自检分级结果（最近一次） ----
        private long lastCheckTime;
        private boolean lastHomeOk;
        private boolean lastHomeVodOk;
        private boolean lastDetailOk;
        private boolean lastSearchOk;
        private boolean lastPlayOk;
        private long lastHomeCost;
        private long lastHomeVodCost;
        private long lastHomeTime;
        private long lastHomeVodTime;
        private int homeSuccess;
        private int homeFail;
        private int homeVodSuccess;
        private int homeVodFail;
        private long lastHomeSuccessAt;
        private long lastHomeFailAt;
        private long lastHomeVodSuccessAt;
        private long lastHomeVodFailAt;

        private String lastSearchError;
        private String lastDetailError;
        private String lastPlayError;

        private int total() {
            return searchSuccess + searchFail + detailSuccess + detailFail + playSuccess + playFail;
        }

        private double score() {
            int success = searchSuccess + detailSuccess * 2 + playSuccess * 5;
            int fail = searchFail + detailFail * 2 + playFail * 5;
            if (success + fail == 0) return 0;
            double score = 60.0 * (success - fail) / (success + fail + 4.0);
            score += Math.min(lastSearchCount, 20) * 1.2;
            score -= Math.min(lastSearchCost, TimeUnit.SECONDS.toMillis(8)) / 1000.0;
            score -= Math.min(lastDetailCost, TimeUnit.SECONDS.toMillis(8)) / 1500.0;
            if (lastPlaySuccessAt > lastPlayFailAt) score += 18;
            if (lastPlayFailAt > lastPlaySuccessAt) score -= 18;
            return score;
        }
    }
}
