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
import java.util.List;

/**
 * 音乐播放器选项选择面板：底部弹出，垂直列表，当前项蓝色高亮。
 * 用于倍速 / 音效 / 定时 的直观选择，替代循环点击。
 */
public class MusicOptionsDialog extends BaseBottomSheetDialog {
    private DialogMusicOptionsBinding binding;
    private String title;
    private List<String> options;
    private int selected;
    private Consumer onPick;
    private boolean searchable;
    /** 过滤后的显示项 -> 原始 options 下标映射 */
    private java.util.List<Integer> indexMap = new java.util.ArrayList<>();
    /** 回调：选中项下标 */
    public interface Consumer {
        void accept(int index);
    }
    public static MusicOptionsDialog create(String title, List<String> options, int selected, Consumer onPick) {
        return create(title, options, selected, onPick, false);
    }
    /** searchable=true 时显示搜索框（用于播放队列） */
    public static MusicOptionsDialog create(String title, List<String> options, int selected, Consumer onPick, boolean searchable) {
        MusicOptionsDialog dialog = new MusicOptionsDialog();
        dialog.title = title;
        dialog.options = options;
        dialog.selected = selected;
        dialog.onPick = onPick;
        dialog.searchable = searchable;
        return dialog;
    }

    // 弹窗外观完全继承 BaseBottomSheetDialog：跟随全局弹窗风格（毛玻璃/白色/霓虹等）

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogMusicOptionsBinding.inflate(getLayoutInflater());
    }

    private RecyclerView.Adapter<Holder> adapter;
    @Override
    protected void initView() {
        binding.title.setText(title);
        binding.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new RecyclerView.Adapter<Holder>() {
            @NonNull
            @Override
            public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new Holder(ItemMusicOptionBinding.inflate(getLayoutInflater(), parent, false));
            }
            @Override
            public void onBindViewHolder(@NonNull Holder holder, int position) {
                int original = indexMap.get(position);
                holder.render(options.get(original), original == selected);
                holder.itemView.setOnClickListener(v -> {
                    int p = holder.getBindingAdapterPosition();
                    if (p < 0 || p >= indexMap.size()) return;
                    if (onPick != null) onPick.accept(indexMap.get(p));
                    dismiss();
                });
            }
            @Override
            public int getItemCount() {
                return indexMap.size();
            }
        };
        binding.list.setAdapter(adapter);
        // 搜索框：仅队列场景启用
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
    /** 按关键字过滤，保留原始下标映射 */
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

    class Holder extends RecyclerView.ViewHolder {
        private final ItemMusicOptionBinding item;

        Holder(ItemMusicOptionBinding item) {
            super(item.getRoot());
            this.item = item;
        }

        void render(String text, boolean active) {
            item.text.setText(text);
            int accent = DialogThemeHelper.accent(requireContext());
            int normal = DialogThemeHelper.primaryText(requireContext());
            item.text.setTextColor(active ? accent : normal);
            item.text.setTextSize(active ? 16f : 15f);
            item.text.setTypeface(null, active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }
}
