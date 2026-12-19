package com.sjm.deadlinekeeper;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.card.MaterialCardView;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Conflict;
import com.sjm.deadlinekeeper.util.PlanEngine;

import java.util.List;

/** 冲突页：把两条检测规则命中的结果逐条列出来，点一条直接进对应任务。 */
public class ConflictActivity extends AppCompatActivity {

    private LinearLayout container;
    private TextView summary;
    private TextView emptyView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_conflict);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());

        container = findViewById(R.id.conflict_container);
        summary = findViewById(R.id.conflict_summary);
        emptyView = findViewById(R.id.conflict_empty);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        List<Conflict> conflicts = PlanEngine.detectConflicts(
                new TaskDao(this).listAll(TaskDao.SORT_DUE));

        container.removeAllViews();
        if (conflicts.isEmpty()) {
            summary.setText(R.string.conflict_rule_note);
            emptyView.setVisibility(View.VISIBLE);
            return;
        }
        emptyView.setVisibility(View.GONE);
        summary.setText(getString(R.string.conflict_summary, conflicts.size()));

        for (Conflict c : conflicts) {
            container.addView(buildCard(c));
        }
    }

    private View buildCard(final Conflict conflict) {
        float dp = getResources().getDisplayMetrics().density;

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = (int) (10 * dp);
        card.setLayoutParams(lp);
        card.setRadius(12 * dp);
        card.setCardElevation(0);
        card.setCardBackgroundColor(getColor(R.color.surface));
        card.setStrokeWidth((int) dp);
        card.setStrokeColor(getColor(R.color.divider));
        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (14 * dp);
        box.setPadding(pad, pad, pad, pad);

        TextView tag = new TextView(this);
        tag.setText(conflict.isOverlap() ? "工时重叠" : "同日堆叠");
        tag.setTextSize(11);
        tag.setTextColor(getColor(R.color.white));
        GradientDrawable tagBg = new GradientDrawable();
        tagBg.setCornerRadius(8 * dp);
        tagBg.setColor(getColor(conflict.isOverlap() ? R.color.danger : R.color.accent_dark));
        tag.setBackground(tagBg);
        tag.setPadding((int) (8 * dp), (int) (3 * dp), (int) (8 * dp), (int) (3 * dp));
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tag.setLayoutParams(tagLp);
        box.addView(tag);

        TextView title = new TextView(this);
        title.setText(conflict.title);
        title.setTextSize(15);
        title.setTextColor(getColor(R.color.text_primary));
        title.setPadding(0, (int) (8 * dp), 0, 0);
        box.addView(title);

        TextView detail = new TextView(this);
        detail.setText(conflict.detail);
        detail.setTextSize(12);
        detail.setTextColor(getColor(R.color.text_secondary));
        detail.setLineSpacing(4 * dp, 1f);
        detail.setPadding(0, (int) (6 * dp), 0, 0);
        box.addView(detail);

        card.addView(box);
        card.setOnClickListener(v -> {
            if (conflict.first != null) {
                Intent intent = new Intent(this, DetailActivity.class);
                intent.putExtra(DetailActivity.EXTRA_ID, conflict.first.id);
                startActivity(intent);
            }
        });
        return card;
    }
}
