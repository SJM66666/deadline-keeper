package com.sjm.deadlinekeeper.util;

import android.content.Context;

import com.sjm.deadlinekeeper.data.SettingsDao;
import com.sjm.deadlinekeeper.model.Subtask;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.model.TaskDraft;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 可选的大模型接入：任何 OpenAI 兼容的 /chat/completions 接口都能用（云端服务或本地 Ollama）。
 * 只在用户填了地址、模型、Key 时才启用；任何异常都抛给调用方，由调用方决定回退到本地规则。
 */
public final class RemoteAi {

    public static final String DEFAULT_BASE = "https://api.openai.com/v1";
    public static final String DEFAULT_MODEL = "gpt-4o-mini";

    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 25000;

    private static final String KEY_BASE = "ai_base";
    private static final String KEY_MODEL = "ai_model";
    private static final String KEY_KEY = "ai_key";

    private static final DateTimeFormatter DUE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** 配置仅在内存里流转，落盘只在用户点保存时发生。 */
    public static class Config {
        public String baseUrl = "";
        public String apiKey = "";
        public String model = "";

        public boolean ready() {
            return !isBlank(baseUrl) && !isBlank(apiKey) && !isBlank(model);
        }
    }

    private RemoteAi() {
    }

    // ---------------- 配置读写 ----------------

    public static Config load(Context context) {
        SettingsDao dao = new SettingsDao(context);
        Config c = new Config();
        c.baseUrl = dao.get(KEY_BASE, "");
        c.model = dao.get(KEY_MODEL, "");
        c.apiKey = dao.get(KEY_KEY, "");
        return c;
    }

    public static void save(Context context, Config c) {
        SettingsDao dao = new SettingsDao(context);
        dao.put(KEY_BASE, trimToEmpty(c.baseUrl));
        dao.put(KEY_MODEL, trimToEmpty(c.model));
        dao.put(KEY_KEY, trimToEmpty(c.apiKey));
    }

    public static void clear(Context context) {
        SettingsDao dao = new SettingsDao(context);
        dao.put(KEY_BASE, "");
        dao.put(KEY_MODEL, "");
        dao.put(KEY_KEY, "");
    }

    // ---------------- 三个 AI 能力 ----------------

