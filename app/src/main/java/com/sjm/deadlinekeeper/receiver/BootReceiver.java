package com.sjm.deadlinekeeper.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.sjm.deadlinekeeper.util.ReminderScheduler;

/** 开机或应用更新后，系统会丢掉已排的闹钟，这里重建一遍。 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        ReminderScheduler.reschedule(context);
    }
}
