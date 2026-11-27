package com.fongmi.android.tv.utils;

import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** LRC 歌词解析与时间定位。 */
public final class LyricUtil {

    /** 形如 [mm:ss.xx] 的时间戳 */
    private static final Pattern TIME = Pattern.compile("\\[(\\d{1,2}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");

    /** 逐字增强 LRC 的 <start,duration> 字级标记，展示时需剔除 */
    private static final Pattern WORD_MARK = Pattern.compile("<\\d+,-?\\d+>");

    private LyricUtil() {
    }

    public static final class Line {
        public final long timeMs;
        public final String text;

        public Line(long timeMs, String text) {
            this.timeMs = timeMs;
            this.text = text;
        }
    }

    /**
     * 解析 LRC 文本，按时间升序排列。
     * 统一走详情页同款解析器（LyricsParser.parseTimed）：
     * 支持 3 位分钟、逐字时间戳、时间规整/去重与 credits 过滤，
     * 避免音乐页旧的 LyricUtil 解析与详情页不一致导致歌词"不准"。
     */
    public static List<Line> parse(String raw) {
        List<Line> lines = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) return lines;
        try {
            // 详情页 LyricsResult.getLines() 用的就是 parseTimed，这里保持完全一致。
            java.util.List<com.fongmi.android.tv.player.lyrics.LyricsLine> parsed =
                    com.fongmi.android.tv.player.lyrics.LyricsParser.parseTimed(raw);
            for (com.fongmi.android.tv.player.lyrics.LyricsLine ln : parsed) {
                lines.add(new Line(ln.getTimeMs(), ln.getText()));
            }
        } catch (Throwable t) {
            // 兜底：解析器异常时退回原简单解析，保证不崩。
            String text = raw.replace("\r", "\n");
            for (String block : text.split("\n")) {
                if (block == null) continue;
                Matcher m = TIME.matcher(block);
                while (m.find()) {
                    long tt = toMs(m.group(1), m.group(2), m.group(3));
                    if (tt >= 0) lines.add(new Line(tt, block));
                }
            }
            lines.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
        }
        return lines;
    }
    /** 找到当前时间应高亮的行索引；统一用详情页 LyricsParser.findLine 的时间定位。 */
    public static int findIndex(List<Line> lines, long timeMs) {
        if (lines == null || lines.isEmpty()) return -1;
        int idx = -1;
        for (int i = 0; i < lines.size(); i++) {
            long t = lines.get(i).timeMs;
            if (t >= 0 && t <= timeMs) idx = i;
            else if (t > timeMs) break;
        }
        return idx;
    }

    private static long toMs(String mm, String ss, String frac) {
        try {
            long m = Long.parseLong(mm);
            long s = Long.parseLong(ss);
            if (m < 0 || s < 0 || s >= 60) return -1;
            long ms = (m * 60 + s) * 1000L;
            if (frac != null) {
                // 补零到 3 位：5→500（0.5s）、55→550（0.55s）、555→555（0.555s）
                String pad = frac;
                while (pad.length() < 3) pad += "0";
                ms += Long.parseLong(pad);
            }
            return ms;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
