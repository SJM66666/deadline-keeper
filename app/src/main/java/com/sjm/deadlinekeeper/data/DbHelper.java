package com.sjm.deadlinekeeper.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * 本地数据库。
 * v1：courses / tasks / settings
 * v2：tasks 增加 priority 列，新增 reminders（提醒记录）表
 * v3：tasks 增加 actual_minutes、done_at，新增 subtasks（AI 拆解出的子任务）
 */
public class DbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "deadline.db";
    private static final int DB_VERSION = 3;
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
        createSubtasks(db);

        db.execSQL("CREATE TABLE settings ("
                + "key TEXT PRIMARY KEY,"
                + "value TEXT"
                + ")");
    }

    private void createTasks(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "course_id INTEGER,"
                + "title TEXT NOT NULL,"
                + "due_at INTEGER NOT NULL,"
                + "est_minutes INTEGER NOT NULL DEFAULT 0,"
                + "actual_minutes INTEGER NOT NULL DEFAULT -1,"
                + "note TEXT,"
                + "status INTEGER NOT NULL DEFAULT 0,"
                + "priority INTEGER NOT NULL DEFAULT 1,"
                + "done_at INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL,"
                + "updated_at INTEGER NOT NULL"
                + ")");
    }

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

    /** AI 拆解出的子任务：一门大任务拆成几条，可以逐条勾掉。 */
    private void createSubtasks(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE subtasks ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "task_id INTEGER NOT NULL,"
                + "title TEXT NOT NULL,"
                + "est_minutes INTEGER NOT NULL DEFAULT 0,"
                + "done INTEGER NOT NULL DEFAULT 0,"
                + "sort INTEGER NOT NULL DEFAULT 0"
                + ")");
        db.execSQL("CREATE INDEX idx_subtasks_task ON subtasks(task_id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN priority INTEGER NOT NULL DEFAULT 1");
            createReminders(db);
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN actual_minutes INTEGER NOT NULL DEFAULT -1");
            db.execSQL("ALTER TABLE tasks ADD COLUMN done_at INTEGER NOT NULL DEFAULT 0");
            createSubtasks(db);
            // 老版本里已完成的记录没有完成时间，补成最后更新时间，复盘统计才有得算。
            db.execSQL("UPDATE tasks SET done_at = updated_at WHERE status = 1 AND done_at = 0");
        }
    }
}
