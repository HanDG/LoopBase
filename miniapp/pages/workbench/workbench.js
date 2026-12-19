const config = require('../../config.js');
const request = require('../../utils/request.js');
const ui = require('../../utils/clinic-ui.js');

Page({
  data: {
    state: 'loading',
    tenantName: '',
    roleType: '',
    isOwner: false,
    canConfirmLogin: false,
    returning: false,
    errorMessage: '',
    area: 'today', todayLabel: '',
    followupSummary:null,followupError:'',exchangeCount: null, briefing: null, briefingAllowed: false, briefingError: '', aiScope: '', aiRevision: 0
  },

  _flowGen: 0,
  _visible: false,
  _areaToken: '',

  onShow() {
    this._visible = true;
    const token = wx.getStorageSync(config.storage.token) || '';
    const area = token && token === this._areaToken ? this.data.area : 'today';
    this._areaToken = token;
    this.setData({ returning: false, area, todayLabel: ui.chinaDate() });
    this.loadWorkbench();
  },

  onHide() {
    this._invalidate();
  },

  onUnload() {
    this._invalidate();
  },

  _stopAi() { const ai = this.selectComponent && this.selectComponent('#aiSummary'); if (ai) ai.invalidate(); },
  _invalidate() {
    this._stopAi();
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
    this._stopAi();
    const token = wx.getStorageSync(config.storage.token);
    const gen = ++this._flowGen;
    if (!token) {
      wx.reLaunch({ url: '/pages/index/index' });
      return;
    }
    this.setData({ state: 'loading', errorMessage: '', tenantName: '', roleType: '',
      isOwner: false, canConfirmLogin: false, visitSummary: null, visitError: '', followupSummary:null,followupError:'',exchangeCount:null, briefing:null, briefingAllowed:false, briefingError:'',aiScope:'',aiRevision:gen });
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
        this.loadBriefing(gen,token);this.loadFollowups(gen,token);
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

  loadFollowups(gen,token){this.setData({followupSummary:null,followupError:''});request({url:'/api/clinic/followups/summary',capturedToken:token,isCurrent:()=>this._isCurrent(gen,token),success:r=>{if(this._isCurrent(gen,token))this.setData({followupSummary:r});},fail:r=>{if(this._canHandleFailure(r,gen,token))this.setData({followupSummary:null,followupError:'回访事项暂时无法读取，请进入回访页重新核对。',...([401,403].includes(r.statusCode)?{state:'error',errorMessage:'诊所访问已变化，请重新进入。'}:{})});}});},
  openFollowups(e){if(this._visible&&this.data.state==='ready'){const id=e.currentTarget.dataset.id||'',action=e.currentTarget.dataset.new==='1';this._invalidate();wx.navigateTo({url:'/pages/followups/followups'+(id?'?id='+id:action?'?action=new':'')});}},
  loadExchangeBell(gen, token) {
    this.setData({ exchangeCount: null });
    request({ url: '/api/clinic/exchange-context', capturedToken: token, isCurrent: () => this._isCurrent(gen, token), success: value => {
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
  loadBriefing(gen,token){
    request({url:'/api/clinic/briefing-context',isCurrent:()=>this._isCurrent(gen,token),success:scope=>{
      if(!this._isCurrent(gen,token))return;
      this.setData({briefingAllowed:scope.allowBriefing,aiScope:scope.actorId+':'+scope.tenantId+':'+scope.role});
      if(!scope.allowBriefing){this.loadVisits(gen,token);if(this.data.isOwner)this.loadExchangeBell(gen,token);return;}
      request({url:'/api/clinic/briefing',isCurrent:()=>this._isCurrent(gen,token),success:value=>{if(this._isCurrent(gen,token))this.setData({briefing:value,briefingError:'',exchangeCount:this.data.isOwner?value.requestsCount:null});},fail:res=>{
        if(!this._canHandleFailure(res,gen,token))return;
        this.setData({briefing:null,briefingError:'事实摘要暂时无法读取，请重新核对。',visitError:'当天安排暂时无法读取，请从预约页核对。',...([401,403].includes(res.statusCode)?{briefingAllowed:false,state:'error',errorMessage:'查看权限已变化，请重新进入。'}:{})});
        if(this.data.isOwner&&![401,403].includes(res.statusCode))this.loadExchangeBell(gen,token);
      }});
    },fail:res=>{if(this._canHandleFailure(res,gen,token)){this.setData({briefing:null,briefingError:'暂时无法核对简报查看权限。',visitError:'当天安排暂时无法读取，请从预约页核对。',...([401,403].includes(res.statusCode)?{state:'error',errorMessage:'诊所访问已变化，请重新进入。'}:{})});if(this.data.isOwner&&![401,403].includes(res.statusCode))this.loadExchangeBell(gen,token);}}});
  },
  openBriefing(e){if(this._visible&&this.data.state==='ready'){const section=e.currentTarget.dataset.section||'',settings=e.currentTarget.dataset.settings==='1';this._invalidate();wx.navigateTo({url:'/pages/briefing/briefing'+(settings?'?settings=1':section?'?section='+section:'')});}},
  openBriefPatient(e){const id=String(e.currentTarget.dataset.id||'');if(this._visible&&this.data.state==='ready'&&/^[1-9][0-9]{0,18}$/.test(id)){this._invalidate();wx.navigateTo({url:'/pages/patients/patients?id='+id});}},
  openVisits() { if (this._visible && this.data.state === 'ready') { this._invalidate();wx.navigateTo({ url: '/pages/appointments/appointments' }); } },
  openVisit(e) {
    const id = String(e.currentTarget.dataset.id || '');
    if (this._visible && this.data.state === 'ready' && /^[1-9][0-9]{0,18}$/.test(id)) {
      this._invalidate(); wx.navigateTo({ url: '/pages/appointments/appointments?id=' + id });
    }
  },
  showArea(e) {
    const area = e.currentTarget.dataset.area;
    if (this._visible && this.data.state === 'ready' && ['today', 'more'].includes(area)) this.setData({ area });
  },
  openTemplates() { if(this._visible&&this.data.state==='ready'){this._invalidate();wx.navigateTo({url:'/pages/visit-plans/visit-plans?templates=1'});} },
  openNotices() { if (this._visible && this.data.isOwner && this.data.state === 'ready') { this._invalidate();wx.navigateTo({ url: '/pages/notices/notices?member=0' }); } },
  openExchanges() {
    if (!this._visible || !this.data.isOwner || this.data.state !== 'ready') return;
    this._invalidate();wx.navigateTo({ url: '/pages/exchanges/exchanges' });
  },

  backToTenants() {
    if (this.data.returning) return;
    this._stopAi();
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
    if (this.data.isOwner) { this._invalidate();wx.navigateTo({ url: '/pages/staff/staff' }); }
  },
  openPointSettings() {
    if (this._visible && this.data.state === 'ready' && this.data.isOwner) { this._invalidate();wx.navigateTo({ url: '/pages/points/points?settings=1' }); }
  },

  openPatients() {
    if (this.data.state === 'ready') { this._invalidate();wx.navigateTo({ url: '/pages/patients/patients' }); }
  },

  registerPatient() {
    if (this.data.state === 'ready') { this._invalidate();wx.navigateTo({ url: '/pages/patients/patients?action=new' }); }
  },

  openProfile() {
    this._invalidate();
    wx.navigateTo({ url: '/pages/profile/profile' });
  }
});
