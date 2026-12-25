function pad(value) {
  return value < 10 ? '0' + value : '' + value;
}

function toDate(value) {
  if (!value) return null;
  if (value instanceof Date) return value;
  const text = String(value).replace(/-/g, '/');
  const date = new Date(text);
  return isNaN(date.getTime()) ? null : date;
}

function weekday(value) {
  const date = toDate(value);
  if (!date) return '';
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][date.getDay()];
}

function shortDate(value) {
  const date = toDate(value);
  if (!date) return value || '';
  return (date.getMonth() + 1) + '月' + date.getDate() + '日';
}

function dateKey(date) {
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate());
}

function todayKey() {
  return dateKey(new Date());
}

function addDays(date, days) {
  const copy = new Date(date.getTime());
  copy.setDate(copy.getDate() + days);
  return copy;
}

function maskPhone(phone) {
  if (!phone) return '';
  return String(phone).replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2');
}

function statusLabel(status) {
  const map = {
    PENDING: '待受理',
    CONFIRMED: '已确认',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
    REJECTED: '未受理',
    NO_SHOW: '爽约'
  };
  return map[status] || status || '';
}

function statusClass(status) {
  const map = {
    PENDING: 'status-pending',
    CONFIRMED: 'status-confirmed',
    COMPLETED: 'status-completed',
    CANCELLED: 'status-cancelled',
    REJECTED: 'status-cancelled',
    NO_SHOW: 'status-cancelled'
  };
  return map[status] || '';
}

function riskLabel(level) {
  const map = {
    LOW: '情绪平稳',
    MEDIUM: '需要关注',
    HIGH: '需要立即支持'
  };
  return map[level] || '';
}

function riskClass(level) {
  const map = {
    LOW: 'risk-low',
    MEDIUM: 'risk-medium',
    HIGH: 'risk-high'
  };
  return map[level] || 'risk-low';
}

function scoreClass(score) {
  if (score < 40) return 'score-low';
  if (score < 70) return 'score-mid';
  return 'score-good';
}

function groupSlots(slots) {
  const groups = [];
  const index = {};
  (slots || []).forEach((slot) => {
    if (!index[slot.date]) {
      index[slot.date] = {
        date: slot.date,
        label: shortDate(slot.date),
        weekday: weekday(slot.date),
        slots: []
      };
      groups.push(index[slot.date]);
    }
    index[slot.date].slots.push(slot);
  });
  return groups;
}

function initials(name) {
  const text = (name || '').trim();
  return text ? text.substring(0, 1) : '?';
}

module.exports = {
  pad,
  weekday,
  shortDate,
  dateKey,
  todayKey,
  addDays,
  maskPhone,
  statusLabel,
  statusClass,
  riskLabel,
  riskClass,
  scoreClass,
  groupSlots,
  initials
};
