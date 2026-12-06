package com.fongmi.android.tv.ui.activity;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;
import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityEnginePluginSettingsBinding;
import com.fongmi.android.tv.player.plugin.EnginePlugin;
import com.fongmi.android.tv.ui.adapter.MarketPluginAdapter;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;
import java.util.ArrayList;
import java.util.List;
/** 插件市场页：动态读取 assets/market.json，列出全部可下载插件 */
public class EnginePluginSettingsActivity extends BaseActivity {
    private ActivityEnginePluginSettingsBinding binding;
    private MarketPluginAdapter adapter;
    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, EnginePluginSettingsActivity.class));
    }
    @Override protected ViewBinding getBinding() {
        binding = ActivityEnginePluginSettingsBinding.inflate(getLayoutInflater());
        return binding;
    }
    @Override protected void initView(Bundle savedInstanceState) {
        RecyclerView rv = findViewById(R.id.market_recycler);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MarketPluginAdapter((item, pos) -> download(item, pos));
        rv.setAdapter(adapter);
        loadMarket();
    }
    @Override protected void onResume() { super.onResume(); if (adapter != null) adapter.notifyDataSetChanged(); }
    private void loadMarket() {
        new Thread(() -> {
            List<EnginePlugin.Item> all = EnginePlugin.listPlugins(this);
            List<EnginePlugin.Item> android = new ArrayList<>();
            for (EnginePlugin.Item it : all) {
                List<String> plats = it.platforms;
                boolean ok = plats == null || plats.isEmpty();
                if (plats != null) for (String p : plats) if ("android".equalsIgnoreCase(p)) ok = true;
                if (ok && it.id != null && !it.id.isEmpty()) android.add(it);
            }
            App.post(() -> {
                adapter.addAll(android);
                if (android.isEmpty()) Notify.show("插件索引为空，请检查 assets/market.json");
            });
        }, "market-load").start();
    }
    private void download(EnginePlugin.Item item, int pos) {
        if (EnginePlugin.isMarketPluginDownloaded(this, item.id)) {
            Notify.show("已下载：" + item.name);
            return;
        }
        Notify.show("开始下载：" + item.name);
        EnginePlugin.downloadPlugin(this, item, new EnginePlugin.Callback() {
            @Override public void onProgress(int percent) { }
            @Override public void onSuccess() {
                App.post(() -> { Notify.show("下载完成：" + item.name); adapter.notifyItemChanged(pos); });
            }
            @Override public void onError(String msg) {
                App.post(() -> Notify.show("下载失败：" + msg));
            }
        });
    }
}