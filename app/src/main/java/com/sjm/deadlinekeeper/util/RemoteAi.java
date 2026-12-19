package com.sjm.deadlinekeeper.util;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import com.sjm.deadlinekeeper.data.SettingsDao;
import com.sjm.deadlinekeeper.model.Subtask;
import com.sjm.deadlinekeeper.model.Task;
import com.sjm.deadlinekeeper.model.TaskDraft;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 在线大模型接入：任何 OpenAI 兼容的 /chat/completions 接口都能用。
 * AI 功能必须联网；没有网络时由调用方提示用户手动新建。
 * 支持文字抽取、图片识别抽取（多模态）和任务拆解，并提供连接自检。
 */
public final class RemoteAi {

    public static final String DEFAULT_BASE = "https://dashscope.aliyuncs.com/compatible-mode/v1";
    public static final String DEFAULT_MODEL = "qwen-vl-max";

    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 60000;
    private static final int READ_TIMEOUT_IMAGE_MS = 90000;
    private static final int READ_TIMEOUT_TEST_MS = 20000;
    private static final int MAX_ATTEMPTS = 2;

    private static final String KEY_BASE = "ai_base";
    private static final String KEY_MODEL = "ai_model";
    private static final String KEY_KEY = "ai_key";

    private static final DateTimeFormatter DUE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** 常用 OpenAI 兼容服务：国内可直接访问的放前面；vision 表示支持图片输入。 */
    public static final Preset[] PRESETS = new Preset[]{
            new Preset("阿里百炼·通义", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-vl-max", true),
            new Preset("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", false),
            new Preset("智谱 GLM", "https://open.bigmodel.cn/api/paas/v4", "glm-4v-flash", true),
            new Preset("Kimi", "https://api.moonshot.cn/v1", "moonshot-v1-8k", false),
            new Preset("OpenAI", DEFAULT_BASE, DEFAULT_MODEL, true)
    };

    /** 一组预设的服务信息。 */
    public static class Preset {
        public final String name;
        public final String base;
        public final String model;
        public final boolean vision;

        Preset(String name, String base, String model, boolean vision) {
            this.name = name;
            this.base = base;
            this.model = model;
            this.vision = vision;
        }
    }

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

    // ---------------- 网络与配置 ----------------

    /** 当前是否有可用的数据网络（WLAN 或移动数据）。 */
    public static boolean online(Context context) {
        if (context == null) {
            return false;
        }
        ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return false;
        }
        Network network = cm.getActiveNetwork();
        if (network == null) {
            return false;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        return caps != null
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED);
    }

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

    /** 从一段文字通知里抽取任务草稿。任何失败都抛异常，由调用方提示用户。 */
    public static List<TaskDraft> extract(Config cfg, String raw) throws Exception {
        String content = chat(cfg, buildExtractSystem(), raw, READ_TIMEOUT_MS);
        return parseDrafts(content);
    }

    /** 从一张图片（JPEG 的 Base64）里识别文字并抽取任务；extraText 为用户同时粘贴的文字，可为空。 */
    public static List<TaskDraft> extractFromImage(Config cfg, String base64Jpeg, String extraText) throws Exception {
        JSONArray parts = new JSONArray();
        String ask = "请先逐字看清图片里的全部文字（可能是群聊截图、通知截图、纸质通知或黑板板书），"
                + "再从中抽取待办任务；如果图片里没有待办事项就返回空数组。";
        if (!isBlank(extraText)) {
            ask = ask + "\n\n用户补充的文字（一并参考）：\n" + extraText;
        }
        parts.put(new JSONObject().put("type", "text").put("text", ask));
        parts.put(new JSONObject()
                .put("type", "image_url")
                .put("image_url", new JSONObject().put("url", "data:image/jpeg;base64," + base64Jpeg)));
        String content = chat(cfg, buildExtractSystem(), parts, READ_TIMEOUT_IMAGE_MS);
        return parseDrafts(content);
    }

