const api = require('./utils/api');

App({
  globalData: {
    user: null,
    topics: [],
    unread: 0,
    sessionReady: false
  },

  onLaunch() {
    this.bootstrap().catch(() => {
      // 网络或服务异常由页面展示重试入口，这里不阻断启动
    });
  },

  bootstrap(force) {
    if (this._bootPromise && !force) {
      return this._bootPromise;
    }
    this._bootPromise = (async () => {
      await api.ensureSession(force);
      const [user, topics] = await Promise.all([
        api.getMe().catch(() => null),
        api.getTopics().catch(() => [])
      ]);
      this.globalData.user = user;
      this.globalData.topics = topics || [];
      this.globalData.sessionReady = true;
      return user;
    })().catch((error) => {
      this.globalData.sessionReady = false;
      this._bootPromise = null;
      throw error;
    });
    return this._bootPromise;
  },

  async refreshMe() {
    const user = await api.getMe();
    this.globalData.user = user;
    return user;
  },

  setUser(user) {
    this.globalData.user = user;
  },

  async refreshUnread() {
    try {
      const result = await api.get('/api/notifications');
      this.globalData.unread = result.unread || 0;
      return this.globalData.unread;
    } catch (e) {
      return this.globalData.unread || 0;
    }
  }
});
