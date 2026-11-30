const read = require('../../utils/member-read.js');
const request = require('../../utils/request.js');
const config = require('../../config.js');
const valid = value => typeof value === 'string' && /^[1-9][0-9]{0,18}$/.test(value);
const labels = { BOOKED: '待来诊', CANCELLED: '已取消', ARRIVED: '已到诊', NO_SHOW: '未到诊' };
const actions = { BOOK: '登记预约', RESCHEDULE: '沟通后改约', CANCEL: '取消预约', ARRIVE: '记录到诊', NO_SHOW: '标记未到诊' };
const reminderLabels = { NOT_SCHEDULED:'无待发24小时提醒（不足24小时不补发）', WAITING:'等待提醒时间', EMITTED:'提醒消息已生成', SUPERSEDED:'旧提醒已停止', SKIPPED:'预约时间已过，未补发提醒' };
const empty = () => ({ date: '', time: '09:00', durationMinutes: '30', actualDate: '', note: '', consent: false });
Page({
  ...read,
  data: { selectedPerson:null,state: 'loading', busy: false, member: true, view: 'list', filter: 'BOOKED', date: '', query: '', patients: [], patient: null,
    scope: null, opening: null, openingDraft: null, days: ['周一','周二','周三','周四','周五','周六','周日'], items: [], detail: null,
    form: empty(), formKind: '', unknown: false, errorMessage: '', successMessage: '', history: [], historyExpanded: false, hasMore: false },
  onLoad(options) {
    options = options || {};this.init(options);this._member = options.member === '1';this._id = valid(options.id) ? options.id : '';
    this._patient = valid(options.patientId) ? options.patientId : '';this._plan = valid(options.planId) ? options.planId : '';this._scope = '';this._pending = null;this._loadedPages = 1;this._scroll = 0;
    this._view = options.opening === '1' ? 'opening' : this._id ? 'detail' : options.action === 'book' ? this._patient || this._member ? 'form' : 'choose' : 'list';
    this.setData({ member: this._member, view: this._view, patientScope: !!this._patient, formKind: this._view === 'form' ? 'book' : '' });
  },
  clear() { read.clear.call(this);this.setData({ selectedPerson:null,scope: null, opening: null, patient: null, patients: [], history: [], unknown: false }); },
  onShow() { this._visible = true;this._navigating = false;this.reload(true); },
  onPageScroll(e) { this._scroll = e.scrollTop; },
  base() { return this._member ? '/api/member' : '/api/clinic'; },
  suffixFor(extra = {}) { const args = { member: this._member ? '1' : '0', ...extra };if (this._scene) args.scene = this._scene;return '?' + Object.keys(args).map(k => k + '=' + encodeURIComponent(args[k])).join('&'); },
  display(row) { return { ...row, visitLabel:row.planId?'计划来诊':'单次来诊', reminderText:row.reminder?(row.reminder.noticeState==='SUPERSEDED'?'旧提醒已停止':reminderLabels[row.reminder.state]||''):'', statusText: labels[row.state] || '', when: row.date + ' ' + row.time }; },
  reload(restore = false) {
    const pages = restore === true ? this._loadedPages : 1;const ctx = this.begin();if (!ctx) return;
    this.get(ctx, this.base() + '/appointment-context', scope => {
      if (!valid(scope.actorId) || !valid(scope.tenantId) || (this._member ? scope.role !== 'MEMBER' || !valid(scope.patientId) : !['OWNER','FRONTDESK'].includes(scope.role))) { this.setData({ state: 'expired', busy: false, errorMessage: '无法核对当前访问身份。' });return; }
      if(this._member)this.get(ctx,'/api/member/me',me=>{
        if(me.patientId!==scope.patientId){this.stop();this.clear();this.setData({state:'expired',busy:false,errorMessage:'就诊人已变化，请回首页重新选择。'});return;}
        this.setData({selectedPerson:{name:me.name,proxy:!!me.proxy}});
      });
      const key = (this._member?'appointment-pending-v2:':'appointment-pending:') + scope.actorId + ':' + scope.tenantId + ':' + scope.role + (this._member?':'+scope.patientId:'');
      if (this._scope && this._scope !== key) { this._id = '';this._patient = '';this._plan = '';this._view = 'list';this._loadedPages = 1;this._scroll = 0;this.setData({ form: empty(), openingDraft: null, formKind: '', date: scope.today, successMessage: '', patientScope: false }); }
      try{this._legacyBlocked=this._member&&!!wx.getStorageSync('appointment-pending:'+scope.actorId+':'+scope.tenantId+':MEMBER');}catch(e){this.setData({state:'error',busy:false,errorMessage:'无法核对原预约提交，请检查本地存储后重试。'});return;}this.setData({legacyWarning:this._legacyBlocked?'旧版本有预约提交待核对，请联系诊所核对原操作；可以查看已有安排。':''});
      this._scope = key;this.setData({ scope, date: this.data.date || scope.today });
      try { this._pending = wx.getStorageSync(key) || null; } catch (_) { this.setData({ state: 'error', busy: false, errorMessage: '无法读取上次提交，请重试。' });return; }
      if (this._pending) {
        const p = this._pending;
        if (p.scope !== key || !p.body || typeof p.body.operationId !== 'string' || !['book','reschedule','cancel','arrive','no-show','opening'].includes(p.action) || (p.id && !valid(p.id)) || (p.patient && !valid(p.patient))) { this.setData({ state: 'error', busy: false, errorMessage: '上次提交无法核对，请联系诊所。' });return; }
        this._id = p.id || '';this._patient = p.patient || '';this._plan=p.body.planId||'';this._view = p.action === 'opening' ? 'opening' : 'form';
        this.setData({ view: this._view, formKind: p.action, unknown: true, form: { ...empty(), ...(p.form || {}) } });
      }
      this.get(ctx, this.base() + '/opening', opening => {
        this.setData({ opening });
        if (this._view === 'opening') {
          if (this._member) { this.setData({ state: 'expired', busy: false, errorMessage: '请从诊所入口维护开放范围。' });return; }
          if (!this.data.openingDraft) this.setData({ openingDraft: { weekly: opening.weekly, closedText: opening.closedDates.join('，'), durationMinutes: opening.durationMinutes } });
          this.finishRead(ctx);this.loadAffected(ctx);return;
        }
        if (this._id) { this.loadDetail(ctx);return; }
        if (this._view === 'form') { this.prepareBook(ctx);return; }
        if (this._view === 'choose') { this.chooseRead(ctx);return; }
        this.loadList(ctx, pages);
      });
    });
  },
  finishRead(ctx) {
    if (!this.owns(ctx)) return;
    this.setData({ state: 'ready', busy: false, view: this._view, unknown: !!this._pending, ...(this._pending ? { errorMessage: '上次操作结果待核对，请使用原提交编号。' } : {}) });
  },
  prepareBook(ctx) {
    if (this._pending) { this.finishRead(ctx);return; }
    const finish = () => {
      const ready = plan => { const f=this.data.form;this.setData({plan:plan||null,formKind:'book',form:{...f,date:f.date||this.data.scope.today,durationMinutes:plan?plan.current.durationMinutes:f.durationMinutes==='30'?this.data.opening.durationMinutes:f.durationMinutes}});this.finishRead(ctx); };
      if(!this._plan){ready(null);return;}
      this.get(ctx,this.base()+'/plans/'+this._plan,p=>{const current=p.steps.find(s=>s.id===p.currentStepId);if(!current||p.bookedAppointment){this.setData({state:'error',busy:false,errorMessage:'这个计划已完成或已有待来诊预约，请返回计划核对。'});return;}ready({...p,current});});
    };
    if (this._member) finish();else if (this._patient) this.get(ctx, '/api/clinic/patients/' + this._patient, p => { this.setData({ patient: { id: p.id, name: p.name } });finish(); });
    else { this._view = 'choose';this.chooseRead(ctx); }
  },
  loadDetail(ctx, beforeId = null) {
    this.get(ctx, this.base() + '/appointments/' + this._id + (beforeId ? '?beforeId=' + beforeId : ''), row => {
      const history = row.history.map(h => ({ ...h, label: actions[h.action], actorRoleLabel: { OWNER: '老板', FRONTDESK: '牙医', MEMBER: '客户本人' }[h.actorRole] || '诊所', at: h.recordedAt.replace('T', ' ').slice(0, 16) }));
      if (!this._member && valid(row.patientId)) { this._patient = row.patientId;this.setData({ patient: { id: row.patientId, name: row.patientName }, patientScope: true }); }
      this.setData({ detail: this.display(row), history: beforeId ? this.data.history.concat(history) : history });this.finishRead(ctx);
    });
  },
  loadList(ctx, pages = 1, cursor = null, previous = []) {
    let path = this.base() + '/appointments?filter=' + this.data.filter;
    if (!this._member) path += this._patient ? '&patientId=' + this._patient : '&date=' + this.data.date;
    if (cursor) path += '&cursor=' + encodeURIComponent(cursor);
    this.get(ctx, path, result => {
      this._loadedPages = previous.length ? this._loadedPages + 1 : 1;
      const items = previous.concat(result.items.map(row => this.display(row)));
      this.setData({ items, hasMore: result.hasMore, nextCursor: result.nextCursor });
      if (pages > 1 && result.hasMore) { this.loadList(ctx, pages - 1, result.nextCursor, items);return; }
      this.finishRead(ctx);if (this.owns(ctx) && this._scroll) wx.pageScrollTo({ scrollTop: this._scroll });
    });
  },
  loadAffected(ctx, cursor = null) { this.get(ctx, '/api/clinic/appointments?affected=1' + (cursor ? '&cursor=' + encodeURIComponent(cursor) : ''), value => { this.setData({ affected: (cursor ? this.data.affected : []).concat(value.items.map(row => this.display(row))), affectedMore: value.hasMore, affectedCursor: value.nextCursor });this.finishRead(ctx); }); },
  moreAffected() { if (!this.data.busy && this.owns(this._ctx) && this.data.affectedMore) { this.setData({ busy: true });this.loadAffected(this._ctx, this.data.affectedCursor); } },
  more() { if (!this.data.busy && this.owns(this._ctx) && this.data.hasMore) { this.setData({ busy: true });this.loadList(this._ctx, 1, this.data.nextCursor, this.data.items); } },
  moreHistory() { if (!this.data.busy && this.owns(this._ctx) && this.data.detail.historyHasMore) { this.setData({ busy: true });this.loadDetail(this._ctx, this.data.detail.nextHistoryId); } },
  toggleHistory() { if (!this.data.busy && this.owns(this._ctx)) this.setData({ historyExpanded: !this.data.historyExpanded }); },
  filter(e) { if (this.data.busy || !this.owns(this._ctx)) return;const filter = e.currentTarget.dataset.filter;if (!['BOOKED','ALL','HISTORY'].includes(filter)) return;this._scroll = 0;this.setData({ filter });this.reload(); },
  onDate(e) { if (!this.data.busy && this.owns(this._ctx)) { this._scroll = 0;this.setData({ date: e.detail.value });this.reload(); } },
  open(e) { const id = e.currentTarget.dataset.id;if (valid(id) && !this.data.busy && this.owns(this._ctx)) this.move('/pages/appointments/appointments' + this.suffixFor({ id })); },
  startBook() { if(this._legacyBlocked){this.setData({errorMessage:this.data.legacyWarning});return;} if(this.data.detail&&this.data.detail.planId){this.openPlan();return;}if (this.data.busy || !this.owns(this._ctx) || this._pending) return;this.move('/pages/appointments/appointments' + this.suffixFor({ action: 'book', ...(this._patient ? { patientId: this._patient } : {}) })); },
  openPlans() { if(this.owns(this._ctx)&&!this.data.busy)this.move('/pages/visit-plans/visit-plans'+this.suffixFor(this._patient?{patientId:this._patient}:{})); },
  openPlan() { const p=this.data.detail;if(p&&valid(p.planId)&&this.owns(this._ctx)&&!this.data.busy)this.move('/pages/visit-plans/visit-plans'+this.suffixFor({id:p.planId})); },
  openOpening() { if (!this.data.busy && this.owns(this._ctx) && !this._member) this.move('/pages/appointments/appointments' + this.suffixFor({ opening: '1' })); },
  onQuery(e) { if (!this.data.busy) this.setData({ query: e.detail.value }); },
  chooseRead(ctx) { this.get(ctx, '/api/clinic/patients?query=' + encodeURIComponent(this.data.query.trim()), value => { this.setData({ patients: value.patients, coverageText: value.coverageText });this.finishRead(ctx); }); },
  search() { if (this.owns(this._ctx) && !this.data.busy) { const ctx = this.begin(false);this.chooseRead(ctx); } },
  choose(e) { const id = e.currentTarget.dataset.id;if (!valid(id) || this.data.busy || !this.owns(this._ctx)) return;this._patient = id;this._view = 'form';this.setData({ formKind: 'book', form: empty() });this.reload(); },
  onField(e) { if (this.data.busy || this._pending) return;const key = e.currentTarget.dataset.field;if (['date','time','durationMinutes','actualDate','note'].includes(key)) this.setData({ ['form.' + key]: e.detail.value, errorMessage: '' }); },
  onConsent(e) { if (!this.data.busy && !this._pending) this.setData({ 'form.consent': e.detail.value.includes('consent') }); },
  startChange(e) {
    if(this._legacyBlocked){this.setData({errorMessage:this.data.legacyWarning});return;}
    const action = e.currentTarget.dataset.action;if (!this.owns(this._ctx) || this.data.busy || this._pending || !this.data.detail || this.data.detail.state !== 'BOOKED') return;
    if (!['reschedule','cancel','arrive','no-show'].includes(action) || (this._member && action !== 'cancel')) return;
    this.stop();this._view = 'form';const d = this.data.detail;
    this.setData({ view: 'form', formKind: action, form: { ...empty(), date: d.date, time: d.time, actualDate: this.data.scope.today }, successMessage: '', errorMessage: '' });
    this.reload();
  },
  cancelForm() { if (this.data.busy) return;if (this._pending) { this.back();return; }this.stop();if (this._id) { this._view = 'detail';this.setData({ form: empty(), formKind: '', errorMessage: '' });this.reload(); }else this.back(); },
  refreshRange() { if (!this.owns(this._ctx) || this.data.busy || this._pending) return;const ctx = this.begin(false);this.get(ctx, this.base() + '/opening', value => { this.setData({ opening: value });this.finishRead(ctx); }); },
  submit() {
    if(this._legacyBlocked){this.setData({errorMessage:this.data.legacyWarning});return;}
    if (!this.owns(this._ctx) || this.data.busy || this._pending) return;
    const kind = this.data.formKind, f = this.data.form, d = this.data.detail;
    if (kind === 'book' || kind === 'reschedule') {
      if (!/^\d{4}-\d{2}-\d{2}$/.test(f.date) || !/^\d{2}:\d{2}$/.test(f.time)) { this.setData({ errorMessage: '请选择日期和时间。' });return; }
      if (!this.data.opening.configured) { this.setData({ errorMessage: '诊所尚未设置可预约时间，请联系诊所。' });return; }
      if (kind === 'reschedule' && !f.consent) { this.setData({ errorMessage: '请先联系客户并确认已取得同意。' });return; }
      if (!this._member && !this._plan && kind === 'book' && (!/^[1-9]\d*$/.test(f.durationMinutes) || f.durationMinutes.length > 10 || Number(f.durationMinutes) > 2147483647)) { this.setData({ errorMessage: '预计时长请填写可保存的正整数分钟。' });return; }
    }
    if (kind === 'arrive' && !/^\d{4}-\d{2}-\d{2}$/.test(f.actualDate)) { this.setData({ errorMessage: '请填写实际到诊日期。' });return; }
    if (f.note.length > 2000) { this.setData({ errorMessage: '备注最多2000字。' });return; }
    let body, message;
    if (kind === 'book') { body = { date: f.date, time: f.time, expectedOpeningVersion: this.data.opening.version, ...(this.data.plan?{planId:this.data.plan.id,stepId:this.data.plan.currentStepId,expectedPlanVersion:this.data.plan.version}:!this._member?{durationMinutes:f.durationMinutes}:{}) };message = '确认预约 ' + f.date + ' ' + f.time + '？提交后默认成功，特殊情况由诊所沟通改约。'; }
    else {
      if (!d || !['reschedule','cancel','arrive','no-show'].includes(kind)) return;
      body = { expectedVersion: d.version, note: f.note, ...(kind === 'reschedule' ? { date: f.date, time: f.time, expectedOpeningVersion: this.data.opening.version, confirmedConsent: true } : { confirmed: true }), ...(kind === 'arrive' ? { actualDate: f.actualDate } : {}) };
      message = kind === 'reschedule' ? '确认已取得客户同意，改为 ' + f.date + ' ' + f.time + '？' : kind === 'cancel' ? '确认取消 ' + d.when + ' 的预约？原安排与经过保留。' : kind === 'arrive' ? '确认实际到诊日期为 ' + f.actualDate + '？这不会完成任何来诊计划。' : '确认客户未到诊并结束这笔预约？不会记录实际到诊或自动新建预约。';
    }
    this.confirm(kind, body, message);
  },
  onOpeningField(e) { if (this.data.busy || this._pending) return;const key = e.currentTarget.dataset.field;if (['closedText','durationMinutes'].includes(key)) this.setData({ ['openingDraft.' + key]: e.detail.value }); },
  slot(e) { if (this.data.busy || this._pending) return;const { day, index, field } = e.currentTarget.dataset;if (!['start','end'].includes(field)) return;this.setData({ ['openingDraft.weekly[' + day + '][' + index + '].' + field]: e.detail.value }); },
  addSlot(e) { if (this.data.busy || this._pending) return;const day = e.currentTarget.dataset.day;const weekly = this.data.openingDraft.weekly.map(slots => slots.slice());weekly[day].push({ start: '09:00', end: '17:00' });this.setData({ 'openingDraft.weekly': weekly }); },
  removeSlot(e) { if (this.data.busy || this._pending) return;const { day, index } = e.currentTarget.dataset;const weekly = this.data.openingDraft.weekly.map(slots => slots.slice());weekly[day].splice(index, 1);this.setData({ 'openingDraft.weekly': weekly }); },
  saveOpening() {
    if (!this.owns(this._ctx) || this.data.busy || this._pending || this._member || !this.data.openingDraft) return;
    const f = this.data.openingDraft;if (!/^[1-9]\d*$/.test(f.durationMinutes) || f.durationMinutes.length > 10 || Number(f.durationMinutes) > 2147483647) { this.setData({ errorMessage: '请核对正整数参考时长。' });return; }
    this.confirm('opening', { expectedVersion: this.data.opening.version, weekly: f.weekly, closedDates: f.closedText.split(/[,，\s]+/).filter(Boolean), durationMinutes: f.durationMinutes }, '确认保存开放范围？已有预约保持原安排，请另行联系受影响客户。');
  },
  confirm(action, body, message) {
    const ctx = this._ctx;this.setData({ busy: true });wx.showModal({ title: '核对本次安排', content: message, success: result => {
      if (!this.owns(ctx)) return;if (!result.confirm) { this.setData({ busy: false });return; }
      const pending = { scope: this._scope, action, id: this._id, patient: this._patient, body: { ...body, operationId: 'visit-' + Date.now() + '-' + Math.random().toString(36).slice(2) }, form: this.data.form };
      try { wx.setStorageSync(this._scope, pending); } catch (_) { this.setData({ busy: false, errorMessage: '无法保存提交编号，本次未发送。' });return; }
      this._pending = pending;this.sendPending();
    }, fail: () => { if (this.owns(ctx)) this.setData({ busy: false, errorMessage: '未能打开确认，请重试。' }); } });
  },
  reconcile() { if (!this.data.busy && this.owns(this._ctx) && this._pending) this.sendPending(); },
  pendingMessage(message) { this.setData({ state: 'ready', busy: false, unknown: true, errorMessage: message }); },
  sendPending() {
    if(this._legacyBlocked){this.setData({errorMessage:this.data.legacyWarning});return;}const p = this._pending;if (!p || p.scope !== this._scope || !this.owns(this._ctx)) return;
    const ctx = this.begin(false);let path;
    if (p.action === 'opening') path = '/api/clinic/opening';
    else if (p.action === 'book') path = this._member ? '/api/member/appointments' : '/api/clinic/patients/' + p.patient + '/appointments';
    else path = this.base() + '/appointments/' + p.id + '/' + p.action;
    request({ url: path, method: 'POST', data: p.body, isCurrent: () => this.owns(ctx), success: value => {
      if (!this.owns(ctx)) return;
      try { wx.removeStorageSync(this._scope); } catch (_) { this.pendingMessage('操作已保存，本地核对标记未清除，请核对原提交。');return; }
      this._pending = null;this.setData({ unknown: false, successMessage: '安排已保存。', errorMessage: '', formKind: '', form: empty() });
      if (p.action === 'opening') { this.setData({ openingDraft: null });this._view = 'opening'; }
      else { this._id = value.id;this._view = 'detail'; }
      this.reload();
    }, fail: res => {
      if (res.statusCode === 401 && this._visible && this._ctx === ctx && !wx.getStorageSync(config.storage.token)) ctx.token = '';
      if (!this.owns(ctx)) return;
      if ([401,403].includes(res.statusCode)) { this.clear();this.setData({ state: 'expired', errorMessage: '访问已失效，重新进入后可核对原提交。' });return; }
      if (res.statusCode > 0 && res.statusCode < 500) {
        try { wx.removeStorageSync(this._scope); } catch (_) { this.pendingMessage('请先核对原提交。');return; }
        this._pending = null;this.setData({ busy: false, unknown: false, rangeChanged: res.statusCode === 409, errorMessage: res.data && res.data.message || '本次未保存，请重新读取后核对。' });
      } else this.pendingMessage('保存结果待核对，请核对原操作，不要重新登记。');
    } });
  },
  goEntry() { this.move(this._member ? '/pages/member/member' + this.suffix() : '/pages/index/index', 'reLaunch'); },
  goHome() { if (this._member) read.goHome.call(this);else this.move('/pages/workbench/workbench', 'reLaunch'); }
});
