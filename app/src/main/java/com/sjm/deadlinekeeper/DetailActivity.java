package com.sjm.deadlinekeeper;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.sjm.deadlinekeeper.data.SubtaskDao;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Conflict;
import com.sjm.deadlinekeeper.model.Subtask;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.util.AiRules;
import com.sjm.deadlinekeeper.util.PlanEngine;
import com.sjm.deadlinekeeper.util.ReminderScheduler;
import com.sjm.deadlinekeeper.util.RemoteAi;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.List;

public class DetailActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "extra_task_id";

    private TaskDao taskDao;
    private SubtaskDao subtaskDao;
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
    private TextView tvActual;
    private TextView tvSubtaskProgress;
    private TextView tvSubtaskNone;
    private LinearLayout subtaskContainer;
    private MaterialButton btnToggle;
    private MaterialButton btnBreak;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);

        taskDao = new TaskDao(this);
        subtaskDao = new SubtaskDao(this);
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
        tvConflict = findViewById(R.id.detail_conflict);
        tvActual = findViewById(R.id.detail_actual);
        tvSubtaskProgress = findViewById(R.id.subtask_progress);
        tvSubtaskNone = findViewById(R.id.subtask_none);
        subtaskContainer = findViewById(R.id.subtask_container);
        btnToggle = findViewById(R.id.btn_toggle);

        btnToggle.setOnClickListener(v -> {
            if (task == null) {
                return;
            }
            if (task.isDone()) {
                taskDao.setStatus(task.id, Task.STATUS_TODO);
                ReminderScheduler.reschedule(this);
                load();
            } else {
                taskDao.setStatus(task.id, Task.STATUS_DONE);
                ReminderScheduler.reschedule(this);
                load();
                askActualMinutes();
            }
        });
        tvActual.setOnClickListener(v -> showActualDialog());
        findViewById(R.id.btn_edit).setOnClickListener(v -> {
            if (task == null) {
                return;
            }
            Intent intent = new Intent(this, EditActivity.class);
            intent.putExtra(EditActivity.EXTRA_ID, task.id);
            startActivity(intent);
        });
        findViewById(R.id.btn_delete).setOnClickListener(v -> confirmDelete());
        btnBreak = findViewById(R.id.btn_ai_break);
        btnBreak.setOnClickListener(v -> confirmBreakdown());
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

        if (task.hasActual()) {
            String text = TimeUtils.minutesText(task.actualMinutes);
            if (task.estMinutes > 0) {
                int diff = task.actualMinutes - task.estMinutes;
                text = text + (diff >= 0 ? "（比预估多 " : "（比预估少 ")
                        + TimeUtils.minutesText(Math.abs(diff)) + "）";
            }
            tvActual.setText(text);
        } else {
            tvActual.setText(getString(R.string.actual_unset) + " · " + getString(R.string.btn_record_actual));
        }

        showConflicts();
        renderSubtasks();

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

    private void renderSubtasks() {
        List<Subtask> items = subtaskDao.listByTask(taskId);
        subtaskContainer.removeAllViews();

        if (items.isEmpty()) {
            tvSubtaskNone.setVisibility(View.VISIBLE);
            tvSubtaskProgress.setVisibility(View.GONE);
            return;
        }

        int doneCount = 0;
        int totalMinutes = 0;
        for (Subtask s : items) {
            totalMinutes += s.estMinutes;
            if (s.done) {
                doneCount++;
            }
        }
        tvSubtaskNone.setVisibility(View.GONE);
        tvSubtaskProgress.setVisibility(View.VISIBLE);
        tvSubtaskProgress.setText(getString(R.string.subtask_progress, doneCount, items.size(),
                TimeUtils.minutesText(totalMinutes)));

        for (final Subtask s : items) {
            MaterialCheckBox box = new MaterialCheckBox(this);
            box.setText(s.title + " · 约 " + TimeUtils.minutesText(s.estMinutes));
            box.setTextSize(13f);
            box.setChecked(s.done);
            box.setTextColor(getColor(s.done ? R.color.text_secondary : R.color.text_primary));
            box.setPadding(0, (int) (4 * getResources().getDisplayMetrics().density), 0,
                    (int) (4 * getResources().getDisplayMetrics().density));
            box.setOnCheckedChangeListener((buttonView, isChecked) -> {
                subtaskDao.setDone(s.id, isChecked);
                renderSubtasks();
                if (isChecked && subtaskDao.countByTask(taskId) == 0 && task != null && !task.isDone()) {
                    Toast.makeText(this, R.string.subtask_done_all, Toast.LENGTH_SHORT).show();
                }
            });
            subtaskContainer.addView(box);
        }
    }

    private void showActualDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(R.string.label_est);
        if (task != null) {
            input.setText(String.valueOf(task.hasActual() ? task.actualMinutes : task.estMinutes));
            input.setSelection(input.getText().length());
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.actual_dialog_title)
                .setView(input)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_save, (dialog, which) -> {
                    int minutes;
                    try {
                        minutes = Integer.parseInt(input.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "填一个数字就行", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    taskDao.setActualMinutes(taskId, Math.max(0, Math.min(minutes, 6000)));
                    Toast.makeText(this, R.string.actual_saved, Toast.LENGTH_SHORT).show();
                    load();
                })
                .show();
    }

    /** 标完成以后顺手问一句实际花了多久，可以直接跳过。 */
    private void askActualMinutes() {
        if (task == null || task.isDone() == false) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.actual_dialog_title)
                .setMessage("记下来复盘时能看出估时准不准，不想记就点跳过。")
                .setPositiveButton(R.string.btn_record_actual, (dialog, which) -> showActualDialog())
                .setNegativeButton(R.string.onboard_skip, null)
                .show();
    }

    private void confirmBreakdown() {
        if (task == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_ai_break)
                .setMessage(R.string.subtask_confirm)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> doBreakdown())
                .show();
    }

    private void doBreakdown() {
        final int total = task.estMinutes > 0 ? task.estMinutes : AiRules.estimate(task.title);
        final String title = task.title;
        final RemoteAi.Config cfg = RemoteAi.load(this);
        if (!cfg.ready()) {
            applyBreakdown(AiRules.breakdown(title, total), total, null);
            return;
        }
        btnBreak.setEnabled(false);
        btnBreak.setText(R.string.ai_break_loading);
        new Thread(() -> {
            try {
                final List<Subtask> remote = RemoteAi.breakdown(cfg, title, total);
                runOnUiThread(() -> {
                    btnBreak.setEnabled(true);
                    btnBreak.setText(R.string.btn_ai_break);
                    applyBreakdown(remote, total, getString(R.string.ai_break_remote_ok, cfg.model, remote.size()));
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    btnBreak.setEnabled(true);
                    btnBreak.setText(R.string.btn_ai_break);
                    applyBreakdown(AiRules.breakdown(title, total), total, null);
                    String reason = e.getMessage() == null ? "" : e.getMessage();
                    if (reason.length() > 60) {
                        reason = reason.substring(0, 60);
                    }
                    Toast.makeText(this, getString(R.string.ai_fallback, reason), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void applyBreakdown(List<Subtask> items, int total, String note) {
        subtaskDao.replaceAll(taskId, items);

        if (task.estMinutes <= 0) {
            int sum = 0;
            for (Subtask s : items) {
                sum += s.estMinutes;
            }
            task.estMinutes = sum;
            taskDao.update(task);
        }
        renderSubtasks();
        String msg = note != null ? note
                : ("已拆成 " + items.size() + " 步，总估时 " + TimeUtils.minutesText(total));
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void showConflicts() {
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
