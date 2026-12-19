package com.sjm.deadlinekeeper.data;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.sjm.deadlinekeeper.model.Course;

import java.util.ArrayList;
import java.util.List;

public class CourseDao {

    private final DbHelper helper;

    public CourseDao(Context context) {
        this.helper = DbHelper.get(context);
    }

    public List<Course> listAll() {
        List<Course> result = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT _id, name, color FROM courses ORDER BY _id ASC", null)) {
            while (c.moveToNext()) {
                result.add(new Course(c.getLong(0), c.getString(1), c.getInt(2)));
            }
        }
        return result;
    }
}
