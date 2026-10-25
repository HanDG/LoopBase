const config = require('../../config.js');
const request = require('../../utils/request.js');
const noticeLink = require('../../utils/notice-link.js');

Page({
  data: {
    state: 'loading',
    merchants: [],
    kind: '',
    errorMessage: ''
  },

  _flowGen: 0,
  _visible: false,
  _forceChoice: false,

  onLoad(options) {
    this._forceChoice = options && options.mode === 'choose';
    this._noticeId = noticeLink.id(options);
  },

  onShow() {
    this._visible = true;
    this.loadTenants();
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

  loadTenants() {
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!token) {
      wx.reLaunch({ url: '/pages/index/index' });
      return;
    }
    this.setData({ state: 'loading', errorMessage: '' });
    request({
      url: '/api/me',
      isCurrent: () => this._isCurrent(gen, token),
      success: me => {
        if (!this._isCurrent(gen, token)) return;
        if (me.kind !== 'PLATFORM' && me.kind !== 'PLATFORM_ADMIN') {
          this.setData({ state: 'error', errorMessage: '当前会话不是商户选择会话' });
          return;
        }
        this.loadMerchantList(gen, token, me.kind);
      },
      fail: res => this.onLoadFailure(res, gen, token)
    });
  },

  loadMerchantList(gen, token, kind) {
    request({
      url: '/api/me/tenants',
      isCurrent: () => this._isCurrent(gen, token),
      success: merchants => {
        if (!this._isCurrent(gen, token)) return;
        const list = Array.isArray(merchants) ? merchants : [];
        if (list.length === 1 && !this._forceChoice) {
          this.selectTenantById(list[0].tenantId, gen, token);
          return;
        }
        this.setData({ kind, merchants: list, state: list.length ? 'ready' : 'empty' });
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
    this.loadTenants();
  },

  selectTenant(e) {
    const item = this.data.merchants.find(m => String(m.tenantId) === String(e.currentTarget.dataset.tenantId));
    if (!item || this.data.state !== 'ready') return;
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    this.selectTenantById(item.tenantId, gen, token);
  },

  selectTenantById(tenantId, gen, token) {
    if (!this._isCurrent(gen, token)) return;
    this.setData({ state: 'loading', errorMessage: '' });
    request({
      url: '/api/session/select-tenant',
      method: 'POST',
      isCurrent: () => this._isCurrent(gen, token),
      data: { tenantId },
      success: issued => {
        if (!this._isCurrent(gen, token)) return;
        wx.setStorageSync(config.storage.token, issued.token);
        if (!this._isCurrent(gen, issued.token)) return;
        wx.reLaunch({ url: this._noticeId ? noticeLink.page(this._noticeId, false, '') : '/pages/workbench/workbench' });
      },
      fail: res => this.onLoadFailure(res, gen, token)
    });
  },

  goLoginConfirm() {
    wx.navigateTo({ url: '/pages/login-confirm/login-confirm' });
  },

  openProfile() {
    wx.navigateTo({ url: '/pages/profile/profile' });
  }
});
