package com.sjm.deadlinekeeper;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.sjm.deadlinekeeper.data.CourseDao;
import com.sjm.deadlinekeeper.data.TaskDao;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.model.TaskDraft;
import com.sjm.deadlinekeeper.ui.DuePickerDialog;
import com.sjm.deadlinekeeper.util.AiRules;
import com.sjm.deadlinekeeper.util.AiUi;
import com.sjm.deadlinekeeper.util.RemoteAi;
import com.sjm.deadlinekeeper.util.ReminderScheduler;
import com.sjm.deadlinekeeper.util.TimeUtils;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * AI 录入：粘贴一段群通知，或选一张通知截图，交给在线大模型抽取任务草稿，逐条确认后导入。
 * AI 必须联网：没网或没配置模型时先弹窗说明，不静默降级；手动新建始终可用。
 */
public class AiPasteActivity extends AppCompatActivity {

    private static final int MAX_LEN = 5000;
    private static final int MAX_IMAGE_EDGE = 1400;

    private static final String SAMPLE =
            "各位同学好，本周几件事提醒一下：\n"
                    + "1. 高等数学第 9 章习题下周三晚上 8 点前交，写到作业本上；\n"
                    + "2. 大学英语 Unit 5 听力作业明天下午 3 点截止，交到学习通；\n"
                    + "3. 课程设计要交源码和说明文档，12月28日 23:59 提交，别拖到最后；\n"
                    + "4. 团日活动总结这周五前发我，需要两张现场照片；\n"
                    + "5. 有空的话把下周的班会材料准备一下。";

    private TaskDao taskDao;
    private CourseDao courseDao;
    private TextInputEditText etContent;
    private TextView summaryView;
    private TextView emptyView;
    private MaterialButton btnImport;
    private MaterialButton btnRun;
    private MaterialButton btnPickImage;
    private MaterialButton btnSample;
    private View imageRow;
    private ImageView ivPicked;
    private TextView tvImageRemove;
    private DraftAdapter adapter;

