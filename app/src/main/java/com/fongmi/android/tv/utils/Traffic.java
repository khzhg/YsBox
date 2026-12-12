package com.fongmi.android.tv.utils;
import android.net.TrafficStats;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import com.fongmi.android.tv.App;

import java.text.DecimalFormat;
public class Traffic {
    private static final DecimalFormat format = new DecimalFormat("#.0");
    private static final int UID = App.get().getApplicationInfo().uid;
    private static final String UNIT_KB = " KB/s";
    private static final String UNIT_MB = " MB/s";
    private static long lastTotalRxBytes;
    private static long lastTimeStamp;
    public static void setSpeed(TextView view) {
        if (TrafficStats.getUidRxBytes(UID) == TrafficStats.UNSUPPORTED) return;
        view.setVisibility(View.VISIBLE);
        view.setText(getSpeed());
    }
    private static String getSpeed() {
        long now = SystemClock.elapsedRealtime();
        long bytes = TrafficStats.getUidRxBytes(UID) / 1024;
        long elapsed = Math.max(now - lastTimeStamp, 1);
        // 分母至少 500ms：避免 showProgress 首帧(距 reset <1ms)算出 0 或虚高尖峰
        if (elapsed < 500) elapsed = 500;
        long speed = (bytes - lastTotalRxBytes) * 1000 / elapsed;
        lastTimeStamp = now;
        lastTotalRxBytes = bytes;
        return speed < 1000 ? speed + UNIT_KB : format.format(speed / 1024f) + UNIT_MB;
    }
    public static void reset() {
        // 旧版把 last 清零，导致首帧分母=绝对时间戳(~1.7e12ms)，算出假 0 KB/s。
        // 改为记录当前基准；分母在 getSpeed 中保证 >=500ms。
        lastTotalRxBytes = TrafficStats.getUidRxBytes(UID) / 1024;
        lastTimeStamp = SystemClock.elapsedRealtime();
    }
}
