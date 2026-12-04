package com.fongmi.android.tv.ui.reader;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.fongmi.android.tv.read.ReadingSession;

import org.json.JSONObject;

/**
 * 小说阅读器。
 *
 * 正文来源三层，按优先级：
 * <ol>
 *   <li>novel:// 载荷自带：地址形如 novel://{title,content,id,vodPlayUrl}，
 *       直接拆 JSON 渲染，一次网络请求都不发（对齐影视+ 的约定）。</li>
 *   <li>session.text 已带正文（判别层识别出的纯文本）。</li>
 *   <li>都没有 → 拿章节地址二次调 playerContent 现取。</li>
 * </ol>
 *
 * 排版要点：\n 是转义序列而非字面量，先反转义再按行切片，
 * 每段首行缩进两字，段间留白，避免「\n当……」这种字面量出现在正文里。
 */
public class NovelReaderActivity extends AppCompatActivity {

    private static final String EXTRA_ID = "session_id";
    private static final String SCHEME_NOVEL = "novel://";

    private static final int BG = 0xFFF5F2E8;
    private static final int TEXT = 0xFF333333;
    private static final int HEAD = 0xFF222222;
    private static final int HINT = 0xFF888888;
    private static final int LINK = 0xFF1565C0;
    private static final int ACCENT = 0xFF2F7CF6;

    /** 当前主题下的工具栏配色（羊皮纸/白纸/护眼绿/夜间）。 */
    private int chromeBg = 0xFFEDE3CB;
    private int chromeFg = 0xFF5B5344;
    private int cardBg = 0xFFDED2B4;
    /** 工具栏卡片按钮引用，切主题时统一刷新颜色。 */
    private final java.util.List<View> toolButtons = new java.util.ArrayList<>();

    /** 防重防抖：同一会话在短时间内被重复要求打开时，只入栈一次。
     *  根因：详情页 LiveData 粘性重放会把同一个播放结果推两次，
     *  若分流判断里 divertKey 取不到（url 为空），两次都会 startActivity，
     *  栈里叠两个阅读器 -> 按返回要两次才回详情页。 */
    private static volatile long sLastOpenAt = 0L;
    private static volatile String sLastOpenKey = "";

