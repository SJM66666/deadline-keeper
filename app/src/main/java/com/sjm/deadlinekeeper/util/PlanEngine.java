package com.sjm.deadlinekeeper.util;

import com.sjm.deadlinekeeper.model.Conflict;
import com.sjm.deadlinekeeper.model.Task;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 排期引擎：冲突检测、每日负荷、今日清单。
 * 刻意不依赖数据库，传入任务列表即可，方便在列表页、详情页、周视图复用同一套判断。
 */
public final class PlanEngine {

    /** 一天能投入的上限，超过算超载。 */
    public static final int DAILY_CAPACITY_MINUTES = 240;
    /** 同一天到期达到这个数量就算堆叠。 */
    public static final int STACK_THRESHOLD = 3;

    private static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA);

    private PlanEngine() {
    }

    /** 某一周里的负荷，从周一开始。 */
    public static class DayLoad {
        public final LocalDate date;
        public final List<Task> tasks = new ArrayList<>();
        public int minutes;

        DayLoad(LocalDate date) {
            this.date = date;
        }

        public boolean isOverloaded() {
            return minutes > DAILY_CAPACITY_MINUTES;
        }
    }

    public static LocalDate weekStartOf(LocalDate any) {
        return any.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /**
     * 两类冲突：
     * 1）工时重叠——把每件事看成占据 [截止时间 - 预估工时, 截止时间] 的一段，两段相交即冲突；
     * 2）同日堆叠——同一天到期 3 项及以上，或同一天同一门课 2 项及以上。
     */
    public static List<Conflict> detectConflicts(List<Task> tasks) {
        List<Task> pending = new ArrayList<>();
        for (Task t : tasks) {
            if (!t.isDone()) {
                pending.add(t);
            }
        }

        List<Conflict> result = new ArrayList<>();

        for (int i = 0; i < pending.size(); i++) {
            for (int j = i + 1; j < pending.size(); j++) {
                Task a = pending.get(i);
                Task b = pending.get(j);
                if (a.estMinutes <= 0 || b.estMinutes <= 0) {
                    continue;
                }
                if (a.workStart() < b.dueAt && b.workStart() < a.dueAt) {
                    Conflict c = new Conflict();
                    c.type = Conflict.TYPE_OVERLAP;
                    c.first = a;
                    c.second = b;
                    c.title = "工时重叠：" + shortOf(a) + " 与 " + shortOf(b);
                    c.detail = String.format(Locale.CHINA,
                            "两件事的预计工作时间挤在同一段：「%s」（%s 截止，%s）与「%s」（%s 截止，%s）。"
                                    + "至少把其中一件提前开工，否则总有一件赶不上。",
                            a.title, TimeUtils.formatDateTime(a.dueAt), TimeUtils.minutesText(a.estMinutes),
                            b.title, TimeUtils.formatDateTime(b.dueAt), TimeUtils.minutesText(b.estMinutes));
                    result.add(c);
                }
            }
        }

        Map<LocalDate, List<Task>> byDay = new TreeMap<>();
        for (Task t : pending) {
            LocalDate d = TimeUtils.toLocal(t.dueAt).toLocalDate();
            byDay.computeIfAbsent(d, k -> new ArrayList<>()).add(t);
        }
        for (Map.Entry<LocalDate, List<Task>> e : byDay.entrySet()) {
            List<Task> list = e.getValue();
            if (list.size() < 2) {
                continue;
            }
            int minutes = 0;
            Map<String, Integer> byCourse = new LinkedHashMap<>();
            for (Task t : list) {
                minutes += t.estMinutes;
                String key = t.courseName.isEmpty() ? "未分类" : t.courseName;
                byCourse.merge(key, 1, Integer::sum);
            }
            boolean stacked = list.size() >= STACK_THRESHOLD;
            String repeatedCourse = null;
            for (Map.Entry<String, Integer> ce : byCourse.entrySet()) {
                if (ce.getValue() >= 2) {
                    repeatedCourse = ce.getKey();
                    break;
                }
            }
            if (!stacked && repeatedCourse == null) {
                continue;
            }
            Conflict c = new Conflict();
            c.type = Conflict.TYPE_STACK;
            c.first = list.get(0);
            c.second = list.get(1);
            c.title = MD.format(e.getKey()) + " 有 " + list.size() + " 件事到期";
            StringBuilder sb = new StringBuilder();
            sb.append("合计预估 ").append(TimeUtils.minutesText(minutes))
                    .append("，一天可用时间按 ").append(TimeUtils.minutesText(DAILY_CAPACITY_MINUTES))
                    .append(" 算");
            if (minutes > DAILY_CAPACITY_MINUTES) {
                sb.append("，已经超载");
            }
            sb.append("。");
            if (repeatedCourse != null) {
                sb.append("其中「").append(repeatedCourse).append("」一天内有 ")
                        .append(byCourse.get(repeatedCourse)).append(" 件，注意别混在一起做。");
            }
            c.detail = sb.toString();
            result.add(c);
        }

        return result;
    }

    /** 本周 7 天的负荷，只统计未完成任务。 */
    public static List<DayLoad> weekLoad(List<Task> tasks, LocalDate weekStart) {
        List<DayLoad> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            days.add(new DayLoad(weekStart.plusDays(i)));
        }
        for (Task t : tasks) {
            if (t.isDone()) {
                continue;
            }
            LocalDate d = TimeUtils.toLocal(t.dueAt).toLocalDate();
            for (DayLoad day : days) {
                if (day.date.equals(d)) {
                    day.tasks.add(t);
                    day.minutes += t.estMinutes;
                    break;
                }
            }
        }
        return days;
    }

    /** 今日清单：今天到期的全部任务 + 已经逾期但还没完成的任务。 */
    public static List<Task> todayList(List<Task> tasks) {
        LocalDate today = LocalDate.now();
        List<Task> result = new ArrayList<>();
        for (Task t : tasks) {
            LocalDate d = TimeUtils.toLocal(t.dueAt).toLocalDate();
            if (d.equals(today) || t.isOverdue()) {
                result.add(t);
            }
        }
        return result;
    }

    /**
     * AI 建议：从没做完的任务里挑一件现在最该动手的。
     * 先看拖延（已逾期优先），再看截止远近（24 小时 / 48 小时 / 7 天内），同档再比优先级。
     */
    public static Task recommendNext(List<Task> tasks) {
        long now = System.currentTimeMillis();
        Task best = null;
        long bestScore = Long.MIN_VALUE;
        for (Task t : tasks) {
            if (t.isDone()) {
                continue;
            }
            long score = scoreOf(t, now);
            if (score > bestScore) {
                bestScore = score;
                best = t;
            }
        }
        return best;
    }

    private static long scoreOf(Task t, long now) {
        long rem = t.dueAt - now;
        long hour = 3600_000L;
        long score;
        if (rem < 0) {
            score = 1_000_000L + Math.min(-rem / hour, 500_000L);
        } else if (rem <= 24 * hour) {
            score = 60_000L;
        } else if (rem <= 48 * hour) {
            score = 40_000L;
        } else if (rem <= 7 * 24 * hour) {
            score = 20_000L;
        } else {
            score = 0L;
        }
        score += t.priority * 8_000L;
        return score;
    }

    /** 给推荐任务配一句理由：还剩多久 + 优先级 + 预估耗时。 */
    public static String adviceText(Task t) {
        StringBuilder sb = new StringBuilder();
        sb.append(TimeUtils.remainingText(t.dueAt));
        if (t.priority == Task.PRIORITY_HIGH) {
            sb.append(" · 优先级高");
        } else if (t.priority == Task.PRIORITY_MID) {
            sb.append(" · 优先级中");
        } else {
            sb.append(" · 优先级低");
        }
        if (t.estMinutes > 0) {
            sb.append(" · 预估 ").append(TimeUtils.minutesText(t.estMinutes));
        }
        return sb.toString();
    }

    private static String shortOf(Task t) {
        String s = t.title;
        return s.length() > 12 ? s.substring(0, 12) + "…" : s;
    }
}
