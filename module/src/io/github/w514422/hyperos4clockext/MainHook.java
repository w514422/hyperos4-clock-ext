package io.github.w514422.hyperos4clockext;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.Configuration;
import android.view.ActionMode;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.AndroidAppHelper;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 把自己的条目塞进官方「自定义」那张卡片：
 * 注入 DataBean 沿用官方 repeatType=7（复用 self_define 行布局，自带右箭头），
 * groupId=1（与轮班制/自定义同组，因此同卡片），用 DataBean.color 写魔数做标记。
 * 再从适配器的 mRecyclerView 拿到列表，反复扫子视图把这几行改写成本模块的文案与点击。
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String PKG = "com.android.deskclock";
    private static final String CLS_DAYS = "com.android.deskclock.Alarm$DaysOfWeek";
    private static final String CLS_CTRL = "com.android.deskclock.alarm.RepeatAlarmController";
    private static final String CLS_ADAPTER = "com.android.deskclock.alarm.AlarmRepeatAdapter";
    private static final String CLS_BEAN = "com.android.deskclock.alarm.DataBean";

    private static final int TYPE_SELF_DEFINE = 7;

    private static final int MAGIC_MONTH = 0x4D5201;
    private static final int MAGIC_ALT_SMALL = 0x4D5202;
    private static final int MAGIC_ALT_BIG = 0x4D5203;
    private static final int MENU_ITEM_BATCH = 0x4D5210;

    private static Class<?> sDaysClass;
    private static Class<?> sControllerClass;
    private static Class<?> sSetAlarmClass;
    private static Class<?> sAdapterClass;
    private static Class<?> sBeanClass;
    private static Class<?> sAlarmHelperClass;
    private static Object sAlarmFragment;
    private static java.lang.ref.WeakReference<View> sBatchEntry;

    private static final WeakHashMap<Object, Object> sAttached = new WeakHashMap<>();

    private static int sIdDesc = 0;
    private static int sIdItem = 0;
    private static int sIdButton = 0;
    private static int sIdChecked = 0;
    private static int sColorAccent = 0;
    private static int sColorNormal = 0;
    private static String sLabelOfficial = "自定义";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!PKG.equals(lpparam.packageName)) {
            return;
        }
        try {
            sDaysClass = XposedHelpers.findClass(CLS_DAYS, lpparam.classLoader);
            sControllerClass = XposedHelpers.findClass(CLS_CTRL, lpparam.classLoader);
            sAdapterClass = XposedHelpers.findClass(CLS_ADAPTER, lpparam.classLoader);
            sBeanClass = XposedHelpers.findClass(CLS_BEAN, lpparam.classLoader);
            sSetAlarmClass = XposedHelpers.findClass(
                    "com.android.deskclock.alarm.SetAlarmController", lpparam.classLoader);
            sAlarmHelperClass = XposedHelpers.findClass(
                    "com.android.deskclock.util.AlarmHelper", lpparam.classLoader);
            XposedBridge.log("MonthRepeat: classes ok");
        } catch (Throwable t) {
            XposedBridge.log("MonthRepeat: findClass failed");
            XposedBridge.log(t);
            return;
        }
        try {
            hookDaysOfWeek();
        } catch (Throwable t) {
            XposedBridge.log("MonthRepeat: days hook failed");
            XposedBridge.log(t);
        }
        try {
            hookRepeatAdapter();
        } catch (Throwable t) {
            XposedBridge.log("MonthRepeat: adapter hook failed");
            XposedBridge.log(t);
        }
        try {
            hookBatchMenu(lpparam);
        } catch (Throwable t) {
            XposedBridge.log("MonthRepeat: batch hook failed");
            XposedBridge.log(t);
        }
        XposedBridge.log("MonthRepeat: init done");
    }

    /* ---------------- 多选批量改重复 ---------------- */

    private void hookBatchMenu(final XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        XposedHelpers.findAndHookMethod("com.android.deskclock.alarm.AlarmClockFragment",
                lpparam.classLoader, "onResume", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        sAlarmFragment = param.thisObject;
                    }
                });
        XposedHelpers.findAndHookMethod("com.android.deskclock.TabNavigatorContentFragment",
                lpparam.classLoader, "onActionModeChanged", boolean.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        boolean on = (Boolean) param.args[0];
                        if (!on) {
                            removeBatchEntry();
                            return;
                        }
                        try {
                            Object activity = XposedHelpers.callMethod(param.thisObject, "getActivity");
                            if (!(activity instanceof android.app.Activity)) {
                                return;
                            }
                            final android.app.Activity act = (android.app.Activity) activity;
                            for (int i = 0; i < 6; i++) {
                                act.getWindow().getDecorView().postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        ensureBatchButton(act);
                                    }
                                }, 80L + i * 150L);
                            }
                        } catch (Throwable t) {
                            XposedBridge.log("MonthRepeat: action mode hook error");
                            XposedBridge.log(t);
                        }
                    }
                });

        XposedHelpers.findAndHookMethod("com.android.deskclock.alarm.AlarmClockFragment",
                lpparam.classLoader, "setContentDescription", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Object fragment = param.thisObject;
                            sAlarmFragment = fragment;
                            Object activity = XposedHelpers.callMethod(fragment, "getActivity");
                            if (!(activity instanceof android.app.Activity)) {
                                return;
                            }
                            final android.app.Activity act = (android.app.Activity) activity;
                            for (int i = 0; i < 4; i++) {
                                act.getWindow().getDecorView().postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        ensureBatchButton(act);
                                    }
                                }, 120L + i * 220L);
                            }
                        } catch (Throwable t) {
                            XposedBridge.log("MonthRepeat: action mode btn failed");
                            XposedBridge.log(t);
                        }
                    }
                });
    }

    private static final String LABEL_BATCH = "\u6279\u91cf\u6539\u91cd\u590d";

    private static int dp(Context ctx, float value) {
        return (int) (value * ctx.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static boolean isNightCtx(Context ctx) {
        return (ctx.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static void ensureBatchButton(final android.app.Activity act) {
        try {
            final ViewGroup decor = (ViewGroup) act.getWindow().getDecorView();
            if (findText(decor, LABEL_BATCH) != null) {
                return;
            }
            LinearLayout pill = buildEntryPod(act);
            android.widget.FrameLayout.LayoutParams lp =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL;
            lp.bottomMargin = dp(act, 100);
            decor.addView(pill, lp);
            sBatchEntry = new java.lang.ref.WeakReference<>(pill);
            XposedBridge.log("MonthRepeat: entry added");
        } catch (Throwable t) {
            XposedBridge.log("MonthRepeat: ensure error");
            XposedBridge.log(t);
        }
    }

    private static LinearLayout buildEntryPod(final android.app.Activity act) {
        boolean night = isNightCtx(act);
        LinearLayout pill = new LinearLayout(act);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(act, 24));
        bg.setColor(night ? 0xFF2C2C2E : 0xFFF2F2F2);
        pill.setBackground(bg);
        pill.setClickable(true);

        ImageView icon = new ImageView(act);
        int iconRes = act.getResources().getIdentifier(
                "ic_repeat_self_define", "drawable", PKG);
        if (iconRes != 0) {
            icon.setImageResource(iconRes);
        }
        if (night) {
            icon.setColorFilter(0xFFFFFFFF);
        }
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                dp(act, 20), dp(act, 20));
        ilp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        pill.addView(icon, ilp);

        TextView tv = new TextView(act);
        tv.setText(LABEL_BATCH);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setTextColor(night ? 0xFFFFFFFF : 0xFF1A1A1A);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        tlp.topMargin = dp(act, 2);
        pill.addView(tv, tlp);

        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    openBatchDialog();
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });
        return pill;
    }

    private static java.util.List<View> allRoots() {
        java.util.List<View> list = new java.util.ArrayList<>();
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object inst = XposedHelpers.callStaticMethod(wmg, "getInstance");
            @SuppressWarnings("unchecked")
            java.util.List<Object> roots =
                    (java.util.List<Object>) XposedHelpers.getObjectField(inst, "mViews");
            if (roots != null) {
                for (Object r : roots) {
                    try {
                        View v = (View) XposedHelpers.getObjectField(r, "mView");
                        if (v != null) {
                            list.add(v);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            XposedBridge.log("MonthRepeat: roots error");
            XposedBridge.log(t);
        }
        return list;
    }

    private static void removeBatchEntry() {
        try {
            View pill = sBatchEntry == null ? null : sBatchEntry.get();
            sBatchEntry = null;
            if (pill == null) {
                return;
            }
            ViewGroup parent = (ViewGroup) pill.getParent();
            if (parent != null) {
                parent.removeView(pill);
            }
        } catch (Throwable ignored) {
        }
    }

    private static TextView findText(View root, String label) {
        if (root instanceof TextView) {
            CharSequence cs = ((TextView) root).getText();
            if (cs != null && label.contentEquals(cs)) {
                return (TextView) root;
            }
            return null;
        }
        if (!(root instanceof ViewGroup)) {
            return null;
        }
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            TextView tv = findText(group.getChildAt(i), label);
            if (tv != null) {
                return tv;
            }
        }
        return null;
    }

    private static ImageView findImage(View root) {
        if (root instanceof ImageView) {
            return (ImageView) root;
        }
        if (!(root instanceof ViewGroup)) {
            return null;
        }
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            ImageView iv = findImage(group.getChildAt(i));
            if (iv != null) {
                return iv;
            }
        }
        return null;
    }

    private static void openBatchDialog() {
        Object fragment = sAlarmFragment;
        if (fragment == null) {
            XposedBridge.log("MonthRepeat: fragment null");
            return;
        }
        final Context ctx = (Context) XposedHelpers.callMethod(fragment, "getActivity");
        final Object adapter = XposedHelpers.getObjectField(fragment, "mAlarmAdapter");
        if (ctx == null || adapter == null) {
            return;
        }
        final int[] ids = (int[]) XposedHelpers.callMethod(adapter, "getCheckedItemIds");
        if (ids == null || ids.length == 0) {
            Toast.makeText(ctx, "请先选择要修改的闹钟", Toast.LENGTH_SHORT).show();
            return;
        }
        BatchRepeatDialog.show(ctx, ids.length, new BatchRepeatDialog.Callback() {
            @Override
            public void onPickMask(int mask) {
                applyBatch(ctx, adapter, ids, mask);
            }

            @Override
            public void onPickMonth() {
                PickerDialog.show(ctx, null, new PickerDialog.Callback() {
                    @Override
                    public void onConfirm(Set<Integer> days) {
                        applyBatch(ctx, adapter, ids, RepeatCore.encodeMonth(days));
                    }
                });
            }
        });
    }

    private static void applyBatch(Context ctx, Object adapter, int[] ids, int mask) {
        try {
            RepeatCore.setContext(ctx);
            ContentResolver resolver = ctx.getContentResolver();
            int ok = 0;
            for (int id : ids) {
                Object alarm = XposedHelpers.callStaticMethod(
                        sAlarmHelperClass, "getAlarm", resolver, id);
                if (alarm == null) {
                    continue;
                }
                Object daysOfWeek = XposedHelpers.newInstance(sDaysClass, mask);
                XposedHelpers.setObjectField(alarm, "daysOfWeek", daysOfWeek);
                XposedHelpers.callStaticMethod(sAlarmHelperClass, "setAlarm", ctx, alarm);
                ok++;
            }
            XposedHelpers.callMethod(adapter, "finishActionMode");
            Toast.makeText(ctx, "已批量更新 " + ok + " 个闹钟的重复规则",
                    Toast.LENGTH_SHORT).show();
            XposedBridge.log("MonthRepeat: batch applied " + ok + " mask=" + mask);
        } catch (Throwable t) {
            XposedBridge.log("MonthRepeat: batch error");
            XposedBridge.log(t);
        }
    }

    /* ---------------- DaysOfWeek ---------------- */

    private void hookDaysOfWeek() throws Throwable {
        XposedHelpers.findAndHookMethod(sDaysClass, "toString", Context.class, boolean.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            RepeatCore.setContext((Context) param.args[0]);
                            int days = XposedHelpers.getIntField(param.thisObject, "mDays");
                            if (RepeatCore.isCustom(days)) {
                                param.setResult(RepeatCore.label(days));
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(sDaysClass, "getNextAlarm", Context.class, Calendar.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            RepeatCore.setContext((Context) param.args[0]);
                            int days = XposedHelpers.getIntField(param.thisObject, "mDays");
                            if (!RepeatCore.isCustom(days)) {
                                return;
                            }
                            int offset = RepeatCore.nextOffset(days, (Calendar) param.args[1]);
                            if (offset >= 0) {
                                param.setResult(offset);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });

        XposedHelpers.findAndHookMethod(sDaysClass, "getAlarmType", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    int days = XposedHelpers.getIntField(param.thisObject, "mDays");
                    if (RepeatCore.isCustom(days)) {
                        param.setResult(5);
                    }
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /* ---------------- 适配器 ---------------- */

    private void hookRepeatAdapter() throws Throwable {
        XposedHelpers.findAndHookMethod(sAdapterClass, "setData", ArrayList.class, boolean.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            if ((Boolean) param.args[1]) {
                                return; // 就寝闹钟不加
                            }
                            ArrayList list = (ArrayList) param.args[0];
                            if (list == null) {
                                return;
                            }
                            if (!hasMagic(list, MAGIC_MONTH)) {
                                addItem(list, MAGIC_MONTH);
                            }
                            if (!hasMagic(list, MAGIC_ALT_SMALL)) {
                                addItem(list, MAGIC_ALT_SMALL);
                            }
                            if (!hasMagic(list, MAGIC_ALT_BIG)) {
                                addItem(list, MAGIC_ALT_BIG);
                            }
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Object adapter = param.thisObject;
                            View list = recyclerOf(adapter);
                            if (list == null) {
                                XposedBridge.log("MonthRepeat: recycler null");
                                return;
                            }
                            attach(list);
                            sweep(list, adapter);
                            scheduleSweep(list);
                            XposedBridge.log("MonthRepeat: setData done");
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                    }
                });

        XposedBridge.hookAllConstructors(sControllerClass, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object adapter = XposedHelpers.getObjectField(
                            param.thisObject, "mAlarmRepeatAdapter");
                    View list = recyclerOf(adapter);
                    if (list == null) {
                        XposedBridge.log("MonthRepeat: ctrl recycler null");
                        return;
                    }
                    attach(list);
                    scheduleSweep(list);
                    XposedBridge.log("MonthRepeat: controller hooked");
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });

        // 官方在选完一项后会再调一次 setRepeatItemChecked，别让官方行跟着亮
        XposedHelpers.findAndHookMethod(sAdapterClass, "setRepeatItemChecked", int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (RepeatCore.isCustom(currentMask())) {
                                XposedHelpers.setStaticIntField(sAdapterClass, "mCheckedItem", -1);
                                XposedHelpers.callMethod(param.thisObject, "notifyDataSetChanged");
                                XposedBridge.log("MonthRepeat: force uncheck official");
                            }
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                    }
                });

        XposedBridge.hookAllMethods(sAdapterClass, "onBindViewHolder", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    if (param.args.length != 2) {
                        return;
                    }
                    Object holder = param.args[0];
                    View itemView = (View) XposedHelpers.getObjectField(holder, "itemView");
                    int position = (Integer) param.args[1];
                    int magic = magicAt(param.thisObject, position);
                    if (magic == 0) {
                        return;
                    }
                    bindOurRow(itemView, magic, param.thisObject);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });
    }

    private static View recyclerOf(Object adapter) {
        try {
            return (View) XposedHelpers.getObjectField(adapter, "mRecyclerView");
        } catch (Throwable t) {
            return null;
        }
    }

    private static void attach(final View list) {
        if (sAttached.containsKey(list)) {
            return;
        }
        sAttached.put(list, list);
        list.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int or, int ob) {
                Object adapter = XposedHelpers.callMethod(list, "getAdapter");
                sweep(list, adapter);
            }
        });
        XposedBridge.log("MonthRepeat: layout listener attached");
    }

    private static void scheduleSweep(final View list) {
        for (int i = 0; i < 8; i++) {
            final long delay = 80L + i * 120L;
            list.postDelayed(new Runnable() {
                @Override
                public void run() {
                    Object cur = XposedHelpers.callMethod(list, "getAdapter");
                    sweep(list, cur);
                }
            }, delay);
        }
    }

    private static void addItem(ArrayList list, int magic) {
        Object bean = XposedHelpers.newInstance(sBeanClass);
        XposedHelpers.setIntField(bean, "repeatType", TYPE_SELF_DEFINE);
        XposedHelpers.setIntField(bean, "groupId", 1);
        XposedHelpers.setIntField(bean, "color", magic);
        list.add(bean);
    }

    private static boolean hasMagic(ArrayList list, int magic) {
        for (Object item : list) {
            try {
                if (XposedHelpers.getIntField(item, "color") == magic) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static int magicAt(Object adapter, int position) {
        if (adapter == null) {
            return 0;
        }
        try {
            ArrayList list = (ArrayList) XposedHelpers.getObjectField(adapter, "dataList");
            if (position < 0 || position >= list.size()) {
                return 0;
            }
            return XposedHelpers.getIntField(list.get(position), "color");
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 拿不到适配器数据时按位置兜底：7/8/9 是我们追加的三行。 */
    private static int fallbackMagic(int pos) {
        if (pos == 7) {
            return MAGIC_MONTH;
        }
        if (pos == 8) {
            return MAGIC_ALT_SMALL;
        }
        if (pos == 9) {
            return MAGIC_ALT_BIG;
        }
        return 0;
    }

    /* ---------------- 扫描改写 ---------------- */

    private static void sweep(View list, Object adapter) {
        try {
            int count = (Integer) XposedHelpers.callMethod(list, "getChildCount");
            int hit = 0;
            for (int i = 0; i < count; i++) {
                View child = (View) XposedHelpers.callMethod(list, "getChildAt", i);
                int pos = (Integer) XposedHelpers.callMethod(
                        list, "getChildAdapterPosition", child);
                int magic = magicAt(adapter, pos);
                if (magic == 0) {
                    magic = fallbackMagic(pos);
                }
                if (magic == 0) {
                    hideOfficialCheck(child);
                    continue;
                }
                bindOurRow(child, magic, adapter);
                hit++;
            }
            if (hit > 0) {
                XposedBridge.log("MonthRepeat: sweep children=" + count + " hit=" + hit);
            }
        } catch (Throwable t) {
            XposedBridge.log("MonthRepeat: sweep error");
            XposedBridge.log(t);
        }
    }

    /** 官方那条「自定义」在本模块生效时保持未选中，避免与我们的行同时亮勾。 */
    private static void hideOfficialCheck(View row) {
        try {
            TextView desc = findDesc(row);
            if (desc == null || !sLabelOfficial.contentEquals(desc.getText())) {
                return;
            }
            View checked = findChecked(row);
            if (checked != null) {
                checked.setVisibility(View.INVISIBLE);
            }
            desc.setTextColor(sColorNormal);
        } catch (Throwable ignored) {
        }
    }

    /* ---------------- 行内改写 ---------------- */

    private static void bindOurRow(View itemView, final int magic, final Object adapter) {
        Context ctx = itemView.getContext();
        RepeatCore.setContext(ctx);
        resolve(ctx);

        TextView desc = sIdDesc != 0 ? (TextView) itemView.findViewById(sIdDesc) : null;
        View item = sIdItem != 0 ? itemView.findViewById(sIdItem) : itemView;
        View button = sIdButton != 0 ? itemView.findViewById(sIdButton) : null;
        View checked = sIdChecked != 0 ? itemView.findViewById(sIdChecked) : null;
        if (desc == null) {
            desc = findDesc(itemView);
        }
        if (button == null) {
            button = findButton(itemView);
        }
        if (checked == null) {
            checked = findChecked(itemView);
        }
        if (desc == null) {
            return;
        }

        int mask = currentMask();
        boolean on;
        if (magic == MAGIC_MONTH) {
            on = RepeatCore.isMonth(mask);
            desc.setText(on ? "自定义按月 · " + shortSummary(mask) : "自定义按月");
        } else {
            boolean big = magic == MAGIC_ALT_BIG;
            on = RepeatCore.isAlt(mask) && RepeatCore.bigThisWeek(mask) == big;
            desc.setText(big ? "大小周制（本周休周六、日）" : "大小周制（本周休周日）");
        }
        desc.setTextColor(on ? sColorAccent : sColorNormal);
        if (checked != null) {
            checked.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }

        // 点整行：直接选中（大小周只改设置，不弹窗）
        View.OnClickListener rowClick = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    if (magic == MAGIC_MONTH) {
                        openMonthPicker(v.getContext(), adapter);
                    } else {
                        applyAlt(v.getContext(), adapter, magic == MAGIC_ALT_BIG);
                    }
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        };
        // 点右侧箭头：只预览，不改设置
        View.OnClickListener arrowClick = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    if (magic == MAGIC_MONTH) {
                        openMonthPicker(v.getContext(), adapter);
                    } else {
                        AltPreviewDialog.show(v.getContext(),
                                RepeatCore.encodeAlt(magic == MAGIC_ALT_BIG));
                    }
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        };
        itemView.setOnClickListener(rowClick);
        if (item != null && item != itemView) {
            item.setOnClickListener(rowClick);
        }
        desc.setOnClickListener(rowClick);
        if (button != null) {
            button.setOnClickListener(arrowClick);
        }
    }

    private static TextView findDesc(View root) {
        if (root instanceof TextView) {
            return (TextView) root;
        }
        if (!(root instanceof ViewGroup)) {
            return null;
        }
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            TextView tv = findDesc(group.getChildAt(i));
            if (tv != null) {
                return tv;
            }
        }
        return null;
    }

    private static View findButton(View root) {
        if (!(root instanceof ViewGroup)) {
            return null;
        }
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageButton) {
                return child;
            }
        }
        return null;
    }

    private static View findChecked(View root) {
        if (!(root instanceof ViewGroup)) {
            return null;
        }
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageView && !(child instanceof ImageButton)) {
                return child;
            }
        }
        return null;
    }

    private static String shortSummary(int mask) {
        Set<Integer> days = RepeatCore.daysOf(mask);
        if (days.isEmpty()) {
            return "";
        }
        if (days.size() > 4) {
            return "每月" + days.size() + "天";
        }
        StringBuilder sb = new StringBuilder("每月");
        int i = 0;
        for (Integer d : days) {
            if (i++ > 0) {
                sb.append('、');
            }
            sb.append(d);
        }
        return sb.append("日").toString();
    }

    private static void openMonthPicker(Context ctx, Object adapter) {
        int mask = currentMask();
        Set<Integer> initial = RepeatCore.isMonth(mask) ? RepeatCore.daysOf(mask) : null;
        PickerDialog.show(ctx, initial, new PickerDialog.Callback() {
            @Override
            public void onConfirm(Set<Integer> days) {
                apply(RepeatCore.encodeMonth(days), adapter);
            }
        });
    }

    private static void applyAlt(Context ctx, Object adapter, boolean bigThisWeek) {
        apply(RepeatCore.encodeAlt(bigThisWeek), adapter);
    }

    private static void apply(int mask, Object adapter) {
        try {
            if (mask == 0) {
                return;
            }
            Object daysOfWeek = XposedHelpers.newInstance(sDaysClass, mask);
            XposedHelpers.callStaticMethod(sControllerClass, "setRepeatDaysOfWeek", daysOfWeek);
            markBackValid();
            if (adapter != null) {
                try {
                    XposedHelpers.setStaticIntField(sAdapterClass, "mCheckedItem", -1);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
                XposedHelpers.callMethod(adapter, "notifyDataSetChanged");
                final View list = recyclerOf(adapter);
                if (list != null) {
                    list.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            Object cur = XposedHelpers.callMethod(list, "getAdapter");
                            sweep(list, cur);
                        }
                    }, 120L);
                }
            }
            XposedBridge.log("MonthRepeat: applied mask=" + mask);
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static void markBackValid() {
        try {
            XposedHelpers.setStaticBooleanField(sSetAlarmClass, "isBackValid", true);
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static int currentMask() {
        try {
            Object days = XposedHelpers.getStaticObjectField(sControllerClass, "mDaysOfWeek");
            return days == null ? 0 : XposedHelpers.getIntField(days, "mDays");
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void resolve(Context ctx) {
        if (sColorAccent != 0) {
            return;
        }
        try {
            sIdDesc = ctx.getResources().getIdentifier("self_define_desc", "id", PKG);
            sIdItem = ctx.getResources().getIdentifier("self_def_item", "id", PKG);
            sIdButton = ctx.getResources().getIdentifier("self_define_image_button", "id", PKG);
            sIdChecked = ctx.getResources().getIdentifier("self_define_checked", "id", PKG);
            int accentId = ctx.getResources().getIdentifier(
                    "repeat_checked_visible", "color", PKG);
            int normalId = ctx.getResources().getIdentifier(
                    "alarm_repeat_text_normal_color", "color", PKG);
            sColorAccent = accentId != 0 ? ctx.getColor(accentId)
                    : (isNight(ctx) ? 0xFF4C8DFF : 0xFF2F6BFF);
            sColorNormal = normalId != 0 ? ctx.getColor(normalId)
                    : (isNight(ctx) ? 0xFFFFFFFF : 0xFF1A1A1A);
            int labelId = ctx.getResources().getIdentifier(
                    "alarm_repeat_self_define", "string", PKG);
            if (labelId != 0) {
                sLabelOfficial = ctx.getString(labelId);
            }
            XposedBridge.log("MonthRepeat: ids " + sIdDesc + "," + sIdItem + ","
                    + sIdButton + "," + sIdChecked + " colors " + sColorAccent + "/"
                    + sColorNormal);
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static boolean isNight(Context ctx) {
        return (ctx.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}
