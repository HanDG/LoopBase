const config = require('../../config.js');
const request = require('../../utils/request.js');
const noticeLink = require('../../utils/notice-link.js');
const entryScene = require('../../utils/entry-scene.js');

const PHONE_RE = /^\d{6,20}$/;

/**
 * 登录/绑定页（计划 T7 / 规格 §3、§5、§6.4、§6.6 v3.1）。
 * 状态机：autoLogin（wx.login 换会话）→ UNBOUND 显示仅手机号绑定表单（无验证码——
 * 手机号是声明字段 §3a）→ 平台会话成功后进入商户选择页；分类拒绝统一提示。
 * fakeIdentity=true 时顶部渲染「模拟身份」面板：选择即写存储并清除既有本地会话，
 * 此后登录/绑定 code = dev:openid:<所选>；false 时不渲染、不接管 wx.login。
 */
Page({
  data: {
    fakeIdentity: config.fakeIdentity,
    simIdentities: config.simIdentities,
    simIdentity: '',
    state: 'loading',   // loading | unbound | failed | bound | signed-out
    phone: '',
    binding: false,
    errorMessage: '',
    kind: '',
    merchants: []
  },

  // 请求进行标志与代次（不入 data，仅防重入与旧回调丢弃用）：
  // _loginInFlight——会话请求在途防重入（初始展示态即 loading，不可兼作判定，
  //   否则首次 onShow 的 autoLogin 会被自己挡掉，Sol 复审阻断项 1）；
  // loginGen——每次实际发起自增，回调携带发起时代次；身份切换后旧代次回调一律忽略
  //   （Sol 复审高项 3：切换时旧身份请求仍在途会写回旧 token）
  _loginInFlight: false,
  loginGen: 0,

  onLoad(options) {
    this._noticeId = noticeLink.id(options);
    if (options && Object.prototype.hasOwnProperty.call(options, 'scene')) {
      const scene = entryScene.parse(options.scene);
      this._memberEntry = true;
      this._memberUrl = '/pages/member/member?scene=' + encodeURIComponent(scene || '') + (scene && this._noticeId ? '&' + noticeLink.query(this._noticeId) : '');
      this.openMember();
      return;
    }
    this.setData({ simIdentity: wx.getStorageSync(config.storage.simIdentity) || '' });
    if (options && options.loggedOut === '1') this.setData({ state: 'signed-out' });
  },

  onShow() {
    if (this._memberEntry) return;
    if (this.data.state === 'signed-out') return;
    // 从登录确认页返回时重新走自动登录，保持会话新鲜
    this.autoLogin();
  },

  onHide() { this.loginGen++;this._loginInFlight = false;this._noticeId = ''; },
  onUnload() { this.onHide(); },

  restoreMemberEntry(url) {
    this.loginGen++; this._loginInFlight = false;
    this._memberEntry = true; this._memberUrl = url;
    this.setData({ state: 'failed', binding: false, errorMessage: '未能打开诊所入口，请重试。' });
  },

  openMember() {
    const generation = ++this.loginGen;
    this.setData({ state: 'loading', errorMessage: '' });
    wx.reLaunch({ url: this._memberUrl, fail: () => {
      if (generation === this.loginGen) this.setData({ state: 'failed', errorMessage: '未能打开诊所入口，请重试。' });
    } });
  },

  /** 取本次提交的 code：fake 面板选中 → dev:openid:<所选>；否则 wx.login 实时取新 code。 */
  getCode(cb, gen) {
    if (config.fakeIdentity && this.data.simIdentity) {
      cb('dev:openid:' + this.data.simIdentity);
      return;
    }
    wx.login({
      success: res => {
        if (gen !== this.loginGen) return;   // 身份已切换 → 旧取码不得发起请求（Sol 复审 P1 项 2）
        cb(res.code);
      },
      fail: () => {
        if (gen !== this.loginGen) return;   // 身份已切换 → 旧代次结果忽略
        this._loginInFlight = false;
        // binding 一并复位（Sol 复审中项 5：绑定前重取 code 失败不残留 disabled）
        this.setData({ state: 'failed', errorMessage: '微信登录失败，请重试', binding: false });
      }
    });
  },

  /** 自动登录。force=true（身份切换）时即使旧请求在途也立即以新代次发起。 */
  autoLogin(force) {
    if (config.fakeIdentity && !this.data.simIdentity) {
      this._loginInFlight = false;
      return;
    }
    if (!force && this._loginInFlight) {
      return;   // 防重入（onShow 与 onLoad 顺序无关：请求在途不重复发起）
    }
    this._loginInFlight = true;
    const gen = ++this.loginGen;
    this.setData({ state: 'loading', errorMessage: '', binding: false });
    this.getCode(code => {
      request({
        url: '/api/auth/miniapp/session',
        method: 'POST',
        data: { code },
        needAuth: false,
        success: data => this.onLoginSuccess(data, gen),
        fail: res => this.onSessionFail(res, gen)
      });
    }, gen);
  },

  onSessionFail(res, gen) {
    if (gen !== this.loginGen) return;   // 旧代次（已切换身份）→ 忽略
    this._loginInFlight = false;
    if (res.statusCode === 403 && res.data && res.data.error === 'UNBOUND') {
      this.setData({ state: 'unbound', errorMessage: '' });
    } else if (res.statusCode === 401) {
      this.setData({ state: 'failed', errorMessage: '登录失败，请重试' });
    } else {
      this.setData({ state: 'failed', errorMessage: '网络或服务异常，请稍后重试' });
    }
  },

  onLoginSuccess(data, gen) {
    if (gen !== this.loginGen) return;   // 旧代次（已切换身份）→ 忽略，不写回旧 token
    this._loginInFlight = false;
    wx.setStorageSync(config.storage.token, data.token);
    // 登录、首绑都只签发平台会话；商户页再以 /api/me/tenants 的服务端事实决定
    // 单商户自动进入还是显示列表。代次和 token 归属均仍匹配才跳转。
    if (gen !== this.loginGen || wx.getStorageSync(config.storage.token) !== data.token) return;
    wx.reLaunch({ url: '/pages/tenants/tenants' + (this._noticeId ? '?' + noticeLink.query(this._noticeId) : '') });
  },

  onPhoneInput(e) {
    this.setData({ phone: e.detail.value, errorMessage: '' });
  },

  submitBind() {
    if (this.data.binding) return;   // 同步守卫（Sol P1-A）：绑定处理中禁止二次发起——WXML
                                     // disabled 只管渲染态，handler 可重入；两次 bind 共享
                                     // loginGen 时迟到回包互相覆盖（成功被失败覆盖为 failed）
    const phone = this.data.phone.trim();
    if (!PHONE_RE.test(phone)) {
      this.setData({ errorMessage: '请输入正确的手机号' });
      return;
    }
    this.setData({ binding: true, errorMessage: '' });
    // 提交时重新取 code（页面加载时的 code 不复用——一次性、5 分钟有效，§6.4）；
    // 绑定归属当前身份代次（连同 getCode 一并携带）：切换身份后旧绑定回调同样忽略
    const gen = this.loginGen;
    this.getCode(code => {
      request({
        url: '/api/auth/miniapp/bind',
        method: 'POST',
        data: { code, phone },
        needAuth: false,
        success: data => this.onLoginSuccess(data, gen),
        fail: res => {
          if (gen !== this.loginGen) return;   // 身份已切换 → 旧绑定结果忽略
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
    }, gen);
  },

  retry() {
    if (this._memberEntry) this.openMember();
    else this.autoLogin();
  },

  onSelectIdentity(e) {
    const id = e.currentTarget.dataset.id;
    if (this.data.simIdentity && this.data.simIdentity !== id) this._noticeId = '';
    // 切换身份必须清除既有本地会话（不得双身份并行持 token，§6.6 v3.1）；
    // force=true：即使旧身份请求仍在途也立即以新代次发起——旧代次回调会被丢弃，
    // 不会把旧身份 token 写回（Sol 复审高项 3）
    wx.setStorageSync(config.storage.simIdentity, id);
    wx.removeStorageSync(config.storage.token);
    this.setData({ simIdentity: id });
    this.autoLogin(true);
  },

  logout() {
    this._noticeId = '';
    // 捕获发起时代次：退出在途时切换身份/重新登录（loginGen 自增）→ 旧退出回包
    // 不清新身份 token、不触发重登（Sol 复审 P1：迟到 200/401 均不得清掉 B）
    const gen = this.loginGen;
    request({
      url: '/api/session/logout',
      method: 'POST',
      success: () => this.afterLogout(gen),
      fail: () => this.afterLogout(gen)
    });
  },

  afterLogout(gen) {
    if (gen !== this.loginGen) return;   // 期间已切换身份/重新登录 → 旧退出回包丢弃
    wx.removeStorageSync(config.storage.token);
    this.autoLogin();
  }
});
