package com.sjm.deadlinekeeper.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/**
 * 示例数据。两套：
 * insertBasic —— 首次安装时写入的 4 条，够看出列表长什么样；
 * loadFull —— 引导页里"一键载入示例"写入的完整样例，含已完成、已逾期、子任务，用来演示复盘统计。
 */
public final class DemoData {

    private static final long DAY = 24L * 60 * 60 * 1000L;
    private static final long HOUR = 60L * 60 * 1000L;

    private DemoData() {
    }

    public static boolean hasFullDemo(Context context) {
        SQLiteDatabase db = DbHelper.get(context).getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT value FROM settings WHERE key = 'demo_loaded'", null)) {
            return c.moveToFirst();
        }
    }

    /** 载入完整示例：4 门课、9 条任务（含已完成/逾期）、1 组子任务。已载入过返回 false。 */
    public static boolean loadFull(Context context) {
        if (hasFullDemo(context)) {
            return false;
        }
        SQLiteDatabase db = DbHelper.get(context).getWritableDatabase();
        long now = System.currentTimeMillis();

        long math = course(db, "高等数学", 0xFF2B4C7E);
        long english = course(db, "大学英语", 0xFF2E7D5B);
        long league = course(db, "团务工作", 0xFFC56A2E);
        long python = course(db, "Python 程序设计", 0xFF7B4B94);

        task(db, math, "第 7 章习题（1—14 题）", now - 2 * DAY, 90, 2, 130, now - DAY,
                "重点是级数收敛判断", now);
        task(db, math, "第 8 章习题（1—12 题）", now - DAY - 3 * HOUR, 90, 2, -1, 0,
                "逾期没做完，正好演示逾期分组", now);
        task(db, english, "Unit 4 听力作业", now - DAY, 40, 1, 35, now - 20 * HOUR, "", now);
        task(db, english, "作文第一稿", now + DAY, 60, 1, -1, 0, "题目写校园生活", now);
        task(db, python, "课程设计：图书管理系统", now + 3 * DAY, 300, 2, -1, 0,
                "要交源码、说明文档和演示视频", now);
        task(db, python, "实验 3 报告", now + 2 * DAY, 120, 1, -1, 0, "", now);
        task(db, league, "主题班会材料终稿", now + 2 * DAY, 120, 2, -1, 0,
                "需要签到表、流程单、现场照片", now);
        task(db, league, "团日活动总结（上交学院）", now + 4 * DAY, 90, 1, -1, 0, "", now);
        task(db, null, "整理下周课表与空闲时间", now + DAY, 30, 0, -1, 0, "顺带看看哪几天晚上有空", now);

        long design = findTaskId(db, "课程设计：图书管理系统");
        if (design > 0) {
            subtask(db, design, "读需求，列功能清单与数据表", 45, 0);
            subtask(db, design, "搭界面骨架（列表 + 详情 + 表单）", 90, 0);
            subtask(db, design, "写增删改查与本地存储", 90, 0);
            subtask(db, design, "补说明文档与截图", 45, 0);
            subtask(db, design, "录 3 分钟演示视频", 30, 0);
        }

        put(db, "demo_loaded", "1");
        put(db, "seeded", "1");
        return true;
    }

    private static long findTaskId(SQLiteDatabase db, String title) {
        try (Cursor c = db.rawQuery("SELECT _id FROM tasks WHERE title = ? LIMIT 1",
                new String[]{title})) {
            return c.moveToFirst() ? c.getLong(0) : -1;
        }
    }

    private static long course(SQLiteDatabase db, String name, int color) {
        try (Cursor c = db.rawQuery("SELECT _id FROM courses WHERE name = ? LIMIT 1",
                new String[]{name})) {
            if (c.moveToFirst()) {
                return c.getLong(0);
            }
        }
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("color", color);
        return db.insert("courses", null, cv);
    }

    private static void task(SQLiteDatabase db, Long courseId, String title, long dueAt,
                             int est, int priority, int actual, long doneAt, String note, long now) {
        ContentValues cv = new ContentValues();
        if (courseId != null) {
            cv.put("course_id", courseId);
        }
        cv.put("title", title);
        cv.put("due_at", dueAt);
        cv.put("est_minutes", est);
        cv.put("priority", priority);
        cv.put("actual_minutes", actual);
        cv.put("note", note);
        cv.put("status", doneAt > 0 ? 1 : 0);
        cv.put("done_at", doneAt);
        cv.put("created_at", now);
        cv.put("updated_at", now);
        db.insert("tasks", null, cv);
    }

    private static void subtask(SQLiteDatabase db, long taskId, String title, int est, int sort) {
        ContentValues cv = new ContentValues();
        cv.put("task_id", taskId);
        cv.put("title", title);
        cv.put("est_minutes", est);
        cv.put("done", 0);
        cv.put("sort", sort);
        db.insert("subtasks", null, cv);
    }

    private static void put(SQLiteDatabase db, String key, String value) {
        ContentValues cv = new ContentValues();
        cv.put("key", key);
        cv.put("value", value);
        db.insertWithOnConflict("settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }
}
