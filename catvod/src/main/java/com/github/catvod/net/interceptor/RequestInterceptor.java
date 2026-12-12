package com.github.catvod.net.interceptor;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.nio.charset.StandardCharsets;

public class RequestInterceptor implements Interceptor {

    private final ConcurrentHashMap<String, String> authMap;

    public RequestInterceptor() {
        authMap = new ConcurrentHashMap<>();
    }

    public void clear() {
        authMap.clear();
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        Request.Builder builder = request.newBuilder();
        HttpUrl url = request.url();
        checkAuth(url, builder);
        long start = System.currentTimeMillis();
        try {
            Response response = chain.proceed(builder.build());
            long cost = System.currentTimeMillis() - start;
            // URL + 方法 + 状态码 + 耗时 + 响应体摘要
            StringBuilder msg = new StringBuilder(url.toString())
                    .append("  ").append(request.method()).append("  ")
                    .append(response.code()).append("  ").append(cost).append("ms");
            com.github.catvod.crawler.DebugBus.relayApi("HTTP", msg.toString());
            // 响应体单独一条：此前拼在 URL 同一行，面板单行横向裁剪后 body 在屏幕外，
            // 用户看到的就是「没有响应体」。单独一行后可直接读到 body 内容。
            com.github.catvod.crawler.DebugBus.relayApi("BODY", responseBodySummary(response));
            return response;
        } catch (IOException e) {
            long cost = System.currentTimeMillis() - start;
            com.github.catvod.crawler.DebugBus.relayApi("HTTP", url.toString()
                    + "  " + request.method() + "  FAIL  " + cost + "ms  " + e.getClass().getSimpleName());
            throw e;
        }
    }

    /** 响应体摘要：文本类取前 8KB 压成单行；二进制只记类型/大小。 */
    private static String responseBodySummary(Response response) {
        ResponseBody body = response.body();
        if (body == null) return "body=<empty>";
        MediaType type = body.contentType();
        long size = body.contentLength();
        if (!isText(type)) {
            return "body=<binary type=" + (type == null ? "?" : type) + " length=" + size + ">";
        }
        try {
            okio.BufferedSource source = body.source();
            source.request(Long.MAX_VALUE);
            okio.Buffer buffer = source.getBuffer().clone();
            long limit = Math.min(8192, buffer.size());
            byte[] bytes = buffer.readByteArray(limit);
            String bodyText = new String(bytes, StandardCharsets.UTF_8)
                    .replace("\r", " ").replace("\n", " ").replace("\t", " ");
            if (buffer.size() > limit) bodyText += "...(truncated)";
            return "body=" + bodyText;
        } catch (Throwable e) {
            return "body=<read failed: " + e.getClass().getSimpleName() + ">";
        }
    }

    /** text/* + 常见文本 application/*；明确二进制的 application 子类型除外。 */
    private static boolean isText(MediaType type) {
        if (type == null) return true;
        String top = type.type().toLowerCase(java.util.Locale.US);
        String sub = type.subtype().toLowerCase(java.util.Locale.US);
        if ("text".equals(top)) return true;
        if (!"application".equals(top)) return false;
        if (sub.contains("octet-stream") || sub.contains("zip") || sub.contains("gzip")
                || sub.contains("protobuf") || sub.contains("pdf") || sub.contains("image")
                || sub.contains("video") || sub.contains("audio") || sub.contains("webp")
                || sub.contains("avif") || sub.contains("epub") || sub.contains("rar")) return false;
        return true;
    }

    private void checkAuth(HttpUrl url, Request.Builder builder) {
        String host = url.host();
        String auth = url.queryParameter("auth");
        if (auth != null) authMap.put(host, auth);
        else if (authMap.containsKey(host)) builder.url(url.newBuilder().addQueryParameter("auth", authMap.get(host)).build());
    }
}
