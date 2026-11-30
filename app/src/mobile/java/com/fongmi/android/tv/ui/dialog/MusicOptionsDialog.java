package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogMusicOptionsBinding;
import com.fongmi.android.tv.databinding.ItemMusicOptionBinding;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;

/**
 * 音乐播放器选项选择面板（BaseBottomSheetDialog，外观跟随全局弹窗风格）。
 * 两种模式：
 *  - 列表模式（默认）：倍速 / 音效 / 定时 / 歌词字号 等，垂直列表，当前项高亮；
 *  - 网格模式（createGrid）：播放队列，Flexbox 自适应胶囊（与选集弹窗同款）+ 搜索。
 */
public class MusicOptionsDialog extends BaseBottomSheetDialog {
    private DialogMusicOptionsBinding binding;
    private String title;
    private List<String> options;
    private int selected;
    private Consumer onPick;
    private boolean searchable;
    private boolean grid;   // true = 播放队列网格胶囊
    /** 过滤后的显示项 -> 原始 options 下标映射 */
    private java.util.List<Integer> indexMap = new java.util.ArrayList<>();
    /** 播放队列：与详情页选集同源的紧凑显示名（去掉公共前缀/后缀，只留差异部分） */
    private java.util.List<String> displayNames = new java.util.ArrayList<>();

    public interface Consumer { void accept(int index); }

    public static MusicOptionsDialog create(String title, List<String> options, int selected, Consumer onPick) {
        return create(title, options, selected, onPick, false);
    }
    public static MusicOptionsDialog create(String title, List<String> options, int selected, Consumer onPick, boolean searchable) {
        MusicOptionsDialog dialog = new MusicOptionsDialog();
        dialog.title = title;
        dialog.options = options;
        dialog.selected = selected;
        dialog.onPick = onPick;
        dialog.searchable = searchable;
        return dialog;
    }
    /** 播放队列：网格胶囊模式（Flexbox 自适应，与选集弹窗同款） */
    public static MusicOptionsDialog createGrid(String title, List<String> options, int selected, Consumer onPick) {
        MusicOptionsDialog dialog = create(title, options, selected, onPick, true);
        dialog.grid = true;
        return dialog;
    }

