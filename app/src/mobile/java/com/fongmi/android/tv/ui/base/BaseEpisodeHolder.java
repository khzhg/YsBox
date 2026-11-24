package com.fongmi.android.tv.ui.base;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Episode;

public abstract class BaseEpisodeHolder extends RecyclerView.ViewHolder {

    public BaseEpisodeHolder(@NonNull View itemView) {
        super(itemView);
    }

    public abstract void initView(Episode item);

    /** 换源集数变化时由 Adapter 回调，允许 holder 刷新统一胶囊宽度（默认空实现）。 */
    public void applyChipWidth(int chipW) {}
}
