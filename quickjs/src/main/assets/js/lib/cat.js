// cat2.js - 使用 import 引用同目录下的依赖文件
// ============================================================
// 引入依赖 (同目录下的文件)
// ============================================================
import './utils/crypto-js.js';
import './utils/dayjs.min.js';
import './utils/nunjucks.min.js';
import './utils/jsonpath-plus.min.js';
import './utils/jsencrypt.min.js';
import './utils/qs.js';
import './utils/axios.js';
import './utils/pako.min.js';
import './htmlParser.js';  // htmlParser（pdfa/pdfh/pd/jsp 等 cat 生态 API）
import './utils/cheerio.min.js';  // 完整 cheerio：load/html/xml/text/parseHTML/root/contains/merge
import './utils/URI.min.js';      // URI 解析（cat.js 的 Uri）
import './utils/lodash.js';       // lodash（cat.js 的 _）
// ============================================================
// 注意：以上文件需要在全局环境中注册变量
// 如果它们是 UMD 格式，会自动挂载到 window/globalThis
// htmlParser.js 在结尾挂载 globalThis.cheerio = { load: load }
// ============================================================
// 从全局获取依赖（cheerio 来自 htmlParser.js，不再使用 utils/cheerio.min.js）
const cheerio = globalThis.cheerio || window.cheerio;
const CryptoJS = globalThis.CryptoJS || window.CryptoJS;
const dayjs = globalThis.dayjs || window.dayjs;
const nunjucks = globalThis.nunjucks || window.nunjucks;
const JSONPath = globalThis.JSONPath || window.JSONPath;
const JSEncrypt = globalThis.JSEncrypt || window.JSEncrypt;
// const $ = globalThis.$ || window.jQuery || window.$;  // 已移除 - 使用 cheerio 替代
const qs = globalThis.qs || window.qs || window.Qs || window.queryString;
const axios = globalThis.axios || window.axios;
const pako = globalThis.pako || window.pako;

// ============================================================
// 工具函数：确保依赖已加载
// ============================================================
function ensureDependencies() {
    if (!cheerio || !cheerio.load) throw new Error('htmlParser not loaded. Please ensure htmlParser.js is loaded.');
    if (!CryptoJS) throw new Error('CryptoJS not loaded. Please ensure crypto-js.js is loaded.');
    if (!dayjs) throw new Error('Day.js not loaded. Please ensure dayjs.min.js is loaded.');
    if (!nunjucks) throw new Error('Nunjucks not loaded. Please ensure nunjucks.min.js is loaded.');
    if (!JSONPath) throw new Error('JSONPath not loaded. Please ensure jsonpath-plus.min.js is loaded.');
    if (!JSEncrypt) throw new Error('JSEncrypt not loaded. Please ensure jsencrypt.min.js is loaded.');
    // 以下为可选依赖
    if (!qs) console.warn('QS not loaded. Please ensure qs.js is loaded.');
    if (!axios) console.warn('Axios not loaded. Please ensure axios.js is loaded.');
    if (!pako) console.warn('Pako not loaded. Please ensure pako.min.js is loaded.');
}

// ============================================================
// 字符串相似度计算 - 基于双字母组 (bigram)
// ============================================================
function compareTwoStrings(first, second) {
    if ((first = first.replace(/\s+/g, "")) === (second = second.replace(/\s+/g, ""))) return 1;
    if (first.length < 2 || second.length < 2) return 0;
    
    var firstBigrams = new Map();
    for (let i = 0; i < first.length - 1; i++) {
        var bigram = first.substring(i, i + 2);
        var count = firstBigrams.has(bigram) ? firstBigrams.get(bigram) + 1 : 1;
        firstBigrams.set(bigram, count);
    }
    
    let intersectionSize = 0;
    for (let i = 0; i < second.length - 1; i++) {
        const bigram = second.substring(i, i + 2);
        const count = firstBigrams.has(bigram) ? firstBigrams.get(bigram) : 0;
        if (count > 0) {
            firstBigrams.set(bigram, count - 1);
            intersectionSize++;
        }
    }
    return (2.0 * intersectionSize) / (first.length + second.length - 2);
}

// ============================================================
// 从目标字符串数组中找最佳匹配
// ============================================================
function findBestMatch(mainString, targetStrings) {
    var ratings = [];
    let bestMatchIndex = 0;
    for (let i = 0; i < targetStrings.length; i++) {
        var currentTargetString = targetStrings[i];
        var currentRating = compareTwoStrings(mainString, currentTargetString);
        ratings.push({ target: currentTargetString, rating: currentRating });
        if (currentRating > ratings[bestMatchIndex].rating) {
            bestMatchIndex = i;
        }
    }
    return { ratings: ratings, bestMatch: ratings[bestMatchIndex], bestMatchIndex: bestMatchIndex };
}

// ============================================================
// 最长公共子序列 (LCS)
// ============================================================
function lcs(str1, str2) {
    if (!str1 || !str2) return { length: 0, sequence: "", offset: 0 };
    
    var sequence = "";
    var str1Length = str1.length;
    var str2Length = str2.length;
    var num = new Array(str1Length);
    var maxlen = 0;
    var lastSubsBegin = 0;
    
    for (var i = 0; i < str1Length; i++) {
        var subArray = new Array(str2Length);
        for (var j = 0; j < str2Length; j++) subArray[j] = 0;
        num[i] = subArray;
    }
    
    var thisSubsBegin = null;
    for (var i = 0; i < str1Length; i++) {
        for (var j = 0; j < str2Length; j++) {
            if (str1[i] !== str2[j]) {
                num[i][j] = 0;
            } else {
                num[i][j] = (i === 0 || j === 0) ? 1 : 1 + num[i - 1][j - 1];
                if (num[i][j] > maxlen) {
                    maxlen = num[i][j];
                    thisSubsBegin = i - num[i][j] + 1;
                    if (lastSubsBegin === thisSubsBegin) {
                        sequence += str1[i];
                    } else {
                        lastSubsBegin = thisSubsBegin;
                        sequence = "";
                        sequence += str1.substr(lastSubsBegin, (i + 1) - lastSubsBegin);
                    }
                }
            }
        }
    }
    return { length: maxlen, sequence: sequence, offset: thisSubsBegin };
}

