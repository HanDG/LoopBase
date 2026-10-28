const config = require('../../config.js');
const request = require('../../utils/request.js');
const states = ['NOT_REQUESTED', 'RUNNING', 'READY', 'UNAVAILABLE', 'STALE'];

Component({
  properties: { endpoint: String, scope: String, revision: Number, autoStart: Boolean },
  data: { status: null, busy: false, error: '', unknown: false, expanded: false },
  observers: { 'endpoint, scope, revision'() { if (this._mounted && this._shown) this.load(); } },
  lifetimes: {
    attached() { this._mounted = true; this._shown = true; this._seq = 0; this.load(); },
    detached() { this._mounted = false; this.invalidate(); }
  },
  pageLifetimes: {
    show() { this._shown = true; if (this._mounted) this.load(); },
    hide() { this._shown = false; this.invalidate(); }
  },
  methods: {
    invalidate() { this._seq++; this._ctx = null; this._pending = null; this.setData({ status: null, busy: false, error: '', unknown: false, expanded: false }); },
    owns(ctx) { try { return !!ctx && this._mounted && this._shown && this._ctx === ctx && ctx.seq === this._seq && ctx.endpoint === this.properties.endpoint && ctx.scope === this.properties.scope && ctx.revision === this.properties.revision && wx.getStorageSync(config.storage.token) === ctx.token; } catch (e) { return false; } },
    load() {
      this.invalidate();
      if (!this._mounted || !this._shown || !this.properties.scope || !/^\/api\/clinic\/(briefing\/interpretation|patients\/[1-9][0-9]{0,18}\/summary)$/.test(this.properties.endpoint || '')) return;
      let token; try { token = wx.getStorageSync(config.storage.token); } catch (e) { this.setData({ error: '无法核对当前身份，请重新进入。' }); return; }
      if (!token) return;
      const ctx = { seq: this._seq, endpoint: this.properties.endpoint, scope: this.properties.scope, revision: this.properties.revision, token };
      this._ctx = ctx; this.setData({ busy: true });
      // Verify the parent scope against the captured token; never rebind an old pending to a new login.
      this.api(ctx, '/api/clinic/briefing-context', 'GET', null, me => {
        const scope = me.actorId + ':' + me.tenantId + ':' + me.role;
        if (scope !== ctx.scope || !['OWNER', 'FRONTDESK'].includes(me.role) || (ctx.endpoint.includes('/briefing/') && !me.allowBriefing)) { this.setData({ busy: false, error: '查看权限已变化，请重新读取原记录。' }); return; }
        ctx.verified = true; ctx.key = 'loopbase_ai_pending:v1:' + scope + ':' + encodeURIComponent(ctx.endpoint);
        try {
          const value = wx.getStorageSync(ctx.key);
          if (value && (typeof value.operationId !== 'string' || !/^[A-Za-z0-9_-]{12,80}$/.test(value.operationId) || typeof value.expectedSourceHash !== 'string' || !/^[a-f0-9]{64}$/.test(value.expectedSourceHash))) throw Error('pending');
          this._pending = value || null;
        } catch (e) { ctx.verified = false; this.setData({ busy: false, error: '本地整理核对记录暂不可读，请保留记录后重试。' }); return; }
        this.read(ctx);
      });
    },
    api(ctx, url, method, data, success) {
      if (!this.owns(ctx)) return;
      request({ url, method, data, capturedToken: ctx.token, isCurrent: () => this.owns(ctx), success: value => { if (this.owns(ctx)) success(value); }, fail: res => {
        if (res.statusCode === 401 && this._mounted && this._shown && this._ctx === ctx && ctx.seq === this._seq && !wx.getStorageSync(config.storage.token)) ctx.token = '';
        if (!this.owns(ctx)) return;
        if ([401, 403].includes(res.statusCode)) {
          this.invalidate(); this.setData({ error: '查看权限已变化，请重新进入。' }); this.triggerEvent('accesschange'); return;
        }
        this.setData({ busy: false, unknown: !!this._pending, error: res.statusCode === 409 ? '依据已变化，请重新读取；不会自动重发整理。' : res.statusCode === 404 && this._pending ? '原整理尚未核对到，不能据此认定从未调用。可继续核对或放弃本地核对。' : '整理暂不可用，已有业务记录仍可查看。' });
      } });
    },
    read(ctx) {
      if (!ctx || !ctx.verified || !this.owns(ctx)) return;
      this.setData({ busy: true, error: '' });
      const url = this._pending ? '/api/clinic/briefing/interpretation-operations/' + this._pending.operationId : ctx.endpoint;
      this.api(ctx, url, 'GET', null, value => this.accept(ctx, value, false));
    },
    accept(ctx, value, fromPost) {
      if (!this.owns(ctx)) return;
      if (!value || !states.includes(value.state) || typeof value.sourceHash !== 'string' || !/^[a-f0-9]{64}$/.test(value.sourceHash)) { this.setData({ busy: false, unknown: !!this._pending, error: '整理结果无法核对，原记录仍可用。' }); return; }
      if (this._pending && value.state !== 'RUNNING' && (fromPost || value.operationId === this._pending.operationId)) {
        try { wx.removeStorageSync(ctx.key); if (wx.getStorageSync(ctx.key)) throw Error('cleanup'); this._pending = null; }
        catch (e) { this.setData({ status: value, busy: false, unknown: true, error: '结果已返回，本地核对记录尚未清除，请核对原操作。' }); return; }
      }
      this.setData({ status: value, busy: false, unknown: !!this._pending, error: '' });
      if (this.properties.autoStart && !this._pending && value.state === 'NOT_REQUESTED' && value.canGenerate && this._autoHash !== value.sourceHash) { this._autoHash = value.sourceHash; this.submit(); }
    },
    submit() {
      const ctx = this._ctx;
      if (!this.owns(ctx) || !ctx.verified || this.data.busy) return;
      if (this._pending) { this.read(ctx); return; }
      const value = this.data.status;
      if (!value || !value.canGenerate || value.state === 'RUNNING') return;
      const pending = { operationId: Date.now().toString(36) + '_' + Math.random().toString(36).slice(2) + '_' + Math.random().toString(36).slice(2), expectedSourceHash: value.sourceHash };
      try { wx.setStorageSync(ctx.key, pending); if (JSON.stringify(wx.getStorageSync(ctx.key)) !== JSON.stringify(pending)) throw Error('storage'); }
      catch (e) { this.setData({ error: '无法保留整理操作，尚未发送。' }); return; }
      if (!this.owns(ctx)) return;
      this._pending = pending; this.setData({ busy: true, unknown: true, error: '', status: { ...value, state: 'RUNNING', message: '已保存，稍后整理。' } });
      this.api(ctx, ctx.endpoint, 'POST', pending, result => this.accept(ctx, result, true));
    },
    check() { if (this.owns(this._ctx)) this.read(this._ctx); else this.load(); },
    toggle() { if (this.owns(this._ctx)) this.setData({ expanded: !this.data.expanded }); },
    openSource(e) {
      if (!this.owns(this._ctx)) return;
      const url = e.currentTarget.dataset.url || '';
      if (!/^\/pages\/(patients\/patients\?id=[1-9][0-9]{0,18}|briefing\/briefing(\?section=(contacts|appointments|changes|requests|points))?)$/.test(url)) return;
      this.invalidate(); wx.navigateTo({ url });
    },
    abandon() {
      const ctx = this._ctx; if (!this.owns(ctx) || !this._pending) return;
      wx.showModal({ title: '放弃本地整理核对', content: '这不会撤回已经发出的调用或费用，也不修改业务记录。重新整理会作为新操作。', success: answer => {
        if (!this.owns(ctx) || !answer.confirm) return;
        try { wx.removeStorageSync(ctx.key); if (wx.getStorageSync(ctx.key)) throw Error('storage'); }
        catch (e) { this.setData({ error: '本地核对记录仍保留。' }); return; }
        this._pending = null; this.setData({ unknown: false }); this.read(ctx);
      } });
    },
    cancel() { this.invalidate(); this.setData({ unknown: true, error: '已停止等待，原整理操作仍保留，可重新核对。' }); }
  }
});
