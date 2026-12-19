package com.sjm.deadlinekeeper.ui;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.sjm.deadlinekeeper.R;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 任务列表。支持分段：主页按逾期 / 待办 / 已完成分三块显示，
 * 其它页面直接 submit() 一个不分段的列表也照常工作。
 */
public class TaskAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Listener {
        void onTaskClick(Task task);

        void onTaskLongClick(Task task);
    }

    /** 一段：标题 + 一组任务；hint 可以为空。 */
    public static class Section {
        public final String title;
        public final int color;
        public final String hint;
        public final List<Task> tasks;

        public Section(String title, int color, String hint, List<Task> tasks) {
            this.title = title;
            this.color = color;
            this.hint = hint;
            this.tasks = tasks == null ? new ArrayList<>() : tasks;
        }
    }

    private static final int TYPE_TASK = 0;
    private static final int TYPE_HEADER = 1;

    private final Listener listener;
    private final List<Object> rows = new ArrayList<>();

    public TaskAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<Task> tasks) {
        rows.clear();
        rows.addAll(tasks);
        notifyDataSetChanged();
    }

    /** 分段提交：空段自动跳过，标题上的数量就是这一段的条数。 */
    public void submitSections(List<Section> sections) {
        rows.clear();
        for (Section s : sections) {
            if (s.tasks.isEmpty()) {
                continue;
            }
            rows.add(s);
            rows.addAll(s.tasks);
        }
        notifyDataSetChanged();
    }

    public int getTaskCount() {
        int count = 0;
        for (Object row : rows) {
            if (row instanceof Task) {
                count++;
            }
        }
        return count;
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position) instanceof Section ? TYPE_HEADER : TYPE_TASK;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new SectionHolder(inflater.inflate(R.layout.item_section_header, parent, false));
        }
        return new TaskHolder(inflater.inflate(R.layout.item_task, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object row = rows.get(position);
        if (holder instanceof SectionHolder && row instanceof Section) {
            ((SectionHolder) holder).bind((Section) row);
        } else if (holder instanceof TaskHolder && row instanceof Task) {
            ((TaskHolder) holder).bind((Task) row);
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    class SectionHolder extends RecyclerView.ViewHolder {

        private final View dot;
        private final TextView title;
        private final TextView count;
        private final TextView hint;

        SectionHolder(@NonNull View itemView) {
            super(itemView);
            dot = itemView.findViewById(R.id.section_dot);
            title = itemView.findViewById(R.id.section_title);
            count = itemView.findViewById(R.id.section_count);
            hint = itemView.findViewById(R.id.section_hint);
        }

        void bind(Section section) {
            dot.setBackgroundColor(section.color);
            title.setTextColor(section.color);
            title.setText(section.title);
            count.setText(itemView.getContext().getString(R.string.section_count, section.tasks.size()));
            if (TextUtils.isEmpty(section.hint)) {
                hint.setVisibility(View.GONE);
            } else {
                hint.setText(section.hint);
                hint.setVisibility(View.VISIBLE);
            }
        }
    }

    class TaskHolder extends RecyclerView.ViewHolder {

        private final View colorBar;
        private final TextView title;
        private final TextView meta;
        private final TextView badge;
        private final TextView priority;

        TaskHolder(@NonNull View itemView) {
            super(itemView);
            colorBar = itemView.findViewById(R.id.color_bar);
            title = itemView.findViewById(R.id.task_title);
            meta = itemView.findViewById(R.id.task_meta);
            badge = itemView.findViewById(R.id.task_badge);
            priority = itemView.findViewById(R.id.task_priority);
        }

        void bind(final Task task) {
            Context ctx = itemView.getContext();
            colorBar.setBackgroundColor(task.courseColor);

            title.setText(task.title);
            if (task.isDone()) {
                title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                title.setTextColor(ctx.getColor(R.color.text_secondary));
            } else {
                title.setPaintFlags(title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
                title.setTextColor(ctx.getColor(R.color.text_primary));
            }

            String courseName = task.courseName.isEmpty() ? "未分类" : task.courseName;
            StringBuilder metaText = new StringBuilder(courseName)
                    .append(" · ").append(TimeUtils.formatDateTime(task.dueAt))
                    .append(" · ").append(TimeUtils.minutesText(task.estMinutes));
            if (task.hasActual()) {
                metaText.append(" · 实际 ").append(TimeUtils.minutesText(task.actualMinutes));
            }
            meta.setText(metaText.toString());

            int priorityColor;
            if (task.priority == Task.PRIORITY_HIGH) {
                priorityColor = ctx.getColor(R.color.danger);
            } else if (task.priority == Task.PRIORITY_LOW) {
                priorityColor = ctx.getColor(R.color.text_hint);
            } else {
                priorityColor = ctx.getColor(R.color.accent_dark);
            }
            priority.setText(task.priorityText());
            priority.setTextColor(priorityColor);
            GradientDrawable priorityBg = new GradientDrawable();
            priorityBg.setCornerRadius(itemView.getResources().getDisplayMetrics().density * 4f);
            priorityBg.setColor(ColorUtils.setAlphaComponent(priorityColor, 28));
            priority.setBackground(priorityBg);

            int color;
            String text;
            if (task.isDone()) {
                color = ctx.getColor(R.color.success);
                text = "已完成";
            } else if (TimeUtils.isOverdue(task.dueAt, task.status)) {
                color = ctx.getColor(R.color.danger);
                text = TimeUtils.remainingText(task.dueAt);
            } else if (TimeUtils.isUrgent(task.dueAt, task.status)) {
                color = ctx.getColor(R.color.accent_dark);
                text = TimeUtils.remainingText(task.dueAt);
            } else {
                color = ctx.getColor(R.color.text_secondary);
                text = TimeUtils.remainingText(task.dueAt);
            }
            badge.setText(text);
            badge.setTextColor(color);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(itemView.getResources().getDisplayMetrics().density * 11f);
            bg.setColor(ColorUtils.setAlphaComponent(color, 30));
            badge.setBackground(bg);

            itemView.setOnClickListener(v -> listener.onTaskClick(task));
            itemView.setOnLongClickListener(v -> {
                listener.onTaskLongClick(task);
                return true;
            });
        }
    }
}
