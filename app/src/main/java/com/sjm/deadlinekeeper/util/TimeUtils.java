package com.sjm.deadlinekeeper.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** 时间格式化与剩余时间判断，全部按手机本地时区计算。 */
public final class TimeUtils {

    private TimeUtils() {
    }

    public static LocalDateTime toLocal(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime();
    }

    /** 12月21日 23:59 */
    public static String formatDateTime(long millis) {
        LocalDateTime dt = toLocal(millis);
        return String.format(Locale.CHINA, "%d月%d日 %02d:%02d",
                dt.getMonthValue(), dt.getDayOfMonth(), dt.getHour(), dt.getMinute());
    }

    /** 12月21日 */
    public static String formatDate(long millis) {
        LocalDateTime dt = toLocal(millis);
        return String.format(Locale.CHINA, "%d月%d日", dt.getMonthValue(), dt.getDayOfMonth());
    }

    public static long daysUntil(long dueAt) {
        LocalDate today = LocalDate.now();
        LocalDate due = toLocal(dueAt).toLocalDate();
        return ChronoUnit.DAYS.between(today, due);
    }

    /** 还剩 3 天 / 明天 / 今天到期 / 已逾期 2 天 */
    public static String remainingText(long dueAt) {
        long days = daysUntil(dueAt);
        boolean passed = dueAt < System.currentTimeMillis();
        if (days < 0) {
            return "已逾期 " + (-days) + " 天";
        }
        if (days == 0) {
            return passed ? "今天已过截止" : "今天到期";
        }
        if (days == 1) {
            return "明天到期";
        }
        return "还剩 " + days + " 天";
    }

    public static boolean isOverdue(long dueAt, int status) {
        return status == 0 && dueAt < System.currentTimeMillis();
    }

    /** 48 小时内算紧急。 */
    public static boolean isUrgent(long dueAt, int status) {
        if (status != 0) {
            return false;
        }
        return daysUntil(dueAt) <= 1;
    }

    public static String minutesText(int minutes) {
        if (minutes <= 0) {
            return "未估时";
        }
        if (minutes < 60) {
            return minutes + " 分钟";
        }
        float hours = minutes / 60f;
        return String.format(Locale.CHINA, "%.1f 小时", hours);
    }
}
