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

  // 拉取/复核代次：每次发起自增，回调只认捕获值——错码复核 GET 在途时用户完成
  // 确认/拒绝（终态变化）→ 旧复核回包不得覆盖终态或重新展示旧快照（Sol 复审 P1）
  _pendingGen: 0,

  // 动作代次：confirm/reject 共用——新动作发起使旧动作回包失效（回包乱序不得
  // 覆盖终态，Sol 复审 P1）；confirm 在途时 reject 被阻止（方法守卫 + 按钮 disabled）
  _actionGen: 0,

  onShow() {
    this.loadPending();
  },

  /** 拉取待确认事务。recheck=true（confirm 失败后的复核）：不清空错误提示；
   *  且若事务已收口（无待确认）→ 进入 failed 终态反馈而非通用空态（Sol 复审 P2）。 */
  loadPending(recheck) {
    if (!recheck) this.setData({ message: '' });
    const gen = ++this._pendingGen;
    request({
      url: '/api/auth/login-confirmation/pending',
      success: data => {
        if (gen !== this._pendingGen) return;   // 期间已确认/拒绝/新拉取 → 旧回包丢弃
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
        } else if (recheck) {
          this.setData({ card: null, terminal: 'failed' });
        } else {
          this.setData({ card: null, terminal: '' });
        }
      },
      fail: res => {
        if (gen !== this._pendingGen) return;   // 期间已确认/拒绝/新拉取 → 旧回包丢弃
        if (res.statusCode === 401) {
          // 会话失效（token 已被 request 封装清除）→ 回登录页重新登录
          wx.reLaunch({ url: '/pages/index/index' });
        } else if (recheck) {
          // 复核失败：保留原错误提示，仍可手动刷新
        } else {
          this.setData({ message: '加载失败，请刷新重试' });
        }
      }
    });
  },

  refresh() {
    this.loadPending();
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
    const gen = ++this._actionGen;   // 动作代次：新动作使旧 confirm/reject 回包失效（Sol 复审 P1）
    request({
      url: '/api/auth/login-confirmation/confirm',
      method: 'POST',
      data: { code },
      success: () => {
        if (gen !== this._actionGen) return;   // 期间已有更新动作 → 旧回包不写任何状态
        this._pendingGen++;   // 终态变化：在途复核/拉取一律失效（Sol 复审 P1）
        this.setData({ confirming: false, card: null, code: '', terminal: 'confirmed' });
        setTimeout(() => this.loadPending(), 1500);   // 终态展示后回空态
      },
      fail: res => {
        if (gen !== this._actionGen) return;   // 期间已有更新动作 → 旧回包不写任何状态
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
    if (this.data.confirming) return;   // confirm 在途 → 阻止拒绝（按钮 disabled + 方法守卫，Sol 复审 P1）
    const gen = ++this._actionGen;   // 动作代次：新动作使旧 confirm/reject 回包失效（Sol 复审 P1）
    request({
      url: '/api/auth/login-confirmation/reject',
      method: 'POST',
      success: data => {
        if (gen !== this._actionGen) return;   // 期间已有更新动作 → 旧回包不写任何状态
        this._pendingGen++;   // 终态变化：在途复核/拉取一律失效（Sol 复审 P1）
        this.setData({ card: null, terminal: data.rejected ? 'rejected' : 'none' });
        setTimeout(() => this.loadPending(), 1500);
      },
      fail: res => {
        if (gen !== this._actionGen) return;   // 期间已有更新动作 → 旧回包不写任何状态
        if (res.statusCode === 401) {
          wx.reLaunch({ url: '/pages/index/index' });
        } else {
          this.setData({ message: '拒绝失败，请重试' });
        }
      }
    });
  }
});