    public static void start(Activity activity, ReadingSession session, int startFraction) {
        if (session == null || activity == null || activity.isFinishing()) return;
        try {
            String key = (session.bookTitle == null ? "" : session.bookTitle)
                    + "|" + (session.sourceName == null ? "" : session.sourceName)
                    + "|" + (session.chapterUrl == null ? "" : session.chapterUrl);
            long now = System.currentTimeMillis();
            if (key.equals(sLastOpenKey) && now - sLastOpenAt < 1200L) {
                return; // 同一会话 1.2s 内重复打开：忽略第二次
            }
            sLastOpenKey = key;
            sLastOpenAt = now;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        session.startFraction = startFraction;
        String id = ReadingSession.put(session);
        Intent it = new Intent(activity, NovelReaderActivity.class);
        it.putExtra(EXTRA_ID, id);
        activity.startActivity(it);
    }

    private ReadingSession session;
    private ScrollView scroll;
    private LinearLayout content;
    /** 居中加载遮罩（“正在加载目录…”）；正文渲染完成即移除。 */
    private View loadingOverlay;
    /** 根布局，供加载遮罩挂载。 */
    private android.widget.FrameLayout rootView;
    /**
     * 章节正文缓存（进程级 LRU）：key=siteKey|flag|章节地址，value=正文。
     * 上一章/下一章来回翻、断网重进都能秒开；同时支撑后台预取下一章。
     */
    private static final java.util.LinkedHashMap<String, String> TEXT_CACHE =
            new java.util.LinkedHashMap<String, String>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 32;
                }
            };
    /** 预取防重：正在预取的章节地址集合。 */
    private static final java.util.Set<String> PREFETCHING = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private TextView titleBar;
    private TextView chapterBar;
    private TextView progressText;
    private SeekBar progressBar;
    private View topPanel;
    private View bottomPanel;
    private boolean suppressProgress;
    /** 当前章正文是否已解析完毕（防止重复请求） */
    private boolean loading;
    /** 正文字号（sp），调节后立即重排，不重拉数据 */
    private float fontSize = 17f;
    /** 夜间模式 */
    private boolean night;
    /** 当前章已解析的正文，调字号 / 切主题时复用 */
    private String renderedText = "";
    private String chapterHead = "";

    /** 翻页模式（true=左右分页，false=上下滚动） */
    /** 分页后的页段列表（每页一段文字） */
    private final java.util.List<String> pages = new java.util.ArrayList<>();
    /** 当前页下标 */
    private int pageIndex;
    /** 翻页模式下展示正文的 TextView */
    private TextView pageView;
    /** 屏幕尺寸（分页计算用） */
    private int viewW;
    private int viewH;
    /** 内容消费者：抬手切换上下栏 / 左右翻页 */
    private float downX;
    private float downY;
    private long downTime;
    /** 全屏深浸状态 */
    private boolean isFs;
    /** 翻页模式：0=上下滚动 1=左右滑动翻页 2=瞬切翻页 */
    private int pageMode = 1;
    /** 目录面板：内嵌在内容区，非弹窗 */
    private android.widget.FrameLayout tocPanel;
    private boolean showingToc;
    private androidx.recyclerview.widget.RecyclerView rvToc;
    private final java.util.List<Integer> tocShown = new java.util.ArrayList<>();
    private ChapterAdapter tocAdapter;
    private android.widget.EditText tocSearch;

    /** 是否翻页模式（非滚动）。 */
    private boolean pagedMode() {
        return pageMode != 0;
    }
    /** 自动翻页 */
    private boolean autoPlaying;
    private final android.os.Handler autoHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    /** 自动翻页间隔（毫秒） */
    private long autoIntervalMs = 20000L;
    /** 阅读设置持久化 */
    private android.content.SharedPreferences prefs;

    /** TTS 朗读 */
    private android.speech.tts.TextToSpeech tts;
    private boolean ttsReady;
    private boolean speaking;
    /** 朗读高亮：把正文按句切分，逐句朗读并高亮。 */
    private final java.util.List<String> ttsSentences = new java.util.ArrayList<>();
    private int ttsSentenceIndex = -1;
    private final android.os.Handler ttsHighlightHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) return;
        setIntent(intent);
        ReadingSession ns = ReadingSession.get(intent.getStringExtra(EXTRA_ID));
        if (ns != null && ns != session) {
            session = ns;
            // 用新会话重新加载正文（singleTop 复用实例时不会走 onCreate）
            if (session.pendingDetail) loadDetailInBackground();
            else loadChapter();
        }
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Android 14 预测式返回(enableOnBackInvokedCallback=true)下系统返回不再走
        // onBackPressed/onKeyDown，必须用 OnBackPressedDispatcher 才能拦截。
        // 与 BaseActivity 的处理方式一致，确保物理返回键/手势返回都经过这里。
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (showingToc) { toggleToc(false); return; }
                if (backToHomeIfDisabled()) return;
                finish();
            }
        });
        session = ReadingSession.get(getIntent().getStringExtra(EXTRA_ID));
        if (session == null) {
            Toast.makeText(this, "会话已失效", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        loadPrefs();
        buildUi();
        applyTheme(); // 用持久化的主题色初始化工具栏/弹窗配色
        // 默认全屏沉浸：阅读器本就是“沉浸阅读”场景，进来即隐藏系统栏
        isFs = true;
        com.fongmi.android.tv.utils.Util.hideSystemUI(this);
        applyPageMode();
        // 小说直达：会话标记 pendingDetail 时，先显示加载态，后台补全章节表后再渲染正文
        // （与短剧进播放器后台解析同构，用户看到的直接就是阅读页）
        if (session.pendingDetail) loadDetailInBackground();
        else loadChapter();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        rootView = root;
        root.setBackgroundColor(BG);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(26), dp(22), dp(28));
        scroll.addView(content);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 翻页容器：与滚动容器叠放，同一时刻只显示一个
        pageView = new TextView(this);
        pageView.setBackgroundColor(BG);
        pageView.setTextSize(fontSize);
        pageView.setTextColor(TEXT);
        pageView.setLineSpacing(dp(fontSize * 0.55f * lineSpacing), 1f);
        pageView.setPadding(dp(22), dp(30), dp(22), dp(28));
        pageView.setVisibility(View.GONE);
        root.addView(pageView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 顶部：书名 + 章节名（主题色，实体背景，不再透出正文）
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setBackgroundColor(chromeBg);
        top.setPadding(dp(16), dp(14), dp(16), dp(12));
        top.setElevation(dp(3));

        titleBar = new TextView(this);
        titleBar.setTextColor(chromeFg);
        titleBar.setTextSize(16);
        titleBar.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        titleBar.setSingleLine(true);
        titleBar.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(titleBar);

        chapterBar = new TextView(this);
        chapterBar.setTextColor(ACCENT);
        chapterBar.setTextSize(12);
        chapterBar.setPadding(0, dp(3), 0, 0);
        chapterBar.setSingleLine(true);
        chapterBar.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(chapterBar);

        topPanel = top;
        root.addView(top, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // 底部：进度条 + 5 列卡片工具（主题色，实体背景）
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(chromeBg);
        bottom.setPadding(dp(14), dp(10), dp(14), dp(12));
        bottom.setElevation(dp(3));

        LinearLayout progressRow = new LinearLayout(this);
        progressRow.setOrientation(LinearLayout.HORIZONTAL);
        progressRow.setGravity(Gravity.CENTER_VERTICAL);

        progressBar = new SeekBar(this);
        progressBar.setMax(100);
        progressBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser) jumpTo(p);
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                suppressProgress = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                suppressProgress = false;
            }
        });
        progressRow.addView(progressBar,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        progressText = new TextView(this);
        progressText.setTextColor(chromeFg);
        progressText.setTextSize(12);
        progressText.setPadding(dp(10), 0, 0, 0);
        progressText.setText("0%");
        progressRow.addView(progressText);
        bottom.addView(progressRow);

        // 底栏：第一行 4 个高频键，第二行 6 个常用功能
        String[] labels = {"上一章", "目录", "下一章", "设置",
                "字号", "主题", "翻页", "自动", "朗读", "书签"};
        int[] icons = {0x2039, 0x2630, 0x203A, 0x2699,
                0x41, 0x25D0, 0x27A1, 0x25B6, 0x266A, 0x2605};
        Runnable[] actions = {
                () -> switchChapter(-1),
                this::showChapters,
                () -> switchChapter(1),
                this::showSettingsSheet,
                () -> showFontSizePicker(dlgInk(), dlgSub()),
                this::cycleTheme,
                this::cyclePageMode,
                this::toggleAutoPage,
                this::toggleTts,
                this::toggleBookmark
        };
        for (int start = 0; start < labels.length; start += (start == 0 ? 4 : 6)) {
            int end = Math.min(start + (start == 0 ? 4 : 6), labels.length);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            if (start > 0) {
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = dp(2);
                row.setLayoutParams(rlp);
            }
            for (int i = start; i < end; i++) {
                final int idx = i;
                View card = getLayoutInflater().inflate(
                        com.fongmi.android.tv.R.layout.novel_tool_item, row, false);
                TextView icon = card.findViewById(com.fongmi.android.tv.R.id.tool_icon);
                TextView name = card.findViewById(com.fongmi.android.tv.R.id.tool_name);
                icon.setText(String.valueOf((char) icons[i]));
                name.setText(labels[i]);
                card.setBackgroundColor(cardBg);
                icon.setTextColor(chromeFg);
                name.setTextColor(chromeFg);
                card.setOnClickListener(v -> actions[idx].run());
                card.setTag(icon);
                if (!toolButtons.contains(card)) toolButtons.add(card);
                row.addView(card, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            bottom.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        bottomPanel = bottom;
        root.addView(bottom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        // 顶/底工具栏默认隐藏：正文全屏显示、底部不被工具栏遮挡；轻点屏幕才呼出（togglePanel）。
        topPanel.setVisibility(View.GONE);
        bottomPanel.setVisibility(View.GONE);

        scroll.getViewTreeObserver().addOnScrollChangedListener(this::onScroll);
        scroll.setOnTouchListener(this::onReaderTouch);
        pageView.setOnTouchListener(this::onReaderTouch);

        // 内容区尺寸就绪后才能精确分页
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int w = r - l, h = b - t;
            if (w == viewW && h == viewH) return;
            viewW = w;
            viewH = h;
            if (pagedMode() && !TextUtils.isEmpty(renderedText)) paginate();
        });

        // 目录面板：内嵌在内容区，覆盖在正文之上；默认隐藏
        buildTocOverlay(root);

        setContentView(root);
    }

    /** 字号增减，重排当前章（不重拉数据）。 */
    private void changeFontSize(int delta) {
        float next = fontSize + delta;
        if (next < 13f) next = 13f;
        if (next > 26f) next = 26f;
        if (next == fontSize) return;
        fontSize = next;
        if (!TextUtils.isEmpty(renderedText)) {
            int keep = progressBar == null ? 0 : progressBar.getProgress();
            renderText(renderedText);
            if (keep > 0) scroll.post(() -> jumpTo(keep));
        }
        Toast.makeText(this, "字号 " + (int) fontSize, Toast.LENGTH_SHORT).show();
    }

    /** 日间 / 夜间切换。 */
    private void toggleNight() {
        themeIndex = (themeIndex + 1) % 4;
        night = themeIndex == 3;
        applyTheme();
        if (!TextUtils.isEmpty(renderedText)) {
            int keep = progressBar == null ? 0 : progressBar.getProgress();
            renderText(renderedText);
            if (keep > 0) scroll.post(() -> jumpTo(keep));
        }
    }

    /** 内容区配色（夜间模式不刷白，地下室也能看）。 */
    private void applyTheme() {
        int bg;
        int fg;
        switch (themeIndex) {
            case 1 -> { bg = 0xFFFFFFFF; fg = 0xFF333333; }
            case 2 -> { bg = 0xFFCCE8CF; fg = 0xFF2F4F3F; }
            case 3 -> { bg = 0xFF1C1C1C; fg = 0xFFBFBFBF; }
            default -> { bg = BG; fg = TEXT; }
        }
        bgColor = bg;
        fgColor = fg;
        // 工具栏配色跟随正文主题：夜间深灰，其余用与正文协调的浅色
        switch (themeIndex) {
            case 1 -> { chromeBg = 0xFFF2F2F2; chromeFg = 0xFF444444; cardBg = 0xFFE2E2E2; }
            case 2 -> { chromeBg = 0xFFDCEBDD; chromeFg = 0xFF2F4F3F; cardBg = 0xFFC6DDC8; }
            case 3 -> { chromeBg = 0xFF262626; chromeFg = 0xFFC8C8C8; cardBg = 0xFF373737; }
            default -> { chromeBg = 0xFFEDE3CB; chromeFg = 0xFF5B5344; cardBg = 0xFFDED2B4; }
        }
        if (scroll != null) scroll.setBackgroundColor(bg);
        if (pageView != null) {
            pageView.setBackgroundColor(bg);
            pageView.setTextColor(fg);
        }
        View root = scroll == null ? null : (View) scroll.getParent();
        if (root != null) root.setBackgroundColor(bg);
        // 刷新顶部/底部栏与卡片
        if (topPanel != null) {
            topPanel.setBackgroundColor(chromeBg);
            if (titleBar != null) titleBar.setTextColor(chromeFg);
            if (chapterBar != null) chapterBar.setTextColor(ACCENT);
        }
        if (bottomPanel != null) {
            bottomPanel.setBackgroundColor(chromeBg);
            if (progressText != null) progressText.setTextColor(chromeFg);
        }
        for (View v : toolButtons) {
            View card = v.findViewById(com.fongmi.android.tv.R.id.tool_card);
            TextView icon = v.findViewById(com.fongmi.android.tv.R.id.tool_icon);
            TextView name = v.findViewById(com.fongmi.android.tv.R.id.tool_name);
            if (card != null) card.setBackgroundColor(cardBg);
            if (icon != null) icon.setTextColor(chromeFg);
            if (name != null) name.setTextColor(chromeFg);
        }
    }

    /**
     * 主题化弹窗构造器：走软件全局弹窗体系 DialogThemeHelper.builder，
     * 跟随用户在设置里选的弹窗风格（白霜/磨砂/ios/霓虹等），与软件其它弹窗完全一致。
     */
private androidx.appcompat.app.AlertDialog.Builder themeDialog() {
        return com.fongmi.android.tv.ui.dialog.DialogThemeHelper.builder(this);
    }

    private int dlgInk() { return com.fongmi.android.tv.ui.dialog.DialogThemeHelper.primaryText(this); }
    private int dlgSub() { return com.fongmi.android.tv.ui.dialog.DialogThemeHelper.secondaryText(this); }

    /** 快速轮换正文主题（羊皮纸→白纸→护眼绿→夜间），并保存。 */
    private void cycleTheme() {
        themeIndex = (themeIndex + 1) % 4;
        night = themeIndex == 3;
        applyTheme();
        if (!TextUtils.isEmpty(renderedText)) {
            int keep = progressBar == null ? 0 : progressBar.getProgress();
            renderText(renderedText);
            if (keep > 0 && !pagedMode()) scroll.post(() -> jumpTo(keep));
        }
        savePrefs();
    }

    /** 依据背景色明度返回可读的前景色（深底用白字，浅底用深字）。 */
    private static int contrastText(int bg) {
        int r = (bg >> 16) & 0xFF, g = (bg >> 8) & 0xFF, b = bg & 0xFF;
        double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
        return lum > 0.6 ? 0xFF1A1A1A : 0xFFFFFFFF;
    }

    /** 给已建好的对话框统一染色（列表项/输入框文字）。 */
    private void tintDialog(android.app.Dialog dlg) {
        try {
            android.graphics.drawable.Drawable bg = new android.graphics.drawable.GradientDrawable();
            ((android.graphics.drawable.GradientDrawable) bg).setColor(chromeBg);
            ((android.graphics.drawable.GradientDrawable) bg).setCornerRadius(dp(12));
            android.view.Window w = dlg.getWindow();
            if (w != null) w.setBackgroundDrawable(bg);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 行距循环：0.8 → 1.0 → 1.2 → … → 2.0 → 0.8 */
    private void cycleLineSpacing() {
        float next = lineSpacing + 0.2f;
        if (next > 2.0f) next = 0.8f;
        lineSpacing = Math.round(next * 10f) / 10f;
        savePrefs();
        if (!TextUtils.isEmpty(renderedText)) renderText(renderedText);
        Toast.makeText(this, "行距 " + String.format("%.1f", lineSpacing), Toast.LENGTH_SHORT).show();
    }

    /** 亮度调节：通过窗口亮度覆盖层实现。 */
    private void showBrightness() {
        android.widget.SeekBar sb = new android.widget.SeekBar(this);
        int cur;
        try {
            cur = (int) (getWindow().getAttributes().screenBrightness * 100);
            if (cur <= 0) cur = 70;
        } catch (Throwable e) {
            cur = 70;
        }
        sb.setMax(100);
        sb.setProgress(cur);
        final TextView label = new TextView(this);
        label.setText("亮度 " + cur + "%");
        label.setTextColor(chromeFg);
        label.setTextSize(14);
        label.setPadding(dp(20), dp(12), dp(20), 0);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(label);
        box.addView(sb, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.setPadding(0, 0, 0, dp(8));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                label.setText("亮度 " + p + "%");
                android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.screenBrightness = Math.max(0.05f, p / 100f);
                getWindow().setAttributes(lp);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        themeDialog().setTitle("亮度调节").setView(box)
                .setPositiveButton("完成", null).show();
    }

    /** 书签：按"章:页"存到 SharedPreferences，目录里不显示但可快速回跳。 */
    private void toggleBookmark() {
        try {
            String key = "bm_" + session.bookTitle + "_" + session.chapterIndex + "_" + pageIndex;
            boolean has = prefs.getBoolean(key, false);
            prefs.edit().putBoolean(key, !has).apply();
            Toast.makeText(this, has ? "已移除书签" : "已添加书签（第 " + (session.chapterIndex + 1) + " 章 第 " + (pageIndex + 1) + " 页）",
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable e) {
            Toast.makeText(this, "书签操作失败", Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== 翻页 / 全屏 ====================

    /** 轮换三种阅读模式：上下滚动 → 左右翻页 → 瞬切翻页 → 回到滚动。 */
    private void cyclePageMode() {
        pageMode = (pageMode + 1) % 3;
        applyPageMode();
        savePrefs();
    }

    /**
     * 「更多」菜单：把次要功能收纳进来，避免工具栏挤成一排小字。
     *
     * <p>工具栏只留高频操作（字号、主题、模式、自动、全屏），
     * 其余入口集中到这里，既清爽又便于继续加功能。</p>
     */
    private void showMoreMenu() {
        String[] items = {
                "翻页模式（滚动 / 左右 / 瞬切）",
                "全屏沉浸",
                "阅读设置（主题 / 行距）",
                "本章搜索",
                "朗读本页",
                "跳到指定章",
                "复制本章正文",
                "护眼提醒（每 30 分钟）",
                "回到本章开头",
                "返回书架"
        };
        themeDialog()
                .setTitle("更多")
                .setItems(items, (d, w) -> {
                    switch (w) {
                        case 0 -> showPageModePicker();
                        case 1 -> toggleFullscreen();
                        case 2 -> showReaderSettings();
                        case 3 -> showSearch();
                        case 4 -> toggleTts();
                        case 5 -> showJumpToChapter();
                        case 6 -> copyChapter();
                        case 7 -> toggleEyeCare();
                        case 8 -> {
                            pageIndex = 0;
                            if (pagedMode()) showPage();
                            else scroll.post(() -> scroll.scrollTo(0, 0));
                        }
                        case 9 -> finish();
                        default -> {
                        }
                    }
                })
                .show();
    }

    /** 跳到指定章号（长书按编号跳比翻目录快）。 */
    private void showJumpToChapter() {
        if (session.chapters == null || session.chapters.isEmpty()) {
            Toast.makeText(this, "无章节列表", Toast.LENGTH_SHORT).show();
            return;
        }
        android.widget.EditText input = new android.widget.EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 - " + session.chapters.size());
        input.setText(String.valueOf(session.chapterIndex + 1));
        themeDialog()
                .setTitle("跳到指定章")
                .setView(input)
                .setPositiveButton("跳转", (d, w) -> {
                    int n = 1;
                    try {
                        n = Integer.parseInt(input.getText().toString().trim());
                    } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    openChapter(Math.max(0, Math.min(n - 1, session.chapters.size() - 1)));
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 复制本章正文到剪贴板（存笔记 / 分享用）。 */
    private void copyChapter() {
        String text = unescape(renderedText);
        if (TextUtils.isEmpty(text)) {
            Toast.makeText(this, "本章无正文", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(
                    android.content.ClipData.newPlainText("novel", text));
            Toast.makeText(this, "已复制本章（" + text.length() + " 字）", Toast.LENGTH_SHORT).show();
        } catch (Throwable e) {
            Toast.makeText(this, "复制失败", Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== 护眼提醒 ====================

    private boolean eyeCare;
    private long lastEyeCareAt;
    private final android.os.Handler eyeHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable eyeTick = new Runnable() {
        @Override
        public void run() {
            if (!eyeCare || isFinishing()) return;
            com.fongmi.android.tv.utils.Notify.show("已经阅读 30 分钟，起来活动一下、看看远处吧 🌿");
            eyeHandler.postDelayed(this, 30 * 60 * 1000L);
        }
    };

    /** 护眼提醒：每 30 分钟提示一次远眺。 */
    private void toggleEyeCare() {
        eyeCare = !eyeCare;
        eyeHandler.removeCallbacks(eyeTick);
        if (eyeCare) {
            lastEyeCareAt = System.currentTimeMillis();
            eyeHandler.postDelayed(eyeTick, 30 * 60 * 1000L);
            Toast.makeText(this, "护眼提醒已开启（每 30 分钟）", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "护眼提醒已关闭", Toast.LENGTH_SHORT).show();
        }
        savePrefs();
    }

    /** 弹出模式选择（比轮换更直观，想直接跳到某个模式用这个）。 */
    private void showPageModePicker() {
        final String[] modes = {"上下滚动", "左右翻页", "瞬切翻页"};
        themeDialog()
                .setTitle("阅读模式")
                .setSingleChoiceItems(modes, pageMode, (d, w) -> {
                    pageMode = w;
                    applyPageMode();
                    savePrefs();
                    d.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 应用当前阅读模式（不改 pageMode 本身，供外部调用）。 */
    private void applyPageMode() {
        if (pageMode == 0) {
            pageView.setVisibility(View.GONE);
            scroll.setVisibility(View.VISIBLE);
            stopAuto();
            if (!pages.isEmpty() && pages.size() > 1) {
                int pct = (int) (pageIndex * 100f / Math.max(1, pages.size()));
                scroll.post(() -> jumpTo(pct));
            }
        } else {
            scroll.setVisibility(View.GONE);
            pageView.setVisibility(View.VISIBLE);
            paginate();
        }
        chapterBar.setText(chapterLabel());
    }

    // ==================== 自动翻页 ====================

    /** 自动翻页开关。开启后按间隔自动前进，到章末自动下一章。 */
    private void toggleAutoPage() {
        if (autoPlaying) {
            stopAuto();
            Toast.makeText(this, "已停止自动翻页", Toast.LENGTH_SHORT).show();
            return;
        }
        autoPlaying = true;
        scheduleAuto();
        Toast.makeText(this, "自动翻页 " + (autoIntervalMs / 1000) + " 秒", Toast.LENGTH_SHORT).show();
    }

    private void scheduleAuto() {
        autoHandler.removeCallbacksAndMessages(null);
        if (!autoPlaying) return;
        autoHandler.postDelayed(this::autoAdvance, autoIntervalMs);
    }

    private void stopAuto() {
        autoPlaying = false;
        autoHandler.removeCallbacksAndMessages(null);
    }

    /** 单次自动前进：翻页模式翻页，滚动模式按屏幕高度滚一屏。 */
    private void autoAdvance() {
        if (isFinishing() || isDestroyed()) {
            stopAuto();
            return;
        }
        if (pageMode == 0) {
            int step = Math.max(1, scroll.getHeight() - dp(60));
            int max = scroll.getChildAt(0) == null ? 0
                    : scroll.getChildAt(0).getHeight() - scroll.getHeight();
            if (scroll.getScrollY() + step >= max) {
                if (hasNextChapter()) switchChapter(1);
                else {
                    stopAuto();
                    Toast.makeText(this, "全书读完", Toast.LENGTH_SHORT).show();
                    return;
                }
            } else {
                scroll.smoothScrollBy(0, step);
            }
        } else {
            int next = pageIndex + 1;
            if (next >= pages.size()) {
                if (hasNextChapter()) {
                    switchChapter(1);
                } else {
                    stopAuto();
                    Toast.makeText(this, "全书读完", Toast.LENGTH_SHORT).show();
                    return;
                }
            } else {
                pageIndex = next;
                showPage();
            }
        }
        scheduleAuto();
    }

    private boolean hasNextChapter() {
        return session.chapters != null && session.chapterIndex < session.chapters.size() - 1;
    }

    /** 调自动翻页速度（秒）。 */
    private void showAutoSpeed() {
        final String[] labels = {"5 秒", "10 秒", "20 秒", "30 秒", "60 秒"};
        final long[] values = {5000, 10000, 20000, 30000, 60000};
        int checked = 2;
        for (int i = 0; i < values.length; i++) if (values[i] == autoIntervalMs) checked = i;
        themeDialog()
                .setTitle("自动翻页间隔")
                .setSingleChoiceItems(labels, checked, (d, w) -> {
                    autoIntervalMs = values[w];
                    savePrefs();
                    if (autoPlaying) scheduleAuto();
                    d.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ==================== TTS 朗读 ====================

    /** 朗读开关：把当前页正文按句切分，逐句朗读并高亮。 */
    private void toggleTts() {
        if (speaking) {
            stopTts();
            Toast.makeText(this, "已停止朗读", Toast.LENGTH_SHORT).show();
            return;
        }
        String text = pageMode == 0 ? renderedText
                : (pages.isEmpty() ? renderedText : pages.get(Math.min(pageIndex, pages.size() - 1)));
        if (TextUtils.isEmpty(text)) {
            Toast.makeText(this, "本页无正文", Toast.LENGTH_SHORT).show();
            return;
        }
        startTts(unescape(text));
    }

    /** 把正文按中文标点切成句子（保留标点），用于逐句高亮。 */
    private java.util.List<String> splitSentences(String text) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (text == null) return out;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            cur.append(c);
            if ("。！？!?；;…".indexOf(c) >= 0 || c == '\n') {
                String s = cur.toString().trim();
                if (!s.isEmpty()) out.add(s);
                cur.setLength(0);
            }
        }
        if (cur.length() > 0) {
            String s = cur.toString().trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private void startTts(String text) {
        ttsSentences.clear();
        ttsSentences.addAll(splitSentences(text));
        if (ttsSentences.isEmpty()) ttsSentences.add(text);
        ttsSentenceIndex = -1;
        try {
            if (tts == null) {
                tts = new android.speech.tts.TextToSpeech(this, status -> {
                    ttsReady = status == android.speech.tts.TextToSpeech.SUCCESS;
                    if (!ttsReady) {
                        Toast.makeText(this, "语音引擎不可用", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        tts.setLanguage(java.util.Locale.CHINESE);
                        tts.setSpeechRate(1.0f);
                        tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                            @Override public void onStart(String utteranceId) {
                                runOnUiThread(() -> {
                                    try {
                                        int idx = Integer.parseInt(utteranceId.replace("novel_sent_", ""));
                                        highlightSentence(idx);
                                    } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                                });
                            }
                            @Override public void onDone(String utteranceId) {
                                // 本句念完，推进下一句（延迟一点避免引擎忙）
                                ttsHighlightHandler.postDelayed(() -> {
                                    if (speaking) speakNextSentence();
                                }, 60);
                            }
                            @Override public void onError(String utteranceId) {
                                ttsHighlightHandler.postDelayed(() -> {
                                    if (speaking) speakNextSentence();
                                }, 60);
                            }
                        });
                    } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                });
                speakDelayed();
            } else {
                speaking = true;
                speakNextSentence();
            }
        } catch (Throwable e) {
            Toast.makeText(this, "朗读失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void speakDelayed() {
        ttsHighlightHandler.postDelayed(() -> {
            if (ttsReady) {
                speaking = true;
                speakNextSentence();
            } else speakDelayed();
        }, 300);
    }

    /** 朗读下一句；朗读完自动停止并清除高亮。 */
    private void speakNextSentence() {
        if (!speaking || tts == null) return;
        ttsSentenceIndex++;
        if (ttsSentenceIndex >= ttsSentences.size()) {
            stopTts();
            Toast.makeText(this, "朗读完毕", Toast.LENGTH_SHORT).show();
            return;
        }
        String sentence = ttsSentences.get(ttsSentenceIndex);
        android.os.Bundle params = new android.os.Bundle();
        params.putInt(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_MUSIC);
        try {
            tts.speak(sentence, android.speech.tts.TextToSpeech.QUEUE_FLUSH, params,
                    "novel_sent_" + ttsSentenceIndex);
        } catch (Throwable e) {
            speakNextSentence();
        }
    }

    /** 高亮当前句：先清旧高亮，再用 Spannable 给当前句上底色（滚动/翻页模式都支持）。 */
    private void highlightSentence(int idx) {
        if (idx < 0 || idx >= ttsSentences.size()) return;
        clearTtsHighlight(); // 先撤掉上一句的高亮，避免整篇堆积
        String target = ttsSentences.get(idx);
        if (pageMode == 0) {
            // 滚动模式：遍历 content 的段落 TextView，找到包含当前句的那段
            for (int i = 0; i < content.getChildCount(); i++) {
                View v = content.getChildAt(i);
                if (!(v instanceof TextView)) continue;
                TextView tv = (TextView) v;
                String t = tv.getText().toString();
                int at = t.indexOf(target);
                if (at >= 0) {
                    android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(t);
                    sb.setSpan(new android.text.style.BackgroundColorSpan(0x66FFD54F),
                            at, Math.min(at + target.length(), sb.length()),
                            android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    tv.setText(sb);
                    final TextView cur = tv;
                    scroll.post(() -> scroll.smoothScrollTo(0,
                            Math.max(0, cur.getTop() - scroll.getHeight() / 3)));
                    break;
                }
            }
        } else {
            // 翻页模式：在 pageView 里高亮当前句
            String pageText = pageView.getText().toString();
            int at = pageText.indexOf(target);
            if (at >= 0) {
                android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(pageText);
                sb.setSpan(new android.text.style.BackgroundColorSpan(0x66FFD54F),
                        at, Math.min(at + target.length(), sb.length()),
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                pageView.setText(sb);
            } else {
                // 当前句不在本页：翻到它所在页再高亮
                for (int p = 0; p < pages.size(); p++) {
                    int pos = pages.get(p).indexOf(target);
                    if (pos >= 0) {
                        pageIndex = p;
                        showPage();
                        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(pages.get(p));
                        sb.setSpan(new android.text.style.BackgroundColorSpan(0x66FFD54F),
                                pos, Math.min(pos + target.length(), sb.length()),
                                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                        pageView.setText(sb);
                        break;
                    }
                }
            }
        }
    }

    /** 清除朗读高亮（滚动段落 + 翻页 TextView）。 */
    private void clearTtsHighlight() {
        // 翻页模式：重新 setText 原始文本，去掉所有 span（TextView.setText 会重建 Spannable）
        if (pageView != null) {
            CharSequence pv = pageView.getText();
            if (pv instanceof android.text.Spanned) {
                String plain = pv.toString();
                pageView.setText(plain);
            }
        }
        if (pageMode == 0 && content != null) {
            for (int i = 0; i < content.getChildCount(); i++) {
                View v = content.getChildAt(i);
                if (!(v instanceof TextView)) continue;
                TextView tv = (TextView) v;
                CharSequence cs = tv.getText();
                if (cs instanceof android.text.Spanned) {
                    tv.setText(cs.toString());
                }
            }
        }
    }

    private void stopTts() {
        speaking = false;
        ttsSentenceIndex = -1;
        clearTtsHighlight();
        try {
            if (tts != null) tts.stop();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void releaseTts() {
        stopTts();
        try {
            if (tts != null) {
                tts.shutdown();
                tts = null;
                ttsReady = false;
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    // ==================== 全文搜索 ====================

    /** 在当前章正文里搜关键词，命中则跳到那一页。 */
    private void showSearch() {
        String text = unescape(renderedText);
        if (TextUtils.isEmpty(text)) {
            Toast.makeText(this, "本章无正文", Toast.LENGTH_SHORT).show();
            return;
        }
        android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("输入关键词");
        input.setSingleLine(true);
        themeDialog()
                .setTitle("章内搜索")
                .setView(input)
                .setPositiveButton("查找", (d, w) -> doSearch(input.getText().toString().trim()))
                .setNegativeButton("取消", null)
                .show();
    }

    /** 执行搜索：在页集里找首个命中页。 */
    private void doSearch(String kw) {
        if (TextUtils.isEmpty(kw)) return;
        if (pages.isEmpty()) {
            Toast.makeText(this, "请先切到翻页模式", Toast.LENGTH_SHORT).show();
            return;
        }
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).contains(kw)) {
                pageIndex = i;
                showPage();
                Toast.makeText(this, "第 " + (i + 1) + " 页命中", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        Toast.makeText(this, "本章未找到「" + kw + "」", Toast.LENGTH_SHORT).show();
    }

    // ==================== 阅读设置面板 ====================

    /** 背景主题：0 羊皮纸 1 白纸 2 护眼绿 3 夜间 */
    private int themeIndex;
    private int bgColor = 0xFFF5F2E8;
    private int fgColor = 0xFF333333;
    /** 行距倍数 */
    private float lineSpacing = 1f;

    /**
     * 风格2：底部设置抽屉（阅读 / 排版 / 高级 三页）。
     * 次要功能全部收进这里，底栏只留 4 个高频键。
     * 抽屉背景跟随主题：浅色磨砂 / 夜间深色玻璃，与软件自身 dialog 风格一致。
     */
    private void showSettingsSheet() {
        // 全部颜色跟随全局弹窗风格（白霜/磨砂/iOS/霓虹…），与软件其它弹窗一致
        int dlgInk = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.primaryText(this);
        int dlgSub = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.secondaryText(this);
        int dlgLine = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.divider(this);
        int chipOnBg = com.fongmi.android.tv.ui.dialog.DialogThemeHelper.accent(this);
        int segBg = (com.fongmi.android.tv.ui.dialog.DialogThemeHelper.secondaryText(this) & 0x00FFFFFF) | 0x1A000000;
        final android.app.Dialog[] dlgRef = new android.app.Dialog[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable sheetBg = new android.graphics.drawable.GradientDrawable();
        sheetBg.setColor(com.fongmi.android.tv.ui.dialog.DialogThemeHelper.surfaceColor(this));
        sheetBg.setCornerRadius(dp(20));
        sheetBg.setStroke(Math.max(1, dp(1)), com.fongmi.android.tv.ui.dialog.DialogThemeHelper.divider(this));
        box.setBackground(sheetBg);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, dp(18));

        // 拖拽把手
        View handle = new View(this);
        handle.setBackgroundColor(com.fongmi.android.tv.ui.dialog.DialogThemeHelper.divider(this));
        handle.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(4)));
        ((LinearLayout.LayoutParams) handle.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        ((LinearLayout.LayoutParams) handle.getLayoutParams()).topMargin = dp(6);
        ((LinearLayout.LayoutParams) handle.getLayoutParams()).bottomMargin = dp(14);
        box.addView(handle);

        TextView title = new TextView(this);
        title.setText("阅读设置");
        title.setTextSize(19);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(dlgInk);
        title.setPadding(0, 0, 0, dp(12));
        box.addView(title);

        // 分页标签：阅读 / 排版 / 高级
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackgroundColor(segBg);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        String[] tabs = {"阅读", "排版", "高级"};
        final android.widget.TextView[] tabViews = new android.widget.TextView[3];
        final LinearLayout[] pages = new LinearLayout[3];
        for (int t = 0; t < 3; t++) {
            final int ti = t;
            TextView tab = new TextView(this);
            tab.setText(tabs[t]);
            tab.setTextSize(13);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(0, dp(9), 0, dp(9));
            tabViews[t] = tab;
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            seg.addView(tab, tp);
        }
        box.addView(seg, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 三页容器
        for (int t = 0; t < 3; t++) {
            pages[t] = new LinearLayout(this);
            pages[t].setOrientation(LinearLayout.VERTICAL);
            pages[t].setPadding(0, dp(12), 0, dp(4));
            box.addView(pages[t], new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // ---- 页0：阅读 ----
        addSheetSwitch(pages[0], "自动翻页", autoPlaying, dlgInk, dlgLine, v -> toggleAutoPage());
        addSheetClick(pages[0], "自动间隔", autoIntervalMs / 1000 + " 秒", dlgInk, dlgSub, dlgLine, v -> showAutoSpeed());
        addSheetSwitch(pages[0], "护眼提醒", eyeCare, dlgInk, dlgLine, v -> toggleEyeCare());
        addSheetClick(pages[0], "朗读本章", speaking ? "正在朗读" : "关闭", dlgInk, dlgSub, dlgLine, v -> toggleTts());

        // ---- 页1：排版 ----
        addThemeChips(pages[1], dlgInk, dlgLine);
        addSheetClick(pages[1], "字号", (int) fontSize + " px", dlgInk, dlgSub, dlgLine, v -> showFontSizePicker(dlgInk, dlgSub));
        addSheetClick(pages[1], "行距", String.format("%.1f", lineSpacing), dlgInk, dlgSub, dlgLine, v -> cycleLineSpacing());
        addSheetClick(pages[1], "翻页模式", pageMode == 0 ? "上下滚动" : (pageMode == 1 ? "左右翻页" : "瞬切翻页"), dlgInk, dlgSub, dlgLine, v -> showPageModePicker());

        // ---- 页2：高级 ----
        addSheetClick(pages[2], "亮度调节", null, dlgInk, dlgSub, dlgLine, v -> showBrightness());
        addSheetClick(pages[2], "全屏沉浸", null, dlgInk, dlgSub, dlgLine, v -> toggleFullscreen());
        addSheetClick(pages[2], "跳到指定章", null, dlgInk, dlgSub, dlgLine, v -> showJumpToChapter());
        addSheetClick(pages[2], "章内搜索", null, dlgInk, dlgSub, dlgLine, v -> showSearch());
        addSheetClick(pages[2], "复制本章", null, dlgInk, dlgSub, dlgLine, v -> copyChapter());
        addSheetClick(pages[2], "书签", null, dlgInk, dlgSub, dlgLine, v -> toggleBookmark());
        addSheetClick(pages[2], "自动翻页", autoPlaying ? "开启中" : "关闭", dlgInk, dlgSub, dlgLine, v -> {
            toggleAutoPage();
            if (dlgRef[0] != null) dlgRef[0].dismiss();
        });
        addSheetClick(pages[2], "自动间隔", autoIntervalMs / 1000 + " 秒", dlgInk, dlgSub, dlgLine, v -> showAutoSpeed());
        addSheetClick(pages[2], "朗读本章", speaking ? "正在朗读" : "关闭", dlgInk, dlgSub, dlgLine, v -> {
            toggleTts();
            if (dlgRef[0] != null) dlgRef[0].dismiss();
        });
        addSheetSwitch(pages[2], "护眼提醒", eyeCare, dlgInk, dlgLine, v -> toggleEyeCare());
        addSheetClick(pages[2], "回到开头", null, dlgInk, dlgSub, dlgLine, v -> {
            pageIndex = 0;
            if (pagedMode()) showPage(); else scroll.post(() -> scroll.scrollTo(0, 0));
            if (dlgRef[0] != null) dlgRef[0].dismiss();
        });
        addSheetClick(pages[2], "更多菜单", null, dlgInk, dlgSub, dlgLine, v -> {
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            showMoreMenu();
        });
        addSheetClick(pages[2], "返回书架", null, dlgInk, dlgSub, dlgLine, v -> finish());

        // 页签切换
        final int[] cur = {1}; // 默认显示"排版"
        final android.graphics.drawable.Drawable[] tabBg = new android.graphics.drawable.Drawable[3];
        for (int t = 0; t < 3; t++) {
            final int ti = t;
            tabViews[t].setOnClickListener(v -> {
                cur[0] = ti;
                for (int k = 0; k < 3; k++) {
                    pages[k].setVisibility(k == ti ? View.VISIBLE : View.GONE);
                    tabViews[k].setBackgroundColor(k == ti ? chipOnBg : android.graphics.Color.TRANSPARENT);
                    tabViews[k].setTextColor(k == ti ? contrastText(chipOnBg) : dlgSub);
                    tabViews[k].setTypeface(k == ti ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
                }
            });
        }
        // 初始化选中态
        tabViews[1].performClick();

        // 底部抽屉：与软件筛选/选集弹窗一致，用 Material BottomSheetDialog。
        // 天然从屏幕底部弹出（自带滑动动画+拖拽关闭），内容超高时内部自动可滚动，
        // 不遮挡底部、不依赖自定义动画资源（图3）。
        final com.google.android.material.bottomsheet.BottomSheetDialog dlg =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this,
                        com.fongmi.android.tv.ui.dialog.DialogThemeHelper.getSheetOverlay());
        dlgRef[0] = dlg;
        // 内容（尤其“高级”页十几项）会超过屏幕高度，必须用 ScrollView 包住才能上下滑动。
        // BottomSheet 只有把可滚 View 作为 content 才会真正内部滚动。
        android.widget.ScrollView scrollWrap = new android.widget.ScrollView(this);
        scrollWrap.setFillViewport(false);
        scrollWrap.addView(box, new android.widget.ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // 避免和 BottomSheet 拖拽手势冲突：内容可滚到底后再由 sheet 接管下拉关闭
        scrollWrap.setNestedScrollingEnabled(true);
        dlg.setContentView(scrollWrap);
        dlg.setCanceledOnTouchOutside(true);
        dlg.setCancelable(true);
        try {
            dlg.setOnShowListener(d -> {
                try {
                    FrameLayout sheet = dlg.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                    if (sheet != null) {
                        // sheet 自带背景会盖住 box 的圆角卡片背景，置透明保留我们自己的卡片外观
                        sheet.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                        com.google.android.material.bottomsheet.BottomSheetBehavior<FrameLayout> b =
                                com.google.android.material.bottomsheet.BottomSheetBehavior.from(sheet);
                        b.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
                        b.setSkipCollapsed(true);
                    }
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            });
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        dlg.show();
    }

    /** 抽屉里的一行：带值的可点击项。 */
    private void addSheetClick(LinearLayout parent, String label, String value,
                               int ink, int sub, int line, View.OnClickListener click) {
        TextView row = new TextView(this);
        row.setText(value == null ? label : label + "    " + value);
        row.setTextSize(14);
        row.setTextColor(ink);
        row.setPadding(dp(4), dp(14), dp(4), dp(14));
        row.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(android.graphics.Color.TRANSPARENT);
        row.setOnClickListener(click);
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // 分隔线
        View div = new View(this);
        div.setBackgroundColor(line);
        parent.addView(div, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }

    /** 抽屉里的一行：开关项。 */
    private void addSheetSwitch(LinearLayout parent, String label, boolean on,
                                int ink, int line, View.OnClickListener click) {
        TextView row = new TextView(this);
        row.setText(label);
        row.setTextSize(14);
        row.setTextColor(ink);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(14), dp(4), dp(14));
        // 右侧开关图形用 unicode 表示，点击整行触发
        row.setText(on ? label + "    开 ●" : label + "    关 ○");
        row.setOnClickListener(click);
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        View div = new View(this);
        div.setBackgroundColor(line);
        parent.addView(div, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }

    /** 抽屉排版页：4 个主题色块。 */
    private void addThemeChips(LinearLayout parent, int ink, int line) {
        TextView lab = new TextView(this);
        lab.setText("背景主题");
        lab.setTextSize(13);
        lab.setTextColor(ink);
        parent.addView(lab);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(8), 0, dp(12));
        final int[] colors = {0xFFF5F2E8, 0xFFFFFFFF, 0xFFCCE8CF, 0xFF1C1C1C};
        String[] names = {"羊皮纸", "白纸", "护眼绿", "夜间"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            chip.setText(names[i]);
            chip.setTextSize(13);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(9), 0, dp(9));
            chip.setBackgroundColor(colors[i]);
            chip.setTextColor(i == 3 ? 0xFFDDDDDD : 0xFF333333);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                themeIndex = idx;
                night = idx == 3;
                applyTheme();
                if (!TextUtils.isEmpty(renderedText)) {
                    int keep = progressBar == null ? 0 : progressBar.getProgress();
                    renderText(renderedText);
                    if (keep > 0) scroll.post(() -> jumpTo(keep));
                }
                savePrefs();
            });
            row.addView(chip);
        }
        parent.addView(row);
    }

    /** 字号调节弹窗：滑动 SeekBar 连续调节（13~26sp），松手后按当前阅读进度重排。 */
    private void showFontSizePicker(int ink, int sub) {
        final float MIN = 13f, MAX = 26f;
        final float originalFont = fontSize; // 拖动实时生效，“取消”时恢复到原值
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(4));
        // 顶部：标题行 + 当前值（实时跟随滑动）
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        TextView t = new TextView(this);
        t.setText("正文字号");
        t.setTextSize(14);
        t.setTextColor(ink);
        final TextView val = new TextView(this);
        val.setText((int) fontSize + " sp");
        val.setTextSize(14);
        val.setTextColor(sub);
        val.setGravity(Gravity.END);
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(val, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(head);
        SeekBar sb = new SeekBar(this);
        sb.setMax((int) (MAX - MIN));
        sb.setProgress((int) (fontSize - MIN));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        box.addView(sb, slp);
        // 刻度提示：左小右大
        LinearLayout scale = new LinearLayout(this);
        scale.setOrientation(LinearLayout.HORIZONTAL);
        TextView sm = new TextView(this);
        sm.setText("小 " + (int) MIN);
        sm.setTextSize(11);
        sm.setTextColor(sub);
        TextView lg = new TextView(this);
        lg.setText((int) MAX + " 大");
        lg.setTextSize(11);
        lg.setTextColor(sub);
        lg.setGravity(Gravity.END);
        scale.addView(sm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        scale.addView(lg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(scale);
        // 预览样字：跟随滑动实时变大变小
        final TextView preview = new TextView(this);
        preview.setText("横竖撇捺 永字八法");
        preview.setTextSize(fontSize);
        preview.setTextColor(ink);
        preview.setGravity(Gravity.CENTER);
        preview.setSingleLine(true);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(14);
        box.addView(preview, plp);
        // 拖动实时生效：字号变化立即重排正文（保留阅读进度位置）
        final float[] lastApplied = {fontSize};
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int prog, boolean fromUser) {
                int sp = (int) MIN + prog;
                val.setText(sp + " sp");
                preview.setTextSize(sp);
                s.setContentDescription(sp + " sp");
                if (!fromUser) return;
                float next = MIN + prog;
                if (Math.abs(next - lastApplied[0]) < 0.1f) return;
                lastApplied[0] = next;
                if (Math.abs(next - fontSize) >= 0.1f) {
                    fontSize = next;
                    if (!TextUtils.isEmpty(renderedText)) {
                        int keep = progressBar == null ? 0 : progressBar.getProgress();
                        if (pagedMode()) {
                            // 翻页模式：重排后尽量保持同一进度
                            float frac = pageView == null || pages.isEmpty() ? -1
                                    : (pageIndex + (pageView.getScrollY() / Math.max(1, pageView.getHeight()))) / Math.max(1, pages.size());
                            renderText(renderedText);
                            if (frac > 0 && !pages.isEmpty()) {
                                int target = Math.max(0, Math.min(pages.size() - 1, (int) (frac * pages.size())));
                                pageIndex = target;
                                showPage();
                            }
                        } else {
                            // 滚动模式：保持原进度百分比（jumpTo 参数是 0-100，不能乘字号比例）
                            renderText(renderedText);
                            if (keep > 0) scroll.post(() -> jumpTo(keep));
                        }
                    }
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }
            @Override
            public void onStopTrackingTouch(SeekBar s) {
                // 实时重排已在 onProgressChanged 完成；此处不持久化，
                // 统一由「完成」savePrefs，「取消」恢复原值。
            }
        });
        // 字号面板改成底部抽屉（和筛选/阅读设置一样从底部弹出），
        // 拖动时上半屏正文可见，能真正看到“实时变化”。居中 AlertDialog 会挡住正文。
        final com.google.android.material.bottomsheet.BottomSheetDialog fontDlg =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this,
                        com.fongmi.android.tv.ui.dialog.DialogThemeHelper.getSheetOverlay());
        // 标题
        TextView title = new TextView(this);
        title.setText("字号");
        title.setTextSize(17);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(ink);
        title.setPadding(dp(20), dp(14), dp(20), dp(2));
        // 按钮行
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(dp(20), dp(8), dp(20), dp(16));
        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(15);
        cancel.setTextColor(sub);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(10), 0, dp(10));
        TextView ok = new TextView(this);
        ok.setText("完成");
        ok.setTextSize(15);
        ok.setTextColor(ink);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(0, dp(10), 0, dp(10));
        btns.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btns.addView(ok, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.addView(title);
        sheet.addView(box);
        sheet.addView(btns);
        fontDlg.setContentView(sheet);
        cancel.setOnClickListener(v -> {
            // 拖动已实时生效，取消必须恢复原字号
            if (Math.abs(fontSize - originalFont) >= 0.1f) {
                int keep = progressBar == null ? 0 : progressBar.getProgress();
                fontSize = originalFont;
                if (!TextUtils.isEmpty(renderedText)) {
                    renderText(renderedText);
                    if (keep > 0 && !pagedMode()) scroll.post(() -> jumpTo(keep));
                }
            }
            fontDlg.dismiss();
        });
        ok.setOnClickListener(v -> {
            savePrefs(); // 拖动已实时更新 fontSize，这里持久化即可
            fontDlg.dismiss();
        });
        fontDlg.setOnCancelListener(d -> {
            // 点外部/返回键关闭等同于取消
            if (Math.abs(fontSize - originalFont) >= 0.1f) {
                int keep = progressBar == null ? 0 : progressBar.getProgress();
                fontSize = originalFont;
                if (!TextUtils.isEmpty(renderedText)) {
                    renderText(renderedText);
                    if (keep > 0 && !pagedMode()) scroll.post(() -> jumpTo(keep));
                }
            }
        });
        fontDlg.show();
    }

    private void showReaderSettings() {
        final String[] themes = {"羊皮纸", "白纸", "护眼绿", "夜间"};
        final int[] bgColors = {0xFFF5F2E8, 0xFFFFFFFF, 0xFFCCE8CF, 0xFF1C1C1C};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(8));

        TextView t1 = new TextView(this);
        t1.setText("背景主题");
        t1.setTextSize(13);
        t1.setTextColor(chromeFg);
        box.addView(t1);

        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        themeRow.setPadding(0, dp(8), 0, dp(16));
        for (int i = 0; i < themes.length; i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            chip.setText(themes[i]);
            chip.setTextSize(14);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(9), 0, dp(9));
            chip.setTextColor(idx == 3 ? 0xFFDDDDDD : 0xFF333333);
            chip.setBackgroundColor(bgColors[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                themeIndex = idx;
                night = idx == 3;
                applyTheme();
                if (!TextUtils.isEmpty(renderedText)) {
                    int keep = progressBar == null ? 0 : progressBar.getProgress();
                    renderText(renderedText);
                    if (keep > 0) scroll.post(() -> jumpTo(keep));
                }
                savePrefs();
            });
            themeRow.addView(chip);
        }
        box.addView(themeRow);

        TextView t2 = new TextView(this);
        t2.setText("行距：" + String.format("%.1f", lineSpacing));
        t2.setTextSize(13);
        t2.setTextColor(chromeFg);
        box.addView(t2);

        SeekBar ls = new SeekBar(this);
        ls.setMax(20);
        ls.setProgress((int) ((lineSpacing - 0.8f) * 20f));
        ls.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int prog, boolean fromUser) {
                if (!fromUser) return;
                lineSpacing = 0.8f + prog / 20f;
                t2.setText("行距：" + String.format("%.1f", lineSpacing));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                savePrefs();
                if (!TextUtils.isEmpty(renderedText)) {
                    int keep = progressBar == null ? 0 : progressBar.getProgress();
                    renderText(renderedText);
                    if (keep > 0) scroll.post(() -> jumpTo(keep));
                }
            }
        });
        box.addView(ls);

        themeDialog()
                .setTitle("阅读设置")
                .setView(box)
                .setPositiveButton("完成", null)
                .show();
    }

    // ==================== 设置持久化 ====================

    private void loadPrefs() {
        try {
            prefs = getSharedPreferences("novel_reader", MODE_PRIVATE);
            fontSize = prefs.getFloat("font_size", 17f);
            night = prefs.getBoolean("night", false);
            pageMode = prefs.getInt("page_mode", 1);
            autoIntervalMs = prefs.getLong("auto_interval", 20000L);
            themeIndex = prefs.getInt("theme", 0);
            lineSpacing = prefs.getFloat("line_spacing", 1f);
            eyeCare = prefs.getBoolean("eye_care", false);
            night = themeIndex == 3;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void savePrefs() {
        try {
            if (prefs == null) prefs = getSharedPreferences("novel_reader", MODE_PRIVATE);
            prefs.edit()
                    .putFloat("font_size", fontSize)
                    .putBoolean("night", night)
                    .putInt("page_mode", pageMode)
                    .putLong("auto_interval", autoIntervalMs)
                    .putInt("theme", themeIndex)
                    .putFloat("line_spacing", lineSpacing)
                    .putBoolean("eye_care", eyeCare)
                    .apply();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 全屏沉浸：隐藏状态栏 / 导航栏，再点还原。 */
    private void toggleFullscreen() {
        if (isFs) {
            isFs = false;
            com.fongmi.android.tv.utils.Util.showSystemUI(this);
        } else {
            isFs = true;
            com.fongmi.android.tv.utils.Util.hideSystemUI(this);
        }
        if (pagedMode()) paginate();
    }

    /**
     * 把正文切成整页。
     * <p>
     * 做法：用与真实 TextView 完全相同的宽度、字号、行距建一个离屏 Paint，
     * 逐行测量已耗费高度，超过可视高度就断页。这比按字数估算准得多，
     * 中文混排、标点换行都不会算错。
     */
    private void paginate() {
        pages.clear();
        String text = unescape(renderedText);
        if (TextUtils.isEmpty(text)) {
            pageView.setText("");
            return;
        }
        int w = viewW > 0 ? viewW : getResources().getDisplayMetrics().widthPixels;
        int h = viewH > 0 ? viewH : getResources().getDisplayMetrics().heightPixels;
        int padL = dp(22), padR = dp(22), padT = dp(30), padB = dp(70);
        int usableW = Math.max(1, w - padL - padR);
        int usableH = Math.max(1, h - padT - padB);

        android.text.TextPaint paint = new android.text.TextPaint();
        paint.setTextSize(fontSize * getResources().getDisplayMetrics().scaledDensity);
        paint.setAntiAlias(true);
        int lineH = (int) (paint.descent() - paint.ascent() + dp(fontSize * 0.55f));
        int maxLines = Math.max(1, usableH / Math.max(1, lineH));

        // 先按段落切成“逻辑行”，再按宽度折行，最后按 maxLines 装页
        java.util.List<String> logicalLines = new java.util.ArrayList<>();
        // 章节标题作为第一行（showPage 里单独加大+居中）
        if (!TextUtils.isEmpty(chapterHead)) {
            logicalLines.add(chapterHead);
            logicalLines.add("");
        }
        for (String para : text.split("\n")) {
            String p = para == null ? "" : para.trim();
            if (p.isEmpty()) continue;
            logicalLines.add("\u3000\u3000" + p);
        }

        StringBuilder page = new StringBuilder();
        int linesInPage = 0;
        for (String line : logicalLines) {
            int wrapped = (int) Math.ceil(paint.measureText(line) / (float) usableW);
            wrapped = Math.max(1, wrapped);
            if (linesInPage + wrapped > maxLines && page.length() > 0) {
                pages.add(page.toString());
                page.setLength(0);
                linesInPage = 0;
            }
            if (wrapped > maxLines) {
                // 单段超长（极端情况）：硬切
                int start = 0;
                while (start < line.length()) {
                    int take = Math.min(line.length() - start, usableW);
                    String seg = line.substring(start, start + take);
                    pages.add(seg);
                    start += take;
                }
                linesInPage = 0;
                continue;
            }
            if (page.length() > 0) page.append('\n');
            page.append(line);
            linesInPage += wrapped;
        }
        if (page.length() > 0) pages.add(page.toString());
        if (pages.isEmpty()) pages.add("");

        pageIndex = Math.max(0, Math.min(pageIndex, pages.size() - 1));
        showPage();
    }

    private void showPage() {
        if (pages.isEmpty()) return;
        pageIndex = Math.max(0, Math.min(pageIndex, pages.size() - 1));
        // 同步字号/行距到显示 View：拖动字号时 paginate 会重算分页，
        // 但 pageView 字号若不同步，正文看起来就不变化（字号调节失效的根因）。
        pageView.setTextSize(fontSize);
        pageView.setLineSpacing(dp(fontSize * 0.55f * lineSpacing), 1f);
        String pageText = pages.get(pageIndex);
        // 第一页：章节标题行单独居中+加大字号
        if (pageIndex == 0 && !TextUtils.isEmpty(chapterHead) && pageText.startsWith(chapterHead)) {
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(pageText);
            int end = chapterHead.length();
            sb.setSpan(new android.text.style.RelativeSizeSpan(1.25f), 0, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new android.text.style.ForegroundColorSpan(themeIndex == 3 ? 0xFFDDDDDD : HEAD), 0, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new android.text.style.AlignmentSpan.Standard(android.text.Layout.Alignment.ALIGN_CENTER), 0, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            pageView.setText(sb);
        } else pageView.setText(pageText);
        progressBar.setProgress((int) ((pageIndex + 1) * 100f / pages.size()));
        progressText.setText((pageIndex + 1) + "/" + pages.size());
    }

    /** 翻页。越过首/末页时自动切章。 */
    private void turnPage(int delta) {
        if (!pagedMode()) return;
        int next = pageIndex + delta;
        if (next < 0) {
            if (session.chapters != null && session.chapterIndex > 0) {
                switchChapter(-1);
                // 跳到新章最后一页
                pageIndex = Math.max(0, pages.size() - 1);
                showPage();
            } else {
                Toast.makeText(this, "已是第一页", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (next >= pages.size()) {
            if (session.chapters != null && session.chapterIndex < session.chapters.size() - 1) {
                switchChapter(1);
            } else {
                Toast.makeText(this, "已是最后一页", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        pageIndex = next;
        showPage();
    }

    /**
     * 统一触摸分发：左右滑翻页，轻点呼出/隐藏上下栏。
     * 返回 true 消费事件，避免 ScrollView 自己再处理。
     */
    private boolean onReaderTouch(View v, android.view.MotionEvent e) {
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN -> {
                downX = e.getX();
                downY = e.getY();
                downTime = System.currentTimeMillis();
                return true;
            }
            case android.view.MotionEvent.ACTION_UP -> {
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                long dt = System.currentTimeMillis() - downTime;
                boolean isTap = Math.abs(dx) < dp(12) && Math.abs(dy) < dp(12) && dt < 300;
                if (isTap) {
                    togglePanel();
                    return true;
                }
                if (pagedMode()) {
                    // 上下左右滑动均可翻页：上滑/左滑→下一页，下滑/右滑→上一页
                    if (Math.abs(dx) > dp(50) && Math.abs(dx) > Math.abs(dy)) {
                        turnPage(dx < 0 ? 1 : -1);
                        return true;
                    }
                    if (Math.abs(dy) > dp(50) && Math.abs(dy) > Math.abs(dx)) {
                        turnPage(dy < 0 ? 1 : -1);
                        return true;
                    }
                } else if (Math.abs(dy) > dp(30)) {
                    // 滚动模式：默认上滑也翻下一页（不交给 ScrollView 慢慢滚）
                    if (Math.abs(dy) > dp(80) && dy < 0 && Math.abs(dy) > Math.abs(dx)) {
                        turnPageScrolled(1);
                        return true;
                    }
                    return false;
                }
                return true;
            }
            case android.view.MotionEvent.ACTION_MOVE -> {
                if (pagedMode()) return true;
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    /** 滚动模式下滑动翻一屏：delta=1 下一屏，-1 上一屏；到头自动切章。 */
    private void turnPageScrolled(int delta) {
        int step = Math.max(1, scroll.getHeight() - dp(60));
        int target = scroll.getScrollY() + delta * step;
        int max = scroll.getChildAt(0) == null ? 0
                : scroll.getChildAt(0).getHeight() - scroll.getHeight();
        if (target > max) {
            if (hasNextChapter()) switchChapter(1);
            else Toast.makeText(this, "全书读完", Toast.LENGTH_SHORT).show();
        } else if (target < 0) {
            if (session.chapters != null && session.chapterIndex > 0) switchChapter(-1);
            else Toast.makeText(this, "已是开头", Toast.LENGTH_SHORT).show();
        } else {
            scroll.smoothScrollTo(0, target);
        }
    }

    /** 点正文空白处收起/展开上下栏（沉浸阅读）。 */
    private void togglePanel() {
        boolean show = topPanel.getVisibility() != View.VISIBLE;
        topPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        bottomPanel.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void onScroll() {
        if (suppressProgress || progressBar == null || scroll == null) return;
        int h = scroll.getChildAt(0) == null ? 0 : scroll.getChildAt(0).getHeight();
        int max = h - scroll.getHeight();
        if (max <= 0) return;
        int p = (int) (scroll.getScrollY() * 100f / max);
        progressBar.setProgress(Math.max(0, Math.min(100, p)));
        progressText.setText(p + "%");
    }

    private void jumpTo(int percent) {
        int h = scroll.getChildAt(0) == null ? 0 : scroll.getChildAt(0).getHeight();
        int max = h - scroll.getHeight();
        if (max <= 0) return;
        scroll.scrollTo(0, (int) (max * percent / 100f));
        progressText.setText(percent + "%");
    }

    private TextView action(String text, View.OnClickListener l) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextColor(Color.WHITE);
        v.setTextSize(14);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(11), 0, dp(11));
        v.setOnClickListener(l);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return v;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ==================== 正文加载 ====================

    /**
     * 小说直达：进阅读器后再后台拉详情(SiteApi.detailContent)，把第一条线路转成章节表，
     * 然后走正常 loadChapter 渲染。与短剧进播放器后台解析同口径。
     */
    /** 在根布局中央盖一层加载提示（整屏居中，与顶部章节栏无关）。 */
    private void showCenteredLoading(String tip) {
        try {
            if (rootView == null) return;
            hideCenteredLoading();
            FrameLayout box = new FrameLayout(this);
            box.setBackgroundColor(BG);
            TextView tv = new TextView(this);
            tv.setText(tip);
            tv.setTextColor(HINT);
            tv.setTextSize(15);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER;
            box.addView(tv, lp);
            rootView.addView(box, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            loadingOverlay = box;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 移除居中加载遮罩。 */
    private void hideCenteredLoading() {
        try {
            if (loadingOverlay != null && rootView != null) {
                rootView.removeView(loadingOverlay);
            }
            loadingOverlay = null;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private void loadDetailInBackground() {
        // 真正居中：在根布局上盖一层居中的加载提示，正文渲染完成后再移除
        showCenteredLoading("正在加载目录…");
        titleBar.setText(session.bookTitle);
        chapterBar.setText("");
        com.fongmi.android.tv.utils.Task.execute(() -> {
            Throwable err = null;
            try {
                com.fongmi.android.tv.bean.Result result =
                        com.fongmi.android.tv.api.SiteApi.detailContent(session.pendingSiteKey, session.pendingVodId);
                com.fongmi.android.tv.bean.Vod vod = result == null ? null : result.getVod();
                java.util.List<com.fongmi.android.tv.bean.Flag> flags = vod == null ? null : vod.getFlags();
                com.fongmi.android.tv.bean.Flag active = null;
                if (flags != null) {
                    for (com.fongmi.android.tv.bean.Flag f : flags) {
                        if (f != null && f.getEpisodes() != null && !f.getEpisodes().isEmpty()) {
                            active = f;
                            break;
                        }
                    }
                }
                if (active != null && vod != null) {
                    java.util.List<ReadingSession.Chapter> chapters = new java.util.ArrayList<>();
                    for (com.fongmi.android.tv.bean.Episode ep : active.getEpisodes()) {
                        if (ep == null) continue;
                        chapters.add(new ReadingSession.Chapter(ep.getName(), ep.getUrl()));
                    }
                    if (!chapters.isEmpty()) {
                        session.chapters = chapters;
                        session.chapterIndex = 0;
                        session.chapterUrl = chapters.get(0).url;
                        session.playFlag = active.getFlag() == null ? "" : active.getFlag();
                        session.detailId = vod.getId() == null ? "" : vod.getId();
                        session.siteKey = session.pendingSiteKey;
                        if (!android.text.TextUtils.isEmpty(vod.getName())) session.bookTitle = vod.getName();
                        if (!android.text.TextUtils.isEmpty(vod.getPic())) session.coverUrl = vod.getPic();
                        session.pendingDetail = false;
                    }
                }
            } catch (Throwable e) {
                err = e;
            }
            final Throwable finalErr = err;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (session.pendingDetail) {
                    showTip("加载目录失败" + (finalErr == null ? "" : "：" + finalErr.getMessage()), true);
                    return;
                }
                loadChapter();
            });
        });
    }

    private void loadChapter() {
        loading = false;
        ReadingSession.Chapter ch = session.currentChapter();
        chapterHead = ch != null && !TextUtils.isEmpty(ch.name) ? ch.name.trim() : "";
        titleBar.setText(session.bookTitle);
        chapterBar.setText(chapterLabel());

        // ① novel:// 载荷自带正文（最常见路径，零请求）
        String inline = parseNovelPayload(session.chapterUrl);
        if (!TextUtils.isEmpty(inline)) {
            renderText(inline);
            saveProgress();
            prefetchNext();
            return;
        }
        // ② 判别层已给正文
        String text = session.text == null ? "" : session.text;
        if (!TextUtils.isEmpty(text)) {
            renderText(text);
            saveProgress();
            prefetchNext();
            return;
        }
        // ②缓存兜底（直达场景首章/重进）：requestChapterText 内部会先查缓存
        // ③ 两种都没有，按章节地址现取
        requestChapterText();
    }

    /**
     * 解析 novel:// 载荷。
     * <p>
     * 约定与影视+ 一致：novel:// 后面跟 JSON {id,title,content,vodPlayUrl}。
     * content 非空直接用；为空但有 vodPlayUrl 时，地址退回二次请求路径。
     *
     * @return 正文；无法解析返回空串
     */
    private String parseNovelPayload(String url) {
        if (TextUtils.isEmpty(url)) return "";
        String u = url.trim();
        if (!u.startsWith(SCHEME_NOVEL)) return "";

        String json = u.substring(SCHEME_NOVEL.length()).trim();
        if (json.isEmpty()) return "";

        try {
            JSONObject o = new JSONObject(json);
            String content = o.optString("content", "");
            String title = o.optString("title", "");

            // 章名优先用载荷里的 title（数据源最准），回写后顶部栏会跟着变
            if (!TextUtils.isEmpty(title)) {
                session.chapterTitleOverride = title;
            }
            if (!TextUtils.isEmpty(content)) return content;

            // content 为空：拿 vodPlayUrl 走二次请求
            String playUrl = o.optString("vodPlayUrl", "");
            String id = o.optString("id", "");
            if (!TextUtils.isEmpty(playUrl)) {
                session.chapterUrl = playUrl;
            } else if (!TextUtils.isEmpty(id)) {
                session.chapterUrl = id;
            }
            return "";
        } catch (Throwable e) {
            // 不是 JSON（有的源直接把正文塞在 novel:// 后面）→ 当纯文本
            return json;
        }
    }

    /** 转义序列还原：把字面量反斜杠n 变成真换行。 */
    private static String unescape(String s) {
        if (s == null || s.isEmpty()) return "";
        if (s.indexOf("\\n") < 0 && s.indexOf("\\r") < 0 && s.indexOf("\\u") < 0) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == 0x5C && i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                if (n == 'n' || n == 'r') { sb.append('\n'); i++; }
                else if (n == 't') { sb.append(' '); i++; }
                else if (n == '"') { sb.append('"'); i++; }
                else if (n == 0x5C) { sb.append((char) 0x5C); i++; }
                else if (n == 'u') {
                    if (i + 5 < s.length()) {
                        try {
                            sb.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
                            i += 5;
                        } catch (Throwable ignored) {
                            sb.append(c);
                        }
                    } else {
                        sb.append(c);
                    }
                } else {
                    sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 渲染正文。转义还原 → 按行切 → 每段缩进两字。 */
    private void renderText(String raw) {
        // 正文已到：先撤掉居中加载遮罩，避免遮罩继续盖住正文
        hideCenteredLoading();
        pageIndex = 0;
        renderedText = raw == null ? "" : raw;
        if (pagedMode()) {
            paginate();
            return;
        }
        renderScrollText(raw);
    }

    /** 只渲染滚动模式的多段 TextView。 */
    private void renderScrollText(String raw) {
        content.removeAllViews();
        chapterBar.setText(chapterLabel());
        progressBar.setProgress(0);
        progressText.setText("0%");

        String text = unescape(renderedText);

        // 章节标题：独立居中大字
        if (!TextUtils.isEmpty(chapterHead)) {
            TextView h = new TextView(this);
            h.setText(chapterHead);
            h.setTextColor(themeIndex == 3 ? 0xFFDDDDDD : HEAD);
            h.setTextSize(fontSize + 4f);
            h.setGravity(Gravity.CENTER);
            h.setPadding(0, 0, 0, dp(18));
            content.addView(h);
        }

        int added = 0;
        for (String para : text.split("\n")) {
            String p = para == null ? "" : para.trim();
            if (p.isEmpty()) continue;
            TextView tv = new TextView(this);
            // 首行缩进两字：中文排版惯例，视觉上与影视+ 对齐
            tv.setText("\u3000\u3000" + p);
            tv.setTextColor(fgColor);
            tv.setTextSize(fontSize);
            tv.setLineSpacing(dp(fontSize * 0.55f * lineSpacing), 1f);
            tv.setPadding(0, 0, 0, dp(13));
            content.addView(tv);
            added++;
        }

        if (added == 0) {
            TextView tv = new TextView(this);
            tv.setText("本章无正文内容");
            tv.setTextColor(HINT);
            tv.setTextSize(15);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, dp(40), 0, 0);
            content.addView(tv);
        }

        scroll.post(() -> {
            scroll.scrollTo(0, 0);
            if (session.startFraction > 0) jumpTo(session.startFraction);
        });
    }

    private void showTip(String tip, boolean retryable) {
        content.removeAllViews();
        if (!retryable) {
            showCenteredLoading(tip);
            return;
        }
        // 需重试的提示：居中遮罩 + 重试按钮
        try {
            if (rootView == null) return;
            hideCenteredLoading();
            FrameLayout box = new FrameLayout(this);
            box.setBackgroundColor(BG);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView tv = new TextView(this);
            tv.setText(tip);
            tv.setTextColor(HINT);
            tv.setTextSize(15);
            tv.setGravity(Gravity.CENTER);
            col.addView(tv);
            TextView retry = new TextView(this);
            retry.setText("重试");
            retry.setTextColor(LINK);
            retry.setTextSize(15);
            retry.setGravity(Gravity.CENTER);
            retry.setPadding(0, dp(14), 0, dp(14));
            retry.setOnClickListener(v -> requestChapterText());
            col.addView(retry);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER;
            box.addView(col, lp);
            rootView.addView(box, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            loadingOverlay = box;
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 按当前章节地址二次取正文：playerContent(siteKey, flag, 章节地址)。缓存命中秒开，取到后顺手预取下一章。 */
    private void requestChapterText() {
        ReadingSession.Chapter c = session.currentChapter();
        String url = c == null ? "" : c.url;
        if (TextUtils.isEmpty(url)) {
            showTip("本章没有地址，无法获取正文", false);
            return;
        }
        String key = session.siteKey == null ? "" : session.siteKey;
        String flag = session.playFlag == null ? "" : session.playFlag;
        if (TextUtils.isEmpty(key)) {
            showTip("缺少源标识，无法获取正文", true);
            return;
        }
        if (loading) return;
        // ① 缓存命中：直接渲染，不联网（上一章/断网重进秒开）
        String cached = cacheGet(key, flag, url);
        if (!TextUtils.isEmpty(cached)) {
            session.text = cached;
            renderText(cached);
            saveProgress();
            prefetchNext();
            return;
        }
        loading = true;
        showTip("正在加载正文…", false);
        com.fongmi.android.tv.utils.Task.execute(() -> {
            String body = null;
            String err = null;
            try {
                com.fongmi.android.tv.bean.Result r =
                        com.fongmi.android.tv.api.SiteApi.playerContent(key, flag, url);
                if (r != null && r.getUrl() != null) {
                    String v = r.getUrl().v();
                    if (!TextUtils.isEmpty(v)) body = v;
                }
            } catch (Throwable e) {
                err = e.getMessage();
            }
            final String finalBody = body;
            final String finalErr = err;
            runOnUiThread(() -> {
                loading = false;
                if (isFinishing() || isDestroyed()) return;
                if (TextUtils.isEmpty(finalBody)) {
                    showTip("未能获取正文" + (TextUtils.isEmpty(finalErr) ? "" : "：" + finalErr), true);
                    return;
                }
                // 二次结果也可能是 novel:// 载荷，统一过一遍解析
                String norm = parseNovelPayload(finalBody);
                if (TextUtils.isEmpty(norm)) norm = finalBody;
                session.text = norm;
                renderText(norm);
                saveProgress();
                cachePut(key, flag, url, norm);
                prefetchNext();
            });
        });
    }
    // ==================== 章节 ====================

    private String cacheKey(String key, String flag, String url) {
        return (key == null ? "" : key) + "|" + (flag == null ? "" : flag) + "|" + (url == null ? "" : url);
    }

    private String cacheGet(String key, String flag, String url) {
        if (TextUtils.isEmpty(url)) return "";
        synchronized (TEXT_CACHE) {
            return TEXT_CACHE.get(cacheKey(key, flag, url));
        }
    }

    private void cachePut(String key, String flag, String url, String text) {
        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(text)) return;
        synchronized (TEXT_CACHE) {
            TEXT_CACHE.put(cacheKey(key, flag, url), text);
        }
    }

    /**
     * 后台预取下一章正文进缓存：翻到下一章时缓存命中、零等待。
     * 仅在还有下一章且缓存里没有时取；失败静默（真正翻章时还会现取）。
     */
    private void prefetchNext() {
        try {
            if (session.chapters == null || session.chapters.isEmpty()) return;
            int next = session.chapterIndex + 1;
            if (next < 0 || next >= session.chapters.size()) return;
            ReadingSession.Chapter c = session.chapters.get(next);
            String url = c == null ? "" : c.url;
            if (TextUtils.isEmpty(url)) return;
            String key = session.siteKey == null ? "" : session.siteKey;
            String flag = session.playFlag == null ? "" : session.playFlag;
            if (TextUtils.isEmpty(key)) return;
            String ck = cacheKey(key, flag, url);
            synchronized (TEXT_CACHE) {
                if (TEXT_CACHE.containsKey(ck)) return;
            }
            if (!PREFETCHING.add(ck)) return;
            com.fongmi.android.tv.utils.Task.execute(() -> {
                try {
                    com.fongmi.android.tv.bean.Result r =
                            com.fongmi.android.tv.api.SiteApi.playerContent(key, flag, url);
                    if (r != null && r.getUrl() != null) {
                        String v = r.getUrl().v();
                        if (!TextUtils.isEmpty(v)) {
                            String norm = parseNovelPayload(v);
                            if (TextUtils.isEmpty(norm)) norm = v;
                            cachePut(key, flag, url, norm);
                        }
                    }
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } finally {
                    PREFETCHING.remove(ck);
                }
            });
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }


    private String chapterLabel() {
        int total = session.chapters == null ? 0 : session.chapters.size();
        if (total <= 0) return "";
        ReadingSession.Chapter c = session.currentChapter();
        String name = session.chapterTitleOverride;
        if (TextUtils.isEmpty(name)) {
            name = c == null || TextUtils.isEmpty(c.name) ? ("第" + (session.chapterIndex + 1) + "章") : c.name;
        }
        return name + "  (" + (session.chapterIndex + 1) + "/" + total + ")";
    }

    private void switchChapter(int delta) {
        if (session.chapters == null || session.chapters.isEmpty()) {
            Toast.makeText(this, "无章节列表", Toast.LENGTH_SHORT).show();
            return;
        }
        int target = session.chapterIndex + delta;
        if (target < 0 || target >= session.chapters.size()) {
            Toast.makeText(this, delta > 0 ? "已是最后一章" : "已是第一章", Toast.LENGTH_SHORT).show();
            return;
        }
        openChapter(target);
    }

    /**
     * 目录面板。
     *
     * <p>上一版用 {@code setSingleChoiceItems} 一次性塞进上千条目，
     * 2400 章的源会明显卡顿；这里改成 RecyclerView + 搜索框：
     * 只渲染可见项，且支持按关键词过滤（长书找章必备）。</p>
     */
    /**
     * 目录面板：内嵌在阅读内容区（不再弹窗）。
     * 点「目录」后在正文同一位置打开整页章节目录，支持搜索/排序，选章即跳转。
     */
    private void buildTocOverlay(android.widget.FrameLayout root) {
        tocPanel = new android.widget.FrameLayout(this);
        tocPanel.setBackgroundColor(bgColor);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        // 顶部预留顶栏高度（topPanel 仍显示在目录之上），底部预留底栏高度，避免内容被上下栏遮挡
        box.setPadding(dp(16), dp(96), dp(16), dp(96));

        // 头部：标题 + 返回正文
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("目录");
        title.setTextSize(17);
        title.setTextColor(dlgInk());
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("✕ 返回");
        close.setTextSize(13);
        close.setTextColor(LINK);
        close.setPadding(dp(10), dp(8), dp(4), dp(8));
        head.addView(close);
        close.setOnClickListener(v -> toggleToc(false));
        box.addView(head);

        // 搜索框 + 正序/倒序按钮
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        tocSearch = new android.widget.EditText(this);
        tocSearch.setHint("搜索章节名");
        tocSearch.setSingleLine(true);
        tocSearch.setTextSize(14);
        searchRow.addView(tocSearch, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sortBtn = new TextView(this);
        sortBtn.setText("正序 ↓");
        sortBtn.setTextSize(13);
        sortBtn.setTextColor(ACCENT);
        sortBtn.setPadding(dp(10), dp(8), dp(4), dp(8));
        searchRow.addView(sortBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(searchRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView count = new TextView(this);
        count.setTextSize(12);
        count.setTextColor(chromeFg);
        count.setPadding(0, dp(6), 0, dp(6));
        box.addView(count);

        rvToc = new androidx.recyclerview.widget.RecyclerView(this);
        rvToc.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));
        box.addView(rvToc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tocAdapter = new ChapterAdapter(tocShown, count);
        rvToc.setAdapter(tocAdapter);
        tocAdapter.onPick = which -> {
            toggleToc(false);
            openChapter(which);
        };

        // 正序 / 倒序
        sortBtn.setOnClickListener(v -> {
            tocAdapter.reverse = !tocAdapter.reverse;
            sortBtn.setText(tocAdapter.reverse ? "倒序 ↑" : "正序 ↓");
            String kw = tocSearch.getText() == null ? "" : tocSearch.getText().toString().trim();
            tocAdapter.rebuild(kw);
            rvToc.scrollToPosition(0);
        });

        // 搜索实时过滤
        tocSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                tocAdapter.rebuild(e == null ? "" : e.toString().trim());
            }
        });

        tocPanel.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tocPanel.setVisibility(View.GONE);
        // z 序：插在顶栏(top)之前 —— 位于 scroll/pageView 之上、顶栏/底栏之下。
        // 这样目录打开时顶栏和底栏仍可见可用（底栏“目录”键可再次点击关闭），
        // 不会被全屏目录面板盖住。
        int topIdx = -1;
        for (int i = 0; i < root.getChildCount(); i++) {
            if (root.getChildAt(i) == topPanel) { topIdx = i; break; }
        }
        FrameLayout.LayoutParams tocLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        if (topIdx >= 0) root.addView(tocPanel, topIdx, tocLp);
        else root.addView(tocPanel, tocLp);
    }

    /** 打开/关闭目录（内嵌整页）。底栏“目录”键可再次点击关闭。 */
    private void showChapters() {
        if (showingToc) { toggleToc(false); return; }
        if (session.chapters == null || session.chapters.isEmpty()) {
            Toast.makeText(this, "无章节列表", Toast.LENGTH_SHORT).show();
            return;
        }
        toggleToc(true);
    }

    /** 切换目录面板显示/隐藏。 */
    private void toggleToc(boolean show) {
        if (tocPanel == null) return;
        showingToc = show;
        tocPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        scroll.setVisibility(show ? View.GONE : View.VISIBLE);
        pageView.setVisibility((!show && pagedMode()) ? View.VISIBLE : View.GONE);
        if (show) {
            stopAuto();
            stopTts();
            tocSearch.setText("");
            tocAdapter.reverse = false;
            tocAdapter.rebuild("");
            rvToc.scrollToPosition(0);
            rvToc.post(() -> {
                int pos = tocShown.indexOf(session.chapterIndex);
                if (pos > 0) rvToc.scrollToPosition(pos);
            });
        }
    }

    /** 打开指定章（目录 / 翻页越界共用）。 */
    private void openChapter(int which) {
        if (session.chapters == null || which < 0 || which >= session.chapters.size()) return;
        session.chapterIndex = which;
        session.startFraction = -1;
        session.text = "";
        session.chapterTitleOverride = "";
        session.chapterUrl = session.chapters.get(which).url;
        loadChapter();
    }

    /** 章节目录适配器：只渲染可见项，支持过滤 + 正序/倒序。 */
    private class ChapterAdapter extends androidx.recyclerview.widget.RecyclerView.Adapter<ChapterAdapter.H> {

        private final java.util.List<Integer> shown;
        private final TextView countView;
        java.util.function.IntConsumer onPick;
        boolean reverse = false;

        ChapterAdapter(java.util.List<Integer> shown, TextView countView) {
            this.shown = shown;
            this.countView = countView;
        }

        /** 按关键词重建可见列表（空串 = 全部），reverse=true 时倒序。 */
        void rebuild(String kw) {
            shown.clear();
            String k = kw == null ? "" : kw;
            if (reverse) {
                for (int i = session.chapters.size() - 1; i >= 0; i--) {
                    String name = session.chapters.get(i).name;
                    if (k.isEmpty() || (name != null && name.contains(k))) shown.add(i);
                }
            } else {
                for (int i = 0; i < session.chapters.size(); i++) {
                    String name = session.chapters.get(i).name;
                    if (k.isEmpty() || (name != null && name.contains(k))) shown.add(i);
                }
            }
            if (countView != null) {
                countView.setText((k.isEmpty()
                        ? "共 " + session.chapters.size() + " 章"
                        : "匹配 " + shown.size() + " / " + session.chapters.size() + " 章")
                        + (reverse ? "  · 倒序" : "  · 正序"));
            }
            notifyDataSetChanged();
        }

        @androidx.annotation.NonNull
        @Override
        public H onCreateViewHolder(@androidx.annotation.NonNull ViewGroup parent, int viewType) {
            TextView tv = new TextView(NovelReaderActivity.this);
            tv.setTextSize(15);
            tv.setPadding(dp(8), dp(13), dp(8), dp(13));
            tv.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new H(tv);
        }

        @Override
        public void onBindViewHolder(@androidx.annotation.NonNull H h, int position) {
            int idx = shown.get(position);
            ReadingSession.Chapter c = session.chapters.get(idx);
            String name = c == null || TextUtils.isEmpty(c.name) ? ("第" + (idx + 1) + "章") : c.name;
            boolean cur = idx == session.chapterIndex;
            h.tv.setText(cur ? "▶ " + name : name);
            h.tv.setTextColor(cur ? 0xFF1565C0 : fgColor);
            h.tv.setTypeface(cur ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
            h.tv.setOnClickListener(v -> {
                if (onPick != null) onPick.accept(idx);
            });
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }

        class H extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
            final TextView tv;

            H(TextView tv) {
                super(tv);
                this.tv = tv;
            }
        }
    }

    /** 返回：开关关闭时直接清栈回分类页，不经过、不闪现详情页。 */
    private boolean backToHomeIfDisabled() {
        try {
            if (!com.fongmi.android.tv.setting.Setting.isNovelReturnDetail()) {
                com.fongmi.android.tv.ui.activity.VideoActivity.backToHomeCategory(this);
                return true;
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        return false;
    }

    @Override
    public boolean onKeyDown(int keyCode, android.view.KeyEvent event) {
        // 返回键统一由 OnBackPressedDispatcher 回调处理（兼容 Android 14 预测式返回）。
        // 目录打开时：菜单键先关目录（返回键在 Dispatcher 回调里已处理关目录）。
        if (showingToc && keyCode == android.view.KeyEvent.KEYCODE_MENU) {
            toggleToc(false);
            return true;
        }
        // 音量键翻页：阅读器的标配操作，避免腾出手指点屏幕
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (pagedMode()) turnPage(1);
            else scrollByPage(1);
            return true;
        }
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) {
            if (pagedMode()) turnPage(-1);
            else scrollByPage(-1);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /** 滚动模式按屏翻一页（音量键用）。 */
    private void scrollByPage(int delta) {
        if (scroll == null) return;
        int step = Math.max(1, scroll.getHeight() - dp(60)) * delta;
        scroll.smoothScrollBy(0, step);
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopAuto();
        stopTts();
        // 护眼提醒只在真正阅读时计时，切后台就停，避免后台还弹提示
        eyeHandler.removeCallbacks(eyeTick);
        savePrefs();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 回到前台恢复护眼计时
        if (eyeCare) {
            eyeHandler.removeCallbacks(eyeTick);
            eyeHandler.postDelayed(eyeTick, 30 * 60 * 1000L);
        }
    }

    @Override
    protected void onDestroy() {
        autoHandler.removeCallbacksAndMessages(null);
        releaseTts();
        // 阅读器关闭即清掉防抖标记：避免“返回详情页后立刻重进同一章”被误拦截。
        // 防抖只在阅读器存活期间生效（防 LiveData 粘性重放连开两次），关闭后立即失效。
        sLastOpenAt = 0L;
        sLastOpenKey = "";
        // 返回时回详情页/回分类页的决策统一在 onKeyDown/onBackPressed 处理，不在这里置标志。
        super.onDestroy();
    }

    private void saveProgress() {
        try {
            ReadingSession.Chapter c = session.currentChapter();
            int permille = 0;
            if (scroll != null && scroll.getChildAt(0) != null) {
                int max = scroll.getChildAt(0).getHeight() - scroll.getHeight();
                if (max > 0) permille = Math.min(10000, scroll.getScrollY() * 10000 / max);
            }
            com.fongmi.android.tv.read.ReadingStore.Record rec =
                    new com.fongmi.android.tv.read.ReadingStore.Record();
            rec.kind = session.kind == null ? "NOVEL" : session.kind.name();
            rec.sourceName = session.sourceName == null ? "" : session.sourceName;
            rec.bookTitle = session.bookTitle == null ? "" : session.bookTitle;
            rec.coverUrl = session.coverUrl == null ? "" : session.coverUrl;
            rec.chapterIndex = session.chapterIndex;
            rec.chapterName = c == null ? "" : c.name;
            rec.chapterUrl = c == null ? "" : c.url;
            rec.siteKey = session.siteKey == null ? "" : session.siteKey;
            rec.playFlag = session.playFlag == null ? "" : session.playFlag;
            rec.ruleTitle = session.ruleTitle == null ? "" : session.ruleTitle;
            rec.detailId = session.detailId == null ? "" : session.detailId;
            rec.position = permille;
            rec.content = session.text == null ? "" : session.text;
            com.fongmi.android.tv.read.ReadingStore.save(rec);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }
}
