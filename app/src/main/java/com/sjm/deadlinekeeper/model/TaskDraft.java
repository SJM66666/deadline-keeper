package com.sjm.deadlinekeeper.model;

/** AI 从一段群通知里抽出来的一条任务草稿，导入前给人确认。 */
public class TaskDraft {

    public String title = "";
    public String course = "";
    public long dueAt;
    public int estMinutes = 30;
    public int priority = Task.PRIORITY_MID;
    /** 这条草稿是从原文哪一句来的，界面上显示出来方便核对。 */
    public String source = "";
    public boolean selected = true;
}
