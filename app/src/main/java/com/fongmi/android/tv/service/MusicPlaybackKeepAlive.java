package com.fongmi.android.tv.service;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.fongmi.android.tv.R;

/**
 * 音乐悬浮球前台保活服务。
 *
 * <p>悬浮球自带的 ExoPlayer 是独立实例，不属于 PlaybackService，
 * 不受媒体前台服务保护；App 退到后台或进程将回收时这一路声音会被系统掐断。
 * 本服务把「悬浮球正在播放」这件事升级成前台服务，持有 mediaPlayback 类型，
 * 从而在后台稳定继续播放。</p>
 *
 * <p>用法：悬浮球开始播放时 {@link #start(Context, String, String, boolean)}，
 * 暂停/停止时 {@link #stop(Context)}。</p>
 */
public class MusicPlaybackKeepAlive extends Service {

    public static final int NID = 0x1a70;
    private static final String CHANNEL = "music_bubble";
    private static final String ACTION_START = "com.fongmi.android.tv.MUSIC_BUBBLE_START";
    private static final String ACTION_STOP = "com.fongmi.android.tv.MUSIC_BUBBLE_STOP";

    private static final String EXTRA_TITLE = "title";
    private static final String EXTRA_ARTIST = "artist";
    private static final String EXTRA_PLAYING = "playing";

    /** 播放期间持有，避免深度睡眠把音频线程挂起导致断流。 */
    private android.os.PowerManager.WakeLock wakeLock;

    private void acquireWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) return;
            android.os.PowerManager pm =
                    (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK,
                    "Ys:MusicBubblePlayback");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        wakeLock = null;
    }

    @Override
    public void onDestroy() {
        releaseWakeLock();
        super.onDestroy();
    }

    /** 开始/刷新前台保活。playing=false 时只更新通知文案，不撤销前台。 */
    public static void start(Context ctx, String title, String artist, boolean playing) {
        if (ctx == null) return;
        Context c = ctx.getApplicationContext();
        Intent i = new Intent(c, MusicPlaybackKeepAlive.class);
        i.setAction(ACTION_START);
        i.putExtra(EXTRA_TITLE, title == null ? "" : title);
        i.putExtra(EXTRA_ARTIST, artist == null ? "" : artist);
        i.putExtra(EXTRA_PLAYING, playing);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable e) {
            android.util.Log.e("MusicKeepAlive", "start failed", e);
        }
    }

    /** 结束保活（悬浮球关闭 / 播放器释放 / 手动暂停退出）。 */
    public static void stop(Context ctx) {
        if (ctx == null) return;
        Context c = ctx.getApplicationContext();
        try {
            c.stopService(new Intent(c, MusicPlaybackKeepAlive.class));
        } catch (Throwable e) {
            android.util.Log.e("MusicKeepAlive", "stop failed", e);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        String title = intent == null ? "" : safe(intent.getStringExtra(EXTRA_TITLE));
        String artist = intent == null ? "" : safe(intent.getStringExtra(EXTRA_ARTIST));
        boolean playing = intent == null || intent.getBooleanExtra(EXTRA_PLAYING, true);
        ensureChannel(this);
        startForeground(NID, buildNotification(this, title, artist, playing));
        if (playing) acquireWakeLock();
        else releaseWakeLock();
        return START_STICKY;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static Notification buildNotification(Context c, String title, String artist, boolean playing) {
        Intent open = new Intent(c, com.fongmi.android.tv.ui.activity.MusicPlayerActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String text = artist.isEmpty() ? c.getString(R.string.music_bubble_keepalive_text)
                : artist;
        return new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title.isEmpty() ? c.getString(R.string.music_bubble_keepalive_title) : title)
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private static void ensureChannel(Context c) {
        try {
            NotificationManagerCompat mgr = NotificationManagerCompat.from(c);
            mgr.createNotificationChannel(new NotificationChannelCompat.Builder(CHANNEL,
                    NotificationManager.IMPORTANCE_LOW)
                    .setName(c.getString(R.string.music_bubble_keepalive_channel))
                    .setShowBadge(false)
                    .build());
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }
}
