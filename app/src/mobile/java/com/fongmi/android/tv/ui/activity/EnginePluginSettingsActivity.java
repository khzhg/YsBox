package com.fongmi.android.tv.ui.activity;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
/** 插件市场页：横向分类 Tab + 动态读取 market/lab.json + 带进度下载 */
public class EnginePluginSettingsActivity extends BaseActivity {
    private ActivityEnginePluginSettingsBinding binding;
    private MarketPluginAdapter adapter;
    private LinearLayout tabs;
    private List<EnginePlugin.Item> allItems = new ArrayList<>();
    private String currentCat = null;
    // 分类胶囊跟随软件主题：选中=强调色，未选中=胶囊背景色
    private int activeColor() { return com.fongmi.android.tv.ui.dialog.DialogThemeHelper.accent(this); }
    private int inactiveColor() { return com.fongmi.android.tv.ui.dialog.ChipThemeHelper.cardColor(this); }
    private boolean light() { return com.fongmi.android.tv.ui.dialog.DialogThemeHelper.isLightSurface(this); }
    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, EnginePluginSettingsActivity.class));
    }
    @Override protected ViewBinding getBinding() {
        binding = ActivityEnginePluginSettingsBinding.inflate(getLayoutInflater());
        return binding;
    }
    @Override protected void initView(Bundle savedInstanceState) {
        tabs = findViewById(R.id.market_tabs);
        RecyclerView rv = findViewById(R.id.market_recycler);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MarketPluginAdapter(this::download);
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
            allItems = android;
            App.post(() -> { buildTabs(android); adapter.setData(android); });
        }, "market-load").start();
    }
    /** 动态生成横向分类 Tab：全部 / env / app / lab 各 group */
    private void buildTabs(List<EnginePlugin.Item> items) {
        tabs.removeAllViews();
        Set<String> cats = new LinkedHashSet<>();
        for (EnginePlugin.Item it : items) cats.add(it.category == null ? "" : it.category);
        List<String> order = new ArrayList<>();
        order.add(""); // 全部
        order.addAll(cats);
        for (String cat : order) {
            TextView tv = new TextView(this);
            tv.setText(cat.isEmpty() ? "全部" : MarketPluginAdapter.categoryName(cat));
            tv.setTextSize(14f);
            tv.setTextColor(cat.equals(currentCat == null ? "" : currentCat) ? 0xFFFFFFFF : (light() ? 0x991C1C1E : 0xCCFFFFFF));
            tv.setPadding(dp(14), dp(7), dp(14), dp(7));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            bg.setCornerRadius(dp(16));
            bg.setColor(cat.equals(currentCat == null ? "" : currentCat) ? activeColor() : inactiveColor());
            tv.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            tv.setLayoutParams(lp);
            final String c = cat;
            tv.setOnClickListener(v -> {
                currentCat = c.isEmpty() ? null : c;
                adapter.filter(currentCat);
                buildTabs(allItems);
            });
            tabs.addView(tv);
        }
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void download(EnginePlugin.Item item, int pos) {
        if (EnginePlugin.isMarketPluginDownloaded(this, item.id)) {
            Notify.show("已下载：" + item.name);
            return;
        }
        Notify.show("开始下载：" + item.name);
        EnginePlugin.downloadPluginAsync(this, item,
                pct -> adapter.setProgress(pos, pct),
                () -> { Notify.show("下载完成：" + item.name); adapter.setProgress(pos, -1); adapter.notifyDataSetChanged(); },
                msg -> { Notify.show("下载失败：" + msg); adapter.setProgress(pos, -1); });
    }
}