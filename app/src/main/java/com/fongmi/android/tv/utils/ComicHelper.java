package com.fongmi.android.tv.utils;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;

/**
 * 漫画直达识别：插件文件名 / 分类名 / 标题命中漫画关键词即直接从分类页进漫画阅读器，
 * 不进入（也不停留）详情页。与小说/短剧/音乐分流同口径。
 */
public final class ComicHelper {

    private ComicHelper() {
    }

    /** 插件（PY/JS 文件）是否漫画：文件名命中关键词。 */
    public static boolean isPluginComic(String fileName) {
        return ComicDetectSetting.matches(fileName);
    }

    /** 通过站点 key 找到插件文件名再判定。 */
    public static boolean isPluginComicBySite(String siteKey) {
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
            return isPluginComic(name);
        } catch (Exception e) {
            return false;
        }
    }

    /** 分类名命中漫画关键词。 */
    public static boolean isComicCategoryName(String name) {
        return ComicDetectSetting.matches(name);
    }

    /** 标题命中漫画关键词。 */
    public static boolean isComicName(String name) {
        return ComicDetectSetting.matches(name);
    }

    /** 点击分流：插件文件名 / 分类名 / 标题任一命中即直接进漫画阅读。 */
    public static boolean shouldDirectPlay(String siteKey, String typeName, String itemName) {
        return isPluginComicBySite(siteKey) || isComicCategoryName(typeName) || isComicName(itemName);
    }
}