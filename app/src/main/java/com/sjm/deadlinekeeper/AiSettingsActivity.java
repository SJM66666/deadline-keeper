package com.sjm.deadlinekeeper;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.sjm.deadlinekeeper.util.RemoteAi;

/**
 * AI 设置：填 OpenAI 兼容接口的地址、模型名和 Key，并提供常用服务预设与连接自检。
 * AI 功能必须联网并配置好这里才能用；配置只写进本机 settings 表。
 */
public class AiSettingsActivity extends AppCompatActivity {

    private TextInputEditText etBase;
    private TextInputEditText etModel;
    private TextInputEditText etKey;
    private TextView stateView;
    private TextView testView;
    private MaterialButton btnTest;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.title_ai_settings);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());

        etBase = findViewById(R.id.et_ai_base);
        etModel = findViewById(R.id.et_ai_model);
        etKey = findViewById(R.id.et_ai_key);
        stateView = findViewById(R.id.ai_state);
        testView = findViewById(R.id.tv_ai_test);
        btnTest = findViewById(R.id.btn_ai_test);

        RemoteAi.Config c = RemoteAi.load(this);
        // 没配置过就把常用示例直接填进文本框，省得用户猜格式
        etBase.setText(c.baseUrl.isEmpty() ? RemoteAi.DEFAULT_BASE : c.baseUrl);
        etModel.setText(c.model.isEmpty() ? RemoteAi.DEFAULT_MODEL : c.model);
        etKey.setText(c.apiKey);
        refreshState();

        buildPresetChips();

        findViewById(R.id.btn_ai_save).setOnClickListener(v -> {
            RemoteAi.Config cfg = readForm();
            if (!cfg.ready()) {
                Toast.makeText(this, R.string.ai_need_all, Toast.LENGTH_LONG).show();
                return;
            }
            RemoteAi.save(this, cfg);
            Toast.makeText(this, R.string.ai_saved, Toast.LENGTH_SHORT).show();
            refreshState();
        });
        btnTest.setOnClickListener(v -> test());
        findViewById(R.id.btn_ai_clear).setOnClickListener(v -> {
            RemoteAi.clear(this);
            etBase.setText("");
            etModel.setText("");
            etKey.setText("");
            testView.setVisibility(android.view.View.GONE);
            Toast.makeText(this, R.string.ai_cleared, Toast.LENGTH_SHORT).show();
            refreshState();
        });
    }

    /** 每个预设一个 chip，点一下把地址和模型名填进输入框，Key 仍需自己填。 */
    private void buildPresetChips() {
        ChipGroup group = findViewById(R.id.chip_presets);
        for (final RemoteAi.Preset p : RemoteAi.PRESETS) {
            Chip chip = new Chip(this);
            chip.setText(p.name);
            chip.setCheckable(false);
            chip.setChipBackgroundColor(android.content.res.ColorStateList.valueOf(
                    getColor(R.color.bg)));
            chip.setTextColor(getColor(R.color.primary));
            chip.setOnClickListener(v -> {
                etBase.setText(p.base);
                etModel.setText(p.model);
                Toast.makeText(this,
                        getString(R.string.ai_preset_filled, p.name, p.model,
                                getString(p.vision ? R.string.ai_vision_yes : R.string.ai_vision_no)),
                        Toast.LENGTH_LONG).show();
            });
            group.addView(chip);
        }
    }

    private RemoteAi.Config readForm() {
        RemoteAi.Config cfg = new RemoteAi.Config();
        cfg.baseUrl = text(etBase);
        cfg.model = text(etModel);
        cfg.apiKey = text(etKey);
        return cfg;
    }

    /** 用一句最短的请求验证连通性，结果写在按钮下方。 */
    private void test() {
        final RemoteAi.Config cfg = readForm();
        if (!cfg.ready()) {
            Toast.makeText(this, R.string.ai_test_need, Toast.LENGTH_LONG).show();
            return;
        }
        if (!RemoteAi.online(this)) {
            showTest(getString(R.string.ai_net_offline), false);
            return;
        }
        btnTest.setEnabled(false);
        btnTest.setText(R.string.ai_testing);
        showTest(getString(R.string.ai_testing), null);
        new Thread(() -> {
            try {
                final long ms = RemoteAi.test(cfg);
                runOnUiThread(() -> {
                    btnTest.setEnabled(true);
                    btnTest.setText(R.string.ai_test);
                    showTest(getString(R.string.ai_test_ok, cfg.model, ms), true);
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    btnTest.setEnabled(true);
                    btnTest.setText(R.string.ai_test);
                    String reason = e.getMessage() == null ? "未知原因" : e.getMessage();
                    showTest(getString(R.string.ai_test_fail, reason), false);
                });
            }
        }).start();
    }

    /** ok=null 表示进行中，用中性色。 */
    private void showTest(String text, Boolean ok) {
        testView.setVisibility(android.view.View.VISIBLE);
        testView.setGravity(Gravity.START);
        testView.setText(text);
        if (ok == null) {
            testView.setTextColor(getColor(R.color.text_secondary));
        } else {
            testView.setTextColor(getColor(ok ? R.color.success : R.color.danger));
        }
    }

    private void refreshState() {
        RemoteAi.Config c = RemoteAi.load(this);
        if (c.ready()) {
            stateView.setText(getString(R.string.ai_state_ready, c.model));
            stateView.setTextColor(getColor(R.color.success));
        } else {
            stateView.setText(R.string.ai_state_local);
            stateView.setTextColor(getColor(R.color.accent_dark));
        }
    }

    private String text(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }
}