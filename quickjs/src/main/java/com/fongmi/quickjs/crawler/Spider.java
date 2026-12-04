package com.fongmi.quickjs.crawler;

import android.content.Context;


import com.fongmi.quickjs.bean.Res;
import com.fongmi.quickjs.method.Console;
import com.fongmi.quickjs.method.Global;
import com.fongmi.quickjs.method.Local;
import com.fongmi.quickjs.utils.Async;
import com.fongmi.quickjs.utils.JSUtil;
import com.fongmi.quickjs.utils.Module;
import com.github.catvod.crawler.DebugBus;
import com.github.catvod.utils.Asset;
import com.github.catvod.utils.Json;
import com.github.catvod.utils.UriUtil;
import com.github.catvod.utils.Util;
import com.whl.quickjs.wrapper.JSArray;
import com.whl.quickjs.wrapper.JSObject;
import com.whl.quickjs.wrapper.QuickJSContext;

import org.json.JSONArray;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import dalvik.system.DexClassLoader;

public class Spider extends com.github.catvod.crawler.Spider {

    private final ExecutorService executor;
    private final DexClassLoader dex;
    private final String api;

    private QuickJSContext ctx;
    private JSObject jsObject;
    private Global global;
    private boolean cat;

    public Spider(String api, DexClassLoader dex) {
        this.executor = Executors.newSingleThreadExecutor();
        this.api = api;
        this.dex = dex;
    }

    private <T> Future<T> submit(Callable<T> callable) {
        return executor.submit(callable);
    }

