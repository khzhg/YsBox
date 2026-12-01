package com.fongmi.quickjs.method;

import android.text.TextUtils;

import com.github.catvod.crawler.DebugBus;
import com.orhanobut.logger.Logger;
import com.whl.quickjs.wrapper.QuickJSContext;

/**
 * 源脚本 console.log / info / warn / error 的落地实现。
 *
 * <p>这是「控制台」这一栏唯一的数据来源。框架自身的通告（本地代理端口、
 * 载入成功、接口往返）都走 DebugBus.relaySystem / relayApi，不进这里——
 * 否则源作者自己打的调试行会被框架日志淹掉。</p>
 *
 * <p>完整内容进总线，截断交给面板层（收起/展开时分别处理），
 * 这样「展开全部」才能看到源脚本打印的完整 JSON / 完整链接。</p>
 */
public class Console implements QuickJSContext.Console {

    private static final String TAG = "quickjs";

    @Override
    public void log(String info) {
        Logger.t(TAG).d(info);
        relay(info);
    }

    @Override
    public void info(String info) {
        Logger.t(TAG).i(info);
        relay(info);
    }

    @Override
    public void warn(String info) {
        Logger.t(TAG).w(info);
        relay(info);
    }

    @Override
    public void error(String info) {
        Logger.t(TAG).e(info);
        relay(info);
    }

    /** 镜像到调试面板的「控制台」。tag 留空：源里看到的应该就是自己打的原文。 */
    private void relay(String info) {
        if (TextUtils.isEmpty(info)) return;
        try {
            // 只压换行，不截断：完整内容交给面板层（收起截断 / 展开全量）。
            DebugBus.relay("", info.replace('\n', ' ').replace('\r', ' '));
        } catch (Throwable ignored) {
            // 调试通道失败绝不能影响脚本执行
        }
    }
}
