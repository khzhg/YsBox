// dr3_host.js —— drpy3 宿主适配层（FongMiTV QuickJS）
// 把本 App 的 globalThis.http / local / htmlParser 映射成 drpy3 HostEnv 五件套。
// 用法（由 spider.js 自动调用）：
//   import {makeDr3Host, runDr3} from 'lib/drpy3/dr3_host.js';
//   const out = await runDr3(sourceCode, 'home', args, siteKey);
import {Runtime, exposeRuntimeGlobals} from './drpy3.js';
import {installCompat} from './dr3-compat.js';
import '../htmlParser.js';

// 每个站点一个 Runtime 实例缓存，避免重复装载引擎/库包
const _rts = {};

function normHeaders(h) {
    const o = {};
    if (h && typeof h === 'object') Object.keys(h).forEach((k) => {
        const v = h[k];
        o[k] = (v == null) ? '' : String(v);
    });
    return o;
}

// 宿主 req → drpy3 {content, headers}，出错不抛
async function hostReq(url, obj) {
    console.log('[dr3-host] req START ' + url);
    const o = obj || {};
    const opt = {};
    opt.method = String(o.method || 'GET').toUpperCase();
    opt.headers = normHeaders(o.headers);
    if (o.body != null && o.body !== '') opt.body = String(o.body);
    if (o.data) {
        if (opt.method === 'GET' || opt.method === 'HEAD') {
            const qs = Object.keys(o.data).filter((k) => o.data[k] != null)
                .map((k) => encodeURIComponent(k) + '=' + encodeURIComponent(o.data[k])).join('&');
            if (qs) url += (String(url).indexOf('?') >= 0 ? '&' : '?') + qs;
        } else if (!opt.body) {
            const hasJson = Object.keys(opt.headers).some((k) => k.toLowerCase() === 'content-type'
                && String(opt.headers[k]).indexOf('json') >= 0);
            opt.body = hasJson ? JSON.stringify(o.data)
                : Object.keys(o.data).map((k) => encodeURIComponent(k) + '=' + encodeURIComponent(o.data[k])).join('&');
            if (!hasJson) opt.headers['Content-Type'] = 'application/x-www-form-urlencoded';
        }
    }
    if (o.timeout) opt.timeout = Number(o.timeout);
    try {
        // 强制同步 HTTP：QuickJS 单线程下异步 complete 回调的 microtask 无法在
        // 宿主 Async.run(...).get() 阻塞期间调度，会导致 category/search 等
        // 需要真实网络的接口 Promise 永远 pending → 最终返回 null。
        opt.async = false;
        const r = await globalThis.http(String(url), opt) || {};
        const hs = {};
        const rh = r.headers || {};
        Object.keys(rh).forEach((k) => { hs[k] = Array.isArray(rh[k]) ? rh[k].join(', ') : String(rh[k]); });
        hs.status = 'HTTP/1.1 ' + (r.code || r.status || 200);
        let content = r.content != null ? r.content : (r.body != null ? r.body : '');
        if (o.buffer === 1) {
            // Uint8Array 二进制：宿主 content 通常是字符串，按 byte 拆
            if (typeof content === 'string') {
                const arr = new Uint8Array(content.length);
                for (let i = 0; i < content.length; i++) arr[i] = content.charCodeAt(i) & 255;
                content = arr;
            }
        } else if (o.buffer === 2) {
            if (typeof content !== 'string') content = String(content || '');
        }
        console.log('[dr3-host] req OK ' + url + ' code=' + (r.code || r.status || 200) + ' len=' + (typeof content === 'string' ? content.length : 'bin'));
        return { content: content, headers: hs };
    } catch (e) {
        console.log('[dr3-host] req ERR ' + url + ' :: ' + ((e && e.message) || e));
        return { content: '', headers: { error: String((e && e.message) || e) } };
    }
}

function simpleStore(siteKey) {
    const ns = siteKey || '__dr3__';
    const k = (key) => ns + '|' + String(key);
    return {
        get(key, def) {
            try {
                const v = globalThis.local.get(ns, k(key));
                return (v == null || v === '') ? def : v;
            } catch (e) { return def; }
        },
        set(key, value) {
            try { globalThis.local.set(ns, k(key), String(value)); } catch (e) {}
        },
        delete(key) { try { globalThis.local.delete(ns, k(key)); } catch (e) {} },
    };
}

// 宿主 loadAsset：读取随源分发的本地配套资产（wasm 胶水/_lib.*.js 等）。
// 相对路径以源文件（__DR3_API__）同目录为基准解析，兼容 file:// 与绝对路径。
function hostLoadAsset(path) {
    try {
        if (!path) return '';
        const src = globalThis.__DR3_API__ || '';
        const rel = String(path);
        // 相对路径（./xxx 或裸名）→ 相对源文件目录
        let resolved = rel;
        if (!/^(https?:)?\/\//i.test(rel) && !/^file:/i.test(rel) && !rel.startsWith('/') && src) {
            const dir = src.replace(/[?#].*$/, '').replace(/[^/]*$/, '');
            resolved = dir + rel.replace(/^\.\//, '');
        }
        const fn = globalThis.readAsset;
        return (typeof fn === 'function') ? fn(resolved) : '';
    } catch (e) {
        return '';
    }
}
export function makeDr3Host(siteKey) {
    const P = globalThis; // htmlParser.js 已把 pdfh/pdfa/pd/pdfl 挂到 globalThis
    const host = {
        engine: 'quickjs-android',
        version: '1.0',
        req: hostReq,
        pdfh: (html, parse, base) => P.pdfh(html, parse, base || ''),
        pdfa: (html, parse) => P.pdfa(html, parse),
        pd: (html, parse, base) => P.pd(html, parse, base || ''),
        pdfl: (html, parse, lt, lu, my) => P.pdfl(html, parse, lt, lu, my || ''),
        store: simpleStore(siteKey),
        log: (...args) => { try { console.log('[dr3]', ...args); } catch (e) {} },
        getProxy: () => '',
        loadAsset: hostLoadAsset,
        wasm: (typeof WebAssembly !== 'undefined') ? 'native' : 'none',
        action: true,
    };
    const rt = new Runtime(host);
    try { exposeRuntimeGlobals(rt); } catch (e) {}
    // 补齐 drpy3 源常用的 Node/Web 标准全局（Buffer/URL/crypto/zlib/TextDecoder/模板）。
    // 必须在 exposeRuntimeGlobals 之后：aesX/desX 由它注入，这里再做 null 健壮包装。
    try { installCompat(); } catch (e) { try { console.log('[dr3-host] installCompat ERR ' + ((e && e.message) || e)); } catch (_) {} }
    return rt;
}

export function getRuntime(siteKey) {
    if (!_rts[siteKey]) _rts[siteKey] = makeDr3Host(siteKey);
    return _rts[siteKey];
}

// 执行一个 dr3 源接口：method ∈ init/home/homeVod/category/search/detail/play
export async function runDr3(sourceCode, method, args, siteKey) {
    const rt = getRuntime(siteKey);
    const src = await rt.load(sourceCode, { key: siteKey, path: siteKey + '.js', drpy3: true });
    if (typeof src[method] !== 'function') throw new Error('dr3 method not found: ' + method);
    return await src[method].apply(src, args || []);
}
