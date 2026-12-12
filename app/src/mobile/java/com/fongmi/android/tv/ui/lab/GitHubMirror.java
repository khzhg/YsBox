package com.fongmi.android.tv.ui.lab;

import android.text.TextUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/** GitHub raw 加速镜像：测速选最快，并把 raw.githubusercontent.com 链接改写成镜像链接。 */
public final class GitHubMirror {

    /** 测速目标：该仓库里确定存在的小文件（README.md）。 */
    public static final String TEST_PATH = "README.md";

    /** 官方 raw 根。 */
    public static final String RAW_ROOT = "https://raw.githubusercontent.com/hjdhnx/dsplayer-plugin/main/";

    /**
     * 候选镜像。value 为前缀模板，{url} 会被替换成原始 raw 完整地址。
     * null/空表示直连（不改写）。
     */
    private static final LinkedHashMap<String, String> MIRRORS = new LinkedHashMap<>();
    static {
        MIRRORS.put("直连 (GitHub)", null);
        MIRRORS.put("ghproxy.net", "https://ghproxy.net/{url}");
        MIRRORS.put("gh-proxy.com", "https://gh-proxy.com/{url}");
        MIRRORS.put("ghfast.top", "https://ghfast.top/{url}");
        MIRRORS.put("ghproxy.cc", "https://ghproxy.cc/{url}");
        MIRRORS.put("github.moeyy.xyz", "https://github.moeyy.xyz/{url}");
        MIRRORS.put("gh.xxooo.cf", "https://gh.xxooo.cf/{url}");
    }

    public static Map<String, String> mirrors() {
        return MIRRORS;
    }

    /** 把原始 raw 完整地址按镜像模板改写成加速地址。参数可为预置名或自定义模板；直连/空返回原地址。 */
public static String apply(String mirrorNameOrTemplate, String rawUrl) {
        if (TextUtils.isEmpty(rawUrl)) return rawUrl;
        if (!isGithubUrl(rawUrl)) return rawUrl; // 非 GitHub 链接不动
        if (TextUtils.isEmpty(mirrorNameOrTemplate)) return rawUrl;
        // 预置名 -> 模板；否则视为自定义模板（含 {url}）
        String template = MIRRORS.containsKey(mirrorNameOrTemplate)
                ? MIRRORS.get(mirrorNameOrTemplate) : mirrorNameOrTemplate;
        if (template == null) return rawUrl; // 直连
        if (!template.contains("{url}")) return rawUrl; // 模板非法则不动
        return template.replace("{url}", rawUrl);
    }
    /** GitHub raw 与 release 下载链接都算 GitHub 链接（镜像两者都支持）。 */
    private static boolean isGithubUrl(String url) {
        return url.contains("raw.githubusercontent.com") || url.contains("github.com/");
    }

    /** 生成某镜像下测速目标的完整地址。 */
    public static String testUrl(String mirrorName) {
        return apply(mirrorName, RAW_ROOT + TEST_PATH);
    }
}
