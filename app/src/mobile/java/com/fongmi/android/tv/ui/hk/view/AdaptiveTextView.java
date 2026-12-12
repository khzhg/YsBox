package com.fongmi.android.tv.ui.hk.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.text.Layout;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatTextView;

import com.fongmi.android.tv.R;

/**
 * 照抄 8.83 com.example.hikerview.ui.view.AdaptiveTextView（Kotlin，smali 逐方法转写）。
 * styleable 下标：0=lineNumLowerLimit 1=lineSpaceLowerLimit 2=operateType
 * （1=changeLines 2=changeLineHeight 3=changeLinesAndHeight）。
 */
public class AdaptiveTextView extends AppCompatTextView {

    private int mContentTotalHeight;
    private Layout mLayout;
    private int mLineSpaceLowerLimit_PX = -1;
    private int mMaxLineNumLowerLimit = 1;
    private int mMaxLines;
    private int mOperateType = 1;
    private int mPaddingBottom_PX;
    private int mPaddingTop_PX;
    private int mTextFontHeight_PX;
    private int mViewHeight_PX;

    public AdaptiveTextView(Context context) {
        this(context, null);
    }

    public AdaptiveTextView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AdaptiveTextView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.AdaptiveTextView);
        try {
            // operateType 在布局里是字符串枚举（changeLinesAndHeight / changeLines / changeLineHeight），
            // 但 styleable 下标 2 直接 getInt 会抛 NumberFormatException（8.83 资源是 enum，
            // 咱家 attrs 没声明 format，TypedArray 里存的是原始字符串）。按名解析，读不到保持默认。
            try {
                String op = a.getString(2);
                if (op != null) {
                    op = op.trim();
                    if ("changeLinesAndHeight".equals(op)) mOperateType = 3;
                    else if ("changeLineHeight".equals(op) || "changeLineSpace".equals(op)) mOperateType = 2;
                    else if ("changeLines".equals(op)) mOperateType = 1;
                    else {
                        // 也兼容已经写成数字的情况
                        try { mOperateType = Integer.parseInt(op); } catch (NumberFormatException ignored) { }
                    }
                } else {
                    // 没有字符串时再尝试当 int 读（真枚举资源场景）
                    mOperateType = a.getInt(2, mOperateType);
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            mLineSpaceLowerLimit_PX = (int) a.getDimension(1, -1.0f);
            mMaxLineNumLowerLimit = a.getInt(0, 1);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        finally { a.recycle(); }
    }

    private void doAdjustTextView() {
        if (getVisibility() != VISIBLE) return;
        if (!isDiff(this)) return;
        initAttr(this);
        if (mOperateType == 3) {
            if (!TextViewUtil.INSTANCE.isNeedAdjust(this)) return;
            if (TextViewUtil.INSTANCE.adjustTextViewLineSpace(this, mLineSpaceLowerLimit_PX)) {
                post(() -> initAttr(this));
                return;
            }
            if (getMaxLines() <= mMaxLineNumLowerLimit) return;
            setMaxLines(getMaxLines() - 1);
            if (TextViewUtil.INSTANCE.isNeedAdjust(this)) {
                doAdjustTextView();
            } else {
                post(() -> initAttr(this));
            }
        } else if (mOperateType == 2) {
            TextViewUtil.INSTANCE.adjustTextViewLineSpace(this, mLineSpaceLowerLimit_PX);
        } else if (mOperateType == 1) {
            if (getMaxLines() <= mMaxLineNumLowerLimit) return;
            if (!TextViewUtil.INSTANCE.isNeedAdjust(this)) return;
            setMaxLines(getMaxLines() - 1);
            if (getMaxLines() <= mMaxLineNumLowerLimit) return;
            doAdjustTextView();
        }
    }

    private void initAttr(AdaptiveTextView v) {
        mViewHeight_PX = v.getMeasuredHeight();
        mLayout = v.getLayout();
        mMaxLines = v.getMaxLines();
        mPaddingTop_PX = v.getPaddingTop();
        mPaddingBottom_PX = v.getPaddingBottom();
        mTextFontHeight_PX = (int) v.getTextSize();
        try {
            Layout layout = v.getLayout();
            mContentTotalHeight = layout != null ? layout.getLineTop(v.getMaxLines()) : 0;
        } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    private boolean isDiff(AdaptiveTextView v) {
        if (mViewHeight_PX != 0 && mLayout != null && mMaxLines != 0
                && mTextFontHeight_PX != 0 && mContentTotalHeight != 0) {
            try {
                Layout layout = v.getLayout();
                if (mViewHeight_PX == v.getMeasuredHeight()
                        && (mLayout == layout || (mLayout != null && mLayout.equals(layout)))
                        && mMaxLines == v.getMaxLines()
                        && mPaddingTop_PX == v.getPaddingTop()
                        && mPaddingBottom_PX == v.getPaddingBottom()
                        && layout != null
                        && mContentTotalHeight == layout.getLineTop(v.getMaxLines())) {
                    return false;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return true;
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) doAdjustTextView();
    }
}
