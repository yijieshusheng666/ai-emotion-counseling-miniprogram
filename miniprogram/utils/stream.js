function utf8Decode(bytes) {
  let output = '';
  let i = 0;
  while (i < bytes.length) {
    const first = bytes[i++];
    if (first < 0x80) {
      output += String.fromCharCode(first);
    } else if (first >= 0xc0 && first < 0xe0) {
      const second = bytes[i++];
      output += String.fromCharCode(((first & 0x1f) << 6) | (second & 0x3f));
    } else if (first >= 0xe0 && first < 0xf0) {
      const second = bytes[i++];
      const third = bytes[i++];
      output += String.fromCharCode(((first & 0x0f) << 12) | ((second & 0x3f) << 6) | (third & 0x3f));
    } else if (first >= 0xf0) {
      const second = bytes[i++];
      const third = bytes[i++];
      const fourth = bytes[i++];
      let codePoint = ((first & 0x07) << 18) | ((second & 0x3f) << 12) |
        ((third & 0x3f) << 6) | (fourth & 0x3f);
      codePoint -= 0x10000;
      output += String.fromCharCode(0xd800 + (codePoint >> 10), 0xdc00 + (codePoint & 0x3ff));
    }
  }
  return output;
}

function toBytes(data) {
  if (!data) return [];
  if (data instanceof ArrayBuffer) return Array.from(new Uint8Array(data));
  if (ArrayBuffer.isView(data)) return Array.from(new Uint8Array(data.buffer));
  return [];
}

/**
 * 读取后端 NDJSON 流：每行一个 {type:"chunk"|"meta"} 事件。
 * 兼容 enableChunked 不可用或服务端一次性返回完整响应的基础库。
 */
function streamNdjson(options) {
  const onChunk = options.onChunk || function () {};
  const onMeta = options.onMeta || function () {};
  const onError = options.onError || function () {};
  let pending = [];
  let metaReceived = false;
  let chunkReceived = false;

  function emitLine(bytes) {
    if (!bytes.length) return;
    const text = utf8Decode(bytes).trim();
    if (!text) return;
    let event;
    try {
      event = JSON.parse(text);
    } catch (e) {
      return;
    }
    if (event && event.type === 'chunk') {
      onChunk(event.text || '');
    } else if (event && event.type === 'meta') {
      metaReceived = true;
      onMeta(event);
    }
  }

  function drainLines() {
    let start = 0;
    for (let i = 0; i < pending.length; i += 1) {
      if (pending[i] === 10) {
        emitLine(pending.slice(start, i));
        start = i + 1;
      }
    }
    if (start > 0) {
      pending = pending.slice(start);
    }
  }

  function append(data) {
    const bytes = toBytes(data);
    if (!bytes.length) return;
    pending = pending.concat(bytes);
    drainLines();
  }

  function finishWithFullBody(data) {
    const bytes = toBytes(data);
    if (!bytes.length) {
      if (!metaReceived) onError(new Error('回复未完整返回，请重试'));
      return;
    }
    pending = pending.concat(bytes);
    drainLines();
    if (pending.length) {
      emitLine(pending);
      pending = [];
    }
    if (!metaReceived) {
      onError(new Error('回复未完整返回，请重试'));
    }
  }

  const task = wx.request({
    url: options.url,
    method: 'POST',
    header: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer ' + options.token
    },
    data: { content: options.content },
    enableChunked: true,
    responseType: 'arraybuffer',
    timeout: 120000,
    success(res) {
      if (res.statusCode !== 200) {
        let message = '发送失败，请稍后再试';
        try {
          const body = JSON.parse(utf8Decode(toBytes(res.data)));
          message = body.message || message;
        } catch (e) {
          // 保留默认提示
        }
        onError(Object.assign(new Error(message), { status: res.statusCode }));
        return;
      }
      if (!metaReceived) {
        finishWithFullBody(res.data);
      }
    },
    fail(error) {
      if (metaReceived) return;
      const message = error && error.errMsg && error.errMsg.indexOf('timeout') >= 0
        ? '回复超时，请重试'
        : '网络连接中断，请检查服务后重试';
      onError(new Error(message));
    }
  });

  if (task && typeof task.onChunkReceived === 'function') {
    task.onChunkReceived((res) => {
      chunkReceived = true;
      append(res.data);
    });
  }

  return task;
}

module.exports = {
  streamNdjson
};