    private Object call(String func, Object... args) throws Exception {
        Object r;
        try {
            r = submit(() -> Async.run(jsObject, func, args)).get().get();
        } catch (Throwable e) {
            dbg("[QJS-DBG] call('" + func + "') FAILED: " + e);
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                for (String sl : sw.toString().split("\n")) dbg("[QJS-DBG]   " + sl);
            } catch (Throwable ignored) {}
            throw e;
        }
        try {
            String s = String.valueOf(r);
            dbg("[QJS-DBG] call('" + func + "') -> " + (s.length() > 150 ? s.substring(0, 150) + "...(" + s.length() + ")" : s));
        } catch (Throwable ignored) {}
        return r;
    }

    @Override
    public void init(Context context, String extend) throws Exception {
        dbg("[QJS-DBG] === init() start api=" + api + " ===");
        try {
            initializeJS();
        } catch (Throwable e) {
            dbg("[QJS-DBG] initializeJS FAILED: " + e);
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                for (String sl : sw.toString().split("\n")) dbg("[QJS-DBG]   " + sl);
            } catch (Throwable ignored) {}
            throw e;
        }
        dbg("[QJS-DBG] init: js ctx ready");
        call("init", submit(() -> getExt(extend)).get());
        dbg("[QJS-DBG] init: js init() called OK");
    }

    @Override
    public String homeContent(boolean filter) throws Exception {
        return (String) call("home", filter);
    }

    @Override
    public String homeVideoContent() throws Exception {
        return (String) call("homeVod");
    }

    @Override
    public String categoryContent(String tid, String pg, boolean filter, HashMap<String, String> extend) throws Exception {
        JSObject obj = submit(() -> JSUtil.toObject(ctx, extend)).get();
        return (String) call("category", tid, pg, filter, obj);
    }

    @Override
    public String detailContent(List<String> ids) throws Exception {
        return (String) call("detail", ids.get(0));
    }

    @Override
    public String searchContent(String key, boolean quick) throws Exception {
        return (String) call("search", key, quick);
    }

    @Override
    public String searchContent(String key, boolean quick, String pg) throws Exception {
        return (String) call("search", key, quick, pg);
    }

    @Override
    public String playerContent(String flag, String id, List<String> vipFlags) throws Exception {
        JSArray array = submit(() -> JSUtil.toArray(ctx, vipFlags)).get();
        return (String) call("play", flag, id, array);
    }

    @Override
    public String liveContent(String url) throws Exception {
        return (String) call("live", url);
    }

    @Override
    public boolean manualVideoCheck() throws Exception {
        return (Boolean) call("sniffer");
    }

    @Override
    public boolean isVideoFormat(String url) throws Exception {
        return (Boolean) call("isVideo", url);
    }

    @Override
    public Object[] proxy(Map<String, String> params) throws Exception {
        return "catvod".equals(params.get("from")) ? proxy2(params) : proxy1(params);
    }

    @Override
    public String action(String action) throws Exception {
        return (String) call("action", action);
    }

    @Override
    public void destroy() {
        try {
            call("destroy");
        } catch (Throwable e) {
            e.printStackTrace();
        }
        try {
            releaseJS();
        } catch (Throwable e) {
            e.printStackTrace();
        } finally {
            executor.shutdownNow();
        }
    }

    private void releaseJS() throws Exception {
        submit(() -> {
            if (global != null) global.destroy();
            if (jsObject != null) jsObject.release();
            if (ctx != null) ctx.destroy();
            return null;
        }).get();
    }

    private void initializeJS() throws Exception {
        submit(() -> {
            createCtx();
            createFun();
            createObj();
            return null;
        }).get();
    }

    private static void dbg(String msg) {
        try { android.util.Log.d("QJS-DBG", msg); } catch (Throwable ignored) {}
        try { DebugBus.relaySystem("QJS", msg); } catch (Throwable ignored) {}
    }

    private void createCtx() {
        ctx = QuickJSContext.create();
        dbg("[QJS-DBG] ctx=" + ctx);
        if (ctx == null) { dbg("[QJS-DBG] FATAL: QuickJSContext.create() returned NULL (engine init failed)"); return; }
        ctx.setConsole(new Console());
        try { ctx.evaluate("globalThis.__WASM__ = (typeof WebAssembly !== 'undefined') ? 'YES' : 'NO';"); }
        catch (Throwable te) { dbg("[QJS-DBG] wasm probe eval failed: " + te); }
        try { dbg("[QJS-DBG] wasm=" + ctx.getProperty(ctx.getGlobalObject(), "__WASM__")); }
        catch (Throwable te) { dbg("[QJS-DBG] wasm read failed: " + te); }
        // 注入 Web 标准全局对象：QuickJS 默认没有 performance/atob/btoa，
        // 一些采集/加密脚本（如 rsa 加密检测）会直接调用 performance.now() 计时。
        try {
            ctx.evaluate("if (typeof globalThis.performance === 'undefined') {"
                    + "globalThis.performance = { now: function(){ return Date.now(); } };"
                    + "}");
        } catch (Throwable pe) { dbg("[QJS-DBG] performance polyfill failed: " + pe); }
        ctx.evaluate(Asset.read("js/lib/http.js"));
        ctx.getGlobalObject().setProperty("local", Local.class);
        ctx.setModuleLoader(new QuickJSContext.BytecodeModuleLoader() {
            @Override
            public String moduleNormalizeName(String baseModuleName, String moduleName) {
                // 裸模块名 'catvod' 映射为资源路径 'lib/catvod.js'。
                // 必须以 lib/ 开头且带 .js，否则 catvod.js 内部的相对导入
                // (如 './utils/crypto-js.js') 会解析成 'utils/crypto-js.js' 而读不到文件。
                if ("catvod".equals(moduleName)) return "lib/catvod.js";
                return UriUtil.resolve(baseModuleName, moduleName);
            }

            @Override
            public byte[] getModuleBytecode(String moduleName) {
                return ctx.compileModule(Module.get().fetch(moduleName), moduleName);
            }
        });
    }

    private void createFun() {
        try {
            global = Global.create(ctx, executor);
            Class<?> clz = dex.loadClass("com.github.catvod.js.Function");
            clz.getDeclaredConstructor(QuickJSContext.class).newInstance(ctx);
        } catch (Throwable ignored) {
        }
    }

    private void createObj() {
        String spider = "__JS_SPIDER__";
        String global = "globalThis." + spider;
        try {
            String content = Module.get().fetch(api);
            dbg("[QJS-DBG] createObj api=" + api + " len=" + (content == null ? -1 : content.length()));
            if (content == null) { dbg("[QJS-DBG] content NULL (fetch failed)"); return; }
            cat = content.contains("__jsEvalReturn");
            boolean dr3 = !cat && (content.contains("export default {") && content.contains("@header"))
                    || content.contains("export default RULE") || content.contains("ctx.lib.net")
                    || content.contains("ctx.req(");
            dbg("[QJS-DBG] cat=" + cat + " dr3=" + dr3);
            ctx.getGlobalObject().setProperty("__DR3_SOURCE__", content);
            ctx.getGlobalObject().setProperty("__DR3_SITEKEY__", siteKey);
            ctx.getGlobalObject().setProperty("__DR3_API__", api);
            ctx.getGlobalObject().setProperty("__DR3__", dr3);
            dbg("[QJS-DBG] step1 eval source module...");
            ctx.evaluateModule(content.replace(spider, global), api);
            dbg("[QJS-DBG] step2 eval spider.js...");
            ctx.evaluateModule(String.format(Asset.read("js/lib/spider.js"), api));
            dbg("[QJS-DBG] step3 get __JS_SPIDER__...");
            jsObject = (JSObject) ctx.getProperty(ctx.getGlobalObject(), spider);
            dbg("[QJS-DBG] DONE jsObject=" + jsObject);
        } catch (Throwable e) {
            dbg("[QJS-DBG] createObj FAILED: " + e);
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                for (String sl : sw.toString().split("\n")) dbg("[QJS-DBG]   " + sl);
            } catch (Throwable ignored) {}
        }
    }

    private Object getExt(String ext) {
        if (!cat) return Json.isObj(ext) ? ctx.parse(ext) : ext;
        JSObject obj = ctx.createNewJSObject();
        obj.setProperty("stype", 3);
        obj.setProperty("skey", siteKey);
        if (!Json.isObj(ext)) obj.setProperty("ext", ext);
        else obj.setProperty("ext", (JSObject) ctx.parse(ext));
        return obj;
    }

    private Object[] proxy1(Map<String, String> params) throws Exception {
        JSObject obj = submit(() -> JSUtil.toObject(ctx, params)).get();
        JSArray proxy = (JSArray) call("proxy", obj);
        String json = submit(proxy::stringify).get();
        JSONArray array = new JSONArray(json);
        Map<String, String> headers = array.length() > 3 ? Json.toMap(array.optString(3)) : null;
        boolean base64 = array.length() > 4 && array.optInt(4) == 1;
        Object[] result = new Object[4];
        result[0] = array.optInt(0);
        result[1] = array.optString(1);
        result[2] = getStream(array.opt(2), base64);
        result[3] = headers;
        return result;
    }

    private Object[] proxy2(Map<String, String> params) throws Exception {
        String url = params.get("url");
        String header = params.get("header");
        JSArray array = submit(() -> JSUtil.toArray(ctx, Arrays.asList(url.split("/")))).get();
        Object object = submit(() -> ctx.parse(header)).get();
        String proxy = (String) call("proxy", array, object);
        Res res = Res.objectFrom(proxy);
        Object[] result = new Object[3];
        result[0] = res.getCode();
        result[1] = res.getContentType();
        result[2] = res.getStream();
        return result;
    }

    private ByteArrayInputStream getStream(Object o, boolean base64) {
        if (o instanceof byte[]) {
            return new ByteArrayInputStream((byte[]) o);
        } else {
            String content = o.toString();
            if (base64 && content.contains("base64,")) content = content.split("base64,")[1];
            return new ByteArrayInputStream(base64 ? Util.decode(content) : content.getBytes());
        }
    }
}