// ============================================================
// 从目标字符串数组中找最佳 LCS 匹配
// ============================================================
function findBestLCS(mainString, targetStrings) {
    var results = [];
    let bestMatchIndex = 0;
    for (let i = 0; i < targetStrings.length; i++) {
        var currentTargetString = targetStrings[i];
        var currentLCS = lcs(mainString, currentTargetString);
        results.push({ target: currentTargetString, lcs: currentLCS });
        if (currentLCS.length > results[bestMatchIndex].lcs.length) {
            bestMatchIndex = i;
        }
    }
    return { allLCS: results, bestMatch: results[bestMatchIndex], bestMatchIndex: bestMatchIndex };
}

// ============================================================
// JSONPath 工具 (兼容 JSONPath 导出方式)
// ============================================================
function jp(path, obj) {
    const JSONPathFn = globalThis.JSONPath?.JSONPath || globalThis.JSONPath;
    return JSONPathFn({ path: path, json: obj });
}

function jpo(options) {
    const JSONPathFn = globalThis.JSONPath?.JSONPath || globalThis.JSONPath;
    return JSONPathFn(options);
}

// ============================================================
// 模板渲染 (Nunjucks)
// ============================================================
function jinja2(template, context) {
    return nunjucks.renderString(template, context || {});
}

// ============================================================
// RSA 加密工具 (JSEncrypt) - 修复版
// ============================================================
function rsaEncrypt(data, publicKey) {
    if (!JSEncrypt) throw new Error('JSEncrypt not loaded');
    try {
        const encryptor = new JSEncrypt();
        encryptor.setPublicKey(publicKey);
        const result = encryptor.encrypt(data);
        if (result === false) {
            throw new Error('RSA encryption failed - check key format or data length');
        }
        return result;
    } catch (e) {
        console.error('RSA Encrypt Error:', e.message);
        return null;
    }
}

function rsaDecrypt(data, privateKey) {
    if (!JSEncrypt) throw new Error('JSEncrypt not loaded');
    try {
        const encryptor = new JSEncrypt();
        encryptor.setPrivateKey(privateKey);
        const result = encryptor.decrypt(data);
        if (result === false) {
            throw new Error('RSA decryption failed - check key format');
        }
        return result;
    } catch (e) {
        console.error('RSA Decrypt Error:', e.message);
        return null;
    }
}

// ============================================================
// QS 工具
// ============================================================
function parseQuery(query) {
    if (!qs) {
        // 简单实现
        const params = {};
        if (query.startsWith('?')) query = query.substring(1);
        if (query) {
            query.split('&').forEach(pair => {
                const [key, value] = pair.split('=');
                if (key) params[key] = decodeURIComponent(value || '');
            });
        }
        return params;
    }
    return qs.parse(query);
}

function stringifyQuery(obj) {
    if (!qs) {
        return Object.entries(obj)
            .map(([key, value]) => {
                if (Array.isArray(value)) {
                    return value.map(v => `${encodeURIComponent(key)}=${encodeURIComponent(v)}`).join('&');
                }
                return `${encodeURIComponent(key)}=${encodeURIComponent(value)}`;
            })
            .join('&');
    }
    return qs.stringify(obj);
}

// ============================================================
// Axios 工具
// ============================================================
async function httpGet(url, config) {
    if (!axios) {
        // 简单 fetch 实现
        const response = await fetch(url, {
            method: 'GET',
            headers: config?.headers || {}
        });
        const data = await response.json();
        return {
            status: response.status,
            data: data,
            headers: Object.fromEntries(response.headers)
        };
    }
    return axios.get(url, config);
}

async function httpPost(url, data, config) {
    if (!axios) {
        const response = await fetch(url, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                ...(config?.headers || {})
            },
            body: JSON.stringify(data)
        });
        const result = await response.json();
        return {
            status: response.status,
            data: result,
            headers: Object.fromEntries(response.headers)
        };
    }
    return axios.post(url, data, config);
}

// ============================================================
// Pako 工具
// ============================================================
function deflate(data) {
    if (!pako) throw new Error('Pako not loaded');
    return pako.deflate(data);
}

function inflate(data) {
    if (!pako) throw new Error('Pako not loaded');
    return pako.inflate(data);
}

function gzip(data) {
    if (!pako) throw new Error('Pako not loaded');
    return pako.gzip(data);
}

function ungzip(data) {
    if (!pako) throw new Error('Pako not loaded');
    return pako.ungzip(data);
}


// ============================================================
// 编码辅助：hex / utf8 / base64（不依赖 Buffer/TextEncoder）
// ============================================================
function hexToBytes(hex) {
    if (!hex || typeof hex !== 'string') return new Uint8Array(0);
    hex = hex.replace(/[^0-9a-fA-F]/g, '');
    const out = new Uint8Array(Math.floor(hex.length / 2));
    for (let i = 0; i < out.length; i++) out[i] = parseInt(hex.substr(i * 2, 2), 16);
    return out;
}
function bytesToHex(bytes) {
    let out = '';
    const arr = (bytes && bytes.length !== undefined) ? bytes : [];
    for (let i = 0; i < arr.length; i++) out += (arr[i] < 16 ? '0' : '') + (arr[i] & 0xff).toString(16);
    return out;
}
function utf8ToBytes(str) {
    const out = [];
    const s = String(str == null ? '' : str);
    for (let i = 0; i < s.length; i++) {
        let c = s.charCodeAt(i);
        if (c < 0x80) out.push(c);
        else if (c < 0x800) { out.push(0xc0 | (c >> 6), 0x80 | (c & 63)); }
        else if (c >= 0xd800 && c < 0xdc00 && i + 1 < s.length) {
            const c2 = s.charCodeAt(++i);
            c = 0x10000 + ((c - 0xd800) << 10) + (c2 - 0xdc00);
            out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
        } else { out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63)); }
    }
    return new Uint8Array(out);
}
function bytesToUtf8(bytes) {
    let out = '';
    let i = 0;
    const b = bytes || [];
    while (i < b.length) {
        const c = b[i];
        if (c < 0x80) { out += String.fromCharCode(c); i += 1; }
        else if (c < 0xe0) { out += String.fromCharCode(((c & 31) << 6) | (b[i+1] & 63)); i += 2; }
        else if (c < 0xf0) { out += String.fromCharCode(((c & 15) << 12) | ((b[i+1] & 63) << 6) | (b[i+2] & 63)); i += 3; }
        else {
            const cp = ((c & 7) << 18) | ((b[i+1] & 63) << 12) | ((b[i+2] & 63) << 6) | (b[i+3] & 63);
            out += String.fromCharCode(0xd800 + ((cp - 0x10000) >> 10), 0xdc00 + ((cp - 0x10000) & 1023));
            i += 4;
        }
    }
    return out;
}
function bytesToBase64(bytes) {
    const CH = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
    let out = '';
    const b = bytes || [];
    for (let i = 0; i < b.length; i += 3) {
        const b0 = b[i], b1 = i + 1 < b.length ? b[i+1] : -1, b2 = i + 2 < b.length ? b[i+2] : -1;
        out += CH[b0 >> 2];
        out += CH[((b0 & 3) << 4) | (b1 >= 0 ? (b1 >> 4) : 0)];
        out += (b1 >= 0) ? CH[((b1 & 15) << 2) | (b2 >= 0 ? (b2 >> 6) : 0)] : '=';
        out += (b2 >= 0) ? CH[b2 & 63] : '=';
    }
    return out;
}
function base64ToBytes(b64) {
    const CH = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
    const map = {}; for (let i = 0; i < CH.length; i++) map[CH[i]] = i;
    const s = String(b64 || '').replace(/[^A-Za-z0-9+/]/g, '');
    const out = []; let acc = 0, bits = 0;
    for (let i = 0; i < s.length; i++) {
        acc = (acc << 6) | map[s[i]]; bits += 6;
        if (bits >= 8) { bits -= 8; out.push((acc >> bits) & 0xff); }
    }
    return new Uint8Array(out);
}


