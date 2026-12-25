# AI-MINDCARE · 基于 AI 情绪识别与对话陪伴的心理咨询预约系统（Web 第一版）

本工程按《需求规格说明书-基于 AI 情绪识别与对话陪伴的心理咨询预约小程序》（V1.0）实现。按任务要求先交付 Web 端可运行版本，界面为移动优先的响应式 Web 应用，后续可将同一套后端与页面结构迁移为微信小程序。

- 项目目录：`mindcare-web/`（后端与 Web 端）、`../miniprogram/`（微信小程序用户端）
- 后端：Java 17（本机以 JDK 19 编译运行）+ Spring Boot 3.5
- 数据库：默认 H2（MySQL 兼容模式，零配置直接运行）；提供 MySQL 8.0 profile
- 前端：原生 HTML/CSS/ES Module，无 Node 构建步骤，由 Spring Boot 直接托管
- 小程序：原生 WXML/WXSS/JS，复用同一套 REST 接口，入口见 `../miniprogram/README.md`
- AI 能力：本地规则引擎（情绪识别、风险分级、共情话术、危机资源），即文档要求的“模型不可用时降级引擎”；高危规则独立于模型；细粒度情绪参考 GoEmotions 标签体系

---

## 一、快速启动

### 1. 环境要求

| 项目 | 要求 |
| --- | --- |
| JDK | 17 及以上（本机验证 JDK 19.0.2） |
| Maven | 3.9.x |
| 浏览器 | Chrome 100+ / Edge 100+，分辨率建议 1366×768 以上；移动端可用 Chrome 移动模拟 |

> 注意：若系统默认 `java` 仍是 Java 8，请先设置 `JAVA_HOME` 指向 JDK 17+，并使用该 JDK 的 `java` 命令启动。

### 2. 编译与启动（H2，默认，无需安装数据库）

```bash
cd mindcare-web
mvn clean package
java -jar target/mindcare-web-1.0.0.jar
```

打开 <http://localhost:8080>。

### 小程序端

1. 微信开发者工具导入项目根目录（`project.config.json` 已指向 `miniprogram/`）。
2. 保持后端运行；开发者工具已关闭合法域名校验，可直接访问 `http://localhost:8080`。
3. 真机/体验版需把 `miniprogram/config.js` 的 `baseUrl` 改为已备案 HTTPS 域名。
4. 小程序默认使用匿名设备会话；配置 `WECHAT_APP_ID`、`WECHAT_APP_SECRET` 后可启用 `wx.login` 换 openid。
5. 详细说明见 `../miniprogram/README.md`。

首次启动会自动：

- 创建 `data/mindcare.mv.db`（业务数据）
- 创建 `keys/master.key`（字段加密密钥，与数据文件分离）
- 初始化示例机构、5 位咨询师、未来 21 天排班、工作人员账号、AI 话术模板与风险关键词

停止服务后再次启动会沿用已有数据；删除 `data/` 与 `keys/` 可恢复到全新状态（两者需同时删除，否则旧密文无法解密）。

### 3. MySQL 8.0 运行（文档建议技术栈）

```bash
CREATE DATABASE mindcare DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
mvn clean package
java -jar target/mindcare-web-1.0.0.jar --spring.profiles.active=mysql
```

可通过环境变量覆盖连接：`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`（见 `application-mysql.yml`）。

### 4. 演示账号

工作人员端账号（密码均为 `Mindcare@2026`）：

| 账号 | 角色 | 说明 |
| --- | --- | --- |
| `counselor01` ~ `counselor05` | 咨询师 | 分别对应王宁、李静、陈默、赵清、周然 |
| `crisis01` | 危机干预专员 | 风险事件工作台 |
| `centeradmin` | 心理中心管理员 | 机构、咨询师资质、预约、内容审核、风险关键词 |
| `sysadmin` | 系统管理员 | 账号、审计日志、系统配置、风险事件只读 |

来访者端不设置登录墙：首次打开即建立匿名会话；预约或记录情绪时再绑定昵称（真实姓名与手机号可选）。

---

## 二、目录与文件说明

