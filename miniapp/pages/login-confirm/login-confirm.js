const request = require('../../utils/request.js');

function formatTime(iso) {
  const d = new Date(iso);
  const pad = n => (n < 10 ? '0' + n : '' + n);
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) +
    ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes());
}

/**
 * 登录确认页（计划 T7 / 规格 §8a v19.1，管理员专用）。进入即拉取本人待确认事务卡片
 * （手机号尾号 + 发起时间 + 警示文案）；输入 6 位确认码确认（码由 PC 登录页显示、人工转述），
 * 或直接拒绝（v3.1：无需输码，本人当前 PENDING 置 VOIDED）。终态/空态均展示并退出卡片。
 */
Page({
  data: {
    card: null,
    code: '',
    confirming: false,
    message: '',
    terminal: ''   // '' | confirmed | rejected | none
  },

  onShow() {
    this.loadPending();
  },

  /** 拉取待确认事务。keepMessage=true（confirm 失败后的复核）不清空错误提示。 */
  loadPending(keepMessage) {
    if (!keepMessage) this.setData({ message: '' });
    request({
      url: '/api/auth/login-confirmation/pending',
      success: data => {
        if (data.attemptId) {
          this.setData({
            card: {
              attemptId: data.attemptId,
              phoneTail: data.phoneTail,
              createdAtText: formatTime(data.createdAt),
              expiresAtText: formatTime(data.expiresAt)
            },
            terminal: ''
          });
        } else {
          this.setData({ card: null, terminal: '' });
        }
      },
      fail: res => {
        if (res.statusCode === 401) {
          // 会话失效（token 已被 request 封装清除）→ 回登录页重新登录
          wx.reLaunch({ url: '/pages/index/index' });
        } else {
          this.setData({ message: '加载失败，请刷新重试' });
        }
      }
    });
  },

  onCodeInput(e) {
    this.setData({ code: e.detail.value, message: '' });
  },

  confirm() {
    const code = this.data.code;
    if (!/^\d{6}$/.test(code)) {
      this.setData({ message: '请输入 6 位确认码' });
      return;
    }
    this.setData({ confirming: true, message: '' });
    request({
      url: '/api/auth/login-confirmation/confirm',
      method: 'POST',
      data: { code },
      success: () => {
        this.setData({ confirming: false, card: null, code: '', terminal: 'confirmed' });
        setTimeout(() => this.loadPending(), 1500);   // 终态展示后回空态
      },
      fail: res => {
        this.setData({ confirming: false });
        if (res.statusCode === 401) {
          wx.reLaunch({ url: '/pages/index/index' });
        } else if (res.statusCode === 400 && res.data && res.data.message) {
          // 服务端统一 400（错码 / 已达上限 / 事务已收口，无法从错误码区分）→ 保留错误提示并
          // 复核待确认：若事务已 VOIDED，pending 为空 → 稳定进入空态终态反馈（Terra P2）
          this.setData({ message: res.data.message });
          this.loadPending(true);
        } else {
          this.setData({ message: '网络或服务异常，请重试' });
        }
      }
    });
  },

  reject() {
    request({
      url: '/api/auth/login-confirmation/reject',
      method: 'POST',
      success: data => {
        this.setData({ card: null, terminal: data.rejected ? 'rejected' : 'none' });
        setTimeout(() => this.loadPending(), 1500);
      },
      fail: res => {
        if (res.statusCode === 401) {
          wx.reLaunch({ url: '/pages/index/index' });
        } else {
          this.setData({ message: '拒绝失败，请重试' });
        }
      }
    });
  }
});
