package com.fongmi.android.tv.utils;

import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;

/** 接入系统/蓝牙耳机媒体按键（播放/暂停由 MediaSession 自动转发给 player）。 */
public class MusicMediaKeys {
    private MediaSession session;

    public MusicMediaKeys(android.content.Context c, ExoPlayer player) {
        // 必须设唯一 id：默认的空 id 会与 PlaybackService 的 session 冲突
        // （Android 15 上抛 IllegalStateException: Session ID must be unique. ID=）
        try { session = new MediaSession.Builder(c, player).setId(c.getPackageName() + ".music_keys").build(); }
        catch (Throwable ignored) { session = null; }
    }

    /** 元数据由 player 的 MediaItem 提供，这里保留空实现以兼容调用点 */
    public void setMetadata(String title, String artist) { }

    public void release() { if (session != null) { try { session.release(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } session = null; } }
}
