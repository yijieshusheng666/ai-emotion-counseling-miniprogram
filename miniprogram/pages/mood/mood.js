const api = require('../../utils/api');
const fmt = require('../../utils/format');

const TAGS = [
  { name: '开心', icon: 'ic-face-happy.png', tone: 'face-happy' },
  { name: '平静', icon: 'ic-face-calm.png', tone: 'face-calm' },
  { name: '焦虑', icon: 'ic-face-anxious.png', tone: 'face-anxious' },
  { name: '低落', icon: 'ic-face-low.png', tone: 'face-low' },
  { name: '疲惫', icon: 'ic-face-tired.png', tone: 'face-tired' }
];

const RELATIONS = ['工作', '睡眠', '人际', '身体', '家庭', '学习', '其他'];

const tagState = (item, selected) => ({
  name: item.name,
  selected,
  icon: `/images/icons/${item.icon}`,
  tone: item.tone
});

function parseDate(value) {
  const date = new Date(String(value).replace(/-/g, '/'));
  return isNaN(date.getTime()) ? null : date;
}

function heatLevel(avg) {
  if (avg === null || avg === undefined) return 'heat-none';
  if (avg < 20) return 'heat-1';
  if (avg < 40) return 'heat-2';
  if (avg < 60) return 'heat-3';
  if (avg < 80) return 'heat-4';
  return 'heat-5';
}

function buildHeat(points) {
  const cells = [];
  const first = points.length ? parseDate(points[0].date) : null;
  if (first) {
    const offset = (first.getDay() + 6) % 7;
    for (let i = 0; i < offset; i += 1) {
      cells.push({ empty: true, date: 'blank-' + i, day: '' });
    }
  }
  const today = fmt.todayKey();
  points.forEach((point) => {
    const date = parseDate(point.date);
    cells.push({
      empty: false,
      date: point.date,
      day: date ? date.getDate() : '',
      avg: point.avg,
      levelClass: heatLevel(point.avg),
      isToday: point.date === today
    });
  });
  return cells;
}

// 连续记录天数：从今天（或昨天）往前数连续有记录的天数
function computeStreak(history) {
  const days = {};
  (history || []).forEach((item) => {
    const key = String(item.recordedAt || '').substring(0, 10);
    if (key) days[key] = true;
  });
  let cursor = new Date();
  if (!days[fmt.dateKey(cursor)]) {
    cursor = fmt.addDays(cursor, -1);
    if (!days[fmt.dateKey(cursor)]) return 0;
  }
  let streak = 0;
  while (days[fmt.dateKey(cursor)]) {
    streak += 1;
    cursor = fmt.addDays(cursor, -1);
  }
  return streak;
}

// 用 view 画折线：小程序 WXML 不直接支持 SVG，按坐标生成线段与圆点
// 坐标系 600 × 208 rpx，内边距 16rpx，全部落在 8rpx 栅格上
function buildLine(points) {
  const list = points || [];
  const width = 600;
  const height = 208;
  const pad = 16;
  const step = list.length > 1 ? (width - pad * 2) / (list.length - 1) : 0;
  const located = [];
  list.forEach((point, index) => {
    if (point.avg === null || point.avg === undefined) return;
    located.push({
      index,
      date: point.date,
      avg: point.avg,
      x: Math.round(pad + step * index),
      y: Math.round(height - pad - (point.avg / 100) * (height - pad * 2))
    });
  });
  const segments = [];
  for (let i = 0; i < located.length - 1; i += 1) {
    const a = located[i];
    const b = located[i + 1];
    const dx = b.x - a.x;
    const dy = b.y - a.y;
    segments.push({
      date: b.date,
      x: a.x,
      y: a.y,
      len: Math.round(Math.sqrt(dx * dx + dy * dy)),
      angle: Math.round((Math.atan2(dy, dx) * 180) / Math.PI)
    });
  }
  return { width, height, dots: located, segments };
}

