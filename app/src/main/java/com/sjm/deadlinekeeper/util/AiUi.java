package com.sjm.deadlinekeeper.util;

import android.app.Activity;
import android.content.Intent;

import androidx.appcompat.app.AlertDialog;

import com.sjm.deadlinekeeper.AiSettingsActivity;
import com.sjm.deadlinekeeper.EditActivity;
import com.sjm.deadlinekeeper.R;

/**
 * AI 功能的统一前置检查与失败提示。
 * AI 必须联网：没网时弹出固定文案并给一个「手动新建」的出口；配好模型之前也先引导去设置。
 */
public final class AiUi {

    private AiUi() {
    }

    /** 网络可用且已配置模型时返回 true；否则弹窗说明原因并返回 false。 */
    public static boolean ensureReady(final Activity activity) {
        if (!RemoteAi.online(activity)) {
            new AlertDialog.Builder(activity)
                    .setTitle(R.string.ai_net_title)
                    .setMessage(R.string.ai_net_offline)
                    .setNegativeButton(R.string.ai_manual_new, (dialog, which) ->
                            activity.startActivity(new Intent(activity, EditActivity.class)))
                    .setPositiveButton(R.string.btn_ok, null)
                    .show();
            return false;
        }
        if (!RemoteAi.load(activity).ready()) {
            new AlertDialog.Builder(activity)
                    .setTitle(R.string.ai_not_config_title)
                    .setMessage(R.string.ai_not_config_msg)
                    .setNegativeButton(R.string.btn_cancel, null)
                    .setPositiveButton(R.string.ai_go_settings, (dialog, which) ->
                            activity.startActivity(new Intent(activity, AiSettingsActivity.class)))
                    .show();
            return false;
        }
        return true;
    }

    /** 网络请求失败（超时、Key 错、返回读不懂等）时的提示，不降级、不崩溃。 */
    public static void showError(final Activity activity, String reason) {
        String r = reason == null || reason.trim().isEmpty() ? "未知原因" : reason.trim();
        if (r.length() > 80) {
            r = r.substring(0, 80);
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.ai_error_title)
                .setMessage(activity.getString(R.string.ai_error_msg, r))
                .setNegativeButton(R.string.ai_manual_new, (dialog, which) ->
                        activity.startActivity(new Intent(activity, EditActivity.class)))
                .setPositiveButton(R.string.btn_ok, null)
                .show();
    }
}