package com.sjm.deadlinekeeper;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.sjm.deadlinekeeper.data.SettingsDao;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.ui.TaskAdapter;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.List;

public class MainActivity extends AppCompatActivity implements TaskAdapter.Listener {

    private TaskDao taskDao;
    private SettingsDao settingsDao;
    private TaskAdapter adapter;
    private RecyclerView recycler;
    private View emptyView;
    private TextView headerCount;
    private TextView headerHours;
    private String sortMode = TaskDao.SORT_DUE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        taskDao = new TaskDao(this);
        settingsDao = new SettingsDao(this);
        sortMode = settingsDao.get("sort", TaskDao.SORT_DUE);

        headerCount = findViewById(R.id.header_count);
        headerHours = findViewById(R.id.header_hours);
        recycler = findViewById(R.id.recycler);
        emptyView = findViewById(R.id.empty_view);

        adapter = new TaskAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        View.OnClickListener add = v -> startActivity(new Intent(this, EditActivity.class));
        findViewById(R.id.fab).setOnClickListener(add);
        findViewById(R.id.empty_action).setOnClickListener(add);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        List<Task> tasks = taskDao.listAll(sortMode);
        adapter.submit(tasks);

        int todo = 0;
        int minutes = 0;
        int overdue = 0;
        for (Task t : tasks) {
            if (!t.isDone()) {
                todo++;
                minutes += t.estMinutes;
                if (TimeUtils.isOverdue(t.dueAt, t.status)) {
                    overdue++;
                }
            }
        }

        headerCount.setText(getString(R.string.header_count, todo));
        headerHours.setText(getString(R.string.header_hours, TimeUtils.minutesText(minutes), overdue));

        boolean empty = tasks.isEmpty();
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_sort) {
            chooseSort();
            return true;
        }
        if (id == R.id.action_clear) {
            confirmClear();
            return true;
        }
        if (id == R.id.action_about) {
            showAbout();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void chooseSort() {
        final String[] options = {getString(R.string.sort_due), getString(R.string.sort_course)};
        int checked = TaskDao.SORT_COURSE.equals(sortMode) ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_sort)
                .setSingleChoiceItems(options, checked, (dialog, which) -> {
                    sortMode = which == 1 ? TaskDao.SORT_COURSE : TaskDao.SORT_DUE;
                    settingsDao.put("sort", sortMode);
                    dialog.dismiss();
                    reload();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void confirmClear() {
        if (adapter.getItemCount() == 0) {
            Toast.makeText(this, R.string.toast_no_data, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_clear)
                .setMessage(R.string.confirm_clear)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> {
                    taskDao.deleteAll();
                    reload();
                    Toast.makeText(this, R.string.toast_cleared, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_about)
                .setMessage(R.string.about_message)
                .setPositiveButton(R.string.btn_ok, null)
                .show();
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
                ? getString(R.string.action_mark_todo)
                : getString(R.string.action_mark_done);
        new AlertDialog.Builder(this)
                .setTitle(task.title)
                .setItems(new String[]{toggle, getString(R.string.action_delete)}, (dialog, which) -> {
                    if (which == 0) {
                        taskDao.setStatus(task.id, task.isDone() ? Task.STATUS_TODO : Task.STATUS_DONE);
                        reload();
                    } else {
                        confirmDelete(task);
                    }
                })
                .show();
    }

    private void confirmDelete(final Task task) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_delete_title)
                .setMessage(getString(R.string.confirm_delete_message, task.title))
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_delete, (dialog, which) -> {
                    taskDao.delete(task.id);
                    reload();
                    Toast.makeText(this, R.string.toast_deleted, Toast.LENGTH_SHORT).show();
                })
                .show();
    }
}
