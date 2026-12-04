import * as spider from '%s'

// ---- 新格式(catvod Spider 基类)适配器 ----
// 新格式导出 class 实例，方法名为 homeContent/categoryContent/...，
// 而宿主运行时期望 home/homeVod/category/detail/search/play/init。
function __wrapCatvodSpider(inst) {
    if (!inst || typeof inst !== 'object') return null;
    // 老格式：已有 home 或 __jsEvalReturn，不包装
    if (typeof inst.__jsEvalReturn === 'function' || typeof inst.home === 'function') return null;
    // 新格式特征：有 homeContent 方法
    if (typeof inst.homeContent !== 'function') return null;

    const S = (method, fallback) => (typeof inst[method] === 'function') ? inst[method].bind(inst) : fallback;

    const homeContent = S('homeContent', async () => ({ class: [], filters: [], list: [] }));
    const homeVideoContent = S('homeVideoContent', async () => ({ list: [] }));
    const categoryContent = S('categoryContent', async () => ({ list: [], page: 1, pagecount: 1, limit: 20, total: 0 }));
    const detailContent = S('detailContent', async () => ({ list: [] }));
    const searchContent = S('searchContent', async () => ({ list: [], page: 1, pagecount: 1, limit: 20, total: 0 }));
    const playerContent = S('playerContent', async () => ({ parse: 0, playUrl: '', url: '' }));
    const initFn = S('init', () => {});

    // 宿主期望：所有内容接口返回 JSON 字符串；Promise 由宿主 Async.run 等待
    const asStr = (fn) => (...args) => Promise.resolve(fn(...args)).then((r) =>
        (typeof r === 'string' || r == null) ? r : JSON.stringify(r)
    ).catch((e) => {
        console.error('[catvod-adapter] ' + (e && e.message || e));
        return null;
    });

    const wrap = {
        init: (ext) => {
            let cfg = ext || {};
            if (typeof cfg === 'string') { try { cfg = JSON.parse(cfg); } catch (e) { cfg = {}; } }
            if (!cfg || typeof cfg !== 'object') cfg = {};
            if (cfg.from) { /* pass through */ }
            if (!cfg.skey && globalThis.__siteKey__) cfg.skey = globalThis.__siteKey__;
            // init 保持 Promise，宿主会等待
            return Promise.resolve().then(() => initFn(cfg)).catch((e) => {
                console.error('[catvod-adapter] init: ' + (e && e.message || e));
                return null;
            });
        },
        home: asStr((filter) => homeContent(!!filter)),
        homeVod: asStr(() => homeVideoContent()),
        category: asStr((tid, pg, filter, extend) => categoryContent(tid, pg, filter, extend || {})),
        detail: asStr((ids) => detailContent(Array.isArray(ids) ? ids : [ids])),
        search: asStr((key, quick, pg) => (pg === undefined) ? searchContent(key, quick) : searchContent(key, quick, pg)),
        play: asStr((flag, id, vipFlags) => playerContent(flag, id, vipFlags || [])),
        action: (a) => (typeof inst.action === 'function') ? inst.action(a) : '',
        destroy: () => { if (typeof inst.destroy === 'function') inst.destroy(); },
        isVideo: (url) => (typeof inst.isVideoFormat === 'function') ? !!inst.isVideoFormat(url) : false,
        sniffer: () => (typeof inst.manualVideoCheck === 'function') ? !!inst.manualVideoCheck() : false,
        proxy: (...args) => (typeof inst.proxy === 'function') ? inst.proxy(...args) : [],
    };
    return wrap;
}

if (!globalThis.__JS_SPIDER__) {
    // ---- dr3/drpy3 源：走官方 Runtime（代理模式，无顶层 await） ----
    if (globalThis.__DR3__ === true) {
        let dr3src = null;
        let dr3ready = import('lib/drpy3/dr3_host.js').then((mod) => {
            const srcCode = globalThis.__DR3_SOURCE__ || '';
            const siteKey = globalThis.__DR3_SITEKEY__ || '';
            const rt = mod.getRuntime(siteKey);
            return rt.load(srcCode, { key: siteKey, path: siteKey + '.js', drpy3: true }).then((s) => { dr3src = s; return s; });
        }).catch((e) => { console.error('[dr3-adapter] load failed: ' + (e && e.message || e)); return null; });
        const asStr = (name) => (...args) => dr3ready.then((s) => {
            if (!s || typeof s[name] !== 'function') return null;
            return s[name].apply(s, args);
        }).then((r) => (typeof r === 'string' || r == null) ? r : JSON.stringify(r))
          .catch((e) => { console.error('[dr3-adapter] ' + name + ': ' + (e && e.message || e)); return null; });
        globalThis.__JS_SPIDER__ = {
            init: (ext) => {
                let e = ext;
                if (typeof e === 'string') { try { e = JSON.parse(e); } catch (x) { e = {}; } }
                return dr3ready.then((s) => (s && typeof s.init === 'function') ? s.init(e || {}) : null).catch(() => null);
            },
            home: asStr('home'),
            homeVod: asStr('homeVod'),
            category: asStr('category'),
            search: asStr('search'),
            detail: asStr('detail'),
            play: asStr('play'),
            action: (a, v) => dr3ready.then((s) => (s && typeof s.action === 'function') ? s.action(a, v) : '').catch(() => ''),
            proxy: (...args) => dr3ready.then((s) => (s && typeof s.proxy === 'function') ? s.proxy(...args) : []).catch(() => []),
            isVideo: (url) => (dr3src && typeof dr3src.isVideo === 'function') ? !!dr3src.isVideo(url) : false,
            sniffer: () => (dr3src && typeof dr3src.sniffer === 'function') ? !!dr3src.sniffer() : false,
            destroy: () => { if (dr3src && typeof dr3src.destroy === 'function') dr3src.destroy(); },
        };
    } else {
    // 优先取 default 导出（新格式 class 实例）
    // 注意：dr3 分支已设置好 __JS_SPIDER__，必须走 else 跳过这里，
    // 否则 spider.default（dr3 源导出的裸对象）会覆盖 dr3 adapter，
    // 导致宿主传参 (wd, quick) 错位成脚本的 (ctx, wd) → ctx 变字符串 → not a function
    let inst = spider.default;
    if (inst && typeof inst === 'function') {
        try { inst = new inst(); } catch (e) { inst = null; }
    }
    const wrapped = __wrapCatvodSpider(inst);
    if (wrapped) {
        globalThis.__JS_SPIDER__ = wrapped;
    } else if (spider.__jsEvalReturn) {
        globalThis.req = http;
        const s = spider.__jsEvalReturn();
        // 兼容两参数 action(name, value) 风格：宿主只传一个 "name$value" 串，
        // 这里按首个 $ 拆开再交给脚本，避免脚本把整串当动作名、value 变 undefined
        if (s && typeof s.action === 'function' && s.action.length >= 2) {
            const orig = s.action;
            s.action = (a) => {
                if (typeof a === 'string') {
                    const i = a.indexOf('$');
                    if (i > 0) return orig(a.substring(0, i), a.substring(i + 1));
                }
                return orig(a);
            };
        }
        globalThis.__JS_SPIDER__ = s;
    } else if (spider.default) {
        globalThis.__JS_SPIDER__ = typeof spider.default === 'function' ? spider.default() : spider.default;
    }
    } // close dr3 else branch
} // close if (!__JS_SPIDER__)