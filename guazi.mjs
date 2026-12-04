/*
@header({
  title: '瓜子2K[优]',
  lang: 'cat',
  searchable: 2,
  filterable: 1,
  quickSearch: 1,
  logo: 'https://guaziyingshi.xxsnav.com/files/guaziyingshi.png',
})
*/

/*
 * 新格式 Spider cat 示例：站点业务链路与原稿一致（AES-CBC 请求体 + RSA 会话密钥 +
 * md5 签名 + 多域名竞速 + token 鉴权），但复用 Spider 基类能力：
 *   - this.crypto 替手写 node:crypto 垫片（md5/aes/rsa）
 *   - this.local  持久化 token/设备态（重启免登录，文档标准站点隔离 KV，对齐瓜子.webox.js 的 ctx.store）
 *   - this.fields 单一筛选数据源 → class/filters 自动映射
 *   - this.mapItem 列表卡片映射
 * 六接口仍走 TVBox 全名钩子，返回结构与原格式逐字段一致。
 */
import {Spider} from './catvod.js';

const HOSTS = [
    'https://apinew.uozvr.com',
    'https://api.w32z7vtd.com',
    'https://api.6a7nnf7.com',
    'https://api.umygrx3.com',
    'https://api.rmedphk.com',
];
const CLASS_NAME = '电影&电视剧&动漫&综艺&短剧';
const CLASS_URL = '1&2&4&3&64';
const AES_KEY = 'OITxa5OqAYjhswxx';
const AES_IV = 'rCMNwZASNBKZ8mXV';
const RSA_PUBLIC_KEY = `-----BEGIN PUBLIC KEY-----
MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDUM5+/y8sPsWkd1/RQS64X259E
UwxFXFE5HlA65MqrxnPs0JqoSRojSDy5QhwvROlaD6TwRQHKMY2OAZ6SnQeUJsCh
TEFIR9qUkwrs3/MVUMxjsv6JS6Oe/juclyJGTgVmDhB55EafXsD0SQYVj/QXXsxR
6ewR5E2kL52yAAD4yQIDAQAB
-----END PUBLIC KEY-----`;
const RSA_PRIVATE_KEY = `-----BEGIN PRIVATE KEY-----
MIICdgIBADANBgkqhkiG9w0BAQEFAASCAmAwggJcAgEAAoGAe6hKrWLi1zQmjTT1
ozbE4QdFeJGNxubxld6GrFGximxfMsMB6BpJhpcTouAqywAFppiKetUBBbXwYsYU
1wNr648XVmPmCMCy4rY8vdliFnbMUj086DU6Z+/oXBdWU3/b1G0DN3E9wULRSwcK
ZT3wj/cCI1vsCm3gj2R5SqkA9Y0CAwEAAQKBgAJH+4CxV0/zBVcLiBCHvSANm0l7
HetybTh/j2p0Y1sTXro4ALwAaCTUeqdBjWiLSo9lNwDHFyq8zX90+gNxa7c5EqcW
V9FmlVXr8VhfBzcZo1nXeNdXFT7tQ2yah/odtdcx+vRMSGJd1t/5k5bDd9wAvYdI
DblMAg+wiKKZ5KcdAkEA1cCakEN4NexkF5tHPRrR6XOY/XHfkqXxEhMqmNbB9U34
saTJnLWIHC8IXys6Qmzz30TtzCjuOqKRRy+FMM4TdwJBAJQZFPjsGC+RqcG5UvVM
iMPhnwe/bXEehShK86yJK/g/UiKrO87h3aEu5gcJqBygTq3BBBoH2md3pr/W+hUM
WBsCQQChfhTIrdDinKi6lRxrdBnn0Ohjg2cwuqK5zzU9p/N+S9x7Ck8wUI53DKm8
jUJE8WAG7WLj/oCOWEh+ic6NIwTdAkEAj0X8nhx6AXsgCYRql1klbqtVmL8+95KZ
K7PnLWG/IfjQUy3pPGoSaZ7fdquG8bq8oyf5+dzjE/oTXcByS+6XRQJAP/5ciy1b
L3NhUhsaOVy55MHXnPjdcTX0FaLi+ybXZIfIQ2P4rb19mVq1feMbCXhz+L1rG8oa
t5lYKfpe8k83ZA==
-----END PRIVATE KEY-----`;
const DEVICE_OLD_KEY = 'aLFBMWpxBrIDAD1Si/KVvm41';
const INIT_TOKEN = '1be86e8e18a9fa18b2b8d5432699dad0.ac008ed650fd087bfbecf2fda9d82e9835253ef24843e6b18fcd128b10763497bcf9d53e959f5377cde038c20ccf9d17f604c9b8bb6e61041def86729b2fc7408bd241e23c213ac57f0226ee656e2bb0a583ae0e4f3bf6c6ab6c490c9a6f0d8cdfd366aacf5d83193671a8f77cd1af1ff2e9145de92ec43ec87cf4bdc563f6e919fe32861b0e93b118ec37d8035fbb3c.59dd05c5d9a8ae726528783128218f15fe6f2c0c8145eddab112b374fcfe3d79';
const AUTH_KEY = 'guazi_cat_auth_v1';

