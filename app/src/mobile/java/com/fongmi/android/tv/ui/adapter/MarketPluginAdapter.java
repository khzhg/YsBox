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
/** 插件市场动态列表：展示 market.json 的每个插件，按 category 分组，中文分类名 */
public class MarketPluginAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int TYPE_HEADER = 0, TYPE_ITEM = 1;
    public interface OnClick { void onDownload(EnginePlugin.Item item, int position); }
    private final List<Object> rows = new ArrayList<>();
    private final OnClick click;
    public MarketPluginAdapter(OnClick click) { this.click = click; }
    /** 按 category 分组：先插一个分类标题行，再插该分类的插件 */
    public void addAll(List<EnginePlugin.Item> list) {
        rows.clear();
        String last = null;
        for (EnginePlugin.Item it : list) {
            String cat = it.category == null ? "" : it.category;
            if (!cat.equals(last)) { rows.add(cat); last = cat; }
            rows.add(it);
        }
        notifyDataSetChanged();
    }
    @Override public int getItemViewType(int pos) { return rows.get(pos) instanceof String ? TYPE_HEADER : TYPE_ITEM; }
    @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int vt) {
        if (vt == TYPE_HEADER) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_market_header, parent, false);
            return new HV(v);
        }
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_market_plugin, parent, false);
        return new VH(v);
    }
    @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int pos) {
        if (holder instanceof HV) {
            ((HV) holder).text.setText(categoryName((String) rows.get(pos)));
            return;
        }
        VH h = (VH) holder;
        EnginePlugin.Item it = (EnginePlugin.Item) rows.get(pos);
        h.name.setText(it.name == null ? it.id : it.name);
        String sub = (it.version == null ? "" : "v" + it.version);
        long size = it.size2 > 0 ? it.size2 : it.sizeBytes;
        if (size > 0) sub += " · " + formatSize(size);
        if (it.type != null && !it.type.isEmpty()) sub += " · " + typeName(it.type);
        h.sub.setText(sub);
        h.desc.setText(it.desc == null ? "" : it.desc);
        boolean downloaded = EnginePlugin.isMarketPluginDownloaded(h.itemView.getContext(), it.id);
        h.action.setText(downloaded ? "已下载" : "下载");
        h.action.setEnabled(!downloaded);
        h.progress.setVisibility(View.GONE);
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
    /** 分类中文名：env→运行环境，app→应用/源包，lab 的 group 也映射 */
    static String categoryName(String c) {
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