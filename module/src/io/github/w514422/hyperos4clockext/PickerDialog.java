package io.github.w514422.hyperos4clockext;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.Set;

/** 月视图多选日历，纯代码构建，不依赖宿主资源。 */
public final class PickerDialog {

    public interface Callback {
        void onConfirm(Set<Integer> days);
    }

    private final Context mContext;
    private final Set<Integer> mSelected = new LinkedHashSet<>();
    private final Callback mCallback;
    private final Dialog mDialog;

    private int mYear;
    private int mMonth;
    private TextView mMonthLabel;
    private LinearLayout mGrid;

    private boolean mNight;
    private int mColorPanel;
    private int mColorText;
    private int mColorSub;
    private int mColorAccent;

    private PickerDialog(Context context, Set<Integer> initial, Callback callback) {
        this.mContext = context;
        this.mCallback = callback;
        if (initial != null) {
            mSelected.addAll(initial);
        }
        Calendar now = Calendar.getInstance();
        mYear = now.get(Calendar.YEAR);
        mMonth = now.get(Calendar.MONTH);
        mNight = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        mColorPanel = mNight ? 0xFF2C2C2E : 0xFFFFFFFF;
        mColorText = mNight ? 0xFFFFFFFF : 0xFF1A1A1A;
        mColorSub = mNight ? 0x99FFFFFF : 0x66000000;
        mColorAccent = mNight ? 0xFF4C8DFF : 0xFF2F6BFF;
        mDialog = new Dialog(context);
    }

    public static void show(Context context, Set<Integer> initial, Callback callback) {
        try {
            PickerDialog picker = new PickerDialog(context, initial, callback);
            picker.init();
        } catch (Throwable t) {
            Toast.makeText(context, "月视图打开失败：" + t, Toast.LENGTH_SHORT).show();
        }
    }

    private void init() {
        LinearLayout root = new LinearLayout(mContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(mColorPanel);
        bg.setCornerRadius(dp(24));
        root.setBackground(bg);

        TextView title = text("自定义按月", 18, mColorText, true);
        root.addView(title);

        TextView subtitle = text("选择每月需要响铃的日期，可跨月翻看", 13, mColorSub, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        root.addView(subtitle, subLp);

        // 月份切换
        LinearLayout header = new LinearLayout(mContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        headerLp.topMargin = dp(10);
        root.addView(header, headerLp);

        TextView prev = text("‹", 26, mColorSub, false);
        prev.setGravity(Gravity.CENTER);
        prev.setPadding(dp(12), 0, dp(12), 0);
        prev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mMonth == 0) {
                    mMonth = 11;
                    mYear--;
                } else {
                    mMonth--;
                }
                refresh();
            }
        });
        header.addView(prev, new LinearLayout.LayoutParams(dp(48), dp(48)));

        mMonthLabel = text("", 16, mColorText, true);
        mMonthLabel.setGravity(Gravity.CENTER);
        header.addView(mMonthLabel, new LinearLayout.LayoutParams(0, dp(48), 1f));

        TextView next = text("›", 26, mColorSub, false);
        next.setGravity(Gravity.CENTER);
        next.setPadding(dp(12), 0, dp(12), 0);
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mMonth == 11) {
                    mMonth = 0;
                    mYear++;
                } else {
                    mMonth++;
                }
                refresh();
            }
        });
        header.addView(next, new LinearLayout.LayoutParams(dp(48), dp(48)));

        // 星期表头
        LinearLayout week = new LinearLayout(mContext);
        week.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(week, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32)));
        String[] weeks = {"一", "二", "三", "四", "五", "六", "日"};
        for (String w : weeks) {
            TextView tv = text(w, 12, mColorSub, false);
            tv.setGravity(Gravity.CENTER);
            week.addView(tv, new LinearLayout.LayoutParams(0, dp(32), 1f));
        }

        // 日期网格
        mGrid = new LinearLayout(mContext);
        mGrid.setOrientation(LinearLayout.VERTICAL);
        root.addView(mGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 底部按钮
        LinearLayout footer = new LinearLayout(mContext);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        footerLp.topMargin = dp(12);
        root.addView(footer, footerLp);

        TextView clear = text("清空", 15, mColorSub, false);
        clear.setPadding(dp(8), dp(10), dp(8), dp(10));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mSelected.clear();
                refresh();
            }
        });
        footer.addView(clear, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View spacer = new View(mContext);
        footer.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView cancel = text("取消", 15, mColorSub, false);
        cancel.setPadding(dp(16), dp(10), dp(16), dp(10));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mDialog.dismiss();
            }
        });
        footer.addView(cancel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView ok = text("确定", 15, mColorAccent, true);
        ok.setPadding(dp(16), dp(10), dp(8), dp(10));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mSelected.isEmpty()) {
                    Toast.makeText(mContext, "请至少选择一天", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (mCallback != null) {
                    mCallback.onConfirm(new LinkedHashSet<>(mSelected));
                }
                mDialog.dismiss();
            }
        });
        footer.addView(ok, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mDialog.setContentView(root);
        Window window = mDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.45f);
            DisplayMetrics metrics = mContext.getResources().getDisplayMetrics();
            int width = Math.min(metrics.widthPixels - dp(40), dp(420));
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        refresh();
        mDialog.show();
    }

    private void refresh() {
        mMonthLabel.setText(mYear + "年" + (mMonth + 1) + "月");
        mGrid.removeAllViews();

        Calendar first = Calendar.getInstance();
        first.set(mYear, mMonth, 1);
        int dow = first.get(Calendar.DAY_OF_WEEK);           // 周日=1 ... 周六=7
        int leading = (dow + 5) % 7;                          // 周一为第一列
        int daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH);

        int day = 1 - leading;
        for (int row = 0; row < 6; row++) {
            LinearLayout line = new LinearLayout(mContext);
            line.setOrientation(LinearLayout.HORIZONTAL);
            mGrid.addView(line, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
            for (int col = 0; col < 7; col++, day++) {
                LinearLayout cellWrap = new LinearLayout(mContext);
                cellWrap.setGravity(Gravity.CENTER);
                line.addView(cellWrap, new LinearLayout.LayoutParams(0, dp(44), 1f));
                if (day < 1 || day > daysInMonth) {
                    continue;
                }
                final int current = day;
                TextView cell = text(String.valueOf(day), 15, mColorText, false);
                cell.setGravity(Gravity.CENTER);
                cell.setWidth(dp(36));
                cell.setHeight(dp(36));
                if (mSelected.contains(current)) {
                    GradientDrawable sel = new GradientDrawable();
                    sel.setShape(GradientDrawable.OVAL);
                    sel.setColor(mColorAccent);
                    cell.setBackground(sel);
                    cell.setTextColor(Color.WHITE);
                }
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (!mSelected.remove(current)) {
                            mSelected.add(current);
                        }
                        refresh();
                    }
                });
                cellWrap.addView(cell);
            }
        }
    }

    private TextView text(String content, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(mContext);
        tv.setText(content);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        if (bold) {
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return tv;
    }

    private int dp(float value) {
        return (int) (value * mContext.getResources().getDisplayMetrics().density + 0.5f);
    }
}