const randomHex = (n) => Array.from({length: n}, () => '0123456789ABCDEF'[Math.floor(Math.random() * 16)]).join('');

// 筛选单一数据源（webox fields 格式），交给基类 fields() 映射 class/filters
const AREA = [['全部','0'],['大陆','大陆'],['香港','香港'],['台湾','台湾'],['美国','美国'],['韩国','韩国'],['日本','日本'],['英国','英国'],['法国','法国'],['泰国','泰国'],['印度','印度'],['其他','其他']];
const SORT = [['最新','d_id'],['最热','d_hits'],['推荐','d_score']];
function yearOpts() {
    const out = [['全部', '0']];
    for (let y = new Date().getFullYear(), e = y - 20; y >= e; y--) out.push([String(y), String(y)]);
    out.push(['更早', '2004']);
    return out;
}
const opts = (pairs) => pairs.map(([label, value]) => ({label, value}));

export default class 瓜子2K extends Spider {
    constructor(cfg) {
        super(cfg);
        const names = CLASS_NAME.split('&');
        const urls = CLASS_URL.split('&');
        this.classes = names.map((type_name, i) => ({type_id: urls[i], type_name}));
        this.fieldsDef = [
            {key: 'category', options: this.classes.map((c) => ({label: c.type_name, value: c.type_id}))},
            {key: 'area', name: '地区', options: opts(AREA)},
            {key: 'year', name: '年份', options: opts(yearOpts())},
            {key: 'sort', name: '排序', options: opts(SORT)},
        ];
        this.filters = this.fields(this.fieldsDef).filters;
        this.s = {hosts: HOSTS.slice(), hi: 0, token: INIT_TOKEN, tokenId: '', registered: false, deviceKey: randomHex(40), lastDeviceId: ''};
    }

    async init(cfg) {
        super.init(cfg);
        const saved = await this.local.get(AUTH_KEY);
        if (saved && typeof saved === 'object') {
            for (const k of ['token', 'tokenId', 'deviceKey', 'lastDeviceId']) {
                if (typeof saved[k] === 'string') this.s[k] = saved[k];
            }
            this.s.registered = !!saved.registered;
        }
        if (!this.s.deviceKey) this.s.deviceKey = randomHex(40);
        await this.ensureToken();
    }

    async saveAuth() {
        await this.local.set(AUTH_KEY, {
            token: this.s.token, tokenId: this.s.tokenId,
            deviceKey: this.s.deviceKey, registered: this.s.registered,
            lastDeviceId: this.s.lastDeviceId,
        });
    }

    // ---- crypto（基类桥；harmony 端注入同形宿主即可） ----
    md5Up(s) { return this.crypto.md5(s).toUpperCase(); }
    aesEnc(s) { return this.crypto.aesEncrypt(s, AES_KEY, AES_IV, {outputEncoding: 'hex'}).toUpperCase(); }
    aesDec(s, key, iv) { return this.crypto.aesDecrypt(s, key || AES_KEY, iv || AES_IV, {inputEncoding: 'hex', outputEncoding: 'utf8'}); }
    rsaEnc(s) { return this.crypto.rsaEncrypt(s, RSA_PUBLIC_KEY); }
    rsaDec(s) { return this.crypto.rsaDecrypt(s, RSA_PRIVATE_KEY); }

