package com.fongmi.android.tv.utils;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 站点类型归类：把已配置的源按「小说/漫画/短剧/音乐」分类。
 * 判定口径与各直达 Helper 完全一致（复用 isPluginXxxBySite）。
 * 影视类作为默认分类单列。
 */
public final class SiteKindHelper {

    public static final String NOVEL = "novel";
    public static final String COMIC = "comic";
    public static final String DRAMA = "drama";
    public static final String MUSIC = "music";

    private SiteKindHelper() {
    }

    /** 类型展示顺序 */
    public static String[] kinds() {
        return new String[]{NOVEL, COMIC, DRAMA, MUSIC};
    }

    public static String label(String kind) {
        if (NOVEL.equals(kind)) return "小说";
        if (COMIC.equals(kind)) return "漫画";
        if (DRAMA.equals(kind)) return "短剧";
        if (MUSIC.equals(kind)) return "音乐";
        return "";
    }

    /** 按类型分组：只返回小说/漫画/短剧/音乐四类，影视不在此列 */
    public static Map<String, List<Site>> groupByKind() {
        Map<String, List<Site>> groups = new LinkedHashMap<>();
        for (String k : kinds()) groups.put(k, new ArrayList<>());
        try {
            for (Site site : VodConfig.get().getSites()) {
                if (site == null) continue;
                String key = site.getKey();
                String kind = kindOf(key);
                if (kind != null && groups.containsKey(kind)) groups.get(kind).add(site);
            }
        } catch (Throwable e) {
            SilentCatch.on(e);
        }
        return groups;
    }

    /** 判断某站点属于哪个类型（返回 kinds() 之一），不属于四类则返回 null。自定义分类优先。 */
    public static String kindOf(String siteKey) {
        String override = SiteKindOverride.get(siteKey);
        if (override != null) return override;
        if (NovelHelper.isPluginNovelBySite(siteKey)) return NOVEL;
        if (ComicHelper.isPluginComicBySite(siteKey)) return COMIC;
        if (MusicHelper.isPluginMusicBySite(siteKey)) return MUSIC;
        if (ShortDramaHelper.isPluginShortDramaBySite(siteKey)) return DRAMA;
        return null;
    }

    /** 该类型下是否有源 */
    public static boolean hasKind(String kind) {
        List<Site> sites = groupByKind().get(kind);
        return sites != null && !sites.isEmpty();
    }
}
