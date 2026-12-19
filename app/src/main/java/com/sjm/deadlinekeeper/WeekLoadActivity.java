package com.sjm.deadlinekeeper;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.card.MaterialCardView;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Conflict;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.util.PlanEngine;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** 本周负荷：周一至周日，每天一条负荷条，超过 4 小时标红。 */
public class WeekLoadActivity extends AppCompatActivity {

    private static final DateTimeFormatter RANGE = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA);
    private static final String[] WEEK_NAMES = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};

    private LinearLayout container;
    private TextView weekRange;
    private TextView weekSummary;
    private View conflictCard;
    private TextView conflictTitle;
    private TextView conflictDetail;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_week_load);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());

        container = findViewById(R.id.day_container);
        weekRange = findViewById(R.id.week_range);
        weekSummary = findViewById(R.id.week_summary);
        conflictCard = findViewById(R.id.conflict_card);
        conflictTitle = findViewById(R.id.conflict_title);
        conflictDetail = findViewById(R.id.conflict_detail);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        TaskDao dao = new TaskDao(this);
        List<Task> all = dao.listAll(TaskDao.SORT_DUE);

        LocalDate today = LocalDate.now();
        LocalDate weekStart = PlanEngine.weekStartOf(today);
        List<PlanEngine.DayLoad> days = PlanEngine.weekLoad(all, weekStart);

        weekRange.setText(RANGE.format(weekStart) + " — " + RANGE.format(weekStart.plusDays(6)));

        int totalMinutes = 0;
        int totalCount = 0;
        int overloadDays = 0;
        for (PlanEngine.DayLoad day : days) {
            totalMinutes += day.minutes;
            totalCount += day.tasks.size();
            if (day.isOverloaded()) {
                overloadDays++;
            }
        }
        String summary = String.format(Locale.CHINA, "%d 件事 · 合计 %s",
                totalCount, TimeUtils.minutesText(totalMinutes));
        if (overloadDays > 0) {
            summary = summary + " · " + overloadDays + " 天超载";
        }
        weekSummary.setText(summary);

        container.removeAllViews();
        for (int i = 0; i < days.size(); i++) {
            container.addView(buildRow(days.get(i), WEEK_NAMES[i], days.get(i).date.equals(today)));
        }

        List<Conflict> conflicts = PlanEngine.detectConflicts(all);
        if (conflicts.isEmpty()) {
            conflictCard.setVisibility(View.GONE);
        } else {
            conflictCard.setVisibility(View.VISIBLE);
            conflictTitle.setText(conflicts.size() + " 处排期冲突");
            StringBuilder sb = new StringBuilder();
            int limit = Math.min(3, conflicts.size());
            for (int i = 0; i < limit; i++) {
                if (i > 0) {
                    sb.append("\n");
                }
                sb.append("· ").append(conflicts.get(i).title);
            }
            if (conflicts.size() > limit) {
                sb.append("\n… 还有 ").append(conflicts.size() - limit).append(" 处，去冲突页看全部");
            }
            conflictDetail.setText(sb.toString());
            conflictCard.setOnClickListener(v ->
                    startActivity(new Intent(this, ConflictActivity.class)));
        }
    }

    private View buildRow(PlanEngine.DayLoad day, String weekName, boolean isToday) {
        float dp = getResources().getDisplayMetrics().density;

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = (int) (8 * dp);
        card.setLayoutParams(cardLp);
        card.setRadius(12 * dp);
        card.setCardElevation(0);
        card.setCardBackgroundColor(getColor(R.color.surface));
        card.setStrokeWidth((int) dp);
        card.setStrokeColor(getColor(R.color.divider));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (14 * dp);
        row.setPadding(pad, pad, pad, pad);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = new TextView(this);
        name.setText(weekName + " " + RANGE.format(day.date));
        name.setTextSize(14);
        name.setTextColor(getColor(isToday ? R.color.primary : R.color.text_primary));
        if (isToday) {
            name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
        }
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        name.setLayoutParams(nameLp);
        top.addView(name);

        TextView value = new TextView(this);
        if (day.tasks.isEmpty()) {
            value.setText("空");
            value.setTextColor(getColor(R.color.text_hint));
        } else {
            value.setText(String.format(Locale.CHINA, "%s / %d 项",
                    TimeUtils.minutesText(day.minutes), day.tasks.size()));
            value.setTextColor(getColor(day.isOverloaded() ? R.color.danger : R.color.text_secondary));
        }
        value.setTextSize(12);
        top.addView(value);
        row.addView(top);

        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (8 * dp));
        trackLp.topMargin = (int) (8 * dp);
        track.setLayoutParams(trackLp);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(4 * dp);
        trackBg.setColor(getColor(R.color.divider));
        track.setBackground(trackBg);

        int capacity = PlanEngine.DAILY_CAPACITY_MINUTES;
        int filled = Math.min(day.minutes, capacity);
        if (filled > 0) {
            View bar = new View(this);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, filled);
            bar.setLayoutParams(barLp);
            GradientDrawable barBg = new GradientDrawable();
            barBg.setCornerRadius(4 * dp);
            barBg.setColor(getColor(day.isOverloaded() ? R.color.danger
                    : (day.minutes > capacity * 2 / 3 ? R.color.accent : R.color.success)));
            bar.setBackground(barBg);
            track.addView(bar);
        }
        View rest = new View(this);
        rest.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, capacity - filled)));
        track.addView(rest);
        row.addView(track);

        card.addView(row);
        return card;
    }
}
