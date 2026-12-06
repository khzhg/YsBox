package com.fongmi.android.tv.playback.vod;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

class VodFallbackPolicy {

    /** 搜索结果收集窗口：首个结果到达后再等 800ms 收集更多源，好从中挑最优。 */
    private static final long SEARCH_COLLECT_MS = 800L;

    private final VodPlaybackController controller;
    private final VodPlaybackState state;
    private final VodPlaybackHost host;
    private Runnable selectPending;
    /** 当前这次换源的原因（播放失败 / 手动），传给宿主显示。 */
    private String switchReason = "";

    VodFallbackPolicy(VodPlaybackController controller, VodPlaybackState state, VodPlaybackHost host) {
        this.controller = controller;
        this.state = state;
        this.host = host;
    }

    void playbackError() {
        playbackError(false);
    }

    /** 硬错误（404/无版权/DRM/地区限制）换线路没意义，直接跨站；软错误仍先换线路。 */
    void playbackError(boolean hardError) {
        switchReason = ResUtil.getString(R.string.play_switch_reason_error);
        if (hardError) fallbackToNextSource(false);
        else fallbackToNextLineOrSource();
    }

    void emptyFlag() {
        switchReason = ResUtil.getString(R.string.play_switch_reason_error);
        fallbackToNextLineOrSource();
    }

    void emptyDetail() {
        switchReason = ResUtil.getString(R.string.play_switch_reason_error);
        fallbackToNextSource(false);
    }

    void manualSwitchSource() {
        switchReason = ResUtil.getString(R.string.play_switch_reason_manual);
        fallbackToNextSource(true);
    }

    void search(String keyword, boolean autoFallback) {
        state.setSearchKeyword(keyword);
        state.setAutoFallback(autoFallback);
        state.setSelectFirstSource(autoFallback);
        host.onSearchStarted(keyword);
        host.requestSearch(getSearchableSites(), keyword);
    }

    void onSearchResult(Result result) {
        List<Vod> items = new ArrayList<>(result.getList());
        items.removeIf(this::mismatch);
        // 并发搜索：累积所有站点的结果，不再互相覆盖
        state.getSources().addAll(items);
        host.renderSources(state.getSources());
        // P0-1：不"第一个结果立刻切"，收集 800ms 后按线路数排序挑最优。
        if (state.isSelectFirstSource()) scheduleSelectBest();
        if (items.isEmpty()) return;
        host.onSearchResult();
    }

    /** 收集窗口内累积结果，到点后按"线路数多者优先"排序，选第一个。 */
    private void scheduleSelectBest() {
        if (selectPending != null) return;
        selectPending = () -> {
            selectPending = null;
            if (!state.hasSources()) return;
            List<Vod> sources = new ArrayList<>(state.getSources());
            sources.sort(Comparator.comparingInt((Vod v) -> v.getFlags() == null ? 0 : v.getFlags().size()).reversed());
            state.setSources(sources);
            host.renderSources(sources);
            nextSource();
        };
        App.post(selectPending, SEARCH_COLLECT_MS);
    }

    private void cancelSelectBest() {
        if (selectPending != null) {
            App.removeCallbacks(selectPending);
            selectPending = null;
        }
    }

    private void fallbackToNextLineOrSource() {
        if (!host.isSiteChangeable()) return;
        if (fallbackToNextLine()) return;
        fallbackToNextSource(false);
    }

    private boolean fallbackToNextLine() {
        int position = state.getFlagPosition() + 1;
        if (position >= state.getFlags().size()) return false;
        Flag flag = state.getFlags().get(position);
        host.showSwitchLine(flag);
        controller.selectFlag(flag);
        return true;
    }

    private void fallbackToNextSource(boolean force) {
        if (!state.hasSources()) {
            if (state.isAutoFallback() || force) search(host.getVodName(), true);
        } else if (state.isAutoFallback() || force) nextSource();
    }

    private void nextSource() {
        if (!state.hasSources()) return;
        cancelSelectBest();
        Vod item = state.removeFirstSource();
        host.renderSources(state.getSources());
        host.showSwitchSource(item, switchReason);
        state.addFailedId(host.getVodId());
        state.setSelectFirstSource(false);
        controller.fallbackSource(item);
    }

    private List<Site> getSearchableSites() {
        List<Site> sites = new ArrayList<>();
        for (Site site : VodConfig.get().getSites()) if (isPass(site)) sites.add(site);
        return sites;
    }

    private boolean isPass(Site item) {
        if (state.isAutoFallback() && !item.isChangeable()) return false;
        return item.isSearchable();
    }

    private boolean mismatch(Vod item) {
        if (host.getVodId().equals(item.getId())) return true;
        if (state.hasFailedId(item.getId())) return true;
        // 自动换源/手动搜索都采用宽松匹配：名称包含关键词即视为同剧，
        // 避免源站剧名带 [4K]/[国语] 等后缀导致 equals 匹配失败、搜不到可换源。
        return !item.getName().contains(state.getSearchKeyword());
    }
}