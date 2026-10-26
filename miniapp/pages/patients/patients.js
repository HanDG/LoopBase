const config = require('../../config.js');
const request = require('../../utils/request.js');
const emptyForm = () => ({ name: '', phone: '', note: '', contactDate: '', referrerId: null,
  referralDate: '', historical: false, reason: '', dateSpecified: false });
const roles = { OWNER: '老板', FRONTDESK: '牙医', MEMBER: '客户本人' };

Page({
  data: { state: 'loading', view: 'list', tab: 'overview', query: '', patients: [], patient: null,
    history: [], form: emptyForm(), mode: 'create', busy: false, unknown: false,
    errorMessage: '', successMessage: '', coverageText: '', hasMore: false,
    referrerQuery: '', referrerOptions: [{ id: null, label: '暂不登记推荐人' }], referrerIndex: 0,
    existingId: null, tenantName: '', actorLabel: '', isOwner: false, memberAccess: null,
    accessEditing: false, accessAction: '', accessReason: '', accessUnknown: false },
  _generation: 0,
  _visible: false,
  _scope: '',
  _verifiedToken: '',
  _pending: null,

  onLoad(options) { this._startNew = options && options.action === 'new'; },
  onShow() {
    this._visible = true;
    this._verifiedToken = '';
    const token = wx.getStorageSync(config.storage.token);
    this.setData({ state: 'loading', busy: false, errorMessage: '', patients: [], patient: null,
      history: [], tenantName: '', actorLabel: '', isOwner: false, memberAccess: null, accessReason: '', accessEditing: false, accessUnknown: false });
    this._api('/api/me', 'GET', null, me => {
      if (me.kind !== 'TENANT' || !['OWNER', 'FRONTDESK'].includes(me.roleType) || !me.identityId) {
        this.setData({ state: 'error', errorMessage: '请从诊所工作台进入客户资料。' }); return;
      }
      const scope = 'loopbase_patient_pending_' + me.identityId + '_' + me.tenantId;
      const same = scope === this._scope;
      this._scope = scope;
      this._verifiedToken = token;
      this.setData({ state: 'ready', tenantName: me.tenantName, actorLabel: roles[me.roleType], isOwner: me.roleType === 'OWNER' });
      this._accessPending = me.roleType === 'OWNER' ? wx.getStorageSync(scope + '_member_access') || null : null;
      this._pending = wx.getStorageSync(scope) || null;
      if (this._pending) { this._restorePending(); return; }
      if (this._accessPending) { this.loadDetail(this._accessPending.patientId); return; }
      if (same && this.data.view === 'form') return;
      if (same && this._patientId && this.data.view === 'detail') { this.loadDetail(this._patientId, this.data.tab); return; }
      if (this._startNew) { this._startNew = false; this.startNew(); }
      else { this.setData({ view: 'list' }); this.loadList(); }
    });
  },
  onHide() { this._invalidate(); },
  onUnload() { this._invalidate(); },
  _invalidate() { this._visible = false; this._verifiedToken = ''; this._generation++; this.setData({ memberAccess: null, accessReason: '', accessEditing: false }); },
  _hasScope() { return this._visible && !!this._verifiedToken && this._verifiedToken === wx.getStorageSync(config.storage.token); },
  _owns(gen, token) { return this._visible && gen === this._generation && wx.getStorageSync(config.storage.token) === token; },
  _api(path, method, data, success, failure) {
    if (path !== '/api/me' && !this._hasScope()) return;
    const gen = ++this._generation, token = wx.getStorageSync(config.storage.token);
    if (!token) { wx.reLaunch({ url: '/pages/index/index' }); return; }
    request({ url: path, method, data, isCurrent: () => this._owns(gen, token),
      success: value => { if (this._owns(gen, token)) success(value); },
      fail: res => {
        const current = this._owns(gen, token) || (this._visible && gen === this._generation &&
          res.statusCode === 401 && !wx.getStorageSync(config.storage.token));
        if (!current) return;
        this.setData({ busy: false });
        if (res.statusCode === 401) { wx.reLaunch({ url: '/pages/index/index' }); return; }
        if (failure) failure(res);
        else this.setData({ state: 'error', errorMessage: res.data && res.data.message || '暂时无法读取，请重试。' });
      }
    });
  },
  onQuery(e) { this.setData({ query: e.detail.value }); },
  loadList() {
    if (!this._hasScope()) return;
    this.setData({ errorMessage: '', busy: true });
    this._api('/api/clinic/patients?query=' + encodeURIComponent(this.data.query.trim()), 'GET', null, data => {
      this.setData({ state: 'ready', view: 'list', patients: data.patients, coverageText: data.coverageText,
        hasMore: data.hasMore, busy: false });
    });
  },
  openPatient(e) { this.loadDetail(String(e.currentTarget.dataset.id)); },
  openExisting() { if (this.data.existingId) this.loadDetail(this.data.existingId); },
  openPoints(e) {
    if (!this._hasScope() || this.data.busy || !this._patientId) return;
    wx.navigateTo({ url: '/pages/points/points?patientId=' + this._patientId + (e.currentTarget.dataset.source ? '&tab=source' : '') });
  },
  openPlans() { if(!this._hasScope()||this.data.busy||!this._patientId)return;const id=this._patientId;this._invalidate();wx.navigateTo({url:'/pages/visit-plans/visit-plans?patientId='+id}); },
  openVisits() {
    if (!this._hasScope() || this.data.busy || !this._patientId) return;
    const id = this._patientId;this._invalidate();wx.navigateTo({ url: '/pages/appointments/appointments?patientId=' + id });
  },
  loadDetail(id, tab = 'overview') {
    if (!this._hasScope()) return;
    this._patientId = id;
    this.setData({ view: 'detail', state: 'loading', patient: null, form: emptyForm(),
      unknown: false, busy: true, errorMessage: '', existingId: null, memberAccess: null, accessEditing: false, accessReason: '', accessUnknown: false });
    this._api('/api/clinic/patients/' + id, 'GET', null, p => {
      p.createdRoleLabel = roles[p.createdRole] || '登记人未补录';
      this.setData({ state: 'ready', view: 'detail', patient: p, tab, history: [], busy: false });
      if (this._accessPending && this._accessPending.patientId === id) { this.setData({ tab: 'access' }); this.loadAccess(); }
    });
  },
  switchTab(e) {
    if (!this._hasScope()) return;
    const tab = e.currentTarget.dataset.tab;
    this.setData({ tab, errorMessage: '', busy: false });
    if (tab === 'access') { this.loadAccess(); return; }
    if (tab !== 'history') { this._generation++; return; }
    this._api('/api/clinic/patients/' + this._patientId + '/history', 'GET', null, rows => {
      this.setData({ history: rows.map(row => ({ ...row, actorPhoneTail: (row.actorPhone || '').slice(-4), actorLabel: roles[row.actorRole] || '诊所工作人员',
        actionLabel: { REGISTER: row.actorRole === 'MEMBER' ? '本人建立资料' : '接待登记', REFERRAL: '推荐关系修改', CONTACT: '联系情况登记', ACCESS_REVOKE: '停止本人访问', ACCESS_RESTORE: '恢复本人访问' }[row.action],
        beforeRef: row.before && row.before.referrerName || '未登记', afterRef: row.after.referrerName || '未登记' })) });
    });
  },
  loadAccess() {
    if (!this._hasScope() || !this.data.isOwner || !this._patientId) return;
    this.setData({ busy: true, memberAccess: null });
    this._api('/api/clinic/patients/' + this._patientId + '/member-access', 'GET', null, access => {
      const p = this._accessPending && this._accessPending.patientId === this._patientId ? this._accessPending : null;
      this.setData({ busy: false, memberAccess: access, accessEditing: !!p, accessUnknown: !!p,
        accessAction: p ? p.payload.action : '', accessReason: p ? p.payload.reason : '',
        errorMessage: p ? '上次访问管理结果尚未核对，请核对原提交。' : '' });
    });
  },
  startAccess() {
    if (!this._hasScope() || !this.data.isOwner || this.data.busy || !this.data.memberAccess) return;
    if (this._accessPending && this._accessPending.patientId !== this._patientId) { this.loadDetail(this._accessPending.patientId); return; }
    this.setData({ accessEditing: true, accessAction: this.data.memberAccess.status === 'ACTIVE' ? 'REVOKE' : 'RESTORE', accessReason: '', errorMessage: '' });
  },
  onAccessReason(e) { if (!this.data.busy && !this.data.accessUnknown) this.setData({ accessReason: e.detail.value, errorMessage: '' }); },
  cancelAccess() {
    this._generation++;
    this.setData({ busy: false, accessEditing: false, errorMessage: this._accessPending ? '保留上次提交，稍后可重新核对。' : '' });
  },
  saveAccess() {
    if (!this._hasScope() || !this.data.isOwner || this.data.busy || !this.data.accessEditing) return;
    if (this._accessPending && this._accessPending.patientId !== this._patientId) { this.loadDetail(this._accessPending.patientId); return; }
    const reason = this.data.accessReason.trim();
    if (!reason || reason.length > 500) { this.setData({ errorMessage: '请填写 1–500 字的处理原因。' }); return; }
    const gen = this._generation, token = this._verifiedToken, patientId = this._patientId;
    const action = this._accessPending ? this._accessPending.payload.action : this.data.accessAction;
    this.setData({ busy: true });
    wx.showModal({ title: action === 'REVOKE' ? '停止本人访问？' : '恢复本人访问？',
      content: '仅调整客户本人入口，资料、奖励及工作人员身份仍保留。',
      success: result => {
        if (!this._owns(gen, token) || patientId !== this._patientId) return;
        if (!result.confirm) { this.setData({ busy: false }); return; }
        if (!this._accessPending) {
          const payload = { operationId: Date.now().toString(36) + '_' + Math.random().toString(36).slice(2), action, reason };
          const pending = { patientId, payload };
          try { wx.setStorageSync(this._scope + '_member_access', pending); }
          catch (e) { this.setData({ busy: false, errorMessage: '无法保留本次提交，尚未发送。请检查存储。' }); return; }
          this._accessPending = pending;
        }
        this._api('/api/clinic/patients/' + patientId + '/member-access', 'POST', this._accessPending.payload, access => {
          try { wx.removeStorageSync(this._scope + '_member_access'); } catch (e) { /* Same operation is safe to reconcile again. */ }
          this._accessPending = null;
          this.setData({ memberAccess: access, busy: false, accessEditing: false, accessReason: '', accessUnknown: false, errorMessage: '', successMessage: '本人访问状态已保存。' });
        }, res => {
          const unknown = res.statusCode === 0 || res.statusCode >= 500 || res.statusCode === 403;
          if (!unknown) { wx.removeStorageSync(this._scope + '_member_access'); this._accessPending = null; }
          this.setData({ busy: false, accessUnknown: unknown, errorMessage: unknown ? '处理结果尚未确认，请核对原提交。' : res.data && res.data.message || '未保存，请核对后重试。' });
        });
      },
      fail: () => { if (this._owns(gen, token)) this.setData({ busy: false, errorMessage: '确认未完成，尚未发送。' }); }
    });
  },
  startNew() {
    if (!this._hasScope()) return;
    if (this._pending) { this._restorePending(); return; }
    this._generation++;
    this._patientId = null;
    this.setData({ view: 'form', mode: 'create', form: emptyForm(), unknown: false, busy: false,
      referrerOptions: [{ id: null, label: '暂不登记推荐人' }], referrerIndex: 0, referrerQuery: '',
      errorMessage: '', successMessage: '', existingId: null });
  },
  editReferral() { this._edit('referral'); },
  editContact() { this._edit('contact'); },
  _edit(mode) {
    if (!this._hasScope()) return;
    if (this._pending) { this._restorePending(); return; }
    this._generation++;
    const p = this.data.patient;
    const options = [{ id: null, label: '暂不登记推荐人' }];
    if (p.referrerId) options.push({ id: p.referrerId, label: p.referrerName + ' · 尾号 ' + p.referrerPhoneTail });
    this.setData({ view: 'form', mode, form: { ...emptyForm(), note: p.note || '', contactDate: p.contactDate || '',
      referrerId: p.referrerId, referralDate: p.referralDate || '', historical: p.historical },
      referrerOptions: options, referrerIndex: options.length - 1, referrerQuery: '', unknown: false,
      errorMessage: '', successMessage: '', busy: false });
  },
  onField(e) {
    if (!this._hasScope() || this.data.busy || this.data.unknown) return;
    const key = e.currentTarget.dataset.field;
    if (!Object.prototype.hasOwnProperty.call(this.data.form, key)) return;
    const form = { ...this.data.form, [key]: e.detail.value };
    if (key === 'referralDate') form.dateSpecified = true;
    this.setData({ form, errorMessage: '', existingId: null });
  },
  onHistorical(e) { if (this._hasScope() && !this.data.busy && !this.data.unknown) this.setData({ form: { ...this.data.form, historical: !!e.detail.value } }); },
  onReferrerQuery(e) { this.setData({ referrerQuery: e.detail.value }); },
  findReferrer() {
    if (!this._hasScope() || this.data.busy || this.data.unknown) return;
    this._api('/api/clinic/patients?query=' + encodeURIComponent(this.data.referrerQuery.trim()), 'GET', null, data => {
      const options = [{ id: null, label: '暂不登记推荐人' }].concat(data.patients.filter(p => p.id !== this._patientId)
        .map(p => ({ id: p.id, label: p.name + ' · 尾号 ' + p.phone.slice(-4) })));
      const selected = this.data.form.referrerId;
      if (selected && !options.some(p => p.id === selected)) options.push(this.data.referrerOptions[this.data.referrerIndex]);
      this.setData({ referrerOptions: options, referrerIndex: Math.max(0, options.findIndex(p => p.id === selected)),
        errorMessage: data.hasMore ? '结果较多，请输入更完整的姓名或手机号。' : '' });
    }, res => this.setData({ errorMessage: res.data && res.data.message || '推荐人查找失败，请重试。' }));
  },
  chooseReferrer(e) {
    if (!this._hasScope() || this.data.busy || this.data.unknown) return;
    const index = Number(e.detail.value), option = this.data.referrerOptions[index];
    const form = { ...this.data.form, referrerId: option.id };
    if (option.id === null) Object.assign(form, { referralDate: '', dateSpecified: true });
    this.setData({ referrerIndex: index, form });
  },
  submit() {
    if (!this._hasScope() || this.data.busy) return;
    if (!this._pending) {
      const f = this.data.form, mode = this.data.mode;
      if (mode === 'create' && (!f.name.trim() || !/^[0-9]{6,20}$/.test(f.phone.trim()))) {
        this.setData({ errorMessage: '请填写姓名及正确的手机号。' }); return;
      }
      const payload = { operationId: Date.now().toString(36) + '_' + Math.random().toString(36).slice(2) + '_' + Math.random().toString(36).slice(2) };
      if (mode === 'create') Object.assign(payload, { name: f.name.trim(), phone: f.phone.trim() });
      if (mode !== 'contact') {
        Object.assign(payload, { referrerId: f.referrerId, historical: f.historical });
        if (f.dateSpecified || f.referralDate) payload.referralDate = f.referralDate || null;
        if (mode === 'referral') payload.reason = f.reason;
      }
      if (mode !== 'referral') Object.assign(payload, { note: f.note, contactDate: f.contactDate || null });
      const path = '/api/clinic/patients' + (mode === 'create' ? '' : '/' + this._patientId + (mode === 'referral' ? '/referrer' : '/contact'));
      const pending = { path, method: mode === 'create' ? 'POST' : 'PUT', payload, form: f,
        mode, patientId: this._patientId || null, options: this.data.referrerOptions, index: this.data.referrerIndex };
      try { wx.setStorageSync(this._scope, pending); }
      catch (e) { this.setData({ errorMessage: '未能保留这次提交，请检查设备存储后重试；尚未发送。' }); return; }
      this._pending = pending;
    }
    const pending = this._pending;
    this.setData({ busy: true, errorMessage: '', existingId: null });
    this._api(pending.path, pending.method, pending.payload, saved => {
      this._clearPending();
      this.setData({ unknown: false, busy: false, successMessage: saved.reused ? '已打开已有资料，没有重复建档。' : '资料已保存。' });
      this.loadDetail(saved.id);
    }, res => {
      const unknown = res.statusCode === 0 || res.statusCode >= 500 || res.statusCode === 403;
      if (!unknown) this._clearPending();
      this.setData({ unknown, busy: false, existingId: res.data && res.data.patientId || null,
        errorMessage: unknown ? '保存结果尚未确认。请核对上次结果，不要另建一份资料。' : res.data && res.data.message || '保存失败，请核对填写内容。' });
    });
  },
  _clearPending() { try { wx.removeStorageSync(this._scope); } catch (e) { /* Kept operation remains safe to replay. */ } this._pending = null; },
  _restorePending() {
    if (!this._hasScope()) return;
    const p = this._pending;
    this._patientId = p.patientId;
    this.setData({ view: 'form', mode: p.mode, form: p.form, referrerOptions: p.options, referrerIndex: p.index,
      unknown: true, busy: false, errorMessage: '上次保存结果尚未核对，请先核对结果。' });
  },
  goBack() {
    if (!this._hasScope()) {
      this._invalidate(); wx.reLaunch({ url: '/pages/workbench/workbench' }); return;
    }
    if (this.data.busy) return;
    this._generation++;
    if (this.data.view === 'list') {
      if (getCurrentPages().length > 1) wx.navigateBack();
      else wx.reLaunch({ url: '/pages/workbench/workbench' });
      return;
    }
    if (this.data.view === 'form' && this.data.mode !== 'create' && !this._pending) { this.loadDetail(this._patientId); return; }
    this.setData({ view: 'list', errorMessage: '', successMessage: '' }); this.loadList();
  },
  retry() {
    if (!this._hasScope()) this.onShow();
    else if (this._pending) this.submit();
    else if (this.data.view === 'detail') this.loadDetail(this._patientId);
    else this.onShow();
  }
});
