package com.fongmi.android.tv.ui.dialog;

import android.content.DialogInterface;
import android.text.TextUtils;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogDetectKeywordsBinding;
import com.fongmi.android.tv.utils.MusicDetectSetting;
import com.fongmi.android.tv.utils.ShortDramaDetectSetting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 识别关键词 / 后缀编辑弹窗（BaseAlertDialog 居中卡片，跟随全局弹窗风格）。
 * 三种模式：音乐关键词、短剧关键词、音乐后缀名。带「重置」恢复默认。
 */
public class DetectKeywordsDialog extends BaseAlertDialog {

    public static final int MODE_MUSIC_KEYWORDS = 0;
    public static final int MODE_DRAMA_KEYWORDS = 1;
    public static final int MODE_MUSIC_EXTENSIONS = 2;

    public interface Listener { void onChanged(); }

    private DialogDetectKeywordsBinding binding;
    private int mode;
    private Listener listener;

    public static DetectKeywordsDialog create(int mode, Listener listener) {
        DetectKeywordsDialog d = new DetectKeywordsDialog();
        d.mode = mode;
        d.listener = listener;
        return d;
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), "detect_keywords");
    }

    @Override protected ViewBinding getBinding() {
        return binding = DialogDetectKeywordsBinding.inflate(
                android.view.LayoutInflater.from(DialogThemeHelper.wrapOverlay(requireContext())));
    }

    @NonNull
    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        MaterialAlertDialogBuilder b = builder()
                .setView(getBinding().getRoot())
                .setNegativeButton(R.string.dialog_negative, null)
                .setNeutralButton(R.string.detect_reset, (d, w) -> onReset())
                .setPositiveButton(R.string.dialog_positive, this::onPositive);
        switch (mode) {
            case MODE_DRAMA_KEYWORDS:
                b.setTitle(R.string.setting_drama_detect);
                break;
            case MODE_MUSIC_EXTENSIONS:
                b.setTitle(R.string.setting_music_ext);
                break;
            case MODE_MUSIC_KEYWORDS:
            default:
                b.setTitle(R.string.setting_music_detect);
                break;
        }
        return b;
    }

    @Override protected void initView() {
        String text;
        switch (mode) {
            case MODE_DRAMA_KEYWORDS:
                binding.message.setText(R.string.setting_drama_detect_hint);
                text = ShortDramaDetectSetting.getKeywords();
                break;
            case MODE_MUSIC_EXTENSIONS:
                binding.message.setText(R.string.setting_music_ext_hint);
                text = MusicDetectSetting.getExtensions();
                break;
            case MODE_MUSIC_KEYWORDS:
            default:
                binding.message.setText(R.string.setting_music_detect_hint);
                text = MusicDetectSetting.getKeywords();
                break;
        }
        binding.message.setTextColor(DialogThemeHelper.secondaryText(requireContext()));
        binding.text.setText(text);
        binding.text.setSelection(TextUtils.isEmpty(text) ? 0 : text.length());
    }

    @Override protected void initEvent() {
        binding.text.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                onPositive(null, 0);
                return true;
            }
            return false;
        });
    }

    private void onPositive(DialogInterface dialog, int which) {
        String text = binding.text.getText() == null ? "" : binding.text.getText().toString().trim();
        switch (mode) {
            case MODE_DRAMA_KEYWORDS:
                ShortDramaDetectSetting.putKeywords(text);
                break;
            case MODE_MUSIC_EXTENSIONS:
                MusicDetectSetting.putExtensions(text);
                break;
            case MODE_MUSIC_KEYWORDS:
            default:
                MusicDetectSetting.putKeywords(text);
                break;
        }
        if (listener != null) listener.onChanged();
        dismiss();
    }

    private void onReset() {
        switch (mode) {
            case MODE_DRAMA_KEYWORDS:
                ShortDramaDetectSetting.reset();
                break;
            case MODE_MUSIC_EXTENSIONS:
            case MODE_MUSIC_KEYWORDS:
            default:
                MusicDetectSetting.reset();
                break;
        }
        if (listener != null) listener.onChanged();
    }
}