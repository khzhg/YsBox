package com.fongmi.android.tv.utils;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;

/**
 * 短剧识别：名称命中关键词即短剧（关键词可在设置里改，默认 短剧/[短]/漫剧）。
 * 不再用时长/集数判断，只按关键词。
 */
public class ShortDramaHelper {

    /** 插件（PY/JS 文件）是否短剧：文件名命中短剧关键词。 */
    public static boolean isPluginShortDrama(String fileName) {
        return ShortDramaDetectSetting.matches(fileName);
    }

    /** 通过站点 key 找到其插件文件名，再判断。 */
    public static boolean isPluginShortDramaBySite(String siteKey) {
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
            return isPluginShortDrama(name);
        } catch (Exception e) {
            return false;
        }
    }

    /** 分类名匹配：命中短剧关键词，或竖屏/微剧/micro（不区分大小写）。 */
    public static boolean isShortDramaCategoryName(String name) {
        if (name == null || name.isEmpty()) return false;
        String n = name.toLowerCase();
        if (ShortDramaDetectSetting.matches(name)) return true;
        return n.contains("竖屏") || n.contains("micro");
    }

    /** 标题/片名是否命中短剧关键词（供详情页按标题识别）。 */
    public static boolean isShortDramaName(String name) {
        return ShortDramaDetectSetting.matches(name);
    }

    /** 点击分流：插件文件名或分类名命中短剧即直接进短剧播放。 */
    public static boolean shouldDirectPlay(String siteKey, String typeId, String typeName) {
        return isPluginShortDramaBySite(siteKey) || isShortDramaCategoryName(typeName);
    }


}
