package com.fongmi.android.tv.player.extractor;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.theme.WebHtvAlertDialogBuilder;
import com.fongmi.android.tv.ui.lab.LabApkPlugin;
import com.fongmi.android.tv.ui.lab.LabModels;

import java.io.File;

/**
 * 播放 magnet / 迅雷链接时，如果迅雷运行时插件未安装，
 * 自动下载并用对话框显示进度，下载完成后唤起系统安装界面。
 */
public final class ThunderPluginAutoInstaller {

    private static volatile boolean running = false;
    private static Dialog activeDialog;

    private ThunderPluginAutoInstaller() {
    }

    /** 插件是否已安装。 */
    public static boolean isInstalled(Context context) {
        if (context == null) return false;
        try {
            context.getPackageManager().getPackageInfo(LabApkPlugin.THUNDER_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /**
     * 确保插件已安装；未安装则弹进度对话框自动下载安装。
     * 可在任意线程调用，UI 操作自动切回主线程。
     */
    public static void ensureInstalled() {
        if (isInstalled(App.get())) return;
        App.post(() -> {
            if (isInstalled(App.get())) return;
            if (running) {
                if (activeDialog != null && !activeDialog.isShowing()) activeDialog.show();
                return;
            }
            Activity activity = App.activity();
            if (activity == null || activity.isFinishing()) return;
            running = true;
            showDownloadDialog(activity);
        });
    }

    private static void showDownloadDialog(Activity activity) {
        int pad = dp(activity, 20);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(activity, 12), pad, dp(activity, 6));

        TextView status = new TextView(activity);
        status.setTextSize(14f);
        status.setText("正在下载迅雷插件 ...");
        root.addView(status);

        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        bar.setMax(100);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(activity, 12);
        bar.setLayoutParams(bp);
        root.addView(bar);

        TextView detail = new TextView(activity);
        detail.setTextSize(12f);
        detail.setGravity(Gravity.END);
        LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp2.topMargin = dp(activity, 4);
        detail.setLayoutParams(dp2);
        root.addView(detail);

        AlertDialog dialog = new WebHtvAlertDialogBuilder(activity, R.style.Theme_App_Lab_DayNight_Dialog)
                .setTitle("安装迅雷插件")
                .setMessage("播放磁力 / 迅雷链接需要迅雷插件，正在自动下载安装 ...")
                .setView(root)
                .setCancelable(false)
                .setNegativeButton("后台下载", null)
                .create();
        activeDialog = dialog;
        dialog.show();

        LabModels.Item item = new LabModels.Item();
        item.name = LabApkPlugin.THUNDER_NAME;
        item.apk_package = LabApkPlugin.THUNDER_PACKAGE;
        LabApkPlugin.download(activity, item, new LabApkPlugin.ProgressCallback() {
            @Override
            public void onProgress(long done, long total, String source) {
                App.post(() -> {
                    if (total > 0) {
                        final int percent = (int) (done * 100 / total);
                        bar.setIndeterminate(false);
                        bar.setProgress(percent);
                        status.setText("正在下载迅雷插件 ...（" + source + "）");
                        detail.setText(percent + "%  │  " + done / 1024 / 1024 + " / " + total / 1024 / 1024 + " MB");
                    } else {
                        bar.setIndeterminate(true);
                        status.setText("正在下载迅雷插件 ...（" + source + "）");
                        detail.setText(done / 1024 / 1024 + " MB");
                    }
                });
            }

            @Override
            public void onDone(File apk) {
                App.post(() -> {
                    running = false;
                    if (dialog.isShowing()) dialog.dismiss();
                    activeDialog = null;
                    try {
                        LabApkPlugin.installApk(activity, apk);
                        Toast.makeText(activity, "插件已下载，请在系统界面确认安装后重新播放", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(activity, "唤起安装失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            }

            @Override
            public void onError(String message) {
                App.post(() -> {
                    running = false;
                    status.setText("下载失败：" + message);
                    detail.setText("");
                    bar.setVisibility(android.view.View.GONE);
                    dialog.setCancelable(true);
                });
            }
        });
    }

    private static int dp(Context c, int value) {
        return (int) (value * c.getResources().getDisplayMetrics().density);
    }
}
