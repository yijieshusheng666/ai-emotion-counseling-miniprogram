const api = require('../../utils/api');
const fmt = require('../../utils/format');

Page({
  data: {
    loading: true,
    error: '',
    counselors: [],
    expertiseOptions: [],
    expertise: '',
    dateOptions: [],
    date: ''
  },

  onLoad() {
    this.buildDateOptions();
  },

  onShow() {
    this.load();
  },

  onPullDownRefresh() {
    this.load().finally(() => wx.stopPullDownRefresh());
  },

  buildDateOptions() {
    const options = [{ label: '全部日期', value: '', week: '全部', day: '日期' }];
    const today = new Date();
    for (let i = 0; i < 7; i += 1) {
      const date = fmt.addDays(today, i);
      const value = fmt.dateKey(date);
      let week = fmt.weekday(value);
      if (i === 0) week = '今天';
      if (i === 1) week = '明天';
      options.push({
        label: week + ' ' + (date.getMonth() + 1) + '/' + date.getDate(),
        value,
        week,
        day: (date.getMonth() + 1) + '/' + date.getDate()
      });
    }
    this.setData({ dateOptions: options });
  },

  async load() {
    this.setData({ loading: true, error: '' });
    try {
      const query = [];
      if (this.data.expertise) query.push('expertise=' + encodeURIComponent(this.data.expertise));
      if (this.data.date) query.push('availableDate=' + this.data.date);
      const path = '/api/counselors' + (query.length ? '?' + query.join('&') : '');
      const list = await api.get(path);
      const counselors = (list || []).map((item) => {
        const expertise = item.expertise || [];
        return {
          ...item,
          initials: fmt.initials(item.name),
          expertiseShown: expertise.slice(0, 3),
          expertiseMore: Math.max(0, expertise.length - 3),
          nextLabel: item.nextSlot
            ? fmt.shortDate(item.nextSlot.date) + ' ' + item.nextSlot.start
            : ''
        };
      });

      let expertiseOptions = this.data.expertiseOptions;
      if (!this.data.expertise && !this.data.date) {
        const seen = {};
        expertiseOptions = ['全部'];
        counselors.forEach((counselor) => {
          (counselor.expertise || []).forEach((name) => {
            if (!seen[name]) {
              seen[name] = true;
              expertiseOptions.push(name);
            }
          });
        });
      }
      this.setData({ loading: false, counselors, expertiseOptions });
    } catch (error) {
      this.setData({ loading: false, error: error.message || '咨询师列表加载失败' });
    }
  },

  selectExpertise(event) {
    const value = event.currentTarget.dataset.value;
    const expertise = value === '全部' ? '' : value;
    if (expertise === this.data.expertise) return;
    this.setData({ expertise });
    this.load();
  },

  selectDate(event) {
    const value = event.currentTarget.dataset.value;
    if (value === this.data.date) return;
    this.setData({ date: value });
    this.load();
  },

  clearFilters() {
    this.setData({ expertise: '', date: '' });
    this.load();
  },

  goDetail(event) {
    const id = event.currentTarget.dataset.id;
    wx.navigateTo({ url: '/pages/counselor-detail/counselor-detail?id=' + id });
  },

  retry() {
    this.load();
  }
});
