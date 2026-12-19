package com.sjm.deadlinekeeper.ui;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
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

public class TaskAdapter extends RecyclerView.Adapter<TaskAdapter.TaskHolder> {

    public interface Listener {
        void onTaskClick(Task task);

        void onTaskLongClick(Task task);
    }

    private final Listener listener;
    private final List<Task> items = new ArrayList<>();

    public TaskAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<Task> tasks) {
        items.clear();
        items.addAll(tasks);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TaskHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_task, parent, false);
        return new TaskHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TaskHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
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
            meta.setText(courseName
                    + " · " + TimeUtils.formatDateTime(task.dueAt)
                    + " · " + TimeUtils.minutesText(task.estMinutes));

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
