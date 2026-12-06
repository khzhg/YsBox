package com.fongmi.android.tv.ui.dialog;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.databinding.ActivityVideoBinding;
import com.fongmi.android.tv.databinding.DialogControlBinding;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.PreloadSetting;
import com.fongmi.android.tv.setting.SpeedSetting;
import com.fongmi.android.tv.ui.adapter.ParseAdapter;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.SliderUtil;
import com.fongmi.android.tv.utils.Timer;
import com.google.android.material.slider.Slider;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class ControlDialog extends BaseBottomSheetDialog implements ParseAdapter.OnClickListener {

    private final String[] scale;
    private DialogControlBinding binding;
    /** 多线程滑块上限（0=关闭）。 */
    private static final int MAX_MULTI_THREAD = 100;
    private ActivityVideoBinding parent;
    private List<TextView> scales;
    private PlayerManager player;
    private boolean parse;

    public ControlDialog() {
        this.scale = ResUtil.getStringArray(R.array.select_scale);
    }

    public static ControlDialog create() {
        return new ControlDialog();
    }

    public ControlDialog parent(ActivityVideoBinding parent) {
        this.parent = parent;
        return this;
    }

    public ControlDialog parse(boolean parse) {
        this.parse = parse;
        return this;
    }

    public ControlDialog player(PlayerManager player) {
        this.player = player;
        return this;
    }

    public ControlDialog show(FragmentActivity activity) {
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof ControlDialog) return this;
        show(activity.getSupportFragmentManager(), null);
        return this;
    }

    /** 高度按屏高一半，不写死 dp；内容超出时由布局内的 NestedScrollView 滚动 */
    @Override
    protected int getMaxHeight() {
        return ResUtil.getScreenHeight() / 2;
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        binding = DialogControlBinding.inflate(inflater, container, false);
        scales = Arrays.asList(binding.scale0, binding.scale1, binding.scale2, binding.scale3, binding.scale4);
        return binding;
    }

    @Override
    protected void initView() {
        binding.decode.setText(parent.control.action.decode.getText());
        setupMultiThread();
        binding.ending.setText(parent.control.action.ending.getText());
        binding.opening.setText(parent.control.action.opening.getText());
        binding.repeat.setActivated(parent.control.action.repeat.isSelected());
        binding.timer.setActivated(Timer.get().isRunning());
        SpeedSetting.setup(binding.speed);
        setMediaOptionVisible();
        setTrackVisible();
        setScaleText();
        setPlayer();
        setParse();
        setOsdText();
        applyChipStyles();
    }

    /**
     * 统一控制面板里所有选项胶囊的外观，与详情页「线路」胶囊保持一致。
     * <p>这些控件在 XML 里用的是 {@code @drawable/shape_accent}，其未选中描边是
     * {@code #26FFFFFF}（15% 白），白色弹窗面板上几乎看不见，观感上就是「没有边框」。
     * 改走 {@link ChipThemeHelper#applyDialog} 后带上 1dp 描边，深浅面板都成立。</p>
     * <p>圆角沿用 8dp（与原 shape_accent 一致），不改变既有尺寸节奏。</p>
     */
    private void applyChipStyles() {
        float radius = 8f;
        // 覆盖 dialog_control.xml 中所有 background=@drawable/shape_accent 的控件。
        // 必须与 XML 一一对应：漏掉任何一个，那个胶囊就会保留旧的 shape_accent 描边色，
        // 与相邻胶囊不一致（曾经漏掉 danmaku / osdReset，展开后能明显看出「弹幕」边框异色）。
        BaseBottomSheetDialog.applyChips(scales, radius);
        BaseBottomSheetDialog.applyChips(Arrays.asList(
                // 播放
                binding.player, binding.decode, binding.opening, binding.ending,
                binding.edition, binding.chapter,
                // 轨道
                binding.text, binding.audio, binding.video,
                // 其它
                binding.danmaku, binding.repeat, binding.timer,
                // 屏显
                binding.osdTitle, binding.osdResolution, binding.osdTime, binding.osdProgress,
                binding.osdTraffic, binding.osdMini, binding.osdDiagnostics, binding.osdReset
        ), radius);
        applySliderTint();
    }

    /**
     * 让倍速滑块与胶囊边框取同一个强调色。
     * <p>问题：BottomSheet 用的是 {@code ThemeOverlay.FongMi.Sheet.Dark}，该 overlay 里
     * {@code colorPrimary / colorControlActivated / colorAccent} 被写死为 Material3 默认紫
     * {@code #6750A4}，不会跟随用户选择的弹窗风格。而胶囊边框走的是
     * {@link ChipThemeHelper#applyDialog}，读的是 Activity 主题的 {@code dialogAccent}
     * （例如暗色模式 {@code #4A9EFF}）。两者不同源，于是出现「滑块紫、边框蓝」。</p>
     * <p>这里显式把 Slider 的轨道/滑块/光晕设成 {@code DialogThemeHelper.accent()}，
     * 与边框强制同源，且随风格切换自动生效。</p>
     */
    private void applySliderTint() {
        try {
            int accent = DialogThemeHelper.accent(requireContext());
            ColorStateList tint = ColorStateList.valueOf(accent);
            binding.speed.setTrackActiveTintList(tint);
            binding.speed.setThumbTintList(tint);
            binding.speed.setHaloTintList(tint);
            // 未激活轨道给个低透明度同色，避免默认灰与主题色打架
            binding.speed.setTrackInactiveTintList(ColorStateList.valueOf(
                    (accent & 0x00FFFFFF) | 0x40000000));
            // 多线程滑块与倍速滑块同源着色
            binding.multiThread.setTrackActiveTintList(tint);
            binding.multiThread.setThumbTintList(tint);
            binding.multiThread.setHaloTintList(tint);
            binding.multiThread.setTrackInactiveTintList(ColorStateList.valueOf(
                    (accent & 0x00FFFFFF) | 0x40000000));
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    @Override
    protected void initEvent() {
        binding.timer.setOnClickListener(this::onTimer);
        binding.osdTitle.setOnClickListener(v -> toggleOsd(binding.osdTitle, PlayerSetting::isOsdTitle, PlayerSetting::putOsdTitle));
        binding.osdResolution.setOnClickListener(v -> toggleOsd(binding.osdResolution, PlayerSetting::isOsdResolution, PlayerSetting::putOsdResolution));
        binding.osdTime.setOnClickListener(v -> toggleOsd(binding.osdTime, PlayerSetting::isOsdTime, PlayerSetting::putOsdTime));
        binding.osdProgress.setOnClickListener(v -> toggleOsd(binding.osdProgress, PlayerSetting::isOsdProgress, PlayerSetting::putOsdProgress));
        binding.osdTraffic.setOnClickListener(v -> toggleOsd(binding.osdTraffic, PlayerSetting::isOsdTraffic, PlayerSetting::putOsdTraffic));
        binding.osdMini.setOnClickListener(v -> toggleOsd(binding.osdMini, PlayerSetting::isOsdMini, PlayerSetting::putOsdMini));
        binding.osdDiagnostics.setOnClickListener(v -> toggleOsd(binding.osdDiagnostics, PlayerSetting::isOsdDiagnostics, PlayerSetting::putOsdDiagnostics));
        binding.osdReset.setOnClickListener(v -> {
            PlayerSetting.resetOsd();
            updateOsdState();
        });
        binding.speed.addOnChangeListener(this::setSpeed);
        for (TextView view : scales) view.setOnClickListener(this::setScale);
        binding.text.setOnClickListener(v -> dismiss(parent.control.action.text));
        binding.audio.setOnClickListener(v -> dismiss(parent.control.action.audio));
        binding.video.setOnClickListener(v -> dismiss(parent.control.action.video));
        binding.player.setOnClickListener(v -> dismiss(parent.control.action.player));
        binding.danmaku.setOnClickListener(v -> dismiss(parent.control.action.danmaku));
        binding.edition.setOnClickListener(v -> dismiss(parent.control.action.edition));
        binding.chapter.setOnClickListener(v -> dismiss(parent.control.action.chapter));
        binding.repeat.setOnClickListener(v -> active(binding.repeat, parent.control.action.repeat));
        binding.decode.setOnClickListener(v -> click(binding.decode, parent.control.action.decode));
        binding.multiThread.addOnChangeListener(this::onMultiThreadChanged);
        binding.ending.setOnClickListener(v -> click(binding.ending, parent.control.action.ending));
        binding.opening.setOnClickListener(v -> click(binding.opening, parent.control.action.opening));
        binding.player.setOnLongClickListener(v -> longClick(binding.player, parent.control.action.player));
        binding.ending.setOnLongClickListener(v -> longClick(binding.ending, parent.control.action.ending));
        binding.opening.setOnLongClickListener(v -> longClick(binding.opening, parent.control.action.opening));
    }

    /** 多线程滑块：0=关闭，1~100=并发线程数。 */
    private void setupMultiThread() {
        int threads = PlayerSetting.isMultiThread() ? PreloadSetting.getThreads() : 0;
        binding.multiThread.setValueFrom(0);
        binding.multiThread.setValueTo(MAX_MULTI_THREAD);
        binding.multiThread.setStepSize(1);
        binding.multiThread.setLabelFormatter(v -> String.valueOf((int) v));
        binding.multiThread.setValue(Math.clamp(threads, 0, MAX_MULTI_THREAD));
        updateMultiThreadLabel(threads);
    }

    private void onMultiThreadChanged(@NonNull Slider slider, float value, boolean fromUser) {
        int threads = (int) value;
        updateMultiThreadLabel(threads);
        if (!fromUser) return;
        PlayerSetting.putMultiThread(threads > 0);
        // 真正的多线程预加载由 PreloadSetting.isEnabled() 控制，0 必须同步关闭它。
        PreloadSetting.putEnabled(threads > 0);
        if (threads > 0) PreloadSetting.putThreads(threads);
    }

    private void updateMultiThreadLabel(int threads) {
        binding.multiThreadLabel.setText(threads <= 0
                ? "多线程 0（关）"
                : "多线程 " + threads + " 路");
    }

    private void onTimer(View view) {
        TimerDialog.create().show(getActivity());
        dismiss();
    }

    private void setOsdText() {
        String[] labels = ResUtil.getStringArray(R.array.select_player_osd);
        TextView[] chips = {binding.osdTitle, binding.osdResolution, binding.osdTime, binding.osdProgress, binding.osdTraffic, binding.osdMini, binding.osdDiagnostics};
        for (int i = 0; i < chips.length; i++) chips[i].setText(labels[i]);
        updateOsdState();
    }

    private void updateOsdState() {
        setOsdChecked(binding.osdTitle, PlayerSetting.isOsdTitle());
        setOsdChecked(binding.osdResolution, PlayerSetting.isOsdResolution());
        setOsdChecked(binding.osdTime, PlayerSetting.isOsdTime());
        setOsdChecked(binding.osdProgress, PlayerSetting.isOsdProgress());
        setOsdChecked(binding.osdTraffic, PlayerSetting.isOsdTraffic());
        setOsdChecked(binding.osdMini, PlayerSetting.isOsdMini());
        setOsdChecked(binding.osdDiagnostics, PlayerSetting.isOsdDiagnostics());
    }

    private void setOsdChecked(TextView view, boolean checked) {
        view.setActivated(checked);
        // 选中态由 activated + applyDialog 的 state list 表达，未选中项不再降透明度
        view.setAlpha(1f);
    }

    private void toggleOsd(TextView view, BooleanSupplier getter, Consumer<Boolean> setter) {
        boolean checked = !getter.getAsBoolean();
        setter.accept(checked);
        setOsdChecked(view, checked);
    }

    private void setSpeed(@NonNull Slider slider, float value, boolean fromUser) {
        if (fromUser) SpeedSetting.putPlayback(player.setSpeed(value));
    }

    private void setScaleText() {
        for (int i = 0; i < scales.size(); i++) {
            scales.get(i).setText(scale[i]);
            scales.get(i).setActivated(scales.get(i).getText().equals(parent.control.action.scale.getText()));
        }
    }

    private void setParse() {
        setParseVisible(parse);
        binding.parse.setHasFixedSize(true);
        binding.parse.setItemAnimator(null);
        binding.parse.addItemDecoration(new SpaceItemDecoration(8));
        binding.parse.setAdapter(new ParseAdapter(this, true));
    }

    private void setScale(View view) {
        for (TextView textView : scales) textView.setActivated(false);
        ((Listener) requireActivity()).onScale(Integer.parseInt(view.getTag().toString()));
        view.setActivated(true);
    }

    private void active(View view, TextView target) {
        target.performClick();
        view.setActivated(target.isActivated());
    }

    private void click(TextView view, TextView target) {
        target.performClick();
        view.setText(target.getText());
    }

    private boolean longClick(TextView view, TextView target) {
        target.performLongClick();
        view.setText(target.getText());
        return true;
    }

    private void dismiss(View view) {
        App.post(view::performClick, 200);
        dismiss();
    }

    public void setPlayer() {
        SliderUtil.setValue(binding.speed, player.getSpeed());
        binding.player.setText(parent.control.action.player.getText());
        binding.decode.setVisibility(parent.control.action.decode.getVisibility());
        binding.danmaku.setVisibility(parent.control.action.danmaku.getVisibility());
    }

    public void setParseVisible(boolean visible) {
        binding.parse.setVisibility(visible ? View.VISIBLE : View.GONE);
        binding.parseText.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public void setTrackVisible() {
        binding.text.setVisibility(parent.control.action.text.getVisibility());
        binding.audio.setVisibility(parent.control.action.audio.getVisibility());
        binding.video.setVisibility(parent.control.action.video.getVisibility());
        binding.track.setVisibility(binding.text.getVisibility() == View.GONE && binding.audio.getVisibility() == View.GONE && binding.video.getVisibility() == View.GONE ? View.GONE : View.VISIBLE);
    }

    public void setMediaOptionVisible() {
        binding.edition.setVisibility(parent.control.action.edition.getVisibility());
        binding.chapter.setVisibility(parent.control.action.chapter.getVisibility());
    }

    @Override
    public void onItemClick(Parse item) {
        ((Listener) requireActivity()).onParse(item);
        binding.parse.getAdapter().notifyItemRangeChanged(0, binding.parse.getAdapter().getItemCount());
    }

    public interface Listener {

        void onScale(int tag);

        void onParse(Parse item);
    }
}
