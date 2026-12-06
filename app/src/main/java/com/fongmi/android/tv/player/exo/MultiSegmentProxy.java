package com.fongmi.android.tv.player.exo;

import android.text.TextUtils;

import com.fongmi.android.tv.player.media.MediaItemFactory;
import com.fongmi.android.tv.utils.HandoffLog;
import com.github.catvod.net.OkHttp;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.Dispatcher;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 多线程分块流式代理（已移植 Python LocalStreamProxy 的调度算法）。
 *
 * 本地 HTTP 服务；把播放器的每个 Range 请求切成 64KB 全局对齐块，N 线程并行下载，
 * 慢块 1.5s 自动对冲补拉（先到先用），跨 Range 保留未消费预读块（64MB）。
 * 不落整文件到磁盘，支持任意大小（含 20GB+）视频；任一块失败自动源站直连该块，保证能播。
 */
public final class MultiSegmentProxy implements Closeable {
    private static final String TAG = "MultiSegProxy";
    private static final int MIN_CHUNK = 64 * 1024;          // 首帧固定 64KB（对齐 Python LocalStreamProxy.block）
    private static final int MAX_CHUNK = 10 * 1024 * 1024;   // 超大文件允许最大 10MB（上限，不默认）
    private static final long GB = 1024L * 1024L * 1024L;
    /** 稳定阶段单次 Range 最多展开的块数；避免播放器请求整片时一次展开几万块。 */
    private static final int MAX_BLOCKS_PER_REQUEST = 2048;
    /** 首帧阶段单次请求最多 64 块（4MB）；播放器吃几块就断连，窗口必须小。 */
    private static final int FIRST_MAX_BLOCKS = 64;
    /** 首帧预读窗口 12 块（约 768KB），够解码且断连浪费小。 */
    private static final int FIRST_PREFETCH = 12;
    /** 首帧突发线程：不依赖用户设置的 10 线程，固定 32 路抢前 12 块。 */
    private static final int FIRST_THREADS = 32;
    private final String sourceUrl;
    private final Map<String, String> headers;
    private volatile ExecutorService downloadPool;
    private final ExecutorService firstPool;
    private final ExecutorService clientPool;
    /** 专用高并发 client：OkHttp.player() 默认 maxRequestsPerHost=5，会把 N 线程压到 5 路，
     *  这正是"多线程启动了但速度不变"的根因。这里放开到 128 并放大连接池。 */
    private final OkHttpClient fetchClient;
    /** DNS 失败只记一次日志，避免 87 个块同时刷屏。 */
    private final AtomicBoolean dnsFailLogged = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    /** 跨 Range 请求保留的未消费预读块（最多 64MB），供拖动/续播命中。 */
    private final ConcurrentHashMap<Long, byte[]> blockCache = new ConcurrentHashMap<>();
    private final Object cacheLock = new Object();
    private long cacheBytes = 0;
    private static final long CACHE_MAX = 64L * 1024 * 1024;
    private volatile HedgeChunkPump activePump;

    private ServerSocket serverSocket;
    private int port = -1;
    private long contentLength = -1;
    private String contentType = "video/mp4";
    /** 上游伪装头长度：播放器看到的 logical 0 = 上游 shift。 */
    private int shift = 0;
    private int threads = 1;
    private int chunk = MIN_CHUNK;
    private int fastChunk = MIN_CHUNK;   // 稳定播放阶段的大 block
    private volatile boolean firstRangeServed = false;
    private MultiSegmentProxy(String url, Map<String, String> headers, int threads) {
        this.sourceUrl = url;
        this.headers = headers;
        this.threads = Math.max(2, Math.min(128, threads));
        this.downloadPool = Executors.newFixedThreadPool(this.threads);
        this.firstPool = Executors.newFixedThreadPool(FIRST_THREADS);
        this.clientPool = Executors.newCachedThreadPool();
        // 在 player client 基础上派生，保留代理/超时等配置，仅放开并发闸门。
        int maxConns = Math.max(64, Math.max(this.threads + 16, FIRST_THREADS + 16));
        okhttp3.Dispatcher disp = new okhttp3.Dispatcher();
        disp.setMaxRequests(maxConns);
        disp.setMaxRequestsPerHost(maxConns);
        this.fetchClient = OkHttp.player().newBuilder()
                .dispatcher(disp)
                .connectionPool(new okhttp3.ConnectionPool(maxConns, 10, TimeUnit.SECONDS))
                .build();
    }

