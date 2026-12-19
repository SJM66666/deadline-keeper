package com.sjm.deadlinekeeper;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Conflict;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.util.PlanEngine;
import com.sjm.deadlinekeeper.util.ReminderScheduler;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.List;

public class DetailActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "extra_task_id";

    private TaskDao taskDao;
    private long taskId;
    private Task task;

    private TextView tvTitle;
    private TextView tvCourse;
    private TextView tvDue;
    private TextView tvRemain;
    private TextView tvEst;
    private TextView tvStatus;
    private TextView tvNote;
    private TextView tvConflict;
    private MaterialButton btnToggle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);

        taskDao = new TaskDao(this);
        taskId = getIntent().getLongExtra(EXTRA_ID, -1L);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        tvTitle = findViewById(R.id.detail_title);
        tvCourse = findViewById(R.id.detail_course);
        tvDue = findViewById(R.id.detail_due);
        tvRemain = findViewById(R.id.detail_remain);
        tvEst = findViewById(R.id.detail_est);
        tvStatus = findViewById(R.id.detail_status);
        tvNote = findViewById(R.id.detail_note);
        btnToggle = findViewById(R.id.btn_toggle);

        btnToggle.setOnClickListener(v -> {
            if (task == null) {
                return;
            }
            int next = task.isDone() ? Task.STATUS_TODO : Task.STATUS_DONE;
            taskDao.setStatus(task.id, next);
            ReminderScheduler.reschedule(this);
            load();
        });
        findViewById(R.id.btn_edit).setOnClickListener(v -> {
            if (task == null) {
                return;
            }
            Intent intent = new Intent(this, EditActivity.class);
            intent.putExtra(EditActivity.EXTRA_ID, task.id);
            startActivity(intent);
        });
        findViewById(R.id.btn_delete).setOnClickListener(v -> confirmDelete());
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        task = taskDao.findById(taskId);
        if (task == null) {
            Toast.makeText(this, R.string.toast_task_missing, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        tvTitle.setText(task.title);

        String courseName = task.courseName.isEmpty() ? "未分类" : task.courseName;
        tvCourse.setText(courseName);
        tvCourse.setTextColor(task.courseColor);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(getResources().getDisplayMetrics().density * 10f);
        bg.setColor(0x1A000000 | (task.courseColor & 0x00FFFFFF));
        tvCourse.setBackground(bg);

        tvDue.setText(TimeUtils.formatDateTime(task.dueAt));
        tvEst.setText(TimeUtils.minutesText(task.estMinutes)
                + " · 优先级 " + task.priorityText());
        tvNote.setText(TextUtils.isEmpty(task.note) ? getString(R.string.placeholder_none) : task.note);

        showConflicts();

        if (task.isDone()) {
            tvStatus.setText(R.string.status_done);
            tvStatus.setTextColor(getColor(R.color.success));
            tvRemain.setText(R.string.remain_finished);
            tvRemain.setTextColor(getColor(R.color.success));
            btnToggle.setText(R.string.action_mark_todo);
        } else {
            tvStatus.setText(R.string.status_todo);
            boolean overdue = TimeUtils.isOverdue(task.dueAt, task.status);
            tvStatus.setTextColor(getColor(overdue ? R.color.danger : R.color.accent_dark));
            tvRemain.setText(TimeUtils.remainingText(task.dueAt));
            tvRemain.setTextColor(getColor(overdue ? R.color.danger : R.color.accent_dark));
            btnToggle.setText(R.string.action_mark_done);
        }
    }

    private void showConflicts() {
        tvConflict = findViewById(R.id.detail_conflict);
        List<Conflict> all = PlanEngine.detectConflicts(taskDao.listAll(TaskDao.SORT_DUE));
        StringBuilder sb = new StringBuilder();
        for (Conflict c : all) {
            boolean mine = (c.first != null && c.first.id == task.id)
                    || (c.second != null && c.second.id == task.id);
            if (!mine) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append("⚠ ").append(c.title).append("\n").append(c.detail);
        }
        if (sb.length() == 0) {
            tvConflict.setVisibility(View.GONE);
        } else {
            tvConflict.setText(sb.toString());
            tvConflict.setVisibility(View.VISIBLE);
        }
    }

    private void confirmDelete() {
        if (task == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_delete_title)
                .setMessage(getString(R.string.confirm_delete_message, task.title))
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_delete, (dialog, which) -> {
                    taskDao.delete(task.id);
                    Toast.makeText(this, R.string.toast_deleted, Toast.LENGTH_SHORT).show();
                    finish();
                })
                .show();
    }
}
