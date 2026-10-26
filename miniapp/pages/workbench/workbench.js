const config = require('../../config.js');
const request = require('../../utils/request.js');

Page({
  data: {
    state: 'loading',
    tenantName: '',
    roleType: '',
    isOwner: false,
    canConfirmLogin: false,
    returning: false,
    errorMessage: '',
    exchangeCount: null
  },

  _flowGen: 0,
  _visible: false,

  onShow() {
    this._visible = true;
    this.setData({ returning: false });
    this.loadWorkbench();
  },

  onHide() {
    this._invalidate();
  },

  onUnload() {
    this._invalidate();
  },

  _invalidate() {
    this._visible = false;
    this._flowGen++;
  },

  _isCurrent(gen, token) {
    return this._visible && gen === this._flowGen &&
      wx.getStorageSync(config.storage.token) === token;
  },

  _canHandleFailure(res, gen, token) {
    return this._isCurrent(gen, token) || (this._visible && gen === this._flowGen &&
      res.statusCode === 401 && !wx.getStorageSync(config.storage.token));
  },

  loadWorkbench() {
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!token) {
      wx.reLaunch({ url: '/pages/index/index' });
      return;
    }
    this.setData({ state: 'loading', errorMessage: '', tenantName: '', roleType: '',
      isOwner: false, canConfirmLogin: false, visitSummary: null, visitError: '' });
    request({
      url: '/api/me',
      isCurrent: () => this._isCurrent(gen, token),
      success: me => {
        if (!this._isCurrent(gen, token)) return;
        if (me.kind !== 'TENANT') {
          this.setData({ state: 'empty', roleType: '', isOwner: false, canConfirmLogin: false });
          return;
        }
        if (!['OWNER', 'FRONTDESK'].includes(me.roleType)) {
          this.setData({ state: 'error', errorMessage: '该入口仅供诊所工作人员使用，请从客户本人入口查看资料。' });
          return;
        }
        this.setData({
          state: 'ready',
          tenantName: me.tenantName || '',
          roleType: me.roleType || '',
          isOwner: me.roleType === 'OWNER',
          canConfirmLogin: me.canConfirmLogin === true
        });
        if (me.roleType === 'OWNER') this.loadExchangeBell(gen, token);
        this.loadVisits(gen, token);
      },
      fail: res => {
        if (!this._canHandleFailure(res, gen, token)) return;
        if (res.statusCode === 401 && !wx.getStorageSync(config.storage.token)) {
          wx.reLaunch({ url: '/pages/index/index' });
          return;
        }
        this.setData({ state: 'error', errorMessage: (res.data && res.data.message) || '加载失败，请重试' });
      }
    });
  },

  loadExchangeBell(gen, token) {
    this.setData({ exchangeCount: null });
    request({ url: '/api/clinic/exchange-context', isCurrent: () => this._isCurrent(gen, token), success: value => {
      if (this._isCurrent(gen, token)) this.setData({ exchangeCount: value.openCount });
    }, fail: res => {
      if (!this._canHandleFailure(res, gen, token)) return;
      if (res.statusCode === 401 || res.statusCode === 403) this.setData({ state: 'error', exchangeCount: null, isOwner: false, errorMessage: '访问已变化，请重新登录。' });
      else this.setData({ exchangeCount: null });
    } });
  },
  loadVisits(gen, token) {
    this.setData({ visitSummary: null, visitError: '' });
    request({ url: '/api/clinic/appointment-summary', isCurrent: () => this._isCurrent(gen, token), success: value => { if (this._isCurrent(gen, token)) this.setData({ visitSummary: value }); }, fail: res => { if (!this._canHandleFailure(res, gen, token)) return;this.setData({ visitSummary: null, visitError: '当天预约暂时无法读取，请从预约页重新核对。', ...([401,403].includes(res.statusCode) ? { state: 'error', isOwner: false, errorMessage: '诊所访问已变化，请重新进入。' } : {}) }); } });
  },
  openVisits() { if (this._visible && this.data.state === 'ready') { this._invalidate();wx.navigateTo({ url: '/pages/appointments/appointments' }); } },
  openTemplates() { if(this._visible&&this.data.state==='ready'){this._invalidate();wx.navigateTo({url:'/pages/visit-plans/visit-plans?templates=1'});} },
  openNotices() { if (this._visible && this.data.isOwner && this.data.state === 'ready') { this._invalidate();wx.navigateTo({ url: '/pages/notices/notices?member=0' }); } },
  openExchanges() {
    if (!this._visible || !this.data.isOwner || this.data.state !== 'ready') return;
    this._invalidate();wx.navigateTo({ url: '/pages/exchanges/exchanges' });
  },

  backToTenants() {
    if (this.data.returning) return;
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!this._isCurrent(gen, token)) return;
    this.setData({ state: 'loading', errorMessage: '', returning: true });
    request({
      url: '/api/session/back-to-platform',
      method: 'POST',
      isCurrent: () => this._isCurrent(gen, token),
      success: issued => {
        if (!this._isCurrent(gen, token)) return;
        wx.setStorageSync(config.storage.token, issued.token);
        if (!this._isCurrent(gen, issued.token)) return;
        wx.reLaunch({ url: '/pages/tenants/tenants?mode=choose' });
      },
      fail: res => {
        if (!this._canHandleFailure(res, gen, token)) return;
        if (res.statusCode === 401 && !wx.getStorageSync(config.storage.token)) {
          wx.reLaunch({ url: '/pages/index/index' });
          return;
        }
        this.setData({
          state: 'error',
          returning: false,
          errorMessage: (res.data && res.data.message) || '返回失败，请重试'
        });
      }
    });
  },

  openStaff() {
    if (this.data.isOwner) wx.navigateTo({ url: '/pages/staff/staff' });
  },
  openPointSettings() {
    if (this._visible && this.data.state === 'ready' && this.data.isOwner) wx.navigateTo({ url: '/pages/points/points?settings=1' });
  },

  openPatients() {
    if (this.data.state === 'ready') wx.navigateTo({ url: '/pages/patients/patients' });
  },

  registerPatient() {
    if (this.data.state === 'ready') wx.navigateTo({ url: '/pages/patients/patients?action=new' });
  },

  goLoginConfirm() {
    if (this.data.canConfirmLogin) wx.navigateTo({ url: '/pages/login-confirm/login-confirm' });
  },

  openProfile() {
    wx.navigateTo({ url: '/pages/profile/profile' });
  }
});