    /** 从一段群通知里抽取任务草稿。模型返回无法解析时抛异常，调用方回退本地规则。 */
    public static List<TaskDraft> extract(Config cfg, String raw) throws Exception {
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String system = "你是「骄猫DDL」的任务抽取助手。用户会给你一段学校群通知，请把其中明确提到的待办任务抽成 JSON 数组，"
                + "每个元素包含：title（任务名，简短，去掉日期时间）、course（课程或类别，没有就空字符串）、"
                + "due（截止时间，格式 yyyy-MM-dd HH:mm，没写日期就空字符串）、minutes（预估耗时，整数分钟）、"
                + "priority（0 低 / 1 中 / 2 高）。当前时间是 " + now + "。只输出 JSON 数组，不要任何解释，没有任务就输出 []。";
        String content = chat(cfg, system, raw);
        JSONArray arr = parseArray(content);

        List<TaskDraft> drafts = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String title = o.optString("title", "").trim();
            if (title.isEmpty()) {
                continue;
            }
            TaskDraft d = new TaskDraft();
            d.title = title.length() > 30 ? title.substring(0, 30) : title;
            d.course = o.optString("course", "").trim();
            d.source = title;
            d.dueAt = parseDue(o.optString("due", ""));
            if (d.dueAt <= 0) {
                d.dueAt = AiRules.defaultDue();
            }
            int minutes = o.optInt("minutes", 0);
            if (minutes <= 0) {
                minutes = AiRules.estimate(title);
            }
            d.estMinutes = Math.max(5, Math.min(minutes, 6000));
            int priority = o.optInt("priority", Task.PRIORITY_MID);
            d.priority = Math.max(Task.PRIORITY_LOW, Math.min(priority, Task.PRIORITY_HIGH));
            drafts.add(d);
        }
        return drafts;
    }

    /** 把一个大任务拆成 3—5 步子任务，并给出各自估时。 */
    public static List<Subtask> breakdown(Config cfg, String title, int totalMinutes) throws Exception {
        String system = "你是「骄猫DDL」的任务拆解助手。请把一个待办任务拆成 3 到 5 个按顺序可执行的子任务，"
                + "并给每个子任务预估分钟数，总和尽量接近但不明显超过总估时。"
                + "只输出 JSON 数组，每个元素形如 {\"title\":\"子任务内容\",\"minutes\":45}，不要任何解释。";
        String user = "任务：" + title + "\n总估时：" + totalMinutes + " 分钟";
        String content = chat(cfg, system, user);
        JSONArray arr = parseArray(content);

        List<Subtask> items = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String t = o.optString("title", "").trim();
            if (t.isEmpty()) {
                continue;
            }
            int m = o.optInt("minutes", 0);
            if (m <= 0) {
                m = 15;
            }
            items.add(new Subtask(t, Math.max(5, Math.min(m, 6000))));
            if (items.size() >= 6) {
                break;
            }
        }
        if (items.isEmpty()) {
            throw new IOException("模型没有返回可用的子任务");
        }
        return items;
    }

    // ---------------- HTTP 与 JSON ----------------

    private static String chat(Config cfg, String system, String user) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("model", cfg.model);
        payload.put("temperature", 0.2);
        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "system").put("content", system));
        messages.put(new JSONObject().put("role", "user").put("content", user));
        payload.put("messages", messages);

        String body = post(cfg, chatUrl(cfg), payload.toString());
        JSONObject root = new JSONObject(body);
        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new IOException("模型没有返回内容");
        }
        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        if (message == null) {
            throw new IOException("模型没有返回内容");
        }
        String content = message.optString("content", "");
        if (isBlank(content)) {
            throw new IOException("模型返回了空内容");
        }
        return content;
    }

    private static String chatUrl(Config cfg) {
        String base = cfg.baseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.endsWith("/chat/completions")) {
            return base;
        }
        return base + "/chat/completions";
    }

    private static String post(Config cfg, String url, String json) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Authorization", "Bearer " + cfg.apiKey.trim());

            byte[] data = json.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(data);
                os.flush();
            }

            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String body = is == null ? "" : readAll(is);

            if (code == 401 || code == 403) {
                throw new IOException("Key 不对或没有权限（HTTP " + code + "）");
            }
            if (code == 404) {
                throw new IOException("接口地址或模型名不对（HTTP 404）");
            }
            if (code == 429) {
                throw new IOException("请求太频繁或额度不足（HTTP 429）");
            }
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            return body;
        } catch (java.net.SocketTimeoutException e) {
            throw new IOException("请求超时");
        } catch (java.net.UnknownHostException e) {
            throw new IOException("网络不可用或域名解析失败");
        } catch (java.net.ConnectException e) {
            throw new IOException("连不上服务器");
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readAll(InputStream is) throws IOException {
        try (InputStream in = is) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** 模型有时会把 JSON 包在 ```json 代码块里，或者前后带几句话；截出最外层的数组再解析。 */
    private static JSONArray parseArray(String content) throws Exception {
        String s = content.trim();
        int start = s.indexOf('[');
        int end = s.lastIndexOf(']');
        if (start < 0 || end <= start) {
            throw new IOException("返回里没有 JSON 数组");
        }
        String json = s.substring(start, end + 1);
        return new JSONArray(json);
    }

    private static long parseDue(String text) {
        if (isBlank(text)) {
            return 0;
        }
        String s = text.trim().replace('/', '-').replace('T', ' ');
        try {
            LocalDateTime ldt = LocalDateTime.parse(s, DUE_FMT);
            return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (Exception ignored) {
            // 试一下只给了日期的情况
        }
        try {
            LocalDate d = LocalDate.parse(s);
            return LocalDateTime.of(d, LocalTime.of(23, 59))
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }
}