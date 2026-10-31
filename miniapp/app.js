const scene = require('./utils/entry-scene.js');
const notice = require('./utils/notice-link.js');
const config = require('./config.js');

App({
  onShow(options) {
    const query = options && options.query;
    if (!query || !Object.prototype.hasOwnProperty.call(query, 'scene') ||
        !['pages/index/index', 'pages/member/member'].includes(options.path)) {
      this._entryKey = null; this._entryGeneration = (this._entryGeneration || 0) + 1; return;
    }
    const value = scene.parse(query.scene);
    const key = JSON.stringify([options.path || '', options.scene, query.scene, notice.id(query)]);
    // Ordinary foreground resumes repeat the launch packet; do not restart an active authorization.
    if (this._entryKey === key) return;
    this._entryKey = key;
    const pages = getCurrentPages();
    if (!pages.length) return; // Cold entry is handled by the destination page's onLoad.
    const owner = pages[pages.length - 1], token = wx.getStorageSync(config.storage.token) || '';
    // Surrender requests/timers synchronously, before asynchronous navigation can hide the page.
    pages.forEach(page => { if (typeof page.onHide === 'function') page.onHide(); });
    const url = '/pages/member/member?scene=' + encodeURIComponent(value || '') +
      (value && notice.id(query) ? '&' + notice.query(notice.id(query)) : '');
    const generation = this._entryGeneration = (this._entryGeneration || 0) + 1;
    wx.reLaunch({ url, fail: () => {
      const currentPages = getCurrentPages();
      if (this._entryGeneration !== generation || currentPages[currentPages.length - 1] !== owner ||
          (wx.getStorageSync(config.storage.token) || '') !== token) return;
      this._entryKey = null;
      if (typeof owner.restoreMemberEntry === 'function') owner.restoreMemberEntry(url);
      if (typeof owner.onShow === 'function') owner.onShow();
      wx.showToast({ title: '未能打开诊所入口，请重新进入。', icon: 'none' });
    } });
  },
  onHide() {
    this._entryGeneration = (this._entryGeneration || 0) + 1;
  }
});
