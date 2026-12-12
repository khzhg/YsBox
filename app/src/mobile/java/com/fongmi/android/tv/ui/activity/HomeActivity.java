package com.fongmi.android.tv.ui.activity;

import android.app.PendingIntent;
import android.app.SearchManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;
import androidx.core.splashscreen.SplashScreen;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.Updater;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.api.config.WallConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.databinding.ActivityHomeBinding;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.event.ConfigEvent;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.event.ServerEvent;
import com.fongmi.android.tv.event.StateEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.player.extractor.Source;
import com.fongmi.android.tv.receiver.ShortcutReceiver;
import com.fongmi.android.tv.server.Server;
import com.fongmi.android.tv.service.PlaybackService;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.custom.FragmentStateManager;
import com.fongmi.android.tv.ui.fragment.SettingAppearanceFragment;
import com.fongmi.android.tv.ui.fragment.SettingDanmakuFragment;
import com.fongmi.android.tv.ui.fragment.SettingDecodeFragment;
import com.fongmi.android.tv.ui.fragment.SettingFragment;
import com.fongmi.android.tv.ui.fragment.SettingPersonalFragment;
import com.fongmi.android.tv.ui.fragment.SettingPlayerFragment;
import com.fongmi.android.tv.ui.fragment.SettingPreloadFragment;
import com.fongmi.android.tv.ui.fragment.SettingSubtitleFragment;
import com.fongmi.android.tv.ui.fragment.VodFragment;
import com.fongmi.android.tv.utils.FileChooser;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.fongmi.android.tv.utils.UrlUtil;
import com.fongmi.android.tv.utils.Util;
import com.github.catvod.net.OkHttp;
import com.google.android.material.navigation.NavigationBarView;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

public class HomeActivity extends BaseActivity implements NavigationBarView.OnItemSelectedListener {

    private boolean navHidden;
    private float navTouchY;

    /** 底栏动态生成的类型 tab（小说/漫画/短剧/音乐），仅当对应源存在时显示 */
    private final java.util.List<View> mKindTabs = new java.util.ArrayList<>();
    private String mActiveKind = null;

