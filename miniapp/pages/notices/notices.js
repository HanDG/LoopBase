const read = require('../../utils/member-read.js');
const request = require('../../utils/request.js');
const config = require('../../config.js');
const links = require('../../utils/notice-link.js');
// Stored notices keep their original system titles; only these exact legacy system titles are renamed for display.
const legacyTitles = new Map([['Point补加', '补加积分'], ['Point扣减', '扣减积分']]);
const states = { PENDING: '待发送', SENDING: '发送中', ACCEPTED: '通道已受理（不代表已送达）', FAILED: '未发送成功', UNKNOWN: '发送结果未知', BLOCKED: '发送条件未就绪', SUPERSEDED:'旧提醒已停止' };
Page({
  ...read,
  data: { state: 'loading', busy: false, items: [], detail: null, member: true, filter: 'CONTACT', isDetail: false,
    hasMore: false, nextCursor: null, simulated: false, errorMessage: '', note: '', formKind: '', unknown: false },
  onLoad(options) {
    options = options || {};this.init(options);this._member = options.member === '1';this._id = links.valid(options.id) ? options.id : '';
    this._pending = null;this._scope = '';this._pages = 1;this._scroll = 0;
    this.setData({ member: this._member, isDetail: !!this._id });
  },
  onShow() { this._visible = true;this._navigating = false;this.reload(true); },
  onPageScroll(e) { this._scroll = e.scrollTop; },
  base() { return this._member ? '/api/member/notices' : '/api/clinic/notices'; },
  reload(restore = false) {
    const pages = restore === true ? this._pages : 1;
    const ctx = this.begin();if (!ctx) return;
    this.get(ctx, this._member ? '/api/member/me' : '/api/clinic/notice-context', scope => {
      if (!this._member) {
        if (scope.role !== 'OWNER' || !links.valid(scope.actorId) || !links.valid(scope.tenantId)) { this.setData({ state: 'error', busy: false, errorMessage: '无法核对当前老板身份。' });return; }
        this.setData({readinessMessage:scope.readinessMessage||''});
        this._scope = 'notice-pending:' + scope.actorId + ':' + scope.tenantId;
        try { this._pending = wx.getStorageSync(this._scope) || null; } catch (_) { this.setData({ state: 'error', busy: false, errorMessage: '无法读取上次操作，请重试。' });return; }
        if (this._pending) {
          const p = this._pending;
          if (p.scope !== this._scope || !links.valid(p.id) || !['contact', 'retry'].includes(p.action) || !p.body || typeof p.body.operationId !== 'string') {
            this.setData({ state: 'error', busy: false, errorMessage: '上次操作无法核对，请联系诊所处理。' });return;
          }
          this._id = p.id;this.setData({ isDetail: true });
        }
      }
      this.fetch(ctx, pages);
    });
  },
  display(row) {
    const c = row.content;
    return { ...row, displayTime: row.recordedAt.replace('T', ' ').slice(0, 16), statusText: states[row.state] || '',
      content: { ...c, ...(legacyTitles.has(c.title) ? { title: legacyTitles.get(c.title) } : {}), signedDelta: c.delta ? (c.delta.startsWith('-') ? c.delta : '+' + c.delta) : '' },
      canManage: ['FAILED', 'UNKNOWN', 'BLOCKED'].includes(row.state),canRetry:row.canRetry!==false&&['FAILED','UNKNOWN','BLOCKED'].includes(row.state),blockText:{NO_ELIGIBLE_RECIPIENT:'尚无可用接收身份，请电话或线下联系。',RECIPIENT_NOT_ELIGIBLE:'当前接收资格或访问授权已变化，请重新核对。',CHANNEL_DISABLED:'消息通道尚未开启，业务记录已保存。'}[row.blockReason]||'',
      attempts: (row.attempts || []).map(a => ({ ...a, statusText: states[a.state] || '' })) };
  },
  fetch(ctx, pages = 1, cursor = null, previous = []) {
    const path = this._id ? this.base() + '/' + this._id : this.base() + '?' + (!this._member ? 'filter=' + this.data.filter + '&' : '') + (cursor ? 'cursor=' + encodeURIComponent(cursor) : '');
    this.get(ctx, path, result => {
      if (this._id) this.setData({ detail: this.display(result), simulated: result.simulated, state: 'ready', busy: false });
      else {
        const items = previous.concat(result.items.map(r => this.display(r)));
        this._pages = previous.length ? this._pages + 1 : 1;
        this.setData({ items, simulated: result.simulated, hasMore: result.hasMore, nextCursor: result.nextCursor });
        if (pages > 1 && result.hasMore) { this.fetch(ctx, pages - 1, result.nextCursor, items);return; }
        this.setData({ state: 'ready', busy: false });
        if (this.owns(ctx) && this._scroll) wx.pageScrollTo({ scrollTop: this._scroll });
      }
      if (this._pending) this.setData({ unknown: true, formKind: this._pending.action, note: this._pending.body.note || '', errorMessage: '上次操作结果待核对，请使用原提交编号。' });
    });
  },
  more() { if (!this.owns(this._ctx) || this.data.busy || !this.data.hasMore) return;this.setData({ busy: true });this.fetch(this._ctx, 1, this.data.nextCursor, this.data.items); },
  filter(e) { if (this.data.busy || !this.owns(this._ctx)) return;const filter = e.currentTarget.dataset.filter;if (!['CONTACT', 'ALL'].includes(filter)) return;this._scroll = 0;this.setData({ filter });this.reload(); },
  open(e) { if (!this.owns(this._ctx) || this.data.busy) return;const id = e.currentTarget.dataset.id;if (links.valid(id)) this.move(links.page(id, this._member, this._scene)); },
  onNote(e) { if (!this.data.busy && !this._pending) this.setData({ note: e.detail.value, errorMessage: '' }); },
  form(e) {
    if (!this.owns(this._ctx) || this.data.busy || this._member || this._pending || !this.data.detail.canManage) return;
    const action = e.currentTarget.dataset.action;if (!['contact', 'retry'].includes(action)||action==='retry'&&!this.data.detail.canRetry) return;
    this.setData({ formKind: action, note: '', errorMessage: '' });
  },
  cancelForm() { if (this.data.busy || this._pending) return;this.stop();this.setData({ formKind: '', note: '', errorMessage: '' });this.reload(); },
  submit() {
    if (!this.owns(this._ctx) || this.data.busy || this._member || this._pending || !this.data.detail) return;
    const action = this.data.formKind, note = this.data.note.trim(), d = this.data.detail;
    if (!['contact', 'retry'].includes(action)) return;
    if (note.length > 2000 || (action === 'retry' && d.state === 'UNKNOWN' && !note)) { this.setData({ errorMessage: '发送结果未知时，请先核实未收到并填写依据（最多2000字）。' });return; }
    const ctx = this._ctx;this.setData({ busy: true });
    wx.showModal({ title: '核对本次操作', content: action === 'contact' ? '确认已经另行联系？这只结束联系跟进，不代表公众号发送成功，也不改变积分或申请。' :
      d.state === 'UNKNOWN' ? '确认已核实未收到并重新发送本条历史消息？不能保证不存在迟到消息。' : '确认按本条历史内容重新尝试发送？发送前将重验条件。', success: result => {
      if (!this.owns(ctx)) return;if (!result.confirm) { this.setData({ busy: false });return; }
      const body = { operationId: 'notice-' + Date.now() + '-' + Math.random().toString(36).slice(2), expectedVersion: d.version, note,
        ...(action === 'contact' ? { confirmedContact: true } : d.state === 'UNKNOWN' ? { confirmedNotReceived: true } : {}) };
      const pending = { scope: this._scope, id: this._id, action, body };
      try { wx.setStorageSync(this._scope, pending); } catch (_) { this.setData({ busy: false, errorMessage: '无法保存提交编号，本次未发送，请重试。' });return; }
      this._pending = pending;this.sendPending();
    }, fail: () => { if (this.owns(ctx)) this.setData({ busy: false, errorMessage: '无法打开确认，请重试。' }); } });
  },
  reconcile() { if (!this.data.busy && this.owns(this._ctx) && this._pending) this.sendPending(); },
  showPending(message) { this.setData({ state: 'ready', busy: false, unknown: true, formKind: this._pending.action, errorMessage: message }); },
  sendPending() {
    const p = this._pending;if (!p || p.scope !== this._scope || !this.owns(this._ctx)) return;
    const ctx = this.begin(false);if (!ctx) return;
    request({ url: '/api/clinic/notices/' + p.id + '/' + p.action, method: 'POST', data: p.body, isCurrent: () => this.owns(ctx), success: () => {
      if (!this.owns(ctx)) return;
      try { wx.removeStorageSync(this._scope); } catch (_) { this.showPending('操作已保存，本地核对标记未清除，请核对原操作。');return; }
      this._pending = null;this.setData({ unknown: false, formKind: '', note: '' });this.reload();
    }, fail: res => {
      if (res.statusCode === 401 && this._visible && this._ctx === ctx && !wx.getStorageSync(config.storage.token)) ctx.token = '';
      if (!this.owns(ctx)) return;
      if ([401, 403].includes(res.statusCode)) { this.clear();this.setData({ state: 'expired', errorMessage: '老板访问已失效，请重新进入后核对原操作。' });return; }
      if (res.statusCode > 0 && res.statusCode < 500) {
        try { wx.removeStorageSync(this._scope); } catch (_) { this.showPending('请先核对原操作。');return; }
        this._pending = null;this.setData({ busy: false, unknown: false, formKind: '', errorMessage: res.data && res.data.message || '本次未保存，请重新读取后核对。' });
      } else this.showPending('操作结果待核对，请使用原提交编号核对。');
    } });
  },
  latest() {
    if (!this.owns(this._ctx) || this.data.busy || !this.data.detail) return;
    const t = this.data.detail.latestTarget;if (!t || !links.valid(t.id)) return;
    let url;
    if (t.type === 'APPOINTMENT') url = '/pages/appointments/appointments?member=' + (this._member ? '1' : '0') + '&id=' + t.id;
    if (t.type === 'ENTRY') url = this._member ? '/pages/member-points/member-points?entryId=' + t.id : links.valid(t.patientId) ? '/pages/points/points?entryId=' + t.id + '&patientId=' + t.patientId + '&noticeId=' + this._id : null;
    if (['REQUEST', 'REDEMPTION'].includes(t.type)) url = '/pages/exchanges/exchanges?member=' + (this._member ? '1' : '0') + '&' + (t.type === 'REQUEST' ? 'requestId=' : 'redemptionId=') + t.id;
    if (url) this.move(url + (this._scene ? '&scene=' + encodeURIComponent(this._scene) : ''));
  },
  goEntry() {
    const query = links.query(this._id);
    this.move(this._member ? '/pages/member/member?scene=' + encodeURIComponent(this._scene) + (query ? '&' + query : '') : '/pages/index/index' + (query ? '?' + query : ''), 'reLaunch');
  },
  logout() { this._id = '';read.logout.call(this); },
  goHome() { if (this._member) read.goHome.call(this);else this.move('/pages/workbench/workbench', 'reLaunch'); }
});
