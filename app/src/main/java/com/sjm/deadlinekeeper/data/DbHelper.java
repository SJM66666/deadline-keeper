package com.sjm.deadlinekeeper.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * 本地数据库。
 * v1：courses / tasks / settings
 * v2：tasks 增加 priority 列，新增 reminders（提醒记录）表
 */
public class DbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "deadline.db";
    private static final int DB_VERSION = 2;
    private static DbHelper instance;

    public static synchronized DbHelper get(Context context) {
        if (instance == null) {
            instance = new DbHelper(context.getApplicationContext());
        }
        return instance;
    }

    private DbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE courses ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "color INTEGER NOT NULL DEFAULT 0"
                + ")");

        createTasks(db);
        db.execSQL("CREATE INDEX idx_tasks_due ON tasks(due_at)");

        createReminders(db);

        db.execSQL("CREATE TABLE settings ("
                + "key TEXT PRIMARY KEY,"
                + "value TEXT"
                + ")");

        seed(db);
    }

    private void createTasks(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "course_id INTEGER,"
                + "title TEXT NOT NULL,"
                + "due_at INTEGER NOT NULL,"
                + "est_minutes INTEGER NOT NULL DEFAULT 0,"
                + "note TEXT,"
                + "status INTEGER NOT NULL DEFAULT 0,"
                + "priority INTEGER NOT NULL DEFAULT 1,"
                + "created_at INTEGER NOT NULL,"
                + "updated_at INTEGER NOT NULL"
                + ")");
    }

    /** 提醒记录：同一个任务的两条提醒（截止前 2 小时、到点）各占一行。 */
    private void createReminders(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE reminders ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "task_id INTEGER NOT NULL,"
                + "remind_at INTEGER NOT NULL,"
                + "kind INTEGER NOT NULL DEFAULT 0,"
                + "fired INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL"
                + ")");
        db.execSQL("CREATE INDEX idx_reminders_task ON reminders(task_id)");
        db.execSQL("CREATE INDEX idx_reminders_at ON reminders(remind_at)");
    }

    /** 首次安装写入示例数据，避免新用户打开是一片空白。 */
    private void seed(SQLiteDatabase db) {
        long now = System.currentTimeMillis();
        long day = 24L * 60 * 60 * 1000;

        long math = insertCourse(db, "高等数学", 0xFF2B4C7E);
        long english = insertCourse(db, "大学英语", 0xFF2E7D5B);
        long league = insertCourse(db, "团务工作", 0xFFC56A2E);

        insertTask(db, math, "第 5 章习题（1—12 题）", now - day + 3 * 60 * 60 * 1000L, 90, 2,
                "上次错了 3 题，重点看第 8 题", now);
        insertTask(db, math, "第 6 章习题（1—10 题）", now + day, 90, 2,
                "含两道证明题，先看例题", now);
        insertTask(db, league, "主题班会材料初稿", now + 2 * day, 120, 1,
                "需要签到表、流程单、两张现场照片", now);
        insertTask(db, english, "Unit 3 听力作业", now + 3 * day, 40, 0, "", now);

        ContentValues cv = new ContentValues();
        cv.put("key", "seeded");
        cv.put("value", "1");
        db.insert("settings", null, cv);
    }

    private long insertCourse(SQLiteDatabase db, String name, int color) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("color", color);
        return db.insert("courses", null, cv);
    }

    private void insertTask(SQLiteDatabase db, long courseId, String title, long dueAt,
                            int estMinutes, int priority, String note, long now) {
        ContentValues cv = new ContentValues();
        cv.put("course_id", courseId);
        cv.put("title", title);
        cv.put("due_at", dueAt);
        cv.put("est_minutes", estMinutes);
        cv.put("priority", priority);
        cv.put("note", note);
        cv.put("status", 0);
        cv.put("created_at", now);
        cv.put("updated_at", now);
        db.insert("tasks", null, cv);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN priority INTEGER NOT NULL DEFAULT 1");
            createReminders(db);
        }
    }
}