    @Override protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogMusicOptionsBinding.inflate(inflater, container, false);
    }

    /** BaseBottomSheetDialog 自适应高度，最高不超过屏幕 50% */
    @Override protected int getMaxHeight() {
        return (int) (ResUtil.getScreenHeight(requireContext()) * 0.5f);
    }

    /** 列表/网格胶囊背景由本类 applyStrokedChip 全权接管，跳过基类自动套壳以免描边被覆盖掉。 */
    @Override protected boolean skipAutoChipStyling() { return true; }

    private RecyclerView.Adapter<?> adapter;

    @Override protected void initView() {
        binding.title.setText(title);
        // 标题/搜索框文字跟随当前弹窗风格（深底白字 / 浅底深字），不再写死白色
        binding.title.setTextColor(DialogThemeHelper.primaryText(requireContext()));
        binding.search.setTextColor(DialogThemeHelper.primaryText(requireContext()));
        binding.search.setHintTextColor(DialogThemeHelper.secondaryText(requireContext()));
        if (grid) initGrid(); else initList();
        if (searchable) {
            binding.search.setVisibility(View.VISIBLE);
            binding.search.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void afterTextChanged(android.text.Editable s) { applyFilter(s == null ? "" : s.toString()); }
            });
        }
        applyFilter("");
    }

    private void initList() {
        binding.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new ListAdapter();
        binding.list.setAdapter(adapter);
    }

    /**
     * 播放队列歌名紧凑：与详情页选集「只留差异部分」同源，但门槛更低。
     * 1) 若所有名字都含书名号《》，取书名号内的歌名（"梁静茹 《情歌》" -> "情歌"）；
     * 2) 否则按公共前缀/后缀压缩（门槛 ≥2 字符，比 EpisodeTitleCompact 的 ≥6 宽松，
     *    因为 "梁静茹 《" 只有 5 字符，原逻辑判定不压缩导致胶囊通栏）；
     * 3) 压缩后为空/重复的项回退到原名。
     */
    private java.util.List<String> compactQueueNames(java.util.List<String> raw) {
        java.util.List<String> result = new java.util.ArrayList<>();
        if (raw == null || raw.isEmpty()) return result;
        // 情形1：全部含书名号，提取书名号内容
        boolean allBracket = true;
        for (String s : raw) if (s == null || s.indexOf('《') < 0 || s.indexOf('》') < 0) { allBracket = false; break; }
        if (allBracket) {
            for (String s : raw) {
                int a = s.indexOf('《') + 1, b = s.indexOf('》');
                String inner = (b > a) ? s.substring(a, b).trim() : s;
                result.add(inner.isEmpty() ? s : inner);
            }
            return result;
        }
        // 情形2：公共前缀/后缀压缩（门槛 2）
        String first = raw.get(0) == null ? "" : raw.get(0);
        int prefix = Integer.MAX_VALUE;
        for (String s : raw) {
            String v = s == null ? "" : s;
            int i = 0;
            while (i < prefix && i < v.length() && i < first.length() && first.charAt(i) == v.charAt(i)) i++;
            prefix = Math.min(prefix, i);
        }
        int suffix = Integer.MAX_VALUE;
        for (String s : raw) {
            String v = s == null ? "" : s;
            int i = 0;
            while (i < suffix - prefix && i < v.length() && i < first.length()
                    && first.charAt(first.length() - 1 - i) == v.charAt(v.length() - 1 - i)) i++;
            suffix = Math.min(suffix, i);
        }
        // 前缀要求去掉后仍有内容且长度≥2；后缀同理
        boolean usePrefix = prefix >= 2;
        boolean useSuffix = suffix >= 2;
        if (!usePrefix && !useSuffix) {
            for (String s : raw) result.add(s == null ? "" : s);
            return result;
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String s : raw) {
            String v = s == null ? "" : s;
            String cut = v;
            if (usePrefix && cut.length() > prefix) cut = cut.substring(prefix);
            if (useSuffix && cut.length() > suffix) cut = cut.substring(0, cut.length() - suffix);
            cut = cut.trim();
            if (cut.isEmpty() || seen.contains(cut)) cut = v; // 空或重复 -> 回退原名
            seen.add(cut);
            result.add(cut);
        }
        return result;
    }

    private void initGrid() {
        // 与详情页选集同源：先用 EpisodeTitleCompact 去掉公共前缀/后缀，只留差异部分。
        // 例如 "梁静茹《情歌》/《勇气》/《暖暖》" -> "情歌/勇气/暖暖"，
        // 这样最宽文字很短，胶囊不会被撑成通栏（详情页选集正是这么做到一行放多个的）。
        displayNames = compactQueueNames(options);
        com.google.android.flexbox.FlexboxLayoutManager lm =
                new com.google.android.flexbox.FlexboxLayoutManager(requireContext(),
                        com.google.android.flexbox.FlexDirection.ROW);
        lm.setFlexWrap(com.google.android.flexbox.FlexWrap.WRAP);
        binding.list.setLayoutManager(lm);
        adapter = new GridAdapter();
        binding.list.setAdapter(adapter);
    }

    /**
     * 列表/网格项胶囊：加明确的可见描边。
     * 原 applyChip 的描边色跟随 accent，某些主题下与面板底色接近，看起来「没有边框」；
     * 这里未选中态改用主文字色描边（深底白边/浅底黑边），选中态强调色实底，
     * 保证每一项的边界始终清晰。
     */
    private static void applyStrokedChip(android.widget.TextView v, boolean active) {
        android.content.Context ctx = v.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        int accent = DialogThemeHelper.accent(ctx);
        int surface = DialogThemeHelper.surfaceColor(ctx);
        int primary = DialogThemeHelper.primaryText(ctx);
        int radius = Math.round(8 * density);
        int strokeW = Math.max(1, Math.round(1.0f * density));

        android.graphics.drawable.GradientDrawable normal = new android.graphics.drawable.GradientDrawable();
        normal.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        normal.setCornerRadius(radius);
        normal.setColor(surface);
        normal.setStroke(strokeW, primary);

        android.graphics.drawable.GradientDrawable selected = new android.graphics.drawable.GradientDrawable();
        selected.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        selected.setCornerRadius(radius);
        selected.setColor(accent);
        selected.setStroke(strokeW, accent);

        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_activated}, selected);
        states.addState(new int[]{}, normal);
        v.setBackground(states);

        boolean accentLight = android.graphics.Color.red(accent) * 0.299
                + android.graphics.Color.green(accent) * 0.587
                + android.graphics.Color.blue(accent) * 0.114 > 160;
        v.setTextColor(active ? (accentLight ? 0xFF101216 : 0xFFFFFFFF) : primary);
        int px = Math.round(12 * density), py = Math.round(7 * density);
        v.setPadding(px, py, px, py);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    private void applyFilter(String query) {
        indexMap.clear();
        if (options != null) {
            String q = query.toLowerCase(java.util.Locale.US).trim();
            for (int i = 0; i < options.size(); i++) {
                String name = options.get(i) == null ? "" : options.get(i).toLowerCase(java.util.Locale.US);
                if (q.isEmpty() || name.contains(q)) indexMap.add(i);
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void pick(int position) {
        if (position < 0 || position >= indexMap.size()) return;
        if (onPick != null) onPick.accept(indexMap.get(position));
        dismiss();
    }

    private class ListAdapter extends RecyclerView.Adapter<ListHolder> {
        @NonNull @Override public ListHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ListHolder(ItemMusicOptionBinding.inflate(getLayoutInflater(), parent, false));
        }
        @Override public void onBindViewHolder(@NonNull ListHolder holder, int position) {
            int original = indexMap.get(position);
            holder.render(options.get(original), original == selected);
            holder.itemView.setOnClickListener(v -> pick(holder.getBindingAdapterPosition()));
        }
        @Override public int getItemCount() { return indexMap.size(); }
    }

    private class ListHolder extends RecyclerView.ViewHolder {
        private final ItemMusicOptionBinding item;
        ListHolder(ItemMusicOptionBinding item) { super(item.getRoot()); this.item = item; }
        void render(String text, boolean active) {
            item.text.setText(text);
            item.text.setActivated(active);
            applyStrokedChip(item.text, active);
            item.text.setMinimumWidth(0);
            item.text.setMaxWidth(Integer.MAX_VALUE);
        }
    }

    private class GridAdapter extends RecyclerView.Adapter<GridHolder> {
        /** 统一胶囊宽度(px)：与详情页选集 autoWidth 同规则 */
        private int uniformChipW = 0;
        /** 是否已按 list 真实测量宽度重算过（onCreate 时 list 尚未测量，先兜底，onBind 后补算） */
        private boolean remeasured = false;
        @NonNull @Override public GridHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(com.fongmi.android.tv.R.layout.adapter_episode_grid, parent, false);
            com.google.android.material.textview.MaterialTextView sample =
                    (com.google.android.material.textview.MaterialTextView) v.findViewById(com.fongmi.android.tv.R.id.text);
            BaseBottomSheetDialog.applyChip(sample);
            if (uniformChipW <= 0) uniformChipW = computeUniformChipW(sample);
            return new GridHolder(v);
        }
        /**
         * 完全照抄 EpisodeAdapter.computeUniformChipW 的规则（详情页选集同款）：
         *  1) 量出最长文字 ideal = maxText + 内边距；
         *  2) fit = 可用宽度 / (ideal + margin)；
         *  3) 放不满一行：宽度 = max(ideal, 高度*1.6)；
         *  4) 放得满：cols = min(6, fit)，cols>1 时少塞一个铺满，chipW = avail/cols - margin；
         *     一行只放得下 1 个就放 1 个占满整行。
         * 仅把 avail 从「屏幕宽度」换成「弹窗列表真实宽度」，避免超出弹窗边界。
         */
        private int computeUniformChipW(com.google.android.material.textview.MaterialTextView sample) {
            if (options == null || options.isEmpty() || sample == null) return 0;
            java.util.List<String> src = displayNames.isEmpty() ? options : displayNames;
            int padH = sample.getPaddingLeft() + sample.getPaddingRight();
            // ★ 用列表真实内容区宽度（dialog_music_options padding=20dp），未测量时兜底屏宽-40dp，
            //   避免用「屏宽-32dp」算出的一行总宽超出容器 8dp 导致右侧被裁、左右不对齐。
            int avail = ChipWidthHelper.availOf(binding.list, 40);
            return ChipWidthHelper.uniform(src, new android.text.TextPaint(sample.getPaint()), padH,
                    avail, ResUtil.dp2px(3) * 2, ResUtil.dp2px(48), 6, ResUtil.dp2px(44));
        }
        @Override public void onBindViewHolder(@NonNull GridHolder holder, int position) {
            // list 测量完成后按真实内容区宽度补算一次，修正 onCreate 时的兜底值，
            // 保证一行总宽 ≤ 容器宽度，左右严格对齐不溢出。
            if (!remeasured && binding.list.getWidth() > 0) {
                remeasured = true;
                int w = computeUniformChipW(holder.text);
                if (w > 0 && w != uniformChipW) {
                    uniformChipW = w;
                    // post 刷新，避免在 bind 内直接 notify 造成布局期间重入
                    binding.list.post(() -> adapter.notifyDataSetChanged());
                    return;
                }
            }
            if (uniformChipW <= 0) {
                int w = computeUniformChipW(holder.text);
                if (w > 0) uniformChipW = w;
            }
            int original = indexMap.get(position);
            String name = original < displayNames.size() ? displayNames.get(original) : options.get(original);
            holder.render(name, original == selected, uniformChipW);
            holder.itemView.setOnClickListener(v -> pick(holder.getBindingAdapterPosition()));
        }
        @Override public int getItemCount() { return indexMap.size(); }
    }

    private static class GridHolder extends RecyclerView.ViewHolder {
        final com.google.android.material.textview.MaterialTextView text;
        GridHolder(@NonNull View v) {
            super(v);
            text = (com.google.android.material.textview.MaterialTextView) v.findViewById(com.fongmi.android.tv.R.id.text);
        }
        void render(String name, boolean active, int chipW) {
            text.setText(name);
            text.setActivated(active);
            applyStrokedChip(text, active);
            text.setMinimumWidth(0);
            text.setMaxWidth(Integer.MAX_VALUE);
            int gap = ResUtil.dp2px(3);
            // 关键：Flexbox 参数必须设给 itemView（RecyclerView 直接子项）；
            // text 是 itemView 内部 FrameLayout 的子 View，必须用 FrameLayout.LayoutParams，
            // 否则 FrameLayout.onMeasure 强转会崩溃。与 EpisodeGridHolder 保持一致。
            com.google.android.flexbox.FlexboxLayoutManager.LayoutParams flp;
            if (chipW > 0) {
                // 等宽：所有胶囊同宽，左右严格对齐（与选集弹窗一致）
                flp = new com.google.android.flexbox.FlexboxLayoutManager.LayoutParams(
                        chipW, com.google.android.flexbox.FlexboxLayoutManager.LayoutParams.WRAP_CONTENT);
                flp.setFlexShrink(0);
                flp.setFlexGrow(0);
            } else {
                flp = new com.google.android.flexbox.FlexboxLayoutManager.LayoutParams(
                        com.google.android.flexbox.FlexboxLayoutManager.LayoutParams.WRAP_CONTENT,
                        com.google.android.flexbox.FlexboxLayoutManager.LayoutParams.WRAP_CONTENT);
                flp.setFlexShrink(0);
            }
            flp.setMargins(gap, gap, gap, gap);
            itemView.setLayoutParams(flp);
            text.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                    chipW > 0 ? android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                            : android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
        }
    }
}