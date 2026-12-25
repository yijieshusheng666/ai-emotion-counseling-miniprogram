const api = require('../../utils/api');
const fmt = require('../../utils/format');

Page({
  data: {
    id: '',
    loading: true,
    error: '',
    bound: false,
    counselor: null,
    slotGroups: [],
    selectedSlotId: '',
    selectedSlot: null,
    selectedText: '',
    demand: '',
    submitting: false,
    confirming: false,
    methodsText: ''
  },

  onLoad(options) {
    this.setData({ id: options.id || '' });
  },

  onShow() {
    if (this.data.id) {
      this.load();
    }
  },

  onPullDownRefresh() {
    this.load().finally(() => wx.stopPullDownRefresh());
  },

  async load() {
    this.setData({ loading: true, error: '' });
    try {
      const [me, detail] = await Promise.all([
        api.getMe(),
        api.get(`/api/counselors/${this.data.id}`)
      ]);
      getApp().setUser(me);
      const selectedId = this.data.selectedSlotId;
      const slotGroups = fmt.groupSlots(detail.slots || []).map((group) => ({
        ...group,
        slots: group.slots.map((slot) => ({
          ...slot,
          selected: String(slot.id) === String(selectedId)
        }))
      }));
      const stillExists = (detail.slots || []).some((slot) => String(slot.id) === String(selectedId));
      this.setData({
        loading: false,
        bound: !!me.bound,
        counselor: detail,
        slotGroups,
        methodsText: (detail.methods || []).join(' / '),
        selectedSlotId: stillExists ? this.data.selectedSlotId : '',
        selectedSlot: stillExists ? this.data.selectedSlot : null,
        selectedText: stillExists ? this.slotText(this.data.selectedSlot) : ''
      });
    } catch (error) {
      this.setData({ loading: false, error: error.message || '咨询师详情加载失败' });
    }
  },

  selectSlot(event) {
    const id = event.currentTarget.dataset.id;
    let selected = null;
    const slotGroups = this.data.slotGroups.map((group) => ({
      ...group,
      slots: group.slots.map((slot) => {
        const isSelected = String(slot.id) === String(id);
        if (isSelected) selected = slot;
        return { ...slot, selected: isSelected };
      })
    }));
    this.setData({
      slotGroups,
      selectedSlotId: selected ? selected.id : id,
      selectedSlot: selected,
      selectedText: selected ? this.slotText(selected) : ''
    });
  },

  slotText(slot) {
    if (!slot || !slot.date) return '';
    return `${fmt.shortDate(slot.date)} ${fmt.weekday(slot.date)} ${slot.start} - ${slot.end}`;
  },

  onDemand(event) {
    this.setData({ demand: event.detail.value });
  },

  submit() {
    if (!this.data.bound) {
      api.promptBind();
      return;
    }
    if (!this.data.selectedSlotId) {
      wx.showToast({ title: '请先选择一个时段', icon: 'none' });
      return;
    }
    const demand = (this.data.demand || '').trim();
    if (demand.length > 200) {
      wx.showToast({ title: '诉求请控制在 200 字以内', icon: 'none' });
      return;
    }
    this.setData({ confirming: true, selectedText: this.slotText(this.data.selectedSlot) });
  },

  closeConfirm() {
    if (this.data.submitting) return;
    this.setData({ confirming: false });
  },

  async confirmSubmit() {
    if (this.data.submitting) return;
    const slot = this.data.selectedSlot || {};
    const counselor = this.data.counselor || {};
    this.setData({ submitting: true });
    try {
      await api.post('/api/appointments', {
        counselorId: Number(this.data.id),
        slotId: this.data.selectedSlotId,
        demand: (this.data.demand || '').trim() || null
      });
      this.setData({ confirming: false });
      const query = [
        'name=' + encodeURIComponent(counselor.name || ''),
        'title=' + encodeURIComponent(counselor.title || ''),
        'date=' + encodeURIComponent(slot.date || ''),
        'start=' + encodeURIComponent(slot.start || ''),
        'end=' + encodeURIComponent(slot.end || ''),
        'methods=' + encodeURIComponent(this.data.methodsText || '')
      ].join('&');
      wx.redirectTo({ url: '/pages/appointment-result/appointment-result?' + query });
    } catch (error) {
      this.setData({ confirming: false });
      if (error.status === 409) {
        wx.showToast({ title: '这个时段刚刚被约走了，请换一个', icon: 'none' });
        this.load();
      } else {
        wx.showToast({ title: error.message || '预约提交失败', icon: 'none' });
      }
    } finally {
      this.setData({ submitting: false });
    }
  },

  goBind() {
    wx.navigateTo({ url: '/pages/bind/bind' });
  },

  retry() {
    this.load();
  }
});
