const read = require('../../utils/member-read.js');
Page({
  ...read,
  data: { state: 'loading', busy: false, me: null, balance: null, asOf: '', errorMessage: '' },
  onLoad(options) { this.init(options || {}); },
  onShow() { this._visible = true; this.reload(); },
  reload() {
    const ctx = this.begin(); if (!ctx) return;
    this.get(ctx, '/api/member/me', me => {
      this.setData({ me });
      this.get(ctx, '/api/member/exchange-summary', value => {
        this.setData({ state: 'ready', busy: false, balance: value.balance, asOf: value.asOf, activeRequest: value.activeRequest });
      });
    });
  },
  openNotices() { if (this.owns(this._ctx) && !this.data.busy) this.move('/pages/notices/notices?member=1' + (this._scene ? '&scene=' + encodeURIComponent(this._scene) : '')); },
  openPoints() {
    if (!this._visible) return;
    if (this.data.state !== 'ready' || !this.owns(this._ctx)) { this.reload(); return; }
    this.move('/pages/member-points/member-points' + this.suffix());
  },
  openExchange() {
    if (!this.owns(this._ctx) || this.data.busy) return;
    const active = this.data.activeRequest;
    this.move('/pages/exchanges/exchanges?member=1' + (this._scene ? '&scene=' + encodeURIComponent(this._scene) : '') + (active ? '&requestId=' + active.id : '&action=apply'));
  }
});
