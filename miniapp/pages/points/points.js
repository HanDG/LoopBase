const config = require('../../config.js');
const request = require('../../utils/request.js');
const quantity = require('../../utils/point-number.js');
const fresh = () => ({ directPoints: '', indirectPoints: '', note: '', points: '', reason: '', direction: 'ADD', historicalOutstanding: false });
const kindLabel = { REWARD: '推荐奖励', ADD: '补加 Point', DEDUCT: '扣减 Point', SETTING: '查看权限变更', REDEEM: '实际兑现', REDEEM_CORRECT: '兑现数量更正' };

Page({
  data: { state: 'loading', view: 'account', tab: 'received', canWrite: false, canView: false,
    tenantName: '', patient: null, balance: '0', filter: '', items: [], hasMore: false, nextBeforeId: null,
    context: null, detail: null, result: null, form: fresh(), formKind: '', busy: false, unknown: false,
    errorMessage: '', successMessage: '', allowDentistViewPoints: false, settingDraft: false,
    previewBalance: null, originalEntryId: null, relationChanged: false },
  _generation: 0, _visible: false, _verifiedToken: '', _scope: '', _pending: null, _trail: [],
  onLoad(options) {
    this._trail = [];
    this._patientId = String(options.patientId || '') || null;
    this._initialEntryId = String(options.entryId || '') || null;
    this._noticeOrigin = quantity.valid(options.noticeId);
    this._settings = options.settings === '1';
    this._initialTab = options.tab === 'source' ? 'source' : 'received';
  },
  onShow() {
    this._visible = true;
    this._verifiedToken = '';
    const token = wx.getStorageSync(config.storage.token);
    const returnRoute = this._route();
    this.setData({ state: 'loading', canWrite: false, canView: false, patient: null, context: null,
      detail: null, result: null, items: [], form: fresh(), balance: '0', busy: false, errorMessage: '', tenantName: '', unknown: false });
    this._api(this._noticeOrigin ? '/api/clinic/notice-context' : '/api/me', 'GET', null, current => {
      if (this._noticeOrigin && (current.role !== 'OWNER' || !quantity.valid(current.actorId) || !quantity.valid(current.tenantId))) {
        this._denied('无法核对当前老板身份。');return;
      }
      const me = this._noticeOrigin ? { ...current, identityId: current.actorId, kind: 'TENANT', roleType: current.role } : current;
      if (me.kind !== 'TENANT' || !['OWNER', 'FRONTDESK'].includes(me.roleType)) {
        this.setData({ state: 'error', errorMessage: '请从诊所工作台进入。' }); return;
      }
      const scope = 'loopbase_point_pending_' + me.identityId + '_' + me.tenantId;
      const sameScope = scope === this._scope;
      this._scope = scope; this._verifiedToken = token;
      this._pending = wx.getStorageSync(scope) || null;
      if (!sameScope) { this._trail = []; this._entryId = null; this._rewardId = null; }
      this.setData({ tenantName: me.tenantName || '' });
      this._api('/api/clinic/point-settings', 'GET', null, capability => {
        this.setData({ canWrite: capability.canWrite, canView: capability.canViewPoints,
          allowDentistViewPoints: capability.allowDentistViewPoints });
        if (this._pending && capability.canWrite) {
          this._patientId = this._pending.patientId;
          this._settings = this._pending.view === 'settings';
          this._initialEntryId = null;
        }
        if (this._settings) { this.loadSettings(); return; }
        if (!capability.canViewPoints) { this._denied('老板尚未开放 Point 查看权限。'); return; }
        this._api('/api/clinic/patients/' + this._patientId, 'GET', null, patient => {
          this.setData({ patient, state: 'ready' });
          if (this._pending && capability.canWrite) { this.restorePending(); return; }
          if (this._initialEntryId) { const entryId = this._initialEntryId; this._initialEntryId = null; this.loadEntry(entryId); return; }
          if (sameScope && capability.canWrite && returnRoute.view === 'form' && this._draft) {
            const draft = this._draft;
            if (draft.formKind === 'ADJUSTMENT') {
              this._api('/api/clinic/patients/' + this._patientId + '/point', 'GET', null, summary => {
                this.setData({ ...draft, balance: summary.balance,
                  previewBalance: quantity.preview(summary.balance, draft.form.points, draft.form.direction === 'DEDUCT'), state: 'ready', busy: false });
              });
            } else this.setData({ ...draft, state: 'ready', busy: false });
            return;
          }
          if (sameScope && ['entry', 'reward'].includes(returnRoute.view)) { this._restoreRoute(returnRoute); return; }
          this.setData({ tab: sameScope ? returnRoute.tab : this._initialTab }); this.loadAccount();
        });
      });
    });
  },
  onHide() { this._draft = this.data.view === 'form' ? { view: 'form', form: { ...this.data.form }, formKind: this.data.formKind, context: this.data.context, originalEntryId: this.data.originalEntryId, previewBalance: this.data.previewBalance } : null; this._invalidate(); },
  onUnload() { this._invalidate(); },
  _invalidate() { this._visible = false; this._verifiedToken = ''; this._generation++; },
  _owns(gen, token) { return this._visible && this._generation === gen && wx.getStorageSync(config.storage.token) === token; },
  _scopeReady() { return this._visible && !!this._verifiedToken && this._verifiedToken === wx.getStorageSync(config.storage.token); },
  _api(path, method, data, success, failure) {
    if (path !== '/api/me' && path !== '/api/clinic/notice-context' && !this._scopeReady()) return;
    const gen = ++this._generation, token = wx.getStorageSync(config.storage.token);
    if (!token) { wx.reLaunch({ url: '/pages/index/index' }); return; }
    request({ url: path, method, data, isCurrent: () => this._owns(gen, token),
      success: value => { if (this._owns(gen, token)) success(value); },
      fail: res => {
        const current = this._owns(gen, token) || (this._visible && gen === this._generation && res.statusCode === 401 && !wx.getStorageSync(config.storage.token));
        if (!current) return;
        this.setData({ busy: false });
        if (res.statusCode === 401) { this._denied('登录已失效，请重新登录。'); wx.reLaunch({ url: '/pages/index/index' }); return; }
        if (failure) { failure(res); return; }
        if (res.statusCode === 403) { this._denied(res.data && res.data.message); return; }
        this.setData({ state: 'error', errorMessage: res.data && res.data.message || '暂时无法读取，请重试。' });
      }
    });
  },
  _denied(message) {
    this._generation++;
    this.setData({ state: 'error', canView: false, canWrite: false, patient: null, context: null,
      items: [], detail: null, result: null, form: fresh(), balance: '0', errorMessage: message || '当前没有查看权限。' });
  },
  _route() { return { view: this.data.view, tab: this.data.tab, filter: this.data.filter, entryId: this._entryId, rewardId: this._rewardId }; },
  _push() { if (this.data.view !== 'result') this._trail.push(this._route()); this._generation++; },
  _restoreRoute(route) {
    this.setData({ tab: route.tab || 'received', filter: route.filter || '', errorMessage: '' });
    if (route.view === 'entry') this.loadEntry(route.entryId);
    else if (route.view === 'reward') this.loadReward(route.rewardId);
    else this.loadAccount();
  },
  switchTab(e) {
    if (!this._scopeReady() || this.data.busy) return;
    this._generation++;
    this.setData({ tab: e.currentTarget.dataset.tab, items: [], hasMore: false, errorMessage: '' });this.loadAccount();
  },
  chooseFilter(e) { if (!this._scopeReady() || this.data.busy) return; this.setData({ filter: e.currentTarget.dataset.kind || '', items: [] }); this.loadAccount(); },
  loadAccount() {
    if (!this._scopeReady()) return;
    this._entryId = null; this._rewardId = null;
    this.setData({ view: 'account', state: 'ready', busy: true, detail: null, errorMessage: '' });
    if (this.data.tab === 'source') {
      this._api('/api/clinic/patients/' + this._patientId + '/reward-context', 'GET', null, context => {
        this.setData({ context }); this._loadItems(false);
      });
    } else this._api('/api/clinic/patients/' + this._patientId + '/point', 'GET', null, summary => {
      this.setData({ balance: summary.balance });this._loadItems(false);
    });
  },
  _decorate(item) {
    const operation = item.operation || item;
    return { ...item, kindLabel: kindLabel[item.kind] || 'Point 记录', recordedAt: operation.recordedAt,
      recordedRecipients: (item.kind === 'REWARD' ? item.entries || [] : []).map(entry => ({ id: entry.id,
        name: entry.level === 'DIRECT' ? operation.source.direct.name : operation.source.indirect.name,
        points: entry.delta, rewardName: entry.level === 'INDIRECT' ? '推荐带来的额外奖励' : '推荐奖励' })),
      actorLabel: (operation.actorRole === 'OWNER' ? '老板' : '诊所工作人员') + (operation.source && operation.source.actorPhoneTail ? ' · 尾号 ' + operation.source.actorPhoneTail : ''),
      rewardName: item.level === 'INDIRECT' ? '推荐带来的额外奖励' : '推荐奖励' };
  },
  _loadItems(more) {
    const isSource = this.data.tab === 'source';
    let path = '/api/clinic/patients/' + this._patientId + (isSource ? '/rewards' : '/point-entries');
    const args = [];
    if (more && this.data.nextBeforeId) args.push('beforeId=' + this.data.nextBeforeId);
    if (!isSource && this.data.filter) args.push('kind=' + this.data.filter);
    if (args.length) path += '?' + args.join('&');
    this._api(path, 'GET', null, page => this.setData({ items: (more ? this.data.items : []).concat(page.items.map(x => this._decorate(x))),
      hasMore: page.hasMore, nextBeforeId: page.nextBeforeId, busy: false, state: 'ready' }));
  },
  loadMore() { if (this._scopeReady() && !this.data.busy && this.data.hasMore) { this.setData({ busy: true });this._loadItems(true); } },
  openExchange(e) {
    if (!this._scopeReady() || this.data.busy || !this._patientId) return;
    wx.navigateTo({ url: '/pages/exchanges/exchanges?patientId=' + this._patientId + '&kind=redemptions' + (e.currentTarget.dataset.write && this.data.canWrite ? '&action=redeem' : '') });
  },
  startReward() {
    if (!this._scopeReady() || !this.data.canWrite || this.data.busy) return;
    if (this._pending) { this.restorePending();return; }
    this._push();
    this.setData({ busy: true });
    this._api('/api/clinic/patients/' + this._patientId + '/reward-context', 'GET', null, context => {
      this.setData({ view: 'form', formKind: 'REWARD', form: fresh(), context, unknown: false, busy: false, errorMessage: '', successMessage: '', relationChanged: false, result: null });
    });
  },
  recheckRelation() {
    if (!this._scopeReady() || this.data.busy || this._pending) return;
    this._api('/api/clinic/patients/' + this._patientId + '/reward-context', 'GET', null, context => {
      this.setData({ context, form: { ...this.data.form, directPoints: '', indirectPoints: '' }, relationChanged: false,
        errorMessage: '已带出最新关系，请核对领取人后重新填写本次 Point。' });
    });
  },
  startAdjustment(e) {
    if (!this._scopeReady() || !this.data.canWrite || this.data.busy) return;
    if (this._pending) { this.restorePending();return; }
    const data = e.currentTarget.dataset;
    const original = data.original ? String(data.original) : null;
    this._push();
    this.setData({ busy: true });
    this._api('/api/clinic/patients/' + this._patientId + '/point', 'GET', null, summary => {
      this.setData({ view: 'form', formKind: 'ADJUSTMENT', form: { ...fresh(), direction: data.direction || 'ADD',
        historicalOutstanding: !!data.historical },
        originalEntryId: original, balance: summary.balance, previewBalance: null, unknown: false, busy: false, errorMessage: '', successMessage: '', result: null });
    });
  },
  onField(e) {
    if (!this._scopeReady() || this.data.busy || this.data.unknown) return;
    const key = e.currentTarget.dataset.field;
    if (!Object.prototype.hasOwnProperty.call(this.data.form, key)) return;
    const form = { ...this.data.form, [key]: e.detail.value };
    this.setData({ form, errorMessage: '', previewBalance: quantity.preview(this.data.balance, form.points, form.direction === 'DEDUCT') });
  },
  togglePermission(e) { if (this._scopeReady() && this.data.canWrite && !this.data.busy && !this.data.unknown) this.setData({ settingDraft: !!e.detail.value }); },
  _operationId() { return Date.now().toString(36) + '_' + Math.random().toString(36).slice(2) + '_' + Math.random().toString(36).slice(2); },
  submit() {
    if (!this._scopeReady() || !this.data.canWrite || this.data.busy) return;
    if (!this._pending) {
      const f = this.data.form, payload = { operationId: this._operationId() };
      let path, method = 'POST';
      if (this.data.view === 'settings') {
        payload.allowDentistViewPoints = this.data.settingDraft;path = '/api/clinic/point-settings';method = 'PUT';
      } else if (this.data.formKind === 'REWARD') {
        const c = this.data.context;
        if (!c || this.data.relationChanged || (!f.directPoints && !f.indirectPoints) ||
            (f.directPoints && (!c.direct || !quantity.valid(f.directPoints))) || (f.indirectPoints && (!c.indirect || !quantity.valid(f.indirectPoints)))) {
          this.setData({ errorMessage: '请核对推荐人，至少填写一项正整数 Point，不接受小数或零。' });return;
        }
        Object.assign(payload, { consumerPatientId: this._patientId, expectedDirectPatientId: c.direct ? c.direct.id : null,
          expectedIndirectPatientId: c.indirect ? c.indirect.id : null, note: f.note });
        if (f.directPoints) payload.directPoints = f.directPoints;
        if (f.indirectPoints) payload.indirectPoints = f.indirectPoints;
        path = '/api/clinic/rewards';
      } else {
        if (!quantity.valid(f.points) || !f.reason.trim()) { this.setData({ errorMessage: '请填写正整数 Point 和调整原因。' });return; }
        Object.assign(payload, { direction: f.direction, points: f.points, reason: f.reason.trim(), historicalOutstanding: f.historicalOutstanding });
        if (this.data.originalEntryId) payload.originalRewardEntryId = this.data.originalEntryId;
        path = '/api/clinic/patients/' + this._patientId + '/point-adjustments';
      }
      const pending = { path, method, payload, patientId: this._patientId, formKind: this.data.formKind, view: this.data.view,
        form: { ...f }, context: this.data.context, balance: this.data.balance, originalEntryId: this.data.originalEntryId,
        settingDraft: this.data.settingDraft };
      try { wx.setStorageSync(this._scope, pending); }
      catch (e) { this.setData({ errorMessage: '无法保留本次提交，请检查设备存储；尚未发送。' });return; }
      this._pending = pending;
    }
    const pending = this._pending;
    this.setData({ busy: true, errorMessage: '', successMessage: '' });
    this._api(pending.path, pending.method, pending.payload, saved => {
      this._clearPending();this._draft = null;
      if (saved.kind === 'SETTING') { this.setData({ unknown: false, successMessage: '查看权限已保存。' }); this.loadSettings();return; }
      const result = this._decorate(saved);
      result.entries = saved.entries.map(x => ({ ...x, name: saved.kind === 'REWARD'
        ? (x.level === 'DIRECT' ? saved.source.direct.name : saved.source.indirect.name) : saved.source.patient.name }));
      this.setData({ view: 'result', state: 'ready', result, busy: false, unknown: false, errorMessage: '', successMessage: 'Point 已登记。' });
    }, res => {
      const unknown = res.statusCode === 0 || res.statusCode >= 500 || res.statusCode === 403;
      if (!unknown) this._clearPending();
      if (res.statusCode === 403) { this._denied(res.data && res.data.message);return; }
      this.setData({ unknown, busy: false, relationChanged: res.data && res.data.error === 'point_relation_changed',
        errorMessage: unknown ? '保存结果尚未确认，请核对上次结果，不要另记一笔。' : res.data && res.data.message || '保存失败，请核对输入。' });
    });
  },
  _clearPending() { try { wx.removeStorageSync(this._scope); } catch (e) { /* Replaying a retained operation remains safe. */ } this._pending = null; },
  restorePending() {
    if (!this._scopeReady() || !this.data.canWrite || !this._pending) return;
    const p = this._pending;this._patientId = p.patientId;
    this.setData({ view: p.view, formKind: p.formKind, form: p.form, context: p.context, balance: p.balance,
      originalEntryId: p.originalEntryId, settingDraft: p.settingDraft, unknown: true, busy: false,
      errorMessage: '上次提交结果尚未核对，请先核对原提交。' });
  },
  openItem(e) { if (!this._scopeReady() || this.data.busy) return;this._push(); if (this.data.tab === 'source') this.loadReward(String(e.currentTarget.dataset.id));else this.loadEntry(String(e.currentTarget.dataset.id)); },
  loadReward(id) {
    if (!this._scopeReady() || !this.data.canView) return;
    this._rewardId = id;this.setData({ view: 'reward', state: 'loading', detail: null });
    this._api('/api/clinic/rewards/' + id, 'GET', null, detail => this.setData({ detail: this._decorate(detail), view: 'reward', state: 'ready', busy: false }));
  },
  loadEntry(id) {
    if (!this._scopeReady() || !this.data.canView) return;
    this._entryId = id;this.setData({ view: 'entry', state: 'loading', detail: null });
    this._api('/api/clinic/point-entries/' + id, 'GET', null, raw => {
      if (String(raw.patientId) !== String(this._patientId) || (typeof raw.patientId === 'number' && !Number.isSafeInteger(raw.patientId))) {
        this.setData({ state: 'error', detail: null, busy: false, errorMessage: '这笔记录与当前客户不一致，请返回后重新打开。' });return;
      }
      const detail = this._decorate(raw);detail.operation = raw.operation;
      detail.adjustments = raw.adjustments.map(x => this._decorate(x));
      this.setData({ detail, view: 'entry', state: 'ready', busy: false });
    });
  },
  openOriginal() { if (this._scopeReady() && this.data.detail && this.data.detail.originalRewardEntryId) { this._push();this.loadEntry(this.data.detail.originalRewardEntryId); } },
  openAdjustment(e) { if (!this._scopeReady()) return;this._push();this.loadEntry(String(e.currentTarget.dataset.id)); },
  openRedemption() {
    if (!this._scopeReady() || this.data.busy || !this.data.detail) return;
    const id = this.data.detail.operation.redemptionId;
    if (quantity.valid(id)) wx.navigateTo({ url: '/pages/exchanges/exchanges?redemptionId=' + id });
  },
  viewSaved() {
    if (!this._scopeReady() || !this.data.result) return;
    this._push();if (this.data.result.kind === 'REWARD') this.loadReward(this.data.result.id);
    else this.loadEntry(this.data.result.entries[0].id);
  },
  openRecipient(e) {
    if (!this._scopeReady() || !this.data.canView) return;
    const target = e.currentTarget.dataset;
    wx.navigateTo({ url: '/pages/points/points?patientId=' + target.patient + (target.entry ? '&entryId=' + target.entry : '') });
  },
  loadSettings() {
    if (!this.data.canWrite) { this._denied('仅老板可修改查看权限。');return; }
    this._api('/api/clinic/point-settings?includeHistory=true', 'GET', null, settings => {
      this.setData({ state: 'ready', view: 'settings', busy: false, settingDraft: settings.allowDentistViewPoints,
        allowDentistViewPoints: settings.allowDentistViewPoints, items: settings.history.items.map(x => this._decorate(x)),
        hasMore: settings.history.hasMore, nextBeforeId: settings.history.nextBeforeId });
      if (this._pending) this.restorePending();
    });
  },
  moreSettings() {
    if (!this.data.hasMore || this.data.busy) return;
    this.setData({ busy: true });
    this._api('/api/clinic/point-settings?includeHistory=true&beforeId=' + this.data.nextBeforeId, 'GET', null, settings => {
      this.setData({ items: this.data.items.concat(settings.history.items.map(x => this._decorate(x))), hasMore: settings.history.hasMore,
        nextBeforeId: settings.history.nextBeforeId, busy: false });
    });
  },
  goBack() {
    if (this.data.busy) return;
    this._generation++;this._draft = null;
    this.setData({ errorMessage: '', successMessage: '' });
    if (this._trail.length && this._scopeReady()) { this._restoreRoute(this._trail.pop());return; }
    this._invalidate();
    if (getCurrentPages().length > 1) wx.navigateBack();else wx.reLaunch({ url: '/pages/workbench/workbench' });
  },
  retry() { this.onShow(); }
});
