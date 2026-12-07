package com.fongmi.android.tv.ui.adapter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.player.plugin.EnginePlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
/** 插件市场列表：按分类过滤 + 分组显示 + 中文分类名 + 下载进度 */
public class MarketPluginAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int TYPE_HEADER = 0, TYPE_ITEM = 1;
    public interface OnClick { void onDownload(EnginePlugin.Item item, int position); }
    private final List<Object> rows = new ArrayList<>();
    private final List<EnginePlugin.Item> all = new ArrayList<>();
    private final OnClick click;
    private String category = null; // null=全部
    private int downloadingPos = -1, progress = -1;
    public MarketPluginAdapter(OnClick click) { this.click = click; }
    public void setData(List<EnginePlugin.Item> data) { all.clear(); all.addAll(data); filter(category); }
    /** 按分类过滤（null/空=全部） */
    public void filter(String cat) {
        this.category = cat;
        rows.clear();
        String last = null;
        for (EnginePlugin.Item it : all) {
            String c = it.category == null ? "" : it.category;
            if (cat != null && !cat.isEmpty() && !c.equals(cat)) continue;
            if (cat == null || cat.isEmpty()) {
                if (!c.equals(last)) { rows.add(c); last = c; }
            }
            rows.add(it);
        }
        notifyDataSetChanged();
    }
    public void setProgress(int pos, int pct) {
        downloadingPos = pos; progress = pct;
        if (pos >= 0 && pos < rows.size()) notifyItemChanged(pos);
    }
    @Override public int getItemViewType(int pos) { return rows.get(pos) instanceof String ? TYPE_HEADER : TYPE_ITEM; }
    @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int vt) {
        if (vt == TYPE_HEADER) return new HV(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_market_header, parent, false));
        return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_market_plugin, parent, false));
    }
    @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int pos) {
        if (holder instanceof HV) { ((HV) holder).text.setText(categoryName((String) rows.get(pos))); return; }
        VH h = (VH) holder;
        // 卡片背景跟随软件胶囊背景设置
        h.itemView.setBackground(com.fongmi.android.tv.utils.ChipUi.card(h.itemView.getContext(), 14));
        EnginePlugin.Item it = (EnginePlugin.Item) rows.get(pos);
        h.name.setText(it.name == null ? it.id : it.name);
        String sub = (it.version == null ? "" : "v" + it.version);
        long size = it.size2 > 0 ? it.size2 : it.sizeBytes;
        if (size > 0) sub += " · " + formatSize(size);
        if (it.type != null && !it.type.isEmpty()) sub += " · " + typeName(it.type);
        int textMain = com.fongmi.android.tv.utils.ChipUi.text(h.itemView.getContext());
        int textDim = com.fongmi.android.tv.utils.ChipUi.textDim(h.itemView.getContext());
        h.name.setTextColor(textMain);
        h.sub.setTextColor(0xFFE8A33D);
        h.desc.setTextColor(textDim);
        h.sub.setText(sub);
        h.desc.setText(it.desc == null ? "" : it.desc);
        boolean downloaded = EnginePlugin.isMarketPluginDownloaded(h.itemView.getContext(), it.id);
        if (pos == downloadingPos && progress >= 0) {
            h.action.setText(progress + "%");
            h.action.setEnabled(false);
            h.progress.setVisibility(View.VISIBLE);
            h.progress.setProgress(progress);
        } else {
            h.action.setText(downloaded ? "已下载" : "下载");
            h.action.setEnabled(!downloaded);
            h.progress.setVisibility(View.GONE);
        }
        h.itemView.setOnClickListener(v -> click.onDownload(it, pos));
    }
    @Override public int getItemCount() { return rows.size(); }
    static class VH extends RecyclerView.ViewHolder {
        TextView name, sub, desc; Button action; ProgressBar progress;
        VH(View v) { super(v);
            name = v.findViewById(R.id.mp_name); sub = v.findViewById(R.id.mp_sub);
            desc = v.findViewById(R.id.mp_desc); action = v.findViewById(R.id.mp_action);
            progress = v.findViewById(R.id.mp_progress); }
    }
    static class HV extends RecyclerView.ViewHolder {
        TextView text;
        HV(View v) { super(v); text = v.findViewById(R.id.mh_text); }
    }
    public static String categoryName(String c) {
        if (c == null || c.isEmpty()) return "其他插件";
        switch (c) {
            case "env": return "运行环境";
            case "app": return "应用与源包";
            case "runtime": return "运行时环境";
            case "network": return "网络工具";
            case "tools": return "实用工具";
            case "ubuntu": return "Ubuntu 环境";
            default: return c;
        }
    }
    static String typeName(String t) {
        switch (t) {
            case "import": return "导入包";
            case "apk": return "APK";
            case "source": return "源包";
            case "server": return "服务";
            case "live": return "直播";
            case "lab": return "实验室环境";
            default: return t;
        }
    }
    private static String formatSize(long b) {
        if (b < 1024) return b + "B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.1fKB", b / 1024f);
        return String.format(Locale.US, "%.1fMB", b / 1024f / 1024f);
    }
}