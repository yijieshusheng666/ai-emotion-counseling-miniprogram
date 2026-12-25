const api = require('../../utils/api');
const fmt = require('../../utils/format');

Page({
  data: {
    loading: true,
    bound: false,
    list: [],
    counselors: [],
    counselorNames: [],
    counselorIndex: 0,
    saving: false
  },

  onShow() {
    this.load();
  },

  onPullDownRefresh() {
    this.load().finally(() => wx.stopPullDownRefresh());
  },

  async load() {
    try {
      const me = await api.getMe();
      getApp().setUser(me);
      if (!me.bound) {
        this.setData({ loading: false, bound: false, list: [] });
        return;
      }
      const [consents, counselors] = await Promise.all([
        api.get('/api/consents'),
        api.get('/api/counselors')
      ]);
      const list = (consents || []).map((item) => ({
        ...item,
        updatedLabel: item.updatedAt || ''
      }));
      this.setData({
        loading: false,
        bound: true,
        list,
        counselors: counselors || [],
        counselorNames: (counselors || []).map((item) => item.name + ' · ' + item.title)
      });
      this.syncGranted();
    } catch (error) {
      this.setData({ loading: false });
      wx.showToast({ title: error.message || '授权加载失败', icon: 'none' });
    }
  },

  syncGranted() {
    const granted = {};
    this.data.list.forEach((item) => {
      granted[item.counselorId] = item.granted;
    });
    const counselers = this.data.counselors.map((item) => ({
      ...item,
      granted: !!granted[item.id]
    }));
    this.setData({ counselors: counselers });
  },

  onCounselor(event) {
    this.setData({ counselorIndex: Number(event.detail.value) });
  },

  async grantSelected() {
    const counselor = this.data.counselors[this.data.counselorIndex];
    if (!counselor) {
      wx.showToast({ title: '暂无可选咨询师', icon: 'none' });
      return;
    }
    if (this.data.saving) return;
    this.setData({ saving: true });
    try {
      await api.put('/api/consents', {
        counselorId: counselor.id,
        scope: 'profile',
        granted: true
      });
      await this.load();
      wx.showToast({ title: '已授权', icon: 'success' });
    } catch (error) {
      wx.showToast({ title: error.message || '授权失败', icon: 'none' });
    } finally {
      this.setData({ saving: false });
    }
  },

  async toggle(event) {
    const counselorId = event.currentTarget.dataset.counselorId;
    const granted = event.detail.value;
    try {
      await api.put('/api/consents', { counselorId, scope: 'profile', granted });
      const list = this.data.list.map((item) => {
        if (String(item.counselorId) === String(counselorId)) {
          return { ...item, granted, updatedAt: '刚刚' };
        }
        return item;
      });
      this.setData({ list });
      this.syncGranted();
      wx.showToast({ title: granted ? '已授权' : '已撤回', icon: 'none' });
    } catch (error) {
      wx.showToast({ title: error.message || '操作失败', icon: 'none' });
      this.load();
    }
  },

  goBind() {
    wx.navigateTo({ url: '/pages/bind/bind' });
  }
});
