package com.sjm.deadlinekeeper;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.ChipGroup;
import com.sjm.deadlinekeeper.data.SettingsDao;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Conflict;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.ui.TaskAdapter;
import com.sjm.deadlinekeeper.util.PlanEngine;
import com.sjm.deadlinekeeper.util.ReminderScheduler;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends AppCompatActivity implements TaskAdapter.Listener {

    private static final int REQ_NOTIFY = 100;
    private static final String HOME_FILTER_ALL = "all";
    private static final String HOME_FILTER_OVERDUE = "overdue";
    private static final String HOME_FILTER_TODO = "todo";
    private static final String HOME_FILTER_DONE = "done";

    private TaskDao taskDao;
    private SettingsDao settingsDao;
    private TaskAdapter adapter;
    private RecyclerView recycler;
    private View emptyView;
    private View conflictBanner;
    private TextView conflictBannerText;
    private TextView headerCount;
    private TextView headerHours;
    private ChipGroup filterChips;
    private TextView filterEmptyView;
    private String sortMode = TaskDao.SORT_DUE;
    private String homeFilter = HOME_FILTER_ALL;
    private int totalTasks = 0;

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
        conflictBanner = findViewById(R.id.conflict_banner);
        conflictBannerText = findViewById(R.id.conflict_banner_text);
        filterChips = findViewById(R.id.filter_chips);
        filterEmptyView = findViewById(R.id.filter_empty);

        homeFilter = settingsDao.get("home_filter", HOME_FILTER_ALL);
        filterChips.check(filterIdOf(homeFilter));
        filterChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            String next;
            int checked = group.getCheckedChipId();
            if (checked == R.id.chip_filter_overdue) {
                next = HOME_FILTER_OVERDUE;
            } else if (checked == R.id.chip_filter_todo) {
                next = HOME_FILTER_TODO;
            } else if (checked == R.id.chip_filter_done) {
                next = HOME_FILTER_DONE;
            } else {
                next = HOME_FILTER_ALL;
            }
            if (!next.equals(homeFilter)) {
                homeFilter = next;
                settingsDao.put("home_filter", homeFilter);
                reload();
            }
        });

        adapter = new TaskAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        View.OnClickListener add = v -> startActivity(new Intent(this, EditActivity.class));
        findViewById(R.id.fab).setOnClickListener(add);
        findViewById(R.id.empty_action).setOnClickListener(add);
        findViewById(R.id.entry_today).setOnClickListener(v ->
                startActivity(new Intent(this, TodayActivity.class)));
        findViewById(R.id.entry_week).setOnClickListener(v ->
                startActivity(new Intent(this, WeekLoadActivity.class)));
        findViewById(R.id.entry_stats).setOnClickListener(v ->
                startActivity(new Intent(this, StatsActivity.class)));
        conflictBanner.setOnClickListener(v ->
                startActivity(new Intent(this, ConflictActivity.class)));

        askNotificationPermission();

        if (TextUtils.isEmpty(settingsDao.get("onboarded", ""))) {
            startActivity(new Intent(this, OnboardingActivity.class));
        }
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
        ReminderScheduler.reschedule(this);
    }

    private void reload() {
        List<Task> tasks = taskDao.listAll(sortMode);

        List<Task> overdue = new ArrayList<>();
        List<Task> todo = new ArrayList<>();
        List<Task> done = new ArrayList<>();
        int minutes = 0;
        for (Task t : tasks) {
            if (t.isDone()) {
                done.add(t);
            } else if (TimeUtils.isOverdue(t.dueAt, t.status)) {
                overdue.add(t);
                minutes += t.estMinutes;
            } else {
                todo.add(t);
                minutes += t.estMinutes;
            }
        }
        Collections.sort(done, new Comparator<Task>() {
            @Override
            public int compare(Task a, Task b) {
                return Long.compare(b.doneAt, a.doneAt);
            }
        });

        List<TaskAdapter.Section> sections = new ArrayList<>();
        TaskAdapter.Section secOverdue = new TaskAdapter.Section(getString(R.string.section_overdue),
                getColor(R.color.danger), getString(R.string.section_overdue_hint), overdue);
        TaskAdapter.Section secTodo = new TaskAdapter.Section(getString(R.string.section_todo),
                getColor(R.color.primary), null, todo);
        TaskAdapter.Section secDone = new TaskAdapter.Section(getString(R.string.section_done),
                getColor(R.color.success), null, done);

        // 顶部筛选条：全部（三段都显示）/ 只看逾期 / 只看待办 / 只看已完成
        int filterEmptyRes = 0;
        if (HOME_FILTER_OVERDUE.equals(homeFilter)) {
            sections.add(secOverdue);
            filterEmptyRes = R.string.filter_empty_overdue;
        } else if (HOME_FILTER_TODO.equals(homeFilter)) {
            sections.add(secTodo);
            filterEmptyRes = R.string.filter_empty_todo;
        } else if (HOME_FILTER_DONE.equals(homeFilter)) {
            sections.add(secDone);
            filterEmptyRes = R.string.filter_empty_done;
        } else {
            sections.add(secOverdue);
            sections.add(secTodo);
            sections.add(secDone);
        }
        adapter.submitSections(sections);

        headerCount.setText(getString(R.string.header_count, overdue.size() + todo.size()));
        headerHours.setText(getString(R.string.header_hours,
                TimeUtils.minutesText(minutes), overdue.size()));

        List<Conflict> conflicts = PlanEngine.detectConflicts(tasks);
        if (conflicts.isEmpty()) {
            conflictBanner.setVisibility(View.GONE);
        } else {
            int overlap = 0;
            int stack = 0;
            for (Conflict c : conflicts) {
                if (c.isOverlap()) {
                    overlap++;
                } else {
                    stack++;
                }
            }
            conflictBanner.setVisibility(View.VISIBLE);
            conflictBannerText.setText(getString(R.string.conflict_banner, conflicts.size(), overlap, stack));
        }

        totalTasks = tasks.size();
        boolean empty = tasks.isEmpty();
        boolean filterEmpty = !empty && adapter.getTaskCount() == 0;
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (filterEmpty) {
            filterEmptyView.setText(filterEmptyRes);
            filterEmptyView.setVisibility(View.VISIBLE);
        } else {
            filterEmptyView.setVisibility(View.GONE);
        }
        recycler.setVisibility(empty || filterEmpty ? View.GONE : View.VISIBLE);
    }

    private int filterIdOf(String filter) {
        if (HOME_FILTER_OVERDUE.equals(filter)) {
            return R.id.chip_filter_overdue;
        }
        if (HOME_FILTER_TODO.equals(filter)) {
            return R.id.chip_filter_todo;
        }
        if (HOME_FILTER_DONE.equals(filter)) {
            return R.id.chip_filter_done;
        }
        return R.id.chip_filter_all;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_search) {
            startActivity(new Intent(this, SearchActivity.class));
            return true;
        }
        if (id == R.id.action_ai_paste) {
            startActivity(new Intent(this, AiPasteActivity.class));
            return true;
        }
        if (id == R.id.action_stats) {
            startActivity(new Intent(this, StatsActivity.class));
            return true;
        }
        if (id == R.id.action_ai_settings) {
            startActivity(new Intent(this, AiSettingsActivity.class));
            return true;
        }
        if (id == R.id.action_today) {
            startActivity(new Intent(this, TodayActivity.class));
            return true;
        }
        if (id == R.id.action_week) {
            startActivity(new Intent(this, WeekLoadActivity.class));
            return true;
        }
        if (id == R.id.action_conflict) {
            startActivity(new Intent(this, ConflictActivity.class));
            return true;
        }
        if (id == R.id.action_sort) {
            chooseSort();
            return true;
        }
        if (id == R.id.action_remind) {
            chooseReminder();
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
        final String[] options = {getString(R.string.sort_due), getString(R.string.sort_course),
                getString(R.string.sort_priority)};
        int checked = TaskDao.SORT_COURSE.equals(sortMode) ? 1
                : (TaskDao.SORT_PRIORITY.equals(sortMode) ? 2 : 0);
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_sort)
                .setSingleChoiceItems(options, checked, (dialog, which) -> {
                    if (which == 1) {
                        sortMode = TaskDao.SORT_COURSE;
                    } else if (which == 2) {
                        sortMode = TaskDao.SORT_PRIORITY;
                    } else {
                        sortMode = TaskDao.SORT_DUE;
                    }
                    settingsDao.put("sort", sortMode);
                    dialog.dismiss();
                    reload();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void chooseReminder() {
        final boolean enabled = ReminderScheduler.isEnabled(this);
        final String[] options = {getString(R.string.remind_on), getString(R.string.remind_off)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_remind)
                .setMessage(R.string.remind_desc)
                .setSingleChoiceItems(options, enabled ? 0 : 1, (dialog, which) -> {
                    ReminderScheduler.setEnabled(this, which == 0);
                    dialog.dismiss();
                    Toast.makeText(this, which == 0 ? R.string.remind_enabled : R.string.remind_disabled,
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void confirmClear() {
        if (totalTasks == 0) {
            Toast.makeText(this, R.string.toast_no_data, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_clear)
                .setMessage(R.string.confirm_clear)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_confirm, (dialog, which) -> {
                    taskDao.deleteAll();
                    ReminderScheduler.reschedule(this);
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
                        ReminderScheduler.reschedule(this);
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
                    ReminderScheduler.reschedule(this);
                    reload();
                    Toast.makeText(this, R.string.toast_deleted, Toast.LENGTH_SHORT).show();
                })
                .show();
    }
}
