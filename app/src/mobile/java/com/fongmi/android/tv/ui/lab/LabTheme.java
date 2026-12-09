package com.fongmi.android.tv.ui.lab;

import android.content.Context;
import android.graphics.Color;

/**
 * 实验室卡片配色：卡片背景跟随 zhxy 全局胶囊背景（ChipUi.card），
 * 因此卡片内的文字色也必须按该背景的实际明暗取色，避免浅底白字 / 深底黑字。
 */
public final class LabTheme {
    private LabTheme() {}

    /** 胶囊/卡片背景合成到白底后的亮度（背景可能是半透明色）。 */
    private static double bgLuminance(Context ctx) {
        int c = com.fongmi.android.tv.utils.ChipUi.bg(ctx);
        int a = Color.alpha(c);
        if (a < 255) {
            float t = a / 255f;
            int r = Math.round(Color.red(c) * t + 255 * (1 - t));
            int g = Math.round(Color.green(c) * t + 255 * (1 - t));
            int b = Math.round(Color.blue(c) * t + 255 * (1 - t));
            c = Color.rgb(r, g, b);
        }
        return 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
    }

    /** 卡片是否浅底。 */
    public static boolean cardLight(Context ctx) {
        return bgLuminance(ctx) > 150;
    }

    /** 卡片主文字色：浅底深色字，深底白字。 */
    public static int cardText(Context ctx) {
        return cardLight(ctx) ? 0xFF1A1C1E : 0xFFFFFFFF;
    }

    /** 卡片次要文字色：浅底深灰，深底半透明白。 */
    public static int cardTextDim(Context ctx) {
        return cardLight(ctx) ? 0xFF44474F : 0xB3FFFFFF;
    }
}