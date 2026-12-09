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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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
    /** 当前分类名（底部 chip 显示；默认空） */
    private String className;
    /** 当前站点全部分类（换分类弹窗用） */
    private List<com.fongmi.android.tv.bean.Class> classes = new ArrayList<>();
    private List<Vod> vods = new ArrayList<>();
    private CardAdapter adapter;
    /** 当前分类（分页加载用；切源后为空则不做加载更多） */
    private com.fongmi.android.tv.bean.Class currentClass;
    private int currentPage = 1;
    private boolean loadingMore = false;
    private boolean noMore = false;
    /** feed 卡片简介缓存：id -> content（详情页请求结果，null 表示已请求但无简介） */
    private final Map<String, String> descCache = new ConcurrentHashMap<>();

    public static void start(Activity activity, String kind, String siteKey, String siteName,
                             String className, List<com.fongmi.android.tv.bean.Class> classes, List<Vod> vods) {
        if (activity == null || vods == null || vods.isEmpty()) return;
        Intent intent = new Intent(activity, FeedActivity.class);
        intent.putExtra("feed_kind", kind);
        intent.putExtra("feed_site_key", siteKey);
        intent.putExtra("feed_site_name", siteName);
        intent.putExtra("feed_class_name", className);
        intent.putExtra("feed_classes", new com.google.gson.Gson().toJson(classes == null ? new ArrayList<>() : classes));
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
        className = getIntent().getStringExtra("feed_class_name");
        try {
            String cj = getIntent().getStringExtra("feed_classes");
            if (!android.text.TextUtils.isEmpty(cj)) {
                com.fongmi.android.tv.bean.Class[] arr2 = new com.google.gson.Gson().fromJson(cj, com.fongmi.android.tv.bean.Class[].class);
                if (arr2 != null) classes = new ArrayList<>(java.util.Arrays.asList(arr2));
            }
            String json = getIntent().getStringExtra("feed_vods");
            Vod[] arr = new com.google.gson.Gson().fromJson(json, Vod[].class);
            if (arr != null) vods = new ArrayList<>(java.util.Arrays.asList(arr));
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.SilentCatch.on(e);
        }
        pager = findViewById(R.id.feedPager);
        adapter = new CardAdapter();
        pager.setAdapter(adapter);
        // D: 预加载相邻页，上下滑切不白屏
        pager.setOffscreenPageLimit(2);
        // 初始分类对象：从传入的 className 匹配
        if (!android.text.TextUtils.isEmpty(className)) {
            for (com.fongmi.android.tv.bean.Class c : classes) {
                if (c != null && className.equals(c.getTypeName())) { currentClass = c; break; }
            }
        }
        // C: 滑到倒数第 3 页自动加载下一页
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int pos) {
                maybeLoadMore(pos);
            }
        });
    }
    private void maybeLoadMore(int pos) {
        if (currentClass == null || loadingMore || noMore) return;
        if (pos < vods.size() - 3) return;
        loadNextPage();
    }
    private void loadNextPage() {
        loadingMore = true;
        final int page = currentPage + 1;
        com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
            final List<Vod> list = new ArrayList<>();
            try {
                java.util.HashMap<String, String> extend = new java.util.HashMap<>();
                if (currentClass.getFilters() != null) {
                    for (com.fongmi.android.tv.bean.Filter f : currentClass.getFilters()) {
                        if (f == null || f.getInit() == null) continue;
                        extend.put(f.getKey(), f.setSelected(f.getInit()));
                    }
                }
                java.util.concurrent.FutureTask<Result> task = new java.util.concurrent.FutureTask<>(
                        () -> SiteApi.categoryContent(siteKey, currentClass.getTypeId(), String.valueOf(page), true, extend));
                com.fongmi.android.tv.utils.Task.largeExecutor().execute(task);
                Result cat = task.get(8, java.util.concurrent.TimeUnit.SECONDS);
                if (cat != null && cat.getList() != null) {
                    for (Vod v : cat.getList()) {
                        if (v == null || android.text.TextUtils.isEmpty(v.getId())) continue;
                        if (indexOfVod(v.getId()) >= 0) continue;
                        list.add(v);
                    }
                }
            } catch (Throwable e) {
                com.fongmi.android.tv.utils.SilentCatch.on(e);
            }
            final List<Vod> got = list;
            App.post(() -> {
                loadingMore = false;
                if (got.isEmpty()) { noMore = true; return; }
                currentPage = page;
                int old = vods.size();
                vods.addAll(got);
                adapter.notifyItemRangeInserted(old, got.size());
            });
        });
    }
    private int indexOfVod(String id) {
        for (int i = 0; i < vods.size(); i++) {
            if (id.equals(vods.get(i).getId())) return i;
        }
        return -1;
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
                java.util.concurrent.FutureTask<Result> task = new java.util.concurrent.FutureTask<>(() -> SiteApi.homeContent(site));
                com.fongmi.android.tv.utils.Task.largeExecutor().execute(task);
                Result result = task.get(8, java.util.concurrent.TimeUnit.SECONDS);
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
                currentClass = null;
                currentPage = 1;
                loadingMore = false;
                noMore = false;
                vods = list;
                adapter.notifyDataSetChanged();
                pager.setCurrentItem(0, false);
            });
        });
    }

    private void showCategoryDialog() {
        if (classes == null || classes.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("该站点暂无其它分类");
            return;
        }
        List<SimpleChipDialog.Item> items = new ArrayList<>();
        final List<com.fongmi.android.tv.bean.Class> pickable = new ArrayList<>();
        for (com.fongmi.android.tv.bean.Class c : classes) {
            if (c == null || android.text.TextUtils.isEmpty(c.getTypeId())) continue;
            pickable.add(c);
            items.add(new SimpleChipDialog.Item(c.getTypeName(), c.getTypeName().equals(className)));
        }
        if (pickable.isEmpty()) { com.fongmi.android.tv.utils.Notify.show("该站点暂无其它分类"); return; }
        SimpleChipDialog.create()
                .setTitle("切换分类")
                .setItems(items)
                .setOnPick(i -> {
                    if (i < 0 || i >= pickable.size()) return;
                    com.fongmi.android.tv.bean.Class target = pickable.get(i);
                    if (target.getTypeName().equals(className)) return;
                    switchCategory(target);
                })
                .show(getSupportFragmentManager(), null);
    }

    private void switchCategory(com.fongmi.android.tv.bean.Class target) {
        com.fongmi.android.tv.utils.Notify.show("正在切换到 " + target.getTypeName() + "…");
        com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
            final List<Vod> list = new ArrayList<>();
            try {
                java.util.HashMap<String, String> extend = new java.util.HashMap<>();
                if (target.getFilters() != null) {
                    for (com.fongmi.android.tv.bean.Filter f : target.getFilters()) {
                        if (f == null || f.getInit() == null) continue;
                        extend.put(f.getKey(), f.setSelected(f.getInit()));
                    }
                }
                java.util.concurrent.FutureTask<Result> task = new java.util.concurrent.FutureTask<>(() -> SiteApi.categoryContent(siteKey, target.getTypeId(), "1", true, extend));
                com.fongmi.android.tv.utils.Task.largeExecutor().execute(task);
                Result cat = task.get(8, java.util.concurrent.TimeUnit.SECONDS);
                if (cat != null && cat.getList() != null) {
                    for (Vod v : cat.getList()) {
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
                    com.fongmi.android.tv.utils.Notify.show("该分类暂无内容");
                    return;
                }
                className = target.getTypeName();
                currentClass = target;
                currentPage = 1;
                loadingMore = false;
                noMore = false;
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
            // 简介：列表接口 content 可能为空，可靠来源是详情页请求；此处按需拉取并缓存
            final String vodId = v.getId();
            h.itemView.setTag(R.id.feedDesc, vodId); // 绑定标记，防止复用错位
            String desc = null;
            try { desc = v.getContent(); } catch (Throwable ignored) {}
            if (android.text.TextUtils.isEmpty(desc) && vodId != null && descCache.containsKey(vodId)) {
                desc = descCache.get(vodId); // 命中缓存（空串表示已请求但无简介）
            }
            final boolean hasDesc0 = !android.text.TextUtils.isEmpty(desc);
            h.desc.setText(hasDesc0 ? desc : "");
            h.desc.setVisibility(hasDesc0 ? View.VISIBLE : View.GONE);
            h.descChip.setVisibility(hasDesc0 ? View.VISIBLE : View.GONE);
            // 列表无简介且缓存未命中 → 后台请求详情页拿 vod_content
            if (!hasDesc0 && vodId != null && !descCache.containsKey(vodId)) {
                final String id = vodId;
                com.fongmi.android.tv.utils.Task.largeExecutor().execute(() -> {
                    String detailDesc = "";
                    try {
                        Result r = SiteApi.detailContent(siteKey, id);
                        if (r != null && r.getVod() != null) {
                            String c = r.getVod().getContent();
                            if (!android.text.TextUtils.isEmpty(c)) detailDesc = c.trim();
                        }
                    } catch (Throwable e) { com.fongmi.android.tv.utils.SilentCatch.on(e); }
                    descCache.put(id, detailDesc);
                    final String finalDesc = detailDesc;
                    App.post(() -> {
                        if (isFinishing()) return;
                        if (id.equals(h.itemView.getTag(R.id.feedDesc))) {
                            boolean hd = !android.text.TextUtils.isEmpty(finalDesc);
                            h.desc.setText(hd ? finalDesc : "");
                            h.desc.setVisibility(hd ? View.VISIBLE : View.GONE);
                            h.descChip.setVisibility(hd ? View.VISIBLE : View.GONE);
                        }
                    });
                });
            }
            // 站源名：显示当前源名，点击弹换源（换源功能合并进站源名）
            h.line.setText(siteName);
            h.line.setOnClickListener(x -> showSourceDialog());
            // 卡片胶囊文字超长时跑马灯滚动（marquee 需要 selected=true 才启动）
            enableMarquee(h.line);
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
            // 分类 chip：显示当前分类名，点击弹该站分类列表切换
            h.categoryChip.setText(android.text.TextUtils.isEmpty(className) ? "分类" : className);
            h.categoryChip.setOnClickListener(x -> showCategoryDialog());
            enableMarquee(h.categoryChip);
        }

        /** 让胶囊文字超长时跑马灯滚动：marquee 模式必须 selected=true 才启动。 */
        private static void enableMarquee(android.widget.TextView tv) {
            if (tv == null) return;
            tv.setSelected(true);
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
        TextView categoryChip;
        TextView sourceChip;

        CardHolder(View v) {
            super(v);
            cover = v.findViewById(R.id.feedCover);
            title = v.findViewById(R.id.feedTitle);
            desc = v.findViewById(R.id.feedDesc);
            descChip = v.findViewById(R.id.feedDescChip);
            line = v.findViewById(R.id.feedLine);
            categoryChip = v.findViewById(R.id.feedCategory);
            sourceChip = v.findViewById(R.id.feedSource);
        }
    }
}