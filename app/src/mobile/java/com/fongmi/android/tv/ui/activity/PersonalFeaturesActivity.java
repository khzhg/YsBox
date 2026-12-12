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
        GroupHeaderUtil.applyKeepAll(mBinding.getRoot());
        refresh();
    }

    @Override
    protected void initEvent() {
        mBinding.incognito.setOnClickListener(this::setIncognito);
        mBinding.drpy.setOnClickListener(this::setDrpy);
        mBinding.adblock.setOnClickListener(this::setAdblock);
        mBinding.aggregatedSearch.setOnClickListener(this::setAggregatedSearch);
        mBinding.groupRule.setOnClickListener(view -> {
            com.fongmi.android.tv.ui.dialog.GroupRuleDialog.show(this);
            refresh();
        });
        mBinding.miniAppEnter.setOnClickListener(view -> {
            if (!MiniAppActivity.isEnabled(this)) {
                com.fongmi.android.tv.utils.Notify.show("请先开启海阔小程序");
                return;
            }
            com.fongmi.android.tv.ui.activity.HkPageActivity.start(this);
        });
        mBinding.miniAppText.setOnClickListener(view -> toggleMiniApp());
        mBinding.debugFloat.setOnClickListener(this::setDebugFloat);
        mBinding.dramaDetailPage.setOnClickListener(this::setDramaDetailPage);
        mBinding.musicDetailPage.setOnClickListener(this::setMusicDetailPage);
        mBinding.novelDetailPage.setOnClickListener(this::setNovelDetailPage);
        mBinding.comicDetailPage.setOnClickListener(this::setComicDetailPage);
        mBinding.handoffLog.setOnClickListener(this::setHandoffLog);
        mBinding.viewLog.setOnClickListener(view -> viewRunLog());
        mBinding.musicDetect.setOnClickListener(view -> editMusicDetectKeywords());
        mBinding.musicExt.setOnClickListener(view -> editMusicExtensions());
        mBinding.dramaDetect.setOnClickListener(view -> editDramaDetectKeywords());
        mBinding.novelDetect.setOnClickListener(view -> editNovelDetectKeywords());
        mBinding.comicDetect.setOnClickListener(view -> editComicDetectKeywords());
        mBinding.coverMarkers.setOnClickListener(view -> editCoverMarkers());
        mBinding.customKind.setOnClickListener(view -> editCustomKind());
        mBinding.navAlwaysShow.setOnClickListener(view -> setNavAlwaysShow());
        mBinding.navItems.setOnClickListener(view -> editNavItems());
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
        mBinding.groupRuleText.setText(com.fongmi.android.tv.setting.GroupRuleConfig.enabledCount() + "/" + com.fongmi.android.tv.setting.GroupRuleConfig.totalCount() + " 条规则");
        mBinding.miniAppText.setText(MiniAppActivity.isEnabled(this) ? R.string.state_on : R.string.state_off);
        mBinding.debugFloatText.setText(com.fongmi.android.tv.debug.DebugCenter.isEnabled() ? R.string.state_on : R.string.state_off);
        mBinding.dramaDetailPageText.setText(Setting.getSwitch(Setting.isDramaReturnDetail()));
        mBinding.musicDetailPageText.setText(Setting.getSwitch(Setting.isMusicReturnDetail()));
        mBinding.novelDetailPageText.setText(Setting.getSwitch(Setting.isNovelReturnDetail()));
        mBinding.comicDetailPageText.setText(Setting.getSwitch(Setting.isComicReturnDetail()));
        mBinding.handoffLogText.setText(Setting.getSwitch(Setting.isHandoffLog()));
        mBinding.musicDetectText.setText(com.fongmi.android.tv.utils.MusicDetectSetting.getKeywords());
        mBinding.musicExtText.setText(com.fongmi.android.tv.utils.MusicDetectSetting.getExtensions());
        mBinding.dramaDetectText.setText(com.fongmi.android.tv.utils.ShortDramaDetectSetting.getKeywords());
        mBinding.novelDetectText.setText(com.fongmi.android.tv.utils.NovelDetectSetting.getKeywords());
        mBinding.comicDetectText.setText(com.fongmi.android.tv.utils.ComicDetectSetting.getKeywords());
        mBinding.coverMarkersText.setText(com.fongmi.android.tv.utils.CoverMarkersSetting.getMarkers());
        int cnt = com.fongmi.android.tv.utils.SiteKindOverride.count();
        mBinding.customKindText.setText(cnt > 0 ? (cnt + " 个已分类") : "配置");
        mBinding.navAlwaysShowText.setText(Setting.getSwitch(Setting.isNavAlwaysShow()));
        mBinding.navItemsText.setText(Setting.getNavVisibleItems().size() + " 个");
    }
    /** 编辑音乐识别关键词：BaseAlertDialog 弹窗，带重置。 */
    private void editMusicDetectKeywords() {
        com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.create(
                com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.MODE_MUSIC_KEYWORDS,
                this::refresh).show(this);
    }

    /** 编辑音乐后缀名：BaseAlertDialog 弹窗，带重置。 */
    private void editMusicExtensions() {
        com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.create(
                com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.MODE_MUSIC_EXTENSIONS,
                this::refresh).show(this);
    }

    /** 编辑短剧识别关键词：BaseAlertDialog 弹窗，带重置。 */
    private void editDramaDetectKeywords() {
        com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.create(
                com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.MODE_DRAMA_KEYWORDS,
                this::refresh).show(this);
    }

    /** 编辑小说直达关键词：BaseAlertDialog 弹窗，带重置。 */
    private void editNovelDetectKeywords() {
        com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.create(
                com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.MODE_NOVEL_KEYWORDS,
                this::refresh).show(this);
    }
    /** 编辑小说封面标识：BaseAlertDialog 弹窗，带重置。 */
    private void editCoverMarkers() {
        com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.create(
                com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.MODE_COVER_MARKERS,
                this::refresh).show(this);
    }

    /** 编辑漫画直达关键词：BaseAlertDialog 弹窗，带重置。 */
    private void editComicDetectKeywords() {
        com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.create(
                com.fongmi.android.tv.ui.dialog.DetectKeywordsDialog.MODE_COMIC_KEYWORDS,
                this::refresh).show(this);
    }

    /** 自定义源分类：网格多选源（可全选/反选），确定后统一设置类型。 */
    private void editCustomKind() {
        final java.util.List<com.fongmi.android.tv.bean.Site> sites =
                com.fongmi.android.tv.api.config.VodConfig.get().getSites();
        if (sites == null || sites.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("暂无源");
            return;
        }
        final java.util.List<com.fongmi.android.tv.bean.Site> pickable = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.List<Boolean> checked = new java.util.ArrayList<>();
        for (com.fongmi.android.tv.bean.Site s : sites) {
            if (s == null || android.text.TextUtils.isEmpty(s.getKey())) continue;
            pickable.add(s);
            String cur = com.fongmi.android.tv.utils.SiteKindOverride.get(s.getKey());
            String tag = cur == null ? "" : (" [" + com.fongmi.android.tv.utils.SiteKindHelper.label(cur) + "]");
            names.add(s.getName() + tag);
            checked.add(cur != null);
        }
        com.fongmi.android.tv.ui.dialog.MultiPickGridDialog.create()
                .setTitle("选择要分类的源（可多选）")
                .setItems(names, checked)
                .setOnConfirm(selected -> {
                    if (selected == null || selected.isEmpty()) {
                        com.fongmi.android.tv.utils.Notify.show("未选择源");
                        return;
                    }
                    final java.util.List<com.fongmi.android.tv.bean.Site> chosen = new java.util.ArrayList<>();
                    for (int idx : selected) if (idx >= 0 && idx < pickable.size()) chosen.add(pickable.get(idx));
                    pickKindFor(chosen);
                })
                .setOnReset(this::refresh)
                .show(getSupportFragmentManager(), null);
    }

    /** 为选中的一批源统一选择类型 */
    private void pickKindFor(final java.util.List<com.fongmi.android.tv.bean.Site> chosen) {
        final String[] kinds = {"default",
                com.fongmi.android.tv.utils.SiteKindHelper.NOVEL,
                com.fongmi.android.tv.utils.SiteKindHelper.COMIC,
                com.fongmi.android.tv.utils.SiteKindHelper.MUSIC,
                com.fongmi.android.tv.utils.SiteKindHelper.DRAMA};
        String[] names = {"默认（取消自定义）", "小说", "漫画", "音乐", "短剧"};
        java.util.List<com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item> items = new java.util.ArrayList<>();
        for (int i = 0; i < kinds.length; i++) {
            items.add(new com.fongmi.android.tv.ui.dialog.SimpleChipDialog.Item(names[i], false));
        }
        com.fongmi.android.tv.ui.dialog.SimpleChipDialog.create()
                .setTitle("将选中的 " + chosen.size() + " 个源归为")
                .setItems(items)
                .setOnPick(i -> {
                    if (i < 0 || i >= kinds.length) return;
                    for (com.fongmi.android.tv.bean.Site s : chosen) {
                        com.fongmi.android.tv.utils.SiteKindOverride.set(s.getKey(), kinds[i]);
                    }
                    com.fongmi.android.tv.utils.Notify.show("已将 " + chosen.size() + " 个源设为：" + names[i]);
                    refresh();
                })
                .show(getSupportFragmentManager(), null);
    }

    /** 底栏常显开关：开启后底部导航栏常驻不隐藏；关闭则上滑消失、下滑显示。 */
    private void setNavAlwaysShow() {
        Setting.putNavAlwaysShow(!Setting.isNavAlwaysShow());
        refresh();
    }

    /** 底部图标显示：选择哪些图标显示在底部导航栏（至少保留一个）。 */
    private void editNavItems() {
        final String[] keys = {"miniapp", "music", "drama", "novel", "comic", "vod", "live", "setting"};
        final String[] names = {"小程序", "音乐", "短剧", "小说", "漫画", "影视", "直播", "设置"};
        java.util.List<String> current = Setting.getNavVisibleItems();
        java.util.List<String> items = new java.util.ArrayList<>();
        java.util.List<Boolean> checked = new java.util.ArrayList<>();
        for (int i = 0; i < keys.length; i++) {
            items.add(names[i]);
            checked.add(current.contains(keys[i]));
        }
        com.fongmi.android.tv.ui.dialog.MultiPickGridDialog.create()
                .setTitle("选择底部显示的图标")
                .setItems(items, checked)
                .setOnConfirm(selected -> {
                    if (selected == null || selected.isEmpty()) {
                        com.fongmi.android.tv.utils.Notify.show("至少保留一个图标");
                        return;
                    }
                    java.util.List<String> next = new java.util.ArrayList<>();
                    for (int idx : selected) if (idx >= 0 && idx < keys.length) next.add(keys[idx]);
                    Setting.putNavVisibleItems(next);
                    com.fongmi.android.tv.event.RefreshEvent.home();
                    refresh();
                })
                .setOnReset(() -> {
                    java.util.List<String> defaults = new java.util.ArrayList<>();
                    defaults.add("vod");
                    defaults.add("live");
                    defaults.add("miniapp");
                    defaults.add("setting");
                    Setting.putNavVisibleItems(defaults);
                    com.fongmi.android.tv.event.RefreshEvent.home();
                    refresh();
                })
                .show(getSupportFragmentManager(), null);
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
    private void setNovelDetailPage(View view) {
        Setting.putNovelReturnDetail(!Setting.isNovelReturnDetail());
        refresh();
    }
    /** 漫画详情页开关：漫画阅读器返回时是否回到详情页。 */
    private void setComicDetailPage(View view) {
        Setting.putComicReturnDetail(!Setting.isComicReturnDetail());
        refresh();
    }
    /** 交接日志开关：关闭后不再写 handoff.log。 */
    private void setHandoffLog(View view) {
        Setting.putHandoffLog(!Setting.isHandoffLog());
        refresh();
    }
    /** 查看运行日志：FileProvider 分享 runtime.log 给文本查看器。 */
    private void viewRunLog() {
        try {
            java.io.File f = com.fongmi.android.tv.utils.HandoffLog.getLogFile();
            if (!f.exists()) {
                com.fongmi.android.tv.utils.Notify.show("日志还未生成，请先开启日志开关并使用一段时间");
                return;
            }
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            intent.setDataAndType(androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".provider", f), "text/plain");
            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(android.content.Intent.createChooser(intent, "查看运行日志"));
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.Notify.show("无法打开日志: " + e.getMessage());
        }
    }
}