    /** 返回 null = 不支持并发，调用方直接用原始链接播放。 */
    public static MultiSegmentProxy create(String url, Map<String, String> headers, int threads) {
        if (threads <= 0 || TextUtils.isEmpty(url)) return null;
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null;
        String lower = url.toLowerCase(Locale.US).split("\\?", 2)[0];
        if (lower.endsWith(".m3u8") || lower.endsWith(".mpd") || lower.contains("/live/")) return null;
        // create() 由调用方在主线程调用，所有网络探测必须在后台线程执行，
        // 否则 NetworkOnMainThreadException（曾导致全部回退原链接、多线程完全失效）。
        final MultiSegmentProxy[] result = new MultiSegmentProxy[1];
        final CountDownLatch done = new CountDownLatch(1);
        new Thread(() -> {
            MultiSegmentProxy p = null;
            try {
                // 一次小 Range 请求完成：长度探测 + 容器嗅探 + 首块预取，替代串行 probe/sniff/预检。
                ProbeHead head = probeHead(url, headers);
                if (head == null || head.length <= MIN_CHUNK) {
                    diag("不支持并发，用原链接");
                    return;
                }
                p = new MultiSegmentProxy(url, headers, threads);
                // 首开一律 64KB 小块，先保证首帧；大 block 只在稳定后由 streamChunks 动态启用。
                p.chunk = MIN_CHUNK;
                p.fastChunk = chooseChunk(head.length);
                if (head.shift > 0) diag("检测到伪装头: shift=" + head.shift + " 字节, 真实类型=" + head.type);
                p.shift = head.shift;
                p.contentLength = head.length - head.shift;
                p.contentType = head.type;
                p.start();
                diag("========== 本地代理已启动 ==========");
                diag("代理播放地址: " + p.getProxyUrl());
                diag("原始播放链接: " + url);
                diag("监听地址: 127.0.0.1:" + p.port);
                diag("并发线程数: " + p.threads);
                diag("文件总大小: " + head.length + " 字节 / " + (head.length / 1048576) + "MB");
                diag("内容类型: " + head.type);
                diag("首开分块: " + (p.chunk / 1024) + "KB, 稳定分块: " + (p.fastChunk / 1024) + "KB");
                diag("请求头数量: " + (headers == null ? 0 : headers.size()));
                if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) {
                    String v = e.getValue() == null ? "null" : e.getValue();
                    diag("  头[" + e.getKey() + "]: " + (v.length() > 80 ? v.substring(0, 80) + "..." : v));
                }
                diag("====================================");
                result[0] = p;
            } catch (Throwable e) {
                diag("启动失败，用原链接: " + e);
                if (p != null) p.close();
            } finally {
                done.countDown();
            }
        }, "MultiSeg-Create").start();
        try { done.await(12, TimeUnit.SECONDS); } catch (Throwable ignored) {}
        return result[0];
    }

    /** 合并探测：一次 512B Range 拿总长度和容器类型，替代串行 probe/sniff；首块交给首帧池抢。 */
    private static ProbeHead probeHead(String url, Map<String, String> headers) {
        long t0 = System.currentTimeMillis();
        try {
            Request.Builder b = new Request.Builder().url(url).header("Range", "bytes=0-511");
            applyHeaders(b, headers);
            try (Response r = OkHttp.player().newCall(b.build()).execute()) {
                String cr = r.header("Content-Range");
                if (r.code() != 206 || TextUtils.isEmpty(cr) || !cr.contains("/")) {
                    diag("合并探测失败: code=" + r.code() + " cr=" + cr);
                    return null;
                }
                long len = parseLong(cr.substring(cr.lastIndexOf('/') + 1).trim(), -1);
                if (len <= MIN_CHUNK) { diag("文件太小不支持并发: " + len); return null; }
                if (!cr.toLowerCase(Locale.US).startsWith("bytes 0-")) {
                    diag("合并探测偏移异常: " + cr);
                    return null;
                }
                if (r.body() == null) return null;
                InputStream is = r.body().byteStream();
                byte[] head = new byte[512];
                int off = 0;
                while (off < 512) {
                    int n = is.read(head, off, 512 - off);
                    if (n < 0) break;
                    off += n;
                }
                if (off < 12) { diag("合并探测头部过短: " + off); return null; }
                byte[] data = off == 512 ? head : java.util.Arrays.copyOf(head, off);
                ProbeHead ph = new ProbeHead();
                ph.length = len;
                int shift = 0, typeIdx = 0;
                int ebml = indexOf(data, new byte[]{0x1a, (byte) 0x45, (byte) 0xdf, (byte) 0xa3}, 0, 48);
                int ftyp = indexOf(data, "ftyp".getBytes(StandardCharsets.US_ASCII), 0, 48);
                if (ftyp >= 4) {
                    long box = ((long) (data[ftyp - 4] & 0xff) << 24) | ((data[ftyp - 3] & 0xff) << 16)
                            | ((data[ftyp - 2] & 0xff) << 8) | (data[ftyp - 1] & 0xff);
                    if (!(box >= 8 && box <= 64)) ftyp = -1;
                }
                if (ebml >= 0 && (ftyp < 4 || ebml <= ftyp - 4)) { shift = ebml; typeIdx = 1; }
                else if (ftyp >= 4) {
                    shift = ftyp - 4;
                    boolean qt = ftyp + 8 <= data.length && data[ftyp + 4] == 'q' && data[ftyp + 5] == 't';
                    typeIdx = qt ? 2 : 3;
                } else if (data[0] == 'F' && data[1] == 'L' && data[2] == 'V') typeIdx = 4;
                else if (data.length >= 377 && data[0] == 0x47 && data[188] == 0x47 && data[376] == 0x47) typeIdx = 5;
                else if ((data[0] == 'I' && data[1] == 'D' && data[2] == '3')
                        || (data[0] == (byte) 0xff && (data[1] == (byte) 0xfb || data[1] == (byte) 0xf3 || data[1] == (byte) 0xf2))) typeIdx = 6;
                ph.shift = shift;
                if (typeIdx == 1) ph.type = "video/x-matroska";
                else if (typeIdx == 2) ph.type = "video/quicktime";
                else if (typeIdx == 3) ph.type = "video/mp4";
                else if (typeIdx == 4) ph.type = "video/x-flv";
                else if (typeIdx == 5) ph.type = "video/mp2t";
                else if (typeIdx == 6) ph.type = "audio/mpeg";
                else {
                    String ct = r.header("Content-Type");
                    ph.type = (ct == null || ct.contains("mpegurl") || ct.contains("dash+xml"))
                            ? "video/mp4" : ct.split(";", 2)[0].trim();
                }
                diag("合并探测完成: " + (System.currentTimeMillis() - t0) + "ms, 头 " + data.length + "B, shift=" + shift + ", type=" + ph.type);
                return ph;
            }
        } catch (Throwable e) {
            diag("合并探测失败: " + e);
            return null;
        }
    }


    private static int indexOf(byte[] data, byte[] needle, int from, int limit) {
        int end = Math.min(limit, data.length - needle.length);
        for (int i = from; i <= end; i++) {
            boolean ok = true;
            for (int j = 0; j < needle.length; j++) if (data[i + j] != needle[j]) { ok = false; break; }
            if (ok) return i;
        }
        return -1;
    }
    private void start() throws IOException {
        // 固定端口优先（便于防火墙/抓包/调试），被占用时依次回退到 43806..43810，
        // 仍失败才退回系统随机端口。getProxyUrl() 会把实际端口拼进播放链接。
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        IOException last = null;
        for (int p : new int[]{43805, 43806, 43807, 43808, 43809, 43810}) {
            try {
                serverSocket = new ServerSocket(p, 64, loopback);
                port = p;
                break;
            } catch (IOException e) {
                last = e;
            }
        }
        if (serverSocket == null) {
            serverSocket = new ServerSocket(0, 64, loopback);
            port = serverSocket.getLocalPort();
            diag("固定端口均被占用，回退随机端口: " + port);
        } else {
            diag("固定端口绑定: " + port);
        }
        if (last != null && port != 43805) diag("43805 被占用，实际使用: " + port);
        new Thread(() -> {
            while (!closed.get()) {
                try {
                    Socket s = serverSocket.accept();
                    clientPool.execute(() -> handle(s));
                } catch (Throwable e) {
                    if (!closed.get()) diag("accept: " + e);
                }
            }
        }, "MultiSeg-Accept").start();
    }

    private void handle(Socket client) {
        try {
            client.setSoTimeout(0);
            InputStream in = client.getInputStream();
            OutputStream out = client.getOutputStream();
            String requestLine = readLine(in);
            if (requestLine == null) return;
            Map<String, String> h = new ConcurrentHashMap<>();
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int p = line.indexOf(':');
                if (p > 0) h.put(line.substring(0, p).trim().toLowerCase(Locale.US), line.substring(p + 1).trim());
            }
            if (requestLine.startsWith("HEAD")) { writeHead(out); return; }
            if (!requestLine.startsWith("GET")) {
                out.write("HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                return;
            }
            long start = 0, end = contentLength - 1;
            String range = h.get("range");
            if (!TextUtils.isEmpty(range) && range.startsWith("bytes=")) {
                String spec = range.substring(6).trim();
                int dash = spec.indexOf('-');
                if (dash >= 0) {
                    if (dash > 0) start = parseLong(spec.substring(0, dash), 0);
                    if (dash + 1 < spec.length()) end = parseLong(spec.substring(dash + 1), end);
                }
            }
            start = Math.max(0, Math.min(start, contentLength - 1));
            end = Math.min(contentLength - 1, Math.max(start, end));
            boolean first = !firstRangeServed;   // 只有真正第一次请求走首帧模式；之后全部稳定模式
            int useChunk = first ? MIN_CHUNK : fastChunk;
            // 首帧只给 4MB 窗口；稳定阶段才给 2048 块。
            int maxBlocks = first ? FIRST_MAX_BLOCKS : MAX_BLOCKS_PER_REQUEST;
            long maxSpan = (long) useChunk * maxBlocks - 1;
            if (end - start > maxSpan) end = start + maxSpan;
            end = Math.min(contentLength - 1, end);
            if (first) firstRangeServed = true;
            diag("请求 " + (end - start + 1) / 1048576 + "MB, " + threads + "线程, chunk=" + (useChunk / 1024) + "KB"
                    + (first ? " [首帧模式]" : " [稳定模式]"));
            writeHeader(out, start, end - start + 1);
            // 极短 Range（<= 一个块）直接流式返回，省掉 pump 调度开销（日志里的"请求 0MB"）。
            if (end - start + 1 <= useChunk) {
                if (!direct(out, start, end)) diag("短 Range 直连失败: " + start + "-" + end);
            } else {
                streamChunks(out, start, end, useChunk, first);
            }
        } catch (Throwable e) {
            // 播放器取消请求导致的断连是正常现象，静默，避免刷屏干扰日志分析。
            boolean gone = e instanceof java.net.SocketException
                    || e instanceof java.io.IOException
                    || e instanceof javax.net.ssl.SSLException;
            if (!gone) diag("handle: " + e);
        } finally {
            try { client.close(); } catch (Throwable ignored) {}
        }
    }

    /** 块缓存：跨 Range 保留未消费预读块，最多 64MB（移植 Python _cache_put/_cache_get/_cache_drop） */
    private byte[] cacheGet(long gidx) {
        return blockCache.get(gidx);
    }
    private void cachePut(long gidx, byte[] data) {
        if (data == null || data.length == 0) return;
        synchronized (cacheLock) {
            if (blockCache.put(gidx, data) == null) cacheBytes += data.length;
            while (cacheBytes > CACHE_MAX && !blockCache.isEmpty()) {
                Long oldest = blockCache.keySet().iterator().next();
                byte[] old = blockCache.remove(oldest);
                if (old != null) cacheBytes -= old.length;
            }
        }
    }
    private void cacheDrop(long gidx) {
        synchronized (cacheLock) {
            byte[] old = blockCache.remove(gidx);
            if (old != null) cacheBytes -= old.length;
        }
    }

    /** 把 [start,end] 用带对冲补拉的调度器并发拉取，按序输出（移植 Python _pump） */
    private void streamChunks(OutputStream out, long start, long end, int useChunk, boolean first) throws IOException {
        // 首帧用独立突发池，并发不依赖用户设置的小线程数（日志里只有 10 线程太慢）。
        ExecutorService pool = first ? firstPool : downloadPool;
        int workers = first ? FIRST_THREADS : threads;
        // 缓存 key 空间按块大小隔离，避免 64KB→256KB 切换时同一 key 命中不同偏移的数据（花屏/错位）。
        final long keyBase = ((long) useChunk / 1024L) << 40;
        HedgeChunkPump pump = new HedgeChunkPump(workers, useChunk, pool,
                (bs, be) -> {
                    byte[] d = fetchChunk(bs, be);
                    if (d != null) return d;
                    // 分块失败：直连把该块拉进内存兜底（保证按序输出不中断）
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    if (direct(bos, bs, be)) return bos.toByteArray();
                    return null;
                },
                new HedgeChunkPump.BlockCache() {
                    public byte[] get(long g) { return cacheGet(keyBase | g); }
                    public void put(long g, byte[] d) { cachePut(keyBase | g, d); }
                    public void drop(long g) { cacheDrop(keyBase | g); }
                });
        if (first) pump.prefetch(FIRST_PREFETCH).hedge(400);
activePump = pump;
        try {
            pump.pump(start, end, contentLength, out);
        } finally {
            if (activePump == pump) activePump = null;
        }
        out.flush();
    }

    /**
     * 下载单块，返回精确字节。移植 Python LocalStreamProxy._fetch_block：
     *  - 3 次重试；429/503 有界退避（避免几十条连接同时猛冲）
     *  - 严格校验 Content-Range 起始偏移，错位/200全文件一律拒收（防 MKV/MP4 字节错位）
     *  - 短读自动重拉，读满 len 才返回
     *  - 播放器取消导致的 InterruptedIOException 静默（不刷错误日志）
     */
    private byte[] fetchChunk(long start, long end) {
        final int len = (int) (end - start + 1);
        long realStart = start + shift, realEnd = end + shift;   // 剥伪装头：逻辑坐标→上游坐标
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                Request.Builder b = new Request.Builder().url(sourceUrl)
                        .header("Range", String.format(Locale.US, "bytes=%d-%d", realStart, realEnd));
                applyHeaders(b, headers);
                try (Response r = fetchClient.newCall(b.build()).execute()) {
                    int code = r.code();
                    if (code == 429 || code == 503) {
                        String ra = r.header("Retry-After");
                        long waitMs = 0;
                        try { if (ra != null) waitMs = Long.parseLong(ra.trim()) * 1000L; } catch (Throwable ignored) {}
                        if (waitMs <= 0) waitMs = 500L * (attempt + 1);
                        if (attempt < 2) {
                            try { Thread.sleep(Math.min(5000L, waitMs)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return null; }
                            continue;
                        }
                        return null;
                    }
                    if (code != 206) {
                        // 401/403/410/412 多为直链过期；Java 代理无刷新回调，只能重试后放弃
                        if (attempt < 2) continue;
                        return null;
                    }
                    String cr = r.header("Content-Range");
                    if (cr == null || !cr.toLowerCase(Locale.US).startsWith("bytes ")) return null;
                    String rangePart = cr.substring(6).trim();
                    int dash = rangePart.indexOf('-');
                    if (dash <= 0) return null;
                    long gotStart;
                    try { gotStart = Long.parseLong(rangePart.substring(0, dash).trim()); } catch (Throwable t) { return null; }
                    if (gotStart != realStart) return null;   // 起始偏移不符，拒收
                    if (r.body() == null) return null;
                    InputStream is = r.body().byteStream();
                    byte[] result = new byte[len];
                    int off = 0;
                    while (off < len) {
                        int n = is.read(result, off, len - off);
                        if (n < 0) return null;           // 短读：本次失败，外层重试
                        off += n;
                    }
                    return result;
                }
            } catch (java.io.InterruptedIOException e) {
                return null;                              // 播放器取消：静默
            } catch (Throwable e) {
                // DNS 解析失败：87 线程同一瞬间解析同一域名会触发系统 DNS 限流/失败。
                // 退避后重试，错开各线程解析时机；和 429/503 一样最多等 5 秒。
                boolean dns = e instanceof java.net.UnknownHostException
                        || (e.getMessage() != null && e.getMessage().contains("Unable to resolve host"));
                if (attempt < 2) {
                    try { Thread.sleep(200L * (attempt + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return null; }
                    continue;
                }
                if (dns) {
                    // DNS 连续失败，把整个域名标记为临时不可用，避免每个块都刷 3 行日志。
                    if (dnsFailLogged.compareAndSet(false, true)) diag("DNS 解析失败，多线程暂停: " + e);
                } else if (attempt >= 2) {
                    diag("块下载失败 " + start + "-" + end + ": " + e);
                }
            }
        }
        return null;
    }

    /** 兜底直连：把源站该区间流式写到 out */
    private boolean direct(OutputStream out, long start, long end) {
        long realStart = start + shift, realEnd = end + shift;   // 剥伪装头
        try {
            Request.Builder b = new Request.Builder().url(sourceUrl)
                    .header("Range", String.format(Locale.US, "bytes=%d-%d", realStart, realEnd));
            applyHeaders(b, headers);
            try (Response r = fetchClient.newCall(b.build()).execute()) {
                if (r.body() == null) return false;
                InputStream is = r.body().byteStream();
                if (r.code() == 200) {
                    long skip = realStart;
                    byte[] buf = new byte[64 * 1024];
                    while (skip > 0) {
                        int n = is.read(buf, 0, (int) Math.min(buf.length, skip));
                        if (n < 0) return false;
                        skip -= n;
                    }
                }
                byte[] buf = new byte[64 * 1024];
                long pos = start;
                int n;
                while (pos <= end && (n = is.read(buf)) != -1) {
                    int w = (int) Math.min(n, end - pos + 1);
                    out.write(buf, 0, w);
                    pos += w;
                }
                out.flush();
                return pos > start;
            }
        } catch (java.io.InterruptedIOException e) {
            return false;                                  // 播放器取消：静默
        } catch (Throwable e) {
            diag("直连兜底失败: " + e);
            return false;
        }
    }

    private void writeHead(OutputStream out) throws IOException {
        String s = "HTTP/1.1 206 Partial Content\r\nAccept-Ranges: bytes\r\n"
                + "Content-Range: bytes 0-" + (contentLength - 1) + "/" + contentLength + "\r\n"
                + "Content-Length: " + contentLength + "\r\nConnection: close\r\n\r\n";
        out.write(s.getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private void writeHeader(OutputStream out, long start, long length) throws IOException {
        String s = "HTTP/1.1 206 Partial Content\r\nAccept-Ranges: bytes\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Range: bytes " + start + "-" + (start + length - 1) + "/" + contentLength + "\r\n"
                + "Content-Length: " + length + "\r\nConnection: close\r\n\r\n";
        out.write(s.getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private static void applyHeaders(Request.Builder b, Map<String, String> headers) {
        if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) {
            String k = e.getKey();
            if (TextUtils.isEmpty(k) || e.getValue() == null) continue;
            if (k.equalsIgnoreCase("Range") || k.equalsIgnoreCase("Host") || k.equalsIgnoreCase("Connection")) continue;
            b.header(k, e.getValue());
        }
        boolean hasUa = headers != null && headers.keySet().stream().anyMatch(k -> k.equalsIgnoreCase("User-Agent"));
        if (!hasUa) b.header("User-Agent", MediaItemFactory.getDefaultUserAgent());
    }

    private static String readLine(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') o.write(c);
        }
        return c == -1 && o.size() == 0 ? null : o.toString(StandardCharsets.US_ASCII.name());
    }

    private static long parseLong(String s, long def) {
        try { return Long.parseLong(s.trim()); } catch (Throwable t) { return def; }
    }
    /** 大文件分块策略：普通 64KB；几十G/上百G逐级放大，最大 10MB。 */
    private static int chooseChunk(long total) {
        // 稳定阶段也保守放大：首帧由 MIN_CHUNK 保证，这里只提吞吐。
        if (total >= 100L * GB) return 2 * 1024 * 1024;  // 100GB+：2MB
        if (total >= 60L * GB) return 1024 * 1024;       // 60~100GB：1MB
        if (total >= 30L * GB) return 512 * 1024;        // 30~60GB：512KB
        if (total >= 10L * GB) return 256 * 1024;        // 10~30GB：256KB
        if (total >= 4L * GB) return 128 * 1024;         // 4~10GB：128KB
        return MIN_CHUNK;                                // 默认 64KB
    }
    /** 大 block 时限制线程：thread × readahead(8) × chunk <= 256MB。 */
    private static int limitThreads(int requested, int block) {
        int maxByMem = (int) (256L * 1024 * 1024 / Math.max(1, block) / 8L);
        int cap = Math.max(4, Math.min(128, maxByMem));
        return Math.max(1, Math.min(requested, cap));
    }
    /** 识别任何本地代理地址（Python /s、Java /proxy、Go /proxy 等）：只要已经是 http://127.0.0.1 或 localhost，就不再二次代理。 */
    public static boolean isPyLocalProxy(String url) {
        if (TextUtils.isEmpty(url)) return false;
        String s = url.toLowerCase(Locale.US).trim();
        return s.startsWith("http://127.0.0.1")
                || s.startsWith("http://localhost")
                || s.startsWith("https://127.0.0.1")
                || s.startsWith("https://localhost");
    }

    public static void diag(String msg) {
        HandoffLog.log("[MultiSeg] " + msg);
    }

    public String getProxyUrl() {
        // Java 本地代理入口：/proxy?url=真实链接&thread=线程&block=分块
        // 真实链接必须 encode，否则其中的 ?&= 会破坏代理 query。
        String urlParam = sourceUrl == null ? "" : android.net.Uri.encode(sourceUrl, ":/-._~");
        return "http://127.0.0.1:" + port + "/proxy?url=" + urlParam
                + "&thread=" + threads + "&block=" + chunk;
    }

    @Override
    public void close() {
        closed.set(true);
        HedgeChunkPump pump = activePump;
        if (pump != null) pump.cancel();
        try { if (serverSocket != null) serverSocket.close(); } catch (Throwable ignored) {}
        // 温和关闭：不强制中断在途下载（对齐 Python 的 client_gone 语义——
        // 播放器断开后让在途块自然完成并写入缓存，供下次 Range 命中，而不是 interrupt 刷屏）
        downloadPool.shutdown();
        firstPool.shutdown();
        clientPool.shutdown();
        synchronized (cacheLock) { blockCache.clear(); cacheBytes = 0; }
    }

    /** 合并探测结果：一次请求拿到长度、伪装头偏移和容器类型。 */
    private static final class ProbeHead {
        long length;
        int shift;
        String type;
    }
}