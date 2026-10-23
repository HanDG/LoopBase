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
      this.get(ctx, '/api/member/point', value => {
        this.setData({ state: 'ready', busy: false, balance: value.balance, asOf: value.asOf });
      });
    });
  },
  openPoints() {
    if (!this._visible) return;
    if (this.data.state !== 'ready' || !this.owns(this._ctx)) { this.reload(); return; }
    this.move('/pages/member-points/member-points' + this.suffix());
  }
});
