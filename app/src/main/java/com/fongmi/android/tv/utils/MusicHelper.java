package com.fongmi.android.tv.utils;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;

/**
 * 音乐入口识别：插件文件名 / 分类名 / 标题命中音乐关键词即进音乐播放器。
 * 与短剧分流同口径（ShortDramaHelper），判定发生在点击瞬间（TypeFragment.onItemClick），
 * 不在播放结果层拦截，避免粘性 LiveData 重放导致吞播放结果、音乐卡断。
 */
public final class MusicHelper {

    private MusicHelper() {
    }

    /** 插件（PY/JS 文件）是否音乐：文件名命中音乐关键词。 */
    public static boolean isPluginMusic(String fileName) {
        return MusicDetectSetting.matches(fileName);
    }

    /** 通过站点 key 找到插件文件名再判定。 */
    public static boolean isPluginMusicBySite(String siteKey) {
        try {
            if (siteKey == null || siteKey.isEmpty()) return false;
            Site site = VodConfig.get().getSite(siteKey);
            if (site == null) return false;
            String api = site.getApi();
            if (api == null || api.isEmpty()) return false;
            String name = api.substring(api.lastIndexOf('/') + 1);
            int q = name.indexOf('?');
            if (q > 0) name = name.substring(0, q);
            if (name.isEmpty()) return false;
            return isPluginMusic(name);
        } catch (Exception e) {
            return false;
        }
    }

    /** 分类名命中音乐关键词。 */
    public static boolean isMusicCategoryName(String name) {
        return MusicDetectSetting.matches(name);
    }

    /** 标题命中音乐关键词。 */
    public static boolean isMusicName(String name) {
        return MusicDetectSetting.matches(name);
    }

    /** 点击分流：插件文件名 / 分类名 / 标题任一命中即直接进音乐播放器。 */
    public static boolean shouldDirectPlay(String siteKey, String typeName, String itemName) {
        return isPluginMusicBySite(siteKey) || isMusicCategoryName(typeName) || isMusicName(itemName);
    }
}
