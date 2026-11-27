package com.fongmi.android.tv.player.exo;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager;
import androidx.media3.exoplayer.source.preload.PreloadException;
import androidx.media3.exoplayer.source.preload.PreloadManagerListener;
import androidx.media3.exoplayer.trackselection.DecodeTrackSelector;
import androidx.media3.exoplayer.trackselection.TrackSelector;

import com.fongmi.android.tv.App;

import java.util.ArrayList;
import java.util.List;

final class ExoPlayerSession {

    private static final String TAG = ExoPlayerSession.class.getSimpleName();
    private static final int MAX_PRELOAD_BUFFER_BYTES = 64 * 1024 * 1024;
    /** 下一集预下时长：普通视频 10 秒（够起播），短剧可调到整集。 */
    private static final long DEFAULT_PRELOAD_DURATION_MS = 10_000;
    private static volatile long preloadDurationMs = DEFAULT_PRELOAD_DURATION_MS;

    /** 切下一集前预下的时长（毫秒）。短剧调用传整集时长，其它页面回默认。 */
    public static void setPreloadDurationMs(long ms) {
        preloadDurationMs = ms <= 0 ? DEFAULT_PRELOAD_DURATION_MS : ms;
    }

    public static long getPreloadDurationMs() {
        return preloadDurationMs;
    }

    private final DecodeTrackSelectorFactory trackSelectorFactory;
    private final DefaultPreloadManager preloadManager;
    private final ExoPlayer player;
    private final ExoSubtitleController subtitles;

    /** 预加载队列（按顺序预下多集）：队首是最近一次请求的那一集。 */
    private final java.util.List<PreloadRequest> preloadRequests = new java.util.ArrayList<>();
    /** 预加载集数上限：按设备内存自适应（低内存设备收紧，默认 10）。 */
    private final int maxPreloadItems = DeviceMemoryUtil.adaptivePreloadItemLimit();

    ExoPlayerSession(int decode, Player.Listener listener, AudioProcessor audioProcessor) {
        this.trackSelectorFactory = new DecodeTrackSelectorFactory(decode);
        this.subtitles = new ExoSubtitleController(this);
        DefaultPreloadManager.Builder builder = new DefaultPreloadManager.Builder(App.get(), ignored -> DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(getPreloadStartPositionMs(), getPreloadDurationMs())).setMediaSourceFactorySupplier(ExoMediaSourceFactory.supplier()).setRenderersFactory(ExoUtil.buildRenderersFactory(audioProcessor, subtitles::onCues)).setTrackSelectorFactory(trackSelectorFactory).setLoadControl(ExoUtil.buildLoadControl(MAX_PRELOAD_BUFFER_BYTES));
        this.preloadManager = builder.build();
        this.preloadManager.addListener(new PreloadListener());
        this.player = ExoUtil.buildPlayer(listener, builder);
    }

    ExoPlayer player() {
        return player;
    }

    ExoSubtitleController subtitles() {
        return subtitles;
    }

    void selectSecondary(androidx.media3.common.TrackSelectionOverride selection, boolean auto) {
        trackSelectorFactory.selectSecondary(selection, auto);
    }

    void setDecode(int decode) {
        trackSelectorFactory.setDecode(decode);
    }

    void preload(MediaItem mediaItem, long startPositionMs) {
        PreloadRequest request = new PreloadRequest(mediaItem, Math.max(0, startPositionMs));
        // 已在队列中：只是把它的优先级提到最前，不重复下载
        if (preloadRequests.remove(request)) {
            preloadRequests.add(0, request);
            return;
        }
        clearPreload();
        preloadRequests.add(request);
        preloadManager.add(request.mediaItem(), 0);
        preloadManager.invalidate();
    }