    /** 把一个大任务拆成 3—6 步可执行的子任务，并给出各自估时。 */
    public static List<Subtask> breakdown(Config cfg, String title, int totalMinutes) throws Exception {
        String system = "你是「MUDDL」的任务拆解助手，熟悉大学生做作业、写报告、做课程设计和准备考试的真实过程。"
                + "请把一个待办任务拆成 3 到 6 个按先后顺序、马上可以动手的子任务，并按任务类型与总估时给每步分配合适的分钟数，"
                + "各步之和尽量接近总估时，误差不超过 20%。要求：\n"
                + "1. 子任务具体可执行、以动词开头，例如「通读题目并列出要点」「查三篇相关文献并做摘录」，不要写「准备阶段」这类空话。\n"
                + "2. 按真实做事顺序排列：先明确要求与收集材料，再动手完成主体，最后检查与提交。\n"
                + "3. 不要输出与任务无关的步骤，也不要重复。\n"
                + "只输出 JSON 数组，每个元素形如 {\"title\":\"子任务内容\",\"minutes\":45}，不要任何解释或 Markdown 代码块。";
        String user = "任务：" + title + "\n总估时：" + totalMinutes + " 分钟";
        String content = chat(cfg, system, user, READ_TIMEOUT_MS);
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
            if (items.size() >= 8) {
                break;
            }
        }
        if (items.isEmpty()) {
            throw new IOException("模型没有返回可用的子任务");
        }
        return items;
    }

    /** 用一句最短的请求验证地址、模型名和 Key 是否可用，返回耗时毫秒；失败抛异常。 */
    public static long test(Config cfg) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("model", cfg.model);
        payload.put("temperature", 0);
        payload.put("max_tokens", 8);
        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "user").put("content", "只回复两个字：正常"));
        payload.put("messages", messages);
        long start = System.currentTimeMillis();
        post(cfg, chatUrl(cfg), payload.toString(), READ_TIMEOUT_TEST_MS, 1);
        return System.currentTimeMillis() - start;
    }

    // ---------------- 提示词与结果解析 ----------------

    private static String buildExtractSystem() {
        LocalDateTime nowLdt = LocalDateTime.now();
        String week = nowLdt.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.CHINA);
        String now = nowLdt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        return "你是「MUDDL」的任务抽取助手，擅长从大学课程群通知、作业布置、社团与团务消息里整理待办。\n"
                + "当前时间：" + now + "（" + week + "）。请据此把「今天、明天、后天、今晚、下周三、这周五、月底」等相对说法换算成具体日期；"
                + "没写年份时按最近的将来算；只说日期没说时刻按当天 23:59；说「晚上」按 20:00，「中午」按 12:00，「早上」按 08:00。\n"
                + "把用户给的内容里明确提到的待办事项抽成 JSON 数组，每个元素包含：\n"
                + "- title：简短动宾短语，去掉序号、日期、时间和语气词，不超过 20 字，例如「高等数学第 9 章习题」；\n"
                + "- course：课程或组织名（如「高等数学」「大学英语」「数字经济概论」「团委」「班会」），没有就空字符串；\n"
                + "- due：截止时间，格式 yyyy-MM-dd HH:mm，24 小时制；完全没提时间就空字符串；\n"
                + "- minutes：预估需要投入的分钟数，按任务类型合理估计：作业 60—120，报告/论文 180—360，复习 90—180，"
                + "课程设计 300—600，填表/报名 10—30，团务材料 60—120；\n"
                + "- priority：0 低 / 1 中 / 2 高。考试、48 小时内截止、标注紧急、大作业或报告给 2；例行通知和可选事项给 0；其余给 1。\n"
                + "规则：一条通知里有多件事要拆成多条；只是提醒、寒暄、已完成的事不要抽；同一件事不要重复；"
                + "如果内容里出现的是图片，先准确识别图中文字再抽取，不要编造图中没有的信息。\n"
                + "只输出 JSON 数组，不要任何解释或 Markdown 代码块；没有任务就输出 []。";
    }

    private static List<TaskDraft> parseDrafts(String content) throws Exception {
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

    // ---------------- HTTP 与 JSON ----------------

    private static String chat(Config cfg, String system, Object userContent, int readTimeoutMs) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("model", cfg.model);
        payload.put("temperature", 0.2);
        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "system").put("content", system));
        messages.put(new JSONObject().put("role", "user").put("content", userContent));
        payload.put("messages", messages);

        String body = post(cfg, chatUrl(cfg), payload.toString(), readTimeoutMs, MAX_ATTEMPTS);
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

    /** 网络层抖动时自动重试一次；HTTP 4xx/5xx 不重试，直接报原因。 */
    private static String post(Config cfg, String url, String json, int readTimeoutMs, int maxAttempts)
            throws Exception {
        IOException last = null;
        int attempts = Math.max(1, maxAttempts);
        for (int i = 1; i <= attempts; i++) {
            try {
                return postOnce(cfg, url, json, readTimeoutMs);
            } catch (Retryable e) {
                last = e.detail;
                if (i < attempts) {
                    try {
                        Thread.sleep(1200L);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }
        throw last == null ? new IOException("请求失败") : last;
    }

    /** 可重试的网络异常包装。 */
    private static class Retryable extends Exception {
        final IOException detail;

        Retryable(IOException detail) {
            this.detail = detail;
        }
    }

    private static String postOnce(Config cfg, String url, String json, int readTimeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(readTimeoutMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Authorization", "Bearer " + cfg.apiKey.trim());

            try {
                conn.connect();
            } catch (java.net.SocketTimeoutException e) {
                throw new Retryable(new IOException("连接接口地址超时（" + (CONNECT_TIMEOUT_MS / 1000)
                        + " 秒）。国内网络通常连不上 api.openai.com，请在「AI 设置」换成国内可访问的服务"));
            } catch (java.net.UnknownHostException e) {
                throw new Retryable(new IOException("域名解析失败，请检查接口地址是否写对、网络是否正常"));
            } catch (java.net.ConnectException e) {
                throw new Retryable(new IOException("连不上服务器，请检查接口地址是否正确"));
            }

            byte[] data = json.getBytes(StandardCharsets.UTF_8);
            try (java.io.OutputStream os = conn.getOutputStream()) {
                os.write(data);
                os.flush();
            }

            int code;
            try {
                code = conn.getResponseCode();
            } catch (java.net.SocketTimeoutException e) {
                throw new Retryable(new IOException("模型响应超时（" + (readTimeoutMs / 1000)
                        + " 秒）。网络较慢或模型在排队，可以重试，或换一个更快的模型"));
            }
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String body;
            try {
                body = is == null ? "" : readAll(is);
            } catch (java.net.SocketTimeoutException e) {
                throw new Retryable(new IOException("读取返回内容超时（" + (readTimeoutMs / 1000) + " 秒），请重试"));
            }

            if (code == 401 || code == 403) {
                throw new IOException("Key 不对或没有权限（HTTP " + code + "），请到「AI 设置」核对 API Key");
            }
            if (code == 404) {
                throw new IOException("接口地址或模型名不对（HTTP 404），请用「测试连接」核对");
            }
            if (code == 429) {
                throw new IOException("请求太频繁或额度不足（HTTP 429），稍后再试或检查账户余额");
            }
            if (code < 200 || code >= 300) {
                throw new IOException("服务返回 HTTP " + code);
            }
            return body;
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