// catvod.js —— 新格式 Spider 基类兼容层
// 让 `import { Spider } from 'catvod'` 的源能在 FongMiTV QuickJS 运行时工作。
// 依赖：utils/crypto-js.js、utils/jsencrypt.min.js（UMD，挂 globalThis）
import './utils/crypto-js.js';
import './utils/jsencrypt.min.js';

const _CryptoJS = globalThis.CryptoJS;
const _JSEncrypt = globalThis.JSEncrypt;

function _encUtf8(s) { return _CryptoJS.enc.Utf8.parse(String(s == null ? '' : s)); }
function _hexToWord(s) { return _CryptoJS.enc.Hex.parse(String(s || '')); }
function _out(wordArray, encoding) {
    return encoding === 'hex'
        ? wordArray.toString(_CryptoJS.enc.Hex)
        : wordArray.toString(_CryptoJS.enc.Base64);
}

// 规范化请求参数：适配宿主 http(url, {method, headers, data, body, postType})
// 宿主规则：data+postType=json|form|form-data；body+Content-Type 则原样发送。
function __normReq(opts) {
    const o = Object.assign({}, opts || {});
    const isStr = (v) => typeof v === 'string';
    if (o.data !== undefined && o.data !== null) {
        if (isStr(o.data)) {
            // 字符串数据：原样作为 body 发送，避免 Json.toMap 失败/二次编码
            const ct = (o.headers && (o.headers['Content-Type'] || o.headers['content-type']))
                || 'application/x-www-form-urlencoded';
            o.body = o.data;
            o.headers = Object.assign({}, o.headers || {});
            if (!o.headers['Content-Type'] && !o.headers['content-type']) o.headers['Content-Type'] = ct;
            delete o.data;
        } else {
            if (!o.postType) o.postType = 'json';
            if (o.postType === 'form') {
                const m = {};
                Object.keys(o.data).forEach((k) => { m[k] = String(o.data[k]); });
                o.data = m;
            }
        }
    }
    // 瓜子源使用 data 作为 form 字符串但未指定方法时保持默认(get)；POST 由调用方指定
    return o;
}

// 兼容 this.crypto
function makeCrypto() {
    return {
        md5(s) { return _CryptoJS.MD5(String(s == null ? '' : s)).toString(_CryptoJS.enc.Hex); },
        sha1(s) { return _CryptoJS.SHA1(String(s == null ? '' : s)).toString(_CryptoJS.enc.Hex); },
        sha256(s) { return _CryptoJS.SHA256(String(s == null ? '' : s)).toString(_CryptoJS.enc.Hex); },
        base64Encode(s) { return _encUtf8(s).toString(_CryptoJS.enc.Base64); },
        base64Decode(s) { return _CryptoJS.enc.Base64.parse(String(s || '')).toString(_CryptoJS.enc.Utf8); },
        hmac(alg, data, key) {
            const a = String(alg || 'sha256').toLowerCase();
            const fn = a === 'md5' ? _CryptoJS.HmacMD5 : (a === 'sha1' ? _CryptoJS.HmacSHA1 : _CryptoJS.HmacSHA256);
            return fn(_encUtf8(data), _encUtf8(key)).toString(_CryptoJS.enc.Hex);
        },
        aesEncrypt(input, key, iv, opt) {
            opt = opt || {};
            const cfg = { mode: _CryptoJS.mode.CBC, padding: _CryptoJS.pad.Pkcs7 };
            if (iv) cfg.iv = (typeof iv === 'string') ? _encUtf8(iv) : iv;
            else cfg.mode = _CryptoJS.mode.ECB;
            const cipher = _CryptoJS.AES.encrypt(String(input), _encUtf8(key), cfg);
            // AES.encrypt 返回 CipherParams，ciphertext 是原始密文 wordArray
            return _out(cipher.ciphertext, opt.outputEncoding);
        },
        aesDecrypt(input, key, iv, opt) {
            opt = opt || {};
            const cfg = { mode: _CryptoJS.mode.CBC, padding: _CryptoJS.pad.Pkcs7 };
            if (iv) cfg.iv = (typeof iv === 'string') ? _encUtf8(iv) : iv;
            else cfg.mode = _CryptoJS.mode.ECB;
            const raw = opt.inputEncoding === 'hex' ? _hexToWord(input) : _CryptoJS.enc.Base64.parse(String(input));
            const decrypted = _CryptoJS.AES.decrypt({ ciphertext: raw }, _encUtf8(key), cfg);
            return decrypted.toString(_CryptoJS.enc.Utf8);
        },
        rsaEncrypt(input, publicKey) {
            // 优先走宿主 Java Crypto.rsa（Global.rsaX）：明确支持 X509 公钥 + PKCS1 padding
            if (typeof globalThis.rsaX === 'function') {
                const r = globalThis.rsaX('RSA/PKCS1', true, true, String(input), false, publicKey, true);
                if (typeof r === 'string' && r.length) return r;
            }
            if (!_JSEncrypt) throw new Error('JSEncrypt not loaded');
            const e = new _JSEncrypt();
            e.setPublicKey(publicKey);
            const r = e.encrypt(String(input));
            if (r === false) throw new Error('RSA encrypt failed');
            return r;
        },
        rsaDecrypt(input, privateKey) {
            // 关键：JSEncrypt 仅可靠支持 PKCS#1(BEGIN RSA PRIVATE KEY)；
            // 瓜子源私钥是 PKCS#8(BEGIN PRIVATE KEY)，必须走宿主 Java PKCS8EncodedKeySpec。
            if (typeof globalThis.rsaX === 'function') {
                const r = globalThis.rsaX('RSA/PKCS1', false, false, String(input), true, privateKey, false);
                if (typeof r === 'string' && r.length) return r;
            }
            if (!_JSEncrypt) throw new Error('JSEncrypt not loaded');
            const e = new _JSEncrypt();
            e.setPrivateKey(privateKey);
            const r = e.decrypt(String(input));
            if (r === false) throw new Error('RSA decrypt failed');
            return r;
        },
    };
}

