const api = require('../../utils/api');

Page({
  data: {
    nickname: '',
    realName: '',
    phone: '',
    linkSession: true,
    submitting: false,
    loading: true
  },

  async onLoad() {
    try {
      const me = await api.getMe();
      this.setData({
        loading: false,
        nickname: me.bound ? me.nickname || '' : '',
        realName: me.realName || '',
        phone: me.phone || ''
      });
    } catch (error) {
      this.setData({ loading: false });
    }
  },

  onNickname(event) {
    this.setData({ nickname: event.detail.value });
  },

  onRealName(event) {
    this.setData({ realName: event.detail.value });
  },

  onPhone(event) {
    this.setData({ phone: event.detail.value });
  },

  onLinkSession(event) {
    this.setData({ linkSession: event.detail.value });
  },

  async submit() {
    const nickname = (this.data.nickname || '').trim();
    const realName = (this.data.realName || '').trim();
    const phone = (this.data.phone || '').trim();
    if (!nickname) {
      wx.showToast({ title: '请先填写一个昵称', icon: 'none' });
      return;
    }
    if (nickname.length > 30) {
      wx.showToast({ title: '昵称不能超过 30 个字符', icon: 'none' });
      return;
    }
    if (realName.length > 30) {
      wx.showToast({ title: '姓名不能超过 30 个字符', icon: 'none' });
      return;
    }
    if (phone && !/^1\d{10}$/.test(phone)) {
      wx.showToast({ title: '手机号格式不正确', icon: 'none' });
      return;
    }
    if (this.data.submitting) return;
    this.setData({ submitting: true });
    try {
      const result = await api.put('/api/users/me', {
        nickname,
        realName: realName || null,
        phone: phone || null,
        linkSession: this.data.linkSession
      });
      api.updateToken(result.token);
      getApp().setUser(result.user);
      await getApp().refreshMe().catch(() => {});
      wx.showToast({ title: '身份已保存', icon: 'success' });
      setTimeout(() => {
        const pages = getCurrentPages();
        if (pages.length > 1) {
          wx.navigateBack();
        } else {
          wx.switchTab({ url: '/pages/me/me' });
        }
      }, 600);
    } catch (error) {
      wx.showToast({ title: error.message || '保存失败', icon: 'none' });
    } finally {
      this.setData({ submitting: false });
    }
  }
});