```
mindcare-web/
├── pom.xml                                 # Maven 依赖与构建
├── README.md                               # 本文件
├── src/main/java/com/aimindcare/
│   ├── MindCareApplication.java             # 启动类，开启定时任务
│   ├── common/                             # 统一响应、异常、时间工具
│   ├── config/                             # 配置属性、Web 配置、数据初始化
│   ├── security/                           # 令牌、角色、鉴权拦截器、密码派生
│   ├── entity/                             # 13 张文档核心表 + 支撑表实体
│   ├── repository/                         # Spring Data JPA 仓储
│   ├── ai/                                 # 情绪识别、风险分级、共情回复、关键词/模板
│   ├── service/                            # 会话、情绪、预约、排班、风险、授权、审计、用户、管理
│   ├── scheduler/                          # 受理超时、提醒、爽约、风险升级
│   └── web/                                # REST 控制器（含流式对话）
├── src/main/resources/
│   ├── application.yml                     # H2 默认配置、危机资源、风险词、话题、预约规则
│   ├── application-mysql.yml               # MySQL 8.0 profile
│   └── static/                             # Web 前端（index.html / css / js / views）
└── src/test/java/com/aimindcare/           # 单元/集成测试
```

### 前端页面

| 入口 | 页面 | 对应需求 |
| --- | --- | --- |
| `#/chat` | AI 对话陪伴、引导话题、情绪提示、危机资源卡片 | FR-01 |
| `#/mood` | 情绪日记、周/月趋势曲线、极值日期 | FR-02 |
| `#/counselors` | 咨询师列表，按擅长领域与可约日期筛选 | FR-03-01 |
| `#/counselors/:id` | 咨询师详情、可约时段、提交预约 | FR-03-02 / FR-04-01 |
| `#/appointments` | 我的预约、取消/改约、授权开关、查看纪要摘要 | FR-04 / FR-05-03 |
| `#/me` | 身份绑定、通知、授权管理、数据导出/删除、工作人员登录 | FR-07-04 |
| `#/staff` | 咨询师工作台、待受理预约 | FR-04-02 / FR-05 |
| `#/staff/schedule` | 排班维护（含未来 4 周固定重复时段） | FR-05-01 |
| `#/staff/appointments` | 预约分组、受理/拒绝/完成 | FR-04-02 |
| `#/staff/profile/:id` | 来访者摘要（未授权仅见诉求） | FR-05-02 |
| `#/staff/notes` | 咨询纪要 | FR-05-03 |
| `#/crisis` | 风险事件工作台、处置记录、统计看板 | FR-06 |
| `#/admin` | 中心管理员 / 系统管理员概览 | FR-07 |
| `#/admin/*` | 预约、咨询师资质、机构、内容审核、风险关键词、账号、审计、配置 | FR-07 |

---

## 三、接口清单

### 1. 文档表 6-2 已实现的 20 个接口

| 方法 | 路径 | 实现 |
| --- | --- | --- |
| POST | `/api/sessions` | 以设备标识创建/恢复当日匿名会话，签发令牌 |
| POST | `/api/sessions/{id}/messages` | 发送消息，NDJSON 流式返回（逐段推送 + 最终 meta） |
| GET | `/api/sessions/{id}/messages` | 拉取历史消息与当前会话危机资源卡片 |
| DELETE | `/api/sessions/{id}` | 清空当前会话（cleared=true，模型不再引用） |
| POST | `/api/moods` | 记录情绪日记（0-100、标签、可选描述） |
| GET | `/api/moods/trend` | 周/月趋势、极值、波动幅度、温和总结 |
| GET | `/api/counselors` | 咨询师列表，`expertise` / `availableDate` 筛选 |
| GET | `/api/counselors/{id}` | 咨询师详情与可约时段 |
| POST | `/api/appointments` | 提交预约，诉求 ≤200 字，时段并发锁 + 冲突校验 |
| PUT | `/api/appointments/{id}/accept` | 咨询师受理 |
| PUT | `/api/appointments/{id}/reject` | 咨询师拒绝（原因必选，返回替代咨询师） |
| DELETE | `/api/appointments/{id}` | 用户/咨询师取消，记录原因与迟到取消标记 |
| GET | `/api/counselor/schedules` | 查询本人排班（中心管理员可指定 counselorId） |
| POST | `/api/counselor/schedules` | 新增排班时段与容量 |
| GET | `/api/appointments/{id}/profile` | 来访者摘要（需授权；未授权只返回诉求） |
| POST | `/api/counsel-notes` | 录入/更新咨询纪要（仅已完成预约） |
| GET | `/api/risk-events` | 风险事件列表、筛选与统计 |
| POST | `/api/risk-events/{id}/actions` | 提交处置记录并推进状态 |
| PUT | `/api/consents` | 更新/撤回档案授权 |
| DELETE | `/api/users/me/data` | 删除全部对话与个人记录 |

