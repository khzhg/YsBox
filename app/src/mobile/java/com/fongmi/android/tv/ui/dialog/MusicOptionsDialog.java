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

    /** 回调：选中项下标 */
    public interface Consumer {
        void accept(int index);
    }

    public static MusicOptionsDialog create(String title, List<String> options, int selected, Consumer onPick) {
        MusicOptionsDialog dialog = new MusicOptionsDialog();
        dialog.title = title;
        dialog.options = options;
        dialog.selected = selected;
        dialog.onPick = onPick;
        return dialog;
    }

    // 弹窗外观完全继承 BaseBottomSheetDialog：跟随全局弹窗风格（毛玻璃/白色/霓虹等）

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogMusicOptionsBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void initView() {
        binding.title.setText(title);
        binding.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.list.setAdapter(new RecyclerView.Adapter<Holder>() {
            @NonNull
            @Override
            public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new Holder(ItemMusicOptionBinding.inflate(getLayoutInflater(), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull Holder holder, int position) {
                holder.render(options.get(position), position == selected);
                holder.itemView.setOnClickListener(v -> {
                    if (onPick != null) onPick.accept(holder.getBindingAdapterPosition());
                    dismiss();
                });
            }

            @Override
            public int getItemCount() {
                return options == null ? 0 : options.size();
            }
        });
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
