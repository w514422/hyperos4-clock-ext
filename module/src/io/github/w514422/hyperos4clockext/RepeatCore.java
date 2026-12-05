package io.github.w514422.hyperos4clockext;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 三类自定义重复的编码与调度：
 *  - 自定义按月：bit10 标记 + bit11..18 注册表 id（对应「每月几号」集合）
 *  - 大小周制：  bit19 标记 + bit20 相位（哪一周是「大周」）
 * 两者都用 Alarm.DaysOfWeek 的 int 值承载，随闹钟一起入库，不改数据库。
 */
public final class RepeatCore {

    public static final int MONTH_FLAG = 1 << 10;
    public static final int ALT_FLAG = 1 << 19;
    public static final int ALT_PARITY_BIT = 1 << 20;

    private static final int ID_SHIFT = 11;
    private static final int ID_MAX = 255;
    private static final String PREF_NAME = "dc_monthrepeat_v1";
    private static final String KEY_NEXT = "next_id";
    private static final String KEY_PREFIX = "s";

    private static Context sContext;
    private static final HashMap<Integer, String> CACHE = new HashMap<>();

    private RepeatCore() {
    }

    public static void setContext(Context context) {
        if (context != null && sContext == null) {
            sContext = context.getApplicationContext();
        }
    }