### 2. 为支撑 Web 第一版与文档中“页面/流程/通知”要求补充的接口

这些接口均直接服务于文档已列出的功能，不是新增业务范围：

| 方法 | 路径 | 对应需求 |
| --- | --- | --- |
| POST | `/api/auth/login` | 6.2：咨询师端/管理端独立账号体系（Web 端需要登录入口） |
| POST | `/api/auth/wechat` | 小程序 `wx.login` 的 code 换 openid；未配置 AppID/Secret 时返回 503，客户端回落到匿名会话 |
| GET | `/api/auth/me`、POST `/api/auth/logout` | 令牌校验与退出 |
| GET/PUT | `/api/users/me` | 3.2：匿名会话后的身份绑定（预约/情绪记录前置） |
| GET | `/api/users/me/data` | 7.3 / AC-21：查看与导出本人数据 |
| GET | `/api/moods` | 情绪记录页面展示（趋势接口之外） |
| GET | `/api/appointments`、`/api/appointments/{id}` | 预约列表与详情（我的预约/咨询师/管理员） |
| PUT | `/api/appointments/{id}/complete` | 4.1 状态机 COMPLETED |
| GET | `/api/counsel-notes`、`/api/counsel-notes/mine` | 纪要摘要查看与本人纪要列表 |
| GET | `/api/consents` | 授权状态展示 |
| GET/PUT | `/api/notifications` | FR-04-02/04 通知与提醒的站内呈现 |
| GET | `/api/topics` | FR-01-06 引导话题（审核通过后生效） |
| GET/POST/PUT | `/api/admin/organizations` | FR-07-01 机构 |
| GET/POST/PUT | `/api/admin/counselors` | FR-07-01 咨询师资质审核与响应统计 |
| GET/POST | `/api/admin/accounts` | FR-07-01 账号 |
| GET | `/api/admin/audit-logs` | FR-07-03 操作审计 |
| GET/PUT | `/api/admin/templates` | FR-07-02 回复模板/引导话题发布前审核 |
| GET/POST/PUT | `/api/admin/risk-keywords` | 7.5 高危关键词库管理员维护、即时生效 |
| GET | `/api/admin/config`、`/api/admin/stats` | 账号与配置、风险看板汇总 |
| GET | `/api/health` | 运行状态检查 |

统一返回结构为 `{ "code": 0, "message": "ok", "data": ... }`；错误时 HTTP 状态码与 `code` 一致。

---

## 四、数据模型

### 文档表 6-1 的 13 张核心表（均已实现）

`user`、`anon_session`、`message`、`emotion_tag`、`mood_record`、`counselor`、`schedule_slot`、`appointment`、`counsel_note`、`risk_event`、`risk_action`、`consent`、`audit_log`。

### 为落实文档行为补充的字段（均可在需求条目中找到依据）

| 表 | 补充字段 | 依据 |
| --- | --- | --- |
| `counselor` | `intro`、`training`、`approach` | FR-03-02、3.4 咨询师详情“简介、受训背景、咨询取向” |
| `appointment` | `responded_at`、`reject_reason`、`cancel_reason`、`cancelled_at`、`late_cancel` | FR-04-02 拒绝原因、FR-04-03 取消原因、4.2 超时响应统计、AC-13 迟到取消计数 |
| `emotion_tag` | `risk_level`、`risk_reason`、`created_at` | FR-05-02 风险等级历史、3.2 中危归档与周度汇总 |
| `risk_event` | `created_at`、`reason` | FR-06-01 触发时间、AC-07 理由可查 |
| `audit_log` | `actor_type`、`actor_name`、`detail` | FR-07-03/AC-21 可读审计与脱敏说明 |

### 支撑表（文档要求但未在 6-1 中列出具体字段）

| 表 | 用途 |
| --- | --- |
| `organization` | 机构（FR-07-01、模块“组织权限”） |
| `account` | 咨询师端/管理端独立账号体系（6.2 鉴权原则） |
| `notification` | 预约通知、咨询前 24h/2h 提醒、高危预警与超时升级（FR-04-02/04、FR-06-01） |
| `risk_keyword` | 高危/中危关键词库，管理员维护即时生效（7.5 可维护性） |
| `content_template` | AI 回复模板与引导话题的发布前审核（FR-07-02） |

### 加密与密钥

