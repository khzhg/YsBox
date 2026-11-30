package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

import java.util.List;

/**
 * 列表选项弹窗 —— 与设置页「封面弧度」完全同款：
 * 居中卡片 + Material 原生单选列表（radio 圆点、紧凑行、蓝色描边卡片）。
 * 用于倍速 / 音效 / 定时 / 歌词字号 / 校准 / 更多功能。
 * 播放队列 / 收藏仍走 MusicOptionsDialog（贴底 sheet）。
 */
public class MusicOptionsAlertDialog extends DialogFragment {

    public interface Consumer { void accept(int index); }

    private String title;
    private List<String> options;
    private int selected;
    private Consumer onPick;

    public static MusicOptionsAlertDialog create(String title, List<String> options, int selected, Consumer onPick) {
        MusicOptionsAlertDialog dialog = new MusicOptionsAlertDialog();
        dialog.title = title;
        dialog.options = options;
        dialog.selected = selected;
        dialog.onPick = onPick;
        return dialog;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        CharSequence[] items = options == null ? new CharSequence[0] : options.toArray(new CharSequence[0]);
        int checked = selected >= 0 && selected < items.length ? selected : -1;
        return DialogThemeHelper.builder(requireActivity())
                .setTitle(title)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    if (onPick != null) onPick.accept(which);
                    dialog.dismiss();
                })
                .create();
    }
}