const TOKEN_KEY = 'mindcare_token';
const SESSION_KEY = 'mindcare_session_id';
const DEVICE_KEY = 'mindcare_device_key';

function randomPart(length) {
  const chars = 'abcdefghijklmnopqrstuvwxyz0123456789';
  let value = '';
  for (let i = 0; i < length; i += 1) {
    value += chars.charAt(Math.floor(Math.random() * chars.length));
  }
  return value;
}

function getDeviceKey() {
  let key = wx.getStorageSync(DEVICE_KEY);
  if (!key) {
    key = 'wx-' + Date.now().toString(36) + '-' + randomPart(20);
    wx.setStorageSync(DEVICE_KEY, key);
  }
  return key;
}

function getToken() {
  return wx.getStorageSync(TOKEN_KEY) || '';
}

function setToken(token) {
  if (token) {
    wx.setStorageSync(TOKEN_KEY, token);
  }
}

function getSessionId() {
  return wx.getStorageSync(SESSION_KEY) || '';
}

function setSessionId(id) {
  if (id) {
    wx.setStorageSync(SESSION_KEY, id);
  }
}

function clearSession() {
  wx.removeStorageSync(TOKEN_KEY);
  wx.removeStorageSync(SESSION_KEY);
}

module.exports = {
  getDeviceKey,
  getToken,
  setToken,
  getSessionId,
  setSessionId,
  clearSession
};
