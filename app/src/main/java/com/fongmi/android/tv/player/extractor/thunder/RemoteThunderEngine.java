package com.fongmi.android.tv.player.extractor.thunder;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;

import androidx.annotation.Nullable;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.exception.ExtractException;
import com.ysbox.thunder.IThunderService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 跨进程迅雷引擎：通过 AIDL 调用独立插件 APK（com.ysbox.thunder）。
 * <p>
 * 生命周期：首次 {@link #isAvailable()} 时尝试 bindService，成功后缓存 binder；
 * 插件未安装 / 签名不一致 / ABI 不匹配时 bind 失败，本类报不可用，
 * 由 {@link ThunderEngines} 自动回退到 Local 或 Noop。
 */
public class RemoteThunderEngine implements ThunderEngine {

    static final String PLUGIN_PKG = "com.ysbox.thunder";
    static final String PLUGIN_CLS = "com.ysbox.thunder.ThunderService";

    private static final long BIND_TIMEOUT_MS = 3000;

    private volatile IThunderService service;
    private volatile Boolean installed;
    private volatile String reason;

    // ---------------------------------------------------------------- 绑定

    @Nullable
    private IThunderService service() {
        IThunderService s = service;
        if (s != null) return s;
        synchronized (this) {
            if (service != null) return service;
            bindBlocking();
            return service;
        }
    }

    private void bindBlocking() {
        Context ctx = App.get();
        if (ctx == null) {
            reason = "宿主 Context 未就绪";
            return;
        }
        Intent intent = new Intent().setComponent(new ComponentName(PLUGIN_PKG, PLUGIN_CLS));
        CountDownLatch latch = new CountDownLatch(1);
        ServiceConnection conn = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder binder) {
                IThunderService s = IThunderService.Stub.asInterface(binder);
                try {
                    if (s.getProtocolVersion() < 1) {
                        reason = "插件协议版本不兼容";
                    } else if (!s.isReady()) {
                        reason = "插件 native 不可用：" + s.getUnavailableReason();
                    } else {
                        service = s;
                        reason = null;
                    }
                } catch (Throwable e) {
                    reason = "插件握手失败：" + e.getMessage();
                } finally {
                    latch.countDown();
                }
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                service = null;
            }
        };
        try {
            boolean ok = ctx.bindService(intent, conn, Context.BIND_AUTO_CREATE);
            if (!ok) {
                reason = "bindService 返回 false（插件 ABI 不匹配？）";
                return;
            }
            // 绑定成功但握手超时：不阻塞主线程太久，降级处理
            if (!latch.await(BIND_TIMEOUT_MS, TimeUnit.MILLISECONDS) && reason == null) {
                reason = "插件响应超时";
            }
        } catch (SecurityException e) {
            // 典型：插件非官方签名，permission 拒绝
            reason = "插件签名不匹配，拒绝连接";
        } catch (Throwable e) {
            reason = "绑定插件异常：" + e.getMessage();
        }
    }

    @Override
    public boolean isAvailable() {
        return service() != null;
    }

    @Override
    public String unavailableReason() {
        if (service() != null) return null;
        if (reason != null) return reason;
        // 未安装时给出更友好的提示
        if (isInstalled() == Boolean.FALSE) return "未安装迅雷插件";
        return "插件不可用";
    }

    private boolean isInstalled() {
        if (installed != null) return installed;
        Context ctx = App.get();
        if (ctx == null) return false;
        try {
            ctx.getPackageManager().getPackageInfo(PLUGIN_PKG, 0);
            installed = true;
        } catch (PackageManager.NameNotFoundException e) {
            installed = false;
        }
        return installed;
    }

    // ---------------------------------------------------------------- 业务

    private IThunderService require() throws Exception {
        IThunderService s = service();
        if (s == null) throw new ExtractException(unavailableReason());
        return s;
    }

    @Override
    public String resolveSingle(String url, File savePath) throws Exception {
        String playUrl = require().resolveSingle(url, savePath.getAbsolutePath());
        if (playUrl == null || playUrl.isEmpty()) throw new ExtractException("迅雷插件解析失败");
        return playUrl;
    }

    @Override
    public List<Episode> parseEpisodes(String url, File savePath) throws Exception {
        String json = require().parseEpisodes(url, savePath.getAbsolutePath());
        List<Episode> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String name = o.optString("name", "");
            String size = o.optString("size", "");
            String link = o.optString("url", "");
            out.add(size.isEmpty() ? Episode.create(name, link) : Episode.create(name, size, link));
        }
        return out;
    }

    @Override
    public String playTorrent(File torrent, File parent, String name, int index) throws Exception {
        String playUrl = require().playTorrent(torrent.getAbsolutePath(), parent.getAbsolutePath(), name, index);
        if (playUrl == null || playUrl.isEmpty()) throw new ExtractException("迅雷插件播放种子失败");
        return playUrl;
    }

    @Override
    public void stop() {
        IThunderService s = service;
        if (s == null) return;
        try {
            s.stop();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void release() {
        IThunderService s = service;
        if (s == null) return;
        try {
            s.release();
        } catch (Throwable ignored) {
        }
    }
}
