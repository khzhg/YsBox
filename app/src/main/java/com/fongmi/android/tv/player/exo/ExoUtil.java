package com.fongmi.android.tv.player.exo;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.decoder.ffmpeg.FfmpegVideoRenderer;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.LoadControl;
import androidx.media3.exoplayer.RenderersFactory;
import androidx.media3.exoplayer.analytics.PlayerId;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager;
import androidx.media3.exoplayer.trackselection.DecodeTrackSelector;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.util.EventLogger;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.BuildConfig;
import com.fongmi.android.tv.player.engine.PlayerEngine;
import com.fongmi.android.tv.player.track.LangUtil;
import com.fongmi.android.tv.setting.DecodeSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.SpeedSetting;
import com.fongmi.android.tv.setting.SubtitleSetting;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

public class ExoUtil {

    public static ExoPlayer buildPlayer(Player.Listener listener, DefaultPreloadManager.Builder preloadManagerBuilder) {
        ExoPlayer.Builder playerBuilder = new ExoPlayer.Builder(App.get()).setSkipSilenceEnabled(SpeedSetting.isSkipSilence());
        ExoPlayer player = preloadManagerBuilder.buildExoPlayer(playerBuilder);
        if (BuildConfig.DEBUG) player.addAnalyticsListener(new EventLogger());
        player.setAudioAttributes(AudioAttributes.DEFAULT, true);
        player.setHandleAudioBecomingNoisy(true);
        player.setPlayWhenReady(true);
        player.addListener(listener);
        return player;
    }

    public static String getMimeType(int errorCode) {
        if (errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED || errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED || errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED) return MimeTypes.APPLICATION_M3U8;
        if (errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED || errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED) return MimeTypes.APPLICATION_OCTET_STREAM;
        return null;
    }

    static LoadControl buildLoadControl(int maxPreloadBufferBytes) {
        int buffer = PlayerSetting.getBuffer();
        // 该 media3 fork 的 DEFAULT_MIN/MAX_BUFFER_MS 都是 50000ms（50 秒），原先直接乘
        // buffer(1~10) 会让它缓存到 50~500 秒才停，带宽/内存被预加载占满，拖动时反而在等
        // 旧缓冲释放，表现为「起播慢、拖动卡」。这里改成合理区间，并按实测带宽自适应。
        //  - 用 AdaptiveBufferPolicy 收敛 min/max：强网保留用户倍数，弱网压缩上限
        //  - 起播阈值 250ms / 重缓冲 400ms：点播和拖动几乎立即开画（秒播/秒拖核心）
        //  - 本地播放阈值单独设小，本地文件不做无谓等待
        AdaptiveBufferPolicy.Durations durations = AdaptiveBufferPolicy.resolve(buffer, currentBandwidthBps());
        return new DefaultLoadControl.Builder()
                .setBufferDurationsMsForStreaming(durations.minBufferMs(), durations.maxBufferMs(), durations.playbackMs(), durations.rebufferMs())
                .setBufferDurationsMsForLocalPlayback(Math.min(1000, durations.minBufferMs()), Math.max(10000, durations.maxBufferMs()), 100, 150)
                .setPlayerTargetBufferBytes(PlayerId.PRELOAD.name, maxPreloadBufferBytes)
                .build();
    }

