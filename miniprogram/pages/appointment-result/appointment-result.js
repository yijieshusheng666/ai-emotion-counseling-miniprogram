const fmt = require('../../utils/format');

Page({
  data: {
    name: '',
    title: '',
    date: '',
    start: '',
    end: '',
    methods: '',
    dateLabel: ''
  },

  onLoad(options) {
    const date = options.date || '';
    this.setData({
      name: options.name || '',
      title: options.title || '',
      date,
      start: options.start || '',
      end: options.end || '',
      methods: options.methods || '',
      dateLabel: date ? fmt.shortDate(date) + ' ' + fmt.weekday(date) : ''
    });
  },

  goAppointments() {
    wx.redirectTo({ url: '/pages/appointments/appointments' });
  },

  goChat() {
    wx.switchTab({ url: '/pages/chat/chat' });
  }
});
