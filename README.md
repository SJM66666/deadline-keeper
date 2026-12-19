# 茂密DDL（Deadline Keeper）

《数智编程技术基础及应用》个人标志性成果。应用名「茂密DDL」，仓库与包名沿用 Deadline Keeper（`com.sjm.deadlinekeeper`）。课程任务、社团材料和团务工作散在微信群里，靠脑子记总会漏；这个应用把每条截止时间收进一个本地清单，先算清"这周到底有几件事、还剩几天"，再提醒你先做哪一件。

当前仓库是**第一轮迭代（v0.1）**：只做录入、持久化、列表与详情，先保证数据存得住、看得见。排期冲突检测与 AI 拆解留到后面两轮。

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
| 优先级与冲突检测 | 未完成 | 第二轮迭代 |
| AI 粘贴抽取、拆解估时 | 未完成 | 第三轮迭代 |
| 系统通知提醒 | 未完成 | 第二轮迭代 |

## 二、技术选型

| 项 | 选择 | 为什么 |
|---|---|---|
| 语言 | Java 17 | 避免引入 Kotlin 插件，构建链更短，出问题好排查 |
| 界面 | 原生 Android View + Material Components 1.12 | 不用 WebView 套壳，界面是原生控件，符合"可安装的移动端应用"要求 |
| 本地数据 | SQLite（SQLiteOpenHelper 手写建表） | 不引 Room，注解处理器少一层依赖；表结构一眼能看懂 |
| 构建 | Gradle 8.7 + AGP 8.5.2 | 与 JDK 17、compileSdk 34 匹配的稳定组合 |
| 最低系统 | Android 8.0（API 26） | 需要 java.time，同时覆盖绝大多数在用手机 |

## 三、数据设计（v0.1 三张表）

```sql
courses(_id, name, color)                     -- 课程，用于分组与配色
tasks(_id, course_id, title, due_at,          -- 任务本体，due_at 存毫秒时间戳
      est_minutes, note, status,
      created_at, updated_at)
settings(key, value)                          -- 排序偏好、初始化标记
```

`tasks.course_id` 外键关联 `courses._id`，列表查询用 LEFT JOIN 一次带出课程名与颜色。

第二轮加入 `subtasks`（子任务）与 `plans`（每日排期），第三轮加入 `reminders`（提醒记录）。

## 四、目录结构

```
app/src/main/java/com/sjm/deadlinekeeper/
├── MainActivity.java        列表页：统计头部、列表、空状态、排序与清空
├── EditActivity.java        新建 / 编辑页：表单、日期时间选择、校验
├── DetailActivity.java      详情页：字段展示、完成切换、编辑、删除
├── data/
│   ├── DbHelper.java        建表与首次示例数据
│   ├── TaskDao.java         任务的增删改查与联表查询
│   ├── CourseDao.java       课程读取
│   └── SettingsDao.java     偏好项读写
├── model/                   Task、Course
├── ui/TaskAdapter.java      列表项渲染与标记色
└── util/TimeUtils.java      时间格式化、剩余天数、逾期判断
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
- 课程（courses）目前由首次安装时写入，应用内还不能自己增删课程。
- 预估耗时只用于展示与合计，还没有和"每周可支配工时"做比较，因此还判断不出"这周干不完"。
- 没有提醒通知，逾期只能靠打开应用时看到红色标记。
- 界面只适配竖屏，横屏未做调整。

## 七、迭代计划

| 轮次 | 目标 | 关键交付 |
|---|---|---|
| v0.1（当前） | 数据存得住、看得见 | 三张表、任务 CRUD、列表与详情、空状态、示例数据 |
| v0.2 | 算得清 | 优先级规则、截止撞车与工时超载两类冲突、本周负荷视图、系统通知提醒 |
| v0.3 | 有人味 | 粘贴群通知由 AI 抽取任务、AI 拆解子任务并估时、估时与实际耗时复盘 |

## 八、AI 使用说明（随迭代更新）

本轮代码骨架在 AI 编程助手协助下完成。需求边界、三张表的字段、三个页面的职责与交互流程由本人确定；AI 负责生成 Java / XML 初版代码与文案；构建、安装与字段含义由本人核对。

提交前会在 `docs/迭代记录.md` 中补齐每轮使用的提示词策略与本人改动，与提交物"AI 使用说明"保持一致。
