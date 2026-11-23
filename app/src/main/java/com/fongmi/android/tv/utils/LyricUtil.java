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
     * 一行可能有多个时间戳（副歌/重复段），拆分成多条。
     */
    public static List<Line> parse(String raw) {
        List<Line> lines = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) return lines;
        // 兼容 [mm:ss.xx] 与 [mm:ss]
        String text = raw.replace("\r", "\n");
        for (String block : text.split("\n")) {
            if (block == null) continue;
            Matcher m = TIME.matcher(block);
            List<Long> times = new ArrayList<>();
            StringBuilder body = new StringBuilder();
            int last = 0;
            while (m.find()) {
                long t = toMs(m.group(1), m.group(2), m.group(3));
                if (t >= 0) {
                    times.add(t);
                    body.append(block, last, m.start());
                    last = m.end();
                }
            }
            body.append(block, last, block.length());
            String lyric = WORD_MARK.matcher(body.toString()).replaceAll("").trim();
            if (times.isEmpty()) {
                // no timestamp = metadata line, skip it
            } else {
                for (long t : times) lines.add(new Line(t, lyric));
            }
        }

        lines.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
        return lines;
    }


    /** 找到当前时间应高亮的行索引；无匹配返回 -1。 */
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
