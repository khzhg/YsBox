# Ys影视 完整功能与源编写说明

> 版本 1.0.0 ｜ 基于 FongMi TV（CatVod 系）深度魔改 ｜ Android TV 大屏 + 手机双形态

---

## 目录

- [第一部分：软件功能详解](#第一部分软件功能详解)
- [第二部分：配置（源）完整格式](#第二部分配置源完整格式)
- [第三部分：Spider 爬虫开发完整指南](#第三部分spider-爬虫开发完整指南)
- [第四部分：小说 / 漫画 / 音乐 / 短剧 直达机制](#第四部分小说--漫画--音乐--短剧-直达机制)
- [第五部分：本地 HTTP API 完整参考](#第五部分本地-http-api-完整参考)
- [第六部分：构建、签名与安装](#第六部分构建签名与安装)
- [第七部分：常见问题排查](#第七部分常见问题排查)

---

# 第一部分：软件功能详解

## 1.1 点播（VOD）

| 功能 | 说明 |
|------|------|
| 多站点分类浏览 | 每个站点可定义多个分类，支持筛选器（年份/地区/类型等） |
| 多站点并行搜索 | 一次搜索并发请求所有启用搜索的站点，关键词自动繁体转简体 |
| 播放失败自动换源 | 依次尝试：解析器 → 当前线路 → 搜索其他站 → 下一站点 |
| 观看记录 | 保留 60 天，记录播放位置可续播 |
| 收藏 | 收藏影片，支持多设备同步 |
| 无痕模式 | 不写入观看记录 |
| 剪贴板口令识别 | 复制分享口令或配置链接后回到首页，自动询问是否导入 |
| 首页推荐 | Spider 的 `homeVideoContent()` 提供推荐位 |
| 文件夹层级 | `vod_tag: "folder"` 或 `cate` 字段可构建多级目录 |

## 1.2 播放器

| 功能 | 说明 |
|------|------|
| 播放内核 | ExoPlayer（Media3）+ FFmpeg 软解，硬解失败自动降级软解 |
| IJK 内核 | 从 webhtv 移植 ijkplayer 0.8.8，可在设置中切换 |
| 渲染视图 | SurfaceView / TextureView 可选 |
| DRM | Widevine、PlayReady、ClearKey，支持 `#KODIPROP` 声明 |
| 弹幕 | DanmakuFlameMaster 内核，与播放时间轴同步，取消强制白化、支持颜色渐变、远程推送 |
| 字幕 | SRT / SSA / ASS 外挂字幕，系统 CaptioningManager，远程即时注入，独立字幕设置页可调样式/大小/偏移 |
| 播放控制 | 倍速（0.5x–3x）、多缩放比例、画中画（PiP）、后台音频播放、片头片尾自动跳过 |
| 短剧模式 | 竖屏全屏播放器，支持选集直传（episodesJson），可后台弹详情页定位 |

## 1.3 直播（Live）

| 功能 | 说明 |
|------|------|
| 源格式 | M3U、TXT（`#genre#` 分组）、JSON 三种 |
| EPG | XMLTV（含 `.gz` 压缩）每 6 小时自动刷新，也支持 API 模板 |
| 时移/追看 | 按频道或来源配置 `catchup` 模板 |
| 频道管理 | 收藏、隐藏分组密码保护、频道号、Logo |
| 多线路 | 一个频道可配多条 URL，按序回退，支持 `$线路名` 标注 |

## 1.4 小说 / 漫画 / 音乐 / 短剧 直达（本版本重点）

点击分类条目时按顺序自动分流，**不经过详情页中转**：

```
小说 → 漫画 → 音乐 → 短剧 → 普通视频详情页
```

| 类型 | 默认识别关键词 | 直达界面 | 阅读器/播放器功能 |
|------|--------------|---------|------------------|
| 小说 | `小说,阅读,[读],书` | 小说阅读器 | 四主题（羊皮纸/白纸/护眼绿/夜间）、上下滚动/左右翻页/瞬切三种模式、字号调节、行距、TTS 朗读逐句高亮、自动翻页、书签、章节搜索、目录内嵌面板、正文缓存与预取 |
| 漫画 | `漫画,漫,条漫,韩漫,日漫,[漫],manga,comic` | 漫画阅读器 | 四主题、进度条+百分比、卡片工具栏（轻点图片呼出/收起）、触底自动续接下一章、横竖阅读方向、自动滚屏三档速度、缩放适应、跳页、存图到相册、章节目录、更多菜单（15项） |
| 音乐 | `[听],音乐` + 后缀 | 音乐播放器 | 歌词、封面、播放进度与共享播放器复用，后台详情页解析起播 |
| 短剧 | `短剧,[短],漫剧` + 竖屏/micro | 竖屏短剧播放器 | 全屏沉浸、选集直传、后台解析定位 |

**识别范围**：插件文件名、分类名、条目标题任一命中即可（不区分大小写，逗号/空格/分号分隔）。

**个性功能设置项**（设置 → 个性功能）：

| 设置项 | 作用 |
|--------|------|
| 小说直达关键词 / 漫画直达关键词 / 音乐识别关键词 / 短剧识别关键词 | 自定义命中词，支持重置 |
| 小说/漫画/音乐/短剧详情页开关 | 控制返回时是否显示中间详情页 |
| 封面标识 | 播放链接含标识（默认 `pics,novel`）时详情页播放层只显示封面，不尝试播放 |
| 音乐后缀名 | 默认 `.mp3,.flac,.wav,.ape,.m4a,.aac,.ogg,.oga,.opus,.wma,.aiff,.aif,.mid,.midi,.dsf,.dff`，可自定义 |

**后台加载流程**（小说/漫画/音乐/短剧统一）：
```
分类页点条目
  → 立即进入目标阅读器/播放器（显示"正在加载目录…"）
  → 后台 detailContent(siteKey, vodId) 补全章节表
  → 自动选第一条线路，playerContent 拉当前章图片/正文/播放地址
  → 渲染
  → 返回时回到后台详情页，走无缝接管逻辑（不重复 new 详情页）
```

## 1.5 网络与扩展

| 功能 | 说明 |
|------|------|
| 爬虫引擎 | Java JAR（DexClassLoader）、JavaScript（QuickJS）、Python（Chaquopy 3.10）三种 |
| DoH | DNS over HTTPS，支持 bootstrap IP 避免循环解析 |
| 代理 | HTTP / HTTPS / SOCKS4 / SOCKS5，支持账号密码，按域名正则分流，全局 `.*` |
| Hosts 覆盖 | `原域名=目标域名/IP`，支持通配符 `*` |
| CORS 注入 | 对指定 host 注入响应头解除跨域限制 |
| 广告过滤 | 域名黑名单，请求直接拦截 |
| WebView 嗅探 | regex 拦截媒体 URL，UA 伪装，自动点击/关广告脚本 |
| DLNA | 手机版 DMC 主动投放，电视版 DMR 接收投放 |
| Android Auto | 车机端浏览播放记录与直播频道 |
| 本地 HTTP API | 9978–9998 端口，详见第五部分 |

## 1.6 界面与主题

| 功能 | 说明 |
|------|------|
| 胶囊背景统一联动 | 详情页卡片、线路/选集胶囊、功能页/设置页行项、底部导航胶囊，全部由 `ChipThemeHelper` 统一管理 |
| 弹窗主题 | `DialogThemeHelper` 提供白霜/霓虹/ios/毛玻璃/壁纸/强调色等风格，漫画阅读器弹窗亦跟随 |
| 全屏沉浸 | IMMERSIVE_STICKY + WindowInsetsController 双 API，上滑临时呼出系统栏 |
| 详情页选集 | 流式布局，胶囊宽度随文字自适应，超长文本 1/3 屏封顶跑马灯 |
| 底部导航 | 悬浮胶囊，图标垂直居中，上滑隐藏/下滑显示 |
| 全局字体缩放 | 所有界面字体按比例缩放 |

---

# 第二部分：配置（源）完整格式

## 2.1 配置入口

应用主配置为 JSON，可通过 URL、本地路径、或直接粘贴字符串加载。

## 2.2 顶层字段完整表

| 字段 | 类型 | 说明 |
|------|------|------|
| `spider` | string | 全局 Spider JAR 路径/URL，支持相对路径 `./`、`../` |
| `wallpaper` | string | 壁纸图片或视频路径/URL，支持静态图/GIF/视频 |
| `logo` | string | 应用 Logo 路径/URL |
| `notice` | string | 启动公告 |
| `sites` | array&lt;Site&gt; | 点播站点列表 |
| `parses` | array&lt;Parse&gt; | 解析规则列表 |
| `lives` | array&lt;Live&gt; | 直播来源列表 |
| `doh` | array&lt;Doh&gt; | DNS over HTTPS 配置 |
| `proxy` | array&lt;Proxy&gt; | 代理配置 |
| `rules` | array&lt;Rule&gt; | 网络拦截规则 |
| `headers` | array&lt;Header&gt; | 响应头注入 |
| `hosts` | array&lt;string&gt; | DNS 覆盖 |
| `flags` | array&lt;string&gt; | 平台标记（VIP 解析器用，如 `qq`、`youku`） |
| `ads` | array&lt;string&gt; | 广告域名黑名单 |
| `danmaku` | string | 弹幕搜索 API |

## 2.3 sites 字段完整表

| 字段 | 类型 | 说明 |
|------|------|------|
| `key` | string | **必填**，站点唯一标识（主键，不可重复） |
| `name` | string | 站点显示名称 |
| `type` | integer | 站点类型，见下表 |
| `api` | string | API URL 或 Spider 类名（如 `csp_Push`） |
| `ext` | string / object | 传给 `init(context, ext)` 的扩展数据 |
| `jar` | string | 该站点专用 Spider JAR，覆盖全局 `spider` |
| `click` | string | 点击拦截 URL/规则 |
| `playUrl` | string | 播放 URL 前缀或转换规则 |
| `hide` | integer | `1` 隐藏此站点 |
| `timeout` | integer | 请求超时秒数 |
| `searchable` | integer | `0` 关闭搜索，`1` 开启（默认） |
| `changeable` | integer | `0` 关闭换线路，`1` 开启（默认） |
| `quickSearch` | integer | `0` 关闭快搜，`1` 开启 |
| `indexs` | integer | `1` 作为索引站点 |
| `categories` | array&lt;string&gt; | 分类白名单 |
| `header` | object | 该站点请求头，键值对 |
| `style` | object | 卡片样式：`type`(rect/oval/list) + `ratio`(0.75/1/1.33/1.78) |

**type 对照表：**

| type | api 写法 | 请求方式 | 返回格式 |
|------|---------|---------|---------|
| 0 | `http://...` | GET `?ac=videolist&...` | XML |
| 1 | `http://...` | GET，筛选参数 `f=` | JSON |
| 3 | `csp_类名` / `xxx.js` / `xxx.py` | Spider 直接调用 | JSON 字符串 |
| 4 | `http://...` | GET，`ext` Base64 编码为 `ext=` | JSON |

## 2.4 parses 解析规则

| 字段 | 说明 |
|------|------|
| `name` | 解析器名称 |
| `type` | 0=嗅探 / 1=JSON API / 2=JSON 扩展 / 3=JSON 聚合 / 4=超级解析 |
| `url` | 解析接口 URL，通常待解析 URL 作为后缀 |
| `ext.flag` | 适用平台旗标数组，如 `["qq","youku"]` |
| `ext.header` | 解析请求头 |

## 2.5 lives 直播来源

```json
{
  "name": "直播",
  "url": "./live.m3u",
  "api": "",
  "ext": "",
  "jar": "",
  "click": "",
  "logo": "https://example.com/logo/{id}.png",
  "epg": "https://epg.example.com/api?id={id},https://epg.example.com/xmltv.xml.gz",
  "ua": "Mozilla/5.0",
  "origin": "https://example.com",
  "referer": "https://example.com/",
  "timeZone": "Asia/Shanghai",
  "timeout": 15,
  "header": {},
  "catchup": { "type": "append", "source": "?playseek=${(b)yyyyMMddHHmmss}-${(e)yyyyMMddHHmmss}" },
  "groups": [],
  "boot": true,
  "pass": false
}
```

**groups / channel 字段：**

| 层级 | 字段 | 说明 |
|------|------|------|
| Group | `name` | 分组名 |
| Group | `pass` | 分组密码 |
| Group | `channel` | 频道数组 |
| Channel | `name` | 频道名 |
| Channel | `urls` | 播放 URL 数组，可加 `$线路名` 后缀 |
| Channel | `number` | 频道号 |
| Channel | `logo` / `epg` / `ua` / `origin` / `referer` / `header` | 覆盖来源默认值 |
| Channel | `format` | MIME type，如 `application/x-mpegURL` |
| Channel | `tvgId` / `tvgName` | EPG 匹配 ID/名称 |
| Channel | `parse` | `0` 不解析，`1` 解析 |
| Channel | `catchup` / `drm` | 时移模板 / DRM 设置 |

## 2.6 网络配置字段

**doh：**
```json
{ "name": "Google", "url": "https://dns.google/dns-query", "ips": ["8.8.4.4","8.8.8.8"] }
```

**proxy：**
```json
{ "name": "规则名", "hosts": ["googlevideo.com", ".*"], "urls": ["socks5://user:pass@127.0.0.1:7891"] }
```
URL 格式：`scheme://[username:password@]host:port`，支持 http / https / socks4 / socks5。`hosts` 中的 `.*` 表示全局代理。

**rules：**
```json
{
  "name": "规则名",
  "hosts": ["video.example.com"],
  "regex": ["m3u8?token="],
  "exclude": ["preview.json"],
  "script": ["document.querySelector('.close-btn').click()"]
}
```

**headers：**
```json
{ "host": "stream.example.com", "header": { "Access-Control-Allow-Origin": "*", "User-Agent": "okhttp/3.12.13" } }
```

**hosts（DNS 覆盖）：**
```json
["stream.example.com=1.2.3.4", "*.itv.cmvideo.cn=base-v4.example.com"]
```

**ads：** `["ads.example.com", "tracker.example.net"]`

## 2.7 弹幕接口

- URL 含 `{name}` / `{episode}` → GET 请求，替换占位符
- URL 不含占位符 → POST 请求，`name`、`episode` 作为 form 字段
- 响应：`[{"url":"弹幕文件URL","name":"显示名"}]`

---

# 第三部分：Spider 爬虫开发完整指南

## 3.1 生命周期

```
init(context, ext)                     初始化（一次）
  ├─ homeContent(filter)               首页分类 + 筛选器
  ├─ homeVideoContent()                首页推荐
  ├─ categoryContent(tid,pg,filter,extend)  分类列表（分页）
  ├─ detailContent(ids)                详情 + 集数列表
  ├─ searchContent(key,quick[,pg])     搜索
  ├─ playerContent(flag,id,vipFlags)   播放/图片/正文解析
  ├─ liveContent(url)                  直播频道列表
  ├─ proxy(params)                     本地代理
  ├─ action(action)                    自定义动作
  └─ destroy()                         销毁
```

## 3.2 方法签名与返回

所有方法默认返回空字符串 `""`，只覆写需要的方法即可。

### init
```java
public void init(Context context, String extend) throws Exception
```
`extend` 来自站点配置的 `ext`。

### homeContent
```java
public String homeContent(boolean filter) throws Exception
```
返回：
```json
{
  "class": [
    { "type_id": "1", "type_name": "电影", "land": 0, "circle": 0, "ratio": 0.75 },
    { "type_id": "2", "type_name": "电视剧" }
  ],
  "filters": {
    "1": [
      { "key": "area", "name": "地区", "init": "", "value": [{"n":"全部","v":""},{"n":"大陆","v":"大陆"}] },
      { "key": "year", "name": "年份", "value": [{"n":"全部","v":""},{"n":"2025","v":"2025"}] }
    ]
  }
}
```

### categoryContent
```java
public String categoryContent(String tid, String pg, boolean filter, HashMap<String,String> extend) throws Exception
```
返回 `{"list":[Vod...],"pagecount":10}`，`extend` 是用户选的筛选条件，如 `{"area":"大陆","year":"2025"}`。

### detailContent
```java
public String detailContent(List<String> ids) throws Exception
```
返回 `{"list":[Vod完整对象]}`，必须包含 `vod_play_from` 和 `vod_play_url`。

### searchContent
```java
public String searchContent(String key, boolean quick) throws Exception
public String searchContent(String key, boolean quick, String pg) throws Exception
```
框架自动繁转简；`quick=true` 且站点 `quickSearch=0` 时不会调用。

### playerContent
```java
public String playerContent(String flag, String id, List<String> vipFlags) throws Exception
```
返回示例（直接播放）：
```json
{
  "parse": 0,
  "url": "https://cdn.example.com/ep1.m3u8",
  "header": { "Referer": "https://www.example.com/", "User-Agent": "Mozilla/5.0" },
  "format": "application/x-mpegURL"
}
```
返回示例（需解析）：
```json
{ "parse": 1, "url": "https://www.youku.com/video/id_xxx.html", "flag": "youku", "playUrl": "parse:默认" }
```

`playerContent` 完整返回字段：

| 字段 | 说明 |
|------|------|
| `url` | 实际播放/图片/正文 URL |
| `parse` / `jx` | `0` 直接播放，`1` 需二次解析 |
| `playUrl` | `json:…`（JSON 解析器）/ `parse:解析器名` / URL 前缀 |
| `flag` | 覆盖来源旗标 |
| `jxFrom` | 强制指定解析器旗标 |
| `format` | MIME type，跳过格式自动检测 |
| `header` | 播放请求头 |
| `click` | 点击拦截 URL |
| `key` | 来源 key，用于查找 `Site.click` |
| `code` | 非零抑制 `msg` 显示 |
| `subs` | 字幕数组 |
| `danmaku` | 弹幕数组 |
| `drm` | DRM 设置 |
| `artwork` / `desc` | 封面 / 描述 |
| `position` | 续播位置（毫秒） |
| `lrc` | 歌词 URL |

### Vod 对象完整字段

| 字段 | 说明 |
|------|------|
| `vod_id` | **必填**，唯一 ID，传给 `detailContent` |
| `vod_name` | 标题 |
| `vod_pic` | 封面图 URL |
| `vod_remarks` | 角标文字，如「更新至12集」 |
| `type_name` | 分类名 |
| `vod_year` / `vod_area` / `vod_director` / `vod_actor` | 年份/地区/导演/演员 |
| `vod_content` | 简介 |
| `vod_play_from` | 线路名，多条用 `$$$` 分隔 |
| `vod_play_url` | 集数串，格式见下 |
| `vod_tag` | `folder` = 文件夹 |
| `action` | 自定义点击动作 |
| `cate` | 文件夹样式：`land`/`circle`/`ratio` |
| `land` / `circle` / `ratio` | 卡片显示覆盖 |
| `style` | 卡片样式覆盖 |

**集数编码规则：**

```
分隔符：
  $$$  分隔线路
  #    分隔同一线路的集数
  $    分隔集名与集地址

vod_play_from = "线路一$$$线路二"
vod_play_url  = "第01集$url1#第02集$url2$$$第01集$url3#第02集$url4"
```

集地址（`$` 后面部分）就是 `playerContent` 的 `id` 参数。

**完整 detailContent 示例：**
```json
{
  "list": [{
    "vod_id": "67890",
    "vod_name": "示例电视剧",
    "vod_pic": "https://example.com/pic.jpg",
    "vod_year": "2025",
    "vod_area": "大陆",
    "vod_content": "这是一部示例电视剧...",
    "vod_play_from": "主线路$$$备用线路",
    "vod_play_url": "第01集$https://cdn1/ep1.m3u8#第02集$https://cdn1/ep2.m3u8$$$第01集$https://cdn2/ep1.m3u8#第02集$https://cdn2/ep2.m3u8"
  }]
}
```

### 字幕 / 弹幕 / DRM 结构

**Sub：**
```json
{ "url": "字幕URL（必填）", "name": "繁体中文", "lang": "zh-tw", "format": "text/x-ssa", "flag": 0 }
```
`format` 常用 `text/x-ssa`、`application/x-subrip`；`flag=2` 强制显示。

**Danmaku：**
```json
{ "url": "弹幕XML URL", "name": "默认弹幕" }
```

**Drm：**
```json
{ "type": "widevine", "key": "License Server URL", "header": {}, "forceKey": false }
```
`type` 支持 widevine / playready / clearkey。

### proxy 方法（本地代理）

```java
public Object[] proxy(Map<String,String> params) throws Exception {
    // 200 正常
    return new Object[]{200, "video/mp2t", inputStream};
    // 302 重定向
    // return new Object[]{302, "text/plain", stream, Map.of("Location", url)};
}
```

爬虫返回的 URL 中使用 `proxy://` 走本地代理：
| 语言 | URL 前缀 | 获取代理 URL 方法 |
|------|---------|------------------|
| Java | `proxy://` | `Proxy.getUrl(boolean local)` |
| Python | `proxy://?do=py` | `getProxyUrl(boolean local)` |
| JavaScript | `proxy://?do=js` | `getProxy(boolean local)` |

`local=true` 返回 `127.0.0.1`，`false` 返回局域网 IP。

## 3.3 三种爬虫引擎示例

### JavaScript（QuickJS）

站点配置：`{"type":3,"api":"spider.js"}`，文件放应用目录。

```javascript
var Spider = {
  init: function (ext) {},
  homeContent: function (filter) {
    return JSON.stringify({class:[{type_id:"1",type_name:"电影"}]});
  },
  categoryContent: function (tid, pg, filter, extend) {
    var html = GET("https://example.com/list/" + tid + "?page=" + pg);
    var list = [];
    // 解析 html，填充 list
    return JSON.stringify({list: list, pagecount: 10});
  },
  detailContent: function (ids) {
    var html = GET("https://example.com/detail/" + ids[0]);
    var vod = {vod_id: ids[0], vod_name: "...", vod_play_from: "线路一", vod_play_url: "正片$https://..."};
    return JSON.stringify({list:[vod]});
  },
  searchContent: function (key, quick) {
    return JSON.stringify({list: []});
  },
  playerContent: function (flag, id, vipFlags) {
    return JSON.stringify({parse:0, url:id});
  }
};
```

### Python（Chaquopy 3.10）

站点配置：`{"type":3,"api":"spider.py"}`。

```python
import json

class Spider:
    def init(self, ext):
        pass

    def homeContent(self, filter):
        return json.dumps({"class": [{"type_id": "1", "type_name": "电影"}]})

    def categoryContent(self, tid, pg, filter, extend):
        # 用 requests 抓页面并解析
        return json.dumps({"list": [], "pagecount": 1})

    def detailContent(self, ids):
        vod = {"vod_id": ids[0], "vod_name": "示例", "vod_play_from": "线路一", "vod_play_url": "正片$https://..."}
        return json.dumps({"list": [vod]})

    def searchContent(self, key, quick):
        return json.dumps({"list": []})

    def playerContent(self, flag, id, vipFlags):
        return json.dumps({"parse": 0, "url": id})
```

### Java JAR

站点配置：`{"type":3,"api":"csp_MySource","jar":"./spider.jar"}`。

```java
package com.github.catvod.spider;
import com.github.catvod.crawler.Spider;
import java.util.*;

public class MySource extends Spider {
    @Override
    public void init(android.content.Context context, String extend) {}

    @Override
    public String homeContent(boolean filter) {
        return "{\"class\":[{\"type_id\":\"1\",\"type_name\":\"电影\"}]}";
    }

    @Override
    public String categoryContent(String tid, String pg, boolean filter, HashMap<String,String> extend) {
        return "{\"list\":[],\"pagecount\":1}";
    }

    @Override
    public String detailContent(List<String> ids) {
        return "{\"list\":[{\"vod_id\":\"" + ids.get(0) + "\",\"vod_name\":\"示例\",\"vod_play_from\":\"线路一\",\"vod_play_url\":\"正片$https://...\"}]}";
    }

    @Override
    public String searchContent(String key, boolean quick) {
        return "{\"list\":[]}";
    }

    @Override
    public String playerContent(String flag, String id, List<String> vipFlags) {
        return "{\"parse\":0,\"url\":\"" + id + "\"}";
    }
}
```

---

# 第四部分：小说 / 漫画 / 音乐 / 短剧 直达机制

## 4.1 分流判定源码逻辑

在 `TypeFragment.onItemClick()` 中，点击顺序：

```java
if (item.getAction() != null && !item.getAction().isEmpty())
    mViewModel.action(getKey(), item.getAction());          // 自定义动作优先
else if (item.isFolder())
    getParent().openFolder(...);                            // 文件夹
else if (NovelHelper.shouldDirectPlay(...))                 // 小说
    VideoActivity.startNovelDirect(...);
else if (ComicHelper.shouldDirectPlay(...))                 // 漫画
    VideoActivity.startComicDirect(...);
else if (MusicHelper.shouldDirectPlay(...))                 // 音乐
    VideoActivity.startMusicBackground(...);
else if (ShortDramaHelper.shouldDirectPlay(...))            // 短剧
    VideoActivity.startShortDrama(...);
else
    VideoActivity.start(...);                               // 普通视频详情页
```

三类 Helper 的 `shouldDirectPlay()` 判定：`插件文件名命中 || 分类名命中 || 标题命中`。

插件文件名判定：取 `site.api` 最后一段（去掉 `?` 后的 query），再匹配关键词。  
例：`api = "https://example.com/py/漫画源.py?token=xxx"` → 文件名 `漫画源.py` → 命中「漫画」。

短剧分类额外判定：`分类名` 含「竖屏」或「micro」（不区分大小写）也算短剧。

## 4.2 关键词设置与匹配规则

| 类型 | 默认关键词 | 设置项 |
|------|-----------|--------|
| 小说 | `小说,阅读,[读],书` | 小说直达关键词 |
| 漫画 | `漫画,漫,条漫,韩漫,日漫,[漫],manga,comic` | 漫画直达关键词 |
| 音乐 | `[听],音乐` + 后缀名 | 音乐识别关键词 / 音乐后缀名 |
| 短剧 | `短剧,[短],漫剧` | 短剧识别关键词 |

匹配规则：逗号 / 空格 / 分号分隔（中英文均可），**不区分大小写**，命中任意任一关键词即通过。

音乐后缀默认：`.mp3,.flac,.wav,.ape,.m4a,.aac,.ogg,.oga,.opus,.wma,.aiff,.aif,.mid,.midi,.dsf,.dff`  
URL 判断时先去掉 `?query` 和 `#fragment` 再匹配后缀。

## 4.3 ReadingGate 自动识别（无关键词时）

即使没有关键词，播放结果层也会按内容自动识别：

| 信号 | 判定 |
|------|------|
| `pics://` 协议 | 漫画（8.83 语义：非视频） |
| `manga://` 协议 | 漫画 |
| `novel://` 协议 | 小说（`novel://{title,content,id,...}` JSON） |
| ≥3 段、全是图片 URL、同域名、无视频标记 | 漫画 |
| 长段纯文本 ≥200 字 | 小说 |
| 播放链接含封面标识（`pics`/`novel`） | 详情页播放层只显示封面 |

## 4.4 小说 / 漫画源返回格式

**章节编码**：与普通视频相同，用 `vod_play_from` / `vod_play_url`（`$$$`/`#`/`$`）。

**漫画 playerContent 返回**：
```json
{
  "parse": 0,
  "url": "pics://https://img.example.com/1.jpg&&https://img.example.com/2.jpg&&https://img.example.com/3.jpg",
  "header": { "Referer": "https://www.example.com/" }
}
```
或直接多张图片 URL（支持 `&&`、`#`、逗号、换行分隔）：
```json
{ "parse": 0, "url": "https://img.example.com/1.jpg\nhttps://img.example.com/2.jpg\nhttps://img.example.com/3.jpg" }
```

**小说 playerContent 返回**：
```json
{
  "parse": 0,
  "url": "novel://{\"title\":\"第一章\",\"content\":\"正文内容...\",\"id\":\"1\"}"
}
```
或纯文本：
```json
{ "parse": 0, "url": "第一章\n这是正文第一段。\n这是正文第二段。" }
```

**推荐做法**：把「小说」「漫画」写进站点名、分类名或标题，直达识别最稳；协议识别作为兜底。

## 4.5 阅读器操作速查

**漫画阅读器**：
- 轻点图片：呼出/收起上下工具栏
- 底栏第一行：上一章 / 目录 / 下一章 / 宽度
- 底栏第二行：跳页 / 全屏 / 主题 / 自动 / 方向 / 更多
- 触底自动续接下一章（无提示），横向模式一屏一页吸附
- 更多菜单 14 项：上一章、下一章、目录、跳页、自动滚屏、阅读方向、滚屏速度、缩放适应、主题切换、保存当前页、复制地址、回到第一张、重新加载、进度信息
- 弹窗跟随全局胶囊背景

**小说阅读器**：
- 顶栏：书名 + 章节名
- 底栏第一行：上一章/目录/下一章/设置；第二行：字号/主题/翻页/自动/朗读/书签
- 三种翻页模式、主题循环、字号增减、行距、TTS、书签、护眼提醒

---

# 第五部分：本地 HTTP API 完整参考

应用启动后绑定本地 HTTP 服务，端口从 **9978** 依次尝试到 **9998**。  
基址：`http://127.0.0.1:{port}`，默认 GET/POST 均支持。

## 5.1 /action 动作指令

| do 参数 | 参数 | 说明 |
|--------|------|------|
| `control` | `type` | 播放控制：play/pause/stop/replay/prev/next/repeat |
| `danmaku` | `text` | 即时发送一条弹幕 |
| `refresh` | `type`,`path`,`json` | 刷新 live/detail/player，或推送 subtitle/danmaku/vod |
| `push` | `url` | 推送 URL 播放 |
| `file` | `path` | 打开本地文件：.apk 安装 / .srt .ssa .ass 注入字幕 / 其他打开设置 |
| `search` | `word` | 触发搜索 |
| `setting` | `text`,`name` | 加载配置（内容或 URL） |
| `cast` | `config`,`device`,`history` | DLNA 投放 |
| `sync` | `type`,`device`,`force`,`mode` + POST body | 多设备同步观看记录/收藏 |

示例：
```
http://127.0.0.1:9978/action?do=control&type=next
http://127.0.0.1:9978/action?do=push&url=http%3A%2F%2Fexample.com%2Fv.m3u8
http://127.0.0.1:9978/action?do=refresh&type=subtitle&path=http://example.com/sub.srt
```

## 5.2 /cache 缓存读写

Key 计算：`"cache_" + (rule ? rule+"_" : "") + key`

| do | 参数 | 说明 |
|----|------|------|
| `get` | `key`,`rule` | 读取 |
| `set` | `key`,`value`,`rule` | 写入 |
| `del` | `key`,`rule` | 删除 |

## 5.3 /media 播放状态

`GET /media` 返回 JSON：
```json
{
  "url": "https://cdn.example.com/video.m3u8",
  "state": 3,
  "speed": 1.0,
  "title": "示例电影",
  "artist": "来源名",
  "artwork": "https://example.com/cover.jpg",
  "duration": 7200000,
  "position": 1234567
}
```
`state`：1=缓冲 2=暂停 3=播放，-1=无。

## 5.4 文件系统端点

| 端点 | 说明 |
|------|------|
| `/file/{path}` | 列目录 / 下载文件（支持 Range 206 / ETag 304） |
| `/upload?path=` | multipart 上传，`.zip` 自动解压 |
| `/newFolder?path=&name=` | 新建文件夹 |
| `/delFolder?path=` | 删除文件夹 |
| `/delFile?path=` | 删除文件 |

## 5.5 其他端点

| 端点 | 说明 |
|------|------|
| `/parse?jxs=&url=` | 返回解析 HTML 页面供 WebView 使用 |
| `/proxy?...` | 转发到爬虫 `proxy()` 方法 |
| `/device` | 返回设备信息 JSON：uuid/name/ip/type/serial/eth/wlan/time |

## 5.6 端点总览

| 端点 | 方法 | 参数 |
|------|------|------|
| `/action?do=control` | GET/POST | type |
| `/action?do=danmaku` | GET/POST | text |
| `/action?do=refresh` | GET/POST | type,path,json |
| `/action?do=push` | GET/POST | url |
| `/action?do=file` | GET/POST | path |
| `/action?do=search` | GET/POST | word |
| `/action?do=setting` | GET/POST | text,name |
| `/action?do=cast` | GET/POST | config,device,history |
| `/action?do=sync` | POST | type,device,force,mode |
| `/cache?do=get/set/del` | GET/POST | key,value,rule |
| `/media` | GET | — |
| `/file/{path}` | GET | — |
| `/upload` | POST | path (multipart) |
| `/newFolder` `/delFolder` `/delFile` | GET | path,name |
| `/parse` | GET | jxs,url |
| `/proxy` | GET/POST | 自定义 |
| `/device` | GET | — |

---

# 第六部分：构建、签名与安装

| 项目 | 值 |
|------|-----|
| 应用名 | Ys影视 |
| 包名 | `com.fongmi.android.ys` |
| minSdk | 24（Android 7.0） |
| ABI | arm64-v8a、armeabi-v7a |
| flavor | leanback（电视版）、mobile（手机版） |
| versionName | 1.0.0 |
| versionCode | git 提交数自动递增 |
| 签名 | 内置 `app/ys.jks`，产物已签名可直接覆盖安装 |

**打包命令：**
```bash
./gradlew assembleMobileArm64_v8aRelease
./gradlew assembleMobileArmeabi_v7aRelease
./gradlew assembleLeanbackArm64_v8aRelease
./gradlew assembleLeanbackArmeabi_v7aRelease
```

**本版本产物**：`/storage/emulated/0/Download/Operit/arm64_v8a-release.apk`

---

# 第七部分：常见问题排查

**Q：漫画/小说显示「0 张」或空白？**  
A：检查后台 `detailContent` 是否返回了章节列表；阅读器会先显示「正在加载目录…」，再拉图片。若失败会显示「加载目录失败：原因」。确认源返回的 `vod_play_url` 集地址有效，且 `playerContent` 能返回图片串。

**Q：进不去直达，还是显示详情页？**  
A：检查插件文件名/分类名/标题是否命中关键词（设置 → 个性功能可查看/修改），或 `playerContent` 是否返回 `pics://` / `novel://` 协议。

**Q：图片加载失败？**  
A：防盗链站点需要正确的 `Referer`——站点配置加 `header: {"Referer": "..."}`，或在 `playerContent` 返回的 `header` 中给出。

**Q：音画不同步？**  
A：设置中切换 IJK / ExoPlayer 内核，或调整软解/硬解。

**Q：本地 API 端口是多少？**  
A：从 9978 开始找第一个可用端口，最大 9998。访问 `/device` 可以看到设备 IP 与端口。

---

## 附录：项目内参考文档

| 文件 | 内容 |
|------|------|
| `docs/CONFIG.md` | Vod / Live 配置完整字段说明 |
| `docs/SPIDER.md` | Spider 全部方法规格 |
| `docs/LOCAL.md` | 本地 HTTP API 完整端点 |
| `docs/LIVE.md` | 直播源格式完整说明 |