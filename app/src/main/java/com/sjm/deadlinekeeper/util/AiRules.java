package com.sjm.deadlinekeeper.util;

import com.sjm.deadlinekeeper.model.Subtask;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.model.TaskDraft;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地"AI"规则引擎：没有配置在线模型时，抽取、估时、拆解都走这里。
 * 全部是确定性规则，答辩时能逐条解释"为什么抽出这条任务"，比黑盒接口更好讲。
 */
public final class AiRules {

    /** 课程 / 学科别名表：检索联想与抽取时的课程匹配都用它。 */
    private static final String[][] SYNONYMS = {
            {"高数", "高等数学", "高等数学A", "高等数学B"},
            {"线代", "线性代数"},
            {"概率论", "概统", "概率论与数理统计"},
            {"大物", "大学物理", "物理"},
            {"英语", "大学英语", "英语听说"},
            {"python", "Python", "Python 程序设计", "程序设计"},
            {"团务", "团务工作", "团支书", "团支部"},
            {"马原", "马克思主义基本原理"},
            {"思修", "思想道德与法治"},
            {"计组", "计算机组成原理"},
            {"数据结构", "数构"},
            {"数电", "数字电路"},
            {"模电", "模拟电路"}
    };

    private static final String[] HIGH_WORDS = {"考试", "交", "截止", "务必", "重要", "ddl", "提交", "答辩"};
    private static final String[] LOW_WORDS = {"有空", "尽量", "可选", "随意", "不急"};

    private static final Pattern P_MONTH_DAY = Pattern.compile("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]");
    private static final Pattern P_SLASH = Pattern.compile("(\\d{1,2})\\s*[/\\-]\\s*(\\d{1,2})(?!\\d)");
    private static final Pattern P_WEEK = Pattern.compile("(下)?(?:周|星期|礼拜)([一二三四五六日天])");
    private static final Pattern P_CLOCK = Pattern.compile("(上午|下午|晚上|中午|早)?\\s*(\\d{1,2})\\s*[:：点时]\\s*(\\d{1,2})?");
    private static final Pattern P_DAY_OFFSET = Pattern.compile("(今天|今日|明天|明日|后天|大后天)");

    private AiRules() {
    }

    // ---------------- 同义词 / 联想 ----------------

    /** 输入的词在别名表里命中时，返回整组写法；没命中返回只含自己的单元素组。 */
    public static List<String> expand(String token) {
        String t = token.trim().toLowerCase(Locale.CHINA);
        for (String[] group : SYNONYMS) {
            for (String member : group) {
                String m = member.toLowerCase(Locale.CHINA);
                if (m.equals(t) || m.contains(t) || t.contains(m)) {
                    return new ArrayList<>(Arrays.asList(group));
                }
            }
        }
        List<String> single = new ArrayList<>();
        single.add(token);
        return single;
    }

    /** 检索时的联想提示：输入"高数"给出"高等数学"，反之亦然。 */
    public static String suggestion(String token) {
        if (token == null || token.trim().isEmpty()) {
            return null;
        }
        String t = token.trim().toLowerCase(Locale.CHINA);
        for (String[] group : SYNONYMS) {
            boolean hit = false;
            for (String member : group) {
                String m = member.toLowerCase(Locale.CHINA);
                if (m.equals(t)) {
                    hit = true;
                    break;
                }
            }
            if (hit) {
                for (String member : group) {
                    if (!member.equalsIgnoreCase(token.trim())) {
                        return member;
                    }
                }
            }
        }
        return null;
    }

    public static List<List<String>> expandAll(List<String> tokens) {
        List<List<String>> groups = new ArrayList<>();
        for (String token : tokens) {
            groups.add(expand(token));
        }
        return groups;
    }

    // ---------------- 估时 ----------------

