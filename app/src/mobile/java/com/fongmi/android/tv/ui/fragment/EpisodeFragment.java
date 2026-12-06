package com.fongmi.android.tv.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.FragmentEpisodeBinding;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.base.ViewType;

import java.util.ArrayList;
import java.util.List;

public class EpisodeFragment extends BaseFragment implements EpisodeAdapter.OnClickListener {

    private FragmentEpisodeBinding mBinding;

    private int getSpanCount() {
        return getArguments().getInt("spanCount");
    }

    private ArrayList<Episode> getItems() {
        return getArguments().getParcelableArrayList("items");
    }

    public static EpisodeFragment newInstance(int spanCount, List<Episode> items) {
        Bundle args = new Bundle();
        args.putInt("spanCount", spanCount);
        args.putParcelableArrayList("items", new ArrayList<>(items));
        EpisodeFragment fragment = new EpisodeFragment();
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentEpisodeBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        setRecyclerView();
    }

    private void setRecyclerView() {
        EpisodeAdapter adapter;
        mBinding.recycler.setHasFixedSize(false);
        mBinding.recycler.setItemAnimator(null);
        // Flexbox 自动换行：胶囊宽度由文字长度自适应，一行放不下自动换到下一行
        com.google.android.flexbox.FlexboxLayoutManager lm =
                new com.google.android.flexbox.FlexboxLayoutManager(getContext(), com.google.android.flexbox.FlexDirection.ROW);
        lm.setFlexWrap(com.google.android.flexbox.FlexWrap.WRAP);
        // 胶囊按文字宽度自适应、自动换行、靠左排布：短名窄、长名宽，不强行铺满/拉伸。
        mBinding.recycler.setLayoutManager(lm);
        // 弹窗内胶囊：按文字宽度自适应（短名窄、长名宽），自动换行、靠左，不死拉铺满/不溢出
        adapter = new EpisodeAdapter(this, ViewType.GRID, getItems()).dialogMode().autoWidth();
        mBinding.recycler.setAdapter(adapter);
        mBinding.recycler.scrollToPosition(adapter.getPosition());
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onItemClick(Episode item) {
        Bundle result = new Bundle();
        result.putParcelable("episode", item);
        getParentFragmentManager().setFragmentResult("result", result);
    }
}