// ============================================================
// Buffer 兼容层（不依赖 Node Buffer；支持 from/alloc/concat/toString/slice 等）
// ============================================================
class _BufferImpl extends Uint8Array {
    static from(value, encoding) {
        if (value == null) return new _BufferImpl(0);
        if (typeof value === 'string') {
            const e = String(encoding || 'utf8').toLowerCase();
            if (e === 'hex') return new _BufferImpl(hexToBytes(value));
            if (e === 'base64') return new _BufferImpl(base64ToBytes(value));
            if (e === 'latin1' || e === 'binary') {
                const a = [];
                for (let i = 0; i < value.length; i++) a.push(value.charCodeAt(i) & 0xff);
                return new _BufferImpl(a);
            }
            return new _BufferImpl(utf8ToBytes(value));
        }
        if (value instanceof Uint8Array) return new _BufferImpl(value);
        if (value.buffer && value.byteLength !== undefined) {
            return new _BufferImpl(new Uint8Array(value.buffer, value.byteOffset || 0, value.byteLength));
        }
        if (Array.isArray(value) || value.length !== undefined) return new _BufferImpl(value);
        return new _BufferImpl(0);
    }
    static alloc(size, fill) {
        const b = new _BufferImpl(size);
        if (fill !== undefined) b.fill(fill);
        return b;
    }
    static allocUnsafe(size) { return new _BufferImpl(size); }
    static concat(list, total) {
        let len = total;
        if (len === undefined) { len = 0; for (let i = 0; i < list.length; i++) len += list[i].length; }
        const out = new _BufferImpl(len);
        let pos = 0;
        for (let i = 0; i < list.length; i++) {
            const u = (list[i] instanceof Uint8Array) ? list[i] : _BufferImpl.from(list[i]);
            const n = Math.min(u.length, len - pos);
            if (n > 0) out.set(u.subarray(0, n), pos);
            pos += n;
        }
        return out;
    }
    static isBuffer(b) {
        return b instanceof _BufferImpl || (globalThis.Buffer && b instanceof globalThis.Buffer);
    }
    toString(encoding) {
        const e = String(encoding || 'utf8').toLowerCase();
        if (e === 'hex') return bytesToHex(this);
        if (e === 'base64') return bytesToBase64(this);
        if (e === 'latin1' || e === 'binary') {
            let out = '';
            for (let i = 0; i < this.length; i++) out += String.fromCharCode(this[i]);
            return out;
        }
        return bytesToUtf8(this);
    }
    slice(start, end) { return new _BufferImpl(Array.from(this.subarray(start, end))); }
    subarray(start, end) { return new _BufferImpl(Array.from(super.subarray(start, end))); }
    toJSON() { return { type: 'Buffer', data: Array.from(this) }; }
    readUInt32BE(o) { o = o || 0; return (((this[o] << 24) | (this[o+1] << 16) | (this[o+2] << 8) | this[o+3]) >>> 0); }
    readUInt32LE(o) { o = o || 0; return (((this[o+3] << 24) | (this[o+2] << 16) | (this[o+1] << 8) | this[o]) >>> 0); }
    writeUInt32BE(v, o) { o = o || 0; this[o] = (v >>> 24) & 255; this[o+1] = (v >>> 16) & 255; this[o+2] = (v >>> 8) & 255; this[o+3] = v & 255; return o + 4; }
    writeUInt32LE(v, o) { o = o || 0; this[o] = v & 255; this[o+1] = (v >>> 8) & 255; this[o+2] = (v >>> 16) & 255; this[o+3] = (v >>> 24) & 255; return o + 4; }
}
const Buffer = globalThis.Buffer || _BufferImpl;
if (!globalThis.Buffer) globalThis.Buffer = _BufferImpl;


