const read = require('../../utils/member-read.js');
const config = require('../../config.js');
const quantity = require('../../utils/point-number.js');
Page({
  ...read,
  data: { state: 'loading', busy: false, me: null, items: [], detail: null, isDetail: false, tab: 'REWARD', hasMore: false, nextBeforeId: null, errorMessage: '' },
  onLoad(options) {
    this.init(options || {}); this._entryId = options && options.entryId || ''; this._loadedPages = 1; this._scrollTop = 0;
    this.setData({ isDetail: !!this._entryId });
    if (options && options.tab === 'ALL') this.setData({ tab: 'ALL' });
  },
  onShow() { this._visible = true; this._navigating = false; this.reload(true); },
  onPageScroll(e) { this._scrollTop = e.scrollTop; },
  reload(restore = false) {
    const pages = restore === true ? this._loadedPages : 1;
    const ctx = this.begin(); if (!ctx) return;
    this._retryMode = 'reload';
    this.get(ctx, '/api/member/me', me => {
      this._verifiedToken = ctx.token; this.setData({ me });
      if (this._entryId) this.get(ctx, '/api/member/point-entries/' + encodeURIComponent(this._entryId), detail => {
        this.setData({ state: 'ready', busy: false, detail: this.display(detail) });
      });
      else { this._loadedPages = 0; this.fetch(ctx, null, pages, []); }
    });
  },
  display(row) { return { ...row, signedDelta: row.delta.startsWith('-') ? row.delta : '+' + row.delta,
    displayTime: row.recordedAt.replace('T', ' ').slice(0, 16) }; },
  fetch(ctx, cursor, pages, previous) {
    const path = '/api/member/point-entries?kind=' + this.data.tab + (cursor ? '&beforeId=' + encodeURIComponent(cursor) : '');
    this.get(ctx, path, page => {
      const items = previous.concat(page.items.map(row => this.display(row))); this._loadedPages++;
      this.setData({ items, hasMore: page.hasMore, nextBeforeId: page.nextBeforeId });
      if (pages > 1 && page.hasMore) { this.fetch(ctx, page.nextBeforeId, pages - 1, items); return; }
      this.setData({ state: 'ready', busy: false });
      if (this.owns(ctx) && this._scrollTop) wx.pageScrollTo({ scrollTop: this._scrollTop });
    });
  },
  more() {
    if (this.data.busy || !this.data.hasMore || !this.data.nextBeforeId) return;
    if ((wx.getStorageSync(config.storage.token) || '') !== this._verifiedToken) { this.reload(); return; }
    const previous = this.data.items, cursor = this.data.nextBeforeId;
    const ctx = this.begin(false); if (!ctx) return;
    this._retryMode = 'more'; this.fetch(ctx, cursor, 1, previous);
  },
  retry() { if (this._retryMode === 'more') this.more(); else this.reload(true); },
  switchTab(e) {
    const tab = e.currentTarget.dataset.tab;
    if (!['REWARD', 'ALL'].includes(tab) || tab === this.data.tab) return;
    this._scrollTop = 0; this.setData({ tab, hasMore: false, nextBeforeId: null }); this.reload();
  },
  openEntry(e) {
    if (!this._visible) return;
    if (this.data.state !== 'ready' || !this.owns(this._ctx)) { this.reload(); return; }
    const id = e.currentTarget.dataset.id;
    if (!quantity.valid(id)) return;
    this.move('/pages/member-points/member-points' + this.suffix() + (this._scene ? '&' : '?') + 'entryId=' + encodeURIComponent(id));
  },
  openOriginal() { if (this.data.detail && this.data.detail.originalEntryId) this.openEntry({ currentTarget: { dataset: { id: this.data.detail.originalEntryId } } }); },
  openExchangeHistory(e) {
    if (!this.owns(this._ctx) || this.data.busy) return;
    const kind = e.currentTarget.dataset.kind;
    if (!['requests', 'redemptions'].includes(kind)) return;
    this.move('/pages/exchanges/exchanges?member=1&kind=' + kind + (this._scene ? '&scene=' + encodeURIComponent(this._scene) : ''), 'redirectTo');
  }
});
