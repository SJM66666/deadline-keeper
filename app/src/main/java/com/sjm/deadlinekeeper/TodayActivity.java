package com.sjm.deadlinekeeper;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.ui.TaskAdapter;
import com.sjm.deadlinekeeper.util.PlanEngine;
import com.sjm.deadlinekeeper.util.ReminderScheduler;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.List;

/** 今日清单：今天到期的任务 + 已经逾期还没做的任务。 */
public class TodayActivity extends AppCompatActivity implements TaskAdapter.Listener {

    private TaskDao taskDao;
    private TaskAdapter adapter;
    private RecyclerView recycler;
    private TextView emptyView;
    private TextView subtitle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);

        taskDao = new TaskDao(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.title_today);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());

        subtitle = findViewById(R.id.list_subtitle);
        recycler = findViewById(R.id.recycler);
        emptyView = findViewById(R.id.empty_text);
        emptyView.setText(R.string.today_empty);

        adapter = new TaskAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        List<Task> today = PlanEngine.todayList(taskDao.listAll(TaskDao.SORT_DUE));
        adapter.submit(today);

        int todo = 0;
        int minutes = 0;
        int overdue = 0;
        for (Task t : today) {
            if (!t.isDone()) {
                todo++;
                minutes += t.estMinutes;
                if (t.isOverdue()) {
                    overdue++;
                }
            }
        }
        if (todo == 0) {
            subtitle.setText(R.string.today_clear);
        } else {
            String text = getString(R.string.today_subtitle, todo, TimeUtils.minutesText(minutes));
            if (overdue > 0) {
                text = text + " · " + getString(R.string.today_overdue, overdue);
            }
            subtitle.setText(text);
        }

        boolean empty = today.isEmpty();
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onTaskClick(Task task) {
        Intent intent = new Intent(this, DetailActivity.class);
        intent.putExtra(DetailActivity.EXTRA_ID, task.id);
        startActivity(intent);
    }

    @Override
    public void onTaskLongClick(final Task task) {
        final String toggle = task.isDone()
                ? getString(R.string.action_mark_todo) : getString(R.string.action_mark_done);
        new AlertDialog.Builder(this)
                .setTitle(task.title)
                .setItems(new String[]{toggle, getString(R.string.action_delete)}, (dialog, which) -> {
                    if (which == 0) {
                        taskDao.setStatus(task.id, task.isDone() ? Task.STATUS_TODO : Task.STATUS_DONE);
                        ReminderScheduler.reschedule(this);
                        reload();
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle(R.string.confirm_delete_title)
                                .setMessage(getString(R.string.confirm_delete_message, task.title))
                                .setNegativeButton(R.string.btn_cancel, null)
                                .setPositiveButton(R.string.btn_delete, (d, w) -> {
                                    taskDao.delete(task.id);
                                    ReminderScheduler.reschedule(this);
                                    reload();
                                    Toast.makeText(this, R.string.toast_deleted, Toast.LENGTH_SHORT).show();
                                })
                                .show();
                    }
                })
                .show();
    }
}