// ============================================================
// 常用快捷：base64 / AES-ECB / AES-CBC / UUID / sleep
// 与现有插件写法保持一致（字符串进出，密文为 base64）
// ============================================================
function base64Encode(text) {
    return CryptoJS.enc.Base64.stringify(CryptoJS.enc.Utf8.parse(String(text == null ? '' : text)));
}
function base64Decode(text) {
    return CryptoJS.enc.Utf8.stringify(CryptoJS.enc.Base64.parse(String(text || '')));
}
function aesEncryptECB(text, keyStr) {
    return CryptoJS.AES.encrypt(String(text), CryptoJS.enc.Utf8.parse(keyStr), {
        mode: CryptoJS.mode.ECB, padding: CryptoJS.pad.Pkcs7
    }).toString();
}
function aesDecryptECB(ciphertext, keyStr) {
    return CryptoJS.AES.decrypt(ciphertext, CryptoJS.enc.Utf8.parse(keyStr), {
        mode: CryptoJS.mode.ECB, padding: CryptoJS.pad.Pkcs7
    }).toString(CryptoJS.enc.Utf8);
}
function aesEncryptCBC(text, keyStr, ivStr) {
    const key = CryptoJS.enc.Utf8.parse(keyStr);
    const iv = (ivStr == null) ? key : (typeof ivStr === 'string' ? CryptoJS.enc.Utf8.parse(ivStr) : ivStr);
    return CryptoJS.AES.encrypt(String(text), key, {
        mode: CryptoJS.mode.CBC, padding: CryptoJS.pad.Pkcs7, iv: iv
    }).toString();
}
function aesDecryptCBC(ciphertext, keyStr, ivStr) {
    const key = CryptoJS.enc.Utf8.parse(keyStr);
    const iv = (ivStr == null) ? key : (typeof ivStr === 'string' ? CryptoJS.enc.Utf8.parse(ivStr) : ivStr);
    return CryptoJS.AES.decrypt(ciphertext, key, {
        mode: CryptoJS.mode.CBC, padding: CryptoJS.pad.Pkcs7, iv: iv
    }).toString(CryptoJS.enc.Utf8);
}
function hmacSHA256(data, key) { return CryptoJS.HmacSHA256(data, key).toString(CryptoJS.enc.Hex); }
function hmacSHA1(data, key) { return CryptoJS.HmacSHA1(data, key).toString(CryptoJS.enc.Hex); }
function hmacMD5(data, key) { return CryptoJS.HmacMD5(data, key).toString(CryptoJS.enc.Hex); }
function generateDeviceId() {
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
        let r = Math.random() * 16 | 0;
        let v = c === 'x' ? r : (r & 0x3 | 0x8);
        return v.toString(16);
    });
}
function uuid() { return generateDeviceId(); }
function sleep(ms) {
    return new Promise(function (resolve) {
        if (typeof setTimeout === 'function') setTimeout(resolve, ms || 0);
        else resolve();
    });
}

// ============================================================
// RSA 签名 / 验签（JSEncrypt，标准 RSASSA-PKCS1-v1_5）
// 支持 sha256 / sha1（默认 sha256），返回/输入 base64
// ============================================================
function _digestInfoPrefix(alg) {
    const a = String(alg || 'sha256').toLowerCase().replace('-', '');
    if (a === 'sha1') return '3021300906052b0e03021a05000414';
    return '3031300d060960864801650304020105000420'; // sha256
}
function _makeDigestMethod(alg) {
    const prefix = _digestInfoPrefix(alg);
    const a = String(alg || 'sha256').toLowerCase().replace('-', '');
    return function (msg) {
        const hash = (a === 'sha1' ? CryptoJS.SHA1(msg) : CryptoJS.SHA256(msg)).toString(CryptoJS.enc.Hex);
        return CryptoJS.enc.Hex.parse(prefix + hash);
    };
}
function rsaSign(privateKeyPem, data, alg) {
    if (!JSEncrypt) throw new Error('JSEncrypt not loaded');
    try {
        const a = String(alg || 'sha256').toLowerCase().replace('-', '');
        const hashName = (a === 'sha1') ? 'SHA-1' : 'SHA-256';
        const signer = new JSEncrypt();
        signer.setPrivateKey(privateKeyPem);
        const sig = signer.sign(String(data), _makeDigestMethod(a), hashName);
        return sig || null;
    } catch (e) { console.error('RSA Sign Error:', e.message); return null; }
}
function rsaVerify(data, signatureB64, publicKeyPem, alg) {
    if (!JSEncrypt) throw new Error('JSEncrypt not loaded');
    try {
        const verifier = new JSEncrypt();
        verifier.setPublicKey(publicKeyPem);
        const key = verifier.getKey();
        if (!key || !key.doPublic) return false;
        const sigHex = CryptoJS.enc.Base64.parse(signatureB64).toString(CryptoJS.enc.Hex);
        const JSBN = globalThis.BigInteger || (typeof BigInteger !== 'undefined' ? BigInteger : key.n.constructor);
        const sBig = new JSBN(sigHex, 16);
        const dec = key.doPublic(sBig);
        let decHex = dec.toString(16);
        if (decHex.length % 2) decHex = '0' + decHex;
        // PKCS#1 v1.5: EM = 00 01 FF..FF 00 || DigestInfo
        // 找到第一个 '00' 之后的 '01'，然后定位 FF 串后的 '00'
        let sep = -1;
        for (let i = 4; i < decHex.length - 2; i += 2) {
            if (decHex.substr(i, 2) === '00' && decHex.substr(i + 2, 2) === '01' && i <= 6) {
                // 从这里开始找 FF 结束后的 00
                for (let j = i + 4; j < decHex.length - 2; j += 2) {
                    if (decHex.substr(j, 2) === '00' && decHex.substr(j - 2, 2) === 'ff') { sep = j + 2; break; }
                }
                break;
            }
        }
        if (sep < 0) {
            // 备选：直接找 DigestInfo 前缀
            const prefix = _digestInfoPrefix(alg);
            sep = decHex.indexOf(prefix);
            if (sep < 0) return false;
        }
        const got = decHex.substr(sep).toLowerCase();
        const expected = _makeDigestMethod(alg)(String(data)).toString(CryptoJS.enc.Hex).toLowerCase();
        return got === expected;
    } catch (e) { return false; }
}

