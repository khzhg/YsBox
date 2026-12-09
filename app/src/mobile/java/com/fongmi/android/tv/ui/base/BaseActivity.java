package com.fongmi.android.tv.ui.base;
import android.content.res.Configuration;
import android.content.res.Resources;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.UiModeWrapper;
import com.fongmi.android.tv.ui.custom.CustomWallView;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.DynamicColorsOptions;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

public abstract class BaseActivity extends AppCompatActivity {

    protected abstract ViewBinding getBinding();

    /** 全站 Activity 跳转统一走右侧滑入：个性功能/增强功能等入口与 Fragment 设置页动画口径一致。 */
    @Override
    public void startActivity(Intent intent) {
        super.startActivity(intent);
        overridePendingTransition(R.anim.nav_slide_in_right, R.anim.nav_slide_out_left);
    }

    @Override
    public void startActivity(Intent intent, Bundle options) {
        super.startActivity(intent, options);
        overridePendingTransition(R.anim.nav_slide_in_right, R.anim.nav_slide_out_left);
    }

    @Override
    public void startActivityForResult(Intent intent, int requestCode) {
        super.startActivityForResult(intent, requestCode);
        overridePendingTransition(R.anim.nav_slide_in_right, R.anim.nav_slide_out_left);
    }

    @Override
    public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
        super.startActivityForResult(intent, requestCode, options);
        overridePendingTransition(R.anim.nav_slide_in_right, R.anim.nav_slide_out_left);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.nav_slide_in_left, R.anim.nav_slide_out_right);
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(UiModeWrapper.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applyDialogTheme();
        // TV 模式下打开 mobile 页面（增强功能/实验室等）：与 TV 端一致走全屏沉浸，
        // 不做 edge-to-edge —— 避免页面 fitsSystemWindows 与 edge-to-edge 冲突导致系统栏区域露白底。
        enableEdgeToEdge();
        if (!com.fongmi.android.tv.ui.UiMode.isLeanback()) {
            // 手机模式：工具页（插件管理/下载列表等）显式锁竖屏。
            // manifest 里这些页是 screenOrientation="behind"，会跟随栈下方残留的
            // 旧 TV Home（横屏）或系统文件选择器返回时的横屏，导致「导入插件就进横屏」。
            // 显式锁定可彻底切断这条方向继承链。
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
        }
        enableDynamicColor();
        super.onCreate(savedInstanceState);
        setContentView(getBinding().getRoot());
        com.fongmi.android.tv.ui.dialog.ChipThemeHelper.applyRows(getWindow().getDecorView(), 14f);
        // Activity 页同样要给表单控件（TextInputLayout/EditText/按钮）套胶囊，否则会出现
        // “页面上半部分输入框没有胶囊底色”的问题（Fragment 里本来就在 onViewCreated 调用）
        com.fongmi.android.tv.utils.ChipUi.applyForm(getWindow().getDecorView());
        EventBus.getDefault().register(this);
        initView(savedInstanceState);
        setBackCallback();
        initEvent();
        com.fongmi.android.tv.utils.Util.hideSystemUI(this);
    }

    @Override
    public void setContentView(View view) {
        super.setContentView(view);
        if (!customWall()) return;
        ((ViewGroup) findViewById(android.R.id.content)).addView(new CustomWallView(this, null), 0, new ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT));
    }

    protected FragmentActivity getActivity() {
        return this;
    }

    protected boolean customWall() {
        return true;
    }

    protected void initView(Bundle savedInstanceState) {
    }

    protected void initEvent() {
    }

    protected boolean isVisible(View view) {
        return view.getVisibility() == View.VISIBLE;
    }

    protected boolean isGone(View view) {
        return view.getVisibility() == View.GONE;
    }

    protected void setPadding(ViewGroup layout) {
        setPadding(layout, false);
    }

    protected void setPadding(ViewGroup layout, boolean leftOnly) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        DisplayCutout cutout = ResUtil.getDisplay(this).getCutout();
        if (cutout == null) return;
        int top = cutout.getSafeInsetTop();
        int left = cutout.getSafeInsetLeft();
        int right = cutout.getSafeInsetRight();
        int bottom = cutout.getSafeInsetBottom();
        int padding = left | right | top | bottom;
        layout.setPadding(padding, 0, leftOnly ? 0 : padding, 0);
    }

    protected void noPadding(ViewGroup layout) {
        layout.setPadding(0, 0, 0, 0);
    }

    private void setBackCallback() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                onBackInvoked();
            }
        });
    }

    private void enableEdgeToEdge() {
        EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setStatusBarContrastEnforced(false);
            getWindow().setNavigationBarContrastEnforced(false);
        }
    }

    private void enableDynamicColor() {
        int color = Setting.getDynamicColor();
        if (color != 0) DynamicColors.applyToActivityIfAvailable(this, new DynamicColorsOptions.Builder().setContentBasedSource(color).build());
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onSubscribe(RefreshEvent event) {
        if (event.getType() == RefreshEvent.Type.THEME) {
            recreate();
        }
    }

    protected void onBackInvoked() {
        finish();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) com.fongmi.android.tv.utils.Util.hideSystemUI(this);
    }
    @Override
    protected void onResume() {
        super.onResume();
        com.fongmi.android.tv.utils.Util.hideSystemUI(this);
        try {
            com.fongmi.android.tv.ai.AiFloatManager.get().onResume(this);
        } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 调试悬浮窗：TYPE_APPLICATION_PANEL 依附 Activity，每个页面回前台都需重新挂载。
        // 开关关闭时 attach() 直接返回，不产生任何开销。
        try {
            com.fongmi.android.tv.debug.DebugCenter.attach(this);
        } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    @Override
    protected void onPause() {
        try {
            com.fongmi.android.tv.ai.AiFloatManager.get().onPause();
        } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 调试悬浮窗是 TYPE_APPLICATION_PANEL，依附当前 Activity；
        // 进入画中画/后台时 Activity pause，但面板窗口会残留在画中画里，必须在 pause 时卸载。
        // 回到前台时 onResume 会重新 attach，不影响调试功能。
        try {
            com.fongmi.android.tv.debug.DebugCenter.detach();
        } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        EventBus.getDefault().unregister(this);
        super.onDestroy();
    }

    /** 按用户选择的弹窗风格应用主题（默认 iOS），所有弹窗含软件弹窗统一跟随。 */
    protected void applyDialogTheme() {
        switch (com.fongmi.android.tv.setting.Setting.getDialogStyle()) {
            case 1: setTheme(R.style.Theme_App_DialogWhite); break;
            case 2: setTheme(R.style.Theme_App_DialogTranslucentFrost); break;
            case 4: setTheme(R.style.Theme_App_DialogNeon); break;
            case 5: setTheme(R.style.Theme_App_DialogOriginal); break;
            case 6: setTheme(R.style.Theme_App_DialogFrost); break;
            case 7: setTheme(R.style.Theme_App_DialogViolet); break;
            case 8: setTheme(R.style.Theme_App_DialogOriginalDark); break;
            case 0: setTheme(R.style.Theme_App_DialogWhiteFrost); break;
            case 3:
            default: setTheme(R.style.Theme_App_DialogIOS); break;
        }
    }

    /**
     * 单包双 UI：本 APK 同时含手机/TV 两套界面。方向处理已全部静态声明在
     * AndroidManifest（behind = 跟随任务栈下方 Activity 的方向）：
     * TV 模式入口页为横屏 → 工具页秒横无闪烁；手机模式入口为竖屏 → 秒竖。
     */

    private float appliedFontScale = -1f;

    /** 应用全局字体缩放：影响本 Activity 及所有子 View 的 sp 字号（-1 = 跟随系统） */
    @Override
    public Resources getResources() {
        Resources res = super.getResources();
        // TV 模式 UiModeWrapper 已重定 densityDpi；再 updateConfiguration 会冲回手机高密度，
        // 使 20sp 标题渲染成巨字（TV 版本大字的根因）。直接返回包装后的 Resources。
        if (com.fongmi.android.tv.ui.UiMode.isLeanback()) return res;
        float scale = com.fongmi.android.tv.setting.Setting.getFontScale();
        if (scale <= 0) scale = Resources.getSystem().getConfiguration().fontScale;
        // getResources() 是超高频调用（每次取字符串/颜色/尺寸都会走这里），
        // updateConfiguration 会重建资源缓存；只有缩放真的变了才更新，避免整页卡顿。
        if (scale != appliedFontScale) {
            appliedFontScale = scale;
            Configuration config = new Configuration(res.getConfiguration());
            if (config.fontScale != scale) {
                config.fontScale = scale;
                res.updateConfiguration(config, res.getDisplayMetrics());
            }
        }
        return res;
    }
}
