package com.sjm.deadlinekeeper.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.sjm.deadlinekeeper.model.Subtask;

import java.util.ArrayList;
import java.util.List;

public class SubtaskDao {

    private final DbHelper helper;

    public SubtaskDao(Context context) {
        this.helper = DbHelper.get(context);
    }

    public List<Subtask> listByTask(long taskId) {
        List<Subtask> result = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT _id, task_id, title, est_minutes, done FROM subtasks"
                        + " WHERE task_id = ? ORDER BY sort ASC, _id ASC",
                new String[]{String.valueOf(taskId)})) {
            while (c.moveToNext()) {
                Subtask s = new Subtask();
                s.id = c.getLong(0);
                s.taskId = c.getLong(1);
                s.title = c.getString(2);
                s.estMinutes = c.getInt(3);
                s.done = c.getInt(4) == 1;
                result.add(s);
            }
        }
        return result;
    }

    /** 整套替换：AI 重新拆解时先清掉旧的。 */
    public void replaceAll(long taskId, List<Subtask> items) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("subtasks", "task_id = ?", new String[]{String.valueOf(taskId)});
            int sort = 0;
            for (Subtask s : items) {
                ContentValues cv = new ContentValues();
                cv.put("task_id", taskId);
                cv.put("title", s.title);
                cv.put("est_minutes", s.estMinutes);
                cv.put("done", 0);
                cv.put("sort", sort++);
                db.insert("subtasks", null, cv);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public int setDone(long subtaskId, boolean done) {
        ContentValues cv = new ContentValues();
        cv.put("done", done ? 1 : 0);
        return helper.getWritableDatabase().update("subtasks", cv,
                "_id = ?", new String[]{String.valueOf(subtaskId)});
    }

    public int countByTask(long taskId) {
        try (Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM subtasks WHERE task_id = ? AND done = 0",
                new String[]{String.valueOf(taskId)})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }
}
