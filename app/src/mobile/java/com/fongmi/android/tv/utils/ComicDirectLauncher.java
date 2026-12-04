package com.fongmi.android.tv.utils;

import android.app.Activity;
import android.text.TextUtils;

import com.fongmi.android.tv.read.ReadingSession;

/**
 * 漫画直达：与小说同构。
 *
 * 小说是「分类页点一下 → 立刻进阅读器 → NovelReaderActivity 后台 detailContent 拉详情」。
 * 这里是「分类页点一下 → 立刻进漫画阅读器 → ComicReaderActivity 后台拉章节图片」。
 * 用户看到的就是直接落到漫画阅读页，没有详情页、没有中间占位页。
 *
 * 注意：漫画阅读器需要 images/chapters，走 pending 模式由阅读器自己补全；
 * 这里只负责把一个"待补全"的会话交给阅读器。
 */
public final class ComicDirectLauncher {

    private ComicDirectLauncher() {
    }

    public static void launch(Activity activity, String siteKey, String vodId, String vodName,
                              String vodPic) {
        if (activity == null || TextUtils.isEmpty(siteKey) || TextUtils.isEmpty(vodId)) return;
        ReadingSession s = new ReadingSession();
        s.kind = ReadingSession.Kind.COMIC;
        s.siteKey = siteKey;
        s.sourceName = siteKey;
        s.ruleTitle = siteKey;
        s.bookTitle = TextUtils.isEmpty(vodName) ? "" : vodName;
        s.coverUrl = TextUtils.isEmpty(vodPic) ? "" : vodPic;
        // 与小说一致：标记待补全，由阅读器自己拉详情/章节图片
        s.pendingDetail = true;
        s.pendingSiteKey = siteKey;
        s.pendingVodId = vodId;
        com.fongmi.android.tv.ui.reader.ComicReaderActivity.start(activity, s, 0);
    }
}