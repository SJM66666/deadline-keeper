# 茂密DDL（Deadline Keeper）

《数智编程技术基础及应用》个人标志性成果。应用名「茂密DDL」，仓库与包名沿用 Deadline Keeper（`com.sjm.deadlinekeeper`）。课程任务、社团材料和团务工作散在微信群里，靠脑子记总会漏；这个应用把每条截止时间收进一个本地清单，先算清"这周到底有几件事、还剩几天"，再提醒你先做哪一件。

当前仓库是**第二轮迭代（v0.2）**：在录入与持久化之上，补上"算得清、提醒到"——优先级、两类排期冲突检测、今日清单、本周负荷、关键词检索、系统通知提醒。AI 拆解与估时复盘留到第三轮。

## 一、这一版做了什么

| 功能 | 状态 | 说明 |
|---|---|---|
| 任务列表（按截止时间排序） | 已完成 | 逾期项红色标注，48 小时内到期橙色标注 |
| 新增任务 | 已完成 | 内容、课程、截止日期时间、预估耗时、备注 |
| 编辑任务 | 已完成 | 从详情页进入，表单预填原值 |
| 删除任务 | 已完成 | 详情页与列表长按均可删除，二次确认 |
| 完成 / 恢复 | 已完成 | 列表长按或详情页切换，完成后标题加删除线 |
| 本地持久化 | 已完成 | SQLite，关掉再开数据还在 |
| 示例数据 | 已完成 | 首次安装写入 4 条任务与 3 门课程，避免空屏 |
| 空状态 | 已完成 | 列表为空时显示说明与"添加第一条任务"按钮 |
| 表单校验 | 已完成 | 内容为空、未选截止时间时给出提示，不写入脏数据 |
| 排序切换 | 已完成 | 按截止时间 / 按课程，选择存入 settings 表 |
| 清空全部数据 | 已完成 | 菜单项，带确认；清空后可演示空状态 |
| 课程自由填写 | 已完成（v0.2） | 新建任务时直接输入课程名，可留空；输入时提示已有课程，新名字自动建课程并分配颜色 |
| 优先级 | 已完成（v0.2） | 高 / 中 / 低三档，列表显示色块，可单独按优先级排序 |
| 两类冲突检测 | 已完成（v0.2） | ①工时重叠：把每件事看成占据「截止前预估工时」的一段，两段相交即冲突；②同日堆叠：同一天到期 3 项以上，或同一天同一门课 2 项以上 |
| 冲突展示 | 已完成（v0.2） | 首页横幅提示条数，冲突页逐条说明，详情页显示当前任务涉及的冲突 |
| 今日清单 | 已完成（v0.2） | 今天到期的任务 + 已逾期未完成的任务，顶部显示件数与累计工时 |
| 本周负荷视图 | 已完成（v0.2） | 周一到周日每天一条负荷条，按 4 小时/天为上限，超载标红 |
| 关键词检索 | 已完成（v0.2） | 标题 / 备注 / 课程名模糊匹配，空格分隔多关键词（先"全命中"，无结果再放宽为"任一命中"），可按全部 / 待办 / 已完成 / 逾期筛选 |
| 截止时间分两步选择并可退回 | 已完成（v0.2） | 先选日期再选时间，时间界面有「上一步」可以退回改日期 |
| 系统通知提醒 | 已完成（v0.2） | 截止前 2 小时、到点各提醒一次，每天 8:00 汇总当天任务；重启手机后自动重排 |
| AI 粘贴抽取、拆解估时 | 未完成 | 第三轮迭代 |

## 二、技术选型

| 项 | 选择 | 为什么 |
|---|---|---|
| 语言 | Java 17 | 避免引入 Kotlin 插件，构建链更短，出问题好排查 |
| 界面 | 原生 Android View + Material Components 1.12 | 不用 WebView 套壳，界面是原生控件，符合"可安装的移动端应用"要求 |
| 本地数据 | SQLite（SQLiteOpenHelper 手写建表） | 不引 Room，注解处理器少一层依赖；表结构一眼能看懂 |
| 构建 | Gradle 8.7 + AGP 8.5.2 | 与 JDK 17、compileSdk 34 匹配的稳定组合 |
| 最低系统 | Android 8.0（API 26） | 需要 java.time，同时覆盖绝大多数在用手机 |

## 三、数据设计（v0.2 四张表）

```sql
courses(_id, name, color)                     -- 课程，用于分组与配色
tasks(_id, course_id, title, due_at,          -- 任务本体，due_at 存毫秒时间戳
      est_minutes, note, status, priority,    -- priority：0 低 / 1 中 / 2 高
      created_at, updated_at)
reminders(_id, task_id, remind_at, kind,      -- 提醒记录：截止前 2 小时、到点各一行
      fired, created_at)
settings(key, value)                          -- 排序偏好、提醒开关、初始化标记
```