    /**
     * 估算当前网络下行带宽（bps），用于自适应缓冲。
     *
     * <p>用 NetworkCapabilities.getLinkDownstreamBandwidthKbps() 拿系统侧下行带宽估算；
     * 拿不到时回退 0，交给策略用中性区间，绝不让异常冒到播放构造。
     */
    static long currentBandwidthBps() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                    App.get().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return 0;
            android.net.Network network = cm.getActiveNetwork();
            if (network == null) return 0;
            android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps == null) return 0;
            int kbps = caps.getLinkDownstreamBandwidthKbps();
            if (kbps <= 0) return 0;
            return kbps * 1000L;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static Map<String, String> extractHeaders(MediaItem item) {
        Bundle extras = item.requestMetadata.extras;
        if (extras == null) return new HashMap<>();
        return extras.keySet().stream().filter(key -> extras.getString(key) != null).collect(Collectors.toMap(key -> key, extras::getString));
    }

    static DecodeTrackSelector buildTrackSelector(int decode) {
        DecodeTrackSelector trackSelector = new DecodeTrackSelector(App.get());
        DefaultTrackSelector.Parameters.Builder builder = trackSelector.buildUponParameters();
        if (DecodeSetting.isPreferAAC()) builder.setPreferredAudioMimeType(MimeTypes.AUDIO_AAC);
        if (SubtitleSetting.isAutoMatch()) builder.setPreferredTextLanguages(LangUtil.getPreferredTextLanguages());
        builder.setTunnelingEnabled(DecodeSetting.isTunnelingEnabled());
        builder.setForceHighestSupportedBitrate(true);
        trackSelector.setParameters(builder.build());
        setDecodePreferences(trackSelector, decode);
        return trackSelector;
    }

    static void setDecodePreferences(DecodeTrackSelector trackSelector, int decode) {
        int audioDecode = isAudioSoftwareDecode(decode) ? PlayerEngine.SOFT : PlayerEngine.HARD;
        int videoDecode = isVideoSoftwareDecode(decode) ? PlayerEngine.SOFT : PlayerEngine.HARD;
        trackSelector.setRendererDecodePreferences(audioDecode, videoDecode);
    }

    private static boolean isAudioSoftwareDecode(int decode) {
        return decode == PlayerEngine.SOFT && DecodeSetting.isAudioPrefer();
    }

    private static boolean isVideoSoftwareDecode(int decode) {
        return decode == PlayerEngine.SOFT && DecodeSetting.isVideoPrefer();
    }

    static RenderersFactory buildRenderersFactory() {
        return buildRenderersFactory(null);
    }

    static RenderersFactory buildRenderersFactory(AudioProcessor audioProcessor) {
        return buildRenderersFactory(audioProcessor, null);
    }

    static RenderersFactory buildRenderersFactory(AudioProcessor audioProcessor, androidx.media3.exoplayer.text.TextOutput secondary) {
        DefaultRenderersFactory factory = new DefaultRenderersFactory(App.get()) {
            @Override
            protected void buildVideoRenderers(Context context, int extensionRendererMode, androidx.media3.exoplayer.mediacodec.MediaCodecSelector mediaCodecSelector, boolean enableDecoderFallback, android.os.Handler eventHandler, androidx.media3.exoplayer.video.VideoRendererEventListener eventListener, long allowedVideoJoiningDurationMs, java.util.ArrayList<androidx.media3.exoplayer.Renderer> out) {
                super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, allowedVideoJoiningDurationMs, out);
                try {
                    int threads = Math.max(1, Runtime.getRuntime().availableProcessors() - 2);
                    out.add(0, new FfmpegVideoRenderer(context, allowedVideoJoiningDurationMs, eventHandler, eventListener, threads));
                } catch (Throwable e) {
                    android.util.Log.d("ExoUtil", "FfmpegVideoRenderer unavailable: " + e);
                }
            }
            @Override
            protected void buildTextRenderers(Context context, androidx.media3.exoplayer.text.TextOutput output,
                                              android.os.Looper looper, int mode, java.util.ArrayList<androidx.media3.exoplayer.Renderer> out) {
                var primary = new androidx.media3.exoplayer.text.TextRenderer(output, looper);
                primary.experimentalSetLegacyDecodingEnabled(true);
                out.add(primary);
                if (secondary != null) {
                    var second = new androidx.media3.exoplayer.text.TextRenderer(secondary, looper);
                    second.experimentalSetLegacyDecodingEnabled(true);
                    out.add(second);
                }
            }

            @Override
            protected AudioSink buildAudioSink(@NonNull Context context, boolean enableFloatOutput, boolean enableAudioOutputPlaybackParams) {
                return ExoUtil.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams, audioProcessor);
            }
        };
        return factory.setEnableDecoderFallback(true).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON);
    }

    private static AudioSink buildAudioSink(Context context, boolean enableFloatOutput, boolean enableAudioOutputPlaybackParams, AudioProcessor audioProcessor) {
        DefaultAudioSink.Builder builder = new DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput).setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams);
        if (!DecodeSetting.isAudioPassThrough()) builder.setAudioOutputProvider(new AudioTrackAudioOutputProvider.Builder(null).build());
        if (audioProcessor != null) builder.setAudioProcessors(new AudioProcessor[]{audioProcessor});
        return builder.build();
    }
}
