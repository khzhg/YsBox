package com.fongmi.android.tv.ui.holder;

import androidx.annotation.NonNull;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.AdapterEpisodeHoriBinding;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.base.BaseEpisodeHolder;
import com.fongmi.android.tv.utils.ResUtil;

public class EpisodeHoriHolder extends BaseEpisodeHolder {

    private final EpisodeAdapter.OnClickListener listener;
    private final AdapterEpisodeHoriBinding binding;
    private final int maxWidth;

    public EpisodeHoriHolder(@NonNull AdapterEpisodeHoriBinding binding, EpisodeAdapter.OnClickListener listener) {
        super(binding.getRoot());
        this.binding = binding;
        this.listener = listener;
        this.maxWidth = ResUtil.getScreenWidth() - ResUtil.dp2px(32);
    }

    @Override
    public void initView(Episode item) {
        binding.text.setMaxWidth(maxWidth);
        com.fongmi.android.tv.ui.dialog.ChipThemeHelper.select(binding.text, item.isSelected());
        // 选集胶囊：超过 18 字显示开头 8 字 + … + 结尾 8 字（省略中间）
        String full = item.getDisplayName();
        binding.text.setText(com.fongmi.android.tv.utils.EpisodeTitleCompact.ellipsizeMiddle(full, 18, 8, 8));
        binding.text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        binding.text.setHorizontallyScrolling(false);
        binding.text.setOnClickListener(v -> listener.onItemClick(item));
    }
}
