package com.fongmi.android.tv.ui.dialog;

import androidx.appcompat.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.bean.GroupRule;
import com.fongmi.android.tv.databinding.DialogGroupRuleBinding;
import com.fongmi.android.tv.databinding.DialogGroupRuleEditBinding;
import com.fongmi.android.tv.setting.GroupRuleConfig;
import com.fongmi.android.tv.setting.GroupRuleStore;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * 分组规则管理（BaseAlertDialog 居中卡片，跟随全局弹窗风格）：
 * 规则列表 = 内置/自定义规则 + 紫色开关（主题强调色），切换即时生效；
 * 自定义规则行点击 = 编辑（名称+正则一个窗）；3 按钮一行：添加 / 删除 / 关闭。
 */
public class GroupRuleDialog extends BaseAlertDialog {

    private DialogGroupRuleBinding binding;
    private AlertDialog alert;

    public static void show(FragmentActivity activity) {
        new GroupRuleDialog().show(activity.getSupportFragmentManager(), "group_rule");
    }

    /** 兼容旧调用点：Context 实为 Activity 时直接弹；否则忽略。 */
    public static void show(Context context) {
        if (context instanceof FragmentActivity activity) show(activity);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogGroupRuleBinding.inflate(
                LayoutInflater.from(DialogThemeHelper.wrapOverlay(requireContext())));
    }