    public static Context context() {
        if (sContext != null) {
            return sContext;
        }
        try {
            Class<?> helper = Class.forName("android.app.AndroidAppHelper");
            Object app = helper.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                sContext = ((Context) app).getApplicationContext();
            }
        } catch (Throwable ignored) {
        }
        return sContext;
    }

    private static SharedPreferences prefs() {
        Context ctx = context();
        return ctx == null ? null : ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isMonth(int days) {
        return (days & MONTH_FLAG) != 0;
    }

    public static boolean isAlt(int days) {
        return (days & ALT_FLAG) != 0;
    }

    public static boolean isCustom(int days) {
        return isMonth(days) || isAlt(days);
    }

    /* ---------------- 自定义按月 ---------------- */

    public static Set<Integer> daysOf(int days) {
        Set<Integer> result = new LinkedHashSet<>();
        if (!isMonth(days)) {
            return result;
        }
        int id = (days >> ID_SHIFT) & 0xFF;
        String raw = CACHE.get(id);
        if (raw == null) {
            SharedPreferences p = prefs();
            if (p != null) {
                raw = p.getString(KEY_PREFIX + id, null);
            }
            if (raw != null) {
                CACHE.put(id, raw);
            }
        }
        if (raw == null) {
            return result;
        }
        for (String part : raw.split(",")) {
            try {
                int day = Integer.parseInt(part.trim());
                if (day >= 1 && day <= 31) {
                    result.add(day);
                }
            } catch (Throwable ignored) {
            }
        }
        return result;
    }

    public static int encodeMonth(Set<Integer> days) {
        if (days == null || days.isEmpty()) {
            return 0;
        }
        String raw = join(days);
        for (Map.Entry<Integer, String> entry : CACHE.entrySet()) {
            if (raw.equals(entry.getValue())) {
                return MONTH_FLAG | (entry.getKey() << ID_SHIFT);
            }
        }
        SharedPreferences p = prefs();
        int id = p == null ? CACHE.size() : p.getInt(KEY_NEXT, 0);
        int start = id;
        while (id <= ID_MAX && (CACHE.containsKey(id) || (p != null && p.contains(KEY_PREFIX + id)))) {
            id++;
        }
        if (id > ID_MAX) {
            id = 0;
            while ((CACHE.containsKey(id) || (p != null && p.contains(KEY_PREFIX + id))) && id < start) {
                id++;
            }
        }
        CACHE.put(id, raw);
        if (p != null) {
            p.edit().putString(KEY_PREFIX + id, raw)
                    .putInt(KEY_NEXT, (id + 1) % (ID_MAX + 1)).apply();
        }
        return MONTH_FLAG | (id << ID_SHIFT);
    }

    private static String join(Set<Integer> days) {
        StringBuilder sb = new StringBuilder();
        for (Integer d : days) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(d);
        }
        return sb.toString();
    }

    /* ---------------- 大小周制 ---------------- */

    /** 以 1970-01-05（周一）为基准的周序号。 */
    public static int weekIndex(Calendar calendar) {
        return weekIndexOf(LocalDate.of(calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH)));
    }

    public static int weekIndexOf(LocalDate date) {
        return (int) Math.floorDiv(date.toEpochDay() + 3L, 7L);
    }

    /** 某一天在大小周模式下是否响铃（大周休周六日，小周只休周日）。 */
    public static boolean isRingDay(int mask, int year, int month0, int day) {
        int parity = (mask >> 20) & 1;
        LocalDate date = LocalDate.of(year, month0 + 1, day);
        boolean big = (weekIndexOf(date) & 1) == parity;
        int dow = date.getDayOfWeek().getValue(); // 1=周一 ... 6=周六 7=周日
        return dow <= 5 || (dow == 6 && !big);
    }

    /** bigThisWeek：本周是否「大周」（休周六、日）。 */
    public static int encodeAlt(boolean bigThisWeek) {
        int week = weekIndex(Calendar.getInstance());
        int parity = bigThisWeek ? (week & 1) : ((week + 1) & 1);
        return ALT_FLAG | (parity << 20);
    }

    public static boolean bigThisWeek(int mask) {
        int parity = (mask >> 20) & 1;
        return (weekIndex(Calendar.getInstance()) & 1) == parity;
    }

    public static int nextAltOffset(int mask, Calendar calendar) {
        int parity = (mask >> 20) & 1;
        Calendar probe = (Calendar) calendar.clone();
        for (int offset = 0; offset <= 14; offset++) {
            int week = weekIndex(probe);
            boolean big = (week & 1) == parity;
            int dow = probe.get(Calendar.DAY_OF_WEEK);
            boolean workday = (dow >= Calendar.MONDAY && dow <= Calendar.FRIDAY)
                    || (dow == Calendar.SATURDAY && !big);
            if (workday) {
                return offset;
            }
            probe.add(Calendar.DAY_OF_MONTH, 1);
        }
        return -1;
    }

    /* ---------------- 显示与调度 ---------------- */

    public static String label(int days) {
        if (isMonth(days)) {
            Set<Integer> set = daysOf(days);
            if (set.isEmpty()) {
                return "按月自定义";
            }
            if (set.size() > 6) {
                List<Integer> first = new ArrayList<>(set);
                StringBuilder sb = new StringBuilder("每月").append(set.size()).append("天（");
                for (int i = 0; i < 3; i++) {
                    if (i > 0) {
                        sb.append('、');
                    }
                    sb.append(first.get(i));
                }
                return sb.append("…）").toString();
            }
            StringBuilder sb = new StringBuilder("每月");
            int i = 0;
            for (Integer d : set) {
                if (i++ > 0) {
                    sb.append('、');
                }
                sb.append(d);
            }
            return sb.append("日").toString();
        }
        if (isAlt(days)) {
            return bigThisWeek(days) ? "大小周制（本周休周六、日）" : "大小周制（本周休周日）";
        }
        return "";
    }

    public static int nextOffset(int mask, Calendar calendar) {
        if (isMonth(mask)) {
            Set<Integer> set = daysOf(mask);
            if (set.isEmpty()) {
                return -1;
            }
            Calendar probe = (Calendar) calendar.clone();
            for (int offset = 0; offset <= 400; offset++) {
                if (set.contains(probe.get(Calendar.DAY_OF_MONTH))) {
                    return offset;
                }
                probe.add(Calendar.DAY_OF_MONTH, 1);
            }
            return -1;
        }
        if (isAlt(mask)) {
            return nextAltOffset(mask, calendar);
        }
        return -1;
    }
}
