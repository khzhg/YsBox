// dr3-compat.js —— drpy3 标准 API 兼容层（FongMiTV QuickJS）
// 目标：补齐 drpy3 源常用、但 QuickJS 沙箱未注入的 Node/Web 标准全局：
//   Buffer / TextDecoder / URL / URLSearchParams / crypto(createHash|subtle|randomBytes) / zlib / 模板
// 依赖已由 drpy-core-lite / exposeRuntimeGlobals 注入的全局：
//   CryptoJS / pako / jinja / md5 / TextEncoder
// 用法：由 dr3_host.js 在 makeDr3Host() 中调用 installCompat()（幂等）。

// ---------- 通用字节工具 ----------
const B64C = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
function bytesToBase64(bytes) {
    let out = '', i = 0;
    const len = bytes.length;
    while (i < len) {
        const b0 = bytes[i++], b1 = i < len ? bytes[i++] : -1, b2 = i < len ? bytes[i++] : -1;
        out += B64C[b0 >> 2];
        out += B64C[((b0 & 3) << 4) | ((b1 < 0 ? 0 : b1) >> 4)];
        out += b1 < 0 ? '=' : B64C[((b1 & 15) << 2) | ((b2 < 0 ? 0 : b2) >> 6)];
        out += b2 < 0 ? '=' : B64C[b2 & 63];
    }
    return out;
}
function base64ToBytes(str) {
    const s = String(str == null ? '' : str).replace(/[^A-Za-z0-9+/=]/g, '');
    const out = [];
    for (let i = 0; i < s.length; i += 4) {
        const c0 = B64C.indexOf(s[i]), c1 = B64C.indexOf(s[i + 1]);
        const c2 = B64C.indexOf(s[i + 2]), c3 = B64C.indexOf(s[i + 3]);
        if (c0 < 0) break;
        out.push((c0 << 2) | (c1 < 0 ? 0 : c1 >> 4));
        if (c2 >= 0) out.push(((c1 & 15) << 4) | (c2 >> 2));
        if (c3 >= 0) out.push(((c2 & 3) << 6) | c3);
    }
    return new Uint8Array(out);
}
function hexToBytes(hex) {
    const s = String(hex == null ? '' : hex).replace(/[^0-9a-fA-F]/g, '');
    const out = new Uint8Array(Math.floor(s.length / 2));
    for (let i = 0; i < out.length; i++) out[i] = parseInt(s.substr(i * 2, 2), 16) & 255;
    return out;
}
function bytesToHex(bytes) {
    let out = '';
    for (let i = 0; i < bytes.length; i++) out += ('0' + (bytes[i] & 255).toString(16)).slice(-2);
    return out;
}
function utf8Encode(str) {
    if (typeof TextEncoder !== 'undefined') {
        try { return new TextEncoder().encode(String(str)); } catch (e) {}
    }
    const s = String(str), out = [];
    for (let i = 0; i < s.length; i++) {
        let cp = s.charCodeAt(i);
        if (cp >= 0xD800 && cp <= 0xDBFF && i + 1 < s.length) {
            const lo = s.charCodeAt(i + 1);
            if (lo >= 0xDC00 && lo <= 0xDFFF) { cp = 0x10000 + ((cp - 0xD800) << 10) + (lo - 0xDC00); i++; }
        }
        if (cp < 0x80) out.push(cp);
        else if (cp < 0x800) out.push(0xC0 | (cp >> 6), 0x80 | (cp & 63));
        else if (cp < 0x10000) out.push(0xE0 | (cp >> 12), 0x80 | ((cp >> 6) & 63), 0x80 | (cp & 63));
        else out.push(0xF0 | (cp >> 18), 0x80 | ((cp >> 12) & 63), 0x80 | ((cp >> 6) & 63), 0x80 | (cp & 63));
    }
    return new Uint8Array(out);
}
function utf8Decode(bytes) {
    let out = '', i = 0;
    const len = bytes.length;
    while (i < len) {
        const b0 = bytes[i++];
        if (b0 < 0x80) { out += String.fromCharCode(b0); }
        else if (b0 < 0xE0) { out += String.fromCharCode(((b0 & 0x1F) << 6) | ((bytes[i++] & 63))); }
        else if (b0 < 0xF0) { out += String.fromCharCode(((b0 & 0x0F) << 12) | ((bytes[i++] & 63) << 6) | (bytes[i++] & 63)); }
        else {
            let cp = ((b0 & 0x07) << 18) | ((bytes[i++] & 63) << 12) | ((bytes[i++] & 63) << 6) | (bytes[i++] & 63);
            cp -= 0x10000;
            out += String.fromCharCode(0xD800 + (cp >> 10), 0xDC00 + (cp & 0x3FF));
        }
    }
    return out;
}
function toBytes(data, enc) {
    if (data == null || data === '') return new Uint8Array(0);
    if (typeof data === 'number') return new Uint8Array(Math.max(0, data | 0));
    if (data instanceof Uint8Array) {
        return (data.byteOffset === 0 && data.byteLength === data.buffer.byteLength)
            ? new Uint8Array(data) : new Uint8Array(data.buffer, data.byteOffset, data.byteLength);
    }
    if (Array.isArray(data)) return new Uint8Array(data);
    if (typeof data === 'string') {
        const e = String(enc || 'utf8').toLowerCase().replace('utf-8', 'utf8');
        if (e === 'base64' || e === 'base64url') return base64ToBytes(data);
        if (e === 'hex') return hexToBytes(data);
        if (e === 'latin1' || e === 'binary') { const r = new Uint8Array(data.length); for (let i = 0; i < data.length; i++) r[i] = data.charCodeAt(i) & 255; return r; }
        return utf8Encode(data);
    }
    if (typeof data === 'object' && data.buffer instanceof ArrayBuffer) return new Uint8Array(data.buffer, data.byteOffset || 0, data.byteLength);
    return new Uint8Array(0);
}

