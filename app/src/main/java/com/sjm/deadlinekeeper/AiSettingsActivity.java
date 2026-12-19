package com.sjm.deadlinekeeper;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;
import com.sjm.deadlinekeeper.util.RemoteAi;

/**
 * AI 设置（可选）：填 OpenAI 兼容接口的地址、模型名和 Key。
 * 不填也能用——那时 AI 功能走本地规则。配置只写进本机 settings 表。
 */
public class AiSettingsActivity extends AppCompatActivity {

    private TextInputEditText etBase;
    private TextInputEditText etModel;
    private TextInputEditText etKey;
    private TextView stateView;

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

        RemoteAi.Config c = RemoteAi.load(this);
        etBase.setText(c.baseUrl);
        etModel.setText(c.model);
        etKey.setText(c.apiKey);
        etBase.setHint(getString(R.string.ai_field_base) + "\n" + RemoteAi.DEFAULT_BASE);
        etModel.setHint(getString(R.string.ai_field_model) + "\n" + RemoteAi.DEFAULT_MODEL);
        refreshState();

        findViewById(R.id.btn_ai_save).setOnClickListener(v -> {
            RemoteAi.Config cfg = new RemoteAi.Config();
            cfg.baseUrl = text(etBase);
            cfg.model = text(etModel);
            cfg.apiKey = text(etKey);
            if (TextUtils.isEmpty(cfg.baseUrl) || TextUtils.isEmpty(cfg.model) || TextUtils.isEmpty(cfg.apiKey)) {
                Toast.makeText(this, R.string.ai_need_all, Toast.LENGTH_LONG).show();
                return;
            }
            RemoteAi.save(this, cfg);
            Toast.makeText(this, R.string.ai_saved, Toast.LENGTH_SHORT).show();
            refreshState();
        });
        findViewById(R.id.btn_ai_clear).setOnClickListener(v -> {
            RemoteAi.clear(this);
            etBase.setText("");
            etModel.setText("");
            etKey.setText("");
            Toast.makeText(this, R.string.ai_cleared, Toast.LENGTH_SHORT).show();
            refreshState();
        });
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