// ============================================================
// AES-GCM 加解密（ keystream 用 CryptoJS AES-ECB 生成，不校验 tag）
// key/iv 接受字符串、Uint8Array 或 hex（iv 常为 hex）
// ============================================================
function _toU8(v, isHex) {
    if (v == null) return new Uint8Array(0);
    if (v instanceof Uint8Array) return v;
    if (typeof v === 'string') return isHex ? hexToBytes(v) : utf8ToBytes(v);
    if (v.words !== undefined) {
        const out = new Uint8Array(v.sigBytes);
        for (let i = 0; i < v.sigBytes; i++) out[i] = (v.words[i >>> 2] >>> (24 - (i % 4) * 8)) & 0xff;
        return out;
    }
    return new Uint8Array(v);
}
function _ecbBlock(keyWords, block) {
    const w = [];
    for (let i = 0; i < 4; i++) w.push(((block[i*4] << 24) | (block[i*4+1] << 16) | (block[i*4+2] << 8) | block[i*4+3]) | 0);
    const ct = CryptoJS.AES.encrypt(CryptoJS.lib.WordArray.create(w, 16), keyWords, {
        mode: CryptoJS.mode.ECB, padding: CryptoJS.pad.NoPadding
    });
    const cw = ct.ciphertext.words, out = new Uint8Array(16);
    for (let i = 0; i < 4; i++) {
        out[i*4] = (cw[i] >>> 24) & 0xff; out[i*4+1] = (cw[i] >>> 16) & 0xff;
        out[i*4+2] = (cw[i] >>> 8) & 0xff; out[i*4+3] = cw[i] & 0xff;
    }
    return out;
}
function _inc32(c) {
    const o = c.slice();
    for (let i = 15; i >= 12; i--) { o[i] = (o[i] + 1) & 0xff; if (o[i] !== 0) break; }
    return o;
}
function _gcmCipher(keyBytes, ivBytes, input) {
    const kw = [];
    for (let i = 0; i < 4; i++) kw.push(((keyBytes[i*4] << 24) | (keyBytes[i*4+1] << 16) | (keyBytes[i*4+2] << 8) | keyBytes[i*4+3]) | 0);
    const keyWords = CryptoJS.lib.WordArray.create(kw, 16);
    const out = new Uint8Array(input.length);
    let ctr = Array.from(ivBytes.slice(0, 12)).concat([0, 0, 0, 2]);
    let pos = 0;
    while (pos < input.length) {
        const ks = _ecbBlock(keyWords, ctr);
        for (let i = 0; i < 16 && pos + i < input.length; i++) out[pos+i] = input[pos+i] ^ ks[i];
        pos += 16; ctr = _inc32(ctr);
    }
    return out;
}
// 加密：返回 { cipher: Uint8Array, tag 未计算 }（仅做 CTR 异或，不含 GHASH tag）
function aesGcmEncryptRaw(key, iv, plain, ivIsHex) {
    return _gcmCipher(_toU8(key, false), _toU8(iv, ivIsHex !== false), _toU8(plain, false));
}
// 解密：cipher 可为带 16 字节 tag 的 hex/字节；自动去掉 tag
function aesGcmDecryptRaw(key, cipher, iv, ivIsHex) {
    let c = (cipher instanceof Uint8Array) ? cipher : (typeof cipher === 'string' && /^[0-9a-fA-F]+$/.test(cipher) ? hexToBytes(cipher) : _toU8(cipher, false));
    if (c.length >= 16) c = c.slice(0, c.length - 16); // 去 tag
    const p = _gcmCipher(_toU8(key, false), _toU8(iv, ivIsHex !== false), c);
    return bytesToUtf8(p);
}

// ============================================================
// 常用哈希 / HMAC 快捷函数
// ============================================================
function md5(data) { return CryptoJS.MD5(data).toString(CryptoJS.enc.Hex); }
function sha1(data) { return CryptoJS.SHA1(data).toString(CryptoJS.enc.Hex); }
function sha256(data) { return CryptoJS.SHA256(data).toString(CryptoJS.enc.Hex); }
function hmacMd5(data, key) { return CryptoJS.HmacMD5(data, key).toString(CryptoJS.enc.Hex); }
function hmacSha1(data, key) { return CryptoJS.HmacSHA1(data, key).toString(CryptoJS.enc.Hex); }
function hmacSha256(data, key) { return CryptoJS.HmacSHA256(data, key).toString(CryptoJS.enc.Hex); }


