const read = require('../../utils/member-read.js');
const request = require('../../utils/request.js');
const config = require('../../config.js');
const valid = x => typeof x === 'string' && /^[1-9][0-9]{0,18}$/.test(x);
const blankStep = () => ({ title: '', days: '0', durationMinutes: '30' });
const blank = () => ({ title: '', firstExpectedDate: '', note: '', actualCompletedDate: '', steps: [blankStep()] });
const names = { TEMPLATE_CREATE: '建立模板', TEMPLATE_UPDATE: '修改模板', PLAN_CREATE: '建立个人安排', PLAN_UPDATE: '调整个人安排', COMPLETE: '确认步骤完成' };
Page({
  ...read,
  data: { selectedPerson:null,state: 'loading', busy: false, member: true, templates: false, view: 'list', items: [], detail: null, form: blank(), unknown: false, errorMessage: '', successMessage: '', templateOptions: [], templateIndex: 0, historyExpanded: false, history: [], filter: 'ALL' },
  onLoad(o = {}) { this.init(o);this._member = o.member === '1';this._templates = o.templates === '1' && !this._member;this._id = valid(o.id) ? o.id : '';this._patient = valid(o.patientId) ? o.patientId : '';this._view = this._id ? 'detail' : o.action === 'new' ? 'form' : 'list';this._scope = '';this._pending = null;this._formLoaded = false;this.setData({ member: this._member, templates: this._templates, view: this._view, patientScope:!!this._patient }); },
  clear() { read.clear.call(this);this.setData({ selectedPerson:null,scope: null, detail: null, history: [], unknown: false, templateOptions: [] }); },
  onShow() { this._visible = true;this._navigating = false;this.reload(); },
  base() { return this._member ? '/api/member' : '/api/clinic'; },
  suffixFor(extra = {}) { const args = { member: this._member ? '1' : '0', ...extra };if (this._scene) args.scene = this._scene;return '?' + Object.keys(args).map(k => k + '=' + encodeURIComponent(args[k])).join('&'); },
  reload() {
    const ctx = this.begin();if (!ctx) return;
    this.get(ctx, this.base() + '/appointment-context', scope => {
      if (!valid(scope.actorId) || !valid(scope.tenantId) || (this._member ? scope.role !== 'MEMBER' || !valid(scope.patientId) : !['OWNER','FRONTDESK'].includes(scope.role))) { this.setData({ state: 'expired', busy: false, errorMessage: '无法核对当前身份。' });return; }
      if(this._member)this.get(ctx,'/api/member/me',me=>{
        if(me.patientId!==scope.patientId){this.stop();this.clear();this.setData({state:'expired',busy:false,errorMessage:'就诊人已变化，请回首页重新选择。'});return;}
        this.setData({selectedPerson:{name:me.name,proxy:!!me.proxy}});
      });
      const key = (this._member?'visit-plan-pending-v2:':'visit-plan-pending:') + scope.actorId + ':' + scope.tenantId + ':' + scope.role + (this._member?':'+scope.patientId:'');
      if (this._scope && this._scope !== key) { this._id = '';this._patient = '';this._view = 'list';this._formLoaded = false;this.setData({form:blank(),historyExpanded:false,successMessage:'',patientScope:false}); }
      this._scope = key;this.setData({ scope });
      try { this._pending = wx.getStorageSync(key) || null; } catch (_) { this.setData({ state: 'error', busy: false, errorMessage: '无法读取上次提交，请重试。' });return; }
      if (this._pending) {
        const p = this._pending;
        if (p.scope !== key || !['template-create','template-update','plan-create','plan-update','complete'].includes(p.action) || !p.body || typeof p.body.operationId !== 'string' || (p.id && !valid(p.id)) || (p.patient && !valid(p.patient))) { this.setData({ state: 'error', busy: false, errorMessage: '上次提交无法核对，请联系诊所。' });return; }
        this._id = p.id;this._patient = p.patient;this._templates = p.action.startsWith('template-');this._view = 'form';this._formLoaded = true;this.setData({ form: p.form, formKind: p.action, unknown: true });
      }
      this.setData({ member: this._member, templates: this._templates, view: this._view, patientScope:!!this._patient });
      if (this._templates && this._member) { this.setData({ state: 'expired', busy: false, errorMessage: '客户不能维护公共模板。' });return; }
      if (this._id) this.loadDetail(ctx);else if (this._view === 'form') {
        if (this._member || (!this._templates && !this._patient)) { this.setData({ state: 'error', busy: false, errorMessage: '请先从客户资料选择要建立计划的客户。' });return; }
        if (!this._formLoaded) { this._formLoaded = true;this.setForm(blank());this.setData({ formKind: this._templates ? 'template-create' : 'plan-create' }); }
        if (!this._templates && !this._pending) this.loadTemplates(ctx);else this.finishRead(ctx);
      } else this.loadList(ctx);
    });
  },
  finishRead(ctx) { if (this.owns(ctx)) this.setData({ state: 'ready', busy: false, unknown: !!this._pending, ...(this._pending ? { errorMessage: '请核对原操作，不要重新建立安排。' } : {}) }); },
  loadList(ctx, cursor = null) {
    let path = this._templates ? '/api/clinic/visit-templates' : this.base() + '/plans?filter=' + this.data.filter;
    if (!this._templates && !this._member && this._patient) path += '&patientId=' + this._patient;
    if (cursor) path += (path.includes('?') ? '&' : '?') + 'cursor=' + encodeURIComponent(cursor);
    this.get(ctx, path, value => { this.setData({ items: (cursor ? this.data.items : []).concat(value.items.map(p => this.display(p))), hasMore: value.hasMore, nextCursor: value.nextCursor });this.finishRead(ctx); });
  },
  display(p) { const current = (p.steps || []).find(s => s.id === p.currentStepId);return { ...p, current, statusText: p.state === 'COMPLETE' ? '计划已完成' : '进行中' }; },
  loadDetail(ctx, beforeId = null) {
    this.get(ctx, (this._templates ? '/api/clinic/visit-templates/' : this.base() + '/plans/') + this._id + (beforeId ? '?beforeId=' + beforeId : ''), value => {
      this.setData({ detail: this.display(value), history: beforeId ? this.data.history.concat(value.history || []) : value.history || [] });
      if (!this._member && value.patientId){this._patient=value.patientId;this.setData({patientScope:true});}
      this.setData({ history: this.data.history.map(h => ({ ...h, label: names[h.action], at: h.recordedAt.replace('T',' ').slice(0,16), actorLabel: h.actorRole === 'OWNER' ? '老板' : '牙医' })) });
      this.finishRead(ctx);
    });
  },
  loadTemplates(ctx, cursor = null) { this.get(ctx, '/api/clinic/visit-templates' + (cursor ? '?cursor=' + encodeURIComponent(cursor) : ''), value => { this.setData({ templateOptions: (cursor ? this.data.templateOptions : [{ id: '', title: '从空白建立' }]).concat(value.items), templateMore: value.hasMore, templateCursor: value.nextCursor });this.finishRead(ctx); }); },
  moreTemplates() { if (!this.data.busy && this.owns(this._ctx) && this.data.templateMore) { this.setData({ busy: true });this.loadTemplates(this._ctx,this.data.templateCursor); } },
  more() { if (!this.data.busy && this.owns(this._ctx) && this.data.hasMore) { this.setData({ busy: true });this.loadList(this._ctx,this.data.nextCursor); } },
  moreHistory() { if (!this.data.busy && this.owns(this._ctx) && this.data.detail.historyHasMore) { this.setData({ busy: true });this.loadDetail(this._ctx,this.data.detail.nextHistoryId); } },
  open(e) { const id = e.currentTarget.dataset.id;if (valid(id) && this.owns(this._ctx) && !this.data.busy) this.move('/pages/visit-plans/visit-plans' + this.suffixFor({ id, ...(this._templates ? { templates:'1' } : {}) })); },
  startNew() { if (this.owns(this._ctx) && !this.data.busy && !this._member) this.move('/pages/visit-plans/visit-plans' + this.suffixFor({ action:'new', ...(this._templates ? { templates:'1' } : { patientId:this._patient }) })); },
  startEdit() { if (this.data.busy || !this.owns(this._ctx) || this._member || !this.data.detail) return;const ctx=this.begin(false);this._view='form';this._formLoaded=true;const d=this.data.detail;this.setData({ view:'form', formKind:this._templates?'template-update':'plan-update', errorMessage:'' });this.setForm({ title:d.title, firstExpectedDate:d.firstExpectedDate||'', note:'', templateId:d.templateId, templateVersion:d.templateVersion, steps:d.steps.map(s=>({...s, locked:!!s.actualCompletedDate})) });this.finishRead(ctx); },
  startComplete() { if (this.data.busy || !this.owns(this._ctx) || this._member || !this.data.detail.currentStepId) return;const ctx=this.begin(false);this._view='form';this._formLoaded=true;this.setData({view:'form',formKind:'complete', form:{...blank(),actualCompletedDate:''},errorMessage:''});this.finishRead(ctx); },
  chooseTemplate(e) { if (this.data.busy || this._pending || !this.owns(this._ctx)) return;const index=Number(e.detail.value), item=this.data.templateOptions[index];if (!item) return;this.setData({templateIndex:index});if (!item.id) { this.setForm(blank());return; }const ctx=this.begin(false);this.get(ctx,'/api/clinic/visit-templates/'+item.id,t=>{this.setForm({ ...blank(), title:t.title, templateId:t.id, templateVersion:t.version, steps:t.steps.map(s=>({...s})) });this.finishRead(ctx);}); },
  setForm(form) {
    let anchor=form.firstExpectedDate||'';
    const steps=(form.steps||[]).map((s,i)=>{if (i && anchor && /^\d+$/.test(s.days)) { const d=new Date(anchor+'T00:00:00Z');d.setUTCDate(d.getUTCDate()+Number(s.days));anchor=Number.isFinite(d.getTime()) && d.getUTCFullYear()<=9999?d.toISOString().slice(0,10):''; }const result={...s,previewDate:anchor};if(s.actualCompletedDate)anchor=s.actualCompletedDate;return result;});this.setData({form:{...form,steps}});
  },
  onField(e) { if(this.data.busy||this._pending||!this.owns(this._ctx))return;const key=e.currentTarget.dataset.field;if(['title','firstExpectedDate','note','actualCompletedDate'].includes(key))this.setForm({...this.data.form,[key]:e.detail.value}); },
  onStep(e) { if(this.data.busy||this._pending||!this.owns(this._ctx))return;const {index,field}=e.currentTarget.dataset;if(!['title','days','durationMinutes'].includes(field))return;const steps=this.data.form.steps.map(s=>({...s}));if(!steps[index] || steps[index].locked || (Number(index)===0 && field==='days'))return;steps[index][field]=e.detail.value;this.setForm({...this.data.form,steps}); },
  addStep() { if(!this.data.busy&&!this._pending&&this.owns(this._ctx)&&this.data.form.steps.length<50)this.setForm({...this.data.form,steps:this.data.form.steps.concat(blankStep())}); },
  removeStep(e) { if(this.data.busy||this._pending||!this.owns(this._ctx))return;const index=Number(e.currentTarget.dataset.index), steps=this.data.form.steps.map(s=>({...s}));if(!steps[index] || steps[index].locked || steps[index].hasAppointments || steps.length<=1)return;steps.splice(index,1);steps[0].days='0';this.setForm({...this.data.form,steps}); },
  submit() {
    if (this.data.busy || this._pending || !this.owns(this._ctx) || this._member)return;
    const f=this.data.form, kind=this.data.formKind,d=this.data.detail;let body,message;
    if(kind==='complete'){if(!/^\d{4}-\d{2}-\d{2}$/.test(f.actualCompletedDate)){this.setData({errorMessage:'请选择实际完成日期。'});return;}body={expectedVersion:d.version,stepId:d.currentStepId,actualCompletedDate:f.actualCompletedDate,confirmed:true};message='确认这一步实际完成于 '+f.actualCompletedDate+'？'+(d.bookedAppointment?'该计划仍有待来诊预约，本次不会结束或移动原预约。':'本次不会自动建立下一次预约。');}
    else {
      if(!f.title.trim() || !f.steps.length || f.steps.some((s,i)=>!s.title.trim() || !/^\d+$/.test(s.days) || (i===0 && s.days!=='0') || !/^[1-9]\d*$/.test(s.durationMinutes) || Number(s.days)>2147483647 || Number(s.durationMinutes)>2147483647)){this.setData({errorMessage:'请核对名称、非负整数间隔及正整数分钟；首步间隔为0。'});return;}
      body={title:f.title.trim(),steps:f.steps.map(s=>({...((kind==='plan-update' && s.id)?{id:s.id}:{}),title:s.title.trim(),days:s.days,durationMinutes:s.durationMinutes}))};
      if(!this._templates)body.firstExpectedDate=f.firstExpectedDate||null;
      if(kind==='plan-create' && f.templateId){body.templateId=f.templateId;body.expectedTemplateVersion=f.templateVersion;}
      if(kind.endsWith('update'))body.expectedVersion=d.version;
      if(kind==='plan-update'){if(!f.note.trim()){this.setData({errorMessage:'请填写调整原因。'});return;}body.note=f.note.trim();}
      message=this._templates?'确认保存公共模板？已有客户安排保持不变。':'确认保存个人安排及预览中的预计日期？已有预约保持原时间和时长，不会自动建立预约。';
    }
    const ctx=this._ctx;this.setData({busy:true});wx.showModal({title:'核对来诊安排',content:message,success:r=>{if(!this.owns(ctx))return;if(!r.confirm){this.setData({busy:false});return;}const p={scope:this._scope,action:kind,id:this._id,patient:this._patient,form:JSON.parse(JSON.stringify(f)),body:{...body,operationId:'plan-'+Date.now()+'-'+Math.random().toString(36).slice(2)}};try{wx.setStorageSync(this._scope,p);}catch(_){this.setData({busy:false,errorMessage:'无法保存提交编号，本次未发送。'});return;}this._pending=p;this.sendPending();},fail:()=>{if(this.owns(ctx))this.setData({busy:false,errorMessage:'未能打开确认，请重试。'});}});
  },
  reconcile() { if (!this.data.busy && this.owns(this._ctx) && this._pending)this.sendPending(); },
  pendingMessage(message) { this.setData({state:'ready',busy:false,unknown:true,errorMessage:message}); },
  sendPending() {
    const p=this._pending;if(!p || p.scope!==this._scope || !this.owns(this._ctx))return;const ctx=this.begin(false);
    const path=p.action==='template-create'?'/api/clinic/visit-templates':p.action==='template-update'?'/api/clinic/visit-templates/'+p.id:p.action==='plan-create'?'/api/clinic/patients/'+p.patient+'/plans':'/api/clinic/plans/'+p.id+(p.action==='complete'?'/complete-current':'');
    request({url:path,method:'POST',data:p.body,isCurrent:()=>this.owns(ctx),success:value=>{if(!this.owns(ctx))return;try{wx.removeStorageSync(this._scope);}catch(_){this.pendingMessage('已保存，但本地核对标记未清除，请核对原提交。');return;}this._pending=null;this._id=value.id;this._view='detail';this.setData({view:'detail',unknown:false,successMessage:'来诊安排已保存。',errorMessage:'',form:blank()});this.reload();},fail:res=>{if(res.statusCode===401 && this._visible && this._ctx===ctx && !wx.getStorageSync(config.storage.token))ctx.token='';if(!this.owns(ctx))return;if([401,403].includes(res.statusCode)){this.clear();this.setData({state:'expired',errorMessage:'访问已失效，重新进入后核对原操作。'});return;}if(res.statusCode>0 && res.statusCode<500){try{wx.removeStorageSync(this._scope);}catch(_){this.pendingMessage('请先核对原提交。');return;}this._pending=null;this.setData({state:'ready',busy:false,unknown:false,errorMessage:res.data&&res.data.message||'本次未保存，请重新核对。'});}else this.pendingMessage('保存结果待核对，请使用原操作，不要重新建立安排。');}});
  },
  refreshVersion() { if(this.data.busy || this._pending || !this._id || !this.owns(this._ctx))return;const ctx=this.begin(false);this.loadDetail(ctx); },
  cancelForm() { if(this.data.busy)return;if(this._pending){this.back();return;}this.stop();if(this._id){this._view='detail';this.setData({view:'detail',form:blank(),errorMessage:''});this.reload();}else this.back(); },
  toggleHistory() { if(!this.data.busy && this.owns(this._ctx))this.setData({historyExpanded:!this.data.historyExpanded}); },
  book() { const p=this.data.detail;if(!p || !p.currentStepId || p.bookedAppointment || this.data.busy || !this.owns(this._ctx))return;this.move('/pages/appointments/appointments'+this.suffixFor({action:'book',planId:p.id,...(!this._member?{patientId:this._patient}:{})})); },
  openBooked() { const p=this.data.detail;if(p&&p.bookedAppointment&&this.owns(this._ctx)&&!this.data.busy)this.move('/pages/appointments/appointments'+this.suffixFor({id:p.bookedAppointment.id})); },
  visits() { if(this.owns(this._ctx)&&!this.data.busy)this.move('/pages/appointments/appointments'+this.suffixFor(!this._member&&this._patient?{patientId:this._patient}:{})); },
  goEntry() { this.move(this._member?'/pages/member/member'+this.suffix():'/pages/index/index','reLaunch'); },
  goHome() { if(this._member)read.goHome.call(this);else this.move('/pages/workbench/workbench','reLaunch'); }
});