    private final List<TaskDraft> drafts = new ArrayList<>();
    private Uri pickedImage = null;

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    pickedImage = uri;
                    showPickedImage();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_paste);

        taskDao = new TaskDao(this);
        courseDao = new CourseDao(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.title_ai_paste);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());

        etContent = findViewById(R.id.et_content);
        summaryView = findViewById(R.id.ai_summary);
        emptyView = findViewById(R.id.empty_text);
        btnImport = findViewById(R.id.btn_import);
        btnPickImage = findViewById(R.id.btn_pick_image);
        btnSample = findViewById(R.id.btn_sample);
        imageRow = findViewById(R.id.image_row);
        ivPicked = findViewById(R.id.iv_picked);
        tvImageRemove = findViewById(R.id.tv_image_remove);
        RecyclerView recycler = findViewById(R.id.recycler);

        adapter = new DraftAdapter();
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        btnSample.setOnClickListener(v -> {
            etContent.setText(SAMPLE);
            etContent.setSelection(SAMPLE.length());
        });
        btnPickImage.setOnClickListener(v -> {
            if (!AiUi.ensureReady(this)) {
                return;
            }
            pickImageLauncher.launch("image/*");
        });
        tvImageRemove.setOnClickListener(v -> {
            pickedImage = null;
            showPickedImage();
        });
        btnRun = findViewById(R.id.btn_run);
        btnRun.setOnClickListener(v -> run());
        btnImport.setOnClickListener(v -> doImport());

        updateImportButton();
    }

    private void showPickedImage() {
        if (pickedImage == null) {
            imageRow.setVisibility(View.GONE);
            ivPicked.setImageDrawable(null);
        } else {
            imageRow.setVisibility(View.VISIBLE);
            ivPicked.setImageURI(null);
            ivPicked.setImageURI(pickedImage);
        }
    }

    private void run() {
        String raw = etContent.getText() == null ? "" : etContent.getText().toString().trim();
        final boolean fromImage = pickedImage != null;
        if (TextUtils.isEmpty(raw) && !fromImage) {
            Toast.makeText(this, R.string.ai_paste_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        if (raw.length() > MAX_LEN) {
            raw = raw.substring(0, MAX_LEN);
            etContent.setText(raw);
            Toast.makeText(this, "内容太长，只取前 " + MAX_LEN + " 个字", Toast.LENGTH_SHORT).show();
        }
        if (!AiUi.ensureReady(this)) {
            return;
        }

        final String text = raw;
        final Uri imgUri = pickedImage;
        final RemoteAi.Config cfg = RemoteAi.load(this);
        summaryView.setText("");
        emptyView.setVisibility(View.GONE);

        setBusy(true, fromImage);
        new Thread(() -> {
            try {
                final List<TaskDraft> result;
                final String summary;
                if (imgUri != null) {
                    String b64 = encodeImage(imgUri);
                    if (b64 == null) {
                        throw new java.io.IOException(getString(R.string.ai_image_decode_fail));
                    }
                    result = RemoteAi.extractFromImage(cfg, b64, text);
                    summary = result.isEmpty() ? null
                            : getString(R.string.ai_image_remote_ok, cfg.model, result.size());
                } else {
                    result = RemoteAi.extract(cfg, text);
                    summary = result.isEmpty() ? null
                            : getString(R.string.ai_remote_ok, cfg.model, result.size());
                }
                runOnUiThread(() -> {
                    setBusy(false, false);
                    applyDrafts(result, summary, fromImage);
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    setBusy(false, false);
                    AiUi.showError(this, e.getMessage());
                });
            }
        }).start();
    }

    /** 把选中的图片缩到长边不超过 1400 像素并压成 JPEG，返回 Base64。 */
    private String encodeImage(Uri uri) {
        try {
            Bitmap bmp;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.Source src = ImageDecoder.createSource(getContentResolver(), uri);
                bmp = ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
                    int w = info.getSize().getWidth();
                    int h = info.getSize().getHeight();
                    int sample = 1;
                    while (Math.max(w, h) / sample > MAX_IMAGE_EDGE) {
                        sample *= 2;
                    }
                    decoder.setTargetSampleSize(sample);
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            } else {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(is, null, bounds);
                }
                int sample = 1;
                while (Math.max(bounds.outWidth, bounds.outHeight) / sample > MAX_IMAGE_EDGE) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    bmp = BitmapFactory.decodeStream(is, null, opts);
                }
            }
            if (bmp == null) {
                return null;
            }
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            int max = Math.max(w, h);
            if (max > MAX_IMAGE_EDGE) {
                float scale = MAX_IMAGE_EDGE / (float) max;
                bmp = Bitmap.createScaledBitmap(bmp, Math.round(w * scale), Math.round(h * scale), true);
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos);
            return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    private void applyDrafts(List<TaskDraft> incoming, String summaryText, boolean fromImage) {
        drafts.clear();
        drafts.addAll(incoming);
        adapter.notifyDataSetChanged();
        if (drafts.isEmpty()) {
            summaryView.setText("");
            emptyView.setText(fromImage ? R.string.ai_image_none : R.string.ai_paste_none);
            emptyView.setVisibility(View.VISIBLE);
        } else {
            summaryView.setText(summaryText != null ? summaryText
                    : getString(R.string.ai_paste_found, drafts.size()));
            emptyView.setVisibility(View.GONE);
        }
        updateImportButton();
    }

    private void setBusy(boolean busy, boolean imageMode) {
        btnRun.setEnabled(!busy);
        btnRun.setText(busy ? getString(imageMode ? R.string.ai_image_loading : R.string.ai_loading)
                : getString(R.string.ai_paste_run));
        btnPickImage.setEnabled(!busy);
        btnSample.setEnabled(!busy);
    }

    private int selectedCount() {
        int count = 0;
        for (TaskDraft d : drafts) {
            if (d.selected) {
                count++;
            }
        }
        return count;
    }

    private void updateImportButton() {
        int count = selectedCount();
        btnImport.setEnabled(count > 0);
        btnImport.setText(getString(R.string.ai_paste_import, count));
    }

    private void doImport() {
        int selected = selectedCount();
        if (selected == 0) {
            Toast.makeText(this, R.string.ai_paste_nothing_selected, Toast.LENGTH_SHORT).show();
            return;
        }

        List<Task> existing = taskDao.listAll(TaskDao.SORT_DUE);
        int imported = 0;
        int skipped = 0;
        for (TaskDraft draft : drafts) {
            if (!draft.selected) {
                continue;
            }
            if (isDuplicate(draft, existing)) {
                skipped++;
                continue;
            }
            Task task = new Task();
            task.title = draft.title;
            task.dueAt = draft.dueAt;
            task.estMinutes = draft.estMinutes;
            task.priority = draft.priority;
            task.note = "";
            task.courseId = courseDao.findOrCreate(draft.course);
            taskDao.insert(task);
            imported++;
        }

        ReminderScheduler.reschedule(this);
        if (imported > 0) {
            String msg = getString(R.string.ai_paste_imported, imported);
            if (skipped > 0) {
                msg = msg + "，" + getString(R.string.ai_paste_skipped, skipped);
            }
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            finish();
        } else {
            Toast.makeText(this, getString(R.string.ai_paste_skipped, skipped), Toast.LENGTH_LONG).show();
        }
    }

    /** 同名且同一天到期的算重复，避免同一段通知被导两次。 */
    private boolean isDuplicate(TaskDraft draft, List<Task> existing) {
        for (Task t : existing) {
            if (!t.title.equals(draft.title)) {
                continue;
            }
            if (sameDay(t.dueAt, draft.dueAt)) {
                return true;
            }
        }
        return false;
    }

    private boolean sameDay(long a, long b) {
        Calendar ca = Calendar.getInstance();
        ca.setTimeInMillis(a);
        Calendar cb = Calendar.getInstance();
        cb.setTimeInMillis(b);
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR)
                && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR);
    }

    private void editDraft(final TaskDraft draft, final int position) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_draft_edit, null);
        final TextInputEditText etTitle = view.findViewById(R.id.et_draft_title);
        final TextInputEditText etEst = view.findViewById(R.id.et_draft_est);
        final MaterialButton btnDue = view.findViewById(R.id.btn_draft_due);
        final ChipGroup chipPriority = view.findViewById(R.id.chip_draft_priority);

        etTitle.setText(draft.title);
        etEst.setText(String.valueOf(draft.estMinutes));
        btnDue.setText(TimeUtils.formatDateTime(draft.dueAt));
        if (draft.priority == Task.PRIORITY_HIGH) {
            chipPriority.check(R.id.draft_chip_high);
        } else if (draft.priority == Task.PRIORITY_LOW) {
            chipPriority.check(R.id.draft_chip_low);
        } else {
            chipPriority.check(R.id.draft_chip_mid);
        }

        final long[] dueHolder = new long[]{draft.dueAt};
        btnDue.setOnClickListener(v -> DuePickerDialog.show(this, dueHolder[0], millis -> {
            dueHolder[0] = millis;
            btnDue.setText(TimeUtils.formatDateTime(millis));
        }));

        new AlertDialog.Builder(this)
                .setTitle(draft.title)
                .setView(view)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_save, (dialog, which) -> {
                    String title = etTitle.getText() == null ? "" : etTitle.getText().toString().trim();
                    if (TextUtils.isEmpty(title)) {
                        Toast.makeText(this, R.string.err_title_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    draft.title = title;
                    draft.dueAt = dueHolder[0];
                    int est;
                    try {
                        est = Integer.parseInt(etEst.getText() == null ? "" : etEst.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        est = draft.estMinutes;
                    }
                    draft.estMinutes = Math.max(5, Math.min(est, 6000));
                    int checked = chipPriority.getCheckedChipId();
                    if (checked == R.id.draft_chip_high) {
                        draft.priority = Task.PRIORITY_HIGH;
                    } else if (checked == R.id.draft_chip_low) {
                        draft.priority = Task.PRIORITY_LOW;
                    } else {
                        draft.priority = Task.PRIORITY_MID;
                    }
                    adapter.notifyItemChanged(position);
                })
                .show();
    }

    private class DraftAdapter extends RecyclerView.Adapter<DraftAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_draft, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            final TaskDraft draft = drafts.get(position);
            holder.title.setText(draft.title);

            String course = TextUtils.isEmpty(draft.course) ? "未分类" : draft.course;
            String meta = course + " · " + TimeUtils.formatDateTime(draft.dueAt)
                    + " · 估时 " + TimeUtils.minutesText(draft.estMinutes);
            if (draft.source.length() > 0 && AiRules.parseDue(draft.source) == 0) {
                meta = meta + " · " + getString(R.string.ai_paste_no_due);
            }
            holder.meta.setText(meta);
            holder.source.setText(getString(R.string.ai_paste_source) + "：" + draft.source);

            int color;
            if (draft.priority == Task.PRIORITY_HIGH) {
                color = getColor(R.color.danger);
            } else if (draft.priority == Task.PRIORITY_LOW) {
                color = getColor(R.color.text_hint);
            } else {
                color = getColor(R.color.accent_dark);
            }
            holder.priority.setText(priorityText(draft.priority));
            holder.priority.setTextColor(color);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(getResources().getDisplayMetrics().density * 4f);
            bg.setColor(ColorUtils.setAlphaComponent(color, 28));
            holder.priority.setBackground(bg);

            holder.check.setOnCheckedChangeListener(null);
            holder.check.setChecked(draft.selected);
            holder.check.setOnCheckedChangeListener((buttonView, isChecked) -> {
                draft.selected = isChecked;
                updateImportButton();
            });
            holder.itemView.setOnClickListener(v -> editDraft(draft, position));
        }

        @Override
        public int getItemCount() {
            return drafts.size();
        }

        private String priorityText(int priority) {
            if (priority == Task.PRIORITY_HIGH) {
                return getString(R.string.priority_high);
            }
            if (priority == Task.PRIORITY_LOW) {
                return getString(R.string.priority_low);
            }
            return getString(R.string.priority_mid);
        }

        class Holder extends RecyclerView.ViewHolder {

            final MaterialCheckBox check;
            final TextView title;
            final TextView meta;
            final TextView source;
            final TextView priority;

            Holder(@NonNull View itemView) {
                super(itemView);
                check = itemView.findViewById(R.id.draft_check);
                title = itemView.findViewById(R.id.draft_title);
                meta = itemView.findViewById(R.id.draft_meta);
                source = itemView.findViewById(R.id.draft_source);
                priority = itemView.findViewById(R.id.draft_priority);
            }
        }
    }
}