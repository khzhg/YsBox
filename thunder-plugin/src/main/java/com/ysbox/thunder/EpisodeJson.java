package com.ysbox.thunder;

/**
 * 跨进程传输用的极简剧集 DTO。
 * <p>
 * 故意不依赖宿主 app 的 {@code com.fongmi.android.tv.bean.Episode}：
 * 插件与主 app 是独立 APK，共用 bean 会造成版本耦合（主 app 改字段即崩）。
 * 这里只保留名字/大小/直链三要素，由宿主侧反序列化后自建 Episode。
 */
public class EpisodeJson {

    public String name;
    public String size;
    public String url;

    public EpisodeJson() {
    }

    public EpisodeJson(String name, String size, String url) {
        this.name = name;
        this.size = size;
        this.url = url;
    }
}
