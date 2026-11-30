const config = require('../config.js');
const request = require('./request.js');

// Flow ownership for read views; each page chooses its protected endpoints and DTOs.
module.exports = {
  init(options) { this._scene = options.scene || ''; this._seq = 0; this._visible = false; this._navigating = false; },
  onHide() { this._visible = false; this.stop(); this.clear(); },
  onUnload() { this.onHide(); },
  stop() { this._seq++; this._ctx = null; this._navigating = false; },
  clear() { this.setData({ me: null, balance: null, activeRequest: null, items: [], detail: null, hasMore: false, nextBeforeId: null, busy: false, state: 'loading', errorMessage: '' }); },
  begin(clear = true) {
    this.stop(); if (clear) this.clear();
    const ctx = { seq: this._seq, token: wx.getStorageSync(config.storage.token) || '' };
    this._ctx = ctx;
    if (!ctx.token) { this.setData({ state: 'expired', busy: false, errorMessage: '请从诊所入口重新进入。' }); return null; }
    this.setData({ busy: true, errorMessage: '' }); return ctx;
  },
  owns(ctx) { return !!ctx && this._visible && this._ctx === ctx && ctx.seq === this._seq && (wx.getStorageSync(config.storage.token) || '') === ctx.token; },
  get(ctx, path, success) {
    if (!this.owns(ctx)) return;
    request({ url: path, capturedToken: ctx.token, isCurrent: () => this.owns(ctx), success: data => { if (this.owns(ctx)) success(data); }, fail: res => {
      if (res.statusCode === 401 && this._visible && this._ctx === ctx && ctx.seq === this._seq && !wx.getStorageSync(config.storage.token)) ctx.token = '';
      if (!this.owns(ctx)) return;
      if (res.statusCode === 401 || res.statusCode === 403) {
        this.stop();this.clear(); this.setData({ state: 'expired', errorMessage: this._member === false ? (res.data && res.data.message || '诊所访问已失效，请重新进入。') : '资料访问已失效，请重新进入；需要时联系诊所。' });
      } else this.setData({ busy: false, state: 'error', errorMessage: res.data && res.data.message || '暂时无法读取，请重试。' });
    } });
  },
  suffix() { return this._scene ? '?scene=' + encodeURIComponent(this._scene) : ''; },
  move(url, method = 'navigateTo') {
    if (!this._visible || this._navigating) return;
    this.stop(); this._navigating = true;
    const seq = this._seq, token = wx.getStorageSync(config.storage.token) || '';
    const options = { fail: () => {
      if (this._visible && this._seq === seq && (wx.getStorageSync(config.storage.token) || '') === token) {
        this._navigating = false; this._retryMode = 'reload'; this.setData({ busy: false, errorMessage: '未能打开页面，请重试。' });
      }
    } };
    if (url) options.url = url; wx[method](options);
  },
  goEntry() { const suffix = this.suffix(); this.move('/pages/member/member' + suffix + (suffix ? '&choose=1' : ''), 'reLaunch'); },
  goHome() { this.move('/pages/member-home/member-home' + this.suffix(), 'reLaunch'); },
  back() {
    if (getCurrentPages().length <= 1) { this.goHome(); return; }
    this.move(null, 'navigateBack');
  },
  logout() {
    if (!this._visible) return;
    const token = wx.getStorageSync(config.storage.token); this.stop(); this.clear();
    if (token) request({ url: '/api/session/logout', method: 'POST', isCurrent: () => false, success() {}, fail() {} });
    if (wx.getStorageSync(config.storage.token) === token) wx.removeStorageSync(config.storage.token);
    this.goEntry();
  }
};
