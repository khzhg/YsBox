// catvod.js —— 新格式 Spider 基类兼容层
// 让 `import { Spider } from 'catvod'` 的源能在 FongMiTV QuickJS 运行时工作。
// 依赖：utils/crypto-js.js、utils/jsencrypt.min.js（UMD，挂 globalThis）
import './crypto-js.js';
import './jsencrypt.min.js';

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
            if (!_JSEncrypt) throw new Error('JSEncrypt not loaded');
            const e = new _JSEncrypt();
            e.setPublicKey(publicKey);
            const r = e.encrypt(String(input));
            if (r === false) throw new Error('RSA encrypt failed');
            return r;
        },
        rsaDecrypt(input, privateKey) {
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
    (defs || []).forEach((d) => {
        const options = (d.options || []).map((o) => ({ label: o.label, value: o.value }));
        if (d.key === 'category' || d.key === 'class') {
            options.forEach((o) => classes.push({ type_id: o.value, type_name: o.label }));
        } else {
            filters.push({ key: d.key, name: d.name || d.key, value: d.value || options[0]?.value || '', options });
        }
    });
    return { class: classes, filters };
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
        this.net = {
            req: (url, options) => globalThis.http(url, __normReq(options)),
            get: (url, options) => globalThis.http(url, __normReq(Object.assign({ method: 'get' }, options || {}))),
            post: (url, options) => globalThis.http(url, __normReq(Object.assign({ method: 'post' }, options || {}))),
        };
    }
    _siteKey() {
        if (this.cfg && this.cfg.skey) return String(this.cfg.skey);
        if (this.cfg && this.cfg.siteKey) return String(this.cfg.siteKey);
        return '__catvod__';
    }
    init(cfg) {
        if (cfg && typeof cfg === 'object') this.cfg = Object.assign(this.cfg, cfg);
    }
    fields(defs) { return buildFields(defs); }
    mapItem(item) { return mapItem(item); }
    // 子类可选覆盖
    async homeContent() { return { class: [], filters: [], list: [] }; }
    async homeVideoContent() { return { list: [] }; }
    async categoryContent() { return { list: [], page: 1, pagecount: 1, limit: 20, total: 0 }; }
    async detailContent() { return { list: [] }; }
    async searchContent() { return { list: [], page: 1, pagecount: 1, limit: 20, total: 0 }; }
    async playerContent() { return { parse: 0, playUrl: '', url: '' }; }
}

export default Spider;
