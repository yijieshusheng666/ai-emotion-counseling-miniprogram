const config = require('../config');
const storage = require('./storage');
const { streamNdjson } = require('./stream');

let sessionPromise = null;

function errorFrom(res) {
  const body = res.data || {};
  const error = new Error(body.message || ('请求失败（' + res.statusCode + '）'));
  error.status = res.statusCode;
  error.code = body.code;
  return error;
}

function rawRequest(path, options) {
  const opts = options || {};
  return new Promise((resolve, reject) => {
    const header = Object.assign({ 'Content-Type': 'application/json' }, opts.header || {});
    const token = storage.getToken();
    if (token) {
      header.Authorization = 'Bearer ' + token;
    }
    wx.request({
      url: config.baseUrl + path,
      method: opts.method || 'GET',
      data: opts.data,
      header,
      timeout: opts.timeout || 30000,
      success(res) {
        const body = res.data;
        if (res.statusCode >= 200 && res.statusCode < 300 && body && body.code === 0) {
          resolve(body.data);
          return;
        }
        reject(errorFrom(res));
      },
      fail(err) {
        const detail = (err && err.errMsg) || '';
        let message = '网络连接失败，请确认服务已启动';
        if (detail.indexOf('timeout') >= 0) {
          message = '请求超时，请稍后重试';
        } else if (detail.indexOf('url not in domain list') >= 0 || detail.indexOf('domain') >= 0) {
          message = '域名未校验：请在开发者工具关闭合法域名校验';
        }
        const error = new Error(message);
        error.status = 0;
        error.detail = detail;
        reject(error);
      }
    });
  });
}

function saveSession(data) {
  if (!data) return null;
  storage.setToken(data.token);
  if (data.session && data.session.id) {
    storage.setSessionId(data.session.id);
  }
  return {
    token: storage.getToken(),
    sessionId: storage.getSessionId(),
    deviceKey: storage.getDeviceKey()
  };
}

function wechatLogin() {
  return new Promise((resolve, reject) => {
    wx.login({
      success(res) {
        if (res.code) resolve(res.code);
        else reject(new Error('微信登录未返回 code'));
      },
      fail: reject
    });
  }).then((code) => rawRequest('/api/auth/wechat', {
    method: 'POST',
    data: { code, deviceKey: storage.getDeviceKey() }
  })).then(saveSession);
}

function ensureSession(force) {
  if (!force && storage.getToken() && storage.getSessionId()) {
    return Promise.resolve({
      token: storage.getToken(),
      sessionId: storage.getSessionId(),
      deviceKey: storage.getDeviceKey()
    });
  }
  if (sessionPromise) {
    return sessionPromise;
  }
  sessionPromise = (async () => {
    if (config.useWechatLogin) {
      try {
        return await wechatLogin();
      } catch (e) {
        // 未配置 AppSecret 或微信接口不可用时，回落到匿名设备会话
      }
    }
    const data = await rawRequest('/api/sessions', {
      method: 'POST',
      data: { deviceKey: storage.getDeviceKey() }
    });
    return saveSession(data);
  })().finally(() => {
    sessionPromise = null;
  });
  return sessionPromise;
}

async function request(path, options) {
  const opts = options || {};
  try {
    return await rawRequest(path, opts);
  } catch (error) {
    if (error.status === 401 && !opts.retried) {
      storage.clearSession();
      await ensureSession(true);
      return rawRequest(path, Object.assign({}, opts, { retried: true }));
    }
    throw error;
  }
}

function get(path, data) {
  return request(path, { method: 'GET', data });
}

function post(path, data) {
  return request(path, { method: 'POST', data });
}

function put(path, data) {
  return request(path, { method: 'PUT', data });
}

function del(path, data) {
  return request(path, { method: 'DELETE', data });
}

function getMe() {
  return request('/api/users/me');
}

function getTopics() {
  return request('/api/topics');
}

function updateToken(token) {
  storage.setToken(token);
}

function resetSession() {
  storage.clearSession();
}

function promptBind() {
  wx.showModal({
    title: '先绑定身份',
    content: '预约咨询与记录情绪需要先绑定一个昵称，真实姓名和手机号可以稍后填写。',
    confirmText: '去绑定',
    success(res) {
      if (res.confirm) {
        wx.navigateTo({ url: '/pages/bind/bind' });
      }
    }
  });
}

async function requireBound() {
  const me = await getMe();
  if (me && me.bound) {
    return me;
  }
  promptBind();
  const error = new Error('NEED_BIND');
  error.code = 'NEED_BIND';
  throw error;
}

function stream(path, content, handlers) {
  return ensureSession().then((session) => new Promise((resolve, reject) => {
    let settled = false;
    const done = () => {
      if (!settled) {
        settled = true;
        resolve();
      }
    };
    try {
      streamNdjson({
        url: config.baseUrl + path,
        token: session.token,
        content,
        onChunk: handlers.onChunk,
        onMeta(meta) {
          try {
            handlers.onMeta(meta);
          } finally {
            done();
          }
        },
        onError(error) {
          try {
            handlers.onError(error);
          } finally {
            done();
          }
        }
      });
    } catch (error) {
      reject(error);
    }
  }));
}

module.exports = {
  request,
  get,
  post,
  put,
  del,
  getMe,
  getTopics,
  ensureSession,
  updateToken,
  resetSession,
  requireBound,
  promptBind,
  stream,
  saveSession
};
