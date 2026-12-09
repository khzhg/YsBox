package com.fongmi.android.tv.ui.custom;

import com.fongmi.android.tv.R;
import android.view.ViewGroup;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.fongmi.android.tv.ui.base.BaseFragment;

import java.util.function.IntFunction;

public class FragmentStateManager {

    private final ViewGroup container;
    private final FragmentManager fm;
    private final IntFunction<Fragment> factory;

    public FragmentStateManager(ViewGroup container, FragmentManager fm, IntFunction<Fragment> factory) {
        this.container = container;
        this.factory = factory;
        this.fm = fm;
    }

    public boolean change(int position) {
        String tag = getTag(position);
        Fragment fragment = fm.findFragmentByTag(tag);
        fragment = (fragment == null) ? factory.apply(position) : fragment;
        // 转场动画与个性功能页(Activity)统一：前进=右侧滑入/左侧滑出，返回=左侧滑入/右侧滑出。
        // 依据当前可见页的位置判断方向：目标 position 更大为前进，更小为返回。
        Fragment current = fm.getPrimaryNavigationFragment();
        int currentPos = -1;
        if (current != null) {
            for (int i = 0; i < 16; i++) {
                if (current == fm.findFragmentByTag(getTag(i))) { currentPos = i; break; }
            }
        }
        boolean forward = currentPos < 0 || position >= currentPos;
        FragmentTransaction ft = fm.beginTransaction();
        if (forward) {
            ft.setCustomAnimations(R.anim.nav_slide_in_right, R.anim.nav_slide_out_left);
        } else {
            ft.setCustomAnimations(R.anim.nav_slide_in_left, R.anim.nav_slide_out_right);
        }
        if (fm.findFragmentByTag(tag) == null) ft.add(container.getId(), fragment, tag);
        if (current != null && current != fragment) ft.hide(current);
        ft.show(fragment).setPrimaryNavigationFragment(fragment).setReorderingAllowed(true).commitAllowingStateLoss();
        // 同步执行挂起事务：保证 change() 返回后 isVisible()/getPrimaryNavigationFragment() 立即是新状态，
        // 否则 HomeActivity.change() 紧跟的 syncNavOverlay() 会读到旧页面导致底栏选中态错位。
        // commitNow() 会让自定义动画失效，不能用；commit + executePendingTransactions 是唯一兼容组合。
        fm.executePendingTransactions();
        return true;
    }

    private String getTag(int position) {
        return "android:switcher:" + position;
    }

    public BaseFragment getFragment(int position) {
        return (BaseFragment) fm.findFragmentByTag(getTag(position));
    }

    public boolean isVisible(int position) {
        Fragment fragment = getFragment(position);
        return fragment != null && fragment.isVisible();
    }

    public boolean canBack(int position) {
        BaseFragment fragment = getFragment(position);
        return fragment != null && fragment.canBack();
    }
}
