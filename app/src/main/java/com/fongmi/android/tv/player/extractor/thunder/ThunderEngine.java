package com.fongmi.android.tv.player.extractor.thunder;

import com.fongmi.android.tv.bean.Episode;

import java.io.File;
import java.util.List;

/**
 * 迅雷下载引擎抽象。
 * <p>
 * 宿主（app）只依赖此接口，不直接引用 {@code com.xunlei.*}。
 * 具体实现有两种：
 * <ul>
 *     <li>{@link LocalThunderEngine} —— 内置 native（依赖 app/libs/thunder-release.aar）</li>
 *     <li>RemoteThunderEngine —— 跨进程 AIDL，插件 APK 承载 native（P2 阶段实现）</li>
 * </ul>
 * 由 {@link ThunderEngines} 在运行时探测选择，因此拆包 / 装插件无需改业务代码。
 */
public interface ThunderEngine {

    /** 引擎是否可用（插件已安装且服务已连接 / 内置 so 已加载成功）。 */
    boolean isAvailable();

    /** 不可用时给用户看的原因，可用时返回 null。 */
    String unavailableReason();

    /**
     * 解析单个直链任务（thunder:// / ed2k://），返回本地代理播放地址。
     *
     * @param url      原始链接
     * @param savePath 下载保存目录
     */
    String resolveSingle(String url, File savePath) throws Exception;

    /**
     * 解析磁力 / 种子，返回可选剧集列表。
     * 实现方需自行完成「创建任务 - 等待元数据 - 读种子信息 - 停任务」全流程。
     *
     * @param url      磁力链接、thunder:// 或本地 .torrent 路径（可能带 ;index= 等后缀）
     * @param savePath 下载保存目录
     */
    List<Episode> parseEpisodes(String url, File savePath) throws Exception;

    /**
     * 从已下载/正在下载的种子里挑选第 index 个子文件边下边播。
     *
     * @param torrent  种子文件
     * @param parent   种子所在父目录（保存目录）
     * @param name     目标文件名
     * @param index    子文件索引
     */
    String playTorrent(File torrent, File parent, String name, int index) throws Exception;

    /** 停止当前任务（释放但不注销引擎，供切集复用）。 */
    void stop();

    /** 完全释放引擎资源。 */
    void release();
}
