package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.loader.BaseLoader;
import com.fongmi.android.tv.databinding.ActivityPersonalFeaturesBinding;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.GroupHeaderUtil;

/** 个性功能页：与增强功能页同构的独立列表页，条目来自设置页“个性功能”入口。 */
public class PersonalFeaturesActivity extends BaseActivity {

    private ActivityPersonalFeaturesBinding mBinding;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, PersonalFeaturesActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityPersonalFeaturesBinding.inflate(getLayoutInflater());
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        setSupportActionBar(mBinding.toolbar);
        mBinding.toolbar.setNavigationOnClickListener(view -> onBackInvoked());
        GroupHeaderUtil.apply(mBinding.getRoot());
        refresh();
    }

    @Override
    protected void initEvent() {
        mBinding.incognito.setOnClickListener(this::setIncognito);
        mBinding.drpy.setOnClickListener(this::setDrpy);
        mBinding.adblock.setOnClickListener(this::setAdblock);
        mBinding.aggregatedSearch.setOnClickListener(this::setAggregatedSearch);
        mBinding.miniApp.setOnClickListener(view -> toggleMiniApp());
        mBinding.debugFloat.setOnClickListener(this::setDebugFloat);
        mBinding.dramaDetailPage.setOnClickListener(this::setDramaDetailPage);
        mBinding.musicDetailPage.setOnClickListener(this::setMusicDetailPage);
        mBinding.musicDetect.setOnClickListener(view -> editMusicDetectKeywords());
        mBinding.dramaDetect.setOnClickListener(view -> editDramaDetectKeywords());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mBinding != null) refresh();
    }

    private void refresh() {
        mBinding.incognitoText.setText(Setting.getSwitch(Setting.isIncognito()));
        mBinding.drpyText.setText(Setting.getSwitch(Setting.isDrpyBuiltin()));
        mBinding.adblockText.setText(Setting.getSwitch(Setting.isAdblock()));
        mBinding.aggregatedSearchText.setText(Setting.getSwitch(Setting.isAggregatedSearch()));
        mBinding.miniAppText.setText(MiniAppActivity.isEnabled(this) ? R.string.state_on : R.string.state_off);
        mBinding.debugFloatText.setText(com.fongmi.android.tv.debug.DebugCenter.isEnabled() ? R.string.state_on : R.string.state_off);
        mBinding.dramaDetailPageText.setText(Setting.getSwitch(Setting.isDramaReturnDetail()));
        mBinding.musicDetailPageText.setText(Setting.getSwitch(Setting.isMusicReturnDetail()));
        mBinding.musicDetectText.setText(com.fongmi.android.tv.utils.MusicDetectSetting.getKeywords());
        mBinding.dramaDetectText.setText(com.fongmi.android.tv.utils.ShortDramaDetectSetting.getKeywords());
    }

    /** 编辑音乐识别关键词：逗号/空格分隔，标题或文件名命中即进音乐播放器。 */
    private void editMusicDetectKeywords() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setText(com.fongmi.android.tv.utils.MusicDetectSetting.getKeywords());
        input.setSelection(input.getText().length());
        input.setHint(com.fongmi.android.tv.utils.MusicDetectSetting.getDefaultKeywords());
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.setting_music_detect)
                .setMessage(R.string.setting_music_detect_hint)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    com.fongmi.android.tv.utils.MusicDetectSetting.putKeywords(input.getText().toString());
                    refresh();
                })
                .show();
    }

    /** 编辑短剧识别关键词：逗号/空格分隔，标题或文件名命中即进短剧播放器。 */
    private void editDramaDetectKeywords() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setText(com.fongmi.android.tv.utils.ShortDramaDetectSetting.getKeywords());
        input.setSelection(input.getText().length());
        input.setHint(com.fongmi.android.tv.utils.ShortDramaDetectSetting.getDefaultKeywords());
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.setting_drama_detect)
                .setMessage(R.string.setting_drama_detect_hint)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    com.fongmi.android.tv.utils.ShortDramaDetectSetting.putKeywords(input.getText().toString());
                    refresh();
                })
                .show();
    }

    private void setIncognito(View view) {
        Setting.putIncognito(!Setting.isIncognito());
        refresh();
    }

    private void setDrpy(View view) {
        Setting.putDrpyBuiltin(!Setting.isDrpyBuiltin());
        BaseLoader.get().clear();
        refresh();
    }

    private void setAdblock(View view) {
        Setting.putAdblock(!Setting.isAdblock());
        refresh();
    }

    private void setAggregatedSearch(View view) {
        Setting.putAggregatedSearch(!Setting.isAggregatedSearch());
        RefreshEvent.home();
        refresh();
    }

    /** 调试悬浮窗开关：开启后立即在当前页面挂载，关闭时卸载并清空缓存。 */
    private void setDebugFloat(View view) {
        boolean enabled = !com.fongmi.android.tv.debug.DebugCenter.isEnabled();
        com.fongmi.android.tv.debug.DebugCenter.setEnabled(enabled);
        if (enabled) {
            com.fongmi.android.tv.debug.DebugCenter.attach(this);
        } else {
            com.fongmi.android.tv.debug.DebugCenter.detach();
        }
        refresh();
    }

    private void toggleMiniApp() {
        boolean enabled = !MiniAppActivity.isEnabled(this);
MiniAppActivity.setEnabled(this, enabled);
        refresh();
    }
    private void setDramaDetailPage(View view) {
        Setting.putDramaReturnDetail(!Setting.isDramaReturnDetail());
        refresh();
    }
    private void setMusicDetailPage(View view) {
        Setting.putMusicReturnDetail(!Setting.isMusicReturnDetail());
        refresh();
    }
}
