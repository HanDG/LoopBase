const config = require('../../config.js');
const request = require('../../utils/request.js');
const PHONE_RE = /^\d{6,20}$/;

Page({
  data: {
    state: 'loading',
    phoneTail: '',
    newPhone: '',
    submitting: false,
    loggingOut: false,
    errorMessage: '',
    successMessage: ''
  },

  _flowGen: 0,
  _visible: false,

  onShow() {
    this._visible = true;
    this.setData({ submitting: false, loggingOut: false });
    this.loadProfile();
  },

  onHide() {
    this._invalidate();
  },

  onUnload() {
    this._invalidate();
  },

  _invalidate() {
    this._visible = false;
    this._flowGen++;
  },

  _isCurrent(gen, token) {
    return this._visible && gen === this._flowGen &&
      wx.getStorageSync(config.storage.token) === token;
  },

  _canHandleFailure(res, gen, token) {
    return this._isCurrent(gen, token) || (this._visible && gen === this._flowGen &&
      res.statusCode === 401 && !wx.getStorageSync(config.storage.token));
  },

  loadProfile(preserveFeedback) {
    if (this.data.loggingOut) return;
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!token) {
      wx.reLaunch({ url: '/pages/index/index' });
      return;
    }
    this.setData({ state: 'loading', errorMessage: '', successMessage: preserveFeedback ? this.data.successMessage : '' });
    request({
      url: '/api/me',
      isCurrent: () => this._isCurrent(gen, token),
      success: me => {
        if (!this._isCurrent(gen, token)) return;
        this.setData({ state: 'ready', phoneTail: me.phoneTail || '' });
      },
      fail: res => this.onLoadFailure(res, gen, token)
    });
  },

  onLoadFailure(res, gen, token) {
    if (!this._canHandleFailure(res, gen, token)) return;
    if (res.statusCode === 401 && !wx.getStorageSync(config.storage.token)) {
      wx.reLaunch({ url: '/pages/index/index' });
      return;
    }
    this.setData({ state: 'error', errorMessage: (res.data && res.data.message) || '加载失败，请重试' });
  },

  retry() {
    this.loadProfile();
  },

  onNewPhoneInput(e) {
    this.setData({ newPhone: e.detail.value, errorMessage: '', successMessage: '' });
  },

  submitChangePhone(e) {
    if (this.data.submitting || this.data.loggingOut) return;
    const phone = ((e.detail.value && e.detail.value.newPhone) || this.data.newPhone || '').trim();
    if (!PHONE_RE.test(phone)) {
      this.setData({ errorMessage: '请输入正确的手机号', successMessage: '' });
      return;
    }
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!this._isCurrent(gen, token)) return;
    this.setData({ submitting: true, errorMessage: '', successMessage: '' });
    request({
      url: '/api/identity/phone',
      method: 'POST',
      data: { newPhone: phone },
      isCurrent: () => this._isCurrent(gen, token),
      success: () => {
        if (!this._isCurrent(gen, token)) return;
        this.setData({ newPhone: '', submitting: false, successMessage: '手机号已更新' });
        this.loadProfile(true);
      },
      fail: res => {
        if (!this._canHandleFailure(res, gen, token)) return;
        if (res.statusCode === 401 && !wx.getStorageSync(config.storage.token)) {
          wx.reLaunch({ url: '/pages/index/index' });
          return;
        }
        this.setData({
          submitting: false,
          errorMessage: (res.data && res.data.message) || '更新失败，请重试'
        });
      }
    });
  },

  logout() {
    if (!this._visible || this.data.loggingOut) return;
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!token) {
      wx.reLaunch({ url: '/pages/index/index?loggedOut=1' });
      return;
    }
    this.setData({ loggingOut: true, submitting: false, errorMessage: '', successMessage: '' });
    const finish = res => {
      if (!this._canHandleFailure(res || {}, gen, token)) return;
      if (wx.getStorageSync(config.storage.token) === token) wx.removeStorageSync(config.storage.token);
      wx.reLaunch({ url: '/pages/index/index?loggedOut=1' });
    };
    request({
      url: '/api/session/logout',
      method: 'POST',
      isCurrent: () => this._isCurrent(gen, token),
      success: () => finish(),
      fail: res => {
        if (!this._canHandleFailure(res, gen, token)) return;
        if (res.statusCode === 401) { finish(res); return; }
        this.setData({
          loggingOut: false,
          state: this.data.state === 'loading' ? 'error' : this.data.state,
          errorMessage: '退出失败，请重试'
        });
      }
    });
  }
});
