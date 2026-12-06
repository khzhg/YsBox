package com.fongmi.android.tv.playback.vod;

import androidx.annotation.Nullable;
import androidx.media3.common.MediaMetadata;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Vod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class VodPlaybackState {

    /** 失败源黑名单：id -> 记录时间，30 分钟后自动过期，避免源恢复后永久不可用。 */
    private final Map<String, Long> failedIds = new LinkedHashMap<>();
    private static final long FAILED_ID_TTL_MS = 30L * 60L * 1000L;
    private final List<Vod> sources;
    private final List<Flag> flags;
    private VodPlayRequest pendingRequest;
    private VodPlayRequest playingRequest;
    private MediaMetadata playbackMetadata;
    /** 多集预加载：key=集标识，value=已就绪的播放结果（按加入顺序）。 */
    private final java.util.Map<String, Result> preloadResults = new java.util.LinkedHashMap<>();
    /** 待请求预加载的集标识集合（已发出请求、结果未回）。 */
    private final java.util.Set<String> preloadPending = new java.util.LinkedHashSet<>();
    private VodPlayRequest preloadRequest;
    private Result preloadResult;
    private Result quality;
    private History history;
    private String detailKey;
    private String detailId;
    private String searchKeyword;
    private int qualityPosition;
    private boolean selectFirstSource;
    private boolean autoFallback;
    private boolean useParse;

    public VodPlaybackState() {
        this.sources = new ArrayList<>();
        this.flags = new ArrayList<>();
        this.quality = Result.empty();
        this.detailKey = "";
        this.detailId = "";
        this.searchKeyword = "";
    }

    public void reset() {
        failedIds.clear();
        sources.clear();
        flags.clear();
        clearPlayRequest();
        playbackMetadata = null;
        clearPreload();
        quality = Result.empty();
        history = null;
        detailKey = "";
        detailId = "";
        searchKeyword = "";
        qualityPosition = 0;
        selectFirstSource = false;
        autoFallback = false;
        useParse = false;
    }

    void addFailedId(String id) {
        if (id != null && !id.isEmpty()) failedIds.put(id, System.currentTimeMillis());
    }

    /** 30 分钟内失败过的源才算黑名单，超时自动移除（源恢复后还能再用）。 */
    boolean hasFailedId(String id) {
        if (id == null || id.isEmpty()) return false;
        Long at = failedIds.get(id);
        if (at == null) return false;
        if (System.currentTimeMillis() - at > FAILED_ID_TTL_MS) {
            failedIds.remove(id);
            return false;
        }
        return true;
    }

    List<Vod> getSources() {
        return sources;
    }

    void setSources(List<Vod> items) {
        sources.clear();
        sources.addAll(items);
    }

    Vod removeFirstSource() {
        return sources.remove(0);
    }

    boolean hasSources() {
        return !sources.isEmpty();
    }

    List<Flag> getFlags() {
        return flags;
    }

    void setFlags(List<Flag> items) {
        flags.clear();
        flags.addAll(items);
    }

    boolean hasFlags() {
        return !flags.isEmpty();
    }

    int getFlagPosition() {
        for (int i = 0; i < flags.size(); i++) if (flags.get(i).isSelected()) return i;
        return 0;
    }

    Flag getFlag() {
        return flags.get(getFlagPosition());
    }

    Episode getEpisode() {
        Flag flag = getFlag();
        int position = flag.getPosition();
        return flag.getEpisodes().get(position >= 0 && position < flag.getEpisodes().size() ? position : 0);
    }

    boolean hasEpisode() {
        return hasFlags() && !getFlag().getEpisodes().isEmpty();
    }

    Result getQuality() {
        return quality;
    }

    void setQuality(Result quality) {
        this.quality = quality;
    }

    int getQualityPosition() {
        return qualityPosition;
    }

    void setQualityPosition(int qualityPosition) {
        this.qualityPosition = qualityPosition;
    }

    History getHistory() {
        return history;
    }

    void setHistory(History history) {
        this.history = history;
    }

    boolean isDetailRequested(String key, String id) {
        return detailKey.equals(key) && detailId.equals(id);
    }

    void setDetailRequest(String key, String id) {
        detailKey = key == null ? "" : key;
        detailId = id == null ? "" : id;
    }

    VodPlayRequest getPendingRequest() {
        return pendingRequest;
    }

    void setPendingRequest(VodPlayRequest pendingRequest) {
        this.pendingRequest = pendingRequest;
        this.playingRequest = null;
    }

    VodPlayRequest getPlayingRequest() {
        return playingRequest;
    }

    void setPlayingRequest(VodPlayRequest playingRequest) {
        this.playingRequest = playingRequest;
        this.pendingRequest = null;
    }

    @Nullable
    VodPlayRequest getActiveRequest() {
        return pendingRequest != null ? pendingRequest : playingRequest;
    }

    void clearPlayRequest() {
        pendingRequest = null;
        playingRequest = null;
    }

    @Nullable
    VodPlayRequest getPreloadRequest() {
        return preloadRequest;
    }

    @Nullable
    Result getPreloadResult() {
        return preloadResult;
    }

    void beginPreload(VodPlayRequest request) {
        preloadRequest = request;
        preloadResult = null;
    }

    void completePreload(Result result) {
        preloadResult = result;
    }

    @Nullable
    Result consumePreload(String key, Flag flag, Episode episode) {
        // 多集预加载优先：直接按集标识命中
        String id = episode == null ? null : episode.getId();
        if (id != null && !id.isEmpty()) {
            Result hit = preloadResults.remove(id);
            preloadPending.remove(id);
            if (hit != null) return hit;
        }
        // 兼容旧单集通道
        if (preloadRequest == null || preloadResult == null || !preloadRequest.matches(key, flag, episode)) return null;
        Result result = preloadResult;
        preloadRequest = null;
        preloadResult = null;
        return result;
    }

    // ===== 多集预加载 =====

    /** 该集是否已预加载就绪。 */
    boolean isEpisodePreloaded(Episode episode) {
        return episode != null && preloadResults.containsKey(episode.getId());
    }

    /** 该集是否正在预加载中。 */
    boolean isEpisodePreloading(Episode episode) {
        return episode != null && preloadPending.contains(episode.getId());
    }

    /** 登记一集开始预加载。 */
    void beginEpisodePreload(Episode episode) {
        if (episode != null && !episode.getId().isEmpty()) preloadPending.add(episode.getId());
    }

    /** 一集预加载完成：移出 pending，进就绪表。 */
    void completeEpisodePreload(Episode episode, Result result) {
        if (episode == null || episode.getId() == null || episode.getId().isEmpty()) return;
        preloadPending.remove(episode.getId());
        if (result != null) preloadResults.put(episode.getId(), result);
    }

    /** 一集预加载失败：只移出 pending，不进就绪表。 */
    void failEpisodePreload(Episode episode) {
        if (episode != null) preloadPending.remove(episode.getId());
    }

    /** 已就绪的预加载集数。 */
    int getPreloadReadyCount() {
        return preloadResults.size();
    }

    void clearPreload() {
        preloadRequest = null;
        preloadResult = null;
        preloadResults.clear();
        preloadPending.clear();
    }

    @Nullable
    MediaMetadata getPlaybackMetadata() {
        return playbackMetadata;
    }

    void setPlaybackMetadata(MediaMetadata playbackMetadata) {
        this.playbackMetadata = playbackMetadata;
    }

    boolean isSelectFirstSource() {
        return selectFirstSource;
    }

    void setSelectFirstSource(boolean selectFirstSource) {
        this.selectFirstSource = selectFirstSource;
    }

    boolean isAutoFallback() {
        return autoFallback;
    }

    void setAutoFallback(boolean autoFallback) {
        this.autoFallback = autoFallback;
    }

    boolean isUseParse() {
        return useParse;
    }

    void setUseParse(boolean useParse) {
        this.useParse = useParse;
    }

    String getSearchKeyword() {
        return searchKeyword == null ? "" : searchKeyword;
    }

    void setSearchKeyword(String searchKeyword) {
        this.searchKeyword = searchKeyword == null ? "" : searchKeyword;
    }
}
