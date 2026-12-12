package com.fongmi.android.tv.player.extractor.thunder;

import android.text.TextUtils;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.exception.ExtractException;

import java.io.File;
import java.util.Collections;
import java.util.List;

/**
 * 迅雷引擎工厂：运行时探测可用实现。
 * <p>
 * 探测顺序（优先级从高到低）：
 * <ol>
 *     <li>{@code RemoteThunderEngine} —— 插件 APK（AIDL），P2 阶段引入</li>
 *     <li>{@code LocalThunderEngine} —— 内置 aar native</li>
 *     <li>{@link Noop} —— 两者都不可用时的降级桩</li>
 * </ol>
 * 全部用类名反射加载，因此：
 * <ul>
 *     <li>P3 删除 aar 后，{@code LocalThunderEngine} 编译期不存在，反射会失败 —— 自动跳过</li>
 *     <li>插件相关类不存在时同理 —— 不影响主包编译</li>
 * </ul>
 * 宿主业务代码只调用 {@link #get()}，永远不感知具体实现。
 */
public final class ThunderEngines {

    private static final String CLS_REMOTE = "com.fongmi.android.tv.player.extractor.thunder.RemoteThunderEngine";
    private static final String CLS_LOCAL = "com.fongmi.android.tv.player.extractor.thunder.LocalThunderEngine";

    private static volatile ThunderEngine engine;

    private ThunderEngines() {
    }

    /** 获取当前可用引擎（永不返回 null，最差返回 Noop）。 */
    public static ThunderEngine get() {
        ThunderEngine current = engine;
        if (current != null && current.isAvailable()) return current;
        synchronized (ThunderEngines.class) {
            if (engine != null && engine.isAvailable()) return engine;
            engine = probe();
            return engine;
        }
    }

    /** 强制重新探测（插件安装/卸载后调用）。 */
    public static void refresh() {
        synchronized (ThunderEngines.class) {
            engine = null;
        }
    }

    private static ThunderEngine probe() {
        ThunderEngine remote = tryCreate(CLS_REMOTE);
        if (remote != null && remote.isAvailable()) return remote;
        ThunderEngine local = tryCreate(CLS_LOCAL);
        if (local != null && local.isAvailable()) return local;
        return new Noop(remote != null ? remote.unavailableReason() : null, local != null ? local.unavailableReason() : null);
    }

    private static ThunderEngine tryCreate(String className) {
        try {
            return (ThunderEngine) Class.forName(className).getDeclaredConstructor().newInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 降级桩：判定逻辑照常返回 true，但执行时给出明确提示。 */
    static final class Noop implements ThunderEngine {

        private final String remoteReason;
        private final String localReason;

        Noop(String remoteReason, String localReason) {
            this.remoteReason = remoteReason;
            this.localReason = localReason;
        }

        @Override
        public boolean isAvailable() {
            return false;
        }

        @Override
        public String unavailableReason() {
            if (!TextUtils.isEmpty(localReason) && !TextUtils.isEmpty(remoteReason)) return remoteReason + " / " + localReason;
            if (!TextUtils.isEmpty(remoteReason)) return remoteReason;
            return TextUtils.isEmpty(localReason) ? "迅雷引擎未安装" : localReason;
        }

        private String msg() {
            return "迅雷下载引擎未安装，无法播放磁力/电驴/种子链接。请安装迅雷插件后重试。";
        }

        @Override
        public String resolveSingle(String url, File savePath) throws Exception {
            throw new ExtractException(msg());
        }

        @Override
        public List<Episode> parseEpisodes(String url, File savePath) throws Exception {
            throw new ExtractException(msg());
        }

        @Override
        public String playTorrent(File torrent, File parent, String name, int index) throws Exception {
            throw new ExtractException(msg());
        }

        @Override
        public void stop() {
        }

        @Override
        public void release() {
        }
    }
}
