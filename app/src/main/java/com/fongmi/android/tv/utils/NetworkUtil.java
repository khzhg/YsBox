package com.fongmi.android.tv.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import com.fongmi.android.tv.App;

/** 网络状态工具：短剧批量预加载前判断是否免费网络（WiFi / 有线），避免烧流量。 */
public final class NetworkUtil {

    private NetworkUtil() {
    }

    /** 当前是否在免费网络（WiFi / 有线 / 局域网），流量计费（移动数据）返回 false。 */
    public static boolean isUnmetered() {
        try {
            ConnectivityManager cm = (ConnectivityManager) App.get().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network network = cm.getActiveNetwork();
            if (network == null) return true;
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps == null) return true;
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return true;
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) return true;
            // VPN / 其它透传，交给系统计费标记判断
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        } catch (Throwable e) {
            return true; // 拿不到网络状态时不拦，走默认（保守可取 true 放行）
        }
    }
}
