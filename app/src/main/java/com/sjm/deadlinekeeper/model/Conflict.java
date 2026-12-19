package com.sjm.deadlinekeeper.model;

/** 一处排期冲突。两类：工时重叠、同日堆叠。 */
public class Conflict {

    public static final int TYPE_OVERLAP = 1;   // 两件事的预计工作时间段重叠
    public static final int TYPE_STACK = 2;     // 同一天到期任务过多

    public int type;
    public String title;
    public String detail;
    public Task first;
    public Task second;

    public boolean isOverlap() {
        return type == TYPE_OVERLAP;
    }
}
