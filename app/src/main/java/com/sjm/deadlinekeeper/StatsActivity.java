package com.sjm.deadlinekeeper;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.sjm.deadlinekeeper.data.DemoData;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.util.ReminderScheduler;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 复盘统计：完成率、近 7 天完成数、估时偏差、各课程完成情况。
 * 只在本地算，不依赖任何在线服务；没有数据时给一句实话，而不是显示 0%。
 */
public class StatsActivity extends AppCompatActivity {

    private static final long DAY = 24L * 60 * 60 * 1000L;

    private TaskDao taskDao;
    private TextView rateView;
    private TextView numbersView;
    private TextView weekView;
    private TextView deviationView;
    private TextView noActualView;
    private LinearLayout courseContainer;
    private TextView emptyView;
    private android.view.View btnDemo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stats);

        taskDao = new TaskDao(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.title_stats);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());

        rateView = findViewById(R.id.stats_rate);
        numbersView = findViewById(R.id.stats_numbers);
        weekView = findViewById(R.id.stats_week);
        deviationView = findViewById(R.id.stats_deviation);
        noActualView = findViewById(R.id.stats_no_actual);
        courseContainer = findViewById(R.id.course_container);
        emptyView = findViewById(R.id.stats_empty);
        btnDemo = findViewById(R.id.btn_load_demo);

        btnDemo.setOnClickListener(v -> {
            boolean loaded = DemoData.loadFull(this);
            Toast.makeText(this, loaded ? R.string.stats_demo_added : R.string.onboard_demo_exists,
                    Toast.LENGTH_SHORT).show();
            ReminderScheduler.reschedule(this);
            load();
        });

        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        List<Task> all = taskDao.listAll(TaskDao.SORT_DUE);
        boolean empty = all.isEmpty();
        emptyView.setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
        btnDemo.setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
        if (empty) {
            rateView.setText("—");
            numbersView.setText("");
            weekView.setText("");
            deviationView.setText("");
            noActualView.setVisibility(android.view.View.GONE);
            courseContainer.removeAllViews();
            return;
        }

        long now = System.currentTimeMillis();
        int done = 0;
        int todo = 0;
        int overdue = 0;
        int weekDone = 0;
        int actualCount = 0;
        long deviationSum = 0;

        Map<String, int[]> byCourse = new LinkedHashMap<>();

        for (Task t : all) {
            String courseKey = t.courseName.isEmpty() ? "未分类" : t.courseName;
            int[] stat = byCourse.get(courseKey);
            if (stat == null) {
                stat = new int[]{0, 0};
                byCourse.put(courseKey, stat);
            }
            stat[0]++;
            if (t.isDone()) {
                stat[1]++;
                done++;
                if (t.doneAt >= now - 7 * DAY) {
                    weekDone++;
                }
                if (t.hasActual() && t.estMinutes > 0) {
                    actualCount++;
                    deviationSum += (t.actualMinutes - t.estMinutes);
                }
            } else {
                todo++;
                if (TimeUtils.isOverdue(t.dueAt, t.status)) {
                    overdue++;
                }
            }
        }

        int rate = Math.round(done * 100f / all.size());
        rateView.setText(getString(R.string.stats_done_rate, rate));
        numbersView.setText(getString(R.string.stats_numbers, all.size(), done, todo, overdue));
        weekView.setText(getString(R.string.stats_week, weekDone));

        if (actualCount == 0) {
            deviationView.setText(R.string.stats_no_actual);
            noActualView.setVisibility(android.view.View.GONE);
        } else {
            long avg = deviationSum / actualCount;
            long abs = Math.abs(avg);
            if (abs <= 5) {
                deviationView.setText(getString(R.string.stats_deviation_even, actualCount,
                        TimeUtils.minutesText((int) abs)));
            } else if (avg > 0) {
                deviationView.setText(getString(R.string.stats_deviation_more, actualCount,
                        TimeUtils.minutesText((int) abs)));
            } else {
                deviationView.setText(getString(R.string.stats_deviation_less, actualCount,
                        TimeUtils.minutesText((int) abs)));
            }
            noActualView.setVisibility(android.view.View.GONE);
        }

        renderCourses(byCourse);
    }

    private void renderCourses(Map<String, int[]> byCourse) {
        courseContainer.removeAllViews();
        List<Map.Entry<String, int[]>> entries = new ArrayList<>(byCourse.entrySet());
        Collections.sort(entries, new Comparator<Map.Entry<String, int[]>>() {
            @Override
            public int compare(Map.Entry<String, int[]> a, Map.Entry<String, int[]> b) {
                return b.getValue()[0] - a.getValue()[0];
            }
        });

        int limit = Math.min(entries.size(), 6);
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < limit; i++) {
            Map.Entry<String, int[]> entry = entries.get(i);
            int total = entry.getValue()[0];
            int doneCount = entry.getValue()[1];
            int percent = Math.round(doneCount * 100f / total);

            TextView row = new TextView(this);
            row.setText(getString(R.string.stats_course_row, entry.getKey(), doneCount, total, percent));
            row.setTextSize(13f);
            row.setTextColor(percent >= 100
                    ? getColor(R.color.success)
                    : (percent < 50 ? getColor(R.color.text_secondary) : getColor(R.color.text_primary)));
            row.setPadding(0, (int) (6 * density), 0, (int) (6 * density));
            row.setGravity(Gravity.START);
            courseContainer.addView(row);
        }
    }
}
