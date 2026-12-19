package com.sjm.deadlinekeeper.model;

/** AI 拆解出来的子任务。 */
public class Subtask {

    public long id;
    public long taskId;
    public String title = "";
    public int estMinutes;
    public boolean done;

    public Subtask() {
    }

    public Subtask(String title, int estMinutes) {
        this.title = title;
        this.estMinutes = estMinutes;
    }
}
