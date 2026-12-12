package com.fongmi.android.tv.setting;

import com.github.catvod.utils.Prefers;

/**
 * MPV 专属设置存储层。
 * <p>
 * 当前仅用于 UI 展示与持久化，尚未接入 {@code MpvPlayerEngine.buildConfig()}。
 * 后续接入时，在这里新增 getter，并在 buildConfig() 中替换硬编码值即可。
 */
public final class MpvSetting {

    /* ---------- 渲染 ---------- */

    /** 0=mediacodec_embed(默认) 1=gpu 2=gpu-next */
    public static int getVo() {
        return Prefers.getInt("mpv_vo", 0);
    }

    public static void putVo(int vo) {
        Prefers.put("mpv_vo", vo);
    }

    /** 0=不启用 1=vulkan */
    public static int getGpuApi() {
        return Prefers.getInt("mpv_gpu_api", 0);
    }

    public static void putGpuApi(int api) {
        Prefers.put("mpv_gpu_api", api);
    }

    /** 0=关 1=开 */
    public static int getDeband() {
        return Prefers.getInt("mpv_deband", 0);
    }

    public static void putDeband(int deband) {
        Prefers.put("mpv_deband", deband);
    }

    /* ---------- 解码 ---------- */

    /** 0=mediacodec,mediacodec-copy(默认) 1=auto 2=auto-safe 3=no(纯软解) */
    public static int getHwdec() {
        return Prefers.getInt("mpv_hwdec", 0);
    }

    public static void putHwdec(int hwdec) {
        Prefers.put("mpv_hwdec", hwdec);
    }

    /** 0=开 1=关；mediacodec_embed 模式下必须开 */
    public static int getSoftwareFallback() {
        return Prefers.getInt("mpv_sw_fallback", 1);
    }

    public static void putSoftwareFallback(int value) {
        Prefers.put("mpv_sw_fallback", value);
    }

    /* ---------- 缓存 ---------- */

    /** 前进缓存秒数 15-120 */
    public static int getCacheSecs() {
        return Prefers.getInt("mpv_cache_secs", 20);
    }

    public static void putCacheSecs(int secs) {
        Prefers.put("mpv_cache_secs", secs);
    }

    /** 0=关 1=开 */
    public static int getCache() {
        return Prefers.getInt("mpv_cache", 1);
    }

    public static void putCache(int cache) {
        Prefers.put("mpv_cache", cache);
    }

    /* ---------- 字幕 ---------- */

    /** 0=默认 1=强制 2=否 */
    public static int getSubAssOverride() {
        return Prefers.getInt("mpv_sub_override", 0);
    }

    public static void putSubAssOverride(int value) {
        Prefers.put("mpv_sub_override", value);
    }

    /* ---------- 画质 ---------- */

    /** 0=auto 1=bt.2390 2=bt.2446a 3=spline 4=mobius */
    public static int getToneMapping() {
        return Prefers.getInt("mpv_tone_mapping", 0);
    }

    public static void putToneMapping(int value) {
        Prefers.put("mpv_tone_mapping", value);
    }

    /* ---------- 诊断 ---------- */

    /** 0=关闭(默认 warn) 1=info 2=v */
    public static int getLogLevel() {
        return Prefers.getInt("mpv_log_level", 0);
    }

    public static void putLogLevel(int level) {
        Prefers.put("mpv_log_level", level);
    }
    /** 当前视频输出模式的简短标签，用于设置页摘要展示。 */
    public static String getVoLabel() {
        return voValue();
    }

    /* ---------- 解析为 mpv 参数值（供 MpvPlayerEngine.buildConfig 使用） ---------- */

    /** 视频输出：mediacodec_embed / gpu / gpu-next */
    public static String voValue() {
        switch (getVo()) {
            case 1: return "gpu";
            case 2: return "gpu-next";
            default: return "mediacodec_embed";
        }
    }

    /** GPU API：空串（默认）/ vulkan */
    public static String gpuApiValue() {
        return getGpuApi() == 1 ? "vulkan" : "";
    }

    /** 硬解：mediacodec / auto / auto-safe / no */
    public static String hwdecValue() {
        switch (getHwdec()) {
            case 1: return "auto";
            case 2: return "auto-safe";
            case 3: return "no";
            default: return "mediacodec";
        }
    }

    /** 是否允许软解回退：yes / no */
    public static String softwareFallbackValue() {
        return getSoftwareFallback() == 0 ? "yes" : "no";
    }

    /** deband：yes / no */
    public static String debandValue() {
        return getDeband() == 1 ? "yes" : "no";
    }

    /** sub-ass-override：force / no / default */
    public static String subAssOverrideValue() {
        switch (getSubAssOverride()) {
            case 1: return "force";
            case 2: return "no";
            default: return "default";
        }
    }

    /** tone-mapping：auto / bt.2390 / bt.2446a / spline / mobius */
    public static String toneMappingValue() {
        switch (getToneMapping()) {
            case 1: return "bt.2390";
            case 2: return "bt.2446a";
            case 3: return "spline";
            case 4: return "mobius";
            default: return "auto";
        }
    }

    /** 日志级别字符串 */
    public static String logLevelValue() {
        switch (getLogLevel()) {
            case 1: return "all=info,ffmpeg=warn";
            case 2: return "all=v,ffmpeg=warn";
            default: return "all=warn,ffmpeg=error";
        }
    }


    /** 恢复默认 */
    public static void reset() {
        putVo(0);
        putGpuApi(0);
        putDeband(0);
        putHwdec(0);
        putSoftwareFallback(1);
        putCacheSecs(20);
        putCache(1);
        putSubAssOverride(0);
        putToneMapping(0);
        putLogLevel(0);
    }
}