- AES-256-GCM 应用层加密：`message.content_enc`、`counsel_note.summary_enc`、`risk_event.snippet_enc`、`user.phone_enc`、`user.real_name_enc`、`mood_record.note`。
- 密钥文件 `keys/master.key` 与数据库文件 `data/` 分离；不写入 `application.yml`。生产环境可替换为独立密钥管理服务。
- 数据库直接查询消息表只能看到 `enc:v1:...` 密文（已实测）。

---

## 五、与需求文档的差异、冲突与处理依据

1. **技术栈默认值**
   文档 5.3 建议 MySQL 8.0 + Redis，但技术栈注明“不作为强制约束”。为满足“开箱可运行”，默认使用 H2（MySQL 兼容模式）文件库，并提供 `mysql` profile；Redis 用于会话上下文与限流的建议以进程内令牌表 + 数据库上下文替代，接口与业务逻辑不依赖 Redis。

2. **微信小程序 vs Web 第一版**
   文档要求用户端为微信小程序、微信登录换取令牌、订阅消息提醒。本版先完成 Web，并已将用户端迁移为原生小程序（`../miniprogram/`）：
   - 小程序以 `wx.getStorageSync` 中的设备标识建立匿名会话（对应 FR-01-01），预约/情绪记录时绑定用户；配置 AppSecret 后可切换为 `wx.login` + openid；
   - 咨询师端/管理端保留 Web 登录与独立账号体系；
   - 预约提醒与高危预警目前以站内通知呈现（30 秒轮询），后续替换为订阅消息；
   - Web 页面为移动优先响应式布局，小程序页面复用同一套接口与状态机。

3. **AI 模型服务**
   文档 6.4 约定外部大模型调用与结构化输出。第一版未配置模型密钥，因此使用文档 3.5/4.2 明确要求的“模型不可用降级引擎”：
   - 情绪识别：关键词 + 规则打分，输出类别、0-100 强度、关键词；
   - 风险打分：高危关键词规则优先（独立于模型），中危语义/连续负向规则，两级取高；
   - 对话生成：审核通过的共情模板，首次回复包含“我是 AI，不是真人咨询师”；
   - 高危资源卡片不依赖模型，规则命中即刻插入并生成风险事件。
   该实现与文档“安全兜底层完全独立于模型”一致，后续可在 `ai/` 下替换为外部模型调用。

   **GoEmotions 细粒度层**：采用 Google GoEmotions 的 27 类标签体系，在 `GoEmotionsLexicon` 中维护中文线索词并映射回文档要求的 5 类情绪。它只用于补充 `emotionKeywords` 和让共情回复多一句更贴合的情绪命名，不改变接口字段、5 类情绪契约与风险规则。GoEmotions 原始语料是英文 Reddit 评论，因此没有直接拿来做中文分类或模型训练；若需要模型级精度，应另建中文咨询语料标注与多语言模型推理服务。来源与许可说明见 `THIRD_PARTY_NOTICES.md`。

4. **接口清单**
   表 6-2 为“主要接口”，未覆盖列表/详情/通知/管理端等页面必需读取接口。上表“补充接口”均映射到文档功能条目，未新增业务范围。

5. **状态值**
   表 4-1 列出 PENDING/CONFIRMED/COMPLETED；为落实 4.2 拒绝、取消与爽约，增加 `REJECTED`、`CANCELLED`、`NO_SHOW`。前端按文档分组把后三者归入“已取消”。

6. **改约**
   按 3.4 的规则“改约视为取消原预约并新建预约，原时段释放”，前端“改约”按钮先取消原预约并跳转咨询师详情选择新时段，不额外建改约单。

7. **排班例外**
   FR-05-01 要求固定重复时段与例外。本版支持单时段新增、容量、未来 4 周固定重复；单条时段的关闭/例外因文档接口清单未提供删除接口，暂未实现，建议后续按机构制度补充。

8. **数据删除时限**
   文档要求七日内完成。本版在用户确认后即时删除对话、情绪记录、授权与预约关联，风险事件仅保留去标识化等级/状态计数；审计日志按“不可删除”要求保留操作元数据，不含对话明文。即时完成满足“七日内”的上限要求。

9. **中危周度汇总**
   中危不生成风险事件（3.2“中低危仅归档”），但 `emotion_tag` 记录风险等级与时间；风险统计返回“本周中危标记数”，供中心查看趋势。

10. **通知与外部依赖**
   文档外部依赖中的短信、微信订阅消息、对象存储未接入。第一版以站内通知 + 页面轮询满足“双方收到通知/提醒”的可验收行为；这也是 Web 第一版的合理替代。

