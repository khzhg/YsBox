package com.fongmi.android.tv.ui.lab;

import org.greenrobot.eventbus.EventBus;

/** 实验室环境（安装/启动）变化后通知详情页刷新。 */
public final class LabRefreshEvent {
    public final String itemName;

    private LabRefreshEvent(String itemName) { this.itemName = itemName; }

    public static void post(String itemName) {
        EventBus.getDefault().post(new LabRefreshEvent(itemName));
    }
}