package com.fongmi.android.tv.player.exo;

/**
 * 按网络类型/带宽自适应计算 ExoPlayer 的缓冲时长。
 *
 * <p>背景：原先 {@code buildLoadControl} 只用用户设定的 buffer 倍数（1~10）硬乘，
 * 弱网时用户设大倍数会导致「缓冲到几十秒才开画 / 拖动要等旧buffer释放」，
 * 强网时设小倍数又容易频繁重缓冲。这里在用户倍数的基准上，按实测带宽做收敛：
 *
 * <ul>
 *   <li>带宽充足（>= 8Mbps）：允许更长 buffer，抗抖动；</li>
 *   <li>带宽一般（2~8Mbps）：使用标准区间；</li>
 *   <li>带宽紧张（< 2Mbps）：压缩 maxBuffer，优先「尽快开画」而不是「贪婪预载」；</li>
 *   <li>带宽未知（0 或负）：回退到中性标准区间。</li>
 * </ul>
 *
 * <p>该方法保持纯函数，便于单元测试与后续 A/B 策略接入。
 */
final class AdaptiveBufferPolicy {

    /** 结果区间（毫秒）。 */
    record Durations(int minBufferMs, int maxBufferMs, int playbackMs, int rebufferMs) {
    }

    /** 带宽分档阈值（bps）。 */
    private static final long BANDWIDTH_HIGH = 8_000_000L;
    private static final long BANDWIDTH_LOW = 2_000_000L;

    private AdaptiveBufferPolicy() {
    }

    /**
     * @param bufferMultiplier 用户设定的缓冲倍数（1~10）
     * @param bandwidthBps     当前估算带宽（bps），未知传 0 或负数
     */
    static Durations resolve(int bufferMultiplier, long bandwidthBps) {
        // 用户倍数的基准区间（与旧逻辑保持一致，避免强网用户感知退化）
        int minMs = 3_000 * bufferMultiplier;
        int maxMs = (int) Math.min(Integer.MAX_VALUE, Math.max(minMs + 10_000L, 45_000L * bufferMultiplier));

        if (bandwidthBps <= 0) {
            // 未知带宽：中性标准区间，不激进也不保守
            return new Durations(minMs, maxMs, 250, 400);
        }

        if (bandwidthBps >= BANDWIDTH_HIGH) {
            // 强网：保留用户的完整倍数区间（更长缓冲抗抖动），起播仍快
            return new Durations(minMs, maxMs, 250, 400);
        }

        if (bandwidthBps < BANDWIDTH_LOW) {
            // 弱网：压缩上限，避免「缓冲到几十秒才开画」，让出带宽给播放与拖动
            int weakMax = Math.max(minMs + 5_000, 20_000);
            return new Durations(minMs, Math.min(maxMs, weakMax), 250, 500);
        }

        // 中等带宽：max 收敛到 30s 级别
        int midMax = Math.max(minMs + 8_000, 30_000);
        return new Durations(minMs, Math.min(maxMs, midMax), 250, 400);
    }
}