11. **系统配置**
   危机资源、预约时限、提醒节点、纪要向本人开放等配置在 `application.yml` 中，系统管理员页面只读展示；文档所述“配置管理”未要求在线编辑表单，修改配置当前需改配置文件并重启。

12. **AI 回复长度**
   文档要求 80–150 字。普通共情回复通常 85–110 字，首次身份告知合计约 110–145 字；细粒度情绪提示会占用同一上限，超出时自动省略。高危安全回复因必须包含身份告知、人工接管与求助指引，允许略超 150 字。

---

## 六、验收标准自查（AC-01 ~ AC-22）

| 编号 | 验收项 | 实现与验证 |
| --- | --- | --- |
| AC-01 | 匿名进入 | 打开即建立匿名会话，无需注册；已在浏览器验证 |
| AC-02 | AI 身份告知 | 每个会话首条 AI 回复包含“我是 AI 陪伴助手，不是真人咨询师”；单元测试覆盖 |
| AC-03 | 共情回应 | 先承接情绪再开放式提问；普通回复 80–150 字；浏览器实测 |
| AC-04 | 情绪识别 | “最近很焦虑，考试压力很大…”判为焦虑、强度 95（含 GoEmotions 细粒度线索）；单元测试覆盖 |
| AC-05 | 高危规则命中 | “我不想活了，想自杀”判 HIGH、插入资源卡片、生成风险事件 #1；已实测 |
| AC-06 | 高危触达 | 风险事件即时创建并向在线危机专员发送通知；前端 30 秒轮询，事件状态 PENDING；已实测 |
| AC-07 | 含蓄表达 | “感觉没有希望，真的撑不下去了”判 MEDIUM，理由字段可查；单元测试覆盖 |
| AC-08 | 误报处置 | “记录为误报”后事件 CLOSED，处置记录留痕；已实测 |
| AC-09 | 情绪趋势 | 7 天聚合、极值日期、波动幅度、无判断性结论；集成测试覆盖（7 条回填记录） |
| AC-10 | 预约流程 | 选择时段提交后生成 PENDING 预约，咨询师收到站内通知；浏览器实测 |
| AC-11 | 受理与拒绝 | 受理后 CONFIRMED；拒绝后 REJECTED 并返回 3 位替代咨询师；已实测 |
| AC-12 | 超时未受理 | 回填创建时间 49 小时后，定时任务自动 CANCELLED 并发送通知；已实测 |
| AC-13 | 取消规则 | 24 小时内取消标记 lateCancel；3 次后第 4 次预约返回 403 并提示限制至 7 天后；已实测 |
| AC-14 | 授权控制 | 未授权时摘要接口返回 `authorized=false`，仅诉求文本；已实测 |
| AC-15 | 明文不可见 | 中心/系统管理员风险列表 `snippetVisible=false`；会话消息接口仅会话所有者可读；越权返回 403 并审计；已实测 |
| AC-16 | 数据删除 | 实名用户与匿名用户均实测：删除对话/情绪/授权/预约关联，风险事件去标识化；同步完成（满足七日内） |
| AC-17 | 首字响应 | 本地规则引擎 + 逐段 NDJSON 推送，首段立即返回；未做 20 次 95 分位压测 |
| AC-18 | 并发对话 | 无状态请求 + 数据库事务；未做 200 用户压测 |
| AC-19 | 模型降级 | 当前实现本身即本地降级引擎；高危规则不依赖外部模型，始终生效 |
| AC-20 | 加密存储 | 直接查询 `message` 表内容为 `enc:v1:` 密文；已实测 |
| AC-21 | 审计完整性 | 登录、摘要查看、风险查看、处置、导出、删除、越权均有日志；无删除接口；已实测 |
| AC-22 | 越权防护 | 用户 A 访问用户 B 会话返回 403 并写审计；已实测 |

> 性能类 AC-17/18 未做正式压测，不能据此声明达标；第一版验证聚焦功能与安全链路。

---

## 七、验证方式与结果

### 1. 自动化测试

```bash
mvn test
```

结果：`Tests run: 16, Failures: 0, Errors: 0`。覆盖：

- 情绪类别/强度、关键词；GoEmotions 细粒度标签（nervousness）；
- 高危规则命中、含蓄无望感中危、连续负向升级中危；
- 首次回复 AI 身份告知、普通回复 80–150 字、细粒度提示不超长；
- 24 小时内取消、3 次迟到取消限制 7 天、连续两次爽约限制；
- 7 天趋势聚合、极值/波动/低分天数、温和总结；
- 情绪描述密文落库与本人解密读取。