    /**
     * 批量预加载：一次提交多集（如短剧单集 < 3 分钟时预下 10 集）。
     *
     * <p>媒体源按顺序入队，播放器按队首优先级依次缓冲；最多保留 MAX_PRELOAD_ITEMS 集，
     * 超出部分丢弃，避免短剧连刷时无限占内存。</p>
     */
    void preloadBatch(java.util.List<MediaItem> mediaItems) {
        if (mediaItems == null || mediaItems.isEmpty()) return;
        clearPreload();
        java.util.List<MediaItem> toAdd = new java.util.ArrayList<>();
        for (MediaItem item : mediaItems) {
            if (preloadRequests.size() + toAdd.size() >= maxPreloadItems) break;
            PreloadRequest request = new PreloadRequest(item, 0);
            if (preloadRequests.contains(request)) continue;
            preloadRequests.add(request);
            toAdd.add(request.mediaItem());
        }
        if (toAdd.isEmpty()) return;
        // 批量一次提交：内部仅一次 invalidate，减少逐集通知开销；
        // rankingData 固定 0（无优先级差异，靠入队顺序即队首优先）。
        java.util.List<Integer> ranking = new java.util.ArrayList<>(java.util.Collections.nCopies(toAdd.size(), 0));
        preloadManager.addMediaItems(toAdd, ranking);
    }

    /** 当前预加载集数。 */
    int getPreloadCount() {
        return preloadRequests.size();
    }

    @Nullable
    MediaSource usePreloadedMediaSource(MediaItem mediaItem) {
        for (PreloadRequest request : preloadRequests) {
            if (mediaItem.equals(request.mediaItem())) {
                // 命中：该集从队列移除，其余集继续保留待用
                preloadRequests.remove(request);
                return preloadManager.getMediaSource(request.mediaItem());
            }
        }
        clearPreload();
        return null;
    }

    void clearPreload() {
        if (preloadRequests.isEmpty()) return;
        for (PreloadRequest request : preloadRequests) preloadManager.remove(request.mediaItem());
        preloadRequests.clear();
    }

    void release() {
        subtitles.release();
        preloadRequests.clear();
        preloadManager.release();
        player.release();
    }

    private boolean isPreloaded(MediaItem mediaItem) {
        for (PreloadRequest request : preloadRequests) if (mediaItem.equals(request.mediaItem())) return true;
        return false;
    }

    private long getPreloadStartPositionMs() {
        return preloadRequests.isEmpty() ? 0 : preloadRequests.get(0).startPositionMs();
    }

    private final class PreloadListener implements PreloadManagerListener {

        @Override
        public void onCompleted(@NonNull MediaItem mediaItem) {
            if (isPreloaded(mediaItem)) Log.d(TAG, "Preload completed");
        }

        @Override
        public void onError(PreloadException exception) {
            if (!isPreloaded(exception.mediaItem)) return;
            Log.w(TAG, "Preload failed", exception);
            clearPreload();
        }
    }

    private record PreloadRequest(MediaItem mediaItem, long startPositionMs) {
    }

    private static final class DecodeTrackSelectorFactory implements TrackSelector.Factory {

        private final List<DecodeTrackSelector> trackSelectors = new ArrayList<>(2);
        private final List<DualTextTrackSelector> dualSelectors = new ArrayList<>(2);
        private androidx.media3.common.TrackSelectionOverride secondary;
        private boolean automatic;
        private int decode;

        private DecodeTrackSelectorFactory(int decode) {
            this.decode = decode;
        }

        @NonNull
        @Override
        public synchronized TrackSelector createTrackSelector(@NonNull Context context) {
            DecodeTrackSelector trackSelector = ExoUtil.buildTrackSelector(decode);
            trackSelectors.add(trackSelector);
            DualTextTrackSelector dual = new DualTextTrackSelector(trackSelector);
            dual.select(secondary, automatic);
            dualSelectors.add(dual);
            return dual;
        }

        private synchronized void selectSecondary(androidx.media3.common.TrackSelectionOverride selection, boolean auto) {
            secondary = selection;
            automatic = auto;
            for (DualTextTrackSelector selector : dualSelectors) selector.select(selection, auto);
        }

        private synchronized void setDecode(int decode) {
            if (this.decode == decode) return;
            this.decode = decode;
            for (DecodeTrackSelector trackSelector : trackSelectors) ExoUtil.setDecodePreferences(trackSelector, decode);
        }
    }
}
