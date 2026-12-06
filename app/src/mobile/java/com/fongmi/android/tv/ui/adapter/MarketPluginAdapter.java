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
/** 插件市场动态列表：展示 market.json 里的每个插件条目 */
public class MarketPluginAdapter extends RecyclerView.Adapter<MarketPluginAdapter.VH> {
    private final List<EnginePlugin.Item> items = new ArrayList<>();
    private final OnClick click;
    public interface OnClick { void onDownload(EnginePlugin.Item item, int position); }
    public MarketPluginAdapter(OnClick click) { this.click = click; }
    public void addAll(List<EnginePlugin.Item> list) { items.clear(); items.addAll(list); notifyDataSetChanged(); }
    public EnginePlugin.Item get(int pos) { return pos >= 0 && pos < items.size() ? items.get(pos) : null; }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int vt) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_market_plugin, parent, false);
        return new VH(v);
    }
    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        EnginePlugin.Item it = items.get(pos);
        h.name.setText(it.name == null ? it.id : it.name);
        String sub = (it.version == null ? "" : "v" + it.version);
        long size = it.size2 > 0 ? it.size2 : it.sizeBytes;
        if (size > 0) sub += " · " + formatSize(size);
        if (it.category != null && !it.category.isEmpty()) sub += " · " + it.category;
        h.sub.setText(sub);
        h.desc.setText(it.desc == null ? "" : it.desc);
        boolean downloaded = EnginePlugin.isMarketPluginDownloaded(h.itemView.getContext(), it.id);
        h.action.setText(downloaded ? "已下载" : "下载");
        h.action.setEnabled(!downloaded);
        h.progress.setVisibility(View.GONE);
        h.itemView.setOnClickListener(v -> click.onDownload(it, pos));
    }
    @Override public int getItemCount() { return items.size(); }
    static class VH extends RecyclerView.ViewHolder {
        TextView name, sub, desc; Button action; ProgressBar progress;
        VH(View v) {
            super(v);
            name = v.findViewById(R.id.mp_name);
            sub = v.findViewById(R.id.mp_sub);
            desc = v.findViewById(R.id.mp_desc);
            action = v.findViewById(R.id.mp_action);
            progress = v.findViewById(R.id.mp_progress);
        }
    }
    private static String formatSize(long b) {
        if (b < 1024) return b + "B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.1fKB", b / 1024f);
        return String.format(Locale.US, "%.1fMB", b / 1024f / 1024f);
    }
}
