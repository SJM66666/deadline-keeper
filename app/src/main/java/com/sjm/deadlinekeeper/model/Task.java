package com.sjm.deadlinekeeper.model;

/** 一条课程任务。courseName / courseColor 由查询时关联 courses 表带出。 */
public class Task {

    public static final int STATUS_TODO = 0;
    public static final int STATUS_DONE = 1;

    public long id;
    public long courseId;
    public String courseName = "";
    public int courseColor = 0xFF6B7280;
    public String title = "";
    public long dueAt;
    public int estMinutes;
    public String note = "";
    public int status = STATUS_TODO;
    public long createdAt;
    public long updatedAt;

    public boolean isDone() {
        return status == STATUS_DONE;
    }
}