`tasks.course_id` 外键关联 `courses._id`，列表查询用 LEFT JOIN 一次带出课程名与颜色；课程名留空时 `course_id` 写 NULL，界面上显示"未分类"。

v1 → v2 的迁移：`ALTER TABLE tasks ADD COLUMN priority`，并新建 `reminders` 表；旧数据自动补成"中"优先级，不需要重装。

## 四、目录结构

```
app/src/main/java/com/sjm/deadlinekeeper/
├── MainActivity.java        列表页：统计头部、冲突横幅、今日/本周入口、排序与菜单
├── EditActivity.java        新建 / 编辑页：课程自由填写、优先级、两步时间选择
├── DetailActivity.java      详情页：字段展示、冲突提示、完成切换、编辑、删除
├── TodayActivity.java       今日清单：今日到期 + 已逾期
├── WeekLoadActivity.java    本周负荷：周一到周日负荷条
├── ConflictActivity.java    冲突页：两类冲突逐条说明
├── SearchActivity.java      检索页：关键词 + 状态筛选
├── data/
│   ├── DbHelper.java        建表、v1→v2 迁移、首次示例数据
│   ├── TaskDao.java         任务的增删改查、联表查询、检索
│   ├── CourseDao.java       课程读取、按名字找或新建
│   └── SettingsDao.java     偏好项读写
├── model/                   Task、Course、Conflict
├── receiver/
│   ├── ReminderReceiver.java 闹钟到点发通知
│   └── BootReceiver.java     开机后重排提醒
├── ui/
│   ├── TaskAdapter.java     列表项渲染（优先级色块、状态徽标）
│   └── DuePickerDialog.java 两步式时间选择，可回退到日期
└── util/
    ├── TimeUtils.java       时间格式化、剩余天数、逾期判断
    ├── PlanEngine.java      两类冲突检测、每日负荷、今日清单
    ├── NotificationHelper.java 通知渠道与发通知
    └── ReminderScheduler.java  用 AlarmManager 排提醒
```

## 五、构建

前置：JDK 17、Android SDK（platform 34、build-tools 34.0.0）。

```bash
# 复制 local.properties.example 为 local.properties，写入本机 SDK 路径
# 例：sdk.dir=C\:\\Users\\你的用户名\\AppData\\Local\\Android\\Sdk

# Windows
gradlew.bat assembleRelease

# macOS / Linux
./gradlew assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`

> `gradle/wrapper/gradle-wrapper.properties` 里的 `distributionUrl` 指向腾讯云镜像，是为了国内下载 Gradle 发行包不卡住；网络通畅时可改回官方地址 `https://services.gradle.org/distributions/gradle-8.7-bin.zip`。

仓库内的 `keystore/deadline.jks` 是课程作业用的自签名调试密钥，口令写在 `keystore.properties`，只为保证别人能复现构建，**不可用于任何正式发布**。

## 六、已知限制

- 单机单用户，没有账号，也没有云端同步；换手机数据不跟随。
- 冲突检测只依据"截止时间 + 预估工时"，不看一天里具体几点有空，属于粗粒度判断。
- 提醒用的是 `setAndAllowWhileIdle`（非精确闹钟），系统省电策略下可能延迟几分钟；国产 ROM 需手动允许自启动与后台活动，否则通知可能收不到。
- 估时的预估值还没有和实际耗时做复盘对比，属于第三轮内容。
- 检索是本地 SQL 模糊匹配，没有分词与同义词表，靠"多关键词任一命中"兜底。
- 界面只适配竖屏，横屏未做调整。

## 七、迭代计划

| 轮次 | 目标 | 关键交付 |
|---|---|---|
| v0.1 | 数据存得住、看得见 | 三张表、任务 CRUD、列表与详情、空状态、示例数据 |
| v0.2（当前） | 算得清、提醒到 | 优先级、工时重叠与同日堆叠两类冲突、本周负荷视图、今日清单、关键词检索、两步时间选择、系统通知提醒 |
| v0.3 | 有人味 | 粘贴群通知由 AI 抽取任务、AI 拆解子任务并估时、估时与实际耗时复盘 |

## 八、AI 使用说明（随迭代更新）

本轮代码骨架在 AI 编程助手协助下完成。需求边界、三张表的字段、三个页面的职责与交互流程由本人确定；AI 负责生成 Java / XML 初版代码与文案；构建、安装与字段含义由本人核对。

提交前会在 `docs/迭代记录.md` 中补齐每轮使用的提示词策略与本人改动，与提交物"AI 使用说明"保持一致。
