package com.sjm.deadlinekeeper.util;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.sjm.deadlinekeeper.DetailActivity;
import com.sjm.deadlinekeeper.R;

/** 通知渠道与发通知的统一入口。 */
public final class NotificationHelper {

    public static final String CHANNEL_ID = "deadline_reminder";
    private static final String CHANNEL_NAME = "截止提醒";

    private NotificationHelper() {
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("任务到期前 2 小时、到点以及每天早上的汇总提醒");
        nm.createNotificationChannel(channel);
    }

    public static void notify(Context context, int id, String title, String text, long taskId) {
        ensureChannel(context);

        Intent intent;
        if (taskId > 0) {
            intent = new Intent(context, DetailActivity.class);
            intent.putExtra(DetailActivity.EXTRA_ID, taskId);
        } else {
            intent = new Intent(context, com.sjm.deadlinekeeper.MainActivity.class);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification n = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();

        try {
            NotificationManagerCompat.from(context).notify(id, n);
        } catch (SecurityException ignored) {
            // 用户没授予通知权限，静默跳过，不影响应用本身使用。
        }
    }
}
