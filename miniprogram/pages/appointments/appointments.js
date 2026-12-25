const api = require('../../utils/api');
const fmt = require('../../utils/format');

const TABS = [
  { key: 'all', label: '全部' },
  { key: 'pending', label: '待受理' },
  { key: 'confirmed', label: '已确认' },
  { key: 'completed', label: '已完成' },
  { key: 'cancelled', label: '已取消' }
];

Page({
  data: {
    loading: true,
    bound: false,
    tabs: TABS,
    tab: 'all',
    all: [],
    list: []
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
        this.setData({ loading: false, bound: false, all: [], list: [] });
        return;
      }
      const appointments = await api.get('/api/appointments');
      const all = (appointments || []).map((item) => this.decorate(item));
      this.setData({ loading: false, bound: true, all });
      this.applyTab();
    } catch (error) {
      this.setData({ loading: false });
      wx.showToast({ title: error.message || '预约加载失败', icon: 'none' });
    }
  },

  decorate(item) {
    const slot = item.slot || {};
    return {
      ...item,
      initials: fmt.initials(item.counselorName),
      statusLabel: fmt.statusLabel(item.status),
      statusClass: fmt.statusClass(item.status),
      slotText: slot.date
        ? `${fmt.shortDate(slot.date)} ${fmt.weekday(slot.date)} ${slot.start} - ${slot.end}`
        : '',
      canCancel: item.status === 'PENDING' || item.status === 'CONFIRMED',
      canNote: item.status === 'COMPLETED',
      showConsent: item.status !== 'CANCELLED' && item.status !== 'REJECTED',
      consentGranted: !!item.consentGranted
    };
  },

  applyTab() {
    const tab = this.data.tab;
    let list = this.data.all;
    if (tab === 'pending') {
      list = list.filter((item) => item.status === 'PENDING');
    } else if (tab === 'confirmed') {
      list = list.filter((item) => item.status === 'CONFIRMED');
    } else if (tab === 'completed') {
      list = list.filter((item) => item.status === 'COMPLETED');
    } else if (tab === 'cancelled') {
      list = list.filter((item) => ['CANCELLED', 'REJECTED', 'NO_SHOW'].indexOf(item.status) >= 0);
    }
    this.setData({ list });
  },

  switchTab(event) {
    const tab = event.currentTarget.dataset.tab;
    if (tab === this.data.tab) return;
    this.setData({ tab }, () => this.applyTab());
  },

  cancel(event) {
    const id = event.currentTarget.dataset.id;
    wx.showModal({
      title: '取消预约',
      content: '取消后时段会释放给其他同学。咨询前 24 小时内取消会记录一次迟到取消。',
      editable: true,
      placeholderText: '取消原因（选填）',
      confirmText: '确认取消',
      confirmColor: '#B4533A',
      success: async (res) => {
        if (!res.confirm) return;
        wx.showLoading({ title: '正在取消' });
        try {
          const result = await api.del(
            `/api/appointments/${id}?reason=${encodeURIComponent(res.content || '')}`
          );
          await this.load();
          if (result && result.lateCancel) {
            wx.showModal({
              title: '已取消',
              content: '本次取消发生在咨询前 24 小时内，已记录一次迟到取消。' +
                (result.restrictionEndsAt ? '当前限制至 ' + result.restrictionEndsAt + '。' : ''),
              showCancel: false
            });
          } else {
            wx.showToast({ title: '已取消预约', icon: 'success' });
          }
        } catch (error) {
          wx.showToast({ title: error.message || '取消失败', icon: 'none' });
        } finally {
          wx.hideLoading();
        }
      }
    });
  },

  reschedule(event) {
    const id = event.currentTarget.dataset.id;
    const counselorId = event.currentTarget.dataset.counselorId;
    wx.showModal({
      title: '改约',
      content: '改约会先取消当前预约并释放时段，然后重新选择新的时段。',
      confirmText: '去改约',
      success: async (res) => {
        if (!res.confirm) return;
        wx.showLoading({ title: '正在处理' });
        try {
          await api.del(`/api/appointments/${id}?reason=${encodeURIComponent('用户改约')}`);
          wx.navigateTo({ url: '/pages/counselor-detail/counselor-detail?id=' + counselorId });
        } catch (error) {
          wx.showToast({ title: error.message || '改约失败', icon: 'none' });
        } finally {
          wx.hideLoading();
        }
      }
    });
  },

  async toggleConsent(event) {
    const counselorId = event.currentTarget.dataset.counselorId;
    const granted = event.detail.value;
    try {
      await api.put('/api/consents', { counselorId, scope: 'profile', granted });
      const all = this.data.all.map((item) => {
        if (String(item.counselorId) === String(counselorId)) {
          return { ...item, consentGranted: granted };
        }
        return item;
      });
      this.setData({ all });
      this.applyTab();
      wx.showToast({
        title: granted ? '已授权查看情绪摘要' : '已撤回授权',
        icon: 'none'
      });
    } catch (error) {
      wx.showToast({ title: error.message || '授权更新失败', icon: 'none' });
      this.load();
    }
  },

  async viewNote(event) {
    const id = event.currentTarget.dataset.id;
    wx.showLoading({ title: '正在读取' });
    try {
      const note = await api.get('/api/counsel-notes?appointmentId=' + id);
      wx.hideLoading();
      wx.showModal({
        title: '咨询纪要摘要',
        content: note.summary || '咨询师暂未填写纪要。',
        showCancel: false,
        confirmText: '知道了'
      });
    } catch (error) {
      wx.hideLoading();
      wx.showToast({ title: error.message || '暂无咨询纪要', icon: 'none' });
    }
  },

  goCounselors() {
    wx.switchTab({ url: '/pages/counselors/counselors' });
  },

  goBind() {
    wx.navigateTo({ url: '/pages/bind/bind' });
  }
});
