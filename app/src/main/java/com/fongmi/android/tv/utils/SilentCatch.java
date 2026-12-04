package com.fongmi.android.tv.utils;

/**
 * 静默异常出口。
 *
 * 背景：项目里原有约 280 处 catch (Xxx ignored) { } 空块，异常被完全吞掉，
 * 导致线上问题（搜不到内容、播放失败、解析为空）无法定位。
 *
 * 这里统一记录，但保持"不抛出、不中断流程"的原语义——只是把异常写进 logcat。
 *
 * 想彻底关掉（例如排查噪音时）把 ENABLED 改为 false 即可，全项目 280 处
 * 调用点同时静音，无需逐个文件改。
 */
public final class SilentCatch {

    /** 总开关；关掉后本类所有方法立即返回，零开销。 */
    public static boolean ENABLED = true;

    private static final String TAG = "ZhxyCatch";

    private SilentCatch() {
    }

    /** 记录一个被吞掉的异常（warning 级别，不中断流程）。 */
    public static void on(Throwable t) {
        if (!ENABLED || t == null) return;
        try {
            android.util.Log.w(TAG, describe(t), t);
        } catch (Throwable ignored) {
            // 日志本身失败绝不能再抛
        }
    }

    /** 带定位信息的记录：where 一般填当前方法名/业务动作，便于在海量日志里检索。 */
    public static void on(String where, Throwable t) {
        if (!ENABLED || t == null) return;
        try {
            android.util.Log.w(TAG, where + " -> " + describe(t), t);
        } catch (Throwable ignored) {
        }
    }

    /** 只需要一行摘要时用（不打印完整堆栈）。 */
    public static void brief(Throwable t) {
        if (!ENABLED || t == null) return;
        try {
            android.util.Log.w(TAG, describe(t));
        } catch (Throwable ignored) {
        }
    }

    private static String describe(Throwable t) {
        String msg = t.getMessage();
        String name = t.getClass().getSimpleName();
        if (msg == null || msg.isEmpty()) return name;
        if (msg.length() > 300) msg = msg.substring(0, 300) + "...";
        return name + ": " + msg;
    }
}
