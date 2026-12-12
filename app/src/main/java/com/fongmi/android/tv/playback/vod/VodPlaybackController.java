package com.fongmi.android.tv.playback.vod;

import androidx.media3.common.C;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaMetadata;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Keep;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.playback.PlaybackResult;
import com.fongmi.android.tv.setting.Setting;

import java.util.Collections;
import java.util.List;

public class VodPlaybackController {
    /** 预加载策略：按已刷集数递增，叠加网络（WiFi/移动数据）与用户开关约束。 */
    private static final com.fongmi.android.tv.playback.preload.PreloadStrategy PRELOAD_STRATEGY =
            new com.fongmi.android.tv.playback.preload.AdaptivePreloadStrategy();

    private static final String PUSH_PREFIX = "push://";
    private static final String SEARCH_PREFIX = "msearch:";

    private final VodPlaybackHost host;
    private final VodPlaybackState state;
    private final VodHistoryPolicy historyPolicy;
    private final VodFallbackPolicy fallbackPolicy;
    private History lastHistory;
    /** 预加载失败待重试的集（按剧集 id 记录，稍后重发一次）。 */
    private final java.util.Set<String> preloadFailedRetry = new java.util.LinkedHashSet<>();
    /** 失败重试最大次数，防止坏源无限重试。 */
    private static final int PRELOAD_MAX_RETRY = 2;
    /** 海阔选集直达会话：对齐 xingchen，只画详情/选集，不触发 restoreDetail 与 seamless 自动点火。 */
    private boolean directSession;

    public VodPlaybackController(VodPlaybackHost host, VodPlaybackState state) {
        this.host = host;
        this.state = state;
        this.historyPolicy = new VodHistoryPolicy();
        this.fallbackPolicy = new VodFallbackPolicy(this, state, host);
    }

    public void reset() {
        clearPreload();
        state.reset();
    }

    public void checkId() {
        String id = resolveVodId();
        if (id.isEmpty() || id.startsWith(SEARCH_PREFIX)) detailEmpty(false);
        else if (!state.isDetailRequested(host.getVodKey(), id)) requestDetail();
    }

    private String resolveVodId() {
        String id = host.getVodId();
        if (!id.startsWith(PUSH_PREFIX)) return id;
        host.usePushId(id.substring(PUSH_PREFIX.length()));
        return host.getVodId();
    }

    public void requestDetail() {
        String key = host.getVodKey();
        String id = host.getVodId();
        state.setDetailRequest(key, id);
        host.requestDetail(key, id);
    }

    public void onDetailResult(VodDetailResult detail) {
        if (detail == null || !detail.matches(host.getVodKey(), host.getVodId())) return;
        Result result = detail.result();
        if (result.getList().isEmpty()) detailEmpty(result.hasMsg());
        else detailLoaded(result.getVod());
        host.showDetailMessage(result.getMsg());
    }

    public void updateVod(Vod item) {
        History history = state.getHistory();
        replaceVodId(history, item.getId());
        mergeFlags(item.getFlags());
        updateHistory(history, item);
        host.renderVodUpdate(item);
        publishActivePlaybackMetadata();
    }

    private void updateHistory(History history, Vod item) {
        String pic = item.getPic();
        String name = item.getName();
        boolean hasPic = !pic.isEmpty();
        boolean hasName = !name.isEmpty();
        if (hasPic) history.setVodPic(pic);
        if (hasName) history.setVodName(name);
        if (hasName || hasPic) historyPolicy.saveCurrent(history);
    }

    private void publishActivePlaybackMetadata() {
        Episode episode = findEpisode(state.getActiveRequest());
        if (episode != null) publishPlaybackMetadata(episode);
    }

    private void replaceVodId(History history, String id) {
        if (id.isEmpty() || id.equals(host.getVodId())) return;
        String oldKey = host.getHistoryKey();
        host.setVodId(id);
        String newKey = host.getHistoryKey();
        history.replace(newKey);
        Keep.replace(oldKey, newKey);
    }

    public void onPlaybackResult(PlaybackResult<VodPlayRequest> playback) {
        if (playback == null || cannotApply(playback)) return;
        applyPlaybackResult(playback.result(), playback.request());
    }

