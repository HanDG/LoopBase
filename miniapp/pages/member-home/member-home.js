const read = require('../../utils/member-read.js');
const request = require('../../utils/request.js');
const config = require('../../config.js');
Page({
  ...read,
  data: { state: 'loading', busy: false, me: null, balance: null, asOf: '', errorMessage: '' },
  onLoad(options) { this.init(options || {}); },
  clear() { read.clear.call(this);this.setData({ visitSummary: null, visitError: '' }); },
  onShow() { this._visible = true; this.reload(); },
  reload() {
    const ctx = this.begin(); if (!ctx) return;
    this.get(ctx, '/api/member/me', me => {
      this.setData({ me });
      this.get(ctx, '/api/member/exchange-summary', value => {
        this.setData({ state: 'ready', busy: false, balance: value.balance, asOf: value.asOf, activeRequest: value.activeRequest });
        this.loadVisits(ctx);
      });
    });
  },
  loadVisits(ctx) {
    this.setData({ visitSummary: null, visitError: '' });
    request({ url: '/api/member/appointment-summary', isCurrent: () => this.owns(ctx), success: value => { if (this.owns(ctx)) this.setData({ visitSummary: value }); }, fail: res => { if (res.statusCode === 401 && this._visible && this._ctx === ctx && !wx.getStorageSync(config.storage.token)) ctx.token = '';if (!this.owns(ctx)) return;if ([401,403].includes(res.statusCode)) { this.clear();this.setData({ state: 'expired', errorMessage: '本人访问已失效，请重新进入。' }); }else this.setData({ visitSummary: null, visitError: '来诊安排暂时无法读取，请重新读取。' }); } });
  },
  openVisits(e) { if (this.owns(this._ctx) && !this.data.busy) { const args = ['member=1'];if (this._scene) args.push('scene=' + encodeURIComponent(this._scene));if (e.currentTarget.dataset.action === 'book') args.push('action=book');if (e.currentTarget.dataset.id) args.push('id=' + e.currentTarget.dataset.id);this.move('/pages/appointments/appointments?' + args.join('&')); } },
  openPlans(e) { if(this.owns(this._ctx)&&!this.data.busy)this.move('/pages/visit-plans/visit-plans?member=1'+(this._scene?'&scene='+encodeURIComponent(this._scene):'')+(e&&e.currentTarget.dataset.id?'&id='+e.currentTarget.dataset.id:'')); },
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
