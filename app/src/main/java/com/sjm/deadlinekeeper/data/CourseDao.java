package com.sjm.deadlinekeeper.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.sjm.deadlinekeeper.model.Course;

import java.util.ArrayList;
import java.util.List;

public class CourseDao {

    /** 课程色板：手填新课程时按顺序取色，颜色重复但不至于撞车。 */
    private static final int[] PALETTE = {
            0xFF2B4C7E, 0xFF2E7D5B, 0xFFC56A2E, 0xFF7B4B94,
            0xFF2F6E8F, 0xFF8A5A44, 0xFF5B6B2E, 0xFFA03E5C
    };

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

    public List<String> listNames() {
        List<String> names = new ArrayList<>();
        for (Course c : listAll()) {
            names.add(c.name);
        }
        return names;
    }

    /** 按名字找课程，找不到就新建一条并分配颜色；空名字返回 -1（未分类）。 */
    public long findOrCreate(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            return -1L;
        }
        SQLiteDatabase db = helper.getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT _id FROM courses WHERE name = ? LIMIT 1",
                new String[]{name})) {
            if (c.moveToFirst()) {
                return c.getLong(0);
            }
        }
        int count = 0;
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM courses", null)) {
            if (c.moveToFirst()) {
                count = c.getInt(0);
            }
        }
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("color", PALETTE[count % PALETTE.length]);
        return db.insert("courses", null, cv);
    }
}