// ============================================================
// WebCrypto (crypto.subtle) polyfill —— 基于 CryptoJS / BigInt
// 支持：digest(SHA-1/256/512)、importKey、encrypt/decrypt(AES-GCM/CBC/CTR/ECB)、
//       sign/verify(HMAC)、generateKey、getRandomValues、randomUUID
// 若环境已有原生 crypto.subtle，则不覆盖。
// ============================================================
(function installWebCrypto() {
    if (globalThis.crypto && globalThis.crypto.subtle) return; // 已有原生

    // ---------- 基础字节工具（复用已有函数） ----------
    const u8 = function (v) {
        if (v == null) return new Uint8Array(0);
        if (v instanceof Uint8Array) return v;
        if (v.buffer && v.byteLength !== undefined) return new Uint8Array(v.buffer, v.byteOffset || 0, v.byteLength);
        if (typeof v === 'string') return utf8ToBytes(v);
        return new Uint8Array(v);
    };
    const waFromU8 = function (b) {
        const words = [];
        for (let i = 0; i < b.length; i++) words[i >>> 2] = (words[i >>> 2] || 0) | ((b[i] & 0xff) << (24 - (i % 4) * 8));
        return CryptoJS.lib.WordArray.create(words, b.length);
    };
    const u8FromWa = function (w) {
        const out = new Uint8Array(w.sigBytes);
        for (let i = 0; i < w.sigBytes; i++) out[i] = (w.words[i >>> 2] >>> (24 - (i % 4) * 8)) & 0xff;
        return out;
    };
    const concatU8 = function (a, b) {
        const o = new Uint8Array(a.length + b.length); o.set(a, 0); o.set(b, a.length); return o;
    };

    // ---------- GHASH（GF(2^128) 乘法，BigInt 实现） ----------
    const R = 0xE1000000000000000000000000000000n;
    const MASK128 = (1n << 128n) - 1n;
    function bytesToBig(bytes) {
        let x = 0n;
        for (let i = 0; i < bytes.length; i++) x = (x << 8n) | BigInt(bytes[i] & 0xff);
        return x;
    }
    function bigTo16(b) {
        const o = new Uint8Array(16);
        for (let i = 15; i >= 0; i--) { o[i] = Number(b & 0xffn); b >>= 8n; }
        return o;
    }
    function gfMul(x, y) {
        let z = 0n, v = x;
        for (let i = 0; i < 128; i++) {
            const bit = (y >> BigInt(127 - i)) & 1n;
            if (bit) z ^= v;
            if (v & 1n) v = (v >> 1n) ^ R; else v = v >> 1n;
        }
        return z & MASK128;
    }
    function pad16(bytes) {
        if (bytes.length % 16 === 0) return bytes;
        const need = 16 - (bytes.length % 16);
        return concatU8(bytes, new Uint8Array(need));
    }
    function ghash(hBig, aad, cipher) {
        let y = 0n;
        const A = pad16(aad), C = pad16(cipher);
        for (let i = 0; i < A.length; i += 16) y = gfMul(y ^ bytesToBig(A.subarray(i, i + 16)), hBig);
        for (let i = 0; i < C.length; i += 16) y = gfMul(y ^ bytesToBig(C.subarray(i, i + 16)), hBig);
        const lens = new Uint8Array(16);
        const ab = BigInt(aad.length) * 8n, cb = BigInt(cipher.length) * 8n;
        for (let i = 0; i < 8; i++) lens[7 - i] = Number((ab >> BigInt(8 * i)) & 0xffn);
        for (let i = 0; i < 8; i++) lens[15 - i] = Number((cb >> BigInt(8 * i)) & 0xffn);
        y = gfMul(y ^ bytesToBig(lens), hBig);
        return bigTo16(y);
    }
    function inc32block(c) {
        const o = c.slice();
        for (let i = 15; i >= 12; i--) { o[i] = (o[i] + 1) & 0xff; if (o[i]) break; }
        return o;
    }
    const ecbEnc = function (keyBytes, block16) {
        const kw = waFromU8(keyBytes);
        const r = CryptoJS.AES.encrypt(waFromU8(block16), kw, { mode: CryptoJS.mode.ECB, padding: CryptoJS.pad.NoPadding });
        return u8FromWa(r.ciphertext);
    };
    // AES-GCM 完整加解密（返回/接受 ciphertext||tag）
    function gcmCrypt(keyBytes, ivBytes, data, aad, encrypting) {
        const j0 = (ivBytes.length === 12) ? concatU8(ivBytes, new Uint8Array([0, 0, 0, 1])) : ivBytes;
        const h = bytesToBig(ecbEnc(keyBytes, new Uint8Array(16)));
        let ctr = inc32block(j0);
        const out = new Uint8Array(data.length);
        let pos = 0;
        while (pos < data.length) {
            const ks = ecbEnc(keyBytes, ctr);
            for (let i = 0; i < 16 && pos + i < data.length; i++) out[pos + i] = data[pos + i] ^ ks[i];
            pos += 16; ctr = inc32block(ctr);
        }
        const tagMask = ecbEnc(keyBytes, j0);
        const tag = ghash(h, aad || new Uint8Array(0), encrypting ? out : data);
        for (let i = 0; i < 16; i++) tag[i] ^= tagMask[i];
        return { data: out, tag: tag };
    }

    // ---------- subtle 算法实现 ----------
    const subtle = {};
    function importKey(format, keyData, algorithm, extractable, usages) {
        keyData = u8(keyData);
        const name = (typeof algorithm === 'string' ? algorithm : algorithm.name || '').toUpperCase();
        return Promise.resolve({
            _key: keyData, _alg: name, _extractable: extractable, _usages: usages || [], format: format
        });
    }
    subtle.importKey = importKey;
    subtle.exportKey = function (format, key) {
        if (format === 'raw') return Promise.resolve(key._key.slice());
        return Promise.reject(new Error('exportKey only supports raw in polyfill'));
    };
    subtle.generateKey = function (algorithm, extractable, usages) {
        const alg = algorithm || {}, name = String(alg.name || '').toUpperCase();
        if (name.indexOf('HMAC') === 0) {
            const len = (alg.length || 256) / 8;
            const k = getRandomValues(new Uint8Array(len));
            return Promise.resolve({ _key: k, _alg: 'HMAC', _extractable: extractable, _usages: usages || [] });
        }
        const len = Math.ceil((alg.length || 128) / 8);
        return Promise.resolve({ _key: getRandomValues(new Uint8Array(len)), _alg: name, _extractable: extractable, _usages: usages || [] });
    };
    subtle.digest = function (algorithm, data) {
        const name = (typeof algorithm === 'string' ? algorithm : algorithm.name || '').toLowerCase().replace('-', '');
        const b = waFromU8(u8(data));
        let w;
        if (name === 'sha1') w = CryptoJS.SHA1(b);
        else if (name === 'sha512') w = CryptoJS.SHA512(b);
        else w = CryptoJS.SHA256(b);
        return Promise.resolve(u8FromWa(w).buffer);
    };
    function doMac(key, data, hashName) {
        const k = waFromU8(key._key), m = waFromU8(u8(data));
        let w;
        if (hashName === 'SHA-1') w = CryptoJS.HmacSHA1(m, k);
        else if (hashName === 'SHA-512') w = CryptoJS.HmacSHA512(m, k);
        else w = CryptoJS.HmacSHA256(m, k);
        return u8FromWa(w);
    }
    subtle.sign = function (algorithm, key, data) {
        const alg = typeof algorithm === 'string' ? { name: algorithm } : (algorithm || {});
        const name = String(alg.name || '').toUpperCase();
        if (name.indexOf('HMAC') === 0) {
            const hash = String(alg.hash || 'SHA-256').toUpperCase();
            return Promise.resolve(doMac(key, data, hash).buffer);
        }
        // RSASSA-PKCS1-v1_5 签名：用已有 rsaSign
        if (name.indexOf('RSA') === 0) {
            const hash = String(alg.hash || 'SHA-256');
            const sig = rsaSign(bytesToUtf8(key._key), bytesToUtf8(u8(data)), hash);
            return Promise.resolve(base64ToBytes(sig).buffer);
        }
        return Promise.reject(new Error('unsupported sign algorithm: ' + name));
    };
    subtle.verify = function (algorithm, key, signature, data) {
        const alg = typeof algorithm === 'string' ? { name: algorithm } : (algorithm || {});
        const name = String(alg.name || '').toUpperCase();
        if (name.indexOf('HMAC') === 0) {
            const hash = String(alg.hash || 'SHA-256').toUpperCase();
            const a = doMac(key, data, hash), b = u8(signature);
            if (a.length !== b.length) return Promise.resolve(false);
            let diff = 0; for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
            return Promise.resolve(diff === 0);
        }
        if (name.indexOf('RSA') === 0) {
            const hash = String(alg.hash || 'SHA-256');
            return Promise.resolve(rsaVerify(bytesToUtf8(u8(data)), bytesToBase64(u8(signature)), bytesToUtf8(key._key), hash));
        }
        return Promise.reject(new Error('unsupported verify algorithm: ' + name));
    };
    function aesParams(algorithm) {
        const alg = typeof algorithm === 'string' ? { name: algorithm } : (algorithm || {});
        return {
            name: String(alg.name || '').toUpperCase(),
            iv: u8(alg.iv || new Uint8Array(16)),
            aad: alg.additionalData ? u8(alg.additionalData) : new Uint8Array(0),
            tagLen: Math.ceil((alg.tagLength || 128) / 8),
            hash: String(alg.hash || 'SHA-256').toUpperCase()
        };
    }
    subtle.encrypt = function (algorithm, key, data) {
        const p = aesParams(algorithm), plain = u8(data), keyBytes = key._key;
        try {
            if (p.name === 'AES-GCM') {
                const r = gcmCrypt(keyBytes, p.iv, plain, p.aad, true);
                return Promise.resolve(concatU8(r.data, r.tag.subarray(0, p.tagLen)).buffer);
            }
            if (p.name === 'AES-CBC' || p.name === 'AES-ECB') {
                const mode = p.name === 'AES-CBC' ? CryptoJS.mode.CBC : CryptoJS.mode.ECB;
                const cfg = { mode: mode, padding: CryptoJS.pad.Pkcs7 };
                if (mode === CryptoJS.mode.CBC) cfg.iv = waFromU8(p.iv);
                const r = CryptoJS.AES.encrypt(waFromU8(plain), waFromU8(keyBytes), cfg);
                return Promise.resolve(u8FromWa(r.ciphertext).buffer);
            }
            if (p.name === 'AES-CTR') {
                // CTR: 计数器 = iv(16)，逐块加密异或
                const ctr = p.iv.length === 16 ? p.iv.slice() : concatU8(p.iv, new Uint8Array(16 - p.iv.length));
                const out = new Uint8Array(plain.length); let pos = 0;
                while (pos < plain.length) {
                    const ks = ecbEnc(keyBytes, ctr);
                    for (let i = 0; i < 16 && pos + i < plain.length; i++) out[pos + i] = plain[pos + i] ^ ks[i];
                    pos += 16;
                    for (let i = 15; i >= 0; i--) { ctr[i] = (ctr[i] + 1) & 0xff; if (ctr[i]) break; }
                }
                return Promise.resolve(out.buffer);
            }
            return Promise.reject(new Error('unsupported encrypt algorithm: ' + p.name));
        } catch (e) { return Promise.reject(e); }
    };
    subtle.decrypt = function (algorithm, key, data) {
        const p = aesParams(algorithm), all = u8(data), keyBytes = key._key;
        try {
            if (p.name === 'AES-GCM') {
                const cipher = all.subarray(0, all.length - 16);
                const tag = all.subarray(all.length - 16);
                const r = gcmCrypt(keyBytes, p.iv, cipher, p.aad, false);
                let diff = 0; for (let i = 0; i < 16; i++) diff |= r.tag[i] ^ tag[i];
                if (diff !== 0) return Promise.reject(new Error('GCM tag mismatch'));
                return Promise.resolve(r.data.buffer);
            }
            if (p.name === 'AES-CBC' || p.name === 'AES-ECB') {
                const mode = p.name === 'AES-CBC' ? CryptoJS.mode.CBC : CryptoJS.mode.ECB;
                const cfg = { mode: mode, padding: CryptoJS.pad.Pkcs7 };
                if (mode === CryptoJS.mode.CBC) cfg.iv = waFromU8(p.iv);
                const wa = CryptoJS.lib.WordArray.create();
                // 直接解析 ciphertext bytes
                const cipherWa = waFromU8(all);
                const r = CryptoJS.AES.decrypt({ ciphertext: cipherWa }, waFromU8(keyBytes), cfg);
                return Promise.resolve(u8FromWa(r).buffer);
            }
            if (p.name === 'AES-CTR') {
                const ctr = p.iv.length === 16 ? p.iv.slice() : concatU8(p.iv, new Uint8Array(16 - p.iv.length));
                const out = new Uint8Array(all.length); let pos = 0;
                while (pos < all.length) {
                    const ks = ecbEnc(keyBytes, ctr);
                    for (let i = 0; i < 16 && pos + i < all.length; i++) out[pos + i] = all[pos + i] ^ ks[i];
                    pos += 16;
                    for (let i = 15; i >= 0; i--) { ctr[i] = (ctr[i] + 1) & 0xff; if (ctr[i]) break; }
                }
                return Promise.resolve(out.buffer);
            }
            return Promise.reject(new Error('unsupported decrypt algorithm: ' + p.name));
        } catch (e) { return Promise.reject(e); }
    };

    // ---------- crypto 对象 ----------
    function getRandomValues(arr) {
        if (!arr || arr.length === undefined) throw new Error('expected typed array');
        for (let i = 0; i < arr.length; i++) arr[i] = Math.floor(Math.random() * 256) & 0xff;
        return arr;
    }
    function randomUUID() {
        return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
            let r = Math.random() * 16 | 0, v = c === 'x' ? r : (r & 0x3 | 0x8);
            return v.toString(16);
        });
    }
    const webcrypto = { subtle: subtle, getRandomValues: getRandomValues, randomUUID: randomUUID };
    globalThis.crypto = webcrypto;
    if (typeof window !== 'undefined') window.crypto = webcrypto;
})();

