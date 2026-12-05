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

/** 批量修改重复规则的选择面板。 */
public final class BatchRepeatDialog {

    public interface Callback {
        /** 选中一个固定规则。 */
        void onPickMask(int mask);

        /** 选「自定义按月」，需要再弹月视图。 */
        void onPickMonth();
    }

    private BatchRepeatDialog() {
    }

    public static void show(Context context, int count, final Callback callback) {
        final boolean night = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        final int panel = night ? 0xFF2C2C2E : 0xFFFFFFFF;
        final int text = night ? 0xFFFFFFFF : 0xFF1A1A1A;
        final int sub = night ? 0x99FFFFFF : 0x66000000;
        final int accent = night ? 0xFF4C8DFF : 0xFF2F6BFF;

        final Dialog dialog = new Dialog(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context, 20), dp(context, 18), dp(context, 20), dp(context, 14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(panel);
        bg.setCornerRadius(dp(context, 24));
        root.setBackground(bg);

        root.addView(label(context, "批量改重复", 18, text, true));

        TextView desc = label(context,
                "将应用到选中的 " + count + " 个闹钟", 13, sub, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(context, 4);
        root.addView(desc, lp);

        String[] titles = {
                "只响一次",
                "每天",
                "法定工作日（智能跳过节假日）",
                "法定节假日（智能跳过工作日）",
                "周一至周五",
                "自定义按月",
                "大小周制（本周休周日）",
                "大小周制（本周休周六、日）"
        };
        final int[] masks = {
                0,
                127,
                128,
                256,
                31,
                -1,
                RepeatCore.encodeAlt(false),
                RepeatCore.encodeAlt(true)
        };

        for (int i = 0; i < titles.length; i++) {
            final int mask = masks[i];
            TextView row = label(context, titles[i], 15, text, false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context, 4), 0, dp(context, 4), 0);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 48));
            rowLp.topMargin = dp(context, 2);
            root.addView(row, rowLp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    if (mask == -1) {
                        callback.onPickMonth();
                    } else {
                        callback.onPickMask(mask);
                    }
                }
            });
        }

        TextView cancel = label(context, "取消", 15, sub, false);
        cancel.setGravity(Gravity.CENTER);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 46));
        cancelLp.topMargin = dp(context, 6);
        root.addView(cancel, cancelLp);

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.45f);
            DisplayMetrics metrics = context.getResources().getDisplayMetrics();
            window.setLayout(Math.min(metrics.widthPixels - dp(context, 48), dp(context, 460)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
    }

    private static TextView label(Context ctx, String content, float sizeSp, int color,
                                  boolean medium) {
        TextView tv = new TextView(ctx);
        tv.setText(content);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        if (medium) {
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return tv;
    }

    private static int dp(Context ctx, float value) {
        return (int) (value * ctx.getResources().getDisplayMetrics().density + 0.5f);
    }
}
