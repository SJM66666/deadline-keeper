package com.sjm.deadlinekeeper.model;

/** 课程，用于给任务分组和着色。 */
public class Course {

    public long id;
    public String name;
    public int color;

    public Course(long id, String name, int color) {
        this.id = id;
        this.name = name;
        this.color = color;
    }

    @Override
    public String toString() {
        return name;
    }
}