    /** 按标题里的关键词给一个初始估时，之后用户可以改。 */
    public static int estimate(String title) {
        String s = title == null ? "" : title;
        if (s.contains("论文") || s.contains("课程设计")) {
            return 240;
        }
        if (s.contains("报告") || s.contains("实验")) {
            return 120;
        }
        if (s.contains("PPT") || s.contains("ppt") || s.contains("演示") || s.contains("视频")) {
            return 90;
        }
        if (s.contains("复习") || s.contains("考试")) {
            return 90;
        }
        if (s.contains("习题") || s.contains("作业")) {
            return 60;
        }
        if (s.contains("听力")) {
            return 40;
        }
        if (s.contains("阅读") || s.contains("读")) {
            return 45;
        }
        if (s.contains("材料") || s.contains("总结") || s.contains("班会")) {
            return 60;
        }
        if (s.contains("整理") || s.contains("名单") || s.contains("签到")) {
            return 30;
        }
        return 45;
    }

    // ---------------- 拆解 ----------------

    /** 按任务类型给一套子任务模板，把总估时按比例分下去。 */
    public static List<Subtask> breakdown(String title, int totalMinutes) {
        String s = title == null ? "" : title;
        int total = totalMinutes > 0 ? totalMinutes : estimate(s);

        String[] steps;
        int[] weights;
        if (s.contains("课程设计") || s.contains("项目") || s.contains("系统")) {
            steps = new String[]{"读需求，列功能清单与数据表", "搭界面骨架", "写核心逻辑与本地存储", "补文档与截图", "录演示视频"};
            weights = new int[]{3, 4, 5, 2, 2};
        } else if (s.contains("论文") || s.contains("报告")) {
            steps = new String[]{"列提纲，定结构", "找资料并摘录要点", "写正文", "通读修改与格式检查"};
            weights = new int[]{2, 3, 6, 2};
        } else if (s.contains("PPT") || s.contains("ppt") || s.contains("演示")) {
            steps = new String[]{"定结构与页数", "写每页要点", "排版与配图", "试讲一遍"};
            weights = new int[]{2, 4, 3, 2};
        } else if (s.contains("习题") || s.contains("作业")) {
            steps = new String[]{"通读题目，标出不会的", "先做会的部分", "集中攻错题并订正"};
            weights = new int[]{2, 4, 3};
        } else if (s.contains("听力")) {
            steps = new String[]{"先做一遍", "对照原文订正", "复听薄弱段"};
            weights = new int[]{3, 2, 2};
        } else if (s.contains("复习") || s.contains("考试")) {
            steps = new String[]{"过一遍笔记与例题", "做一套题限时练", "整理错题"};
            weights = new int[]{4, 4, 2};
        } else {
            steps = new String[]{"先做 30 分钟，把最难的部分动起来", "完成主体", "检查与收尾"};
            weights = new int[]{1, 3, 1};
        }

        int sum = 0;
        for (int w : weights) {
            sum += w;
        }
        List<Subtask> result = new ArrayList<>();
        int used = 0;
        for (int i = 0; i < steps.length; i++) {
            int minutes = i == steps.length - 1 ? Math.max(5, total - used)
                    : Math.max(5, Math.round(total * weights[i] * 1f / sum));
            used += minutes;
            result.add(new Subtask(steps[i], minutes));
        }
        return result;
    }

    // ---------------- 粘贴抽取 ----------------

