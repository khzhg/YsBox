package com.fongmi.quickjs.method;

import android.net.Uri;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;

import com.fongmi.quickjs.bean.Req;
import com.fongmi.quickjs.utils.Connect;
import com.fongmi.quickjs.utils.Module;
import com.github.catvod.utils.Crypto;
import com.github.catvod.Proxy;
import com.github.catvod.utils.Path;
import com.github.catvod.utils.Trans;
import com.github.catvod.utils.UriUtil;
import com.whl.quickjs.wrapper.JSFunction;
import com.whl.quickjs.wrapper.JSMethod;
import com.whl.quickjs.wrapper.JSObject;
import com.whl.quickjs.wrapper.QuickJSContext;
import com.google.gson.Gson;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;

public class Global {

    private final Map<Integer, Timeout> timers;
    private final ExecutorService executor;
    private final AtomicInteger timerId;
    private final QuickJSContext ctx;
    private final Timer timer;

    private volatile boolean destroyed;

    private Global(QuickJSContext ctx, ExecutorService executor) {
        this.executor = executor;
        this.timerId = new AtomicInteger();
        this.timers = new ConcurrentHashMap<>();
        this.timer = new Timer("quickjs-timer", true);
        this.ctx = ctx;
        setProperty();
    }

    public static Global create(QuickJSContext ctx, ExecutorService executor) {
        return new Global(ctx, executor);
    }

    public void destroy() {
        destroyed = true;
        for (Timeout timeout : timers.values()) timeout.cancelAndRelease();
        timers.clear();
        timer.cancel();
    }

    private void setProperty() {
        for (Method method : getClass().getMethods()) {
            if (!method.isAnnotationPresent(JSMethod.class)) continue;
            ctx.getGlobalObject().setProperty(method.getName(), args -> {
                try {
                    return method.invoke(this, args);
                } catch (Exception e) {
                    return null;
                }
            });
        }
    }

