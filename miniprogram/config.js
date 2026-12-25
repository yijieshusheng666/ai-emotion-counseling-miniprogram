module.exports = {
  // 开发者工具本地调试地址；真机/体验版请改为已备案的 HTTPS 域名
  baseUrl: 'http://localhost:8080',
  // 工作人员端仍使用现有 Web 管理端
  staffWebUrl: 'http://localhost:8080',
  appName: 'AI-MINDCARE',
  // 配置后端 WECHAT_APP_ID / WECHAT_APP_SECRET 后可改为 true，
  // 首次启动会用 wx.login 换取 openid；未配置时自动回落到匿名设备会话。
  useWechatLogin: false,
  // 订阅消息模板 ID，配置后可在预约提醒处请求授权；留空则不请求
  subscribeTemplateIds: []
};
