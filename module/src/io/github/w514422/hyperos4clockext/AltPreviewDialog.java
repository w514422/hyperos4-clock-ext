package io.github.w514422.hyperos4clockext;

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

import java.util.Calendar;

/** 大小周预览：只展示，不可编辑，可翻月翻年。 */
public final class AltPreviewDialog {

    private final Context mContext;
    private final int mMask;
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
    private int mColorRing;

    private AltPreviewDialog(Context context, int mask) {
        mContext = context;
        mMask = mask;
        Calendar now = Calendar.getInstance();
        mYear = now.get(Calendar.YEAR);
        mMonth = now.get(Calendar.MONTH);
        mNight = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        mColorPanel = mNight ? 0xFF2C2C2E : 0xFFFFFFFF;
        mColorText = mNight ? 0xFFFFFFFF : 0xFF1A1A1A;
        mColorSub = mNight ? 0x99FFFFFF : 0x66000000;
        mColorAccent = mNight ? 0xFF4C8DFF : 0xFF2F6BFF;
        mColorRing = mNight ? 0x33FFFFFF : 0x0F000000;
        mDialog = new Dialog(context);
    }

    public static void show(Context context, int mask) {
        if (!RepeatCore.isAlt(mask)) {
            return;
        }
        try {
            new AltPreviewDialog(context, mask).init();
        } catch (Throwable ignored) {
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

        root.addView(text("大小周制", 18, mColorText, true));
        TextView desc = text(RepeatCore.bigThisWeek(mMask)
                ? "本周休周六、日，下一周只休周日，单双周交替；蓝点为响铃日"
                : "本周六上班，下一周休周六、日，单双周交替；蓝点为响铃日",
                13, mColorSub, false);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = dp(4);
        root.addView(desc, descLp);

        LinearLayout header = new LinearLayout(mContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        headerLp.topMargin = dp(10);
        root.addView(header, headerLp);

        header.addView(nav("‹‹", new Runnable() {
            @Override
            public void run() {
                mYear--;
                refresh();
            }
        }), new LinearLayout.LayoutParams(dp(44), dp(48)));

        header.addView(nav("‹", new Runnable() {
            @Override
            public void run() {
                if (mMonth == 0) {
                    mMonth = 11;
                    mYear--;
                } else {
                    mMonth--;
                }
                refresh();
            }
        }), new LinearLayout.LayoutParams(dp(40), dp(48)));

        mMonthLabel = text("", 16, mColorText, true);
        mMonthLabel.setGravity(Gravity.CENTER);
        header.addView(mMonthLabel, new LinearLayout.LayoutParams(0, dp(48), 1f));

        header.addView(nav("›", new Runnable() {
            @Override
            public void run() {
                if (mMonth == 11) {
                    mMonth = 0;
                    mYear++;
                } else {
                    mMonth++;
                }
                refresh();
            }
        }), new LinearLayout.LayoutParams(dp(40), dp(48)));

        header.addView(nav("››", new Runnable() {
            @Override
            public void run() {
                mYear++;
                refresh();
            }
        }), new LinearLayout.LayoutParams(dp(44), dp(48)));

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

        mGrid = new LinearLayout(mContext);
        mGrid.setOrientation(LinearLayout.VERTICAL);
        root.addView(mGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout footer = new LinearLayout(mContext);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        footerLp.topMargin = dp(10);
        root.addView(footer, footerLp);

        TextView close = text("关闭", 15, mColorAccent, true);
        close.setPadding(dp(16), dp(10), dp(8), dp(10));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mDialog.dismiss();
            }
        });
        footer.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mDialog.setContentView(root);
        Window window = mDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.45f);
            DisplayMetrics metrics = mContext.getResources().getDisplayMetrics();
            window.setLayout(Math.min(metrics.widthPixels - dp(40), dp(420)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        refresh();
        mDialog.show();
    }

    private TextView nav(String label, final Runnable action) {
        TextView tv = text(label, label.length() > 1 ? 15 : 24, mColorSub, false);
        tv.setGravity(Gravity.CENTER);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return tv;
    }

    private void refresh() {
        mMonthLabel.setText(mYear + "年" + (mMonth + 1) + "月");
        mGrid.removeAllViews();

        Calendar first = Calendar.getInstance();
        first.set(mYear, mMonth, 1);
        int leading = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH);

        int day = 1 - leading;
        for (int row = 0; row < 6; row++) {
            LinearLayout line = new LinearLayout(mContext);
            line.setOrientation(LinearLayout.HORIZONTAL);
            mGrid.addView(line, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
            for (int col = 0; col < 7; col++, day++) {
                LinearLayout wrap = new LinearLayout(mContext);
                wrap.setGravity(Gravity.CENTER);
                line.addView(wrap, new LinearLayout.LayoutParams(0, dp(44), 1f));
                if (day < 1 || day > daysInMonth) {
                    continue;
                }
                boolean ring = RepeatCore.isRingDay(mMask, mYear, mMonth, day);
                TextView cell = text(String.valueOf(day), 15,
                        ring ? Color.WHITE : mColorText, false);
                cell.setGravity(Gravity.CENTER);
                cell.setWidth(dp(36));
                cell.setHeight(dp(36));
                if (ring) {
                    GradientDrawable sel = new GradientDrawable();
                    sel.setShape(GradientDrawable.OVAL);
                    sel.setColor(mColorAccent);
                    cell.setBackground(sel);
                } else {
                    GradientDrawable off = new GradientDrawable();
                    off.setShape(GradientDrawable.OVAL);
                    off.setColor(mColorRing);
                    cell.setBackground(off);
                }
                wrap.addView(cell);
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
