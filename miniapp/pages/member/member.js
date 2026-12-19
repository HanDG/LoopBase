const config = require('../../config.js');
const request = require('../../utils/request.js');
const noticeLink = require('../../utils/notice-link.js');
const entryScene = require('../../utils/entry-scene.js');
const operation = () => Date.now().toString(36) + '_' + Math.random().toString(36).slice(2) + '_' + Math.random().toString(36).slice(2);

Page({
  data: { scene: '', state: 'entry', busy: false, name: '', me: null, clinics: [], errorMessage: '',
    simulated: !!config.fakeMemberAuthorization, phoneAvailable: config.phoneAuthorizationEnabled === true,
    fixtures: config.memberFixtures || [], fixtureIndex: 0,
    subjects:[], hasSelfSubject:false, phoneAttempt: '', phoneButtons: [] },
  _generation: 0,
  _visible: false,
  _flow: null,
  onLoad(options) {
    this._chooseClinic = options && options.choose === '1';
    const scene = entryScene.parse(options && options.scene || undefined);
    this.changeScene(scene || '');
    if (scene === null) this.setData({ errorMessage: '诊所入口无效，请使用诊所提供的入口。' });
    this._noticeId = scene ? noticeLink.id(options) : '';
  },
  onShow() { this._visible = true; },
  onHide() { this._invalidate(); },
  onUnload() { this._invalidate(); },
  _invalidate() {
    this._generation++; this._flow = null; this._phoneFlow = null; this._visible = false;
    const phoneAttempt = operation();
    this.setData({ busy: false, state: 'entry', name: '', me: null, clinics: [], subjects:[], hasSelfSubject:false, errorMessage: '',
      phoneAttempt, phoneButtons: [{ attempt: phoneAttempt }] });
  },
  changeScene(scene) {
    if (this.data.scene && this.data.scene !== scene) this._noticeId = '';
    const visible = this._visible;
    this._invalidate(); this._visible = visible; this.setData({ scene });
  },
  _begin() {
    if (!this._visible || !this.data.scene || this.data.busy) return null;
    const ctx = { generation: ++this._generation, attempt: operation(), scene: this.data.scene,
      token: wx.getStorageSync(config.storage.token) || '', enterOp: operation() };
    this._flow = ctx;
    this.setData({ busy: true, state: 'working', me: null, clinics: [], name: '', errorMessage: '' });
    return ctx;
  },
  _owns(ctx) {
    return this._visible && this._flow === ctx && this._generation === ctx.generation && this.data.scene === ctx.scene &&
      (wx.getStorageSync(config.storage.token) || '') === ctx.token;
  },
  _api(ctx, path, method, data, auth, success, failure) {
    if (!this._owns(ctx)) return;
    request({ url: path, method, data, needAuth: auth, isCurrent: () => this._owns(ctx),
      ...(path === '/api/member/authorize' ? { timeout: 30000 } : {}),
      success: value => { if (this._owns(ctx)) success(value); },
      fail: res => {
        // The shared request wrapper may have cleared this request's own expired token.
        if (res.statusCode === 401 && this._visible && this._flow === ctx && this._generation === ctx.generation &&
            this.data.scene === ctx.scene && !wx.getStorageSync(config.storage.token)) ctx.token = '';
        if (!this._owns(ctx)) return;
        if (failure) failure(res);
        else this._failed(ctx, res);
      }
    });
  },
  _failed(ctx, res) {
    if (!this._owns(ctx)) return;
    if (res.statusCode === 503 && res.data && res.data.error === 'authorization_unavailable') {
      this.setData({ busy: false, state: 'entry', errorMessage: '手机号授权暂不可用，请稍后再试。' }); return;
    }
    const unknown = res.statusCode === 0 || res.statusCode >= 500 ||
      res.statusCode === 401 || res.data && res.data.error === 'operation_completed_reauthenticate';
    this.setData({ busy: false, state: unknown ? 'unknown' : 'entry',
      errorMessage: unknown ? '本次结果尚未确认。请重新登录核对；需要时重新授权，不要重复提交旧材料。' :
        res.data && res.data.message || '未能继续，请核对后重试。' });
  },
  _store(ctx, token) {
    if (!this._owns(ctx) || !token) return false;
    try {
      wx.setStorageSync(config.storage.token, token);
      if (wx.getStorageSync(config.storage.token) !== token) throw new Error('storage');
      ctx.token = token;
      return this._owns(ctx);
    } catch (e) {
      // The server may already have committed. A new login can reconcile it without replaying codes.
      this.setData({ busy: false, state: 'unknown', me: null, errorMessage: '未能保存本机会话。请重新登录核对本次结果。' });
      return false;
    }
  },
  beginPhoneAuthorization(e) {
    if (!this.data.simulated && !this.data.phoneAvailable) return;
    const attempt = e && e.currentTarget && e.currentTarget.dataset.phoneAttempt;
    if (!attempt || attempt !== this.data.phoneAttempt || this.data.busy) return;
    const ctx = this._begin(); if (!ctx) return;
    ctx.phoneAttempt = attempt; this._phoneFlow = ctx;
    // The next rendered button has a new key even after a denial or login failure.
    const phoneAttempt = operation();
    this.setData({ phoneAttempt, phoneButtons: [{ attempt: phoneAttempt }] });
  },
  authorizePhone(e) {
    const ctx = this._phoneFlow;
    if (!ctx || !this._owns(ctx) || !e.currentTarget || e.currentTarget.dataset.phoneAttempt !== ctx.phoneAttempt) return;
    this._phoneFlow = null;
    const phoneCode = e.detail && e.detail.code;
    if (!phoneCode) { this.setData({ busy: false, state: 'entry', errorMessage: '未授权手机号，可以稍后再试。' }); return; }
    wx.login({ success: res => {
      if (!this._owns(ctx)) return;
      if (res.code) this._authorize(ctx, res.code, phoneCode);
      else this.setData({ busy: false, state: 'entry', errorMessage: '未取得微信登录材料，请重新授权。' });
    },
      fail: () => { if (this._owns(ctx)) this.setData({ busy: false, state: 'entry', errorMessage: '微信登录未完成，请重新授权。' }); } });
  },
  onFixture(e) {
    this.changeScene(this.data.scene);
    this.setData({ fixtureIndex: Number(e.detail.value) });
  },
  authorizeFake() {
    if (!config.fakeMemberAuthorization || this.data.busy) return;
    const fixture = this.data.fixtures[this.data.fixtureIndex];
    if (!fixture) { this.setData({ errorMessage: '未配置隔离模拟材料。' }); return; }
    const ctx = this._begin(); if (ctx) this._authorize(ctx, fixture.loginCode, fixture.phoneAuthorizationCode);
  },
  _authorize(ctx, loginCode, phoneAuthorizationCode) {
    this._api(ctx, '/api/member/authorize', 'POST', { operationId: ctx.attempt, scene: ctx.scene, loginCode, phoneAuthorizationCode }, false, data => {
      if (!this._store(ctx, data.token)) return;
      this._loadSubjects(ctx);
    });
  },
  _loadSubjects(ctx){this._api(ctx,'/api/member/subjects?scene='+encodeURIComponent(ctx.scene),'GET',null,true,r=>{if(r.items.length)this.setData({state:'subjects',subjects:r.items,hasSelfSubject:r.items.some(x=>x.type==='SELF'),busy:false,errorMessage:''});else this._enter(ctx,'');});},
  refreshSubjects(){const ctx=this._flow;if(ctx&&this._owns(ctx)&&!this.data.busy){this.setData({busy:true});this._loadSubjects(ctx);}},
  selectSubject(e){const ctx=this._flow;if(!ctx||!this._owns(ctx)||this.data.busy)return;const grant=this.data.subjects.find(g=>g.grantId===e.currentTarget.dataset.id);if(!grant)return;this.setData({busy:true});this._api(ctx,'/api/member/select-subject','POST',{operationId:operation(),scene:ctx.scene,grantId:grant.grantId,expectedVersion:grant.version},true,r=>{if(this._store(ctx,r.token))this._readMe(ctx);});},
  enterSelf(){const ctx=this._flow;if(ctx&&this._owns(ctx)&&!this.data.busy){this.setData({busy:true});this._enter(ctx,'');}},
  _enter(ctx, name) {
    this._api(ctx, '/api/member/enter-clinic', 'POST', { operationId: ctx.enterOp, scene: ctx.scene, ...(name ? { name } : {}) }, true, data => {
      if (data.status === 'NAME_REQUIRED') { this.setData({ state: 'name', busy: false }); return; }
      if (data.status !== 'ENTERED' || !this._store(ctx, data.token)) return;
      this._readMe(ctx);
    }, res => {
      if (res.statusCode === 400 && this.data.name) { this.setData({ busy: false, state: 'name', errorMessage: res.data && res.data.message || '请核对姓名。' }); return; }
      this._failed(ctx, res);
    });
  },
  onName(e) { if (!this.data.busy) this.setData({ name: e.detail.value, errorMessage: '' }); },
  continueName() {
    const ctx = this._flow;
    if (this.data.busy || !ctx || !this._owns(ctx) || this.data.state !== 'name') return;
    const name = this.data.name.trim();
    if (!name || name.length > 80) { this.setData({ errorMessage: '请填写 1–80 字的姓名。' }); return; }
    this.setData({ busy: true, errorMessage: '' }); this._enter(ctx, name);
  },
  _readMe(ctx) {
    if (!this._owns(ctx)) return;
    this.setData({ busy: true, state: 'reading', errorMessage: '' });
    this._api(ctx, '/api/member/me', 'GET', null, true, me => {
      this.setData({ busy: false, state: 'ready', me, name: '', errorMessage: '' });if(me.proxy)this._noticeId='';
      if (this._owns(ctx)) wx.redirectTo({ url: this._noticeId ? noticeLink.page(this._noticeId, true, ctx.scene) : '/pages/member-home/member-home?scene=' + encodeURIComponent(ctx.scene), fail: () => {
        if (this._owns(ctx)) this.setData({ busy: false, state: 'read-error', me: null, errorMessage: '资料已关联，暂时无法打开首页。请重新读取后重试。' });
      } });
    }, res => {
      this.setData({ busy: false, state: res.statusCode === 401 ? 'unknown' : 'read-error', me: null,
        errorMessage: res.statusCode === 401 ? '本人会话已失效，请重新登录核对。' : '资料关联可能已完成，暂时无法读取。可重新读取。' });
    });
  },
  retryMe() { if (!this.data.busy && this._flow && this._owns(this._flow)) this._readMe(this._flow); },
  reconnect() {
    const ctx = this._begin(); if (!ctx) return;
    const login = code => {
      if (!this._owns(ctx)) return;
      this._api(ctx, '/api/auth/miniapp/session', 'POST', { code }, false, data => {
        if (!this._store(ctx, data.token)) return;
        if (data.kind !== 'PLATFORM') {
          this.setData({ busy: false, state: 'entry', errorMessage: '请重新授权手机号后进入客户本人入口。' }); return;
        }
        this._api(ctx, '/api/member/clinics', 'GET', null, true, result => {
          if (this._chooseClinic) this.setData({ busy: false, state: 'entry', clinics: result.clinics,
            errorMessage: result.clinics.length ? '' : '尚无可用的本人关联；已停止访问时请联系诊所，首次进入请授权手机号。' });
          else if (result.clinics.some(c => c.scene === ctx.scene)) this._loadSubjects(ctx);
          else this.setData({ busy: false, state: 'entry', clinics: result.clinics, errorMessage: '本入口尚无可用本人关联，请授权手机号；已停止访问时请联系诊所。' });
        });
      }, res => {
        if (res.statusCode === 403) this.setData({ busy: false, state: 'entry', errorMessage: '请先授权手机号，建立本人关联。' });
        else this._failed(ctx, res);
      });
    };
    const fixture = config.fakeMemberAuthorization && this.data.fixtures[this.data.fixtureIndex];
    if (fixture && fixture.reloginCode) login(fixture.reloginCode);
    else wx.login({ success: res => { if (this._owns(ctx) && res.code) login(res.code); },
      fail: () => { if (this._owns(ctx)) this.setData({ busy: false, state: 'entry', errorMessage: '微信登录未完成，请重试。' }); } });
  },
  chooseClinic(e) { this._chooseClinic = false; this.changeScene(e.currentTarget.dataset.scene); this.reconnect(); },
  cancel() {
    this._noticeId = '';
    const submitted = this.data.busy;
    this._invalidate(); this._visible = true;
    if (submitted) this.setData({ errorMessage: '已返回。如刚才已提交，可重新登录核对结果。' });
  },
  logout() {
    this._noticeId = '';
    const token = wx.getStorageSync(config.storage.token);
    this._invalidate(); this._visible = true;
    if (token) request({ url: '/api/session/logout', method: 'POST', isCurrent: () => false, success() {}, fail() {} });
    if (wx.getStorageSync(config.storage.token) === token) wx.removeStorageSync(config.storage.token);
  },
  goStaff() { this.logout(); wx.reLaunch({ url: '/pages/index/index?loggedOut=1' }); }
});
