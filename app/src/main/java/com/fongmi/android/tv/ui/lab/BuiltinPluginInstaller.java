package com.fongmi.android.tv.ui.lab;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.content.FileProvider;

import com.fongmi.android.tv.App;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 内置运行时插件（MPV）的首次安装引导。
 *
 * <p>策略：主包 assets/plugins 内置一份官方 MPV 插件 APK。App 启动时检查
 * com.fongmi.runtime.mpv 是否已安装：
 * - 已安装：跳过（不干扰用户通过实验室在线更新/覆盖安装的版本）
 * - 未安装且此前未引导过：复制内置 APK 到私有目录并拉起系统安装界面，
 *   同时记录“已引导”，避免每次启动都弹安装界面。
 *
 * <p>只有插件真正被卸载后（包不存在）才需要用户重新触发；此时若想再次引导，
 * 清除本类的 SharedPreferences 标记即可。普通签名无法静默安装，故走系统安装界面。
 */
public final class BuiltinPluginInstaller {

    private static final String PREFS = "builtin_plugin_installer";
    private static final String KEY_MPV_GUIDED = "mpv_guided";

    // 与 assets/plugins/ 下的文件名一致
    private static final String MPV_ASSET = "plugins/runtime-mpv-1.1.6-arm64-v8a.apk";
    private static final String MPV_PACKAGE = "com.fongmi.runtime.mpv";

    private BuiltinPluginInstaller() {
    }

    /** App 启动时调用（异步、异常吞掉，绝不阻断启动流程）。 */
    public static void start(Context context) {
        App.post(() -> {
            try {
                if (isInstalled(context, MPV_PACKAGE)) return;
                SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                if (prefs.getBoolean(KEY_MPV_GUIDED, false)) return;
                File apk = extract(context, MPV_ASSET, "runtime-mpv-1.1.6-arm64-v8a.apk");
                if (apk == null || !apk.exists() || apk.length() < 1024) return;
                prefs.edit().putBoolean(KEY_MPV_GUIDED, true).apply();
                installApk(context.getApplicationContext(), apk);
            } catch (Throwable ignored) {
                // 内置插件引导失败不影响主程序，用户仍可在实验室在线安装
            }
        });
    }

    private static boolean isInstalled(Context context, String pkg) {
        try {
            context.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** 从 assets 复制内置 APK 到 plugins 目录，返回目标文件。 */
    private static File extract(Context context, String assetPath, String fileName) {
        File dir = new File(context.getExternalFilesDir(null), "plugins");
        File out = new File(dir, fileName);
        if (out.exists() && out.length() > 1024) return out;
        if (!dir.exists() && !dir.mkdirs()) return null;
        try (InputStream in = context.getAssets().open(assetPath);
             OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[16384];
            int len;
            while ((len = in.read(buf)) != -1) os.write(buf, 0, len);
            return out;
        } catch (Exception e) {
            if (out.exists()) out.delete();
            return null;
        }
    }

    /** 拉起系统安装界面（与 LabApkPlugin.installApk 保持一致）。 */
    private static void installApk(Context context, File apk) {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        Uri uri;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", apk);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            uri = Uri.fromFile(apk);
        }
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }
}
