Page({
  data: {
    version: '1.0.0',
    hotline: '12356',
    emergency: '120'
  },

  call(event) {
    const phone = event.currentTarget.dataset.phone;
    wx.makePhoneCall({ phoneNumber: phone });
  }
});
