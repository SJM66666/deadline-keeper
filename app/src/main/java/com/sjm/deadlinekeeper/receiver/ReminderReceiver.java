package com.sjm.deadlinekeeper.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.util.NotificationHelper;
import com.sjm.deadlinekeeper.util.PlanEngine;
import com.sjm.deadlinekeeper.util.ReminderScheduler;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.util.List;

/** 闹钟到点后发通知。任务已被删掉或已完成的，直接跳过。 */
public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ReminderScheduler.isEnabled(context)) {
            return;
        }
        int kind = intent.getIntExtra("kind", ReminderScheduler.KIND_DUE);
        long taskId = intent.getLongExtra("task_id", -1L);

        if (kind == ReminderScheduler.KIND_DIGEST) {
            sendDigest(context);
            // 汇总提醒每天一次，发完顺手排明天的。
            ReminderScheduler.reschedule(context);
            return;
        }

        Task task = new TaskDao(context).findById(taskId);
        if (task == null || task.isDone()) {
            return;
        }

        String title = kind == ReminderScheduler.KIND_BEFORE
                ? "还有 2 小时到期" : "到截止时间了";
        String course = task.courseName.isEmpty() ? "未分类" : task.courseName;
        String text = task.title + "（" + course + "）· " + TimeUtils.formatDateTime(task.dueAt);
        NotificationHelper.notify(context, (int) taskId * 10 + kind, title, text, taskId);
    }

    private void sendDigest(Context context) {
        List<Task> pending = new TaskDao(context).listAll(TaskDao.SORT_DUE);
        List<Task> today = PlanEngine.todayList(pending);
        int count = 0;
        int overdue = 0;
        int minutes = 0;
        for (Task t : today) {
            if (!t.isDone()) {
                count++;
                minutes += t.estMinutes;
                if (t.isOverdue()) {
                    overdue++;
                }
            }
        }
        if (count == 0) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("今天有 ").append(count).append(" 件事，合计 ").append(TimeUtils.minutesText(minutes));
        if (overdue > 0) {
            sb.append("，其中 ").append(overdue).append(" 件已逾期");
        }
        sb.append("。点开看看先做哪件。");
        NotificationHelper.notify(context, 900001, "早上好，今天的事", sb.toString(), -1);
    }
}
