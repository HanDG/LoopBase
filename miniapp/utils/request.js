const config = require('../config.js');

/**
 * wx.request 封装（计划 T7 / 规格 §6.3）：统一 baseUrl、JSON、Bearer 注入。
 * - 携带 token 的请求收到 401 → 会话已失效，仅当当前存储仍是「本请求实际使用的 token」
 *   时才清除（Terra P1-1：旧身份请求迟到的 401 不得清掉已切换的新身份 token，§6.6 会话隔离）；
 * - 免会话请求（needAuth:false，如 session/bind 换码）401 不清 token，由页面按端点语义处理；
 * - 非 2xx 一律走 fail(res)，res 含 statusCode 与解析后的 body。
 */
function request(options) {
  const header = { 'Content-Type': 'application/json' };
  const auth = options.needAuth !== false;
  const pinned = options.capturedToken !== undefined;
  const token = auth ? (pinned ? options.capturedToken : wx.getStorageSync(config.storage.token)) : '';
  if (pinned && (wx.getStorageSync(config.storage.token) !== token || options.isCurrent && !options.isCurrent())) return;
  if (token) {
    header.Authorization = 'Bearer ' + token;
  }
  wx.request({
    url: config.baseUrl + options.url,
    method: options.method || 'GET',
    data: options.data,
    header,
    ...(options.timeout === undefined ? {} : { timeout: options.timeout }),
    success(res) {
      // 页面流程已结束时，连 401 的本地清理也不得影响同 token 的新流程。
      if (options.isCurrent && !options.isCurrent()) return;
      if (auth && res.statusCode === 401) {
        // 只清本请求实际使用的 token：旧请求（身份已切换）迟到的 401 不得清掉新身份 token
        if (wx.getStorageSync(config.storage.token) === token) {
          wx.removeStorageSync(config.storage.token);
        }
      }
      if (res.statusCode >= 200 && res.statusCode < 300) {
        options.success(res.data);
      } else {
        (options.fail || defaultFail)(res);
      }
    },
    fail(err) {
      if (options.isCurrent && !options.isCurrent()) return;
      (options.fail || defaultFail)({ statusCode: 0, data: null, errMsg: err.errMsg });
    }
  });
}

function defaultFail() {
  wx.showToast({ title: '网络异常，请重试', icon: 'none' });
}

module.exports = request;
