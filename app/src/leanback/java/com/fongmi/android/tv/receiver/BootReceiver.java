package com.fongmi.android.tv.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;

import androidx.annotation.NonNull;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.config.LiveConfig;

public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !isBootAction(intent.getAction())) return;
        // 开机即拉起 php 运行环境：不再等网络回调，识别到 php 源就立即启动。
        try {
            com.fongmi.android.tv.ui.lab.LabAutoStart.ensurePhpForSites(context.getApplicationContext());
        } catch (Throwable ignored) {
        }
        registerCallback();
    }

    private boolean isBootAction(String action) {
        return Intent.ACTION_BOOT_COMPLETED.equals(action) || "android.intent.action.QUICKBOOT_POWERON".equals(action);
    }

    private void registerCallback() {
        ((ConnectivityManager) App.get().getSystemService(Context.CONNECTIVITY_SERVICE)).registerDefaultNetworkCallback(new Callback());
    }

    static class Callback extends ConnectivityManager.NetworkCallback {

        @Override
        public void onAvailable(@NonNull Network network) {
            doJob();
        }

        @Override
        public void onLost(@NonNull Network network) {
        }

        private void doJob() {
            LiveConfig.get().init().load();
            // 开机后完整恢复实验室：进程恢复 + auto_install 安装 + auto_execute 启动（含 php 轻量服务器）
            try {
                com.fongmi.android.tv.ui.lab.LabAutoStart.start(App.get());
            } catch (Throwable ignored) {
            }
            // php 站点探测仍单独保留（启动 php 运行时）
            try {
                com.fongmi.android.tv.ui.lab.LabAutoStart.ensurePhpForSites(App.get());
            } catch (Throwable ignored) {
            }
            ((ConnectivityManager) App.get().getSystemService(Context.CONNECTIVITY_SERVICE)).unregisterNetworkCallback(this);
        }
    }
}
