const config = require('../../config.js');
const request = require('../../utils/request.js');

const PHONE_RE = /^\d{6,20}$/;

/**
 * 登录/绑定页（计划 T7 / 规格 §3、§5、§6.4、§6.6 v3.1）。
 * 状态机：autoLogin（wx.login 换会话）→ UNBOUND 显示仅手机号绑定表单（无验证码——
 * 手机号是声明字段 §3a）→ 成功进入占位商户页（T10 前占位）；分类拒绝统一提示。
 * fakeIdentity=true 时顶部渲染「模拟身份」面板：选择即写存储并清除既有本地会话，
 * 此后登录/绑定 code = dev:openid:<所选>；false 时不渲染、不接管 wx.login。
 */
Page({
  data: {
    fakeIdentity: config.fakeIdentity,
    simIdentities: config.simIdentities,
    simIdentity: '',
    state: 'loading',   // loading | unbound | failed | bound
    phone: '',
    binding: false,
    errorMessage: '',
    kind: '',
    merchants: []
  },

  onLoad() {
    this.setData({ simIdentity: wx.getStorageSync(config.storage.simIdentity) || '' });
  },

  onShow() {
    // 从登录确认页返回时重新走自动登录，保持会话新鲜
    this.autoLogin();
  },

  /** 取本次提交的 code：fake 面板选中 → dev:openid:<所选>；否则 wx.login 实时取新 code。 */
  getCode(cb) {
    if (config.fakeIdentity && this.data.simIdentity) {
      cb('dev:openid:' + this.data.simIdentity);
      return;
    }
    wx.login({
      success: res => cb(res.code),
      fail: () => this.setData({ state: 'failed', errorMessage: '微信登录失败，请重试' })
    });
  },

  autoLogin() {
    if (this.data.state === 'loading') {
      return;   // 防重入（onShow 与 onLoad 顺序无关：loading 中不重复发起）
    }
    this.setData({ state: 'loading', errorMessage: '' });
    this.getCode(code => {
      request({
        url: '/api/auth/miniapp/session',
        method: 'POST',
        data: { code },
        needAuth: false,
        success: data => this.onLoginSuccess(data),
        fail: res => this.onSessionFail(res)
      });
    });
  },

  onSessionFail(res) {
    if (res.statusCode === 403 && res.data && res.data.error === 'UNBOUND') {
      this.setData({ state: 'unbound', errorMessage: '' });
    } else if (res.statusCode === 401) {
      this.setData({ state: 'failed', errorMessage: '登录失败，请重试' });
    } else {
      this.setData({ state: 'failed', errorMessage: '网络或服务异常，请稍后重试' });
    }
  },

  onLoginSuccess(data) {
    wx.setStorageSync(config.storage.token, data.token);
    this.setData({
      state: 'bound',
      kind: data.kind,
      merchants: data.merchants || []
    });
  },

  onPhoneInput(e) {
    this.setData({ phone: e.detail.value, errorMessage: '' });
  },

  submitBind() {
    const phone = this.data.phone.trim();
    if (!PHONE_RE.test(phone)) {
      this.setData({ errorMessage: '请输入正确的手机号' });
      return;
    }
    this.setData({ binding: true, errorMessage: '' });
    // 提交时重新取 code（页面加载时的 code 不复用——一次性、5 分钟有效，§6.4）
    this.getCode(code => {
      request({
        url: '/api/auth/miniapp/bind',
        method: 'POST',
        data: { code, phone },
        needAuth: false,
        success: data => this.onLoginSuccess(data),
        fail: res => {
          this.setData({ binding: false });
          if (res.statusCode === 400 && res.data && res.data.error === 'bind_rejected') {
            // 分类拒绝统一提示（OPENID_CONFLICT/REPLACE/ADD 不区分，防探测 §5）
            this.setData({ state: 'failed', errorMessage: '绑定未完成，请联系平台管理员' });
          } else if (res.statusCode === 401) {
            this.setData({ state: 'failed', errorMessage: '登录失败，请重试' });
          } else {
            this.setData({ state: 'failed', errorMessage: '网络或服务异常，请稍后重试' });
          }
        }
      });
    });
  },

  retry() {
    this.autoLogin();
  },

  onSelectIdentity(e) {
    const id = e.currentTarget.dataset.id;
    // 切换身份必须清除既有本地会话（不得双身份并行持 token，§6.6 v3.1）
    wx.setStorageSync(config.storage.simIdentity, id);
    wx.removeStorageSync(config.storage.token);
    this.setData({ simIdentity: id });
    this.autoLogin();
  },

  goLoginConfirm() {
    wx.navigateTo({ url: '/pages/login-confirm/login-confirm' });
  },

  logout() {
    request({
      url: '/api/session/logout',
      method: 'POST',
      success: () => this.afterLogout(),
      fail: () => this.afterLogout()
    });
  },

  afterLogout() {
    wx.removeStorageSync(config.storage.token);
    this.autoLogin();
  }
});
