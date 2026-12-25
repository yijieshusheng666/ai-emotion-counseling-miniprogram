Component({
  options: {
    addGlobalClass: true
  },

  properties: {
    // fab：右下角常驻；inline：嵌在页面头部（对话页用，避免挡住输入区）
    mode: {
      type: String,
      value: 'fab'
    }
  },

  data: {
    visible: false
  },

  methods: {
    open() {
      this.setData({ visible: true });
    },

    close() {
      this.setData({ visible: false });
    },

    noop() {},

    call(event) {
      const phone = String(event.currentTarget.dataset.phone || '').replace(/[^\d]/g, '');
      if (!phone) return;
      wx.makePhoneCall({ phoneNumber: phone });
    },

    goCounselors() {
      this.setData({ visible: false });
      wx.switchTab({ url: '/pages/counselors/counselors' });
    }
  }
});