    /**
     * 从一段群通知里抽任务。
     * 步骤：按换行/分号切句 → 过滤寒暄与过短的行 → 解析日期时间 → 匹配课程与优先级 → 估时。
     * 一句都没抽到时返回空列表，由界面给出"没认出任务"的失败提示。
     */
    public static List<TaskDraft> extract(String raw, List<String> knownCourses) {
        List<TaskDraft> drafts = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return drafts;
        }
        String[] lines = raw.split("[\\n\\r；;]+");
        for (String line : lines) {
            String text = clean(line);
            if (text.length() < 5) {
                continue;
            }
            if (isBoilerplate(text)) {
                continue;
            }
            if (!looksLikeTask(text)) {
                continue;
            }

            TaskDraft draft = new TaskDraft();
            draft.source = text;

            long due = parseDue(text);
            String withoutTime = stripTime(text);
            String title = trimTitle(withoutTime);
            if (title.length() < 3) {
                title = trimTitle(text);
            }
            draft.title = title;
            draft.dueAt = due > 0 ? due : nextDefaultDue();
            draft.course = matchCourse(text, knownCourses);
            draft.estMinutes = estimate(text);
            draft.priority = guessPriority(text);
            drafts.add(draft);
        }
        return drafts;
    }

    /** 从一句话里解析截止时间，解析不出返回 0。 */
    public static long parseDue(String text) {
        LocalDate date = null;
        Matcher m = P_MONTH_DAY.matcher(text);
        if (m.find()) {
            int month = parseInt(m.group(1), 1);
            int day = parseInt(m.group(2), 1);
            date = safeDate(LocalDate.now().getYear(), month, day);
        }
        if (date == null) {
            m = P_SLASH.matcher(text);
            if (m.find()) {
                int month = parseInt(m.group(1), 1);
                int day = parseInt(m.group(2), 1);
                if (month >= 1 && month <= 12 && day >= 1 && day <= 31) {
                    date = safeDate(LocalDate.now().getYear(), month, day);
                    if (date != null && date.isBefore(LocalDate.now().minusDays(1))) {
                        date = date.plusYears(1);
                    }
                }
            }
        }
        if (date == null) {
            m = P_DAY_OFFSET.matcher(text);
            if (m.find()) {
                String word = m.group(1);
                switch (word) {
                    case "今天":
                    case "今日":
                        date = LocalDate.now();
                        break;
                    case "明天":
                    case "明日":
                        date = LocalDate.now().plusDays(1);
                        break;
                    case "后天":
                        date = LocalDate.now().plusDays(2);
                        break;
                    default:
                        date = LocalDate.now().plusDays(3);
                        break;
                }
            }
        }
        if (date == null) {
            m = P_WEEK.matcher(text);
            if (m.find()) {
                boolean nextWeek = m.group(1) != null;
                DayOfWeek target = dayOfWeek(m.group(2));
                LocalDate base = LocalDate.now();
                date = base.with(TemporalAdjusters.nextOrSame(target));
                if (nextWeek || date.isBefore(base)) {
                    date = base.with(TemporalAdjusters.next(target));
                    if (nextWeek) {
                        LocalDate nextMonday = base.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
                        date = nextMonday.with(TemporalAdjusters.nextOrSame(target));
                        if (date.isBefore(base)) {
                            date = date.plusWeeks(1);
                        }
                    }
                }
            }
        }

        LocalTime time = null;
        m = P_CLOCK.matcher(text);
        if (m.find()) {
            int hour = parseInt(m.group(2), -1);
            int minute = m.group(3) == null ? 0 : parseInt(m.group(3), 0);
            if (hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59) {
                String prefix = m.group(1);
                if (prefix != null && (prefix.contains("下午") || prefix.contains("晚上")) && hour < 12) {
                    hour += 12;
                }
                if (hour < 8) {
                    // "12点前交" 这类没有明确上下午的，按晚上算更符合学生习惯
                    hour += 12;
                }
                time = LocalTime.of(Math.min(hour, 23), minute);
            }
        }

        if (date == null) {
            return 0;
        }
        LocalTime finalTime = time == null ? LocalTime.of(23, 59) : time;
        LocalDateTime ldt = LocalDateTime.of(date, finalTime);
        if (ldt.isBefore(LocalDateTime.now()) && date.equals(LocalDate.now()) && time != null) {
            // 今天但时间已过，顺延到明天同一时刻
            ldt = ldt.plusDays(1);
        }
        return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /** 把时间表达从标题里剥掉，剩下的才是任务名。 */
    public static String stripTime(String text) {
        String s = text;
        s = P_MONTH_DAY.matcher(s).replaceAll("");
        s = P_DAY_OFFSET.matcher(s).replaceAll("");
        s = P_WEEK.matcher(s).replaceAll("");
        s = P_CLOCK.matcher(s).replaceAll("");
        s = P_SLASH.matcher(s).replaceAll("");
        s = s.replaceAll("[（(]\\s*[）)]", "");
        s = s.replaceAll("[，,。\\.·、:：]+", "·");
        return s;
    }

    public static String trimTitle(String text) {
        String s = clean(text);
        s = s.replaceAll("^[·\\-*•\\d\\.、)）\\s]+", "");
        s = s.replaceAll("(之前交|前交|前提交|之前提交|截止|前截止|前)$", "");
        s = s.replaceAll("[，,。；;：:、\\s]+$", "");
        if (s.length() > 30) {
            s = s.substring(0, 30);
        }
        return s;
    }

    public static String matchCourse(String text, List<String> knownCourses) {
        String lower = text.toLowerCase(Locale.CHINA);
        if (knownCourses != null) {
            for (String name : knownCourses) {
                if (name.isEmpty()) {
                    continue;
                }
                if (lower.contains(name.toLowerCase(Locale.CHINA))) {
                    return name;
                }
                for (String alias : expand(name)) {
                    if (lower.contains(alias.toLowerCase(Locale.CHINA))) {
                        return name;
                    }
                }
            }
        }
        for (String[] group : SYNONYMS) {
            for (String member : group) {
                if (lower.contains(member.toLowerCase(Locale.CHINA))) {
                    return group[group.length - 1];
                }
            }
        }
        return "";
    }

    public static int guessPriority(String text) {
        String lower = text.toLowerCase(Locale.CHINA);
        for (String w : LOW_WORDS) {
            if (lower.contains(w)) {
                return Task.PRIORITY_LOW;
            }
        }
        for (String w : HIGH_WORDS) {
            if (lower.contains(w)) {
                return Task.PRIORITY_HIGH;
            }
        }
        return Task.PRIORITY_MID;
    }

    // ---------------- 内部工具 ----------------

    private static boolean looksLikeTask(String text) {
        if (P_MONTH_DAY.matcher(text).find() || P_DAY_OFFSET.matcher(text).find()
                || P_WEEK.matcher(text).find()) {
            return true;
        }
        String[] verbs = {"交", "做", "写", "看", "复习", "准备", "完成", "整理", "预习", "背", "练", "提交", "发"};
        for (String v : verbs) {
            if (text.contains(v)) {
                return true;
            }
        }
        return text.contains("作业") || text.contains("习题") || text.contains("报告");
    }

    private static boolean isBoilerplate(String text) {
        String[] noise = {"通知如下", "各位同学", "大家好", "收到请回复", "谢谢", "以上", "详见附件",
                "同学们好", "请注意", "温馨提示", "群公告"};
        for (String n : noise) {
            if (text.equals(n) || (text.length() < 12 && text.contains(n))) {
                return true;
            }
        }
        return false;
    }

    private static String clean(String line) {
        if (line == null) {
            return "";
        }
        String s = line.trim();
        s = s.replaceAll("[\\uD800-\\uDFFF]", "");
        s = s.replaceAll("\\s+", " ");
        return s;
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }

    private static LocalDate safeDate(int year, int month, int day) {
        try {
            return LocalDate.of(year, month, day);
        } catch (Exception e) {
            return null;
        }
    }

    /** 一句话里没有日期时的兜底：明天 22:00。 */
    private static long nextDefaultDue() {
        LocalDateTime ldt = LocalDateTime.of(LocalDate.now().plusDays(1), LocalTime.of(22, 0));
        return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static DayOfWeek dayOfWeek(String cn) {
        switch (cn) {
            case "一":
                return DayOfWeek.MONDAY;
            case "二":
                return DayOfWeek.TUESDAY;
            case "三":
                return DayOfWeek.WEDNESDAY;
            case "四":
                return DayOfWeek.THURSDAY;
            case "五":
                return DayOfWeek.FRIDAY;
            case "六":
                return DayOfWeek.SATURDAY;
            default:
                return DayOfWeek.SUNDAY;
        }
    }

    /** 只保留去重后的关键词组，检索用。 */
    public static List<List<String>> uniqueGroups(List<List<String>> groups) {
        List<List<String>> result = new ArrayList<>();
        for (List<String> g : groups) {
            Set<String> set = new LinkedHashSet<>(g);
            result.add(new ArrayList<>(set));
        }
        return result;
    }
}