// 兼容 this.fields：fieldsDef -> {class, filters}
function buildFields(defs) {
    const classes = [], filters = [];
    let defaultCategory = '';
    (defs || []).forEach((d) => {
        const options = (d.options || []).map((o) => ({ label: o.label, value: o.value }));
        if (d.key === 'category' || d.key === 'class') {
            options.forEach((o) => classes.push({ type_id: o.value, type_name: o.label }));
            defaultCategory = String(d.default != null ? d.default : (options.length ? options[0].value : ''));
        } else {
            const dv = d.value != null ? d.value : (d.default != null ? d.default : (options.length ? options[0].value : ''));
            filters.push({ key: d.key, name: d.name || d.label || d.key, value: String(dv), options: options });
        }
    });
    return { class: classes, filters: filters, defaultCategory: defaultCategory };
}

// 兼容 this.mapItem：{id,title,poster,subtitle,...} -> TVBox VOD 卡片
function mapItem(item) {
    const o = item || {};
    return {
        vod_id: o.id != null ? o.id : (o.vod_id || ''),
        vod_name: o.title != null ? o.title : (o.vod_name || ''),
        vod_pic: o.poster != null ? o.poster : (o.vod_pic || ''),
        vod_remarks: o.subtitle != null ? o.subtitle : (o.vod_remarks || ''),
        vod_actor: o.actor || o.vod_actor || '',
        vod_director: o.director || o.vod_director || '',
        vod_area: o.area || o.vod_area || '',
        vod_lang: o.lang || o.vod_lang || '',
        vod_year: o.year || o.vod_year || '',
        type_name: o.type || o.type_name || '',
        vod_content: o.content || o.vod_content || '',
    };
}