    private FragmentStateManager mManager;
    private ActivityHomeBinding mBinding;
    private int orientation;
    /** 已处理过的剪贴板文本（落盘），跨 Activity 重建/进程重启仍生效。 */
    private static final String PREF_CLIP_HANDLED = "hk_clip_handled";
    private String lastClipboardRule;

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityHomeBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从播放器/推荐页返回：清除类型 tab 的选中态，恢复默认（点播/影视）
        if (mActiveKind != null) {
            mActiveKind = null;
            if (mBinding != null) syncNavOverlay();
        }
        // 从播放器/全屏页返回时方向可能被设为 USER_LANDSCAPE/FULL_USER；
        // 手机界面首页恢复竖屏（TV 模式由 manifest 锁横屏，不处理）。
        if (!com.fongmi.android.tv.ui.UiMode.isLeanback())
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
        // 底栏常显开关变化后立即生效：开启时强制显示
        if (mBinding != null && com.fongmi.android.tv.setting.Setting.isNavAlwaysShow()) showNav();
        // 个性功能页改完「底部图标显示」后返回：重新生成类型 tab 并刷新可见性/宽度
        if (mBinding != null) { buildKindTabs(); syncNavOverlay(); }
        checkClipboardRule();
    }

    /** 回到首页时识别剪贴板里的小程序口令/规则，直接询问导入，不用先进小程序。 */
    private void checkClipboardRule() {
        try {
            if (!MiniAppActivity.isEnabled(this)) return;
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return;
            android.content.ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            CharSequence raw = clip.getItemAt(0).coerceToText(this);
            String text = raw == null ? "" : raw.toString().trim();
            if (text.isEmpty() || text.length() > 600000 || text.equals(lastClipboardRule)) return;
            // 落盘去重：导入过（或已取消过）的同一段文本，回到首页/进出小程序不再反复弹
            String handled = com.github.catvod.utils.Prefers.getString(PREF_CLIP_HANDLED, "");
            if (text.equals(handled)) {
                lastClipboardRule = text;
                return;
            }
            lastClipboardRule = text;
            boolean ruleLike = com.fongmi.android.tv.api.hk.HkRuleManager.isShareCommandText(text)
                    || com.fongmi.android.tv.api.hk.HkRuleManager.isCloudCode(text)
                    || com.fongmi.android.tv.api.hk.HkRuleManager.isJsRuleText(text)
                    || text.contains("\"find_rule\"")
                    || text.contains("海阔视界")
                    || text.contains("小程序￥")
                    || (text.contains("home_rule") && text.contains("{"))
                    || text.matches(".*云[1-9]oooole/\\S+.*");
            if (!ruleLike) return;
            new com.fongmi.android.tv.ui.hk.HkDialogs(this)
                    .setTitle("检测到小程序")
                    .setMessage("剪贴板里有小程序规则，要现在导入吗？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("导入", (d, w) -> {
                        com.github.catvod.utils.Prefers.put(PREF_CLIP_HANDLED, text);
                        // 交小程序页走完整导入链（解析 → 选分组 → 落盘）
                        com.fongmi.android.tv.ui.activity.HkPageActivity.startImport(this, text);
                    })
                    .show();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        checkAction(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        orientation = getResources().getConfiguration().orientation;
        mBinding.navigation.setOnItemSelectedListener(this);
        applyCapsuleTheme();
        // H: 首页首帧优化——站点分组遍历(groupByKind)挪到首帧绘制后再跑，站点多时首帧不再卡顿
        App.post(this::buildKindTabs, 60);
        PermissionUtil.requestNotify(this);
        initFragment(savedInstanceState);
        Updater.create().start(this);
        initConfig();
    }

    @Override
    protected void initEvent() {
        mBinding.navigation.findViewById(R.id.live).setOnLongClickListener(this::addShortcut);
        // 自绘底栏点击：转发到底层 navigation 的选中逻辑
        mBinding.navItemVod.setOnClickListener(v -> {
            mActiveKind = null;
            mBinding.navigation.setSelectedItemId(R.id.vod);
        });
        mBinding.navItemLive.setOnClickListener(v -> mBinding.navigation.setSelectedItemId(R.id.live));
        mBinding.navItemSetting.setOnClickListener(v -> mBinding.navigation.setSelectedItemId(R.id.setting));
        mBinding.navItemMiniApp.setOnClickListener(v -> {
            if (!MiniAppActivity.isEnabled(this)) {
                com.fongmi.android.tv.utils.Notify.show("海阔小程序已关闭");
                return;
            }
            com.fongmi.android.tv.ui.activity.HkPageActivity.start(this);
        });
    }

    /**
     * 根据当前站点配置，动态生成"小说/漫画/短剧/音乐"类型 tab 放到底部悬浮栏。
     * 仅当该类有站点时才生成；点击后进入该类型的推荐页（feed）。
     */
    private void buildKindTabs() {
        try {
            for (View v : mKindTabs) mBinding.navOverlay.removeView(v);
            mKindTabs.clear();
            java.util.Map<String, java.util.List<com.fongmi.android.tv.bean.Site>> groups =
                    com.fongmi.android.tv.utils.SiteKindHelper.groupByKind();
            android.view.LayoutInflater inflater = getLayoutInflater();
            int index = 1;
            for (String kind : com.fongmi.android.tv.utils.SiteKindHelper.kinds()) {
                java.util.List<com.fongmi.android.tv.bean.Site> sites = groups.get(kind);
                if (sites == null || sites.isEmpty()) continue;
                final String k = kind;
                LinearLayout item = (LinearLayout) inflater.inflate(R.layout.nav_kind_item, mBinding.navOverlay, false);
                ImageView icon = item.findViewById(R.id.navKindIcon);
                TextView label = item.findViewById(R.id.navKindLabel);
                label.setText(com.fongmi.android.tv.utils.SiteKindHelper.label(kind));
                icon.setImageResource(iconForKind(kind));
                item.setTag(kind);
                item.setOnClickListener(v -> openKind(k));
                mBinding.navOverlay.addView(item, index++);
                // 类型 tab（音乐/短剧/小说/漫画）同样受「底部图标显示」控制
                String cfgKey = kind;
                item.setVisibility(com.fongmi.android.tv.setting.Setting.isNavItemVisible(cfgKey) ? View.VISIBLE : View.GONE);
                com.fongmi.android.tv.utils.HandoffLog.log("navKind item kind=%s visible=%s", kind, item.getVisibility() == View.VISIBLE);
                mKindTabs.add(item);
            }
            syncNavOverlay();
        } catch (Throwable ignored) {
            com.fongmi.android.tv.utils.SilentCatch.on(ignored);
        }
    }

    private int iconForKind(String kind) {
        if (com.fongmi.android.tv.utils.SiteKindHelper.NOVEL.equals(kind)) return R.drawable.ic_nav_novel;
        if (com.fongmi.android.tv.utils.SiteKindHelper.COMIC.equals(kind)) return R.drawable.ic_nav_comic;
        if (com.fongmi.android.tv.utils.SiteKindHelper.DRAMA.equals(kind)) return R.drawable.ic_nav_live;
        if (com.fongmi.android.tv.utils.SiteKindHelper.MUSIC.equals(kind)) return R.drawable.ic_music_note;
        return R.drawable.ic_nav_vod;
    }

    /** 点击类型 tab：全部进沉浸式 feed（上下滑切作品；短剧点击进播放器，小说/漫画/音乐点击进详情页） */
    private void openKind(String kind) {
        java.util.List<com.fongmi.android.tv.bean.Site> sites =
                com.fongmi.android.tv.utils.SiteKindHelper.groupByKind().get(kind);
        if (sites == null || sites.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("暂无" + com.fongmi.android.tv.utils.SiteKindHelper.label(kind) + "源");
            return;
        }
        mActiveKind = kind;
        syncNavOverlay();
        // 即时反馈：点击后先提示正在加载，避免无响应感
        com.fongmi.android.tv.utils.Notify.show("正在加载" + com.fongmi.android.tv.utils.SiteKindHelper.label(kind) + "…");
        // 并发请求所有同类站点：谁先取到数据（随机分类）谁胜出，第一个失败自动用后面的，整体提速
        final java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean(false);
        final java.util.concurrent.atomic.AtomicInteger finished = new java.util.concurrent.atomic.AtomicInteger(0);
        final int total = sites.size();
        for (final com.fongmi.android.tv.bean.Site site : sites) {
            com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
                try {
                    KindFeed feed = loadKindFeed(kind, site);
                    if (feed != null && !feed.vods.isEmpty() && done.compareAndSet(false, true)) {
                        com.fongmi.android.tv.utils.HandoffLog.log("openKind WIN kind=%s site=%s kept=%d cat=%s",
                                kind, site.getName(), feed.vods.size(), feed.className);
                        App.post(() -> enterFeed(kind, site, feed));
                        return;
                    }
                } catch (Throwable e) {
                    com.fongmi.android.tv.utils.HandoffLog.warn("openKind FAIL site=%s err=%s: %s", site.getName(), e.getClass().getSimpleName(), e.getMessage());
                }
                if (finished.incrementAndGet() == total && !done.get()) {
                    App.post(() -> com.fongmi.android.tv.utils.Notify.show("该类型源均暂无内容"));
                }
            });
        }
    }

    /** 并发加载某个站：随机取一个分类（跳过 home/all、空 id）；该分类空的自动重抽，全空返回 null 交给外层换站 */
    private KindFeed loadKindFeed(String kind, com.fongmi.android.tv.bean.Site site) throws Exception {
        boolean drama = com.fongmi.android.tv.utils.SiteKindHelper.DRAMA.equals(kind);
        com.fongmi.android.tv.bean.Result result = com.fongmi.android.tv.api.SiteApi.homeContent(site);
        // 收集真实分类（跳过 home/all 和无 id）
        java.util.List<com.fongmi.android.tv.bean.Class> classes = new java.util.ArrayList<>();
        if (result != null && result.getTypes() != null) {
            for (com.fongmi.android.tv.bean.Class type : result.getTypes()) {
                if (type == null || android.text.TextUtils.isEmpty(type.getTypeId())) continue;
                String tid = type.getTypeId();
                if ("home".equals(tid) || "all".equals(tid)) continue;
                classes.add(type);
            }
        }
        if (classes.isEmpty()) return null;
        // 并发请求分类（最多前 4 个一起发），谁先取到非空内容谁赢：
        // 避免串行时第一个分类慢/空导致整体白白等待（点底部短剧慢的主因）
        java.util.Collections.shuffle(classes, new java.util.Random());
        final int probeCount = Math.min(classes.size(), 4);
        final java.util.concurrent.atomic.AtomicBoolean catDone = new java.util.concurrent.atomic.AtomicBoolean(false);
        final java.util.concurrent.atomic.AtomicInteger catFinished = new java.util.concurrent.atomic.AtomicInteger(0);
        final KindFeed[] winner = new KindFeed[1];
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(probeCount);
        for (int i = 0; i < probeCount; i++) {
            final com.fongmi.android.tv.bean.Class type = classes.get(i);
            com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
                try {
                    java.util.HashMap<String, String> extend = new java.util.HashMap<>();
                    if (type.getFilters() != null) {
                        for (com.fongmi.android.tv.bean.Filter f : type.getFilters()) {
                            if (f == null || f.getInit() == null) continue;
                            extend.put(f.getKey(), f.setSelected(f.getInit()));
                        }
                    }
                    // 8 秒硬超时：个别卡住的分类不拖后腿
                    java.util.concurrent.FutureTask<com.fongmi.android.tv.bean.Result> task =
                            new java.util.concurrent.FutureTask<>(() -> com.fongmi.android.tv.api.SiteApi.categoryContent(site.getKey(), type.getTypeId(), "1", true, extend));
                    com.fongmi.android.tv.utils.Task.largeExecutor().execute(task);
                    com.fongmi.android.tv.bean.Result cat = task.get(20, java.util.concurrent.TimeUnit.SECONDS);
                    java.util.List<com.fongmi.android.tv.bean.Vod> catList = filterVods(cat == null ? null : cat.getList(), drama);
                    com.fongmi.android.tv.utils.HandoffLog.log("openKind category kind=%s site=%s type=%s tid=%s size=%d",
                            kind, site.getName(), type.getTypeName(), type.getTypeId(), catList.size());
                    if (!catList.isEmpty() && catDone.compareAndSet(false, true)) {
                        winner[0] = new KindFeed(catList, classes, type.getTypeName());
                    }
                } catch (Throwable e) {
                    com.fongmi.android.tv.utils.HandoffLog.warn("openKind category fail type=%s err=%s: %s", type.getTypeName(), e.getClass().getSimpleName(), e.getMessage());
                } finally {
                    catFinished.incrementAndGet();
                    latch.countDown();
                }
            });
        }
        // 谁先拿到非空就立即返回，不再干等满 10 秒；最坏情况放到 22 秒兜底。
        try {
            for (int i = 0; i < 22; i++) {
                if (winner[0] != null) break;
                latch.await(1, java.util.concurrent.TimeUnit.SECONDS);
                if (winner[0] != null) break;
            }
        } catch (Throwable ignored) {}
        return winner[0];
    }

    /** 单个站点一次分类加载结果：作品列表 + 该站全部分类（供 Feed 内换分类）+ 当前分类名 */
    static class KindFeed {
        final java.util.List<com.fongmi.android.tv.bean.Vod> vods;
        final java.util.List<com.fongmi.android.tv.bean.Class> classes;
        final String className;
        KindFeed(java.util.List<com.fongmi.android.tv.bean.Vod> vods, java.util.List<com.fongmi.android.tv.bean.Class> classes, String className) {
            this.vods = vods;
            this.classes = classes;
            this.className = className;
        }
    }

    /** 过滤空项；短剧需 id（要播放），小说/漫画/音乐保留 folder（分类/歌手） */
    private java.util.List<com.fongmi.android.tv.bean.Vod> filterVods(java.util.List<com.fongmi.android.tv.bean.Vod> src, boolean drama) {
        java.util.List<com.fongmi.android.tv.bean.Vod> out = new java.util.ArrayList<>();
        if (src == null) return out;
        for (com.fongmi.android.tv.bean.Vod item : src) {
            if (item == null) continue;
            if (drama && android.text.TextUtils.isEmpty(item.getId())) continue;
            if (android.text.TextUtils.isEmpty(item.getName()) && android.text.TextUtils.isEmpty(item.getPic())) continue;
            out.add(item);
        }
        return out;
    }

    /** 按类型进入：短剧进播放式 feed；小说/漫画/音乐进沉浸式封面 feed（上下滑切作品，点击进详情页） */
    private void enterFeed(String kind, com.fongmi.android.tv.bean.Site site, KindFeed feed) {
        String key = site.getKey();
        if (com.fongmi.android.tv.utils.SiteKindHelper.DRAMA.equals(kind))
            VideoActivity.startShortDramaFeed(this, key, feed.vods, feed.className, feed.classes);
        else
            FeedActivity.start(this, kind, key, site.getName(), feed.className, feed.classes, feed.vods);
    }

    /** 把自绘底栏的图标/文字色、显示隐藏、选中态与当前主题和导航状态同步 */
    private void syncNavOverlay() {
        // 以实际显示的页面为准（而非 getSelectedItemId），避免选中态与实际页面错位
        boolean vod = mManager != null && mManager.isVisible(0);
        boolean setting = mManager != null && mManager.isVisible(1);
        android.content.res.ColorStateList iconTint = com.fongmi.android.tv.ui.dialog.ChipThemeHelper.navIconTint(this);
        android.content.res.ColorStateList txtTint = com.fongmi.android.tv.ui.dialog.ChipThemeHelper.navTextColor(this);
        // 选中色从色状态里取（极光玻璃档会返回品红，其余档返回弹窗强调色）
        int iconActive = iconTint.getColorForState(new int[]{android.R.attr.state_checked}, 0xFFFFFFFF);
        int txtActive = txtTint.getColorForState(new int[]{android.R.attr.state_checked}, 0xFFFFFFFF);
        int iconNormal = iconTint.getColorForState(new int[0], 0xFFFFFFFF);
        int txtNormal = txtTint.getColorForState(new int[0], 0xFFFFFFFF);
        mBinding.navIconVod.setImageTintList(android.content.res.ColorStateList.valueOf(vod ? iconActive : iconNormal));
        mBinding.navLabelVod.setTextColor(vod ? txtActive : txtNormal);
        mBinding.navIconSetting.setImageTintList(android.content.res.ColorStateList.valueOf(setting ? iconActive : iconNormal));
        mBinding.navLabelSetting.setTextColor(setting ? txtActive : txtNormal);
        boolean live = false; // 直播是独立 Activity，底栏不常驻选中
        mBinding.navIconLive.setImageTintList(android.content.res.ColorStateList.valueOf(live ? iconActive : iconNormal));
        mBinding.navLabelLive.setTextColor(live ? txtActive : txtNormal);
        mBinding.navItemVod.setVisibility(com.fongmi.android.tv.setting.Setting.isNavItemVisible("vod") ? View.VISIBLE : View.GONE);
        mBinding.navItemLive.setVisibility(com.fongmi.android.tv.setting.Setting.isNavItemVisible("live") && LiveConfig.hasUrl() ? View.VISIBLE : View.GONE);
        mBinding.navItemMiniApp.setVisibility(com.fongmi.android.tv.setting.Setting.isNavItemVisible("miniapp") && MiniAppActivity.isEnabled(this) ? View.VISIBLE : View.GONE);
        mBinding.navItemSetting.setVisibility(com.fongmi.android.tv.setting.Setting.isNavItemVisible("setting") ? View.VISIBLE : View.GONE);
        mBinding.navIconMiniApp.setImageTintList(android.content.res.ColorStateList.valueOf(iconNormal));
        mBinding.navLabelMiniApp.setTextColor(txtNormal);
        // 动态类型 tab：当前激活的类型用选中色，其余用普通色
        for (View tab : mKindTabs) {
            if (!(tab instanceof LinearLayout)) continue;
            boolean active = tab.getTag() instanceof String && tab.getTag().equals(mActiveKind);
            ImageView iv = tab.findViewById(R.id.navKindIcon);
            TextView tv = tab.findViewById(R.id.navKindLabel);
            if (iv != null) iv.setImageTintList(android.content.res.ColorStateList.valueOf(active ? iconActive : iconNormal));
            if (tv != null) tv.setTextColor(active ? txtActive : txtNormal);
        }
        syncNavWidth();
    }
    /** 底栏宽度自适应：按实际可见 item 数量均分可用宽度，既不留大空白也不超屏 */
    /** 底栏每个图标占多少宽度：按屏宽自适应，最高 3 行（50% 屏高）可容纳，不再横向挤压。 */
    private void syncNavWidth() {
        try {
            int count = 0;
            if (mBinding.navItemVod.getVisibility() == View.VISIBLE) count++;
            if (mBinding.navItemLive.getVisibility() == View.VISIBLE) count++;
            if (mBinding.navItemSetting.getVisibility() == View.VISIBLE) count++;
            if (mBinding.navItemMiniApp.getVisibility() == View.VISIBLE) count++;
            for (View tab : mKindTabs) if (tab.getVisibility() == View.VISIBLE) count++;
            if (count <= 0) return;
            int density = (int) getResources().getDisplayMetrics().density;
            int avail = com.fongmi.android.tv.utils.ResUtil.getScreenWidth() - dpInt(16);
            // 宽度自适应：每项优先 72dp，图标多放不下就缩到能放下为止（最少 44dp）。
            // 图标少总宽窄、图标多总宽宽——保持用户期望的自适应观感。
            int want = dpInt(72);
            int minW = dpInt(44);
            int itemW = Math.min(want, Math.max(minW, avail / count));
            int w = itemW * count;
            if (w > avail) { itemW = avail / count; w = itemW * count; }
            // 高度恒定 66dp：图标数量（4/5/6）不改变胶囊高度，避免图标多时底栏被拉高。
            int navH = dpInt(66);
            if (mBinding.navOverlay.getLayoutParams() != null && mBinding.navOverlay.getLayoutParams().height != navH) {
                mBinding.navOverlay.getLayoutParams().height = navH;
                mBinding.navOverlay.setLayoutParams(mBinding.navOverlay.getLayoutParams());
            }
            if (mBinding.navigation.getLayoutParams() != null && mBinding.navigation.getLayoutParams().height != navH) {
                mBinding.navigation.getLayoutParams().height = navH;
                mBinding.navigation.setLayoutParams(mBinding.navigation.getLayoutParams());
            }
            // 超过 5 个自动换成横向可滚动的两行容器，避免挤成一排看不清。
            if (count > 5 && mBinding.navOverlay instanceof android.widget.LinearLayout) {
                android.widget.LinearLayout ll = (android.widget.LinearLayout) mBinding.navOverlay;
                ll.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            }
            // 统一各 item 宽度，保证 overlay 与 navigation 对齐
            for (View v : new View[]{mBinding.navItemVod, mBinding.navItemLive, mBinding.navItemMiniApp, mBinding.navItemSetting}) {
                android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp != null && lp.width != itemW) { lp.width = itemW; v.setLayoutParams(lp); }
            }
            for (View tab : mKindTabs) {
                android.view.ViewGroup.LayoutParams lp = tab.getLayoutParams();
                if (lp != null && lp.width != itemW) { lp.width = itemW; tab.setLayoutParams(lp); }
            }
            android.view.ViewGroup.LayoutParams lp1 = mBinding.navigation.getLayoutParams();
            if (lp1 != null && lp1.width != w) { lp1.width = w; mBinding.navigation.setLayoutParams(lp1); }
            android.view.ViewGroup.LayoutParams lp2 = mBinding.navOverlay.getLayoutParams();
            if (lp2 != null && lp2.width != w) { lp2.width = w; mBinding.navOverlay.setLayoutParams(lp2); }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private int dpInt(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    /** 底栏胶囊受「胶囊背景」设置控制：背景/图标色/选中指示器一并刷新 */
    private void applyCapsuleTheme() {
        com.google.android.material.navigation.NavigationBarView nav = mBinding.navigation;
        nav.setBackground(com.fongmi.android.tv.ui.dialog.ChipThemeHelper.background(this, 28f));
        // 底层 navigation 的图标/文字保持透明：可见的图标+文字由自绘层 navOverlay 负责，
        // 若这里再 setItemTextColor/setItemIconTintList 会导致「上下各一份文字」。
        nav.setItemIconTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        nav.setItemTextColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        nav.setItemActiveIndicatorEnabled(false);
        // 用代码强制 labeled，避免 XML 属性被主题/Builder 覆盖导致文字不显示
        nav.setLabelVisibilityMode(com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED);
        // labeled 模式由 Material 自己排布「图标+文字」居中，旧的 forceNavIconsCenter
        // 是 unlabeled 时代的图标强制居中逻辑，会压住文字，已移除。
        syncNavOverlay();
    }

    private float dp(int v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private void checkAction(Intent intent) {
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            VideoActivity.push(this, intent.getStringExtra(Intent.EXTRA_TEXT));
        } else if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            PermissionUtil.requestFile(this, allGranted -> checkType(intent));
        } else if (Intent.ACTION_SEARCH.equals(intent.getAction())) {
            String keyword = intent.getStringExtra(SearchManager.QUERY);
            if (!TextUtils.isEmpty(keyword)) SearchActivity.start(this, keyword);
        }
    }

    private void checkType(Intent intent) {
        if ("text/plain".equals(intent.getType()) || UrlUtil.path(intent.getData()).endsWith(".m3u")) {
            loadLive("file:/" + FileChooser.getPathFromUri(intent.getData()));
        } else if (com.fongmi.android.tv.utils.MusicFormat.isMusic(intent.getData())) {
            // 音乐格式：进入音乐播放器
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.start(this, intent.getData().toString());
        } else {
            VideoActivity.push(this, intent.getData().toString());
        }
    }

    private void initFragment(Bundle savedInstanceState) {
        mManager = new FragmentStateManager(mBinding.container, getSupportFragmentManager(), position -> switch (position) {
            case 0 -> VodFragment.newInstance();
            case 1 -> SettingFragment.newInstance();
            case 2 -> SettingPlayerFragment.newInstance();
            case 3 -> SettingDanmakuFragment.newInstance();
            case 4 -> SettingPreloadFragment.newInstance();
            case 5 -> SettingDecodeFragment.newInstance();
            case 6 -> SettingSubtitleFragment.newInstance();
            case 7 -> SettingAppearanceFragment.newInstance();
            case 8 -> SettingPersonalFragment.newInstance();
            default -> null;
        });
        if (savedInstanceState == null) change(0);
    }

    private void initConfig() {
        VodConfig.get().init().load(getCallback());
        LiveConfig.get().init().load();
        WallConfig.get().init();
    }

    private Callback getCallback() {
        return new Callback() {
            @Override
            public void success() {
                checkAction(getIntent());
            }

            @Override
            public void error(String msg) {
                checkAction(getIntent());
                StateEvent.empty();
                Notify.show(msg);
            }
        };
    }

    private void loadLive(String url) {
        LiveConfig.load(Config.find(url, 1), new Callback() {
            @Override
            public void success() {
                openLive();
            }
        });
    }

    private void setNavigation() {
        mBinding.navigation.getMenu().findItem(R.id.vod).setVisible(com.fongmi.android.tv.setting.Setting.isNavItemVisible("vod"));
        mBinding.navigation.getMenu().findItem(R.id.setting).setVisible(com.fongmi.android.tv.setting.Setting.isNavItemVisible("setting"));
        mBinding.navigation.getMenu().findItem(R.id.live).setVisible(com.fongmi.android.tv.setting.Setting.isNavItemVisible("live") && LiveConfig.hasUrl());
        mBinding.navigation.getMenu().findItem(R.id.miniapp).setVisible(false);
        // item 可见性变化后 Material 会重建 item 视图，这里再强制一次 labeled，
        // 否则部分机型上 XML/初始化时的 labelVisibilityMode 会丢失导致只显示图标。
        mBinding.navigation.setLabelVisibilityMode(
                com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED);
        syncNavOverlay();
    }

    private boolean openLive() {
        LiveActivity.start(this);
        return false;
    }

    private boolean addShortcut(View view) {
        ShortcutInfoCompat info = new ShortcutInfoCompat.Builder(this, getString(R.string.nav_live)).setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher)).setIntent(new Intent(Intent.ACTION_VIEW, null, this, LiveActivity.class)).setShortLabel(getString(R.string.nav_live)).build();
        PendingIntent pendingIntent = PendingIntent.getBroadcast(this, 0, new Intent(this, ShortcutReceiver.class).setAction(ShortcutReceiver.ACTION), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        ShortcutManagerCompat.requestPinShortcut(this, info, pendingIntent.getIntentSender());
        return true;
    }

    /** 手势控制胶囊底栏：上滑隐藏、下滑显示（不依赖内部列表的嵌套滚动） */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        try {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    navTouchY = ev.getY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dy = ev.getY() - navTouchY;
                    float limit = dp(24);
                    if (dy > limit) {
                        showNav();
                        navTouchY = ev.getY();
                    } else if (dy < -limit) {
                        hideNav();
                        navTouchY = ev.getY();
                    }
                    break;
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        return super.dispatchTouchEvent(ev);
    }

    private void hideNav() {
        // 底栏常显开关开启时，禁止上滑隐藏
        if (com.fongmi.android.tv.setting.Setting.isNavAlwaysShow()) return;
        if (navHidden) return;
        navHidden = true;
        View nav = mBinding.navWrap;
        nav.animate().cancel();
        nav.animate().translationY(nav.getHeight() > 0 ? nav.getHeight() : dp(80)).alpha(0f).setDuration(200).start();
    }

    private void showNav() {
        if (!navHidden) return;
        navHidden = false;
        View nav = mBinding.navWrap;
        nav.animate().cancel();
        nav.animate().translationY(0f).alpha(1f).setDuration(200).start();
    }

    public void change(int position) {
        showNav();
        if (position < 2) mBinding.navigation.setSelectedItemId(position == 0 ? R.id.vod : R.id.setting);
        else mManager.change(position);
        syncNavOverlay();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onConfigEvent(ConfigEvent event) {
        switch (event.type()) {
            case VOD:
                buildKindTabs();
                RefreshEvent.home();
                break;
            case COMMON:
                setNavigation();
                buildKindTabs();
                break;
            case BOOT:
                LiveActivity.start(this);
                break;
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onRefreshEvent(RefreshEvent event) {
        if (event.getType() == RefreshEvent.Type.THEME) recreate();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onServerEvent(ServerEvent event) {
        if (event.type() == ServerEvent.Type.PUSH) VideoActivity.push(this, event.text());
        if (event.type() == ServerEvent.Type.SEARCH) SearchActivity.start(this, event.text());
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        boolean result;
        if (item.getItemId() == R.id.setting) result = mManager.change(1);
        else if (item.getItemId() == R.id.vod) result = mManager.change(0);
        else if (item.getItemId() == R.id.live) result = openLive();
        else if (item.getItemId() == R.id.miniapp) {
            if (MiniAppActivity.isEnabled(this)) com.fongmi.android.tv.ui.activity.HkPageActivity.start(this);
            else com.fongmi.android.tv.utils.Notify.show("海阔小程序已关闭");
            result = false;
        }
        else return false;
        syncNavOverlay();
        return result;
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        App.post(() -> checkOrientation(newConfig), 100);
    }

    private void checkOrientation(Configuration newConfig) {
        if (orientation != newConfig.orientation) {
            orientation = newConfig.orientation;
            RefreshEvent.home();
        }
    }

    @Override
    protected void onBackInvoked() {
        if (!mBinding.navigation.getMenu().findItem(R.id.vod).isVisible()) {
            setNavigation();
        } else if (mManager.isVisible(4) || mManager.isVisible(5)) {
            change(2);
        } else if (mManager.isVisible(7) || mManager.isVisible(6) || mManager.isVisible(3) || mManager.isVisible(2) || mManager.isVisible(8)) {
            change(1);
        } else if (mManager.isVisible(1)) {
            change(0);
        } else if (mManager.canBack(0)) {
            if (PlaybackService.isRunning()) Util.moveToBackground(this);
            else super.onBackInvoked();
        }
    }

    @Override
    protected void onDestroy() {
        LiveConfig.get().clear();
        VodConfig.get().clear();
        AppDatabase.backup();
        OkHttp.get().clear();
        Source.get().exit();
        Server.get().stop();
        super.onDestroy();
    }
}
