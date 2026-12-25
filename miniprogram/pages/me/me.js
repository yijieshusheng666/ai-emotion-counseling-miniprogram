const api = require('../../utils/api');
const fmt = require('../../utils/format');
const config = require('../../config');

Page({
  data: {
    loading: true,
    bound: false,
    me: null,
    initials: '访',
    phoneMasked: '',
    stats: {
      appointments: 0,
      moods: 0,
      unread: 0
    },
    nextAppointment: null,
    justBound: false,
    version: '1.0.0'
  },

  onShow() {
    this.load();
  },

  onPullDownRefresh() {
    this.load().finally(() => wx.stopPullDownRefresh());
  },

  async load() {
    try {
      const app = getApp();
      const me = await api.getMe();
      app.setUser(me);
      // 仅在「未绑定 → 已绑定」这一次播放标签动画；首次加载与重复进入都不播
      const wasBound = this._boundBefore;
      this._boundBefore = !!me.bound;
      let appointments = 0;
      let moods = 0;
      let appointmentList = [];
      if (me.bound) {
        const results = await Promise.all([
          api.get('/api/appointments').catch(() => []),
          api.get('/api/moods').catch(() => [])
        ]);
        appointmentList = results[0] || [];
        appointments = appointmentList.length;
        moods = (results[1] || []).length;
      }
      const notification = await api.get('/api/notifications').catch(() => ({ unread: 0 }));
      app.globalData.unread = notification.unread || 0;
      this.setData({
        loading: false,
        bound: !!me.bound,
        me,
        initials: me.bound ? fmt.initials(me.nickname) : '访',
        phoneMasked: me.phone ? fmt.maskPhone(me.phone) : '',
        nextAppointment: this.pickNextAppointment(appointmentList),
        justBound: wasBound === false && !!me.bound,
        stats: {
          appointments,
          moods,
          unread: notification.unread || 0
        }
      });
    } catch (error) {
      this.setData({ loading: false });
      wx.showToast({ title: error.message || '个人信息加载失败', icon: 'none' });
    }
  },

  // 最近一次还没结束的预约：按时间从早到晚取第一条
  pickNextAppointment(list) {
    const today = fmt.todayKey();
    const upcoming = (list || [])
      .filter((item) => (item.status === 'PENDING' || item.status === 'CONFIRMED')
        && item.slot && item.slot.date && item.slot.date >= today)
      .sort((a, b) => (a.slot.date + a.slot.start).localeCompare(b.slot.date + b.slot.start));
    if (!upcoming.length) return null;
    const item = upcoming[0];
    return {
      id: item.id,
      counselorName: item.counselorName,
      counselorTitle: item.counselorTitle,
      slotText: `${fmt.shortDate(item.slot.date)} ${fmt.weekday(item.slot.date)} ${item.slot.start}`,
      statusLabel: fmt.statusLabel(item.status),
      statusClass: fmt.statusClass(item.status)
    };
  },

  goBind() {
    wx.navigateTo({ url: '/pages/bind/bind' });
  },

  goAppointments() {
    wx.navigateTo({ url: '/pages/appointments/appointments' });
  },

  goMood() {
    wx.switchTab({ url: '/pages/mood/mood' });
  },

  goNotifications() {
    wx.navigateTo({ url: '/pages/notifications/notifications' });
  },

  goConsents() {
    if (!this.data.bound) {
      api.promptBind();
      return;
    }
    wx.navigateTo({ url: '/pages/consents/consents' });
  },

  goAbout() {
    wx.navigateTo({ url: '/pages/about/about' });
  },

  exportData() {
    if (!this.data.bound) {
      api.promptBind();
      return;
    }
    wx.showModal({
      title: '导出我的数据',
      content: '将导出你的资料、对话、情绪记录与预约信息，并复制到剪贴板。请妥善保管。',
      confirmText: '开始导出',
      success: async (res) => {
        if (!res.confirm) return;
        wx.showLoading({ title: '正在整理' });
        try {
          const data = await api.get('/api/users/me/data');
          wx.setClipboardData({
            data: JSON.stringify(data, null, 2),
            success: () => {
              wx.hideLoading();
              wx.showModal({
                title: '已复制到剪贴板',
                content: '可以粘贴到备忘录或聊天窗口保存。请勿在公共设备上留存。',
                showCancel: false
              });
            },
            fail: () => {
              wx.hideLoading();
              wx.showToast({ title: '复制失败，数据量可能较大', icon: 'none' });
            }
          });
        } catch (error) {
          wx.hideLoading();
          wx.showToast({ title: error.message || '导出失败', icon: 'none' });
        }
      }
    });
  },

  deleteData() {
    wx.showModal({
      title: '删除我的全部数据',
      content: '将删除对话、情绪记录、授权与预约关联，风险事件只保留去标识化记录。此操作不可恢复。',
      confirmText: '继续',
      confirmColor: '#B4533A',
      success: (first) => {
        if (!first.confirm) return;
        wx.showModal({
          title: '再次确认',
          content: '确定要删除全部数据吗？审计日志会保留操作元数据，但不会保留对话内容。',
          confirmText: '确认删除',
          confirmColor: '#B4533A',
          success: async (second) => {
            if (!second.confirm) return;
            wx.showLoading({ title: '正在删除' });
            try {
              await api.del('/api/users/me/data');
              api.resetSession();
              await api.ensureSession(true);
              await getApp().bootstrap(true).catch(() => {});
              wx.hideLoading();
              wx.showToast({ title: '数据已删除', icon: 'success' });
              setTimeout(() => {
                wx.switchTab({ url: '/pages/chat/chat' });
              }, 600);
            } catch (error) {
              wx.hideLoading();
              wx.showToast({ title: error.message || '删除失败', icon: 'none' });
            }
          }
        });
      }
    });
  },

  openStaff() {
    wx.showModal({
      title: '工作人员端',
      content: '咨询师、危机干预专员与管理员请使用 Web 管理端：' + config.staffWebUrl +
        '\n可直接在电脑浏览器打开。',
      confirmText: '复制地址',
      success: (res) => {
        if (res.confirm) {
          wx.setClipboardData({ data: config.staffWebUrl });
        }
      }
    });
  }
});
