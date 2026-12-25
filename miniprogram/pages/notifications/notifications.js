const api = require('../../utils/api');

Page({
  data: {
    loading: true,
    items: [],
    unread: 0
  },

  onShow() {
    this.load();
  },

  onPullDownRefresh() {
    this.load().finally(() => wx.stopPullDownRefresh());
  },

  async load() {
    try {
      const result = await api.get('/api/notifications');
      const items = (result.items || []).map((item) => ({
        ...item,
        tone: item.type && item.type.indexOf('RISK') === 0 ? 'risk' : 'normal'
      }));
      this.setData({ loading: false, items, unread: result.unread || 0 });
      getApp().globalData.unread = result.unread || 0;
    } catch (error) {
      this.setData({ loading: false });
      wx.showToast({ title: error.message || '通知加载失败', icon: 'none' });
    }
  },

  async openItem(event) {
    const id = event.currentTarget.dataset.id;
    const relatedType = event.currentTarget.dataset.relatedType;
    const item = this.data.items.find((entry) => String(entry.id) === String(id));
    if (item && !item.read) {
      try {
        await api.put(`/api/notifications/${id}/read`);
        const items = this.data.items.map((entry) => {
          if (String(entry.id) === String(id)) return { ...entry, read: true };
          return entry;
        });
        const unread = Math.max(0, this.data.unread - 1);
        this.setData({ items, unread });
        getApp().globalData.unread = unread;
      } catch (error) {
        // 已读失败不影响查看
      }
    }
    if (relatedType === 'APPOINTMENT') {
      wx.navigateTo({ url: '/pages/appointments/appointments' });
    }
  },

  async markAll() {
    if (!this.data.unread) return;
    try {
      await api.put('/api/notifications/read-all');
      const items = this.data.items.map((item) => ({ ...item, read: true }));
      this.setData({ items, unread: 0 });
      getApp().globalData.unread = 0;
      wx.showToast({ title: '已全部标为已读', icon: 'none' });
    } catch (error) {
      wx.showToast({ title: error.message || '操作失败', icon: 'none' });
    }
  },

  goAppointments() {
    wx.navigateTo({ url: '/pages/appointments/appointments' });
  }
});