// ============================================================
// 检查依赖
// ============================================================
ensureDependencies();

// ============================================================
// 导出所有功能 (ES Module 导出)
// ============================================================
// ============================================================
// cat.js 完全兼容层：补齐 cat.js 的 17 个导出符号
// 这样插件只需把 import 从 assets://js/lib/cat.js 换成 cat2.js
// ============================================================
const _c = (typeof cheerio !== 'undefined' && cheerio && cheerio.load) ? cheerio
         : (globalThis.cheerio && globalThis.cheerio.load) ? globalThis.cheerio : null;
const _load = _c ? _c.load : null;
const _htmlFn = _c ? _c.html : null;
const _xmlFn = _c ? _c.xml : null;
const _textFn = _c ? _c.text : null;
const _parseHTMLFn = _c ? _c.parseHTML : null;
const _rootFn = _c ? _c.root : null;
const _containsFn = _c ? _c.contains : null;
const _mergeFn = _c ? _c.merge : null;
// Uri / _
// Uri 兼容包装：cat.js 的 Uri() 可直接调用（URI.js 风格），utils/URI.min.js 需 new URI()
const _URIlib = (typeof URI !== 'undefined' && URI) ? URI : globalThis.URI;
const Uri = function (u) {
    if (!(this instanceof Uri)) return new _URIlib(u);
    return new _URIlib(u);
};
if (_URIlib) {
    Object.keys(_URIlib).forEach(function (k) { try { Uri[k] = _URIlib[k]; } catch (e) {} });
    Uri.prototype = _URIlib.prototype;
}
const lodash = (typeof _ !== 'undefined' && _) ? _ : globalThis._;
// Crypto 别名（cat.js 用 Crypto，cat2 用 CryptoJS）
const Crypto = CryptoJS;


