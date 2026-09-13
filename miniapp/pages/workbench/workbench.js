const config = require('../../config.js');
const request = require('../../utils/request.js');

Page({
  data: {
    state: 'loading',
    tenantName: '',
    roleType: '',
    isOwner: false,
    errorMessage: ''
  },

  _flowGen: 0,
  _visible: false,

  onLoad(options) {
    this.setData({ tenantName: decodeURIComponent(options.name || '') });
  },

  onShow() {
    this._visible = true;
    this.loadWorkbench();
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

  loadWorkbench() {
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!token) {
      wx.reLaunch({ url: '/pages/index/index' });
      return;
    }
    this.setData({ state: 'loading', errorMessage: '' });
    request({
      url: '/api/me',
      success: me => {
        if (!this._isCurrent(gen, token)) return;
        if (me.kind !== 'TENANT') {
          this.setData({ state: 'empty', roleType: '', isOwner: false });
          return;
        }
        this.setData({ state: 'ready', roleType: me.roleType || '', isOwner: me.roleType === 'OWNER' });
      },
      fail: res => {
        if (!this._canHandleFailure(res, gen, token)) return;
        if (res.statusCode === 401 && !wx.getStorageSync(config.storage.token)) {
          wx.reLaunch({ url: '/pages/index/index' });
          return;
        }
        this.setData({ state: 'error', errorMessage: (res.data && res.data.message) || '加载失败，请重试' });
      }
    });
  },

  backToTenants() {
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!this._isCurrent(gen, token)) return;
    this.setData({ state: 'loading', errorMessage: '' });
    request({
      url: '/api/session/back-to-platform',
      method: 'POST',
      success: issued => {
        if (!this._isCurrent(gen, token)) return;
        wx.setStorageSync(config.storage.token, issued.token);
        if (!this._isCurrent(gen, issued.token)) return;
        wx.reLaunch({ url: '/pages/tenants/tenants' });
      },
      fail: res => {
        if (!this._canHandleFailure(res, gen, token)) return;
        if (res.statusCode === 401 && !wx.getStorageSync(config.storage.token)) {
          wx.reLaunch({ url: '/pages/index/index' });
          return;
        }
        this.setData({ state: 'error', errorMessage: (res.data && res.data.message) || '返回失败，请重试' });
      }
    });
  },

  openStaff() {
    if (this.data.isOwner) wx.navigateTo({ url: '/pages/staff/staff' });
  }
});
