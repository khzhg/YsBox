package com.fongmi.android.tv.ui.activity;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.viewbinding.ViewBinding;
import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityEnginePluginSettingsBinding;
import com.fongmi.android.tv.player.plugin.EnginePlugin;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;
/**
 * 播放引擎插件管理页。
 * 从 repo.json 读取可用插件（EXO 内置 / MPV 可下载），
 * 点击卡片下载/删除插件，下载带进度显示。
 */
public class EnginePluginSettingsActivity extends BaseActivity {
    private ActivityEnginePluginSettingsBinding binding;
    private boolean downloading;
    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, EnginePluginSettingsActivity.class));
    }
    @Override
    protected ViewBinding getBinding() {
        binding = ActivityEnginePluginSettingsBinding.inflate(getLayoutInflater());
        return binding;
    }
    @Override
    protected void initView(Bundle savedInstanceState) {
        binding.cardMpv.setOnClickListener(v -> onMpvClick());
        binding.cardDelete.setOnClickListener(v -> onDeleteClick());
    }
    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }
    private void refresh() {
        boolean downloaded = EnginePlugin.isDownloaded(this);
        long size = EnginePlugin.getPluginSize(this);
        if (downloading) {
            binding.tvMpvSub.setText(binding.tvMpvSub.getText());
            binding.tvMpvAction.setText("下载中");
        } else if (downloaded) {
            binding.tvMpvSub.setText("MPV 播放器 v1.0.0 · " + formatSize(size) + " · 已安装");
            binding.tvMpvAction.setText("已安装");
        } else {
            binding.tvMpvSub.setText("MPV 播放器 v1.0.0 · 约 7.3MB · 未安装（点击下载）");
            binding.tvMpvAction.setText("下载");
        }
        binding.cardDelete.setVisibility((downloaded && !downloading) ? View.VISIBLE : View.GONE);
        binding.tvBuiltin.setText("EXO 播放器 · 内置 Media3 引擎（无需下载）");
    }
    private void onMpvClick() {
        if (downloading) { Notify.show("正在下载中，请稍候"); return; }
        if (EnginePlugin.isDownloaded(this)) { Notify.show("MPV 插件已安装"); return; }
        if (!EnginePlugin.isSupported()) { Notify.show("当前设备不支持 MPV 插件（仅 arm64-v8a）"); return; }
        downloading = true;
        binding.tvMpvAction.setText("0%");
        binding.progressMpv.setVisibility(View.VISIBLE);
        EnginePlugin.download(this, null, new EnginePlugin.Callback() {
            @Override public void onProgress(int percent) {
                App.post(() -> {
                    binding.tvMpvSub.setText("正在下载 MPV 插件 " + percent + "%");
                    binding.tvMpvAction.setText(percent + "%");
                    binding.progressMpv.setProgress(percent);
                });
            }
            @Override public void onSuccess() {
                App.post(() -> {
                    downloading = false;
                    binding.progressMpv.setVisibility(View.GONE);
                    Notify.show("MPV 插件安装完成");
                    refresh();
                });
            }
            @Override public void onError(String msg) {
                App.post(() -> {
                    downloading = false;
                    binding.progressMpv.setVisibility(View.GONE);
                    Notify.show("插件下载失败：" + msg);
                    refresh();
                });
            }
        });
    }
    private void onDeleteClick() {
        EnginePlugin.delete(this);
        Notify.show("MPV 插件已删除");
        refresh();
    }
    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + "B";
        if (bytes < 1024 * 1024) return String.format(java.util.Locale.US, "%.1fKB", bytes / 1024f);
        return String.format(java.util.Locale.US, "%.1fMB", bytes / 1024f / 1024f);
    }
}