function buildDistribution(history) {
  const counts = {};
  TAGS.forEach((tag) => { counts[tag.name] = 0; });
  (history || []).forEach((item) => {
    (item.tags || []).forEach((tag) => {
      if (counts[tag] !== undefined) counts[tag] += 1;
    });
  });
  const total = Object.keys(counts).reduce((sum, key) => sum + counts[key], 0);
  return TAGS.map((tag) => ({
    name: tag.name,
    tone: tag.tone,
    count: counts[tag.name],
    percent: total ? Math.round((counts[tag.name] / total) * 100) : 0
  })).sort((a, b) => b.percent - a.percent);
}

function todayLabel() {
  const now = new Date();
  return `${fmt.shortDate(now)} ${fmt.weekday(now)}`;
}

function recordDateLabel() {
  const now = new Date();
  return `${fmt.shortDate(now)} ${fmt.weekday(now)} ${fmt.pad(now.getHours())}:${fmt.pad(now.getMinutes())}`;
}

function faceOf(tags) {
  const found = TAGS.find((tag) => (tags || []).indexOf(tag.name) >= 0);
  return found || TAGS[3];
}

Page({
  data: {
    loading: true,
    bound: false,
    mode: 'journal',
    todayText: todayLabel(),
    recordDateText: recordDateLabel(),
    score: 60,
    scoreClass: 'score-mid',
    intensity: 6,
    tagOptions: TAGS.map((item) => tagState(item, false)),
    tags: [],
    relations: [],
    relationOptions: RELATIONS.map((name) => ({ name, selected: false })),
    syncCompanion: true,
    note: '',
    noteLength: 0,
    submitting: false,
    range: 'week',
    trend: null,
    points: [],
    avgScore: null,
    avgText: '—',
    line: { width: 600, height: 208, dots: [], segments: [] },
    distribution: [],
    heat: [],
    pickedDay: null,
    streak: 0,
    history: []
  },

  onShow() {
    this.loadAll();
  },

  onPullDownRefresh() {
    this.loadAll().finally(() => wx.stopPullDownRefresh());
  },

  async loadAll() {
    try {
      const me = await api.getMe();
      getApp().setUser(me);
      if (!me.bound) {
        this.setData({
          loading: false,
          bound: false,
          trend: null,
          points: [],
          line: buildLine([]),
          heat: [],
          history: [],
          distribution: []
        });
        return;
      }
      this.setData({ bound: true, todayText: todayLabel(), recordDateText: recordDateLabel() });
      await this.loadData();
      this.setData({ loading: false });
    } catch (error) {
      this.setData({ loading: false });
      wx.showToast({ title: error.message || '加载失败', icon: 'none' });
    }
  },

  async loadData() {
    const [trend, history, month] = await Promise.all([
      api.get(`/api/moods/trend?range=${this.data.range}`),
      api.get('/api/moods'),
      api.get('/api/moods/trend?range=month')
    ]);
    const records = (history || []).map((item) => {
      const face = faceOf(item.tags);
      const date = parseDate(String(item.recordedAt || '').substring(0, 10));
      return {
        ...item,
        scoreClass: fmt.scoreClass(item.score),
        faceIcon: `/images/icons/${face.icon}`,
        faceTone: face.tone,
        timeLabel: date ? `${fmt.shortDate(date)} ${fmt.weekday(date)}` : item.recordedAt
      };
    });
    this.applyTrend(trend);
    this.setData({
      history: records,
      heat: buildHeat((month && month.points) || []),
      streak: computeStreak(records),
      distribution: buildDistribution(records)
    });
  },

  applyTrend(trend) {
    const points = (trend.points || []).map((point, index) => {
      const showLabel = this.data.range === 'week' || index % 5 === 0;
      return {
        date: point.date,
        avg: point.avg,
        hasValue: point.avg !== null && point.avg !== undefined,
        barHeight: point.avg === null || point.avg === undefined ? 0 : Math.max(4, point.avg),
        colorClass: fmt.scoreClass(point.avg || 0),
        label: showLabel ? point.date.substring(5) : ''
      };
    });
    const values = points.filter((point) => point.hasValue).map((point) => point.avg);
    const avgScore = values.length
      ? Math.round((values.reduce((sum, value) => sum + value, 0) / values.length) * 10) / 10
      : null;
    this.setData({
      trend,
      points,
      avgScore,
      avgText: avgScore === null ? '—' : String(avgScore),
      line: buildLine(points)
    });
  },

  switchRange(event) {
    const range = event.currentTarget.dataset.range;
    if (range === this.data.range) return;
    this.setData({ range });
    api.get(`/api/moods/trend?range=${range}`)
      .then((trend) => this.applyTrend(trend))
      .catch((error) => wx.showToast({ title: error.message || '趋势加载失败', icon: 'none' }));
  },

  pickDay(event) {
    const date = event.currentTarget.dataset.date;
    if (!date) return;
    const cell = this.data.heat.find((item) => item.date === date);
    if (!cell) return;
    this.setData({
      pickedDay: this.data.pickedDay && this.data.pickedDay.date === date ? null : cell
    });
  },

  openRecord(event) {
    if (!this.data.bound) {
      api.promptBind();
      return;
    }
    const name = event && event.currentTarget && event.currentTarget.dataset.name;
    this.setData({
      mode: 'record',
      recordDateText: recordDateLabel(),
      intensity: 6,
      tags: name ? [name] : [],
      tagOptions: TAGS.map((item) => tagState(item, item.name === name)),
      relations: [],
      relationOptions: RELATIONS.map((name) => ({ name, selected: false })),
      note: '',
      noteLength: 0,
      syncCompanion: true
    });
    wx.setNavigationBarTitle({ title: '记录情绪' });
  },

  closeRecord() {
    this.setData({ mode: 'journal' });
    wx.setNavigationBarTitle({ title: '情绪日记' });
  },

  onIntensityChanging(event) {
    const intensity = event.detail.value;
    this.setData({ intensity, score: intensity * 10, scoreClass: fmt.scoreClass(intensity * 10) });
  },

  onIntensityChange(event) {
    const intensity = event.detail.value;
    this.setData({ intensity, score: intensity * 10, scoreClass: fmt.scoreClass(intensity * 10) });
  },

  toggleTag(event) {
    const name = event.currentTarget.dataset.name;
    const tagOptions = this.data.tagOptions.map((item) => {
      if (item.name !== name) return item;
      return tagState(TAGS.find((tag) => tag.name === name), !item.selected);
    });
    this.setData({
      tagOptions,
      tags: tagOptions.filter((item) => item.selected).map((item) => item.name)
    });
  },

  toggleRelation(event) {
    const name = event.currentTarget.dataset.name;
    const relationOptions = this.data.relationOptions.map((item) => {
      if (item.name !== name) return item;
      return { name, selected: !item.selected };
    });
    this.setData({
      relationOptions,
      relations: relationOptions.filter((item) => item.selected).map((item) => item.name)
    });
  },

  toggleSync() {
    this.setData({ syncCompanion: !this.data.syncCompanion });
  },

  onNote(event) {
    const note = event.detail.value;
    this.setData({ note, noteLength: note.length });
  },

  async submit() {
    if (!this.data.bound) {
      api.promptBind();
      return;
    }
    if (this.data.submitting) return;
    this.setData({ submitting: true });
    const tags = this.data.tags.concat(this.data.relations);
    if (this.data.syncCompanion) tags.push('同步陪伴');
    try {
      await api.post('/api/moods', {
        score: this.data.intensity * 10,
        tags,
        note: this.data.note
      });
      this.setData({
        note: '',
        noteLength: 0,
        tags: [],
        tagOptions: TAGS.map((item) => tagState(item, false)),
        relations: [],
        relationOptions: RELATIONS.map((name) => ({ name, selected: false }))
      });
      this.closeRecord();
      await this.loadData();
      wx.showToast({ title: '已记录此刻', icon: 'success' });
    } catch (error) {
      wx.showToast({ title: error.message || '记录失败', icon: 'none' });
    } finally {
      this.setData({ submitting: false });
    }
  },

  goBind() {
    wx.navigateTo({ url: '/pages/bind/bind' });
  },

  goCounselors() {
    wx.switchTab({ url: '/pages/counselors/counselors' });
  }
});