    private boolean submit(Runnable runnable) {
        try {
            if (destroyed) return false;
            if (executor.isShutdown()) return false;
            executor.submit(runnable);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Keep
    @JSMethod
    public String s2t(String text) {
        return Trans.s2t(false, text);
    }

    @Keep
    @JSMethod
    public String t2s(String text) {
        return Trans.t2s(false, text);
    }

    @Keep
    @JSMethod
    public Integer getPort() {
        return Proxy.getPort();
    }

    @Keep
    @JSMethod
    public String getProxy(Boolean local) {
        return Proxy.getUrl(local) + "?do=js";
    }

    @Keep
    @JSMethod
    public String js2Proxy(Boolean dynamic, Integer siteType, String siteKey, String url, JSObject headers) {
        return getProxy(!dynamic) + String.format("&from=catvod&siteType=%s&siteKey=%s&header=%s&url=%s", siteType, siteKey, Uri.encode(headers.stringify()), Uri.encode(url));
    }

    @Keep
    @JSMethod
    public Integer setTimeout(JSFunction func, Integer delay) {
        Timeout timeout = createTimeout(func);
        if (timeout == null) return 0;
        return schedule(timeout, delay) ? timeout.id : 0;
    }

    @Keep
    @JSMethod
    public Object clearTimeout(Integer id) {
        cancel(id);
        return null;
    }

    @Keep
    @JSMethod
    public JSObject _http(String url, JSObject options) {
        JSFunction complete = options.getJSFunction("complete");
        if (complete == null) return req(url, options);
        requestAsync(url, options, complete);
        return null;
    }

    @Keep
    @JSMethod
    public JSObject req(String url, JSObject options) {
        try {
            Req req = Req.objectFrom(options.stringify());
            Response res = Connect.to(url, req).execute();
            int code = res.code();
            dbg("[QJS-HTTP] " + req.getMethod() + " " + url + " -> " + code);
            return Connect.success(ctx, req, res);
        } catch (Exception e) {
            dbg("[QJS-HTTP] FAIL " + url + " :: " + e);
            return Connect.error(ctx);
        }
    }
    private static void dbg(String s) {
        try { android.util.Log.d("QJS-DBG", s); } catch (Throwable ignored) {}
        try { com.github.catvod.crawler.DebugBus.relaySystem("QJS", s); } catch (Throwable ignored) {}
    }

    @Keep
    @JSMethod
    public String joinUrl(String parent, String child) {
        return UriUtil.resolve(parent, child);
    }

    /**
     * 读取随源分发的本地配套资产（dr3 loadAsset 宿主实现）。
     * 支持 file:// 前缀、绝对路径；读不到返回空串（JS 侧自行报错）。
     */
    @Keep
    @JSMethod
    public String readAsset(String path) {
        try {
            if (path == null || path.isEmpty()) return "";
            java.io.File f = Path.local(path);
            if (f.isFile()) return Path.read(f);
            // 兜底：assets 内嵌资源（lib/ 开头）
            if (path.startsWith("lib/")) return Module.get().fetch(path);
            return "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    @Keep
    @JSMethod
    public String md5X(String text) {
        return Crypto.md5(text);
    }

    @Keep
    @JSMethod
    public String aesX(String mode, boolean encrypt, String input, boolean inBase64, String key, String iv, boolean outBase64) {
        return Crypto.aes(mode, encrypt, input, inBase64, key, iv, outBase64);
    }

    @Keep
    @JSMethod
    public String desX(String mode, boolean encrypt, String input, boolean inBase64, String key, String iv, boolean outBase64) {
        return Crypto.des(mode, encrypt, input, inBase64, key, iv, outBase64);
    }

    @Keep
    @JSMethod
    public String rsaX(String mode, boolean pub, boolean encrypt, String input, boolean inBase64, String key, boolean outBase64) {
        return Crypto.rsa(mode, pub, encrypt, input, inBase64, key, outBase64);
    }

    /**
     * drpy 生态全局：批量并发请求。
     * 接受 JSON 数组字符串：[{url, options}, ...] 或 ["url", ...]。
     * 并发发起、按原序返回响应正文数组（JSON 字符串），单项失败返回 ""。
     */
    @Keep
    @JSMethod
    public String batchFetch(String json) {
        java.util.List<String> slots = new java.util.ArrayList<>();
        java.util.List<Object> items = new java.util.ArrayList<>();
        try {
            Object parsed = new com.google.gson.Gson().fromJson(json, Object.class);
            if (parsed instanceof java.util.List) items.addAll((java.util.List<?>) parsed);
            else if (parsed != null) items.add(parsed);
        } catch (Throwable e) {
            dbg("[batchFetch] parse err: " + e);
            return "[]";
        }
        for (int i = 0; i < items.size(); i++) slots.add("");
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(items.size());
        Gson gson = new com.google.gson.Gson();
        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            final Object item = items.get(i);
            try {
                String url;
                String optJson = null;
                if (item instanceof java.util.Map) {
                    java.util.Map<?, ?> m = (java.util.Map<?, ?>) item;
                    Object u = m.get("url");
                    url = u == null ? "" : String.valueOf(u);
                    Object o = m.get("options");
                    if (o == null) o = m.get("opts");
                    optJson = o == null ? null : gson.toJson(o);
                } else {
                    url = item == null ? "" : String.valueOf(item);
                }
                final Req req = optJson == null ? new Req() : Req.objectFrom(optJson);
                okhttp3.Call call = Connect.to(url, req);
                call.enqueue(new okhttp3.Callback() {
                    @Override
                    public void onResponse(@NonNull okhttp3.Call c, @NonNull okhttp3.Response res) {
                        try {
                            String content = new String(res.body().bytes(), req.getCharset());
                            slots.set(idx, content);
                        } catch (Throwable ignored) {
                        } finally {
                            res.close();
                            latch.countDown();
                        }
                    }
                    @Override
                    public void onFailure(@NonNull okhttp3.Call c, @NonNull java.io.IOException e) {
                        latch.countDown();
                    }
                });
            } catch (Throwable e) {
                latch.countDown();
            }
        }
        try {
            latch.await(30, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return gson.toJson(slots);
    }

    /** drpy 生态全局：JSProxyStream —— 生成走本地代理的流地址（工厂函数）。 */
    @Keep
    @JSMethod
    public String JSProxyStream(String url, JSObject options) {
        String base = getProxy(false);
        String u = url == null ? "" : url;
        String opt = options == null ? "" : options.stringify();
        try {
            return base + "&url=" + Uri.encode(u) + (opt.isEmpty() ? "" : "&header=" + Uri.encode(opt));
        } catch (Throwable e) {
            return u;
        }
    }

    /** drpy 生态全局：JSFile —— 返回本地文件读写能力对象（path/read/write/exists）。 */
    @Keep
    @JSMethod
    public JSObject JSFile(String path) {
        JSObject obj = ctx.createNewJSObject();
        obj.setProperty("path", path == null ? "" : path);
        // 读写能力由全局函数 JSFileRead/JSFileWrite/JSFileExists 提供
        return obj;
    }

    /** JSFile.read 的宿主实现。 */
    @Keep
    @JSMethod
    public String JSFileRead(String path) {
        try {
            java.io.File f = com.github.catvod.utils.Path.local(path);
            return f.isFile() ? com.github.catvod.utils.Path.read(f) : "";
        } catch (Throwable e) {
            return "";
        }
    }

    /** JSFile.write 的宿主实现。 */
    @Keep
    @JSMethod
    public boolean JSFileWrite(String path, String content) {
        try {
            java.io.File f = com.github.catvod.utils.Path.local(path);
            java.io.File parent = f.getParentFile();
            if (parent != null) parent.mkdirs();
            java.io.FileOutputStream out = new java.io.FileOutputStream(f, false);
            try {
                out.write(String.valueOf(content == null ? "" : content).getBytes("UTF-8"));
            } finally {
                out.close();
            }
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** JSFile.exists 的宿主实现。 */
    @Keep
    @JSMethod
    public boolean JSFileExists(String path) {
        try {
            return com.github.catvod.utils.Path.local(path).exists();
        } catch (Throwable e) {
            return false;
        }
    }

    private void requestAsync(String url, JSObject options, JSFunction complete) {
        complete.hold();
        try {
            Req req = Req.objectFrom(options.stringify());
            Connect.to(url, req).enqueue(getCallback(complete, req));
        } catch (Throwable e) {
            completeError(complete);
        }
    }

    private Callback getCallback(JSFunction complete, Req req) {
        return new Callback() {
            @Override
            public void onResponse(@NonNull Call call, @NonNull Response res) {
                completeSuccess(complete, req, res);
            }

            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                completeError(complete);
            }
        };
    }

    private void completeSuccess(JSFunction complete, Req req, Response res) {
        boolean posted = postCallback(complete, () -> complete.call(Connect.success(ctx, req, res)));
        if (!posted) res.close();
    }

    private void completeError(JSFunction complete) {
        postCallback(complete, () -> complete.call(Connect.error(ctx)));
    }

    private boolean postCallback(JSFunction callback, Runnable runnable) {
        boolean posted = submit(() -> callAndRelease(callback, runnable));
        if (!posted) callback.release();
        return posted;
    }

    private void callAndRelease(JSFunction callback, Runnable runnable) {
        try {
            if (!destroyed) runnable.run();
        } finally {
            callback.release();
        }
    }

    private Timeout createTimeout(JSFunction func) {
        if (func == null || destroyed) return null;
        Timeout timeout = new Timeout(timerId.incrementAndGet(), func);
        timers.put(timeout.id, timeout);
        func.hold();
        return timeout;
    }

    private boolean schedule(Timeout timeout, Integer delay) {
        try {
            timer.schedule(timeout, getDelay(delay));
            return true;
        } catch (Throwable e) {
            cancel(timeout.id);
            return false;
        }
    }

    private int getDelay(Integer delay) {
        return Math.max(0, delay == null ? 0 : delay);
    }

    private void cancel(Integer id) {
        if (id == null) return;
        Timeout timeout = timers.remove(id);
        if (timeout != null) timeout.cancelAndRelease();
    }

    private class Timeout extends TimerTask {

        private final JSFunction func;
        private final int id;
        private volatile boolean canceled;
        private boolean released;

        private Timeout(int id, JSFunction func) {
            this.func = func;
            this.id = id;
        }

        @Override
        public void run() {
            if (submit(this::fire)) return;
            Global.this.cancel(id);
        }

        private void fire() {
            if (canceled) return;
            try {
                func.call();
            } finally {
                Global.this.cancel(id);
            }
        }

        private synchronized void cancelAndRelease() {
            canceled = true;
            cancel();
            release();
        }

        private synchronized void release() {
            if (released) return;
            released = true;
            func.release();
        }
    }
}
