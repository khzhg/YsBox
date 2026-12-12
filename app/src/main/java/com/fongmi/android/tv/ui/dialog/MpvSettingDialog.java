package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogMpvSettingBinding;
import com.fongmi.android.tv.setting.MpvSetting;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;

/** MPV 专属设置对话框（仅引擎为 MPV 时提供入口）。 */
public final class MpvSettingDialog {

    public static MpvSettingDialog create() {
        return new MpvSettingDialog();
    }

    public void show(AppCompatActivity activity) {
        FragmentManager manager = activity.getSupportFragmentManager();
        for (Fragment fragment : manager.getFragments()) {
            if (fragment instanceof BaseBottomSheetDialog || fragment instanceof BaseSideSheetDialog) return;
        }
        if (Util.isFullscreenLand(activity) || Util.isLeanback()) new SideSheet().show(manager, null);
        else new BottomSheet().show(manager, null);
    }

    public static final class BottomSheet extends BaseBottomSheetDialog {

        private DialogMpvSettingBinding binding;

        @Override
        protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
            return binding = DialogMpvSettingBinding.inflate(inflater, container, false);
        }

        @Override
        protected int getMaxHeight() {
            return ResUtil.getScreenHeight() * 2 / 3;
        }

        @Override
        protected void initView() {
            bind(binding);
        }
    }

    public static final class SideSheet extends BaseSideSheetDialog {

        private DialogMpvSettingBinding binding;

        @Override
        protected int getWidth() {
            return Math.min(ResUtil.dp2px(420), ResUtil.getScreenWidth() / 2);
        }

        @Override
        protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
            return binding = DialogMpvSettingBinding.inflate(inflater, container, false);
        }

        @Override
        protected void initView() {
            bind(binding);
        }
    }

    /* ---------------- 公用逻辑 ---------------- */

    public static void bind(DialogMpvSettingBinding b) {
        if (b == null) return;
        // 行胶囊跟随「胶囊背景」档位（与设置页/预载页同款），不再用布局里写死的 shape_item
        try {
            ChipThemeHelper.applyRows(b.getRoot(), 16f);
        } catch (Throwable ignored) {
            com.fongmi.android.tv.utils.SilentCatch.on(ignored);
        }
        refresh(b);

        b.vo.setOnClickListener(v -> pick(v, R.string.mpv_vo, R.array.mpv_vo_options,
                MpvSetting.getVo(), MpvSetting::putVo, b));
        b.gpuApi.setOnClickListener(v -> pick(v, R.string.mpv_gpu_api, R.array.mpv_gpu_api_options,
                MpvSetting.getGpuApi(), MpvSetting::putGpuApi, b));
        b.deband.setOnClickListener(v -> pick(v, R.string.mpv_deband, R.array.mpv_deband_options,
                MpvSetting.getDeband(), MpvSetting::putDeband, b));
        b.hwdec.setOnClickListener(v -> pick(v, R.string.mpv_hwdec, R.array.mpv_hwdec_options,
                MpvSetting.getHwdec(), MpvSetting::putHwdec, b));
        b.subOverride.setOnClickListener(v -> pick(v, R.string.mpv_sub_override, R.array.mpv_sub_override_options,
                MpvSetting.getSubAssOverride(), MpvSetting::putSubAssOverride, b));
        b.toneMapping.setOnClickListener(v -> pick(v, R.string.mpv_tone_mapping, R.array.mpv_tone_mapping_options,
                MpvSetting.getToneMapping(), MpvSetting::putToneMapping, b));
        b.logLevel.setOnClickListener(v -> pick(v, R.string.mpv_log_level, R.array.mpv_log_level_options,
                MpvSetting.getLogLevel(), MpvSetting::putLogLevel, b));

        b.reset.setOnClickListener(v -> {
            MpvSetting.reset();
            refresh(b);
        });
    }

    private static void pick(android.view.View v, int title, int arrayRes, int current,
                            java.util.function.IntConsumer setter, DialogMpvSettingBinding b) {
        String[] labels = ResUtil.getStringArray(arrayRes);
        DialogThemeHelper.builder(v.getContext())
                .setTitle(title)
                .setSingleChoiceItems(labels, current, (d, which) -> {
                    setter.accept(which);
                    refresh(b);
                    d.dismiss();
                }).show();
    }

    private static void refresh(DialogMpvSettingBinding b) {
        if (b == null) return;

        String[] vo = ResUtil.getStringArray(R.array.mpv_vo_options);
        String[] gpuApi = ResUtil.getStringArray(R.array.mpv_gpu_api_options);
        String[] deband = ResUtil.getStringArray(R.array.mpv_deband_options);
        String[] hwdec = ResUtil.getStringArray(R.array.mpv_hwdec_options);
        String[] subOverride = ResUtil.getStringArray(R.array.mpv_sub_override_options);
        String[] tone = ResUtil.getStringArray(R.array.mpv_tone_mapping_options);
        String[] logLevel = ResUtil.getStringArray(R.array.mpv_log_level_options);

        b.voText.setText(vo[clamp(MpvSetting.getVo(), vo.length)]);
        b.gpuApiText.setText(gpuApi[clamp(MpvSetting.getGpuApi(), gpuApi.length)]);
        b.debandText.setText(deband[clamp(MpvSetting.getDeband(), deband.length)]);
        b.hwdecText.setText(hwdec[clamp(MpvSetting.getHwdec(), hwdec.length)]);
        b.subOverrideText.setText(subOverride[clamp(MpvSetting.getSubAssOverride(), subOverride.length)]);
        b.toneMappingText.setText(tone[clamp(MpvSetting.getToneMapping(), tone.length)]);
        b.logLevelText.setText(logLevel[clamp(MpvSetting.getLogLevel(), logLevel.length)]);
    }

    private static int clamp(int value, int length) {
        return (value < 0 || value >= length) ? 0 : value;
    }
}
