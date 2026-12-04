package com.fongmi.android.tv.utils;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;

/**
 * 小说直达识别：插件文件名 / 分类名 / 标题命中小说关键词即直接从分类页进小说阅读器，
 * 不进入（也不停留）详情页。与短剧/音乐分流同口径。
 */
public final class NovelHelper {
    private NovelHelper() {
    }

    /** 插件（PY/JS 文件）是否小说：文件名命中关键词。 */
    public static boolean isPluginNovel(String fileName) {
        return NovelDetectSetting.matches(fileName);
    }

    /** 通过站点 key 找到插件文件名再判定。 */
    public static boolean isPluginNovelBySite(String siteKey) {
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
            return isPluginNovel(name);
        } catch (Exception e) {
            return false;
        }
    }

    /** 分类名命中小说关键词。 */
    public static boolean isNovelCategoryName(String name) {
        return NovelDetectSetting.matches(name);
    }

    /** 标题命中小说关键词。 */
    public static boolean isNovelName(String name) {
        return NovelDetectSetting.matches(name);
    }

    /** 点击分流：插件文件名 / 分类名 / 标题任一命中即直接进小说阅读。 */
    public static boolean shouldDirectPlay(String siteKey, String typeName, String itemName) {
        return isPluginNovelBySite(siteKey) || isNovelCategoryName(typeName) || isNovelName(itemName);
    }
}