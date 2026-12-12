package com.fongmi.android.tv.ui.lab;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.ui.dialog.ChipThemeHelper;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** GitHub 代理测速：列出全部代理及耗时，自动选最快，可手动选择/添加代理。 */
public class LabProxyTestDialog extends Dialog {

    private final Adapter adapter = new Adapter();
    private TextView summary;
    private EditText addInput;

    public LabProxyTestDialog(@NonNull Context context) {
        super(context, R.style.Theme_App_Lab_DayNight_Dialog);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        View root = LayoutInflater.from(new ContextThemeWrapper(getContext(), R.style.Theme_App_Lab_DayNight_Dialog))
                .inflate(R.layout.dialog_lab_proxy_test, null);
        setContentView(root);
        setTitle("GitHub 代理测速");

        // 背景跟随胶囊配色 + 圆角（与 WebHtvAlertDialogBuilder 一致）
        Window window = getWindow();
        Context ctx = getContext();
        if (window != null && ctx != null) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(16 * ctx.getResources().getDisplayMetrics().density);
            bg.setColor(ChipThemeHelper.cardColor(ctx));
            bg.setStroke(Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density)), ChipThemeHelper.cardStroke(ctx));
            window.setBackgroundDrawable(bg);
        }

        summary = root.findViewById(R.id.summary);
        addInput = root.findViewById(R.id.addInput);
        // 文字/控件色跟随实际弹窗底色明暗（浅底深字 / 深底白字），
        // 否则 DayNight 主题下的默认浅灰按钮字会与胶囊浅底同化、几乎看不见。
        {   Context c2 = getContext();
            int bg = ChipThemeHelper.cardColor(c2);
            boolean lightBg = (0.299 * android.graphics.Color.red(bg) + 0.587 * android.graphics.Color.green(bg) + 0.114 * android.graphics.Color.blue(bg)) > 150
                    && android.graphics.Color.alpha(bg) > 0x80;
            int txt = lightBg ? 0xFF1A1C1E : 0xFFFFFFFF;
            int txt2 = lightBg ? 0xFF3A3D44 : 0xFFD5D8E0;
            int btn = lightBg ? 0xFF2E5A88 : 0xFF8AB4F8;
            summary.setTextColor(txt);
            addInput.setTextColor(txt);
            addInput.setHintTextColor(txt2);
            Button bClose = root.findViewById(R.id.close);
            Button bTest = root.findViewById(R.id.test);
            Button bAdd = root.findViewById(R.id.add);
            if (bClose != null) bClose.setTextColor(btn);
            if (bTest != null) bTest.setTextColor(btn);
            if (bAdd != null) bAdd.setTextColor(btn);
        }
        RecyclerView recycler = root.findViewById(R.id.recycler);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        recycler.setAdapter(adapter);
        root.findViewById(R.id.test).setOnClickListener(v -> startTest());
        root.findViewById(R.id.close).setOnClickListener(v -> dismiss());
        root.findViewById(R.id.add).setOnClickListener(v -> addProxy());

        buildItems();
        adapter.notifyDataSetChanged();
        startTest(); // 打开即测速
    }

    /** 代理项：name=显示名，template=null 表示直连，template 含 {url}。 */
    private static class ProxyItem {
        String name;
        String template;
        boolean ok;
        int latency = -1;   // -1 未测/失败
        ProxyItem(String name, String template) { this.name = name; this.template = template; }
    }

    private void buildItems() {
        adapter.items.clear();
        for (Map.Entry<String, String> e : GitHubMirror.mirrors().entrySet()) {
            adapter.items.add(new ProxyItem(e.getKey(), e.getValue()));
        }
        // 自定义代理：格式 "名称|模板"
        for (String line : LabConfig.get().getCustomProxies()) {
            int p = line.indexOf('|');
            String name = p > 0 ? line.substring(0, p).trim() : line;
            String tpl = p > 0 ? line.substring(p + 1).trim() : line;
            adapter.items.add(new ProxyItem(name, tpl));
        }
        adapter.notifyDataSetChanged();
    }

    private void addProxy() {
        String text = addInput.getText() == null ? "" : addInput.getText().toString().trim();
        if (TextUtils.isEmpty(text)) { Toast.makeText(getContext(), "请输入 名称|模板", Toast.LENGTH_SHORT).show(); return; }
        int p = text.indexOf('|');
        String name = p > 0 ? text.substring(0, p).trim() : text;
        String tpl = p > 0 ? text.substring(p + 1).trim() : text;
        if (TextUtils.isEmpty(tpl) || !tpl.contains("{url}")) {
            Toast.makeText(getContext(), "模板需包含 {url}", Toast.LENGTH_SHORT).show(); return;
        }
        List<String> list = LabConfig.get().getCustomProxies();
        list.add(name + "|" + tpl);
        LabConfig.get().setCustomProxies(list);
        addInput.setText("");
        buildItems();
        Toast.makeText(getContext(), "已加入 " + name, Toast.LENGTH_SHORT).show();
    }

    private void startTest() {
        summary.setText("测速中 ...");
        for (ProxyItem r : adapter.items) { r.ok = false; r.latency = -1; }
        adapter.notifyDataSetChanged();
        new Thread(() -> {
            List<ProxyItem> items = new ArrayList<>(adapter.items);
            ExecutorService pool = Executors.newFixedThreadPool(Math.max(4, items.size()));
            CountDownLatch latch = new CountDownLatch(items.size());
            for (ProxyItem r : items) {
                pool.execute(() -> { try { measure(r); } finally { latch.countDown(); } });
            }
            try { latch.await(25, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            pool.shutdownNow();

            // 按耗时排序：成功的在前（快→慢），失败的在后
            final List<ProxyItem> sorted = new ArrayList<>(items);
            Collections.sort(sorted, (a, b) -> {
                if (a.ok != b.ok) return a.ok ? -1 : 1;
                if (a.ok && b.ok) return Integer.compare(a.latency, b.latency);
                return 0;
            });
            ProxyItem best = null;
            for (ProxyItem r : sorted) if (r.ok) { best = r; break; }
            final ProxyItem selected = best;
            if (selected != null) {
                String saved = selected.template == null ? "直连 (GitHub)" : selected.template;
                LabConfig.get().setGitHubMirror(saved);
                LabConfig.get().setGitHubMirrorResult("最快 " + selected.name + " " + selected.latency + "ms");
            }
            App.post(() -> {
                adapter.items.clear();
                adapter.items.addAll(sorted);
                adapter.selected = selected == null ? null : selected.name;
                adapter.notifyDataSetChanged();
                if (selected != null) summary.setText("已自动选择最快：" + selected.name + "（" + selected.latency + " ms）\n点击列表可手动切换");
                else summary.setText("全部代理不可用，请检查网络");
            });
        }, "proxy-test-all").start();
    }

    private void measure(ProxyItem r) {
        HttpURLConnection conn = null;
        long start = System.currentTimeMillis();
        try {
            String raw = GitHubMirror.RAW_ROOT + GitHubMirror.TEST_PATH;
            String url = r.template == null ? raw : r.template.replace("{url}", raw);
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(9000);
            conn.setReadTimeout(9000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "WebHTV-Lab");
            int code = conn.getResponseCode();
            if (code == 200) {
                try (InputStream in = new BufferedInputStream(conn.getInputStream())) { in.read(new byte[2048]); }
                r.ok = true;
                r.latency = (int) (System.currentTimeMillis() - start);
            } else {
                r.latency = (int) (System.currentTimeMillis() - start);
            }
        } catch (Throwable t) {
            r.latency = (int) (System.currentTimeMillis() - start);
            r.ok = false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private class Adapter extends RecyclerView.Adapter<VH> {
        final List<ProxyItem> items = new ArrayList<>();
        String selected;

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(new ContextThemeWrapper(parent.getContext(), R.style.Theme_App_Lab_DayNight_Dialog))
                    .inflate(R.layout.item_lab_proxy_test, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            ProxyItem r = items.get(pos);
            // 与弹窗其它文字同源：按弹窗实际底色明暗取色（浅底深字 / 深底白字），避免黑底黑字
            android.content.Context ic = h.itemView.getContext();
            int dlgBg = ChipThemeHelper.cardColor(ic);
            boolean light = (0.299 * android.graphics.Color.red(dlgBg) + 0.587 * android.graphics.Color.green(dlgBg) + 0.114 * android.graphics.Color.blue(dlgBg)) > 150
                    && android.graphics.Color.alpha(dlgBg) > 0x80;
            h.name.setTextColor(light ? 0xFF1A1C1E : 0xFFFFFFFF);
            h.name.setText(r.name);
            boolean isSel = r.name.equals(selected);
            // 状态色同样按弹窗背景明暗取值，避免深底上的暗绿/暗红被看成黑字
            int greenSel = light ? 0xFF2E7D32 : 0xFF81C784;
            int greenDim = light ? 0xFF5A7A4A : 0xFFA5D6A7;
            int red     = light ? 0xFFB00020 : 0xFFEF9A9A;
            if (r.ok) {
                h.status.setText(r.latency + " ms" + (isSel ? "  ✓使用" : ""));
                h.status.setTextColor(isSel ? greenSel : greenDim);
            } else {
                h.status.setText(r.latency >= 0 ? "失败 " + r.latency + " ms" : "不可用");
                h.status.setTextColor(red);
            }
            h.itemView.setOnClickListener(v -> {
                // 手动选择：即使失败也允许选（用户可能知道该代理配合其它设置可用）
                selected = r.name;
                String saved = r.template == null ? "直连 (GitHub)" : r.template;
                LabConfig.get().setGitHubMirror(saved);
                LabConfig.get().setGitHubMirrorResult("已选 " + r.name + (r.ok ? " " + r.latency + "ms" : ""));
                summary.setText("已手动选择：" + r.name + "\n点击「重新测速」可自动选最快");
                notifyDataSetChanged();
            });
        }

        @Override
        public int getItemCount() { return items.size(); }
    }

    private static class VH extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView status;
        VH(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.name);
            status = v.findViewById(R.id.status);
        }
    }
}