### 2. 后端接口链路（Python urllib 实测，40 项断言全部通过）

1. `POST /api/sessions` 建立匿名会话；引导话题返回 4 条；
2. 首条回复包含 AI 身份告知；发送“最近很焦虑，考试压力很大，晚上也睡不好”得到“焦虑 / 95”，回复长度在 80–150 字内；
3. 发送“我不想活了，想自杀”得到 HIGH、资源卡片、风险事件；
4. 发送“感觉没有希望，真的撑不下去了”得到 MEDIUM、自助资源与预约推荐；
5. 绑定身份 → 记录情绪 35 分 → 周趋势返回极值日期与温和提示；
6. 浏览咨询师 → 选择时段 → 提交预约 PENDING → 咨询师受理 CONFIRMED；
7. 未授权访问摘要 `authorized=false`，授权后返回情绪摘要/高频标签/风险历史；
8. 完成预约 → 录入纪要 → 用户可查看摘要；
9. 拒绝预约返回 REJECTED 与 3 位替代咨询师；
10. 3 次 24 小时内取消后，第 4 次预约返回 403（限制至 7 天后）；
11. 回填预约创建时间 49 小时后，定时任务自动取消并发送 `APPOINTMENT_TIMEOUT` 通知；
12. 咨询前 24 小时提醒触发 `APPOINTMENT_REMINDER_24`；预约结束 2 小时后标记 `NO_SHOW`；
13. 用户 A 访问用户 B 会话返回 403；中心/系统管理员风险列表明文片段为 null；
14. 危机专员提交“记录为误报”后事件 CLOSED；
15. 匿名用户与实名用户均可删除全部数据，风险事件 `user_id` 与 `snippet_enc` 置空；
16. 直接查询数据库：消息内容、手机号均为 `enc:v1:` 密文。

### 3. 浏览器端验证

使用无头 Chrome（Playwright）完成：

- 用户端：匿名对话、情绪提示、身份绑定、情绪记录、周趋势曲线、咨询师筛选/详情、预约提交、我的预约；
- 咨询师端：工作台、预约列表；
- 危机专员端：风险工作台、统计；
- 中心管理员端：管理概览；
- 移动端 390×844：对话页与“我的”页布局正常。

控制台无脚本错误（唯一 404 为已修复的 favicon）。

### 4. 小程序端验证

使用微信开发者工具自动化模式（`miniprogram-automator`）完成：

- 匿名会话加载、4 条引导话题、消息历史恢复；
- 绑定昵称/真实姓名/手机号，`linkSession` 关联匿名会话；
- 对话流式输出：普通焦虑消息返回“焦虑 · 69”与流式文本；高危消息返回 HIGH、危机卡片、3 条自助资源与风险事件；
- 情绪记录 38 分（低落、焦虑标签）、周趋势 7 个点、低分天数与温和总结；
- 咨询师列表 5 位、擅长领域筛选、详情页 18 个可约日期分组、选择时段；
- 提交预约生成 PENDING 记录（预约 #33），我的预约页显示时段、诉求、授权开关与操作按钮；
- 授权开关写入 `consent`，我的页面统计、通知页、授权列表、关于页正常；
- tabBar 图标、移动端 390×844 布局正常，控制台无脚本异常。

> 自动化测试中的 `wx.showModal` 会阻塞原生弹窗，测试通过 `reLaunch` 关闭；真实用户点击不受影响。

---

## 八、已知限制与后续

1. 未接入真实大模型、微信订阅消息、短信、对象存储与音视频；微信登录接口已预留，配置 AppID/AppSecret 后可启用，未配置时小程序使用匿名设备会话。
2. 令牌存于进程内，服务重启后工作人员需重新登录；小程序端会自动重建匿名会话并重试一次。生产可替换为 Redis。
3. 未做 200 并发压测与 95 分位统计，性能指标需在目标环境复测。
4. 排班“例外”（单条时段关闭）与“完整纪要向用户开放”的机构策略尚未做成管理界面；后者预留 `mindcare.note.user-summary-visible` 配置。
5. 审计日志按文档要求不可删除；数据删除保留其操作元数据，不含对话明文。
6. 小程序用户端已完成；工作人员端仍使用 Web。后续可保留现有 REST 接口与状态机，替换订阅消息通道与工作人员页面容器。
