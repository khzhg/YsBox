package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;

import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogMusicSettingBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 音乐播放器设置项内的通用弹窗（继承 BaseAlertDialog）。
 * 直接沿用 BaseAlertDialog 的默认 builder —— 由全局「弹窗风格」统一控制，
 * 不写死深色主题；外观/边框/按钮都跟其他弹窗一致。
 * 支持：标题 + 文本消息 或 自定义 View + 按钮。
 */
public class MusicSettingDialog extends BaseAlertDialog {

    private DialogMusicSettingBinding binding;
    private String titleText;
    private String message;
    private android.view.View customView;
    private String positiveText;
    private String negativeText;
    private android.content.DialogInterface.OnClickListener onPositive;
    private android.content.DialogInterface.OnClickListener onNegative;

    public static MusicSettingDialog create(String title, String message, android.view.View customView) {
        MusicSettingDialog d = new MusicSettingDialog();
        d.titleText = title;
        d.message = message;
        d.customView = customView;
        return d;
    }
    public MusicSettingDialog positive(String text, android.content.DialogInterface.OnClickListener l) { this.positiveText = text; this.onPositive = l; return this; }
    public MusicSettingDialog negative(String text, android.content.DialogInterface.OnClickListener l) { this.negativeText = text; this.onNegative = l; return this; }

    @Override protected ViewBinding getBinding() {
        return binding = DialogMusicSettingBinding.inflate(LayoutInflater.from(requireContext()));
    }

    @Nullable
    @Override protected MaterialAlertDialogBuilder getBuilder() {
        MaterialAlertDialogBuilder b = builder().setTitle(titleText == null ? "" : titleText);
        if (customView != null) b.setView(customView);
        else b.setMessage(message == null ? "" : message);
        if (positiveText != null) b.setPositiveButton(positiveText, onPositive);
        if (negativeText != null) b.setNegativeButton(negativeText, onNegative);
        return b;
    }
}