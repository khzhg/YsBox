package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.ui.dialog.SimpleChipDialog;
import com.fongmi.android.tv.utils.SiteKindHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * 通用推荐页：上下滑切「作品」，点击进入对应阅读器/播放器。
 * 小说/漫画/音乐使用——展示封面详情页（不自动播放）。
 * 底部 chip（简介/换源）与短剧一致。
 */
public class FeedActivity extends AppCompatActivity {

    private ViewPager2 pager;
    private String kind;
    private String siteKey;
    private String siteName;
    private List<Vod> vods = new ArrayList<>();
    private CardAdapter adapter;

    public static void start(Activity activity, String kind, String siteKey, String siteName, List<Vod> vods) {
        if (activity == null || vods == null || vods.isEmpty()) return;
        Intent intent = new Intent(activity, FeedActivity.class);
        intent.putExtra("feed_kind", kind);
        intent.putExtra("feed_site_key", siteKey);
        intent.putExtra("feed_site_name", siteName);
        intent.putExtra("feed_vods", new com.google.gson.Gson().toJson(vods));
        activity.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_feed);
        kind = getIntent().getStringExtra("feed_kind");
        siteKey = getIntent().getStringExtra("feed_site_key");
        siteName = getIntent().getStringExtra("feed_site_name");
        if (android.text.TextUtils.isEmpty(siteName)) siteName = "线路";
        try {
            String json = getIntent().getStringExtra("feed_vods");
            Vod[] arr = new com.google.gson.Gson().fromJson(json, Vod[].class);
            if (arr != null) vods = new ArrayList<>(java.util.Arrays.asList(arr));
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.SilentCatch.on(e);
        }
        pager = findViewById(R.id.feedPager);
        adapter = new CardAdapter();
        pager.setAdapter(adapter);
    }

    private void showSourceDialog() {
        List<Site> sites = SiteKindHelper.groupByKind().get(kind);
        if (sites == null || sites.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("暂无其它源");
            return;
        }
        List<SimpleChipDialog.Item> items = new ArrayList<>();
        final List<Site> pickable = new ArrayList<>();
        for (Site s : sites) {
            if (s == null || android.text.TextUtils.isEmpty(s.getKey())) continue;
            pickable.add(s);
            items.add(new SimpleChipDialog.Item(s.getName(), s.getKey().equals(siteKey)));
        }
        SimpleChipDialog.create()
                .setTitle("切换" + SiteKindHelper.label(kind) + "源")
                .setItems(items)
                .setOnPick(i -> {
                    if (i < 0 || i >= pickable.size()) return;
                    Site target = pickable.get(i);
                    if (target.getKey().equals(siteKey)) return;
                    switchSource(target);
                })
                .show(getSupportFragmentManager(), null);
    }

    private void switchSource(Site site) {
        com.fongmi.android.tv.utils.Notify.show("正在切换到 " + site.getName() + "…");
        com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
            final List<Vod> list = new ArrayList<>();
            try {
                Result result = SiteApi.homeContent(site);
                if (result != null && result.getList() != null) {
                    for (Vod v : result.getList()) {
                        if (v == null) continue;
                        if (android.text.TextUtils.isEmpty(v.getId())) continue;
                        list.add(v);
                    }
                }
            } catch (Throwable e) {
                com.fongmi.android.tv.utils.SilentCatch.on(e);
            }
            App.post(() -> {
                if (list.isEmpty()) {
                    com.fongmi.android.tv.utils.Notify.show("该源暂无内容");
                    return;
                }
                siteKey = site.getKey();
                siteName = site.getName();
                vods = list;
                adapter.notifyDataSetChanged();
                pager.setCurrentItem(0, false);
            });
        });
    }

    private void enterDetail(Vod v) {
        String key = siteKey, id = v.getId(), name = v.getName(), pic = v.getPic();
        if (SiteKindHelper.NOVEL.equals(kind)) {
            com.fongmi.android.tv.utils.NovelDirectLauncher.launch(this, key, id, name, pic);
        } else if (SiteKindHelper.COMIC.equals(kind)) {
            com.fongmi.android.tv.utils.ComicDirectLauncher.launch(this, key, id, name, pic);
        } else if (SiteKindHelper.MUSIC.equals(kind)) {
            com.fongmi.android.tv.ui.activity.MusicPlayerActivity.startBySource(this, key, id, name, pic);
        } else {
            VideoActivity.start(this, key, id, name, pic, null);
        }
    }

    private class CardAdapter extends RecyclerView.Adapter<CardHolder> {
        @NonNull
        @Override
        public CardHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_feed_card, parent, false);
            return new CardHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull CardHolder h, int pos) {
            Vod v = vods.get(pos);
            h.title.setText(v.getName());
            // 简介：有才显示（列表接口通常不返回 content，无则不显示简介 chip/文字）
            String desc = null;
            try { desc = v.getContent(); } catch (Throwable ignored) {}
            boolean hasDesc = !android.text.TextUtils.isEmpty(desc);
            h.desc.setText(hasDesc ? desc : "");
            h.desc.setVisibility(hasDesc ? View.VISIBLE : View.GONE);
            h.descChip.setVisibility(hasDesc ? View.VISIBLE : View.GONE);
            // 线路：显示当前源名
            h.line.setText(siteName);
            // 默认封面：按分类取对应占位图，无封面/加载失败时显示
            int placeholder = getDefaultCover();
            String pic = v.getPic();
            if (android.text.TextUtils.isEmpty(pic)) {
                h.cover.setImageResource(placeholder);
            } else {
                Glide.with(FeedActivity.this).load(pic)
                        .placeholder(placeholder)
                        .error(placeholder)
                        .centerCrop()
                        .into(h.cover);
            }
            // 点封面/标题 → 进详情页；点底部 chip → 简介切换 / 换源（不触发详情）
            h.itemView.setOnClickListener(x -> enterDetail(v));
            h.descChip.setOnClickListener(x ->
                h.desc.setVisibility(h.desc.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE)
            );
            h.sourceChip.setOnClickListener(x -> showSourceDialog());
        }

        private int getDefaultCover() {
            if (SiteKindHelper.MUSIC.equals(kind)) return R.drawable.feed_cover_music;
            if (SiteKindHelper.NOVEL.equals(kind)) return R.drawable.feed_cover_novel;
            if (SiteKindHelper.COMIC.equals(kind)) return R.drawable.feed_cover_comic;
            return R.drawable.feed_cover_default;
        }

        @Override
        public int getItemCount() {
            return vods.size();
        }
    }

    private static class CardHolder extends RecyclerView.ViewHolder {
        ImageView cover;
        TextView title;
        TextView desc;
        TextView descChip;
        TextView line;
        TextView sourceChip;

        CardHolder(View v) {
            super(v);
            cover = v.findViewById(R.id.feedCover);
            title = v.findViewById(R.id.feedTitle);
            desc = v.findViewById(R.id.feedDesc);
            descChip = v.findViewById(R.id.feedDescChip);
            line = v.findViewById(R.id.feedLine);
            sourceChip = v.findViewById(R.id.feedSource);
        }
    }
}