// Spider 基类
export class Spider {
    constructor(cfg) {
        this.cfg = cfg || {};
        this.crypto = makeCrypto();
        const self = this;
        this._memCache = {}; this._netCache = {}; this._inflight = {};
        this._cursors = {}; this._cacheGen = 0;
        this._aborted = false; this._abortReason = null; this._signalListeners = [];

        // ---- cache ----
        this.cache = {
            get(key) {
                const e = self._memCache[key]; if (!e) return null;
                if (e.exp > 0 && Date.now() > e.exp) { delete self._memCache[key]; return null; }
                const v = e.v; return (v && typeof v === 'object') ? JSON.parse(JSON.stringify(v)) : v;
            },
            set(key, value, seconds) {
                const s = Number(seconds) || 0;
                self._memCache[key] = { v: value, exp: s > 0 ? Date.now() + s * 1000 : 0 };
            },
            delete(key) { delete self._memCache[key]; },
            clear() { self._memCache = {}; self._inflight = {}; },
            wrap(key, ttl, loader) {
                const hit = this.get(key); if (hit != null) return Promise.resolve(hit);
                if (self._inflight[key]) return self._inflight[key];
                const p = Promise.resolve().then(loader).then((v) => {
                    this.set(key, v, ttl); delete self._inflight[key]; return v;
                }).catch((e) => { delete self._inflight[key]; throw e; });
                self._inflight[key] = p; return p;
            },
            seconds(x) { const n = Number(x) || 0; return n > 1000 ? Math.round(n / 1000 * 100) / 100 : n; },
            get generation() { return self._cacheGen; },
            bump() { self._cacheGen++; self._memCache = {}; self._inflight = {}; self._netCache = {}; return self._cacheGen; },
        };

        // ---- signal ----
        this.signal = {
            get aborted() { return self._aborted; },
            get reason() { return self._abortReason; },
            abort(reason) {
                self._aborted = true; self._abortReason = reason || 'aborted';
                self._signalListeners.slice().forEach((fn) => { try { fn(self.signal); } catch (e) {} });
            },
            throwIfAborted() { if (self._aborted) throw new Error(String(self._abortReason || 'aborted')); },
            addListener(fn) { self._signalListeners.push(fn); },
        };

        this.local = {
            get: async (key) => {
                try {
                    const v = globalThis.local.get(this._siteKey(), key);
                    if (!v) return null;
                    try { return JSON.parse(v); } catch (e) { return v; }
                } catch (e) { return null; }
            },
            set: async (key, value) => {
                try {
                    const v = (typeof value === 'string') ? value : JSON.stringify(value);
                    globalThis.local.set(this._siteKey(), key, v);
                } catch (e) {}
            },
            delete: async (key) => {
                try { globalThis.local.delete(this._siteKey(), key); } catch (e) {}
            },
        };
        this.store = this.local;
        this.net = {
            req: (url, options) => globalThis.http(url, __normReq(options)),
            get: (url, options) => globalThis.http(url, __normReq(Object.assign({ method: 'get' }, options || {}))),
            post: (url, options) => globalThis.http(url, __normReq(Object.assign({ method: 'post' }, options || {}))),
            json: async (url, options) => {
                const r = await this.net.req(url, options);
                if (!r || r.error) throw new Error((r && r.error) || 'request failed');
                const code = Number(r.code || r.status || 200);
                if (code < 200 || code >= 300) throw new Error('HTTP ' + code);
                const t = r.content != null ? r.content : r.body;
                if (typeof t !== 'string') return t;
                try { return JSON.parse(t); } catch (e) { throw new Error('invalid JSON'); }
            },
            batch: (list, mapper, concurrency) => this.net.map(list, mapper, concurrency),
            map: async (list, mapper, concurrency) => {
                const arr = Array.isArray(list) ? list : [];
                const fn = typeof mapper === 'function' ? mapper.bind(self) : (x) => x;
                const out = new Array(arr.length); let idx = 0;
                const limit = Math.max(1, Math.min(Number(concurrency) || 4, arr.length || 1));
                const worker = async () => { while (idx < arr.length) { const i = idx++; out[i] = await fn(arr[i], i); } };
                const workers = []; for (let i = 0; i < limit; i++) workers.push(worker());
                await Promise.all(workers); return out;
            },
            cached: async (key, opts, loader) => {
                const ttl = Number((opts || {}).ttl) || 300000;
                const e = self._netCache[key];
                if (e && Date.now() < e.exp) return e.v;
                const v = await loader(); self._netCache[key] = { v: v, exp: Date.now() + ttl }; return v;
            },
            refresh: (key, opts, loader) => {
                const ttl = Number((opts || {}).ttl) || 300000;
                Promise.resolve().then(loader).then((v) => { self._netCache[key] = { v: v, exp: Date.now() + ttl }; }).catch(() => {});
                return null;
            },
            peek: (key) => { const e = self._netCache[key]; return e ? e.v : null; },
            clearCache: (key) => { if (key) delete self._netCache[key]; else self._netCache = {}; },
            session: () => {
                const jar = {};
                const request = (method) => async (url, options) => {
                    const o = __normReq(Object.assign({ method: method }, options || {}));
                    o.headers = Object.assign({}, o.headers || {});
                    const m = String(url).match(/^https?:\/\/[^/]+/); const org = m ? m[0] : '';
                    if (jar[org]) o.headers.Cookie = jar[org];
                    const r = await globalThis.http(url, o);
                    const hs = (r && r.headers) || {}; const sc = hs['Set-Cookie'] || hs['set-cookie'];
                    if (sc) jar[org] = String(sc).split(';')[0];
                    return r;
                };
                return { get: request('get'), post: request('post'), close: () => { for (const k in jar) delete jar[k]; } };
            },
            sleep: (ms) => new Promise((resolve) => { if (typeof setTimeout === 'function') setTimeout(resolve, Number(ms) || 0); else resolve(); }),
        };

        // ---- http：get/post（query/timeoutMs/responseType）----
        const httpCall = (method) => async (url, options) => {
            const o = options || {}; let u = String(url || '');
            const q = o.query || o.params;
            if (q && typeof q === 'object') {
                const s = Object.keys(q).filter((k) => q[k] != null && q[k] !== '')
                    .map((k) => encodeURIComponent(k) + '=' + encodeURIComponent(q[k])).join('&');
                if (s) u += (u.indexOf('?') >= 0 ? '&' : '?') + s;
            }
            const init = Object.assign({}, o, { method: method });
            if (o.text != null && o.body == null && o.data == null) init.body = o.text;
            if (o.timeoutMs != null && o.timeout == null) init.timeout = o.timeoutMs;
            const r = await this.net.req(u, init) || {};
            let data = r.content != null ? r.content : r.body;
            if ((o.responseType === 'json' || o.dataType === 'json') && typeof data === 'string') {
                try { data = JSON.parse(data); } catch (e) {}
            }
            return { status: Number(r.code || r.status) || 0, data: data, headers: r.headers || {}, content: r.content };
        };
        this.http = { get: httpCall('get'), post: httpCall('post') };

        // ---- browser / capabilities / dialog / js ----
        this.capabilities = {
            browserSession: typeof globalThis.browserRun === 'function',
            jsEval: true,
            dialog: typeof globalThis.dialog === 'function',
        };
        this.browser = {
            run: async (spec) => {
                if (typeof globalThis.browserRun === 'function') return await globalThis.browserRun(spec);
                return { outcome: 'unavailable', reason: 'host has no browserSession' };
            },
        };
        this.dialog = async (spec, callback) => {
            if (typeof globalThis.dialog === 'function') return await globalThis.dialog(spec, callback);
            return null;
        };
        this.js = {
            eval: (code, opts) => {
                const g = (opts && opts.globals) || {};
                const keys = Object.keys(g); const vals = keys.map((k) => g[k]);
                try {
                    const f = Function.apply(null, keys.concat(['return (' + String(code) + ');']));
                    return f.apply(null, vals);
                } catch (e) { return eval(String(code)); }
            },
        };
    }
    get siteKey() { return this._siteKey(); }
    _siteKey() {
        if (this.cfg && this.cfg.skey) return String(this.cfg.skey);
        if (this.cfg && this.cfg.siteKey) return String(this.cfg.siteKey);
        return '__catvod__';
    }
    async init(cfg) {
        if (cfg && typeof cfg === 'object') this.cfg = Object.assign(this.cfg, cfg);
    }
    fields(defs) { return buildFields(defs); }
    buildFilterFields(defs) { return buildFields(defs); }
    categoryFilters(tid, extend, defs) {
        const out = {};
        (defs || []).forEach((d) => {
            if (d.key === 'category' || d.key === 'class') return;
            const options = d.options || [];
            let v = (extend && extend[d.key] != null && extend[d.key] !== '') ? extend[d.key] : null;
            if (v == null) v = d.default != null ? d.default : (d.value != null ? d.value : (options.length ? options[0].value : ''));
            out[d.key] = v;
        });
        out.category = String(tid != null && tid !== '' ? tid : (this.defaultCategory || ''));
        return out;
    }
    mapItem(item) { return mapItem(item); }
    mapListResult(res) {
        const r = res || {};
        const items = r.items || r.list || [];
        const next = r.nextCursor != null ? r.nextCursor : (r.next != null ? r.next : null);
        return { list: items.map((it) => this.mapItem(it)), next: next, hasMore: next != null };
    }
    page(items, opts) {
        const o = opts || {};
        const list = (items || []).map((it) => (it && it.vod_id != null ? it : this.mapItem(it)));
        const pg = Number(o.page) || 1;
        const limit = Number(o.limit) || list.length || 20;
        const hasNext = o.hasNext === true;
        return { list: list, page: pg, pagecount: hasNext ? 999 : pg, limit: limit, total: hasNext ? 999999 : list.length };
    }
    packGroups(groups, contentId) {
        const froms = [], plays = [];
        (groups || []).forEach((g) => {
            froms.push(g.name || g.id || '');
            plays.push((g.episodes || []).map((e) =>
                String(e.name || e.id || '') + '$' + contentId + '@@' + g.id + '@@' + e.id).join('#'));
        });
        return { vod_play_from: froms.join('$$'), vod_play_url: plays.join('$$') };
    }
    unpackPlay(id) {
        const p = String(id == null ? '' : id).split('@@');
        return { contentId: p[0] || '', groupId: p[1] || '', episodeId: p[2] || '' };
    }
    async cursorPage(key, pg, fetcher, opts) {
        const o = opts || {}; const cache = o.cache || this.cache;
        const ttl = Number(o.ttl) || 0; const page = Math.max(1, Number(pg) || 1);
        const state = this._cursors[key] || { cursors: [null], ended: false };
        this._cursors[key] = state;
        if (page > 1 && state.ended) return { items: [], cursor: null, nextCursor: null, hasMore: false, ended: true };
        if (page > state.cursors.length) state.cursors[page - 1] = String(page);
        const cursor = state.cursors[page - 1];
        const ck = '__cursor|' + key + '|' + page;
        if (ttl > 0 && cache) { const hit = cache.get(ck); if (hit) return hit; }
        const res = (await fetcher(cursor)) || {};
        const items = res.items || [];
        const next = res.nextCursor != null ? res.nextCursor : (res.next != null ? res.next : null);
        if (next != null) state.cursors[page] = next; else state.ended = true;
        const out = { items: items, cursor: cursor, nextCursor: next, hasMore: next != null, ended: state.ended };
        if (ttl > 0 && cache) cache.set(ck, out, ttl);
        return out;
    }
    cursorReset(key) { if (key) delete this._cursors[key]; else this._cursors = {}; return true; }
    proxyUrl(params) {
        const p = params || {}; const base = (this.cfg && this.cfg.proxyUrl) || '';
        if (!base) return '';
        const q = Object.keys(p).filter((k) => p[k] != null && p[k] !== '')
            .map((k) => encodeURIComponent(k) + '=' + encodeURIComponent(p[k])).join('&');
        return base + (base.indexOf('?') >= 0 ? '&' : '?') + q;
    }
    proxy(params) { return [200, 'text/plain', '']; }
    danmaku(id, emit) { return () => {}; }
    isVideoFormat(url) { return /\.(mp4|mkv|avi|mov|flv|webm|m3u8|ts|wmv|rmvb|mpg|mpeg)(\?|$)/i.test(String(url || '')); }
    manualVideoCheck() { return false; }
    destroy() { this.cache.clear(); this.net.clearCache(); }
    // 子类可选覆盖
    async homeContent() { return { class: [], filters: [], list: [] }; }
    async homeVideoContent() { return { list: [] }; }
    async categoryContent() { return { list: [], page: 1, pagecount: 1, limit: 20, total: 0 }; }
    async detailItem(id) { return { list: [mapItem({ id: id })] }; }
    async detailContent(ids) {
        const arr = Array.isArray(ids) ? ids : (ids != null && ids !== '' ? [ids] : []);
        if (!arr.length) return { list: [] };
        const responses = await this.net.map(arr, this.detailItem, 4);
        return Object.assign({}, responses[0], { list: responses.reduce((a, r) => a.concat(r.list || []), []) });
    }
    async searchContent() { return { list: [], page: 1, pagecount: 1, limit: 20, total: 0 }; }
    async playerContent() { return { parse: 0, playUrl: '', url: '' }; }
    async actionContent(action, value) { return { ok: false, error: 'unknown action' }; }
    async action(action, value) {
        if (typeof this.actionContent === 'function' && this.actionContent !== Spider.prototype.actionContent)
            return await this.actionContent(action, value);
        return { ok: false, error: 'unknown action' };
    }
    async liveContent() { return ''; }
}

export default Spider;
