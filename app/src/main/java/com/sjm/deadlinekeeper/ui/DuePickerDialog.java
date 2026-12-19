package com.sjm.deadlinekeeper.ui;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.DatePicker;
import android.widget.TextView;
import android.widget.TimePicker;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.sjm.deadlinekeeper.R;

import java.util.Calendar;
import java.util.Locale;

/**
 * 两步式截止时间选择：先选日期，再选时间。
 * 选时间这一屏多一个「上一步」，选错日期可以退回日期那一屏重选，不用关掉整个弹窗重来。
 */
public final class DuePickerDialog {

    public interface OnPicked {
        void onPicked(long millis);
    }

    private DuePickerDialog() {
    }

    public static void show(Activity activity, long initialMillis, OnPicked callback) {
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_due_picker, null);
        DatePicker datePicker = view.findViewById(R.id.date_picker);
        TimePicker timePicker = view.findViewById(R.id.time_picker);
        TextView stepTip = view.findViewById(R.id.step_tip);
        MaterialButton btnPrev = view.findViewById(R.id.btn_prev);
        MaterialButton btnNext = view.findViewById(R.id.btn_next);

        Calendar base = Calendar.getInstance();
        if (initialMillis > 0) {
            base.setTimeInMillis(initialMillis);
        }
        datePicker.updateDate(base.get(Calendar.YEAR), base.get(Calendar.MONTH),
                base.get(Calendar.DAY_OF_MONTH));
        timePicker.setHour(base.get(Calendar.HOUR_OF_DAY));
        timePicker.setMinute(base.get(Calendar.MINUTE));
        timePicker.setIs24HourView(true);

        AlertDialog dialog = new AlertDialog.Builder(activity).setView(view).create();

        final boolean[] onTimeStep = {false};
        final Runnable applyStep = () -> {
            boolean timeStep = onTimeStep[0];
            datePicker.setVisibility(timeStep ? View.GONE : View.VISIBLE);
            timePicker.setVisibility(timeStep ? View.VISIBLE : View.GONE);
            btnPrev.setVisibility(timeStep ? View.VISIBLE : View.GONE);
            btnNext.setText(timeStep ? R.string.btn_confirm : R.string.pick_next);
            stepTip.setText(timeStep ? R.string.pick_step_time : R.string.pick_step_date);
        };

        btnPrev.setOnClickListener(v -> {
            onTimeStep[0] = false;
            applyStep.run();
        });

        btnNext.setOnClickListener(v -> {
            if (!onTimeStep[0]) {
                onTimeStep[0] = true;
                applyStep.run();
                return;
            }
            Calendar picked = Calendar.getInstance();
            picked.set(Calendar.YEAR, datePicker.getYear());
            picked.set(Calendar.MONTH, datePicker.getMonth());
            picked.set(Calendar.DAY_OF_MONTH, datePicker.getDayOfMonth());
            picked.set(Calendar.HOUR_OF_DAY, timePicker.getHour());
            picked.set(Calendar.MINUTE, timePicker.getMinute());
            picked.set(Calendar.SECOND, 0);
            picked.set(Calendar.MILLISECOND, 0);
            callback.onPicked(picked.getTimeInMillis());
            dialog.dismiss();
        });

        view.findViewById(R.id.btn_cancel).setOnClickListener(v -> dialog.dismiss());
        applyStep.run();
        dialog.show();
    }

    @SuppressWarnings("unused")
    private static String timeText(int hour, int minute) {
        return String.format(Locale.CHINA, "%02d:%02d", hour, minute);
    }
}
