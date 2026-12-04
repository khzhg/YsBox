package com.fongmi.android.tv.utils;

import android.app.Activity;
import android.text.TextUtils;

import com.fongmi.android.tv.read.ReadingRouter;
import com.fongmi.android.tv.read.ReadingSession;

/**
 * 小说直达：与短剧同构。
 *
 * 短剧是「分类页点一下 → 立刻进播放器 → VideoActivity 后台 checkId 拉详情」。
 * 这里是「分类页点一下 → 立刻进阅读器 → NovelReaderActivity 后台 detailContent 拉详情」。
 * 用户看到的就是直接落到阅读页，没有详情页、没有中间占位页。
 *
 * 会话初始只带 pendingDetail + 源 key + vod id；
 * 阅读器 onCreate 后立即后台补全章节表，再渲染正文。
 */
public final class NovelDirectLauncher {

    private NovelDirectLauncher() {
    }

    public static void launch(Activity activity, String siteKey, String vodId, String vodName,
                              String vodPic) {
        if (activity == null || TextUtils.isEmpty(siteKey) || TextUtils.isEmpty(vodId)) return;
        ReadingSession s = new ReadingSession();
        s.kind = ReadingSession.Kind.NOVEL;
        s.siteKey = siteKey;
        s.bookTitle = TextUtils.isEmpty(vodName) ? "" : vodName;
        s.coverUrl = TextUtils.isEmpty(vodPic) ? "" : vodPic;
        s.sourceName = siteKey;
        s.pendingDetail = true;
        s.pendingSiteKey = siteKey;
        s.pendingVodId = vodId;
        ReadingRouter.openReading(activity, s);
    }
}
