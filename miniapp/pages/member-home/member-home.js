const read = require('../../utils/member-read.js');
const request = require('../../utils/request.js');
const config = require('../../config.js');
Page({
  ...read,
  data: { accountExpanded:false,state: 'loading', busy: false, me: null, balance: null, subjects:[],subjectIndex:0,asOf: '', errorMessage: '' },
  onLoad(options) { this.init(options || {}); },
  clear() { read.clear.call(this);this.setData({ visitSummary: null, visitError: '',accountExpanded:false,subjects:[],subjectIndex:0 }); },
  onShow() { this._visible = true; this.reload(); },
  reload() {
    const ctx = this.begin(); if (!ctx) return;
    this.get(ctx, '/api/member/me', me => {
      this.setData({ me });if(me.proxy){this.setData({state:'ready',busy:false,balance:null,activeRequest:null});this.loadVisits(ctx);this.loadSubjects(ctx);return;}
      this.get(ctx, '/api/member/exchange-summary', value => {
        this.setData({ state: 'ready', busy: false, balance: value.balance, asOf: value.asOf, activeRequest: value.activeRequest });
        this.loadVisits(ctx);this.loadSubjects(ctx);
      });
    });
  },
  loadSubjects(ctx){this.get(ctx,'/api/member/subjects'+(this._scene?'?scene='+encodeURIComponent(this._scene):''),r=>{if(!this.data.me||!this.owns(ctx))return;this.setData({subjects:r.items.map(x=>({...x,label:x.name+' · '+(x.type==='PROXY'?'家属代办':'本人')})),subjectIndex:Math.max(0,r.items.findIndex(x=>x.patientId===this.data.me.patientId))});});},
  chooseSubject(e){if(!this.owns(this._ctx)||this.data.busy)return;const g=this.data.subjects[Number(e.detail.value)];if(!g||g.patientId===this.data.me.patientId)return;const ctx=this.begin(false);if(!ctx)return;this.setData({me:null,balance:null,activeRequest:null,visitSummary:null,subjects:[],state:'loading',busy:true});request({url:'/api/member/select-subject',method:'POST',data:{operationId:Date.now().toString(36)+'_'+Math.random().toString(36).slice(2)+'_subject',...(this._scene?{scene:this._scene}:{}),grantId:g.grantId,expectedVersion:g.version},capturedToken:ctx.token,isCurrent:()=>this.owns(ctx),success:r=>{if(!this.owns(ctx))return;try{wx.setStorageSync(config.storage.token,r.token);if(wx.getStorageSync(config.storage.token)!==r.token)throw Error('storage');ctx.token=r.token;}catch(e){this.setData({state:'expired',busy:false,errorMessage:'选择可能已完成，请重新进入核对。'});return;}this.reload();},fail:r=>{if(r.statusCode===401&&this._visible&&this._ctx===ctx&&!wx.getStorageSync(config.storage.token))ctx.token='';if(!this.owns(ctx))return;this.clear();this.setData({state:'expired',busy:false,errorMessage:'就诊人切换结果还未确认，请重新进入后选择。'});}});},
  loadVisits(ctx) {
    this.setData({ visitSummary: null, visitError: '' });
    request({ url: '/api/member/appointment-summary', isCurrent: () => this.owns(ctx), success: value => { if (this.owns(ctx)) this.setData({ visitSummary: value }); }, fail: res => { if (res.statusCode === 401 && this._visible && this._ctx === ctx && !wx.getStorageSync(config.storage.token)) ctx.token = '';if (!this.owns(ctx)) return;if ([401,403].includes(res.statusCode)) { this.stop();this.clear();this.setData({ state: 'expired', errorMessage: '本人访问已失效，请重新进入。' }); }else this.setData({ visitSummary: null, visitError: '来诊安排暂时无法读取，请重新读取。' }); } });
  },
  toggleAccount(){if(this.owns(this._ctx)&&!this.data.busy)this.setData({accountExpanded:!this.data.accountExpanded});},
  openVisits(e) { if (this.owns(this._ctx) && !this.data.busy) { const args = ['member=1'];if (this._scene) args.push('scene=' + encodeURIComponent(this._scene));if (e.currentTarget.dataset.action === 'book') args.push('action=book');if (e.currentTarget.dataset.id) args.push('id=' + e.currentTarget.dataset.id);this.move('/pages/appointments/appointments?' + args.join('&')); } },
  openPlans(e) { if(this.owns(this._ctx)&&!this.data.busy)this.move('/pages/visit-plans/visit-plans?member=1'+(this._scene?'&scene='+encodeURIComponent(this._scene):'')+(e&&e.currentTarget.dataset.id?'&id='+e.currentTarget.dataset.id:'')); },
  openNotices() { if (this.owns(this._ctx) && !this.data.busy && this.data.me && !this.data.me.proxy) this.move('/pages/notices/notices?member=1' + (this._scene ? '&scene=' + encodeURIComponent(this._scene) : '')); },
  openPoints() {
    if (!this._visible || this.data.me && this.data.me.proxy) return;
    if (this.data.state !== 'ready' || !this.owns(this._ctx)) { this.reload(); return; }
    this.move('/pages/member-points/member-points' + this.suffix());
  },
  openExchange() {
    if (!this.owns(this._ctx) || this.data.busy || this.data.me && this.data.me.proxy) return;
    const active = this.data.activeRequest;
    this.move('/pages/exchanges/exchanges?member=1' + (this._scene ? '&scene=' + encodeURIComponent(this._scene) : '') + (active ? '&requestId=' + active.id : '&action=apply'));
  }
});
