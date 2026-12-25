# AI-MINDCARE 微信小程序端

本目录是 Web 第一版迁移出的微信小程序用户端。后端继续使用 `../mindcare-web` 的 Spring Boot 服务，用户端页面、路由与交互已改为 WXML/WXSS/JS；咨询师、危机干预专员与中心/系统管理员继续使用 Web 管理端。

## 一、导入与启动

1. 打开微信开发者工具，导入项目根目录：

   ```
   D:\作业\Java类项目\基于AI情绪识别与对话陪伴的心理咨询预约小程序
   ```

   `project.config.json` 已设置 `miniprogramRoot: "miniprogram/"`，AppID 使用现有配置。

2. 启动后端：

   ```bash
   cd mindcare-web
   mvn clean package
   java -jar target/mindcare-web-1.0.0.jar
   ```

3. 开发者工具本地调试时已关闭合法域名校验（`urlCheck: false`），可直接访问 `http://localhost:8080`。真机、体验版与正式版必须把 `miniprogram/config.js` 的 `baseUrl` 改为已备案的 HTTPS 域名，并在公众平台配置 request 合法域名。

## 二、目录

```
miniprogram/
├── app.js / app.json / app.wxss        # 启动、tabBar、全局样式
├── config.js                            # 后端地址、微信登录开关、订阅消息模板
├── utils/
│   ├── api.js                           # wx.request 封装、会话恢复、401 自动重建
│   ├── stream.js                        # NDJSON 流式解析与 UTF-8 解码
│   ├── storage.js                       # 令牌、会话、设备标识
│   └── format.js                        # 状态、日期、风险、时段分组
├── pages/
│   ├── chat/                            # AI 对话、引导话题、危机卡片
│   ├── mood/                            # 情绪记录、周/月趋势、历史
│   ├── counselors/                      # 咨询师筛选与列表
│   ├── counselor-detail/                # 详情、时段、提交预约
│   ├── appointments/                    # 我的预约、取消/改约、授权、纪要
│   ├── me/                              # 个人资料、通知、导出/删除、工作人员入口
│   ├── bind/                            # 昵称/姓名/手机号绑定
│   ├── notifications/                   # 站内通知
│   ├── consents/                        # 授权管理
│   └── about/                           # AI 边界、紧急资源、隐私说明
└── images/                              # tabBar 图标
```

## 三、会话与登录

- 默认使用匿名设备会话：首次启动生成 `deviceKey`，调用 `POST /api/sessions`，与 Web 端行为一致。
- 配置后端环境变量 `WECHAT_APP_ID`、`WECHAT_APP_SECRET` 后，把 `config.js` 的 `useWechatLogin` 改为 `true`，启动时会调用 `wx.login` 与 `POST /api/auth/wechat`，用 openid 建立/恢复用户；未配置时自动回落到匿名会话。
- 令牌保存在 `wx.setStorageSync`，服务重启或令牌过期后由 `utils/api.js` 自动重建会话并重试一次。
- 预约、情绪记录、授权与导出需要先绑定昵称；真实姓名与手机号选填。

## 四、流式对话

`POST /api/sessions/{id}/messages` 返回 `application/x-ndjson`。小程序端使用：

- `wx.request({ enableChunked: true, responseType: 'arraybuffer' })`
- `requestTask.onChunkReceived`
- 按 `\n` 切分 NDJSON，跨 chunk 的半行和半个 UTF-8 字符会缓存到完整行后再解码

基础库低于 2.20.2 或分块不可用时，`stream.js` 会尝试解析完整响应；若仍失败，页面会提示重试。正式部署时 Nginx 需关闭 `proxy_buffering`。

## 五、GoEmotions 的使用方式

本端不直接使用英文 GoEmotions 语料训练模型，而是复用其 27 类标签体系，在后端 `GoEmotionsLexicon` 中维护中文线索词并映射回文档要求的 5 类情绪。细粒度标签只用于：

- 在 `emotionKeywords` 中补充更具体的中文线索；
- 在共情回复中插入一句更贴合的情绪命名（如“这种一直紧绷、担心坏事发生的感觉，很像紧张。”）。

接口字段与 5 类情绪契约保持不变。若要做模型级中文情绪分类，需要另建中文咨询语料标注与多语言模型推理服务，GoEmotions 只能作为标签体系参考。

## 六、验证

已在微信开发者工具自动化模式下完成：

- 匿名会话加载、4 条引导话题；
- 绑定昵称/姓名/手机号；
- 情绪记录 38 分、周趋势与低分提示；
- 咨询师列表 5 位、筛选、详情、时段选择；
- 提交预约生成 PENDING 记录；
- 我的预约、授权开关、我的页面统计、通知、授权列表、关于页；
- 高危消息返回 HIGH、危机卡片、自助资源与风险事件。

工作人员端仍使用 `http://localhost:8080` 的 Web 管理端。
