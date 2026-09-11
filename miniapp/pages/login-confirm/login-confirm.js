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
 *
 * 异步状态机契约（2026-09-11 收口）：
 *   1) confirm/reject 全局互斥——data.busy 为共享处理中：任一动作在途时，另一动作与
 *      同动作重复点击均不发第二个请求（WXML disabled + 两个 handler 内同步守卫双保险）；
 *      仅当前动作自己的 success/fail 回包可解除 busy。
 *   2) 动作代次 _actionGen——每次合法动作发起自增并捕获；过期动作回包直接返回：
 *      不写 data、不触发复核、不 reLaunch、不清当前动作的处理中状态。
 *   3) 拉取/复核代次 _pendingGen——保护初始拉取、刷新与 400 后复核；动作成功使其失效；
 *      旧 pending 的 success/fail/401 不得覆盖终态、不得复活卡片、不得跳转。
 *   4) 终态后 1.5s 回空态刷新保存 timer 句柄；onHide/onUnload 取消 timer 并推进双代次
 *      使在途回包全部失效；重显以服务端事实重新拉取，不复用离开前的异步回包。
 */
Page({
  data: {
    card: null,
    code: '',
    busy: false,     // 共享处理中：confirm/reject 互斥（两按钮绑定禁用 + 方法守卫）
    message: '',
    terminal: ''     // '' | confirmed | rejected | none | failed
  },

  // 拉取/复核代次：每次发起自增，回调只认捕获值（契约 3）
  _pendingGen: 0,

  // 动作代次：confirm/reject 共用，每次合法动作发起自增并捕获（契约 2）
  _actionGen: 0,

  _visible: false,      // 页面可见性（onShow/onHide/onUnload 维护，契约 4）
  _refreshTimer: null,  // 终态后回空态的 1.5s 刷新定时器句柄（契约 4）

  onShow() {
    this._visible = true;
    this.setData({ busy: false });   // 新可见会话复位处理中；离开前在途动作回包已由代次丢弃
    this.loadPending();              // 以服务端事实重新拉取，不复用离开前的异步回包
  },

  onHide() {
    this._invalidate();
  },

  onUnload() {
    this._invalidate();
  },

  /** 页面不可见：取消终态刷新定时器；推进双代次使在途 pending/action 回包全部失效。 */
  _invalidate() {
    this._visible = false;
    if (this._refreshTimer) {
      clearTimeout(this._refreshTimer);
      this._refreshTimer = null;
    }
    this._pendingGen++;
    this._actionGen++;
  },

  /** 拉取待确认事务。recheck=true（confirm 失败后的复核）：不清空错误提示；
   *  且若事务已收口（无待确认）→ 进入 failed 终态反馈而非通用空态（Sol 复审 P2）。 */
  loadPending(recheck) {
    if (!recheck) this.setData({ message: '' });
    const gen = ++this._pendingGen;
    request({
      url: '/api/auth/login-confirmation/pending',
      success: data => {
        if (gen !== this._pendingGen) return;   // 已确认/拒绝/新拉取/页面隐藏 → 旧回包丢弃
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
        if (gen !== this._pendingGen) return;   // 旧 pending 的失败/401 同样不写状态、不跳转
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
    if (this.data.busy) return;   // 共享处理中：confirm/reject 互斥 + 防重入（契约 1）
    const code = this.data.code;
    if (!/^\d{6}$/.test(code)) {
      this.setData({ message: '请输入 6 位确认码' });
      return;
    }
    this.setData({ busy: true, message: '' });
    const gen = ++this._actionGen;   // 动作代次（契约 2）
    request({
      url: '/api/auth/login-confirmation/confirm',
      method: 'POST',
      data: { code },
      success: () => {
        if (gen !== this._actionGen) return;   // 过期回包：不写状态、不触发复核、不清处理中
        this._pendingGen++;                    // 终态变化：在途 pending/复核失效（契约 3）
        this.setData({ busy: false, card: null, code: '', terminal: 'confirmed' });
        this._scheduleRefresh();               // 终态展示 1.5s 后回空态（契约 4）
      },
      fail: res => {
        if (gen !== this._actionGen) return;   // 过期回包：不写状态、不触发复核、不清处理中
        this.setData({ busy: false });
        if (res.statusCode === 401) {
          wx.reLaunch({ url: '/pages/index/index' });
        } else if (res.statusCode === 400 && res.data && res.data.message) {
          // 服务端统一 400（错码 / 已达上限 / 事务已收口，无法从错误码区分）→ 保留错误提示并
          // 复核待确认：若事务已 VOIDED，pending 为空 → 稳定进入 failed 终态反馈（Terra P2）
          this.setData({ message: res.data.message });
          this.loadPending(true);
        } else {
          this.setData({ message: '网络或服务异常，请重试' });
        }
      }
    });
  },

  reject() {
    if (this.data.busy) return;   // 共享处理中：confirm 在途或重复点击均阻止（契约 1）
    this.setData({ busy: true });
    const gen = ++this._actionGen;   // 动作代次（契约 2）
    request({
      url: '/api/auth/login-confirmation/reject',
      method: 'POST',
      success: data => {
        if (gen !== this._actionGen) return;   // 过期回包：不写状态、不清处理中
        this._pendingGen++;                    // 终态变化：在途 pending/复核失效（契约 3）
        this.setData({ busy: false, card: null, terminal: data.rejected ? 'rejected' : 'none' });
        this._scheduleRefresh();
      },
      fail: res => {
        if (gen !== this._actionGen) return;   // 过期回包：不写状态、不清处理中
        this.setData({ busy: false });
        if (res.statusCode === 401) {
          wx.reLaunch({ url: '/pages/index/index' });
        } else {
          this.setData({ message: '拒绝失败，请重试' });
        }
      }
    });
  },

  /** 终态展示 1.5s 后回到空态：仅当页面仍可见且仍处于同一终态流程才拉取。 */
  _scheduleRefresh() {
    this._refreshTimer = setTimeout(() => {
      this._refreshTimer = null;
      if (!this._visible) return;   // 已隐藏/卸载 → 不发 /pending、不 setData
      const t = this.data.terminal;
      if (t !== 'confirmed' && t !== 'rejected' && t !== 'none') return;   // 终态流程已变
      this.loadPending();
    }, 1500);
  }
});