    headers(host) {
        if (!this.s.lastDeviceId) this.s.lastDeviceId = String(864150060000000 + Math.random() * 10000 | 0);
        return {
            'User-Agent': 'Lavf/57.83.100', code: 'GZ0369', deviceId: this.s.lastDeviceId,
            lang: 'zh_cn', 'Cache-Control': 'no-cache',
            'Content-Type': 'application/x-www-form-urlencoded',
            Version: '2604028',
            PackageName: 'com.ae06aebdbb.y286327f5a.ofe849883320260517',
            Ver: '3.0.3.2', 'api-ver': '3.0.3.2', Referer: host,
        };
    }

    buildRequest(params, keys) {
        const reqObj = keys ? keys.reduce((o, k) => (o[k] = params[k], o), {}) : params;
        const requestKey = this.aesEnc(JSON.stringify(reqObj));
        const rawKeys = this.rsaEnc(JSON.stringify({iv: AES_IV, key: AES_KEY}));
        const t = Math.floor(Date.now() / 1000).toString();
        const signature = this.md5Up(
            `token_id=,token=${this.s.token},phone_type=1,request_key=${requestKey},app_id=1,time=${t},keys=${rawKeys}*&zvdvdvddbfikkkumtmdwqppp?|4Y!s!2br`
        );
        return {time: t, request_key: requestKey, keys: rawKeys, signature};
    }

    async singleFetch(path, body, keys) {
        const {time, request_key, keys: rawKeys, signature} = this.buildRequest(body, keys);
        const dataStr =
            `token=${this.s.token}&token_id=&phone_type=1&time=${time}&phone_model=xiaomi-25031` +
            `&keys=${encodeURIComponent(rawKeys)}&request_key=${request_key}&signature=${signature}&app_id=1&ad_version=1`;
        for (const h of this.s.hosts) {
            try {
                const res = await this.net.req(h + path, {method: 'post', headers: this.headers(h), data: dataStr});
                if (res && res.content) {
                    const resp = JSON.parse(res.content);
                    if (resp.code !== 200) continue;
                    const data = resp.data;
                    if (!data) continue;
                    const bodyki = JSON.parse(this.rsaDec(data.keys));
                    return JSON.parse(this.aesDec(data.response_key, bodyki.key, bodyki.iv));
                }
            } catch (e) {}
        }
        return null;
    }

    async authRequest(path, params) {
        for (let i = 0; i < 3; i++) {
            const res = await this.singleFetch(path, params);
            if (res) return res;
        }
        return null;
    }

    async authAction(path, params) {
        const result = await this.authRequest(path, params);
        if (result && result.token) this.s.token = result.token;
        if (result && result.app_user_id) this.s.tokenId = result.app_user_id;
        await this.saveAuth();
        return result;
    }

    async signUp() {
        await this.authAction('/App/Authentication/Device/signUp', {
            new_key: this.s.deviceKey, old_key: DEVICE_OLD_KEY, phone_type: 1, code: '',
        });
        this.s.registered = true;
        await this.saveAuth();
    }

    async signIn() {
        await this.authAction('/App/Authentication/Device/signIn', {
            new_key: this.s.deviceKey, old_key: DEVICE_OLD_KEY,
        });
    }

    async refreshToken() {
        await this.authAction('/App/Authentication/Authenticator/refresh', {});
    }

    async ensureToken() {
        if (!this.s.token || !this.s.tokenId) {
            if (this.s.registered) await this.signIn();
            else await this.signUp();
            await this.refreshToken();
        }
    }

    async postData(path, body, keys) {
        await this.ensureToken();
        for (let attempt = 0; attempt < 3; attempt++) {
            const res = await this.singleFetch(path, body, keys);
            if (res) return res;
            if (attempt < 2) await this.ensureToken();
        }
        return null;
    }

    mapVodList(list) {
        return (list || []).map((i) => this.mapItem({
            id: `${i.vod_id}/${i.vod_continu}`, title: i.vod_name, poster: i.vod_pic,
            subtitle: i.vod_continu == 0 ? '电影' : `更至${i.vod_continu}集`,
        }));
    }

    async homeContent() {
        const data = await this.postData('/App/IndexList/indexList',
            {pageSize: '30', sort: 'd_id', page: 1, tid: 2}, ['pageSize', 'sort', 'page', 'tid']);
        return {
            class: this.classes, filters: this.filters,
            list: data && data.list ? this.mapVodList(data.list) : [],
        };
    }

