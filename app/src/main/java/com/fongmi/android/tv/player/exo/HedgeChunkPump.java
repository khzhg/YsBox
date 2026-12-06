package com.fongmi.android.tv.player.exo;

import java.io.IOException;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 移植自 Python 插件 LocalStreamProxy._pump 的健壮分块调度器。
 *
 * 核心能力（Java 版 MultiSegmentProxy 缺失的部分）：
 *  - 按全局 64KB 块对齐（跨 Range 请求块边界一致）
 *  - 共享任务队列 + 有界预读窗口（W × readahead）
 *  - 慢块对冲补拉（hedge after 1.5s，max 4 rescues，先到先用）
 *  - 播放器断连后继续补完当前预读窗口，供下次 Range 命中缓存
 *
 * 块缓存由外部 BlockCache 提供（本类只负责调度与按序输出）。
 */
final class HedgeChunkPump {
    interface BlockSource {
        /** 拉取 [start,end] 的精确字节；失败返回 null。 */
        byte[] fetch(long start, long end);
    }
    interface BlockCache {
        byte[] get(long globalBlockIndex);
        void put(long globalBlockIndex, byte[] data);
        void drop(long globalBlockIndex);
    }

    private static final long HEDGE_MS = 1500;      // 稳定阶段慢块 1.5s 触发补拉
    private long hedgeMs = HEDGE_MS;               // 首帧可覆盖为 400ms
    private static final int  MAX_RESCUE = 4;       // 最多 4 路补拉并发
    private static final int  READAHEAD = 8;        // 预读窗口倍数

    private final int block;
    private final int workers;
    private final ExecutorService pool;
    private final BlockSource source;
    private final BlockCache cache;
    private final AtomicBoolean stopAll = new AtomicBoolean(false);

    HedgeChunkPump(int workers, int block, ExecutorService pool, BlockSource source, BlockCache cache) {
        this.workers = Math.max(1, Math.min(128, workers));
        this.block = Math.max(32768, block);
        this.pool = pool;
        this.source = source;
        this.cache = cache;
    }

