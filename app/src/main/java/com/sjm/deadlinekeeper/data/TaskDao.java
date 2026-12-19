package com.sjm.deadlinekeeper.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.sjm.deadlinekeeper.model.Task;

import java.util.ArrayList;
import java.util.List;

public class TaskDao {

    public static final String SORT_DUE = "due";
    public static final String SORT_COURSE = "course";

    private static final String BASE_SELECT =
            "SELECT t._id, t.course_id, t.title, t.due_at, t.est_minutes, t.note, t.status,"
                    + " t.created_at, t.updated_at, c.name AS course_name, c.color AS course_color"
                    + " FROM tasks t LEFT JOIN courses c ON c._id = t.course_id ";

    private final DbHelper helper;

    public TaskDao(Context context) {
        this.helper = DbHelper.get(context);
    }

    public List<Task> listAll(String sortMode) {
        String order = SORT_COURSE.equals(sortMode)
                ? " ORDER BY t.status ASC, c.name ASC, t.due_at ASC"
                : " ORDER BY t.status ASC, t.due_at ASC";
        List<Task> result = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor c = db.rawQuery(BASE_SELECT + order, null)) {
            while (c.moveToNext()) {
                result.add(map(c));
            }
        }
        return result;
    }

    public Task findById(long id) {
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor c = db.rawQuery(BASE_SELECT + " WHERE t._id = ?", new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) {
                return map(c);
            }
        }
        return null;
    }

    public long insert(Task task) {
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("course_id", task.courseId);
        cv.put("title", task.title);
        cv.put("due_at", task.dueAt);
        cv.put("est_minutes", task.estMinutes);
        cv.put("note", task.note);
        cv.put("status", task.status);
        cv.put("created_at", now);
        cv.put("updated_at", now);
        return helper.getWritableDatabase().insert("tasks", null, cv);
    }

    public int update(Task task) {
        ContentValues cv = new ContentValues();
        cv.put("course_id", task.courseId);
        cv.put("title", task.title);
        cv.put("due_at", task.dueAt);
        cv.put("est_minutes", task.estMinutes);
        cv.put("note", task.note);
        cv.put("status", task.status);
        cv.put("updated_at", System.currentTimeMillis());
        return helper.getWritableDatabase()
                .update("tasks", cv, "_id = ?", new String[]{String.valueOf(task.id)});
    }

    public int setStatus(long id, int status) {
        ContentValues cv = new ContentValues();
        cv.put("status", status);
        cv.put("updated_at", System.currentTimeMillis());
        return helper.getWritableDatabase()
                .update("tasks", cv, "_id = ?", new String[]{String.valueOf(id)});
    }

    public int delete(long id) {
        return helper.getWritableDatabase()
                .delete("tasks", "_id = ?", new String[]{String.valueOf(id)});
    }

    public int deleteAll() {
        return helper.getWritableDatabase().delete("tasks", null, null);
    }

    private Task map(Cursor c) {
        Task t = new Task();
        t.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        t.courseId = c.isNull(c.getColumnIndexOrThrow("course_id"))
                ? -1 : c.getLong(c.getColumnIndexOrThrow("course_id"));
        t.title = c.getString(c.getColumnIndexOrThrow("title"));
        t.dueAt = c.getLong(c.getColumnIndexOrThrow("due_at"));
        t.estMinutes = c.getInt(c.getColumnIndexOrThrow("est_minutes"));
        t.note = c.getString(c.getColumnIndexOrThrow("note")) == null
                ? "" : c.getString(c.getColumnIndexOrThrow("note"));
        t.status = c.getInt(c.getColumnIndexOrThrow("status"));
        t.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        t.updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"));
        t.courseName = c.getString(c.getColumnIndexOrThrow("course_name")) == null
                ? "" : c.getString(c.getColumnIndexOrThrow("course_name"));
        int colorIndex = c.getColumnIndexOrThrow("course_color");
        t.courseColor = c.isNull(colorIndex) ? 0xFF6B7280 : c.getInt(colorIndex);
        return t;
    }
}
