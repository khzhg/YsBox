package com.fongmi.android.tv.ui.lab;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.fongmi.android.tv.R;

import java.util.ArrayList;
import java.util.List;

public final class LabPackageAdapter extends RecyclerView.Adapter<LabPackageAdapter.Holder> {

    public interface Listener {
        void onOpen(LabModels.Item item);

        void onLongPress(LabModels.Item item);

        default void onProxyTest() {}
    }

    /** 代理测速虚拟卡片的标识（放在 version 字段）。 */
    public static final String PROXY_TEST_TAG = "__proxy_test__";
    public static boolean isProxyTest(LabModels.Item item) {
        return item != null && PROXY_TEST_TAG.equals(item.version);
    }

    private final List<LabModels.Item> rows = new ArrayList<>();
    private final Listener listener;
    private final Context context;

    public LabPackageAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setRows(List<LabModels.Item> data) {
        rows.clear();
        rows.addAll(data);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.adapter_lab_package, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        LabModels.Item item = rows.get(position);
        holder.itemView.setBackground(com.fongmi.android.tv.utils.ChipUi.card(context, 12));
        holder.title.setTextColor(LabTheme.cardText(context));
        holder.info.setTextColor(LabTheme.cardTextDim(context));
        if (isProxyTest(item)) {
            bindProxyTest(holder);
            return;
        }
        holder.title.setText(item.name + " " + displayVersion(item));
        holder.info.setText(item.info == null ? "" : item.info);
        String icon = item.icon == null ? "" : item.icon;
        if (icon.isEmpty()) {
            holder.icon.setImageResource(R.drawable.ic_logo);
        } else {
            Glide.with(context).load(icon).placeholder(R.drawable.ic_logo).error(R.drawable.ic_logo).into(holder.icon);
        }
        holder.version.setText(displayVersion(item));
        holder.size.setVisibility(View.VISIBLE);
        holder.size.setText(size(item));
        boolean installed = LabEnv.installed(context, item);
        boolean running = running(item);
        String installedVersion = LabConfig.get().getInstalledVersion(item.name);
        boolean hasNew = installed && !installedVersion.isEmpty() && LabEnv.compareVersions(displayVersion(item), installedVersion) > 0;
        holder.newVersion.setVisibility(hasNew ? View.VISIBLE : View.GONE);
        if (!item.available) {
            holder.status.setText("未上线");
            holder.status.setBackgroundResource(R.drawable.shape_lab_unavailable);
        } else if (running) {
            holder.status.setText(R.string.lab_running);
            holder.status.setBackgroundResource(R.drawable.shape_lab_running_tag);
        } else if (installed) {
            holder.status.setText(R.string.lab_installed);
            holder.status.setBackgroundResource(R.drawable.shape_lab_installed);
        } else {
            holder.status.setText(R.string.lab_not_installed);
            holder.status.setBackgroundResource(R.drawable.shape_lab_not_installed);
        }
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onOpen(item);
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) listener.onLongPress(item);
            return true;
        });
    }

    /** 固定胶囊卡片：显示代理测速状态，点击测试所有代理自动选最快。 */
    private void bindProxyTest(Holder holder) {
        holder.title.setText("GitHub 代理测速");
        holder.info.setText("测试全部代理，自动选最快的用于下载");
        holder.icon.setImageResource(R.drawable.ic_action_help);
        holder.version.setText("");
        holder.size.setVisibility(View.GONE);
        holder.newVersion.setVisibility(View.GONE);
        String mirror = LabConfig.get().getGitHubMirror();
        String result = LabConfig.get().getGitHubMirrorResult();
        if (result != null && !result.isEmpty()) {
            holder.status.setText(result);
            holder.status.setBackgroundResource(R.drawable.shape_lab_running_tag);
        } else if (mirror != null && !mirror.isEmpty() && !"直连 (GitHub)".equals(mirror)) {
            holder.status.setText("代理: " + mirror);
            holder.status.setBackgroundResource(R.drawable.shape_lab_installed);
        } else {
            holder.status.setText("点击测速");
            holder.status.setBackgroundResource(R.drawable.shape_lab_not_installed);
        }
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onProxyTest();
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null) listener.onProxyTest();
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    private boolean running(LabModels.Item item) {
        if (item.commands == null) return false;
        for (LabModels.Command command : item.commands) {
            if (LabRunner.isRunning(item.name + "/" + command.id)) return true;
        }
        return false;
    }

    private String displayVersion(LabModels.Item item) {
        return LabEnv.displayVersion(item);
    }

    private String size(LabModels.Item item) {
        LabModels.Download download = LabEnv.findDownload(item);
        return download == null || download.size == null ? "" : download.size;
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView info;
        final TextView version;
        final TextView status;
        final TextView size;
        final TextView newVersion;
        final ImageView icon;

        Holder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.title);
            info = itemView.findViewById(R.id.info);
            version = itemView.findViewById(R.id.version);
            status = itemView.findViewById(R.id.status);
            size = itemView.findViewById(R.id.size);
            newVersion = itemView.findViewById(R.id.newVersion);
            icon = itemView.findViewById(R.id.icon);
        }
    }
}
