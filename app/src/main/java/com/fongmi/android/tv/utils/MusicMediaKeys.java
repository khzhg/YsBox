package com.fongmi.android.tv.utils;

import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;

/** 接入系统/蓝牙耳机媒体按键（播放/暂停由 MediaSession 自动转发给 player）。 */
public class MusicMediaKeys {
    private MediaSession session;

    public MusicMediaKeys(android.content.Context c, ExoPlayer player) {
        try { session = new MediaSession.Builder(c, player).build(); }
        catch (Throwable ignored) { session = null; }
    }

    /** 元数据由 player 的 MediaItem 提供，这里保留空实现以兼容调用点 */
    public void setMetadata(String title, String artist) { }

    public void release() { if (session != null) { try { session.release(); } catch (Throwable ignored) {} session = null; } }
}
