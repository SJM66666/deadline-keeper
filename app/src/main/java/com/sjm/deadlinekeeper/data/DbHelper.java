package com.sjm.deadlinekeeper.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * 本地数据库：courses / tasks / settings 三张表。
 * 第一版只用到这三张，subtasks、plans、reminders 在第二、三轮迭代中加入。
 */
public class DbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "deadline.db";
    private static final int DB_VERSION = 1;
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

        db.execSQL("CREATE TABLE tasks ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "course_id INTEGER,"
                + "title TEXT NOT NULL,"
                + "due_at INTEGER NOT NULL,"
                + "est_minutes INTEGER NOT NULL DEFAULT 0,"
                + "note TEXT,"
                + "status INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL,"
                + "updated_at INTEGER NOT NULL"
                + ")");

        db.execSQL("CREATE INDEX idx_tasks_due ON tasks(due_at)");

        db.execSQL("CREATE TABLE settings ("
                + "key TEXT PRIMARY KEY,"
                + "value TEXT"
                + ")");

        seed(db);
    }

    /** 首次安装写入示例数据，避免新用户打开是一片空白。 */
    private void seed(SQLiteDatabase db) {
        long now = System.currentTimeMillis();
        long day = 24L * 60 * 60 * 1000;

        long math = insertCourse(db, "高等数学", 0xFF2B4C7E);
        long english = insertCourse(db, "大学英语", 0xFF2E7D5B);
        long league = insertCourse(db, "团务工作", 0xFFC56A2E);

        insertTask(db, math, "第 5 章习题（1—12 题）", now - day + 3 * 60 * 60 * 1000L, 90,
                "上次错了 3 题，重点看第 8 题", now);
        insertTask(db, math, "第 6 章习题（1—10 题）", now + day, 90,
                "含两道证明题，先看例题", now);
        insertTask(db, league, "主题班会材料初稿", now + 2 * day, 120,
                "需要签到表、流程单、两张现场照片", now);
        insertTask(db, english, "Unit 3 听力作业", now + 3 * day, 40, "", now);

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
                            int estMinutes, String note, long now) {
        ContentValues cv = new ContentValues();
        cv.put("course_id", courseId);
        cv.put("title", title);
        cv.put("due_at", dueAt);
        cv.put("est_minutes", estMinutes);
        cv.put("note", note);
        cv.put("status", 0);
        cv.put("created_at", now);
        cv.put("updated_at", now);
        db.insert("tasks", null, cv);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 第一版只有 v1，后续升级在此按版本号逐步迁移。
    }
}
