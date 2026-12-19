package com.sjm.deadlinekeeper;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.sjm.deadlinekeeper.data.CourseDao;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Course;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class EditActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "extra_task_id";
    private static final long NO_ID = -1L;

    private TaskDao taskDao;
    private long taskId = NO_ID;
    private long dueAt = 0L;
    private Task editing;
    private final List<Course> courses = new ArrayList<>();

    private TextInputLayout tilTitle;
    private TextInputLayout tilEst;
    private TextInputEditText etTitle;
    private TextInputEditText etEst;
    private TextInputEditText etNote;
    private Spinner spinnerCourse;
    private MaterialButton btnDue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);

        taskDao = new TaskDao(this);
        taskId = getIntent().getLongExtra(EXTRA_ID, NO_ID);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        tilTitle = findViewById(R.id.til_title);
        tilEst = findViewById(R.id.til_est);
        etTitle = findViewById(R.id.et_title);
        etEst = findViewById(R.id.et_est);
        etNote = findViewById(R.id.et_note);
        spinnerCourse = findViewById(R.id.spinner_course);
        btnDue = findViewById(R.id.btn_due);

        bindCourses();
        btnDue.setOnClickListener(v -> pickDue());
        findViewById(R.id.btn_save).setOnClickListener(v -> save());
        findViewById(R.id.btn_cancel).setOnClickListener(v -> finish());

        if (taskId > 0) {
            editing = taskDao.findById(taskId);
            if (editing == null) {
                Toast.makeText(this, R.string.toast_task_missing, Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            toolbar.setTitle(R.string.title_edit_task);
            fillForm(editing);
        } else {
            toolbar.setTitle(R.string.title_new_task);
        }
        updateDueText();
    }

    private void bindCourses() {
        courses.clear();
        courses.addAll(new CourseDao(this).listAll());
        ArrayAdapter<Course> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, courses);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCourse.setAdapter(adapter);
    }

    private void fillForm(Task task) {
        etTitle.setText(task.title);
        if (task.estMinutes > 0) {
            etEst.setText(String.valueOf(task.estMinutes));
        }
        etNote.setText(task.note);
        dueAt = task.dueAt;
        for (int i = 0; i < courses.size(); i++) {
            if (courses.get(i).id == task.courseId) {
                spinnerCourse.setSelection(i);
                break;
            }
        }
    }

    private void pickDue() {
        final Calendar base = Calendar.getInstance();
        if (dueAt > 0) {
            base.setTimeInMillis(dueAt);
        }
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            final Calendar picked = Calendar.getInstance();
            picked.set(Calendar.YEAR, year);
            picked.set(Calendar.MONTH, month);
            picked.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            new TimePickerDialog(EditActivity.this, (timeView, hour, minute) -> {
                picked.set(Calendar.HOUR_OF_DAY, hour);
                picked.set(Calendar.MINUTE, minute);
                picked.set(Calendar.SECOND, 0);
                picked.set(Calendar.MILLISECOND, 0);
                dueAt = picked.getTimeInMillis();
                updateDueText();
            }, base.get(Calendar.HOUR_OF_DAY), base.get(Calendar.MINUTE), true).show();
        }, base.get(Calendar.YEAR), base.get(Calendar.MONTH), base.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void updateDueText() {
        if (dueAt > 0) {
            btnDue.setText(TimeUtils.formatDateTime(dueAt));
        } else {
            btnDue.setText(R.string.btn_pick_due);
        }
    }

    private void save() {
        String title = textOf(etTitle);
        if (TextUtils.isEmpty(title)) {
            tilTitle.setError(getString(R.string.err_title_required));
            etTitle.requestFocus();
            return;
        }
        tilTitle.setError(null);
        if (dueAt <= 0) {
            Toast.makeText(this, R.string.err_due_required, Toast.LENGTH_SHORT).show();
            return;
        }

        int est = 0;
        String estText = textOf(etEst);
        if (!TextUtils.isEmpty(estText)) {
            try {
                est = Integer.parseInt(estText);
            } catch (NumberFormatException e) {
                est = 0;
            }
        }
        if (est < 0) {
            est = 0;
        }
        if (est > 6000) {
            est = 6000;
        }

        Task task = editing == null ? new Task() : editing;
        task.title = title;
        task.dueAt = dueAt;
        task.estMinutes = est;
        task.note = textOf(etNote);
        int pos = spinnerCourse.getSelectedItemPosition();
        if (pos >= 0 && pos < courses.size()) {
            task.courseId = courses.get(pos).id;
        }

        try {
            if (editing == null) {
                taskDao.insert(task);
            } else {
                taskDao.update(task);
            }
            Toast.makeText(this, R.string.toast_saved, Toast.LENGTH_SHORT).show();
            finish();
        } catch (Exception e) {
            Toast.makeText(this, R.string.toast_save_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private String textOf(TextInputEditText view) {
        return view.getText() == null ? "" : view.getText().toString().trim();
    }

    @SuppressWarnings("unused")
    private String hoursText(int minutes) {
        return String.format(Locale.CHINA, "%.1f 小时", minutes / 60f);
    }
}
