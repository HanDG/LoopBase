const config = require('../../config.js');
const request = require('../../utils/request.js');
const PHONE_RE = /^\d{6,20}$/;

Page({
  data: {
    state: 'loading',
    staff: [],
    pendingInvitations: [],
    phone: '',
    submitting: false,
    errorMessage: '',
    successMessage: ''
  },

  _flowGen: 0,
  _visible: false,

  onShow() {
    this._visible = true;
    this.setData({ submitting: false, pendingInvitations: [] });
    this.loadStaff();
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

  loadStaff() {
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!token) {
      wx.reLaunch({ url: '/pages/index/index' });
      return;
    }
    this.setData({ state: 'loading', errorMessage: '', successMessage: '' });
    request({
      url: '/api/me',
      success: me => {
        if (!this._isCurrent(gen, token)) return;
        if (me.kind !== 'TENANT' || me.roleType !== 'OWNER') {
          this.setData({ state: 'error', errorMessage: '仅老板可管理员工' });
          return;
        }
        // 现有页面 API 只提供当前会话身份尾号；完整员工/历史 PENDING 列表没有读取端点，
        // 因此不虚构服务端列表。当前 OWNER 与本页成功创建的邀请仍如实显示。
        this.setData({
          state: 'ready',
          staff: [{ phone: '当前身份（尾号 ' + (me.phoneTail || '') + '）', roleType: 'OWNER' }]
        });
      },
      fail: res => this.onLoadFailure(res, gen, token)
    });
  },

  onLoadFailure(res, gen, token) {
    if (!this._canHandleFailure(res, gen, token)) return;
    if (res.statusCode === 401 && !wx.getStorageSync(config.storage.token)) {
      wx.reLaunch({ url: '/pages/index/index' });
      return;
    }
    this.setData({ state: 'error', errorMessage: (res.data && res.data.message) || '加载失败，请重试' });
  },

  retry() {
    this.loadStaff();
  },

  onPhoneInput(e) {
    this.setData({ phone: e.detail.value, errorMessage: '', successMessage: '' });
  },

  submitInvite(e) {
    if (this.data.submitting) return;
    const phone = ((e.detail.value && e.detail.value.phone) || this.data.phone || '').trim();
    if (!PHONE_RE.test(phone)) {
      this.setData({ errorMessage: '请输入正确的手机号', successMessage: '' });
      return;
    }
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!this._isCurrent(gen, token)) return;
    this.setData({ submitting: true, errorMessage: '', successMessage: '' });
    request({
      url: '/api/tenant/staff/invite',
      method: 'POST',
      data: { phone },
      success: () => {
        if (!this._isCurrent(gen, token)) return;
        const pending = this.data.pendingInvitations.concat([{ phone, roleType: 'FRONTDESK' }]);
        this.setData({ pendingInvitations: pending, phone: '', submitting: false, successMessage: '邀请已发送' });
      },
      fail: res => {
        if (!this._canHandleFailure(res, gen, token)) return;
        if (res.statusCode === 401 && !wx.getStorageSync(config.storage.token)) {
          wx.reLaunch({ url: '/pages/index/index' });
          return;
        }
        this.setData({
          submitting: false,
          errorMessage: (res.data && res.data.message) || '邀请失败，请重试'
        });
      }
    });
  },

  backToWorkbench() {
    wx.navigateBack();
  }
});