const catModule = {
    cheerio,
    CryptoJS,
    dayjs,
    nunjucks,
    JSONPath,
    JSEncrypt,
    qs,
    axios,
    pako,
    compareTwoStrings,
    findBestMatch,
    lcs,
    findBestLCS,
    jp,
    jpo,
    jinja2,
    rsaEncrypt,
    rsaDecrypt,
    parseQuery,
    stringifyQuery,
    httpGet,
    httpPost,
    deflate,
    inflate,
    gzip,
    ungzip,
    similarity: compareTwoStrings,
    bestMatch: findBestMatch,
    longestCommonSubsequence: lcs,
    hexToBytes, bytesToHex, utf8ToBytes, bytesToUtf8, bytesToBase64, base64ToBytes,
    rsaSign, rsaVerify, aesGcmEncryptRaw, aesGcmDecryptRaw,
    md5, sha1, sha256, hmacMd5, hmacSha1, hmacSha256,
    Buffer, BufferImpl: _BufferImpl,
    base64Encode, base64Decode, aesEncryptECB, aesDecryptECB, aesEncryptCBC, aesDecryptCBC, hmacSHA256, hmacSHA1, hmacMD5, generateDeviceId, uuid, sleep,
    // ---- cat.js 完全兼容导出 ----
    Crypto, Uri, _: lodash,
    load: _load, html: _htmlFn, xml: _xmlFn, text: _textFn,
    parseHTML: _parseHTMLFn, root: _rootFn, contains: _containsFn, merge: _mergeFn
};

// 默认导出
export default catModule;

// 单独导出每个功能
export {
    cheerio,
    CryptoJS,
    dayjs,
    nunjucks,
    JSONPath,
    JSEncrypt,
    qs,
    axios,
    pako,
    compareTwoStrings,
    findBestMatch,
    lcs,
    findBestLCS,
    jp,
    jpo,
    jinja2,
    rsaEncrypt,
    rsaDecrypt,
    parseQuery,
    stringifyQuery,
    httpGet,
    httpPost,
    deflate,
    inflate,
    gzip,
    ungzip,
    hexToBytes, bytesToHex, utf8ToBytes, bytesToUtf8, bytesToBase64, base64ToBytes,
    rsaSign, rsaVerify, aesGcmEncryptRaw, aesGcmDecryptRaw,
    md5, sha1, sha256, hmacMd5, hmacSha1, hmacSha256,
    Buffer, _BufferImpl,
    base64Encode, base64Decode, aesEncryptECB, aesDecryptECB, aesEncryptCBC, aesDecryptCBC, hmacSHA256, hmacSHA1, hmacMD5, generateDeviceId, uuid, sleep,
    Crypto, Uri, lodash as _,
    _load as load, _htmlFn as html, _xmlFn as xml, _textFn as text,
    _parseHTMLFn as parseHTML, _rootFn as root, _containsFn as contains, _mergeFn as merge
};

// ============================================================
// 挂载到全局
// ============================================================
globalThis.compareTwoStrings = compareTwoStrings;
globalThis.findBestMatch = findBestMatch;
globalThis.lcs = lcs;
globalThis.findBestLCS = findBestLCS;
globalThis.jp = jp;
globalThis.jpo = jpo;
globalThis.jinja2 = jinja2;
globalThis.rsaEncrypt = rsaEncrypt;
globalThis.rsaDecrypt = rsaDecrypt;
globalThis.parseQuery = parseQuery;
globalThis.stringifyQuery = stringifyQuery;
globalThis.httpGet = httpGet;
globalThis.httpPost = httpPost;
globalThis.deflate = deflate;
globalThis.inflate = inflate;
globalThis.gzip = gzip;
globalThis.ungzip = ungzip;

// 挂载依赖对象到全局
globalThis.cheerio = cheerio;
globalThis.CryptoJS = CryptoJS;
globalThis.dayjs = dayjs;
globalThis.nunjucks = nunjucks;
globalThis.JSONPath = JSONPath;
globalThis.JSEncrypt = JSEncrypt;
// globalThis.$ = $;  // 已移除
// globalThis.jQuery = $;  // 已移除
globalThis.qs = qs;
globalThis.axios = axios;
globalThis.pako = pako;
globalThis.cat2 = catModule;
// cat.js 风格全局别名
globalThis.Crypto = CryptoJS;
globalThis.Uri = Uri;
globalThis._ = lodash;
if (_load) { globalThis.load = _load; globalThis.html = _htmlFn; globalThis.xml = _xmlFn; globalThis.text = _textFn; globalThis.parseHTML = _parseHTMLFn; globalThis.root = _rootFn; globalThis.contains = _containsFn; globalThis.merge = _mergeFn; }
globalThis.hexToBytes = hexToBytes;
globalThis.bytesToHex = bytesToHex;
globalThis.utf8ToBytes = utf8ToBytes;
globalThis.bytesToUtf8 = bytesToUtf8;
globalThis.bytesToBase64 = bytesToBase64;
globalThis.base64ToBytes = base64ToBytes;
globalThis.rsaSign = rsaSign;
globalThis.rsaVerify = rsaVerify;
globalThis.aesGcmEncryptRaw = aesGcmEncryptRaw;
globalThis.aesGcmDecryptRaw = aesGcmDecryptRaw;
globalThis.md5 = md5;
globalThis.sha1 = sha1;
globalThis.sha256 = sha256;
globalThis.hmacMd5 = hmacMd5;
globalThis.hmacSha1 = hmacSha1;
globalThis.hmacSha256 = hmacSha256;
globalThis.Buffer = Buffer;
globalThis.base64Encode = base64Encode;
globalThis.base64Decode = base64Decode;
globalThis.aesEncryptECB = aesEncryptECB;
globalThis.aesDecryptECB = aesDecryptECB;
globalThis.aesEncryptCBC = aesEncryptCBC;
globalThis.aesDecryptCBC = aesDecryptCBC;
globalThis.hmacSHA256 = hmacSHA256;
globalThis.hmacSHA1 = hmacSHA1;
globalThis.hmacMD5 = hmacMD5;
globalThis.generateDeviceId = generateDeviceId;
globalThis.uuid = uuid;
globalThis.sleep = sleep;
