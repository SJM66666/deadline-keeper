package com.sjm.deadlinekeeper;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.sjm.deadlinekeeper.data.DemoData;
import com.sjm.deadlinekeeper.data.SettingsDao;

/**
 * 首次使用引导：4 步讲清楚主界面、AI 抽取、拆解、复盘。
 * 看完或跳过都写 onboarded=1，下次启动不再打扰。示例数据随时可以从这里载入。
 */
public class OnboardingActivity extends AppCompatActivity {

    private static final int STEP_COUNT = 4;

    private int step = 0;
    private TextView stepView;
    private TextView titleView;
    private TextView descView;
    private View[] dots;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);

        stepView = findViewById(R.id.onboard_step);
        titleView = findViewById(R.id.onboard_title);
        descView = findViewById(R.id.onboard_desc);
        dots = new View[]{findViewById(R.id.dot1), findViewById(R.id.dot2),
                findViewById(R.id.dot3), findViewById(R.id.dot4)};

        MaterialButton btnNext = findViewById(R.id.btn_next);
        MaterialButton btnPrev = findViewById(R.id.btn_prev);

        btnNext.setOnClickListener(v -> {
            if (step >= STEP_COUNT - 1) {
                finishOnboarding();
            } else {
                step++;
                render();
            }
        });
        btnPrev.setOnClickListener(v -> {
            if (step > 0) {
                step--;
                render();
            }
        });
        findViewById(R.id.btn_skip).setOnClickListener(v -> finishOnboarding());
        findViewById(R.id.btn_demo).setOnClickListener(v -> {
            boolean loaded = DemoData.loadFull(this);
            Toast.makeText(this, loaded ? R.string.onboard_demo_ok : R.string.onboard_demo_exists,
                    Toast.LENGTH_SHORT).show();
        });

        render();
    }

    private void render() {
        stepView.setText(getString(R.string.onboard_step, step + 1, STEP_COUNT));
        int titleRes;
        int descRes;
        switch (step) {
            case 0:
                titleRes = R.string.onboard_1_title;
                descRes = R.string.onboard_1_desc;
                break;
            case 1:
                titleRes = R.string.onboard_2_title;
                descRes = R.string.onboard_2_desc;
                break;
            case 2:
                titleRes = R.string.onboard_3_title;
                descRes = R.string.onboard_3_desc;
                break;
            default:
                titleRes = R.string.onboard_4_title;
                descRes = R.string.onboard_4_desc;
                break;
        }
        titleView.setText(titleRes);
        descView.setText(descRes);

        for (int i = 0; i < dots.length; i++) {
            dots[i].setBackgroundColor(getColor(i == step ? R.color.primary : R.color.divider));
        }

        ((MaterialButton) findViewById(R.id.btn_next)).setText(step == STEP_COUNT - 1
                ? R.string.onboard_start : R.string.onboard_next);
        findViewById(R.id.btn_prev).setVisibility(step == 0 ? View.INVISIBLE : View.VISIBLE);
    }

    private void finishOnboarding() {
        new SettingsDao(this).put("onboarded", "1");
        finish();
    }

    @Override
    public void onBackPressed() {
        // 返回键也算看过了，避免每次启动都弹
        finishOnboarding();
        super.onBackPressed();
    }
}
