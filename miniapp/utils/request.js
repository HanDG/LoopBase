const config = require('../config.js');

/**
 * wx.request 封装（计划 T7 / 规格 §6.3）：统一 baseUrl、JSON、Bearer 注入。
 * - 携带 token 的请求收到 401 → 会话已失效，清除本地 token（页面据此回登录页）；
 * - 免会话请求（needAuth:false，如 session/bind 换码）401 不清 token，由页面按端点语义处理；
 * - 非 2xx 一律走 fail(res)，res 含 statusCode 与解析后的 body。
 */
function request(options) {
  const header = { 'Content-Type': 'application/json' };
  const auth = options.needAuth !== false;
  if (auth) {
    const token = wx.getStorageSync(config.storage.token);
    if (token) {
      header.Authorization = 'Bearer ' + token;
    }
  }
  wx.request({
    url: config.baseUrl + options.url,
    method: options.method || 'GET',
    data: options.data,
    header,
    success(res) {
      if (auth && res.statusCode === 401) {
        wx.removeStorageSync(config.storage.token);
      }
      if (res.statusCode >= 200 && res.statusCode < 300) {
        options.success(res.data);
      } else {
        (options.fail || defaultFail)(res);
      }
    },
    fail(err) {
      (options.fail || defaultFail)({ statusCode: 0, data: null, errMsg: err.errMsg });
    }
  });
}

function defaultFail() {
  wx.showToast({ title: '网络异常，请重试', icon: 'none' });
}

module.exports = request;