// ---------- Buffer（基于 Uint8Array 的工厂函数实现，避开 QuickJS 子类化内置类型的兼容问题） ----------
function installBuffer(g) {
    if (typeof g.Buffer !== 'undefined') return;
    // 给任意 Uint8Array 附加 Buffer 方法（原地），返回它本身
    function wrap(u8) {
        u8.__isBuffer = true;
        if (!u8._bufMethods) {
            u8._bufMethods = true;
            u8.toString = function (enc) {
                const e = String(enc || 'utf8').toLowerCase().replace('utf-8', 'utf8');
                if (e === 'hex') return bytesToHex(this);
                if (e === 'base64' || e === 'base64url') return bytesToBase64(this);
                if (e === 'latin1' || e === 'binary') { let s = ''; for (let i = 0; i < this.length; i++) s += String.fromCharCode(this[i]); return s; }
                return utf8Decode(this);
            };
            u8.equals = function (other) {
                const b = toBytes(other);
                if (b.length !== this.length) return false;
                for (let i = 0; i < this.length; i++) if (this[i] !== b[i]) return false;
                return true;
            };
            u8.slice = function (start, end) { return Buffer.from(new Uint8Array(this).slice(start, end)); };
            u8.subarray = function (start, end) { return wrap(new Uint8Array(this.buffer, this.byteOffset + (start || 0), end == null ? this.byteLength - (start || 0) : end - (start || 0))); };
            u8.toJSON = function () { return { type: 'Buffer', data: Array.from(this) }; };
        }
        return u8;
    }
    const Buffer = function (data, enc) { return wrap(toBytes(data, enc)); };
    Buffer.from = function (data, enc) { return wrap(toBytes(data, enc)); };
    Buffer.alloc = function (size, fill) {
        const b = wrap(new Uint8Array(Math.max(0, size | 0)));
        if (fill != null) b.fill(typeof fill === 'string' ? fill.charCodeAt(0) & 255 : (fill | 0));
        return b;
    };
    Buffer.allocUnsafe = function (size) { return wrap(new Uint8Array(Math.max(0, size | 0))); };
    Buffer.isBuffer = function (o) { return !!(o && o.__isBuffer); };
    Buffer.byteLength = function (s, enc) { return toBytes(s, enc).length; };
    Buffer.concat = function (list, total) {
        list = list || [];
        let len = 0;
        for (let i = 0; i < list.length; i++) len += (list[i] && list[i].length) || 0;
        const n = total == null ? len : Math.min(total, len);
        const out = wrap(new Uint8Array(n));
        let off = 0;
        for (let i = 0; i < list.length && off < n; i++) {
            const part = toBytes(list[i]);
            const take = Math.min(part.length, n - off);
            for (let j = 0; j < take; j++) out[off + j] = part[j];
            off += take;
        }
        return out;
    };
    g.Buffer = Buffer;
}