    void cancel() { stopAll.set(true); }
    /** 设置预读窗口块数（首帧用小窗口，避免断连后浪费带宽）。 */
    HedgeChunkPump prefetch(int blocks) { this.prefetchBlocks = Math.max(1, blocks); return this; }
    /** 慢块对冲触发时长（首帧用更短的值）。 */
    HedgeChunkPump hedge(long ms) { this.hedgeMs = Math.max(50, ms); return this; }
    private int prefetchBlocks = 0;
    /** 把 [start,end] 按块并发拉取，按序写入 out。 */
    void pump(long start, long end, long totalSize, OutputStream out) throws IOException {
        if (totalSize <= 0 || end < start) return;
        long firstBlock = start / block;
        long lastBlock = Math.min(end, totalSize - 1) / block;
        long nblocks = lastBlock - firstBlock + 1;
        if (nblocks <= 0) return;
        int prefetch = prefetchBlocks > 0 ? prefetchBlocks : workers * READAHEAD;

        final Object cond = new Object();
        final Map<Long, Task> active = new ConcurrentHashMap<>();
        // done 用普通 LinkedHashMap，全部访问都在 synchronized(cond) 内
        final Map<Long, Boolean> done = new LinkedHashMap<>();
        final long[] next = {0};       // 当前输出块（局部块号）
        final long[] claim = {0};      // 下一个待认领块（局部块号）
        final int[] rescues = {0};
        final boolean[] clientGone = {false};
        final boolean[] stopped = {false};

        // 有界预读：claim 不能领先 next 超过 prefetch
        class Tasks {
            /** 必须在 synchronized(cond) 内调用。 */
            long[] claimOne() {
                long now = System.currentTimeMillis();
                while (claim[0] < nblocks && claim[0] < next[0] + prefetch) {
                    long idx = claim[0]++;
                    long gidx = firstBlock + idx;
                    if (cache.get(gidx) != null) { done.put(idx, true); continue; }
                    active.put(idx, new Task(now, false));
                    return new long[]{idx, 0};
                }
                if (rescues[0] < MAX_RESCUE) {
                    long pick = -1;
                    for (Map.Entry<Long, Task> e : active.entrySet()) {
                        long idx = e.getKey();
                        Task t = e.getValue();
                        if (idx >= next[0] && !done.containsKey(idx) && !t.retried
                                && now - t.started >= hedgeMs) {
                            if (pick < 0 || idx < pick) pick = idx;
                        }
                    }
                    if (pick >= 0) {
                        Task t = active.get(pick);
                        t.retried = true;
                        t.running++;          // 补拉也是一次在途请求，必须计数
                        rescues[0]++;
                        return new long[]{pick, 1};
                    }
                }
                return null;
            }
        }
        final Tasks tasks = new Tasks();

        // 启动 worker
        int nWorker = (int) Math.min(workers, nblocks);
        for (int i = 0; i < nWorker; i++) {
            pool.execute(() -> {
                while (!stopAll.get()) {
                    long[] task = null;
                    synchronized (cond) {
                        while (!stopped[0]) {
                            task = tasks.claimOne();
                            if (task != null) break;
                            boolean allDone = active.isEmpty()
                                    && (claim[0] >= nblocks || (clientGone[0] && claim[0] >= next[0] + prefetch));
                            if (allDone) return;
                            try { cond.wait(200); } catch (InterruptedException e) { return; }
                        }
                        if (stopped[0] || task == null) return;
                    }
                    long idx = task[0];
                    boolean rescued = task[1] == 1;
                    long gidx = firstBlock + idx;
                    long bs = gidx * block;
                    long be = Math.min(totalSize - 1, bs + block - 1);
                    byte[] data = null;
                    try { data = source.fetch(bs, be); } catch (Throwable ignored) {}
                    if (data != null && data.length > 0) cache.put(gidx, data);
                    synchronized (cond) {
                        if (rescued) rescues[0] = Math.max(0, rescues[0] - 1);
                        Task t = active.get(idx);
                        if (data != null && !done.containsKey(idx)) {
                            done.put(idx, true);   // 原请求与补拉谁先到用谁
                            active.remove(idx);
                        } else if (t != null && !done.containsKey(idx)) {
                            t.running--;
                            if (t.running <= 0) { done.put(idx, false); active.remove(idx); }
                        }
                        cond.notifyAll();
                    }
                }
            });
        }

        // 按序输出
        final long t0 = System.currentTimeMillis();
        final int[] written = {0}, failed = {0};
        try {
            while (next[0] < nblocks && !stopAll.get()) {
                byte[] data;
                long writeOff, writeLen;
                long idx;
                synchronized (cond) {
                    while (next[0] < nblocks && !stopped[0]) {
                        data = cache.get(firstBlock + next[0]);
                        if (data != null || done.containsKey(next[0])) break;
                        try { cond.wait(300); } catch (InterruptedException e) { return; }
                    }
                    if (stopped[0] || next[0] >= nblocks) break;
                    idx = next[0];
                    data = cache.get(firstBlock + idx);
                    if (data == null) { failed[0]++; break; }   // 全部尝试失败，不写错位数据
                    next[0] = idx + 1;
                    written[0]++;
                    cond.notifyAll();

                    long blockStart = (firstBlock + idx) * block;
                    long outStart = Math.max(start, blockStart);
                    long outEnd = Math.min(end, blockStart + data.length - 1);
                    writeOff = outStart - blockStart;
                    writeLen = outEnd - outStart + 1;
                }
                // 移出 synchronized：写 socket 可能很慢，不能阻塞 worker 的状态通知
                if (writeLen > 0) {
                    out.write(data, (int) writeOff, (int) writeLen);
                    out.flush();
                }
                cache.drop(firstBlock + idx);
            }
        } finally {
            long ms = Math.max(1, System.currentTimeMillis() - t0);
            long mbps = written[0] * block * 1000L / ms / 1048576;
            MultiSegmentProxy.diag("分段统计: 写出 " + written[0] + "/" + nblocks + " 块, 失败 "
                    + failed[0] + " 块, 用时 " + ms + "ms, 约 " + mbps + " MB/s, workers=" + workers);
            synchronized (cond) {
                if (next[0] >= nblocks) stopped[0] = true;
                else { clientGone[0] = true; stopAll.set(true); }  // 断连立即停旧请求，不浪费带宽
                cond.notifyAll();
            }
        }
    }

    private static final class Task {
        final long started;
        int running = 1;
        boolean retried;
        Task(long started, boolean retried) { this.started = started; this.retried = retried; }
    }
}