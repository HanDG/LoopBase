const read = require('../../utils/member-read.js');
const request = require('../../utils/request.js');
const quantity = require('../../utils/point-number.js');
const methods = ['WECHAT', 'CASH', 'OFFSET'];
const names = ['微信转账', '现场现金', '诊所消费抵扣'];
const fresh = () => ({ points: '', reason: '', methodIndex: 0 });
Page({
  ...read,
  data: { state: 'loading', busy: false, member: true, canWrite: false, view: 'list', kind: 'requests', filter: 'OPEN',
    me: null, balance: null, patient: null, activeRequest: null, detail: null, items: [], history: [], hasMore: false,
    errorMessage: '', successMessage: '', form: fresh(), methods: names, linked: true, associationChanged: false, unknown: false, preview: null },
  onLoad(options) {
    this.init(options || {});this._member = options.member === '1';this._patientId = options.patientId || '';
    this._requestId = options.requestId || '';this._redemptionId = options.redemptionId || '';
    this._filterRequestId = options.filterRequestId || '';
    this._kind = options.kind === 'redemptions' ? 'redemptions' : 'requests';this._filter = 'OPEN';this._action = options.action || '';
    this._loadedPages = 1;this._historyPages = 1;this._scrollTop = 0;
    this.setData({ member: this._member, kind: this._kind });
  },
  clear() {
    read.clear.call(this);this._scope = '';this._pending = null;
    this.setData({ patient: null, activeRequest: null, canWrite: false, history: [], form: fresh(), unknown: false, pendingPoints: '', pendingMethod: '', associationChanged: false, preview: null, successMessage: '' });
  },
  stop() { read.stop.call(this);this._resume = null; },
  onShow() { this._visible = true;this._navigating = false;this.reload(true); },
  onPageScroll(e) { this._scrollTop = e.scrollTop; },
  base() { return this._member ? '/api/member' : '/api/clinic'; },
  display(row) { return { ...row, when: String(row.createdAt || row.recordedAt || '').replace('T', ' ').slice(0, 16) }; },
  suffixFor(params) {
    const args = { member: this._member ? '1' : '0', ...params };if (this._scene) args.scene = this._scene;
    return '?' + Object.keys(args).map(k => k + '=' + encodeURIComponent(args[k])).join('&');
  },
  reload(restore = false) {
    this._restorePages = restore === true ? this._loadedPages : 1;
    this._restoreHistory = restore === true ? this._historyPages : 1;
    if (restore !== true) this._scrollTop = 0;
    const ctx = this.begin();if (!ctx) return;
    this.get(ctx, this._member ? '/api/member/me' : '/api/me', me => {
      if (!this._member && !['OWNER', 'FRONTDESK'].includes(me.roleType)) { this.setData({ state: 'expired', busy: false, errorMessage: '请从诊所工作台进入。' });return; }
      this.setData({ me });
      this.get(ctx, this._member ? '/api/member/exchange-summary' : '/api/clinic/exchange-context', value => {
        const s = value.scope || {}, parts = this._member ? [s.patientId] : [s.actorId, s.tenantId];
        if (s.role !== (this._member ? 'MEMBER' : me.roleType) || parts.some(x => !quantity.valid(x))) {
          this.setData({ state: 'error', busy: false, errorMessage: '无法核对当前身份，请重新进入。' });return;
        }
        this._scope = 'loopbase_exchange_' + s.role + '_' + parts.join('_');
        this.setData({ balance: value.balance || null, activeRequest: value.activeRequest || null, canWrite: !this._member && s.role === 'OWNER' });
        try { this._pending = s.role === 'FRONTDESK' ? null : wx.getStorageSync(this._scope) || null; }
        catch (_) { this.setData({ state: 'error', busy: false, errorMessage: '无法核对上次保存，请稍后重试。' });return; }
        if (this._pending) {
          const p = this._pending;
          if (p.scope !== this._scope || !this.validPending(p)) { this.setData({ state: 'error', busy: false, errorMessage: '上次保存信息无法核对，请联系诊所处理。' });return; }
          this._patientId = p.patientId || '';this._requestId = p.requestId || '';this._redemptionId = p.redemptionId || '';
        }
        this.loadCurrent(ctx);
      });
    });
  },
  validPending(p) {
    if (!p.body || typeof p.body.operationId !== 'string') return false;
    const pattern = this._member ? /^\/api\/member\/exchange-requests(?:\/[1-9][0-9]*\/cancel)?$/
      : /^\/api\/clinic\/(?:exchange-requests\/[1-9][0-9]*\/cancel|patients\/[1-9][0-9]*\/redemptions|redemptions\/[1-9][0-9]*\/corrections)$/;
    return typeof p.path === 'string' && pattern.test(p.path);
  },
  loadCurrent(ctx) {
    if (this._requestId || this._redemptionId) {
      const type = this._requestId ? 'exchange-requests/' + this._requestId : 'redemptions/' + this._redemptionId;
      this.get(ctx, this.base() + '/' + type, detail => {
        if (!this._member && detail.patient) this._patientId = detail.patient.id;
        this._historyPages = 1;
        this.setData({ detail: { ...this.display(detail), endedWhen: String(detail.endedAt || '').replace('T', ' ').slice(0, 16) }, history: detail.history.items.map(row => this.display(row)), view: this._requestId ? 'request' : 'redemption' });
        this.context(ctx);
      });
    } else this.context(ctx);
  },
  context(ctx) {
    const done = () => {
      if (this._pending) {
        const p = this._pending, method = p.body.method || p.body.preferredMethod;
        this.setData({ view: 'form', formKind: p.kind, unknown: true, pendingPoints: p.body.points || p.body.actualPoints || '', pendingMethod: names[methods.indexOf(method)] || '', state: 'ready', busy: false, errorMessage: '上次保存结果待核对，请勿重新登记。' });return;
      }
      if (this._resume && this._resume.ctx === ctx && this._resume.scope === this._scope) {
        const draft = this._resume;this._resume = null;
        const active = this.data.activeRequest, changed = draft.activeId !== (active && active.id);
        this.setData({ state: 'ready', busy: false, view: 'form', formKind: draft.kind, form: draft.form,
          linked: changed ? false : draft.linked, associationChanged: draft.kind === 'redeem' && changed,
          errorMessage: changed ? '对应申请已变化，请重新核对关联；原输入已保留。' : '已读取最新状态，原输入已保留，请再次核对。' });this.preview();return;
      }
      if (this._requestId || this._redemptionId) {
        this.setData({ state: 'ready', busy: false });
        if (this._restoreHistory > 1 && this.data.detail.history.hasMore) this.historyMore();
        else if (this._scrollTop) wx.pageScrollTo({ scrollTop: this._scrollTop });
        return;
      }
      if (this._action) { const action = this._action;this._action = '';this.setData({ state: 'ready', busy: false });if (action === 'apply') this.startApply();else this.startRedeem();return; }
      this.setData({ view: 'list' });this.loadList(ctx, false);
    };
    if (!this._member && this._patientId) this.get(ctx, '/api/clinic/patients/' + this._patientId + '/exchange-context', value => {
      this.setData({ patient: value.patient, balance: value.balance, activeRequest: value.activeRequest });done();
    });else done();
  },
  listPath() {
    if (this._kind === 'requests') return this.base() + '/exchange-requests?state=' + this._filter;
    const base = this._member ? '/api/member/redemptions?' : '/api/clinic/patients/' + this._patientId + '/redemptions?';
    return base + (this._filterRequestId ? 'requestId=' + this._filterRequestId : '');
  },
  loadList(ctx, more) {
    const old = more ? this.data.items : [], cursor = more && this.data.nextBeforeId;
    this.get(ctx, this.listPath() + (cursor ? '&beforeId=' + cursor : ''), page => {
      this._loadedPages = more ? this._loadedPages + 1 : 1;
      this.setData({ view: 'list', state: 'ready', busy: false, items: old.concat(page.items.map(row => this.display(row))), hasMore: page.hasMore, nextBeforeId: page.nextBeforeId });
      if (page.hasMore && this._restorePages > this._loadedPages) { this.setData({ busy: true });this.loadList(ctx, true); }
      else if (this._scrollTop) wx.pageScrollTo({ scrollTop: this._scrollTop });
    });
  },
  more() { if (this.data.busy || !this.data.hasMore || !this.owns(this._ctx)) return;this.setData({ busy: true });this.loadList(this._ctx, true); },
  filter(e) { if (!this.owns(this._ctx) || this.data.busy) return;this._filter = e.currentTarget.dataset.filter;this.setData({ filter: this._filter });this.reload(); },
  openItem(e) {
    if (this.data.busy || !this.owns(this._ctx)) return;const id = String(e.currentTarget.dataset.id);
    if (!quantity.valid(id)) return;
    this.move('/pages/exchanges/exchanges' + this.suffixFor(this._kind === 'requests' ? { requestId: id } : { redemptionId: id }));
  },
  openRedemption(e) {
    if (!this.owns(this._ctx) || this.data.busy) return;const id = String(e.currentTarget.dataset.id);
    if (quantity.valid(id)) this.move('/pages/exchanges/exchanges' + this.suffixFor({ redemptionId: id }));
  },
  allRequestRedemptions() {
    if (!this.owns(this._ctx) || this.data.busy || !this._requestId) return;
    this.move('/pages/exchanges/exchanges' + this.suffixFor({ kind: 'redemptions', filterRequestId: this._requestId, ...(!this._member ? { patientId: this._patientId } : {}) }));
  },
  openRequest() { const r = this.data.detail && this.data.detail.request;if (r && this.owns(this._ctx)) this.move('/pages/exchanges/exchanges' + this.suffixFor({ requestId: r.id })); },
  openEntry(e) {
    if (!this._member || !this.owns(this._ctx) || this.data.busy) return;const id = e.currentTarget.dataset.id;
    if (quantity.valid(id)) this.move('/pages/member-points/member-points' + '?entryId=' + id + (this._scene ? '&scene=' + encodeURIComponent(this._scene) : ''));
  },
  historyMore() {
    if (!this.owns(this._ctx) || this.data.busy || !this.data.detail.history.hasMore) return;
    this.setData({ busy: true });const path = this.base() + '/' + (this._requestId ? 'exchange-requests/' + this._requestId : 'redemptions/' + this._redemptionId);
    this.get(this._ctx, path + '?beforeId=' + this.data.detail.history.nextBeforeId, result => {
      this._historyPages++;
      this.setData({ history: this.data.history.concat(result.history.items.map(row => this.display(row))), 'detail.history': result.history, busy: false });
      if (this._restoreHistory > 1) this._restoreHistory--;
      if (this._restoreHistory > 1 && result.history.hasMore) this.historyMore();
      else if (this._scrollTop) wx.pageScrollTo({ scrollTop: this._scrollTop });
    });
  },
  chooseSection(e) {
    if (!this.owns(this._ctx) || this.data.busy) return;const kind = e.currentTarget.dataset.kind;
    if (kind === 'REWARD' || kind === 'ALL') this.move('/pages/member-points/member-points?tab=' + kind + (this._scene ? '&scene=' + encodeURIComponent(this._scene) : ''), 'redirectTo');
    else this.move('/pages/exchanges/exchanges' + this.suffixFor({ kind, ...(this._patientId ? { patientId: this._patientId } : {}) }), 'redirectTo');
  },
  startApply() {
    if (!this._member || !this.owns(this._ctx) || this.data.busy || this._pending) return;
    if (this.data.activeRequest) { this.setData({ errorMessage: '已有一笔申请，请先查看或取消余量。' });return; }
    this.setData({ view: 'form', formKind: 'apply', form: fresh(), errorMessage: '' });
  },
  startRedeem() {
    if (!this.data.canWrite || !this.owns(this._ctx) || this.data.busy || this._pending) return;
    this.setData({ view: 'form', formKind: 'redeem', linked: !!this.data.activeRequest, form: fresh(), errorMessage: '' });
  },
  startCorrection() {
    if (!this.data.canWrite || !this._redemptionId || !this.owns(this._ctx) || this.data.busy || this._pending) return;
    this.setData({ view: 'form', formKind: 'correct', form: fresh(), errorMessage: '' });
  },
  onField(e) { if (this.data.busy || this._pending) return;const key = e.currentTarget.dataset.field;if (!['points', 'reason'].includes(key)) return;this.setData({ ['form.' + key]: e.detail.value.trim() });this.preview(); },
  onMethod(e) { if (!this.data.busy && !this._pending && names[e.detail.value]) this.setData({ 'form.methodIndex': Number(e.detail.value) }); },
  toggleLink() { if (!this.data.busy && !this._pending && this.owns(this._ctx)) { this.setData({ linked: this.data.activeRequest ? !this.data.linked : false, associationChanged: false });this.preview(); } },
  preview() {
    const amount = this.data.form.points, kind = this.data.formKind;let after = null;
    if (quantity.valid(amount)) {
      if (kind === 'apply') after = quantity.preview(this.data.balance, amount, true) === null ? null : this.data.balance;
      else if (kind === 'redeem') after = quantity.preview(this.data.balance, amount, true);
      else if (this.data.detail) {
        const before = this.data.detail.actualPoints;
        if (before === amount) after = this.data.balance;
        else {
          const extra = quantity.preview(amount, before, true);
          after = extra === null ? quantity.preview(this.data.balance, quantity.preview(before, amount, true), false) : quantity.preview(this.data.balance, extra, true);
        }
      }
    }
    this.setData({ preview: after });
  },
  cancelRequest() {
    if (!this.owns(this._ctx) || this.data.busy || this._pending || !this._requestId || this.data.detail.state !== 'OPEN') return;
    this.confirmWrite('cancel', this._member ? '确认取消尚未兑现的部分？已兑现记录和余额保留。' : '确认已与客户沟通同意取消未兑现部分？',
      this.base() + '/exchange-requests/' + this._requestId + '/cancel', { expectedVersion: this.data.detail.version, ...(!this._member ? { communicated: true } : {}) });
  },
  submit() {
    if (!this.owns(this._ctx) || this.data.busy || this._pending) return;
    const f = this.data.form, kind = this.data.formKind;this.preview();
    if (!quantity.valid(f.points) || this.data.preview === null) { this.setData({ errorMessage: '请填写当前余额允许的正整数 Point，勿填小数或零。' });return; }
    if (kind === 'correct' && (!f.reason || f.points === this.data.detail.actualPoints)) { this.setData({ errorMessage: '请填写核对后的不同数量和更正原因。' });return; }
    let path, body, message;
    if (kind === 'apply') {
      path = '/api/member/exchange-requests';body = { points: f.points, preferredMethod: methods[f.methodIndex] };
      message = '确认申请 ' + f.points + ' Point，通过' + names[f.methodIndex] + '兑现？申请不会扣减余额。';
    } else if (kind === 'redeem') {
      const r = this.data.activeRequest;
      if (this.data.associationChanged) { this.setData({ errorMessage: '请先重新核对申请关联。' });return; }
      if (this.data.linked && (!r || quantity.preview(r.pending, f.points, true) === null)) { this.setData({ errorMessage: '数量超过本次申请待处理数，请重新核对。' });return; }
      path = '/api/clinic/patients/' + this._patientId + '/redemptions';
      body = { points: f.points, method: methods[f.methodIndex], confirmedActual: true, requestId: this.data.linked ? r.id : null,
        expectedRequestVersion: this.data.linked ? r.version : null, expectedActiveRequestId: r ? r.id : null, unlinkedConfirmed: !this.data.linked };
      message = '确认已向' + this.data.patient.name + '在线下实际兑现 ' + f.points + ' Point？' + (this.data.linked ? '关联申请 ' + r.id : '这次确实没有对应申请') + '；登记后余额 ' + this.data.preview + '。';
    } else {
      path = '/api/clinic/redemptions/' + this._redemptionId + '/corrections';
      body = { actualPoints: f.points, reason: f.reason, expectedVersion: this.data.detail.version, expectedRequestVersion: this.data.detail.request ? this.data.detail.request.version : null };
      message = '确认将已核实数量从 ' + this.data.detail.actualPoints + ' 更正为 ' + f.points + '？余额将为 ' + this.data.preview + '，原记录和结束经过保留。';
    }
    this.confirmWrite(kind, message, path, body);
  },
  confirmWrite(kind, message, path, body) {
    const ctx = this._ctx;if (!this.owns(ctx) || this.data.busy) return;this.setData({ busy: true });
    wx.showModal({ title: '核对本次操作', content: message, success: result => {
      if (!this.owns(ctx)) return;if (!result.confirm) { this.setData({ busy: false });return; }
      body.operationId = 'exchange-' + Date.now() + '-' + Math.random().toString(36).slice(2);
      const pending = { scope: this._scope, kind, path, body, patientId: this._patientId, requestId: this._requestId, redemptionId: this._redemptionId };
      try { wx.setStorageSync(this._scope, pending); } catch (_) { this.setData({ busy: false, errorMessage: '未能保留提交编号，本次未发送，请重试。' });return; }
      this._pending = pending;this.sendPending();
    }, fail: () => { if (this.owns(ctx)) this.setData({ busy: false, errorMessage: '未能打开确认，请重试。' }); } });
  },
  reconcile() { if (this.owns(this._ctx) && !this.data.busy && this._pending) this.sendPending(); },
  sendPending() {
    const pending = this._pending;if (!pending || pending.scope !== this._scope || !this.owns(this._ctx)) return;
    const ctx = this.begin(false);if (!ctx) return;
    request({ url: pending.path, method: 'POST', data: pending.body, isCurrent: () => this.owns(ctx), success: result => {
      if (!this.owns(ctx)) return;
      try { wx.removeStorageSync(this._scope); } catch (_) {
        this.setData({ busy: false, state: 'ready', unknown: true, errorMessage: '本次已保存，但本地核对标记未清除；请核对原操作，勿重新登记。' });return;
      }
      this._pending = null;
      if (pending.kind === 'apply') this._requestId = result.id;
      if (pending.kind === 'redeem' || pending.kind === 'correct') { this._requestId = '';this._redemptionId = result.id; }
      this._action = '';this.reload();
    }, fail: res => {
      if (res.statusCode === 401 && this._visible && this._ctx === ctx && !wx.getStorageSync(require('../../config.js').storage.token)) ctx.token = '';
      if (!this.owns(ctx)) return;
      if (res.statusCode === 401 || res.statusCode === 403) { this.clear();this.setData({ state: 'expired', errorMessage: '访问已失效，请重新进入后核对原操作。' });return; }
      if (res.statusCode > 0 && res.statusCode < 500) {
        try { wx.removeStorageSync(this._scope); } catch (_) { this.setData({ busy: false, unknown: true, errorMessage: '请先核对原操作。' });return; }
        this._pending = null;this.setData({ busy: false, unknown: false, errorMessage: res.data && res.data.message || '本次未保存，请重新核对。' });
      } else this.setData({ busy: false, unknown: true, errorMessage: '保存结果待核对，请用原提交编号核对，勿重复登记。' });
    } });
  },
  refreshForm() {
    if (!this.owns(this._ctx) || this.data.busy || this._pending) return;
    const draft = { scope: this._scope, kind: this.data.formKind, form: { ...this.data.form }, linked: this.data.linked, activeId: this.data.activeRequest && this.data.activeRequest.id };
    this.reload();draft.ctx = this._ctx;this._resume = draft;
  },
  leaveForm() { if (this.data.busy) return;this._action = '';this._resume = null;this.reload(); },
  home() { if (this._member) this.goHome();else this.move('/pages/workbench/workbench', 'reLaunch'); }
});