// ---------- TextDecoder（原生缺失时兜底；原生存在则保留） ----------
function installTextDecoder(g) {
    if (typeof g.TextDecoder !== 'undefined') return;
    g.TextDecoder = class TextDecoder {
        constructor(encoding, options) { this.encoding = String(encoding || 'utf-8').toLowerCase(); this.fatal = !!(options && options.fatal); }
        decode(bytes, options) {
            if (bytes == null) return '';
            const b = toBytes(bytes);
            if (this.encoding === 'utf-8' || this.encoding === 'utf8' || this.encoding === 'unicode-1-1-utf-8') return utf8Decode(b);
            if (options && options.stream) return utf8Decode(b);
            // 其他编码（gbk 等）：尽力用 TextEncoder 逆向不可行时回退 latin1
            let s = ''; for (let i = 0; i < b.length; i++) s += String.fromCharCode(b[i]);
            return s;
        }
        get encodingName() { return this.encoding; }
    };
}

// ---------- URLSearchParams / URL ----------
function installURL(g) {
    if (typeof g.URLSearchParams === 'undefined') {
        g.URLSearchParams = class URLSearchParams {
            constructor(init) {
                this._p = [];
                this._onChange = null;
                if (typeof init === 'string') {
                    let s = init.replace(/^\?/, '');
                    s.split('&').forEach((kv) => {
                        if (!kv) return;
                        const i = kv.indexOf('=');
                        const k = i < 0 ? kv : kv.slice(0, i), v = i < 0 ? '' : kv.slice(i + 1);
                        this._p.push([safeDecode(k), safeDecode(v)]);
                    });
                } else if (init && typeof init === 'object') {
                    Object.keys(init).forEach((k) => {
                        const v = init[k];
                        if (Array.isArray(v)) v.forEach((x) => this._p.push([k, String(x)]));
                        else this._p.push([k, String(v)]);
                    });
                }
            }
            _emit() { if (typeof this._onChange === 'function') this._onChange(); }
            get(k) { const e = this._p.find((p) => p[0] === k); return e ? e[1] : null; }
            getAll(k) { return this._p.filter((p) => p[0] === k).map((p) => p[1]); }
            has(k) { return this._p.some((p) => p[0] === k); }
            set(k, v) {
                const idx = this._p.findIndex((p) => p[0] === k);
                if (idx >= 0) {
                    this._p[idx][1] = String(v);
                    for (let i = this._p.length - 1; i > idx; i--) if (this._p[i][0] === k) this._p.splice(i, 1);
                } else this._p.push([k, String(v)]);
                this._emit();
            }
            append(k, v) { this._p.push([k, String(v)]); this._emit(); }
            delete(k) { this._p = this._p.filter((p) => p[0] !== k); this._emit(); }
            sort() { this._p.sort((a, b) => a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0); this._emit(); }
            forEach(cb, thisArg) { this._p.forEach((p) => cb.call(thisArg, p[1], p[0], this)); }
            keys() { return this._p.map((p) => p[0]); }
            values() { return this._p.map((p) => p[1]); }
            entries() { return this._p.map((p) => [p[0], p[1]]); }
            [Symbol.iterator]() { return this.entries()[Symbol.iterator](); }
            toString() { return this._p.map((p) => encodeURIComponent(p[0]) + '=' + encodeURIComponent(p[1])).join('&'); }
        };
    }
    if (typeof g.URL === 'undefined') {
        g.URL = class URL {
            constructor(url, base) {
                let u = String(url == null ? '' : url);
                if (base && !/^[A-Za-z][A-Za-z0-9+.-]*:/.test(u)) u = new URL(String(base))._resolve(u);
                const m = /^([A-Za-z][A-Za-z0-9+.-]*):\/\/([^\/?#]*)([^?#]*)(\?[^#]*)?(#.*)?$/.exec(u);
                if (m) {
                    this.protocol = m[1] + ':';
                    this.host = m[2] || '';
                    const hi = this.host.indexOf(':');
                    this.hostname = hi < 0 ? this.host : this.host.slice(0, hi);
                    this.port = hi < 0 ? '' : this.host.slice(hi + 1);
                    this.pathname = m[3] || '/';
                    this._search = m[4] || '';
                    this.hash = m[5] || '';
                } else {
                    this.protocol = ''; this.host = ''; this.hostname = ''; this.port = '';
                    this.pathname = u.split('?')[0].split('#')[0] || '';
                    this._search = (u.indexOf('?') >= 0 ? '?' + u.split('?')[1].split('#')[0] : '');
                    this.hash = (u.indexOf('#') >= 0 ? '#' + u.split('#')[1] : '');
                }
                const self = this;
                this.searchParams = new g.URLSearchParams(this._search);
                this.searchParams._onChange = () => {
                    const q = self.searchParams.toString();
                    self._search = q ? '?' + q : '';
                };
            }
            _resolve(rel) {
                if (/^[A-Za-z][A-Za-z0-9+.-]*:/.test(rel)) return rel;
                if (rel.indexOf('//') === 0) return (this.protocol || 'https:') + rel;
                if (rel.charAt(0) === '/') return this.protocol + '//' + this.host + normalizePath(rel);
                const dir = this.pathname.replace(/[^/]*$/, '');
                return this.protocol + '//' + this.host + normalizePath(dir + rel);
            }
            get search() { return this._search; }
            set search(v) {
                this._search = String(v || '');
                if (this._search && this._search.charAt(0) !== '?') this._search = '?' + this._search;
                this.searchParams = new g.URLSearchParams(this._search);
                const self = this;
                this.searchParams._onChange = () => { const q = self.searchParams.toString(); self._search = q ? '?' + q : ''; };
            }
            get href() {
                const auth = (this.protocol ? this.protocol + '//' : '') + this.host;
                return auth + this.pathname + this._search + this.hash;
            }
            set href(v) {
                const u = new URL(v);
                this.protocol = u.protocol; this.host = u.host; this.hostname = u.hostname; this.port = u.port;
                this.pathname = u.pathname; this._search = u._search; this.hash = u.hash;
                this.searchParams = u.searchParams;
            }
            toString() { return this.href; }
            toJSON() { return this.href; }
        };
    }
}
function safeDecode(s) { try { return decodeURIComponent(s); } catch (e) { return s; } }
/** 折叠路径中的 . 与 .. 段 */
function normalizePath(p) {
    const segs = String(p || '').split('/');
    const out = [];
    for (let i = 0; i < segs.length; i++) {
        const s = segs[i];
        if (s === '.' || s === '') { if (i === 0) out.push(''); continue; }
        if (s === '..') {
            if (out.length > 1) out.pop();
            continue;
        }
        out.push(s);
    }
    let r = out.join('/');
    if (r.charAt(0) !== '/') r = '/' + r;
    return r || '/';
}

// ---------- crypto（createHash / subtle / randomBytes / getRandomValues） ----------
function installCrypto(g) {
    const C = g.crypto || {};
    const CJ = g.CryptoJS;
    if (typeof C.createHash !== 'function') {
        C.createHash = function (algo) {
            const a = String(algo || 'md5').toLowerCase().replace(/[^a-z0-9]/g, '');
            const chunks = [];
            return {
                update(data, enc) {
                    if (data == null) return this;
                    if (typeof data === 'string') chunks.push(data);
                    else if (typeof g.Buffer !== 'undefined' && g.Buffer.isBuffer(data)) chunks.push(data.toString('utf8'));
                    else if (data instanceof Uint8Array) chunks.push(utf8Decode(data));
                    else chunks.push(String(data));
                    return this;
                },
                digest(enc) {
                    const s = chunks.join('');
                    let hex = '';
                    try {
                        if (a === 'md5') hex = (typeof g.md5 === 'function') ? g.md5(s) : CJ.MD5(s).toString();
                        else if (a === 'sha1') hex = CJ.SHA1(s).toString();
                        else if (a === 'sha256') hex = CJ.SHA256(s).toString();
                        else if (a === 'sha512') hex = CJ.SHA512(s).toString();
                        else if (a === 'sha384') hex = CJ.SHA384(s).toString();
                        else hex = CJ.MD5(s).toString();
                    } catch (e) { hex = ''; }
                    if (enc === 'base64' || enc === 'base64url') return bytesToBase64(hexToBytes(hex));
                    if (enc === 'latin1' || enc === 'binary') { let t = ''; const b = hexToBytes(hex); for (let i = 0; i < b.length; i++) t += String.fromCharCode(b[i]); return t; }
                    if (enc === 'hex' || enc == null) return enc == null ? (typeof g.Buffer !== 'undefined' ? g.Buffer.from(hex, 'hex') : hexToBytes(hex)) : hex;
                    return hex;
                }
            };
        };
    }
    if (!C.subtle) {
        C.subtle = {
            digest(alg, data) {
                return Promise.resolve().then(() => {
                    const name = String((alg && alg.name) || 'SHA-256').toUpperCase().replace(/[^A-Z0-9]/g, '');
                    const b = (data instanceof Uint8Array) ? new Uint8Array(data)
                        : (typeof g.Buffer !== 'undefined' && g.Buffer.isBuffer(data)) ? new Uint8Array(data) : new Uint8Array(0);
                    const s = utf8Decode(b);
                    let hex = '';
                    try {
                        if (name === 'MD5') hex = (typeof g.md5 === 'function') ? g.md5(s) : CJ.MD5(s).toString();
                        else if (name === 'SHA1') hex = CJ.SHA1(s).toString();
                        else if (name === 'SHA384') hex = CJ.SHA384(s).toString();
                        else if (name === 'SHA512') hex = CJ.SHA512(s).toString();
                        else hex = CJ.SHA256(s).toString();
                    } catch (e) { hex = CJ.SHA256(s).toString(); }
                    const out = hexToBytes(hex);
                    return out.buffer.slice(out.byteOffset, out.byteOffset + out.byteLength);
                });
            }
        };
    }
    if (typeof C.randomBytes !== 'function') {
        C.randomBytes = function (n) {
            const b = new Uint8Array(Math.max(0, n | 0));
            for (let i = 0; i < b.length; i++) b[i] = (Math.random() * 256) | 0;
            return (typeof g.Buffer !== 'undefined') ? g.Buffer.from(b) : b;
        };
    }
    if (typeof C.getRandomValues !== 'function') {
        C.getRandomValues = function (arr) { for (let i = 0; i < arr.length; i++) arr[i] = (Math.random() * 256) | 0; return arr; };
    }
    g.crypto = C;
}

// ---------- zlib（基于 pako） ----------
function installZlib(g) {
    if (typeof g.zlib !== 'undefined') return;
    const P = g.pako;
    const z = {};
    if (P && typeof P.gzip === 'function') {
        const wrapSync = (fn) => (data, opt) => { try { return fn(data, opt || {}); } catch (e) { return new Uint8Array(0); } };
        const wrapCb = (fn) => (data, a, b) => {
            let cb = typeof a === 'function' ? a : (typeof b === 'function' ? b : null);
            try {
                const r = fn(data, typeof a === 'object' && a ? a : {});
                if (cb) { cb(null, r); return; }
                return Promise.resolve(r);
            } catch (e) { if (cb) { cb(e); return; } return Promise.reject(e); }
        };
        z.gzipSync = wrapSync(P.gzip);
        z.gunzipSync = wrapSync(P.gunzip);
        z.deflateSync = wrapSync(P.deflate);
        z.inflateSync = wrapSync(P.inflate);
        z.deflateRawSync = wrapSync(P.deflateRaw || P.deflate);
        z.inflateRawSync = wrapSync(P.inflateRaw || P.inflate);
        z.gzip = wrapCb(P.gzip);
        z.gunzip = wrapCb(P.gunzip);
        z.deflate = wrapCb(P.deflate);
        z.inflate = wrapCb(P.inflate);
        z.constants = { Z_OK: 0, Z_STREAM_END: 1, Z_BUF_ERROR: -5 };
    }
    g.zlib = z;
}

// ---------- 模板（指向已注入的 jinja / nunjucks） ----------
function installTemplate(g) {
    if (typeof g.模板 !== 'undefined') return;
    if (g.jinja && typeof g.jinja.render === 'function') {
        g.模板 = g.jinja;
        if (typeof g.模板.renderString !== 'function') g.模板.renderString = g.jinja.render;
        return;
    }
    const N = g.nunjucks;
    if (N && typeof N.renderString === 'function') {
        g.模板 = { render: (t, d) => N.renderString(String(t), d || {}), renderString: (t, d) => N.renderString(String(t), d || {}) };
    }
}

// ---------- aesX / desX null 健壮包装 ----------
function guardCipher(g, name) {
    const orig = g[name];
    if (typeof orig !== 'function') return;
    g[name] = function (input, key, iv, option) {
        try {
            return orig(
                input == null ? '' : String(input),
                key == null ? '' : String(key),
                iv == null ? '' : String(iv),
                option
            );
        } catch (e) {
            try { return ''; } catch (_) { return ''; }
        }
    };
}

let _installed = false;
export function installCompat() {
    if (_installed) return;
    _installed = true;
    const g = globalThis;
    try { installBuffer(g); } catch (e) {}
    try { installTextDecoder(g); } catch (e) {}
    try { installURL(g); } catch (e) {}
    try { installCrypto(g); } catch (e) {}
    try { installZlib(g); } catch (e) {}
    try { installTemplate(g); } catch (e) {}
    try { guardCipher(g, 'aesX'); } catch (e) {}
    try { guardCipher(g, 'desX'); } catch (e) {}
    try { console.log('[dr3-compat] installed: Buffer/' + (typeof g.Buffer) + ' URL/' + (typeof g.URL) + ' URLSearchParams/' + (typeof g.URLSearchParams) + ' crypto/' + (typeof g.crypto) + ' zlib/' + (typeof g.zlib) + ' 模板/' + (typeof g.模板)); } catch (e) {}
}
export default installCompat;
