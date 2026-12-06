package com.fongmi.android.tv.playback.vod;

import androidx.media3.common.MediaMetadata;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;

import java.util.List;

public interface VodPlaybackHost {

    String getVodKey();

    String getVodId();

    void setVodId(String id);

    String getVodName();

    String getVodPic();

    String getVodMark();

    String getHistoryKey();

    boolean isSiteChangeable();

    boolean isFromCollect();

    boolean isHostFinishing();

    boolean isPlayerEmpty();

    boolean hasPlaybackSession();

    /**
     * 是否应该“接管”上一页仍在播的共享播放器，而不是重新起播。
     *
     * <p>从短剧播放器返回详情页时用到：两个 Activity 共用同一个 PlaybackService 的
     * 同一个 ExoPlayer，如果详情页再发一次播放请求，会重新 prepare 造成卡顿/0KB/s。
     * 接管时只把选集 UI 对齐到正在播的集，不重发请求。</p>
     */
    boolean shouldAdoptPlaybackSession();

    /** 接管完成：播放器已就绪，把 PlayerView 挂上共享 player（不重新 prepare）。 */
    void onPlaybackSessionAdopted();

    boolean isFullscreenForPlayback();

    boolean isLivePlayback();

    boolean canTrackPlaybackProgress();

    boolean canPreloadNext();

    long getPlayerPosition();

    long getPlayerDuration();

    void usePushId(String id);

    void requestDetail(String key, String id);

    /** 切集/换源起播前回调：宿主可清掉播放去重保护，避免切回已播集被误判为重复而卡加载。 */
    void onBeforePlaybackRequest();

    void requestPlayer(VodPlayRequest request);

    void requestPreload(VodPlayRequest request);

    void requestSearch(List<Site> sites, String keyword);

    void prepareSource(Vod item);

    void stopPlaybackForRefresh();

    void resetPlaybackForError(String msg);

    void replay(long position);

    void startPlayback(Result result, boolean useParse, long startPositionMs, MediaMetadata metadata);

    boolean preloadPlayback(Result result, long startPositionMs, MediaMetadata metadata);

    /**
     * 多集批量预加载（短剧短集一次预下多集）。
     *
     * <p>默认返回 false（宿主不支持批量时分集预加载退化，不影响单集链路）。</p>
     */
    default boolean preloadPlaybackBatch(List<Result> results, List<Episode> episodes) {
        return false;
    }

    void clearPreload();

    void loadDanmaku(Result result, History history, Episode episode);

    void renderDetail(Vod item, History history);

    void renderVodUpdate(Vod item);

    void renderEmptyDetail();

    void renderFallbackName(String name);

    void renderFlags(List<Flag> items);

    void renderEpisodes(List<Episode> items);

    void renderFlagSelection(Flag item);

    void renderEpisodeSelection(Episode item);

    void renderReverseEpisodes(List<Episode> items, boolean scroll);

    void renderQuality(Result result, boolean visible);

    void renderQualityVisible(boolean visible);

    void renderSources(List<Vod> items);

    void renderHistory(History history);

    void renderUseParse(boolean useParse);

    void renderArtwork(String url);

    void renderDescription(String desc);

    void renderPlaybackMetadata(MediaMetadata metadata);

    void onDetailFallbackScheduled();

    void onDetailFallbackCancelled();

    void onSearchStarted(String keyword);

    void onSearchResult();

    void showDetailMessage(String msg);

    void showSwitchLine(Flag flag);

    void showSwitchSource(Vod item);

    /** 带原因的换源提示（如"播放失败，已切换到 XX站"）；默认退回普通提示。 */
    default void showSwitchSource(Vod item, String reason) {
        showSwitchSource(item);
    }

    void showEpisodeReady(Episode item);

    void showNoNext(boolean reversed);

    void showNoPrev(boolean reversed);

    void finishVod();
}
