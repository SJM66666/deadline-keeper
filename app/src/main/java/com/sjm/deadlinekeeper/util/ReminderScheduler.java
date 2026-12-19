package com.sjm.deadlinekeeper.util;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.sjm.deadlinekeeper.data.SettingsDao;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.receiver.ReminderReceiver;

import java.util.Calendar;
import java.util.List;

/**
 * 用 AlarmManager 排提醒，不用 WorkManager：
 * 提醒时间点明确（截止前 2 小时 / 到点 / 每天 08:00），AlarmManager 更贴切。
 * setAndAllowWhileIdle 不要求精确闹钟权限，误差在几分钟内，够用且不会被系统拦。
 */
public final class ReminderScheduler {

    public static final int KIND_BEFORE = 0;
    public static final int KIND_DUE = 1;
    public static final int KIND_DIGEST = 2;

    private static final long BEFORE_WINDOW = 2L * 60 * 60 * 1000;
    private static final int DIGEST_REQUEST = 900001;

    private ReminderScheduler() {
    }

    public static boolean isEnabled(Context context) {
        return !"0".equals(new SettingsDao(context).get("remind", "1"));
    }

    public static void setEnabled(Context context, boolean enabled) {
        new SettingsDao(context).put("remind", enabled ? "1" : "0");
        if (enabled) {
            reschedule(context);
        } else {
            cancelAll(context);
        }
    }

    /** 重排全部提醒：任务增删改、开工、开机后都要调一次。 */
    public static void reschedule(Context context) {
        if (!isEnabled(context)) {
            return;
        }
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (am == null) {
            return;
        }
        NotificationHelper.ensureChannel(context);

        long now = System.currentTimeMillis();
        List<Task> pending = new TaskDao(context).listPending();
        for (Task t : pending) {
            if (t.dueAt - BEFORE_WINDOW > now) {
                schedule(am, context, t.id, KIND_BEFORE, t.dueAt - BEFORE_WINDOW);
            }
            if (t.dueAt > now) {
                schedule(am, context, t.id, KIND_DUE, t.dueAt);
            }
        }
        scheduleDigest(am, context);
    }

    private static void schedule(AlarmManager am, Context context, long taskId, int kind, long at) {
        PendingIntent pi = PendingIntent.getBroadcast(context,
                requestCode(taskId, kind),
                intentOf(context, taskId, kind),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    private static void scheduleDigest(AlarmManager am, Context context) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 8);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) {
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        PendingIntent pi = PendingIntent.getBroadcast(context, DIGEST_REQUEST,
                intentOf(context, -1, KIND_DIGEST),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), pi);
    }

    private static Intent intentOf(Context context, long taskId, int kind) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.putExtra("task_id", taskId);
        intent.putExtra("kind", kind);
        return intent;
    }

    private static int requestCode(long taskId, int kind) {
        return (int) (taskId * 10 + kind);
    }

    /** 关闭提醒时把已排的闹钟都撤掉。 */
    private static void cancelAll(Context context) {
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (am == null) {
            return;
        }
        List<Task> pending = new TaskDao(context).listPending();
        for (Task t : pending) {
            for (int kind = 0; kind <= 2; kind++) {
                PendingIntent pi = PendingIntent.getBroadcast(context,
                        requestCode(t.id, kind), intentOf(context, t.id, kind),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.cancel(pi);
                }
                pi.cancel();
            }
        }
        PendingIntent digest = PendingIntent.getBroadcast(context, DIGEST_REQUEST,
                intentOf(context, -1, KIND_DIGEST),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(digest);
        digest.cancel();
    }
}
