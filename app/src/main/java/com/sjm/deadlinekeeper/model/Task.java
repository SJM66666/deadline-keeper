package com.sjm.deadlinekeeper.model;

/** 一条课程任务。courseName / courseColor 由查询时关联 courses 表带出。 */
public class Task {

    public static final int STATUS_TODO = 0;
    public static final int STATUS_DONE = 1;

    public static final int PRIORITY_LOW = 0;
    public static final int PRIORITY_MID = 1;
    public static final int PRIORITY_HIGH = 2;

    public long id;
    public long courseId;
    public String courseName = "";
    public int courseColor = 0xFF6B7280;
    public String title = "";
    public long dueAt;
    public int estMinutes;
    public String note = "";
    public int status = STATUS_TODO;
    public int priority = PRIORITY_MID;
    public long createdAt;
    public long updatedAt;

    public boolean isDone() {
        return status == STATUS_DONE;
    }

    public boolean isOverdue() {
        return status == STATUS_TODO && dueAt < System.currentTimeMillis();
    }

    /** 高 / 中 / 低 */
    public String priorityText() {
        switch (priority) {
            case PRIORITY_HIGH:
                return "高";
            case PRIORITY_LOW:
                return "低";
            default:
                return "中";
        }
    }

    /** 工作时间窗起点：把工时倒推到截止时间之前。 */
    public long workStart() {
        return dueAt - estMinutes * 60_000L;
    }
}