    /**
     * 主动放弃当前挂起的播放请求（改道去阅读器时用）。
     *
     * <p>分流走阅读器后，这次请求永远不会再回到 onPlaybackResult，
     * 控制器里却还留着 pending；不清掉的话详情页会一直停在“加载中”，
     * 而且后续同集点击可能被判成同一个请求而不再响应。</p>
     */
    public void cancelPendingPlayback() {
        try {
            state.clearPlayRequest();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void applyPlaybackResult(Result result, VodPlayRequest request) {
        Episode episode = findEpisode(request);
        if (episode == null) return;
        applyPlaybackState(result, request);
        renderPlaybackResult(result);
        updatePlaybackPosition(result);
        host.loadDanmaku(result, state.getHistory(), episode);
        startPlayback(result, startPositionMs(), episode);
        updatePreload(result);
    }

    private void applyPlaybackState(Result result, VodPlayRequest request) {
        state.setQuality(result);
        state.setPlayingRequest(request);
        state.setUseParse(result.isUseParse());
        result.getUrl().set(state.getQualityPosition());
    }

    private void renderPlaybackResult(Result result) {
        host.renderUseParse(state.isUseParse());
        host.renderQuality(result, result.getUrl().isMulti());
        if (result.hasDesc()) host.renderDescription(result.getDesc());
        if (result.hasArtwork()) host.renderArtwork(result.getArtwork());
    }

    private void updatePlaybackPosition(Result result) {
        if (result.hasPosition()) state.getHistory().setPosition(result.getPosition());
    }

    private void updatePreload(Result result) {
        if (result.needParse() || state.isUseParse()) clearPreload();
        else preloadNextEpisode();
    }

    private void startPlayback(Result result, long startPositionMs, Episode episode) {
        MediaMetadata metadata = publishPlaybackMetadata(episode);
        host.startPlayback(result, state.isUseParse(), startPositionMs, metadata);
    }

    public void onSearchResult(Result result) {
        fallbackPolicy.onSearchResult(result);
    }

    public void selectFlag(Flag item) {
        selectFlag(item, false);
    }

    private void selectFlag(Flag item, boolean force) {
        if (!state.hasFlags()) return;
        Flag selected = resolveFlag(item);
        if (!force && selected.isSelected()) return;
        clearPreload();
        for (Flag flag : state.getFlags()) flag.setSelected(selected);
        host.renderFlagSelection(selected);
        host.renderEpisodes(selected.getEpisodes());
        host.renderQualityVisible(false);
        if (!directSession) seamless(selected);
    }

    public void selectEpisode(Episode item) {
        if (!state.hasFlags()) return;
        // 所有切集路径（选集面板/上下滑/自动下一集）统一通知宿主清去重保护，
        // 否则切回已播过的集时其播放结果会被当作重复而丢弃，界面一直转圈。
        host.onBeforePlaybackRequest();
        saveCurrentHistory();
        Flag selected = state.getFlag();
        for (Flag flag : state.getFlags()) flag.toggle(flag == selected, item);
        historyPolicy.updateEpisode(state.getHistory(), state.getFlag(), item);
        host.renderEpisodeSelection(item);
        if (host.isFullscreenForPlayback()) host.showEpisodeReady(item);
        playEpisode(item);
    }

    /**
     * 海阔选集直达：只选中集合并返回请求，解析/起播交给宿主直连（对齐 xingchen playDirect），
     * 不走 ViewModel 的取消/覆盖调度。
     */
    public VodPlayRequest selectDirectEpisode(Episode item) {
        if (!state.hasFlags() || item == null) return null;
        saveCurrentHistory();
        Flag selected = state.getFlag();
        for (Flag flag : state.getFlags()) flag.toggle(flag == selected, item);
        historyPolicy.updateEpisode(state.getHistory(), selected, item);
        host.renderEpisodeSelection(item);
        if (host.isFullscreenForPlayback()) host.showEpisodeReady(item);
        VodPlayRequest request = VodPlayRequest.create(host.getVodKey(), selected, item);
        state.setPendingRequest(request);
        publishPlaybackMetadata(item);
        return request;
    }

    private void playEpisode(Episode item) {
        Result result = state.consumePreload(host.getVodKey(), state.getFlag(), item);
        if (result == null) {
            clearPreload();
            host.stopPlaybackForRefresh();
            requestSelectedEpisode();
        } else {
            host.stopPlaybackForRefresh();
            applyPlaybackResult(result, VodPlayRequest.create(host.getVodKey(), state.getFlag(), item));
        }
    }

    public void selectQuality(Result result) {
        if (!state.hasEpisode()) return;
        state.setQuality(result);
        state.setQualityPosition(result.getUrl().getPosition());
        clearPreload();
        startPlayback(result, host.getPlayerPosition(), state.getEpisode());
        preloadNextEpisode();
    }

    public void selectParse(Parse item) {
        VodConfig.get().setParse(item);
        refresh();
    }

    private void mergeFlags(List<Flag> items) {
        if (items.isEmpty()) return;
        if (state.hasFlags()) {
            Flag activated = state.getFlag();
            for (Flag item : items) mergeFlag(activated, item);
            host.renderFlags(state.getFlags());
        } else {
            state.setFlags(items);
            host.renderFlags(state.getFlags());
        }
    }

    public void selectSource(Vod item) {
        switchSource(item, false);
    }

    void fallbackSource(Vod item) {
        switchSource(item, true);
    }

    private void switchSource(Vod item, boolean autoFallback) {
        state.setAutoFallback(autoFallback);
        saveCurrentHistory();
        clearPreload();
        state.clearPlayRequest();
        host.prepareSource(item);
        requestDetail();
    }

    public void search(String keyword) {
        fallbackPolicy.search(keyword, false);
    }

    public void manualSwitchSource() {
        fallbackPolicy.manualSwitchSource();
    }

    public void playbackError(String msg) {
        clearPreload();
        host.resetPlaybackForError(msg);
        // 自动换源开关：播放失败时把它注入 fallback 状态，决定线路耗尽后是否跨站换源。
        state.setAutoFallback(com.fongmi.android.tv.setting.PlayerSetting.isAutoChange());
        // P0-2：硬错误换线路没意义，直接跨站；软错误（超时/解析失败）才先逐条换线路。
        fallbackPolicy.playbackError(isHardError(msg));
    }

    /** 404/无版权/DRM/地区限制/失效 等：换线路也救不回来，属于硬错误。 */
    private boolean isHardError(String msg) {
        if (msg == null || msg.isEmpty()) return false;
        String m = msg.toLowerCase(java.util.Locale.ROOT);
        String[] hard = {"404", "403", "无版权", "版权", "drm", "地区", "受限", "失效", "not found", "forbidden", "unauthorized", "地理位置", "版权限制"};
        for (String key : hard) if (m.contains(key.toLowerCase(java.util.Locale.ROOT))) return true;
        return false;
    }

    public void playbackEnded() {
        nextEpisode(true);
    }

    public void replay() {
        if (state.getHistory() != null) state.getHistory().setPosition(C.TIME_UNSET);
        if (host.isPlayerEmpty()) refresh();
        else host.replay(startPositionMs());
    }

    public void refresh() {
        saveCurrentHistory();
        clearPreload();
        host.stopPlaybackForRefresh();
        restorePlaybackSelection(state.getPlayingRequest());
        requestSelectedEpisode();
    }

    public void onPlaybackServiceReady() {
        syncPlaybackMetadata();
        VodPlayRequest request = state.getPlayingRequest();
        if (request == null || host.hasPlaybackSession()) return;
        restorePlaybackSelection(request);
        requestSelectedEpisode();
    }

    private void syncPlaybackMetadata() {
        MediaMetadata metadata = state.getPlaybackMetadata();
        if (metadata != null) host.renderPlaybackMetadata(metadata);
    }

    private void requestSelectedEpisode() {
        if (state.hasEpisode()) requestPlayer(state.getFlag(), state.getEpisode());
    }

    public void nextEpisode(boolean notify) {
        if (state.getHistory() != null && state.getHistory().isRevPlay()) prevEpisode(notify, true);
        else nextEpisode(notify, false);
    }

    public void prevEpisode(boolean notify) {
        if (state.getHistory() != null && state.getHistory().isRevPlay()) nextEpisode(notify, true);
        else prevEpisode(notify, false);
    }

    private void nextEpisode(boolean notify, boolean reversed) {
        if (!state.hasEpisode()) return;
        Episode item = getRelativeEpisode(1);
        if (!item.isSelected()) selectEpisode(item);
        else if (notify) host.showNoNext(reversed);
    }

    private void prevEpisode(boolean notify, boolean reversed) {
        if (!state.hasEpisode()) return;
        Episode item = getRelativeEpisode(-1);
        if (!item.isSelected()) selectEpisode(item);
        else if (notify) host.showNoPrev(reversed);
    }

    public void reverseEpisode(boolean scroll) {
        if (!state.hasFlags()) return;
        for (Flag flag : state.getFlags()) reverseEpisodes(flag);
        host.renderReverseEpisodes(state.getFlag().getEpisodes(), scroll);
    }

    private void reverseEpisodes(Flag flag) {
        List<Episode> episodes = flag.getEpisodes();
        int position = flag.getPosition();
        Collections.reverse(episodes);
        if (position >= 0 && position < episodes.size()) flag.setPosition(episodes.size() - position - 1);
    }

    private void saveCurrentHistory() {
        if (state.getPlayingRequest() == null || !host.canTrackPlaybackProgress()) historyPolicy.save(currentHistory());
        else saveHistory(false, System.currentTimeMillis(), host.getPlayerPosition(), host.getPlayerDuration());
    }

    public void saveHistory(boolean exit, long time, long position, long duration) {
        History history = exit ? historyForExit() : currentHistory();
        if (host.isLivePlayback()) historyPolicy.saveVisit(history, exit, time);
        else historyPolicy.saveProgress(history, exit, time, position, duration);
    }

    public void onTimeChanged(long time, long position, long duration) {
        History history = currentHistory();
        historyPolicy.updateProgress(history, time, position, duration);
        if (history != null && history.getEnding() > 0 && history.getEnding() + position >= duration) nextEpisode(false);
    }

    public long startPositionMs() {
        return historyPolicy.startPositionMs(state.getHistory());
    }

    private History currentHistory() {
        History history = state.getHistory();
        if (history != null) lastHistory = history;
        return history;
    }

    private History historyForExit() {
        History history = currentHistory();
        return history == null ? lastHistory : history;
    }

    public void onPreloadResult(PlaybackResult<VodPlayRequest> preload) {
        if (preload == null) return;
        // 批量预加载通道：按集标识回填到多集就绪表
        Episode episode = findEpisode(preload.request());
        if (episode != null && (state.isEpisodePreloading(episode) || state.isEpisodePreloaded(episode))) {
            if (isPreloadable(preload.request(), preload.result(), episode)) {
                state.completeEpisodePreload(episode, preload.result());
                preloadFailedRetry.remove(episode.getId());
                pushPreloadToPlayer(preload.result(), episode);
            } else {
                state.failEpisodePreload(episode);
                schedulePreloadRetry(episode);
            }
            return;
        }
        // 旧单集通道
        if (!isPendingPreload(preload)) return;
        applyPreload(preload.request(), preload.result());
    }

    /**
     * 预加载失败降级：失败只跳过该集、不阻塞后续；标记待重试，稍后短暂退避重发一次。
     *
     * <p>最多重试 {@link #PRELOAD_MAX_RETRY} 次，坏源/无版权集直接放弃，防止无限重试。</p>
     */
    private void schedulePreloadRetry(Episode episode) {
        if (episode == null) return;
        String id = episode.getId();
        if (android.text.TextUtils.isEmpty(id)) return;
        if (preloadFailedRetry.contains(id)) return; // 已重试过
        preloadFailedRetry.add(id);
        // LRU 驱逐：满了只踢掉最早加入的一集，不再粗暴全清（避免本该放弃的坏集重新开始重试）
        if (preloadFailedRetry.size() > 32) {
            java.util.Iterator<String> it = preloadFailedRetry.iterator();
            if (it.hasNext()) it.next();
            it.remove();
        }
        try {
            com.fongmi.android.tv.App.post(() -> {
                preloadFailedRetry.remove(id);
                // 延时 1.5s 内用户可能已退出/换源，flags 被清空；此时 getFlag() 会
                // 因空列表 get(0) 崩溃（IndexOutOfBounds）。异步任务必须先检查。
                if (!state.hasFlags()) return;
                if (state.isEpisodePreloaded(episode) || state.isEpisodePreloading(episode)) return;
                state.beginEpisodePreload(episode);
                host.requestPreload(VodPlayRequest.create(host.getVodKey(), state.getFlag(), episode));
            }, 1500L);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 把批量预加载的一集交给播放器做媒体源预缓冲（磁盘缓存）。 */
    private void pushPreloadToPlayer(Result result, Episode episode) {
        try {
            result.getUrl().set(state.getQualityPosition());
            long startPositionMs = getPreloadStartPositionMs(result);
            MediaMetadata metadata = VodPlaybackMedia.metadata(state.getHistory(), episode);
            host.preloadPlayback(result, startPositionMs, metadata);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private boolean isPendingPreload(PlaybackResult<VodPlayRequest> preload) {
        return preload != null && isPreloading(preload.request()) && state.getPreloadResult() == null;
    }

    private void applyPreload(VodPlayRequest request, Result result) {
        Episode episode = findEpisode(request);
        if (isPreloadable(request, result, episode)) startPreload(result, episode);
        else clearPreload();
    }

    private void startPreload(Result result, Episode episode) {
        result.getUrl().set(state.getQualityPosition());
        long startPositionMs = getPreloadStartPositionMs(result);
        MediaMetadata metadata = VodPlaybackMedia.metadata(state.getHistory(), episode);
        if (host.preloadPlayback(result, startPositionMs, metadata)) state.completePreload(result);
        else clearPreload();
    }

    public void setOpening(long opening) {
        if (state.getHistory() != null) state.getHistory().setOpening(opening);
    }

    public void setEnding(long ending) {
        if (state.getHistory() != null) state.getHistory().setEnding(ending);
    }

    public void setScale(int scale) {
        if (state.getHistory() != null) state.getHistory().setScale(scale);
    }

    public void setRevSort(boolean revSort) {
        if (state.getHistory() != null) state.getHistory().setRevSort(revSort);
    }

    public void setRevPlay(boolean revPlay) {
        if (state.getHistory() != null) state.getHistory().setRevPlay(revPlay);
    }

    private void detailEmpty(boolean shouldFinish) {
        if (host.isFromCollect() || shouldFinish) host.finishVod();
        else showDetailFallback();
    }

    private void showDetailFallback() {
        String name = host.getVodName();
        if (name.isEmpty()) host.renderEmptyDetail();
        else fallbackDetail(name);
    }

    private void fallbackDetail(String name) {
        host.renderFallbackName(name);
        host.onDetailFallbackScheduled();
        fallbackPolicy.emptyDetail();
    }

    private void detailLoaded(Vod item) {
        VodPlayRequest activeRequest = state.getActiveRequest();
        History history = applyDetail(item);
        if (directSession) {
            // 直连会话：只画选集 UI，不跑 restoreDetail/seamless 自动点火
            if (state.hasFlags()) {
                Flag first = state.getFlag();
                for (Flag flag : state.getFlags()) flag.setSelected(first);
                host.renderFlagSelection(first);
                host.renderEpisodes(first.getEpisodes());
                host.renderQualityVisible(false);
            }
            return;
        }
        if (state.hasFlags()) restoreDetail(activeRequest, history);
        else fallbackPolicy.emptyFlag();
    }

    public void beginDirectSession() {
        directSession = true;
    }

    public void endDirectSession() {
        directSession = false;
    }

    private History applyDetail(Vod item) {
        item.checkPic(host.getVodPic());
        item.checkName(host.getVodName());
        List<Flag> flags = item.getFlags();
        state.setFlags(flags);
        History history = historyPolicy.findOrCreate(host.getHistoryKey(), host.getVodMark(), item);
        state.setHistory(history);
        lastHistory = history;
        host.renderDetail(item, history);
        host.renderFlags(flags);
        host.renderHistory(history);
        host.onDetailFallbackCancelled();
        return history;
    }

    private void restoreDetail(VodPlayRequest activeRequest, History history) {
        // 接管模式：上一页（短剧播放器）的共享播放器还在正常播，绝不重发播放请求。
        // 只把选集 UI 对齐到正在播的那一集，然后让宿主把 PlayerView 挂上去，实现无缝续播。
        if (host.shouldAdoptPlaybackSession()) {
            adoptPlaybackSelection(activeRequest, history);
            return;
        }
        restoreDetailSelection(activeRequest, history);
        restoreEpisodeOrder(history);
        resumePlaybackIfNeeded();
    }

    /**
     * 接管选集：按历史（集名+线路）定位到正在播的那一集并高亮，
     * 然后通知宿主把播放器画面挂上，全程不触发 prepare/seek。
     */
    private void adoptPlaybackSelection(VodPlayRequest activeRequest, History history) {
        if (restorePlaybackSelection(activeRequest)) {
            publishPlaybackMetadata(state.getEpisode());
            host.onPlaybackSessionAdopted();
            return;
        }
        Flag flag = null;
        Episode episode = null;
        if (history != null) {
            flag = findFlagByHistory(history);
            if (flag != null) episode = flag.find(history.getVodRemarks(), false);
        }
        if (flag == null || episode == null) {
            // 定位不到就退回普通恢复流程（会重新起播，但至少不会是空画面）
            restoreDetailSelection(activeRequest, history);
            restoreEpisodeOrder(history);
            resumePlaybackIfNeeded();
            return;
        }
        mergeSelectedFlag(flag);
        for (Flag item : state.getFlags()) item.toggle(item == flag, episode);
        historyPolicy.updateEpisode(state.getHistory(), flag, episode);
        host.renderFlagSelection(flag);
        host.renderEpisodes(flag.getEpisodes());
        host.renderEpisodeSelection(episode);
        host.renderQualityVisible(state.getQuality().getUrl().isMulti());
        publishPlaybackMetadata(episode);
        host.onPlaybackSessionAdopted();
    }

    /** 按历史里的线路名找线路；找不到但有选中线路就用当前线路。 */
    private Flag findFlagByHistory(History history) {
        if (!state.hasFlags()) return null;
        String name = history == null ? null : history.getVodFlag();
        if (name != null && !name.isEmpty()) {
            for (Flag flag : state.getFlags()) if (name.equals(flag.getFlag())) return flag;
        }
        for (Flag flag : state.getFlags()) if (flag.isSelected()) return flag;
        // 跨源兜底：线路名对不上时，优先选集数最多的线路（通常是正片主线路），
        // 再配合 flag.find( vodRemarks ) 按集序号定位，尽量续上原来的集数。
        Flag best = state.getFlags().get(0);
        for (Flag flag : state.getFlags()) {
            if (flag.getEpisodes().size() > best.getEpisodes().size()) best = flag;
        }
        return best;
    }

    /** 线路合并：历史线路可能不在当前线路列表的选中态，先确保它是“当前线路”。 */
    private void mergeSelectedFlag(Flag flag) {
        for (Flag item : state.getFlags()) item.setSelected(flag);
    }

    private void restoreDetailSelection(VodPlayRequest activeRequest, History history) {
        if (restorePlaybackSelection(activeRequest)) {
            publishPlaybackMetadata(state.getEpisode());
        } else {
            selectFlag(history.getFlag(), true);
        }
    }

    private void restoreEpisodeOrder(History history) {
        if (history.isRevSort()) reverseEpisode(true);
    }

    private void resumePlaybackIfNeeded() {
        if (state.getPlayingRequest() != null && !host.hasPlaybackSession()) requestSelectedEpisode();
    }

    private boolean restorePlaybackSelection(VodPlayRequest request) {
        Flag flag = findFlag(request);
        Episode episode = findEpisode(flag, request);
        if (flag == null || episode == null) return false;
        for (Flag item : state.getFlags()) item.setSelected(flag);
        for (Flag item : state.getFlags()) item.toggle(item == flag, episode);
        historyPolicy.updateEpisode(state.getHistory(), flag, episode);
        host.renderFlagSelection(flag);
        host.renderEpisodes(flag.getEpisodes());
        host.renderEpisodeSelection(episode);
        host.renderQualityVisible(state.getQuality().getUrl().isMulti());
        return true;
    }

    private void requestPlayer(Flag flag, Episode episode) {
        historyPolicy.updateEpisode(state.getHistory(), flag, episode);
        VodPlayRequest request = VodPlayRequest.create(host.getVodKey(), flag, episode);
        state.setPendingRequest(request);
        publishPlaybackMetadata(episode);
        host.requestPlayer(request);
    }

    /**
     * 预加载后续集数：按当前集时长自适应。
     *
     * <p>短剧单集普遍 1~3 分钟，切集极快；单集时长 < 3 分钟时一次预下 10 集，
     * 否则只预下 2 集。预下载走 ExoPlayer 的 PreloadManager + 磁盘 SimpleCache，
     * 不占内存缓冲区，因此多集预下是安全的（磁盘配额由 PreloadSetting 控制）。</p>
     */
    private void preloadNextEpisode() {
        Episode first = findNextEpisodeToPreload();
        if (first == null) {
            clearPreload();
            return;
        }
        int count = resolvePreloadEpisodeCount();
        if (count <= 1) {
            requestPreload(first);
            return;
        }
        // 批量：从下一集开始，连续取 count 集（跳过已选/空集）
        java.util.List<Episode> batch = new java.util.ArrayList<>();
        for (int i = 1; i <= count; i++) {
            Episode ep = getRelativeEpisodeSafe(i);
            if (ep == null || ep.isSelected()) break;
            batch.add(ep);
        }
        if (batch.isEmpty()) {
            clearPreload();
            return;
        }
        requestPreloadBatch(batch);
    }

    /**
     * 按“已刷集数”自适应预加载集数：越刷越多，逐步放大预缓存。
     *
     * <p>策略（区分“误点试试”与“真在连刷”）：</p>
     * <ul>
     *   <li>已刷 1 集 → 预下 2 集（试探，不浪费流量）；</li>
     *   <li>已刷 2 集 → 预下 5 集（判定为连刷意图）；</li>
     *   <li>已刷 ≥ 5 集 → 预下全部剩余集（已确认连刷，优先保流畅）。</li>
     * </ul>
     *
     * <p>取下限封顶，避免上千集的长剧一次下爆磁盘。</p>
     */
    private int resolvePreloadEpisodeCount() {
        if (!state.hasEpisode()) return 0;
        List<Episode> episodes = state.getFlag().getEpisodes();
        int current = state.getFlag().getPosition();
        History history = state.getHistory();
        boolean reversed = history != null && history.isRevPlay();
        return PRELOAD_STRATEGY.resolvePreloadCount(episodes, current, history, reversed);
    }

    /** 批量预加载：逐集发解析请求，结果回来后在 pushPreloadToPlayer 里入预缓冲队列。 */
    private void requestPreloadBatch(java.util.List<Episode> episodes) {
        for (Episode episode : episodes) {
            if (state.isEpisodePreloaded(episode) || state.isEpisodePreloading(episode)) continue;
            state.beginEpisodePreload(episode);
            host.requestPreload(VodPlayRequest.create(host.getVodKey(), state.getFlag(), episode));
        }
    }

    /** 相对集（越界返回 null，不回绕到首/尾集）。 */
    @Nullable
    private Episode getRelativeEpisodeSafe(int offset) {
        if (!state.hasEpisode()) return null;
        List<Episode> episodes = state.getFlag().getEpisodes();
        int position = state.getFlag().getPosition() + offset;
        if (position < 0 || position >= episodes.size()) return null;
        return episodes.get(position);
    }

    private void requestPreload(Episode episode) {
        VodPlayRequest request = VodPlayRequest.create(host.getVodKey(), state.getFlag(), episode);
        state.beginPreload(request);
        host.requestPreload(request);
    }

    private Episode findNextEpisodeToPreload() {
        if (!state.hasEpisode() || !host.canPreloadNext()) return null;
        History history = state.getHistory();
        int offset = history != null && history.isRevPlay() ? -1 : 1;
        Episode episode = getRelativeEpisode(offset);
        return episode.isSelected() ? null : episode;
    }

    private boolean isPreloading(VodPlayRequest request) {
        VodPlayRequest pending = state.getPreloadRequest();
        return pending != null && pending.matches(request);
    }

    private boolean isPreloadable(VodPlayRequest request, Result result, Episode episode) {
        return episode != null && host.canPreloadNext() && request.accepts(result) && !result.hasMsg() && !result.needParse() && !result.isUseParse() && result.getDrm() == null && !result.getRealUrl().isEmpty();
    }

    private long getPreloadStartPositionMs(Result result) {
        History history = state.getHistory();
        long opening = history == null ? C.TIME_UNSET : history.getOpening();
        long position = result.hasPosition() ? result.getPosition() : C.TIME_UNSET;
        return Math.max(0, Math.max(opening, position));
    }

    private Episode findEpisode(VodPlayRequest request) {
        if (request == null) return null;
        for (Flag flag : state.getFlags()) {
            Episode episode = findEpisode(flag, request);
            if (episode != null) return episode;
        }
        return null;
    }

    private Episode findEpisode(Flag flag, VodPlayRequest request) {
        if (flag == null || request == null) return null;
        for (Episode episode : flag.getEpisodes()) if (request.matches(host.getVodKey(), flag, episode)) return episode;
        return null;
    }

    private Flag findFlag(VodPlayRequest request) {
        if (request == null) return null;
        for (Flag flag : state.getFlags()) if (findEpisode(flag, request) != null) return flag;
        return null;
    }

    private void clearPreload() {
        state.clearPreload();
        host.clearPreload();
    }

    private MediaMetadata publishPlaybackMetadata(Episode episode) {
        MediaMetadata metadata = VodPlaybackMedia.metadata(state.getHistory(), episode);
        state.setPlaybackMetadata(metadata);
        host.renderPlaybackMetadata(metadata);
        return metadata;
    }

    private void seamless(Flag flag) {
        History history = state.getHistory();
        Episode episode = history == null ? null : flag.find(history.getVodRemarks(), host.getVodMark().isEmpty());
        host.renderQualityVisible(episode != null && episode.isSelected() && state.getQuality().getUrl().isMulti());
        if (episode == null || episode.isSelected()) return;
        if (Setting.getFlag() == 1) return;
        history.setVodRemarks(episode.getName());
        selectEpisode(episode);
    }

    private void mergeFlag(Flag activated, Flag item) {
        Flag target = findFlag(item);
        if (target == null) {
            state.getFlags().add(item);
        } else {
            target.mergeEpisodes(item.getEpisodes(), state.getHistory() != null && state.getHistory().isRevSort());
            if (target.equals(activated)) host.renderEpisodes(target.getEpisodes());
        }
    }

    private Flag resolveFlag(Flag item) {
        Flag flag = findFlag(item);
        if (flag != null) return flag;
        return state.getFlags().get(0);
    }

    private Flag findFlag(Flag item) {
        if (item != null) for (Flag flag : state.getFlags()) if (flag.equals(item)) return flag;
        return null;
    }

    private boolean cannotApply(PlaybackResult<VodPlayRequest> playback) {
        VodPlayRequest pending = state.getPendingRequest();
        VodPlayRequest request = playback.request();
        if (host.isHostFinishing() || pending == null || request == null) return true;
        return !pending.matches(request) || findEpisode(request) == null || !request.accepts(playback.result());
    }

    private Episode getRelativeEpisode(int offset) {
        List<Episode> episodes = state.getFlag().getEpisodes();
        int current = state.getFlag().getPosition();
        int position = Math.clamp(current + offset, 0, episodes.size() - 1);
        return episodes.get(position);
    }
}
