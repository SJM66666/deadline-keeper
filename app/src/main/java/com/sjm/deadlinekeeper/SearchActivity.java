package com.sjm.deadlinekeeper;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.ui.TaskAdapter;
import com.sjm.deadlinekeeper.util.AiRules;
import com.sjm.deadlinekeeper.util.ReminderScheduler;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 检索：待办、已完成、逾期一起搜。
 * 多个关键词先按"全部命中"搜，搜不到再放宽成"任一命中"。
 * v0.3 起每个关键词还会做同义词联想（高数 ↔ 高等数学），同一组内算命中。
 */
public class SearchActivity extends AppCompatActivity implements TaskAdapter.Listener {

    private TaskDao taskDao;
    private TaskAdapter adapter;
    private TextInputEditText etKeyword;
    private ChipGroup chipFilter;
    private TextView countView;
    private TextView suggestView;
    private TextView emptyView;
    private RecyclerView recycler;
    private boolean widened;
    private String currentSuggestion;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        taskDao = new TaskDao(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.title_search);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());

        etKeyword = findViewById(R.id.et_keyword);
        chipFilter = findViewById(R.id.chip_filter);
        countView = findViewById(R.id.search_count);
        suggestView = findViewById(R.id.search_suggest);
        emptyView = findViewById(R.id.empty_text);
        recycler = findViewById(R.id.recycler);

        adapter = new TaskAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        etKeyword.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                doSearch();
            }
        });
        chipFilter.setOnCheckedStateChangeListener((group, checkedIds) -> doSearch());

        suggestView.setOnClickListener(v -> {
            if (TextUtils.isEmpty(currentSuggestion)) {
                return;
            }
            etKeyword.setText(currentSuggestion);
            etKeyword.setSelection(currentSuggestion.length());
        });

        doSearch();
        etKeyword.requestFocus();
    }

    private int currentFilter() {
        int checked = chipFilter.getCheckedChipId();
        if (checked == R.id.chip_todo) {
            return TaskDao.FILTER_TODO;
        }
        if (checked == R.id.chip_done) {
            return TaskDao.FILTER_DONE;
        }
        if (checked == R.id.chip_overdue) {
            return TaskDao.FILTER_OVERDUE;
        }
        return TaskDao.FILTER_ALL;
    }

    private void doSearch() {
        String raw = etKeyword.getText() == null ? "" : etKeyword.getText().toString().trim();
        List<String> tokens = new ArrayList<>();
        if (!TextUtils.isEmpty(raw)) {
            for (String part : raw.split("\\s+")) {
                String token = part.trim();
                if (!token.isEmpty()) {
                    tokens.add(token);
                }
            }
        }

        List<List<String>> groups = AiRules.expandAll(tokens);
        int filter = currentFilter();
        List<Task> result = taskDao.searchGroups(groups, filter, true);
        widened = false;
        if (result.isEmpty() && groups.size() > 1) {
            result = taskDao.searchGroups(groups, filter, false);
            widened = !result.isEmpty();
        }
        adapter.submit(result);

        if (tokens.isEmpty()) {
            countView.setText(getString(R.string.search_count_all, result.size()));
        } else if (widened) {
            countView.setText(getString(R.string.search_count_widened, result.size(), raw));
        } else {
            countView.setText(getString(R.string.search_count, result.size()));
        }

        showSynonymHint(groups, tokens);

        boolean empty = result.isEmpty();
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    /** 把这次实际用上的同义词和"要不要换个说法搜"的提示显示出来，让人知道结果为什么多出来。 */
    private void showSynonymHint(List<List<String>> groups, List<String> tokens) {
        Set<String> extra = new LinkedHashSet<>();
        for (int i = 0; i < groups.size() && i < tokens.size(); i++) {
            for (String variant : groups.get(i)) {
                if (!variant.equalsIgnoreCase(tokens.get(i))) {
                    extra.add(variant);
                }
            }
        }

        currentSuggestion = null;
        if (!tokens.isEmpty()) {
            currentSuggestion = AiRules.suggestion(tokens.get(tokens.size() - 1));
        }

        if (!extra.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String word : extra) {
                if (sb.length() > 0) {
                    sb.append("、");
                }
                sb.append(word);
            }
            suggestView.setText(getString(R.string.search_synonyms, sb.toString()));
            suggestView.setVisibility(View.VISIBLE);
        } else if (currentSuggestion != null) {
            suggestView.setText(getString(R.string.search_suggest, currentSuggestion));
            suggestView.setVisibility(View.VISIBLE);
        } else {
            suggestView.setVisibility(View.GONE);
        }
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
                        doSearch();
                    } else {
                        taskDao.delete(task.id);
                        ReminderScheduler.reschedule(this);
                        doSearch();
                        Toast.makeText(this, R.string.toast_deleted, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        doSearch();
    }
}