    async homeVideoContent() {
        const data = await this.postData('/App/IndexList/indexList',
            {pageSize: '30', sort: 'd_id', page: 1, tid: 2}, ['pageSize', 'sort', 'page', 'tid']);
        return {list: data && data.list ? this.mapVodList(data.list) : []};
    }

    async categoryContent(tid, pg = 1, filter, extend = {}) {
        const data = await this.postData('/App/IndexList/indexList', {
            area: extend.area || '0', year: extend.year || '0', pageSize: '30',
            sort: extend.sort || 'd_id', page: pg || 1, tid,
        }, ['area', 'year', 'pageSize', 'sort', 'page', 'tid']);
        return {
            list: data && data.list ? this.mapVodList(data.list) : [],
            page: Number(pg || 1), pagecount: 999, limit: 30, total: 999999,
        };
    }

    async detailContent(ids) {
        const id = Array.isArray(ids) ? ids[0] : ids;
        if (!id) return {list: []};
        const vid = String(id).split('/')[0];
        const q = await this.postData('/App/IndexPlay/playInfo',
            {token_id: '', vod_id: vid, mobile_time: Math.floor(Date.now() / 1000).toString(), token: this.s.token},
            ['token_id', 'vod_id', 'mobile_time', 'token']);
        const j = await this.postData('/App/Resource/Vurl/show',
            {vurl_cloud_id: '2', vod_d_id: vid}, ['vurl_cloud_id', 'vod_d_id']);
        if (!q || !q.vodInfo || !j || !j.list) return {list: []};
        const v = q.vodInfo;
        const urls = j.list.map((item, idx) => {
            const n = [], p = [];
            Object.entries(item.play || {}).forEach(([k, val]) => {
                if (val && val.param) { n.push(k); p.push(val.param); }
            });
            return p.length ? `${j.list.length === 1 ? v.vod_name : idx + 1}$${p[p.length - 1]}||${n.join('@')}` : '';
        }).filter(Boolean);
        return {list: [{
            vod_id: vid, vod_name: v.vod_name, vod_pic: v.vod_pic,
            vod_actor: v.vod_actor || '', vod_director: v.vod_director || '',
            vod_area: v.vod_area || '', vod_lang: v.vod_lang || '',
            type_name: (v.videoTag || []).map(String).join(','),
            vod_year: v.vod_year,
            vod_content: (v.vod_use_content || v.vod_content || '').trim(),
            vod_play_from: '瓜子影视', vod_play_url: urls.join('#'),
        }]};
    }

    async searchContent(key, quick, pg = 1) {
        const data = await this.postData('/App/Index/findMoreVod',
            {keywords: key, order_val: '1', page: pg || 1}, ['keywords', 'order_val', 'page']);
        return {
            list: data && data.list ? this.mapVodList(data.list) : [],
            page: Number(pg || 1), pagecount: 999, limit: 30, total: 999999,
        };
    }

    async playerContent(flag, id) {
        const parts = String(id).split('||');
        if (parts.length < 2) return {parse: 0, playUrl: '', url: ''};
        const nameAndParam = parts[0], resStr = parts[1];
        const dollarIdx = nameAndParam.indexOf('$');
        const param = dollarIdx >= 0 ? nameAndParam.substring(dollarIdx + 1) : nameAndParam;
        const params = {};
        param.split('&').forEach((p) => {
            if (p.includes('=')) {
                const idx = p.indexOf('=');
                params[p.substring(0, idx)] = p.substring(idx + 1);
            }
        });
        const resolutions = resStr.split('@').filter(Boolean).sort((a, b) => (parseInt(b) || 0) - (parseInt(a) || 0));
        for (const res of resolutions) {
            params.resolution = res;
            const d = await this.postData('/App/Resource/VurlDetail/showOne', params, Object.keys(params));
            if (d && (d.url || d.m3u8 || d.vurl)) {
                return {
                    parse: 0, playUrl: '', url: d.url || d.m3u8 || d.vurl,
                    header: {'User-Agent': 'Lavf/57.83.100', Referer: 'http://WJiZxLXA2.com/'},
                };
            }
        }
        return {parse: 0, playUrl: '', url: ''};
    }
}
