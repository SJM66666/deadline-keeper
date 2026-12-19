package com.sjm.deadlinekeeper.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.sjm.deadlinekeeper.model.Task;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TaskDao {

    public static final String SORT_DUE = "due";
    public static final String SORT_COURSE = "course";
    public static final String SORT_PRIORITY = "priority";

    public static final int FILTER_ALL = 0;
    public static final int FILTER_TODO = 1;
    public static final int FILTER_DONE = 2;
    public static final int FILTER_OVERDUE = 3;

    private static final String BASE_SELECT =
            "SELECT t._id, t.course_id, t.title, t.due_at, t.est_minutes, t.note, t.status,"
                    + " t.priority, t.created_at, t.updated_at, c.name AS course_name, c.color AS course_color"
                    + " FROM tasks t LEFT JOIN courses c ON c._id = t.course_id ";

    private final DbHelper helper;

    public TaskDao(Context context) {
        this.helper = DbHelper.get(context);
    }

    public List<Task> listAll(String sortMode) {
        String order;
        if (SORT_COURSE.equals(sortMode)) {
            order = " ORDER BY t.status ASC, c.name ASC, t.due_at ASC";
        } else if (SORT_PRIORITY.equals(sortMode)) {
            order = " ORDER BY t.status ASC, t.priority DESC, t.due_at ASC";
        } else {
            order = " ORDER BY t.status ASC, t.due_at ASC";
        }
        return query(BASE_SELECT + order, null);
    }

    public Task findById(long id) {
        List<Task> list = query(BASE_SELECT + " WHERE t._id = ?",
                new String[]{String.valueOf(id)});
        return list.isEmpty() ? null : list.get(0);
    }

    /** 未完成的全部任务，排期引擎用。 */
    public List<Task> listPending() {
        return query(BASE_SELECT + " WHERE t.status = 0 ORDER BY t.due_at ASC", null);
    }

    /** 某天 0 点到次日 0 点之间的任务（含已完成，今日清单里要显示已完成项）。 */
    public List<Task> listBetween(long startInclusive, long endExclusive) {
        return query(BASE_SELECT + " WHERE t.due_at >= ? AND t.due_at < ? ORDER BY t.due_at ASC",
                new String[]{String.valueOf(startInclusive), String.valueOf(endExclusive)});
    }

    /**
     * 关键词检索：多个关键词之间是"与"关系，每个关键词在标题、备注、课程名里做模糊匹配。
     * strict=false 时改成"或"关系，用于第一遍没结果时放宽。
     */
    public List<Task> search(List<String> tokens, int filter, boolean strict) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1 = 1 ");
        List<String> args = new ArrayList<>();

        if (filter == FILTER_TODO) {
            sql.append(" AND t.status = 0 ");
        } else if (filter == FILTER_DONE) {
            sql.append(" AND t.status = 1 ");
        } else if (filter == FILTER_OVERDUE) {
            sql.append(" AND t.status = 0 AND t.due_at < ? ");
            args.add(String.valueOf(System.currentTimeMillis()));
        }

        if (!tokens.isEmpty()) {
            sql.append(" AND ( ");
            for (int i = 0; i < tokens.size(); i++) {
                if (i > 0) {
                    sql.append(strict ? " AND " : " OR ");
                }
                sql.append("(t.title LIKE ? OR IFNULL(t.note,'') LIKE ? OR IFNULL(c.name,'') LIKE ?)");
                String like = "%" + tokens.get(i).toLowerCase(Locale.CHINA) + "%";
                for (int k = 0; k < 3; k++) {
                    args.add(like);
                }
            }
            sql.append(" ) ");
        }
        sql.append(" ORDER BY t.status ASC, t.due_at ASC");
        return query(sql.toString(), args.toArray(new String[0]));
    }

    public long insert(Task task) {
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("course_id", task.courseId > 0 ? task.courseId : null);
        cv.put("title", task.title);
        cv.put("due_at", task.dueAt);
        cv.put("est_minutes", task.estMinutes);
        cv.put("note", task.note);
        cv.put("status", task.status);
        cv.put("priority", task.priority);
        cv.put("created_at", now);
        cv.put("updated_at", now);
        return helper.getWritableDatabase().insert("tasks", null, cv);
    }

    public int update(Task task) {
        ContentValues cv = new ContentValues();
        cv.put("course_id", task.courseId > 0 ? task.courseId : null);
        cv.put("title", task.title);
        cv.put("due_at", task.dueAt);
        cv.put("est_minutes", task.estMinutes);
        cv.put("note", task.note);
        cv.put("status", task.status);
        cv.put("priority", task.priority);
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
        helper.getWritableDatabase()
                .delete("reminders", "task_id = ?", new String[]{String.valueOf(id)});
        return helper.getWritableDatabase()
                .delete("tasks", "_id = ?", new String[]{String.valueOf(id)});
    }

    public int deleteAll() {
        helper.getWritableDatabase().delete("reminders", null, null);
        return helper.getWritableDatabase().delete("tasks", null, null);
    }

    private List<Task> query(String sql, String[] args) {
        List<Task> result = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor c = db.rawQuery(sql, args)) {
            while (c.moveToNext()) {
                result.add(map(c));
            }
        }
        return result;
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
        t.priority = c.getInt(c.getColumnIndexOrThrow("priority"));
        t.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        t.updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"));
        t.courseName = c.getString(c.getColumnIndexOrThrow("course_name")) == null
                ? "" : c.getString(c.getColumnIndexOrThrow("course_name"));
        int colorIndex = c.getColumnIndexOrThrow("course_color");
        t.courseColor = c.isNull(colorIndex) ? 0xFF6B7280 : c.getInt(colorIndex);
        return t;
    }
}
