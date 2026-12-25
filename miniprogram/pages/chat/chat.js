const api = require('../../utils/api');
const fmt = require('../../utils/format');

const EMOTION_CLASS = {
  '焦虑': 'emo-anxiety',
  '低落': 'emo-low',
  '愤怒': 'emo-anger',
  '无助': 'emo-helpless',
  '平静': 'emo-calm'
};

// 情绪被识别后给一句「可以怎么开口」的引导，点一下填进输入框（不自动发送）
const SUGGESTIONS = {
  '焦虑': ['先说说最担心的一件事', '我脑子里停不下来', '能教我一个放松的方法吗'],
  '低落': ['今天发生了什么', '我提不起劲', '能陪我说说话吗'],
  '愤怒': ['让我很生气的是…', '我需要先冷静一下', '该怎么表达比较好'],
  '无助': ['我不知道该怎么办', '能帮我理一理吗', '我需要一点支持'],
  '平静': ['想聊聊今天的收获', '帮我记录一下此刻', '有什么可以练习的']
};

const DEFAULT_SUGGESTIONS = ['今天有点累', '不知道从哪说起', '想聊聊最近的压力'];

function parseTime(text) {
  if (!text) return null;
  const date = new Date(String(text).replace(/-/g, '/'));
  return isNaN(date.getTime()) ? null : date;
}

function clock(date) {
  const pad = (n) => (n < 10 ? '0' + n : '' + n);
  return pad(date.getHours()) + ':' + pad(date.getMinutes());
}

function shouldShowTime(previous, current) {
  if (!previous || !current) return true;
  return current.getTime() - previous.getTime() > 5 * 60 * 1000;
}

