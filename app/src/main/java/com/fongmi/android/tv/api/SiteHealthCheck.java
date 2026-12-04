package com.fongmi.android.tv.api;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.setting.SiteHealthStore;
import com.fongmi.android.tv.utils.Task;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 站点分级自检：home -> (无数据则终止) -> homeVod / detail / search / play。
 * 每一步都有硬超时：超时或返回空数据一律判定为异常。
 * 所有站点的检测由调用方并发提交（Task.largeExecutor，20 线程）。
 */
public final class SiteHealthCheck {
    /** 搜索检测用的通用关键词，多数站点都能命中 */
    private static final String SEARCH_KEYWORD = "我";
    /** 每一步单独超时；脚本站点卡死也能在限定时间内结束 */
    private static final long STEP_TIMEOUT_MS = Constant.TIMEOUT_VOD; // 30 秒
    /** 专用步骤池：与外层站点池隔离，避免嵌套提交导致线程池饥饿 */
    private static final ExecutorService STEP_EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "site-health-step");
        t.setDaemon(true);
        return t;
    });

    public interface Callback {
        void onStep(String siteKey, String step, boolean success, long cost);
        void onDone(String siteKey);
    }

    private SiteHealthCheck() {
    }

    /** 在后台执行单个站点的完整检测（站点之间由调用方并发提交） */
    public static void check(final Site site, final Callback callback) {
        if (site == null || TextUtils.isEmpty(site.getKey())) {
            if (callback != null) callback.onDone("");
            return;
        }
        final String key = site.getKey();
        SiteHealthStore.setChecking(key, true);
        Task.largeExecutor().execute(() -> {
            try {
                run(site, callback);
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } finally {
                SiteHealthStore.setChecking(key, false);
                if (callback != null) {
                    App.post(() -> callback.onDone(key));
                }
            }
        });
    }

    /** 带超时的步骤执行：超时/异常/返回 null 都视为失败 */
    private static <T> T call(Callable<T> callable, long timeoutMs) throws Exception {
        Future<T> future = STEP_EXECUTOR.submit(callable);
        try {
            T result = future.get(timeoutMs, TimeUnit.MILLISECONDS);
            if (result == null) throw new IllegalStateException("empty result");
            return result;
        } finally {
            // 超时后中断后台任务，避免线程长期占用
            future.cancel(true);
        }
    }

    private static void run(Site site, Callback cb) {
        // ---------- 1. home：无数据直接判异常，后续全部跳过 ----------
        long start = System.currentTimeMillis();
        Result home;
        try {
            home = call(() -> SiteApi.homeContent(site), STEP_TIMEOUT_MS);
        } catch (Throwable e) {
            step(site, cb, "home", false, System.currentTimeMillis() - start);
            return;
        }
        long homeCost = System.currentTimeMillis() - start;
        boolean homeOk = home != null && (!home.getList().isEmpty() || !home.getTypes().isEmpty());
        step(site, cb, "home", homeOk, homeCost);
        if (!homeOk) return; // home 无数据 → 后面都不测，整站判异常

        // ---------- 2. homeVod ----------
        step(site, cb, "homeVod", !home.getList().isEmpty(), 0);

        Vod first = home.getVod();

        // ---------- 3. detail：无数据即异常 ----------
        start = System.currentTimeMillis();
        Result detail = null;
        try {
            detail = call(() -> SiteApi.detailContent(site.getKey(), first.getId()), STEP_TIMEOUT_MS);
            step(site, cb, "detail", !detail.getList().isEmpty(), System.currentTimeMillis() - start);
        } catch (Throwable e) {
            step(site, cb, "detail", false, System.currentTimeMillis() - start);
        }

        // ---------- 4. search：无数据即异常 ----------
        start = System.currentTimeMillis();
        try {
            Result search = call(() -> SiteApi.searchContent(site, SEARCH_KEYWORD, false, "1"), STEP_TIMEOUT_MS);
            step(site, cb, "search", !search.getList().isEmpty(), System.currentTimeMillis() - start);
        } catch (Throwable e) {
            step(site, cb, "search", false, System.currentTimeMillis() - start);
        }

        // ---------- 5. play：拿不到播放地址或超时即异常 ----------
        start = System.currentTimeMillis();
        try {
            final String[] ids = extractPlayId(detail);
            final String flag = ids[0];
            final String playId = ids[1];
            boolean ok = false;
            if (!TextUtils.isEmpty(playId)) {
                Result play = call(() -> SiteApi.playerContent(site.getKey(), flag, playId), STEP_TIMEOUT_MS);
                ok = play != null && !play.getUrl().isEmpty();
            }
            step(site, cb, "play", ok, System.currentTimeMillis() - start);
        } catch (Throwable e) {
            step(site, cb, "play", false, System.currentTimeMillis() - start);
        }
    }

    /** 从详情结果里取第一个可播放的 flag/id */
    private static String[] extractPlayId(Result detail) {
        String flag = "";
        String id = "";
        Vod vod = detail == null ? null : detail.getVod();
        if (vod != null && !vod.getFlags().isEmpty()) {
            Flag f = vod.getFlags().get(0);
            flag = f.getFlag();
            List<Episode> eps = f.getEpisodes();
            if (eps != null && !eps.isEmpty()) id = eps.get(0).getUrl();
            if (TextUtils.isEmpty(id)) {
                String urls = f.getUrls();
                if (!TextUtils.isEmpty(urls)) id = urls.split("#")[0].split("\\$")[0];
            }
        }
        if (vod != null && TextUtils.isEmpty(id)) id = vod.getPlayUrl();
        return new String[]{flag, id};
    }

    private static void step(Site site, Callback cb, String stepName, boolean success, long cost) {
        String key = site.getKey();
        // 自检状态：记录每一步结果用于圆点分级着色
        SiteHealthStore.markCheckStep(key, stepName, success);
        switch (stepName) {
            case "home":
                SiteHealthStore.recordHome(site, success, cost);
                break;
            case "homeVod":
                SiteHealthStore.recordHomeVod(site, success, cost);
                break;
            case "detail":
                SiteHealthStore.recordDetail(key, success, cost, "");
                break;
            case "search":
                SiteHealthStore.recordSearch(site, success, success ? 1 : 0, cost, "");
                break;
            case "play":
                SiteHealthStore.recordPlay(key, success, "");
                break;
            default:
                break;
        }
        if (cb != null) {
            final String k = key;
            final String sn = stepName;
            final boolean s = success;
            final long c = cost;
            App.post(() -> cb.onStep(k, sn, s, c));
        }
    }
}