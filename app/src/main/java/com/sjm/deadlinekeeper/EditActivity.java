package com.sjm.deadlinekeeper;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.sjm.deadlinekeeper.data.CourseDao;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.ui.DuePickerDialog;
import com.sjm.deadlinekeeper.util.AiRules;
import com.sjm.deadlinekeeper.util.ReminderScheduler;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.ArrayList;
import java.util.List;

public class EditActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "extra_task_id";
    private static final long NO_ID = -1L;

    private TaskDao taskDao;
    private CourseDao courseDao;
    private long taskId = NO_ID;
    private long dueAt = 0L;
    private Task editing;

    private TextInputLayout tilTitle;
    private TextInputEditText etTitle;
    private MaterialAutoCompleteTextView etCourse;
    private ChipGroup chipPriority;
    private TextInputEditText etEst;
    private TextInputEditText etNote;
    private MaterialButton btnDue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);

        taskDao = new TaskDao(this);
        courseDao = new CourseDao(this);
        taskId = getIntent().getLongExtra(EXTRA_ID, NO_ID);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        tilTitle = findViewById(R.id.til_title);
        etTitle = findViewById(R.id.et_title);
        etCourse = findViewById(R.id.et_course);
        chipPriority = findViewById(R.id.chip_priority);
        etEst = findViewById(R.id.et_est);
        etNote = findViewById(R.id.et_note);
        btnDue = findViewById(R.id.btn_due);

        bindCourseSuggestions();
        chipPriority.check(R.id.chip_mid);

        btnDue.setOnClickListener(v -> DuePickerDialog.show(this, dueAt, millis -> {
            dueAt = millis;
            updateDueText();
        }));
        findViewById(R.id.btn_ai_est).setOnClickListener(v -> {
            String title = textOf(etTitle);
            if (TextUtils.isEmpty(title)) {
                Toast.makeText(this, R.string.ai_est_need_title, Toast.LENGTH_SHORT).show();
                etTitle.requestFocus();
                return;
            }
            int minutes = AiRules.estimate(title);
            etEst.setText(String.valueOf(minutes));
            Toast.makeText(this, getString(R.string.ai_est_done, TimeUtils.minutesText(minutes)),
                    Toast.LENGTH_SHORT).show();
        });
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

    /** 课程名可以自己敲，输入时把已有课程作为候选提示，敲完没匹配的就新建。 */
    private void bindCourseSuggestions() {
        List<String> names = courseDao.listNames();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_dropdown_item_1line, new ArrayList<>(names));
        etCourse.setAdapter(adapter);
        etCourse.setThreshold(1);
    }

    private void fillForm(Task task) {
        etTitle.setText(task.title);
        if (task.estMinutes > 0) {
            etEst.setText(String.valueOf(task.estMinutes));
        }
        etNote.setText(task.note);
        etCourse.setText(task.courseName, false);
        dueAt = task.dueAt;
        if (task.priority == Task.PRIORITY_HIGH) {
            chipPriority.check(R.id.chip_high);
        } else if (task.priority == Task.PRIORITY_LOW) {
            chipPriority.check(R.id.chip_low);
        } else {
            chipPriority.check(R.id.chip_mid);
        }
    }

    private void updateDueText() {
        if (dueAt > 0) {
            btnDue.setText(TimeUtils.formatDateTime(dueAt));
        } else {
            btnDue.setText(R.string.btn_pick_due);
        }
    }

    private int selectedPriority() {
        int checked = chipPriority.getCheckedChipId();
        if (checked == R.id.chip_high) {
            return Task.PRIORITY_HIGH;
        }
        if (checked == R.id.chip_low) {
            return Task.PRIORITY_LOW;
        }
        return Task.PRIORITY_MID;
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
        est = Math.max(0, Math.min(est, 6000));

        Task task = editing == null ? new Task() : editing;
        task.title = title;
        task.dueAt = dueAt;
        task.estMinutes = est;
        task.note = textOf(etNote);
        task.priority = selectedPriority();
        task.courseId = courseDao.findOrCreate(textOf(etCourse));

        try {
            if (editing == null) {
                taskDao.insert(task);
            } else {
                taskDao.update(task);
            }
            ReminderScheduler.reschedule(this);
            Toast.makeText(this, R.string.toast_saved, Toast.LENGTH_SHORT).show();
            finish();
        } catch (Exception e) {
            Toast.makeText(this, R.string.toast_save_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private String textOf(TextView view) {
        return view.getText() == null ? "" : view.getText().toString().trim();
    }
}