Page({
  data: {
    loading: true,
    error: '',
    sessionId: '',
    messages: [],
    topics: [],
    input: '',
    inputFocus: false,
    sending: false,
    scrollTop: 0,
    historyCrisis: null,
    suggestions: DEFAULT_SUGGESTIONS,
    suggestClosed: false
  },

  onLoad() {
    this._seq = 0;
    this.initChat();
  },

  async initChat() {
    this.setData({ loading: true, error: '' });
    try {
      const session = await api.ensureSession();
      const app = getApp();
      let topics = app.globalData.topics || [];
      if (!topics.length) {
        topics = await api.getTopics().catch(() => []);
        app.globalData.topics = topics;
      }
      const history = await api.get(`/api/sessions/${session.sessionId}/messages`);
      let lastTime = null;
      const messages = (history.messages || []).map((message) => {
        const time = parseTime(message.createdAt);
        const showTime = shouldShowTime(lastTime, time);
        lastTime = time;
        return this.historyMessage(message, showTime && time ? clock(time) : '');
      });
      this.setData({
        loading: false,
        sessionId: session.sessionId,
        messages,
        topics,
        historyCrisis: history.crisis || null
      });
      this._lastTime = lastTime;
      this.scrollToBottom();
    } catch (error) {
      this.setData({
        loading: false,
        error: error.message || '对话加载失败，请确认服务已启动'
      });
    }
  },

  historyMessage(message, timeText) {
    this._seq += 1;
    return {
      key: 'h' + (message.id || this._seq),
      role: message.role,
      isUser: message.role === 'USER',
      content: message.content,
      createdAt: message.createdAt,
      timeText: timeText || '',
      showTime: !!timeText,
      isNew: false,
      pending: false,
      meta: null,
      crisisCard: null,
      selfHelp: [],
      recommendAppointment: false
    };
  },

  onInput(event) {
    this.setData({ input: event.detail.value });
  },

  useTopic(event) {
    this.setData({ input: event.currentTarget.dataset.prompt || '', inputFocus: true });
    setTimeout(() => this.setData({ inputFocus: false }), 400);
  },

  startChat() {
    this.setData({ inputFocus: true });
    setTimeout(() => this.setData({ inputFocus: false }), 400);
  },

  goMood() {
    wx.switchTab({ url: '/pages/mood/mood' });
  },

  send() {
    this.sendText(this.data.input);
  },

  async sendText(rawText) {
    const text = (rawText || '').trim();
    if (!text) {
      wx.showToast({ title: '先写下此刻想说的', icon: 'none' });
      return;
    }
    if (this.data.sending) return;
    if (text.length > 2000) {
      wx.showToast({ title: '单条消息请控制在 2000 字以内', icon: 'none' });
      return;
    }

    this._seq += 1;
    const userKey = 'u' + this._seq;
    this._seq += 1;
    const aiKey = 'a' + this._seq;
    const now = new Date();
    const showTime = shouldShowTime(this._lastTime, now);
    this._lastTime = now;
    const timeText = showTime ? clock(now) : '';
    const messages = this.data.messages.concat([
      {
        key: userKey,
        role: 'USER',
        isUser: true,
        content: text,
        createdAt: '',
        timeText,
        showTime,
        isNew: true,
        pending: false,
        meta: null,
        crisisCard: null,
        selfHelp: [],
        recommendAppointment: false
      },
      {
        key: aiKey,
        role: 'ASSISTANT',
        isUser: false,
        content: '',
        createdAt: '',
        timeText: '',
        showTime: false,
        isNew: true,
        pending: true,
        meta: null,
        crisisCard: null,
        selfHelp: [],
        recommendAppointment: false
      }
    ]);
    const aiIndex = messages.length - 1;

    this.setData({
      messages,
      input: '',
      sending: true,
      historyCrisis: null
    });
    this._lastUserText = text;
    this.scrollToBottom();

    let buffer = '';
    let finalContent = '';
    let streamEnded = false;

    try {
      const session = await api.ensureSession();
      await api.stream(`/api/sessions/${session.sessionId}/messages`, text, {
        onChunk: (chunk) => {
          buffer += chunk;
          if (!this._chunkTimer) {
            this._chunkTimer = setTimeout(() => {
              this._chunkTimer = null;
              this.setData({ [`messages[${aiIndex}].content`]: buffer });
              this.throttleScroll();
            }, 70);
          }
        },
        onMeta: (meta) => {
          streamEnded = true;
          const content = meta.content || buffer;
          finalContent = content;
          const category = meta.emotionCategory || '';
          const intensity = Math.max(0, Math.min(100, Number(meta.emotionIntensity) || 0));
          const update = {
            [`messages[${aiIndex}].content`]: content,
            [`messages[${aiIndex}].pending`]: false,
            [`messages[${aiIndex}].meta`]: {
              emotionCategory: category,
              intensity,
              emotionClass: EMOTION_CLASS[category] || 'emo-calm',
              riskLevel: meta.riskLevel || '',
              riskLabel: fmt.riskLabel(meta.riskLevel),
              riskClass: fmt.riskClass(meta.riskLevel)
            },
            [`messages[${aiIndex}].crisisCard`]: meta.crisisCard || null,
            [`messages[${aiIndex}].selfHelp`]: meta.selfHelp || [],
            [`messages[${aiIndex}].recommendAppointment`]: !!meta.recommendAppointment,
            suggestions: SUGGESTIONS[category] || DEFAULT_SUGGESTIONS
          };
          if (meta.crisisCard) {
            update.historyCrisis = meta.crisisCard;
          }
          this.setData(update);
          this.scrollToBottom();
        },
        onError: (error) => {
          streamEnded = true;
          const current = buffer || '回复中断了，请稍后再试一次。';
          this.setData({
            [`messages[${aiIndex}].content`]: current,
            [`messages[${aiIndex}].pending`]: false,
            [`messages[${aiIndex}].error`]: true
          });
          if (error && error.status === 401) {
            api.resetSession();
            api.ensureSession(true).catch(() => {});
          }
          wx.showToast({ title: error.message || '发送失败，请重试', icon: 'none' });
        }
      });
    } catch (error) {
      this.setData({
        [`messages[${aiIndex}].content`]: '暂时无法连接陪伴服务，请稍后重试。',
        [`messages[${aiIndex}].pending`]: false,
        [`messages[${aiIndex}].error`]: true
      });
      wx.showToast({ title: error.message || '发送失败', icon: 'none' });
    } finally {
      if (this._chunkTimer) {
        clearTimeout(this._chunkTimer);
        this._chunkTimer = null;
      }
      if (buffer && !finalContent) {
        this.setData({ [`messages[${aiIndex}].content`]: buffer });
      }
      if (!streamEnded && !buffer) {
        this.setData({ [`messages[${aiIndex}].pending`]: false });
      }
      this.setData({ sending: false });
      this.scrollToBottom();
    }
  },

  throttleScroll() {
    if (this._scrollTimer) return;
    this._scrollTimer = setTimeout(() => {
      this._scrollTimer = null;
      this.scrollToBottom();
    }, 120);
  },

  scrollToBottom() {
    // 大数值会被 scroll-view 自动夹到最大滚动位置；
    // 每次递增一点，确保内容高度变化后仍能重新触发。
    this._scrollTick = (this._scrollTick || 0) + 1;
    this.setData({ scrollTop: 1000000 + this._scrollTick });
  },

  makeCall(event) {
    const phone = String(event.currentTarget.dataset.phone || '').replace(/[^\d]/g, '');
    if (!phone) {
      wx.showToast({ title: '请查看页面上的求助电话', icon: 'none' });
      return;
    }
    wx.makePhoneCall({ phoneNumber: phone });
  },

  goCounselors() {
    wx.switchTab({ url: '/pages/counselors/counselors' });
  },

  clearChat() {
    wx.showModal({
      title: '清空这次对话',
      content: '清空后本段对话不再作为后续回复的上下文，已产生的风险记录会按制度保留。',
      confirmText: '清空',
      confirmColor: '#B4533A',
      success: async (res) => {
        if (!res.confirm) return;
        wx.showLoading({ title: '正在清空' });
        try {
          const session = await api.ensureSession();
          await api.del(`/api/sessions/${session.sessionId}`);
          const next = await api.ensureSession(true);
          this.setData({
            sessionId: next.sessionId,
            messages: [],
            historyCrisis: null,
            input: '',
            suggestions: DEFAULT_SUGGESTIONS,
            suggestClosed: false
          });
          this._lastTime = null;
          wx.showToast({ title: '已清空', icon: 'success' });
        } catch (error) {
          wx.showToast({ title: error.message || '清空失败', icon: 'none' });
        } finally {
          wx.hideLoading();
        }
      }
    });
  },

  closeSuggest() {
    this.setData({ suggestClosed: true });
  },

  retrySend() {
    const text = this._lastUserText;
    if (!text || this.data.sending) return;
    // 失败的那次请求没有拿到任何内容，撤掉这一对消息后重发
    this.setData({ messages: this.data.messages.slice(0, -2) });
    this.sendText(text);
  },

  retry() {
    this.initChat();
  }
});
