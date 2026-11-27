package com.fongmi.android.tv.player.exo;

import android.app.ActivityManager;
import android.content.Context;

import com.fongmi.android.tv.App;

/** 设备内存水位：低内存设备自动收紧多集预加载队列，防止内存+磁盘双重占满。 */
final class DeviceMemoryUtil {

    private DeviceMemoryUtil() {
    }

    /**
     * 按设备总内存自动决定预加载队列上限。
     *
     * <ul>
     *   <li>总内存 &lt; 2GB → 4 集（老设备，严格控制）；</li>
     *   <li>&lt; 4GB → 6 集；</li>
     *   <li>≥ 4GB → 10 集（默认）。</li>
     * </ul>
     */
    static int adaptivePreloadItemLimit() {
        try {
            ActivityManager am = (ActivityManager) App.get().getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return 10;
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            long totalMb = info.totalMem / (1024L * 1024L);
            if (totalMb < 2048L) return 4;
            if (totalMb < 4096L) return 6;
            return 10;
        } catch (Throwable e) {
            return 10;
        }
    }
}