    @NonNull
    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return builder()
                .setTitle(title())
                .setView(getBinding().getRoot())
                .setPositiveButton("添加", (d, which) -> showEdit(null))
                .setNeutralButton("删除", (d, which) -> showDelete())
                .setNegativeButton("关闭", null);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        if (dialog instanceof AlertDialog a) alert = a;
        return dialog;
    }

    @Override
    protected void initView() {
        binding.message.setText("开启后按规则从站点名提取分组标签，支持内置 + 自定义正则。");
        binding.message.setTextColor(DialogThemeHelper.secondaryText(requireContext()));
        rebuildList();
    }

    @Override
    protected void initEvent() {
    }

    private String title() {
        return "分组规则（" + GroupRuleConfig.enabledCount() + "/" + GroupRuleConfig.totalCount() + "）";
    }

    /** 重建规则列表：每行 = 名称 + 正则说明（小字）+ 右侧紫色开关。 */
    private void rebuildList() {
        // 删除确认等二级弹窗回调时，主弹窗可能已被 detach，此时不能碰 binding/context。
        if (!isAdded() || getContext() == null || binding == null) return;
        binding.ruleList.removeAllViews();
        List<GroupRuleConfig.Entry> entries = GroupRuleConfig.entries();
        for (int i = 0; i < entries.size(); i++) {
            View row = ruleRow(entries.get(i));
            if (row == null) return;
            binding.ruleList.addView(row);
            if (i < entries.size() - 1) binding.ruleList.addView(divider());
        }
    }

    /** 规则行：左列名称+正则，右侧紫色 SwitchCompat；自定义规则整行可点击编辑。 */
    private View ruleRow(GroupRuleConfig.Entry entry) {
        Context c = getContext();
        if (c == null) return null;
        int density = Math.round(c.getResources().getDisplayMetrics().density);
        GroupRule rule = entry.rule();
        boolean isUser = GroupRule.SOURCE_USER.equals(rule.getSource());

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(8 * density), 0, Math.round(8 * density));
        if (isUser) {
            row.setClickable(true);
            row.setOnClickListener(v -> showEdit(rule));
        }

        LinearLayout textBox = new LinearLayout(c);
        textBox.setOrientation(LinearLayout.VERTICAL);
        textBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String kind = isUser ? "自定义" : "内置";
        TextView name = new TextView(c);
        name.setText(kind + " · " + rule.getName());
        name.setTextColor(DialogThemeHelper.primaryText(c));
        name.setTextSize(15);
        name.setSingleLine(true);
        textBox.addView(name);

        TextView regex = new TextView(c);
        regex.setText(rule.getRegex());
        regex.setTextColor(DialogThemeHelper.secondaryText(c));
        regex.setTextSize(12);
        regex.setSingleLine(true);
        regex.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = Math.round(3 * density);
        textBox.addView(regex, rp);
        row.addView(textBox);

        // 紫色开关：用主题强调色（dialogAccent）着色，与图1一致
        SwitchCompat sw = new SwitchCompat(c);
        sw.setChecked(entry.enabled());
        int accent = DialogThemeHelper.accent(c);
        boolean light = DialogThemeHelper.isLightSurface(c);
        int trackOff = light ? 0x33000000 : 0x33FFFFFF;
        int thumbOff = light ? 0xFFCCCCCC : 0xB3FFFFFF;
        sw.setTrackTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{(accent & 0x00FFFFFF) | 0x99000000, trackOff}));
        sw.setThumbTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{accent, thumbOff}));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            GroupRuleStore.setEnabled(rule.getId(), isChecked);
            GroupRuleConfig.invalidate();
            if (alert != null && alert.isShowing()) alert.setTitle(title());
        });
        row.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    /** 行分隔线：跟随弹窗主题明暗。 */
    private View divider() {
        Context c = requireContext();
        View line = new View(c);
        boolean light = DialogThemeHelper.isLightSurface(c);
        line.setBackgroundColor(light ? 0x1A000000 : 0x14FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.setMargins(Math.round(2 * c.getResources().getDisplayMetrics().density), 0, 0, 0);
        line.setLayoutParams(lp);
        return line;
    }

    /** 单个窗口同时填「规则名称 + 正则表达式」（图4样式）；rule==null 为新增，否则为修改。 */
    private void showEdit(final GroupRule rule) {
        FragmentActivity activity = requireActivity();
        DialogGroupRuleEditBinding eb = DialogGroupRuleEditBinding.inflate(
                LayoutInflater.from(DialogThemeHelper.wrapOverlay(activity)));
        boolean editing = rule != null;
        if (editing) {
            eb.inputName.setText(rule.getName());
            eb.inputRegex.setText(rule.getRegex());
        }
        // P2-8：正则输入时实时校验，无效则输入框下方直接显示原因，不必等点确定。
        eb.inputRegex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s == null ? "" : s.toString().trim();
                if (text.isEmpty()) {
                    eb.inputRegexLayout.setError(null);
                    return;
                }
                GroupRule probe = GroupRule.createUser("probe", text);
                eb.inputRegexLayout.setError(probe.isValid() ? null : "正则表达式无效或缺少捕获组");
            }
        });
        AlertDialog dialog = DialogThemeHelper.builder(activity)
                .setTitle(editing ? "修改规则" : "新增规则")
                .setView(eb.getRoot())
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = eb.inputName.getText() == null ? "" : eb.inputName.getText().toString().trim();
            String regex = eb.inputRegex.getText() == null ? "" : eb.inputRegex.getText().toString().trim();
            if (name.isEmpty()) { Toast.makeText(activity, "名称不能为空", Toast.LENGTH_SHORT).show(); return; }
            if (regex.isEmpty()) { Toast.makeText(activity, "正则不能为空", Toast.LENGTH_SHORT).show(); return; }
            GroupRule candidate = editing ? rule : GroupRule.createUser(name, regex);
            if (editing) { candidate.setName(name); candidate.setRegex(regex); }
            if (!candidate.isValid()) { Toast.makeText(activity, "正则表达式无效", Toast.LENGTH_SHORT).show(); return; }
            if (editing) GroupRuleStore.updateUser(candidate);
            else GroupRuleStore.addUser(candidate);
            GroupRuleConfig.invalidate();
            rebuildList();
            if (alert != null && alert.isShowing()) alert.setTitle(title());
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void showDelete() {
        if (!isAdded() || getContext() == null) return;
        List<GroupRule> users = GroupRuleStore.loadUser();
        if (users.isEmpty()) {
            Toast.makeText(getContext(), "暂无自定义规则", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[users.size()];
        for (int i = 0; i < users.size(); i++) names[i] = users.get(i).getName() + " · " + users.get(i).getRegex();
        DialogThemeHelper.builder(requireActivity())
                .setTitle("选择要删除的自定义规则")
                .setItems(names, (d, which) -> {
                    GroupRuleStore.deleteUser(users.get(which).getId());
                    GroupRuleConfig.invalidate();
                    rebuildList();
                    if (isAdded() && alert != null && alert.isShowing()) alert.setTitle(title());
                })
                .setNegativeButton("返回", null)
                .show();
    }
}
