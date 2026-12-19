const config = require('../../config.js');
const request = require('../../utils/request.js');
const ui = require('../../utils/clinic-ui.js');
const contactAction = require('../../utils/contact-action.js');
const emptyForm = () => ({ name: '', phone: '', contactName:'', contactId:null, relationship:'SELF', note: '', contactDate: '', referrerId: null,
  referralDate: '', historical: false, reason: '', dateSpecified: false, expectedContactVersion: '', expectedContactDate: '' });
const relationships = [{value:'SELF',label:'本人'},{value:'PARENT',label:'父母 / 监护人'},{value:'FAMILY',label:'其他家属'},{value:'OTHER',label:'其他联系人'}];
const roles = { OWNER: '老板', FRONTDESK: '牙医', MEMBER: '客户本人' };

Page({
  data: { registrationDetails:false,contactLookupOpen:false,contactManagement:false,summaryOpen:false,state: 'loading', view: 'list', tab: 'overview', query: '', patients: [], patient: null,
    preferences:[{value:"UNSPECIFIED",label:"联系偏好未记录"},{value:"ALLOWED",label:"可联系"},{value:"DO_NOT_CONTACT",label:"不希望主动联系"}],preferenceIndex:0,relationships, relationshipIndex:0, contactOptions:[{id:null,label:'新建联系人 / 暂不填写'}], contactIndex:0, contactQuery:'', familyContactLookupOpen:false, familyContactOptions:[{id:null,label:'新建联系人'}], familyContactIndex:0, familyContactQuery:'', familyForm:null, familyRelationIndex:2, familyUnknown:false, familyShared:false, history: [], form: emptyForm(), mode: 'create', busy: false, unknown: false,
    errorMessage: '', successMessage: '', coverageText: '', hasMore: false,
    referrerQuery: '', referrerOptions: [{ id: null, label: '暂不登记推荐人' }], referrerIndex: 0,
    existingId: null, tenantName: '', actorLabel: '', isOwner: false, memberAccess: null,
    grants:[],grantForm:null,grantUnknown:false,grantCandidates:[],grantContactOptions:[],grantContactIndex:0,grantCandidateIndex:0,grantTypeIndex:0,grantTypes:[{value:'PROXY',label:'家属：仅来诊安排'},{value:'SELF',label:'本人：含本人积分与兑现'}],grantReasonPresets:['诊所现场核实本人','诊所现场核实家长/家属','电话确认暂停访问'],accessEditing: false, accessAction: '', accessReason: '', accessUnknown: false, legacyWarning: '', aiScope: '', aiRevision: 0, noteExpanded: false },
  _generation: 0,
  _visible: false,
  _scope: '',
  _verifiedToken: '',
  _pending: null,

  onLoad(options) { this._startNew = options && options.action === 'new'; this._initialId=options&&/^[1-9][0-9]{0,18}$/.test(options.id||'')?options.id:''; },
  onShow() {
    this._visible = true;
    this._verifiedToken = '';
    this._pending=null;this._accessPending=null;this._familyPending=null;this._grantPending=null;
    const token = wx.getStorageSync(config.storage.token);
    this.setData({ state: 'loading', busy: false, errorMessage: '', patients: [], patient: null,
      history: [], form:emptyForm(), contactReview:null, unknown:false, legacyWarning:'', tenantName: '', actorLabel: '', isOwner: false, memberAccess: null, accessReason: '', accessEditing: false, accessUnknown: false });
    this._api('/api/clinic/briefing-context', 'GET', null, current => {
      const me={...current,kind:'TENANT',identityId:current.actorId,roleType:current.role};
      if (me.kind !== 'TENANT' || !['OWNER', 'FRONTDESK'].includes(me.roleType) || !me.identityId) {
        this.setData({ state: 'error', errorMessage: '请从诊所工作台进入客户资料。' }); return;
      }
      const scope = 'loopbase_patient_pending_v11:' + me.identityId + ':' + me.tenantId + ':' + me.roleType;
      const same = scope === this._scope;
      if (!same) this.setData({registrationDetails:false,contactLookupOpen:false,contactManagement:false,summaryOpen:false,contactOptions:[{id:null,label:'新建联系人 / 暂不填写'}],contactIndex:0,contactQuery:'',familyContactLookupOpen:false,familyContactOptions:[{id:null,label:'新建联系人'}],familyContactIndex:0,familyContactQuery:'',referrerOptions:[{id:null,label:'暂不登记推荐人'}],referrerIndex:0});
      this._scope = scope;
      this.setData({aiScope:me.identityId+':'+me.tenantId+':'+me.roleType,aiRevision:this._generation});
      this._verifiedToken = token;
      this.setData({ state: 'ready', tenantName: me.tenantName, actorLabel: roles[me.roleType], isOwner: me.roleType === 'OWNER' });
      try{this._accessPending = me.roleType === 'OWNER' ? wx.getStorageSync(scope + '_member_access') || null : null;
      this._pending = wx.getStorageSync(scope) || null;this._familyPending=wx.getStorageSync(scope+'_contacts')||null;this._grantPending=me.roleType==='OWNER'?wx.getStorageSync(scope+'_grants')||null:null;}catch(e){this._verifiedToken='';this.setData({state:'error',errorMessage:'无法读取本地待核对提交，请保留设备记录后重试。'});return;}
      this._legacyScope={actorId:me.identityId,tenantId:me.tenantId,role:me.roleType};
      this._checkLegacy(()=>{
        if(this._pending){this._restorePending();return;}
        if(this._familyPending){this.loadDetail(this._familyPending.patientId);return;}if(this._grantPending){this.loadDetail(this._grantPending.patientId);return;}
        if(this._accessPending){this.loadDetail(this._accessPending.patientId);return;}
        if(this._initialId){const id=this._initialId;this._initialId='';this.loadDetail(id);return;}
        if(same&&this.data.view==='form'&&this._formDraft){this.setData({form:this._formDraft});return;}
        if(same&&this._patientId&&this.data.view==='detail'){this.loadDetail(this._patientId,this.data.tab);return;}
        if(this._startNew&&!this._legacyBlocked){this._startNew=false;this.startNew();}
        else{this.setData({view:'list'});this.loadList();}
      });
    });
  },
  onHide() { this._formDraft=this.data.view==='form'?this.data.form:null;this._invalidate(); },
  onUnload() { this._invalidate(); },
  _stopAi() { const ai=this.selectComponent&&this.selectComponent('#aiSummary');if(ai)ai.invalidate(); },
  _invalidate() { this._stopAi();this._visible = false; this._verifiedToken = ''; this._generation++; this.setData({ memberAccess: null, accessReason: '', accessEditing: false, aiScope:'' }); },
  _hasScope() { return this._visible && !!this._verifiedToken && this._verifiedToken === wx.getStorageSync(config.storage.token); },
  _owns(gen, token) { return this._visible && gen === this._generation && wx.getStorageSync(config.storage.token) === token; },
  _api(path, method, data, success, failure) {
    this._stopAi();
    if (path !== '/api/clinic/briefing-context' && !this._hasScope()) return;
    const gen = ++this._generation, token = wx.getStorageSync(config.storage.token);
    if (!token) { wx.reLaunch({ url: '/pages/index/index' }); return; }
    request({ url: path, method, data, capturedToken:token, isCurrent: () => this._owns(gen, token),
      success: value => { if (this._owns(gen, token)) success(value); },
      fail: res => {
        const current = this._owns(gen, token) || (this._visible && gen === this._generation &&
          res.statusCode === 401 && !wx.getStorageSync(config.storage.token));
        if (!current) return;
        this.setData({ busy: false });
        if (res.statusCode === 401) { wx.reLaunch({ url: '/pages/index/index' }); return; }
        if (failure) failure(res);
        else this.setData({ state: 'error', errorMessage: res.data && res.data.message || '暂时无法读取，请重试。' });
      }
    });
  },
  onContactQuery(e){if(!this.data.busy&&!this.data.unknown)this.setData({contactQuery:e.detail.value});},
  findContacts(){if(!this._hasScope()||this.data.busy||this.data.unknown)return;this._api('/api/clinic/contacts?query='+encodeURIComponent(this.data.contactQuery.trim()),'GET',null,rows=>this.setData({contactOptions:[{id:null,label:'新建联系人 / 暂不填写'}].concat(rows.map(c=>({...c,label:c.name+' · '+(c.phone||'未留电话')+' · 关联'+c.linkedCount+'位客户'}))),contactIndex:0,form:{...this.data.form,contactId:null}}));},
  chooseContact(e){if(this.data.busy||this.data.unknown)return;const i=Number(e.detail.value),c=this.data.contactOptions[i];if(!c)return;this.setData({contactIndex:i,form:{...this.data.form,contactId:c.id,contactName:'',phone:''}});},
  chooseRelationship(e){if(this.data.busy||this.data.unknown)return;const i=Number(e.detail.value);if(!relationships[i])return;this.setData({relationshipIndex:i,form:{...this.data.form,relationship:relationships[i].value}});},
  startFamily(){if(!this._hasScope()||this.data.busy)return;if(this._familyPending){this.loadDetail(this._familyPending.patientId);return;}this._generation++;const hasExisting=!!(this.data.patient&&this.data.patient.contacts&&this.data.patient.contacts.length);this.setData({contactManagement:true,familyContactLookupOpen:false,familyContactOptions:[{id:null,label:'新建联系人'}],familyContactIndex:0,familyContactQuery:'',familyForm:{mode:'link',contactId:null,contactName:'',contactPhone:'',relationship:'FAMILY',primary:!hasExisting},familyRelationIndex:2,familyUnknown:false,errorMessage:''});},
  toggleFamilyContactLookup(){if(this._hasScope()&&!this.data.busy&&!this.data.familyUnknown)this.setData({familyContactLookupOpen:!this.data.familyContactLookupOpen});},
  onFamilyContactQuery(e){if(!this.data.busy&&!this.data.familyUnknown)this.setData({familyContactQuery:e.detail.value});},
  findFamilyContacts(){if(!this._hasScope()||this.data.busy||this.data.familyUnknown||!this.data.familyForm)return;this._api('/api/clinic/contacts?query='+encodeURIComponent(this.data.familyContactQuery.trim()),'GET',null,rows=>this.setData({familyContactOptions:[{id:null,label:'新建联系人'}].concat(rows.map(c=>({...c,label:c.name+' · '+(c.phone||'未留电话')+' · 关联'+c.linkedCount+'位客户'}))),familyContactIndex:0,familyForm:{...this.data.familyForm,contactId:null}}));},
  chooseFamilyContact(e){if(this.data.busy||this.data.familyUnknown||!this.data.familyForm)return;const i=Number(e.detail.value),c=this.data.familyContactOptions[i];if(!c)return;this.setData({familyContactIndex:i,familyForm:{...this.data.familyForm,contactId:c.id,contactName:'',contactPhone:''},errorMessage:''});},
  onFamilyPrimary(e){if(!this.data.busy&&!this.data.familyUnknown&&this.data.familyForm)this.setData({familyForm:{...this.data.familyForm,primary:!!e.detail.value}});},
  editFamily(e){if(!this._hasScope()||this.data.busy)return;if(this._familyPending){this.loadDetail(this._familyPending.patientId);return;}const c=this.data.patient.contacts.find(x=>x.id===e.currentTarget.dataset.id);if(!c)return;this._generation++;this.setData({contactManagement:true,familyForm:{mode:'edit',id:c.id,name:c.name,phone:c.phone,preference:c.preference,expectedVersion:c.version,linkedCount:c.linkedCount},preferenceIndex:Math.max(0,["UNSPECIFIED","ALLOWED","DO_NOT_CONTACT"].indexOf(c.preference)),familyShared:false,familyUnknown:false,errorMessage:''});},
  onFamilyField(e){if(!this._hasScope()||this.data.busy||this.data.familyUnknown||!this.data.familyForm)return;const key=e.currentTarget.dataset.field;if(!['name','phone','contactName','contactPhone'].includes(key))return;this.setData({familyForm:{...this.data.familyForm,[key]:e.detail.value}});},
  choosePreference(e){if(this.data.busy||this.data.familyUnknown)return;const i=Number(e.detail.value);if(!this.data.preferences[i])return;this.setData({preferenceIndex:i,familyForm:{...this.data.familyForm,preference:this.data.preferences[i].value}});},
  chooseFamilyRelationship(e){if(this.data.busy||this.data.familyUnknown)return;const i=Number(e.detail.value),r=relationships[i];if(r)this.setData({familyRelationIndex:i,familyForm:{...this.data.familyForm,relationship:r.value}});},
  onFamilyShared(e){if(!this.data.busy&&!this.data.familyUnknown)this.setData({familyShared:!!e.detail.value});},
  cancelFamily(){if(this.data.busy)return;this._generation++;this.setData({familyForm:null});},
  unlinkFamily(e){if(!this._hasScope()||this.data.busy)return;if(this._familyPending){this.loadDetail(this._familyPending.patientId);return;}const c=this.data.patient.contacts.find(x=>x.id===e.currentTarget.dataset.id);if(!c)return;const gen=this._generation,token=this._verifiedToken,pid=this._patientId;wx.showModal({title:'解除这位客户的联系人？',content:'其他客户的联系关系保留。',success:r=>{if(!this._owns(gen,token)||pid!==this._patientId||!r.confirm)return;this.setData({familyForm:{mode:'unlink',id:c.id,expectedVersion:c.linkVersion}});this.saveFamily();}});},
  saveFamily(){
    if(!this._hasScope()||this.data.busy||!this.data.familyForm)return;
    if(!this._familyPending){const f=this.data.familyForm,pid=this._patientId;const payload={operationId:Date.now().toString(36)+'_'+Math.random().toString(36).slice(2)+'_contacts'};let path='/api/clinic/patients/'+pid+'/contacts',method='POST';
      if(f.mode==='edit'){Object.assign(payload,{expectedVersion:f.expectedVersion,name:f.name,phone:f.phone,preference:f.preference,confirmedSharedChange:this.data.familyShared});path='/api/clinic/contacts/'+f.id;method='PUT';}
      else if(f.mode==='unlink'){payload.expectedVersion=f.expectedVersion;path+='/'+f.id+'/unlink';}
      else if(f.contactId){Object.assign(payload,{contactId:f.contactId,relationship:f.relationship,primary:!!f.primary});}
      else{const cname=String(f.contactName||'').trim(),cphone=String(f.contactPhone||'').trim();if(!cname){this.setData({errorMessage:'请填写联系人称呼，或选择已有联系人。'});return;}if(cphone&&!/^[0-9]{6,20}$/.test(cphone)){this.setData({errorMessage:'请输入正确的联系手机号。'});return;}Object.assign(payload,{contactName:cname,contactPhone:cphone,relationship:f.relationship,primary:f.primary!==false});}
      const pending={patientId:pid,path,method,payload,draft:f,options:this.data.familyContactOptions,index:this.data.familyContactIndex};try{wx.setStorageSync(this._scope+'_contacts',pending);}catch(e){this.setData({errorMessage:'无法保留提交，尚未发送。'});return;}this._familyPending=pending;
    }
    const p=this._familyPending;if(p.patientId!==this._patientId){this.loadDetail(p.patientId);return;}this.setData({busy:true,errorMessage:''});
    this._api(p.path,p.method,p.payload,()=>{try{wx.removeStorageSync(this._scope+'_contacts');if(wx.getStorageSync(this._scope+'_contacts'))throw Error('retained');}catch(e){this.setData({busy:false,familyUnknown:true,errorMessage:'联系人已保存，待核对记录未能清除，请核对上次保存，避免重复记录。'});return;}this._familyPending=null;this.setData({familyForm:null,familyUnknown:false,successMessage:'联系人已保存。'});this.loadDetail(p.patientId);},res=>{const unknown=res.statusCode===0||res.statusCode>=500||res.statusCode===403;if(!unknown){try{wx.removeStorageSync(this._scope+'_contacts');}catch(e){}this._familyPending=null;}this.setData({busy:false,familyUnknown:unknown,errorMessage:unknown?'结果尚未确认，请核对上次保存，避免重复记录。':res.data&&res.data.message||'未保存，请重新核对。'});});
  },
  onQuery(e) { this.setData({ query: e.detail.value }); },
  loadList() {
    if (!this._hasScope()) return;
    this.setData({ errorMessage: '', busy: true });
    this._api('/api/clinic/patients?query=' + encodeURIComponent(this.data.query.trim()), 'GET', null, data => {
      this.setData({ state: 'ready', view: 'list', patients: data.patients, coverageText: data.coverageText,
        hasMore: data.hasMore, busy: false });
    });
  },
  openPatient(e) { this.loadDetail(String(e.currentTarget.dataset.id)); },
  openExisting() { if (this.data.existingId) this.loadDetail(this.data.existingId); },
  openPoints(e) {
    if (!this._hasScope() || this.data.busy || !this._patientId) return;
    this._invalidate();
    wx.navigateTo({ url: '/pages/points/points?patientId=' + this._patientId + (e.currentTarget.dataset.source ? '&tab=source' : '') });
  },
  openFollowups(){if(!this._hasScope()||this.data.busy||!this._patientId)return;const id=this._patientId;this._invalidate();wx.navigateTo({url:'/pages/followups/followups?patientId='+id});},
  openPlans() { if(!this._hasScope()||this.data.busy||!this._patientId)return;const id=this._patientId;this._invalidate();wx.navigateTo({url:'/pages/visit-plans/visit-plans?patientId='+id}); },
  openVisits() {
    if (!this._hasScope() || this.data.busy || !this._patientId) return;
    const id = this._patientId;this._invalidate();wx.navigateTo({ url: '/pages/appointments/appointments?patientId=' + id });
  },
  loadDetail(id, tab = 'overview') {
    if (!this._hasScope()) return;
    this._patientId = id;
    this.setData({ view: 'detail', state: 'loading', patient: null, form: emptyForm(), contactReview:null,
      unknown: false, busy: true, errorMessage: '', existingId: null, memberAccess: null, grants:[],grantForm:null,grantUnknown:false,accessEditing: false, accessReason: '', accessUnknown: false });
    this._api('/api/clinic/patients/' + id, 'GET', null, p => {
      p.displayCreatedAt = ui.timestamp(p.createdAt);
      p.createdRoleLabel = roles[p.createdRole] || '登记人未补录';
      p.notePreview = (p.note || '').length > 120 ? p.note.slice(0,120) + '…' : p.note;
      const fp=this._familyPending&&this._familyPending.patientId===id?this._familyPending:null;
      this.setData({ state: 'ready', view: 'detail', patient: p, tab, history: [], busy: false, aiRevision:this._generation, noteExpanded:false, summaryOpen:false, contactManagement:!!fp, familyForm:fp?fp.draft:null, familyContactOptions:fp&&fp.options?fp.options:this.data.familyContactOptions, familyContactIndex:fp&&fp.index!==undefined?fp.index:0, familyUnknown:!!fp });
      if (this._grantPending && this._grantPending.patientId === id) {this.setData({tab:'access'});this.loadAccess();return;}
      if (this._accessPending && this._accessPending.patientId === id) { this.setData({ tab: 'access' }); this.loadAccess(); }
    });
  },
  switchTab(e) {
    if (!this._hasScope() || this.data.busy) return;
    this._stopAi();
    const tab = e.currentTarget.dataset.tab;
    this.setData({ tab, errorMessage: '', busy: false });
    if (tab === 'access') { this.loadAccess(); return; }
    if (tab !== 'history') { this._generation++; this.setData({aiRevision:this._generation}); return; }
    this._api('/api/clinic/patients/' + this._patientId + '/history', 'GET', null, rows => {
      this.setData({ history: rows.map(row => ({ ...row, displayTime:ui.timestamp(row.recordedAt), actorPhoneTail: (row.actorPhone || '').slice(-4), actorLabel: roles[row.actorRole] || '诊所工作人员',
        actionLabel: { REGISTER: row.actorRole === 'MEMBER' ? '本人建立资料' : '接待登记', REFERRAL: '推荐关系修改', CONTACT: '联系情况登记', CONTACT_PROCESS: '联系约定处理', ACCESS_REVOKE: '停止本人访问', ACCESS_RESTORE: '恢复本人访问', CONTACT_LINK:'关联联系人',CONTACT_EDIT:'修改联系人',CONTACT_UNLINK:'解除联系人' }[row.action],
        beforeRef: row.before && row.before.referrerName || '未登记', afterRef: row.after.referrerName || '未登记' })) });
    });
  },
  toggleRegistrationDetails(){if(this._hasScope()&&!this.data.busy&&!this.data.unknown)this.setData({registrationDetails:!this.data.registrationDetails});},
  toggleContactLookup(){if(this._hasScope()&&!this.data.busy&&!this.data.unknown)this.setData({contactLookupOpen:!this.data.contactLookupOpen});},
  toggleContactManagement(){if(this._hasScope()&&!this.data.busy&&!this.data.familyUnknown)this.setData({contactManagement:!this.data.contactManagement});},
  toggleSummary(){if(this._hasScope()&&!this.data.busy)this.setData({summaryOpen:!this.data.summaryOpen});},
  clearPatientDate(e){const field=e.currentTarget.dataset.field;if(['contactDate','referralDate'].includes(field))this.onField({currentTarget:{dataset:{field}},detail:{value:''}});},
  contact(e){
    if(!this._hasScope()||this.data.busy||this.data.view!=='detail'||!this.data.patient)return;
    const id=String(e.currentTarget.dataset.id||''),person=this.data.patient;
    const contact=id==='legacy'&&!(person.contacts||[]).length?{phone:person.phone}:(person.contacts||[]).find(c=>String(c.id)===id);
    if(!contact)return;
    const gen=this._generation,token=this._verifiedToken;
    contactAction(e.currentTarget.dataset.action,contact,()=>this._hasScope()&&this._owns(gen,token)&&!this.data.busy&&this.data.view==='detail'&&this.data.patient&&this.data.patient.id===person.id);
  },
  toggleNote() { if (this._hasScope()) this.setData({noteExpanded:!this.data.noteExpanded}); },
  loadAccess() {
    if (!this._hasScope() || !this.data.isOwner || !this._patientId) return;
    this.setData({ busy: true, memberAccess: null });
    this._api('/api/clinic/patients/' + this._patientId + '/member-access', 'GET', null, access => {
      const p = this._accessPending && this._accessPending.patientId === this._patientId ? this._accessPending : null;
      this.setData({ busy: false, memberAccess: access, accessEditing: !!p, accessUnknown: !!p,
        accessAction: p ? p.payload.action : '', accessReason: p ? p.payload.reason : '',
        errorMessage: p ? '上次访问管理结果尚未核对，请核对上次保存，避免重复记录。' : '' });this.loadGrants();
    });
  },
  loadGrants(){if(!this._hasScope()||!this.data.isOwner)return;this.setData({busy:true});this._api('/api/clinic/patients/'+this._patientId+'/access-grants','GET',null,rows=>{const p=this._grantPending&&this._grantPending.patientId===this._patientId?this._grantPending:null;this.setData({grants:rows,busy:false,grantContactOptions:(this.data.patient.contacts||[]).map(c=>({...c,label:c.name+' · '+(c.phone||'未留电话')})),grantForm:p?p.draft:null,grantTypeIndex:p&&p.draft.type==='SELF'?1:0,grantContactIndex:p?Math.max(0,(this.data.patient.contacts||[]).findIndex(c=>c.id===p.draft.contactId)):0,grantCandidates:p?p.candidates:[],grantUnknown:!!p});});},
  startGrant(e){if(!this._hasScope()||this.data.busy||!this.data.isOwner)return;if(this._grantPending){this.loadDetail(this._grantPending.patientId);return;}const id=e&&e.currentTarget.dataset.id,old=id?this.data.grants.find(g=>g.id===id):null;const options=this.data.grantContactOptions;if(!options.length){this.setData({errorMessage:'请先为这位客户登记本人或家属联系人。'});return;}const i=Math.max(0,options.findIndex(c=>c.id===(old&&old.contactId)));this._generation++;this.setData({grantForm:{mode:'grant',contactId:options[i].id,type:old?old.type:'PROXY',reason:'',confirmedRelationship:false},grantContactIndex:i,grantTypeIndex:old&&old.type==='SELF'?1:0,grantCandidates:[],grantCandidateIndex:0,grantUnknown:false,errorMessage:''});},
  chooseGrantContact(e){if(this.data.busy||this.data.grantUnknown)return;const i=Number(e.detail.value),c=this.data.grantContactOptions[i];if(c)this.setData({grantContactIndex:i,grantCandidates:[],grantCandidateIndex:0,grantForm:{...this.data.grantForm,contactId:c.id,viewerIdentityId:null,expectedVersion:null,confirmedRelationship:false}});},
  chooseGrantType(e){if(this.data.busy||this.data.grantUnknown)return;const i=Number(e.detail.value),t=this.data.grantTypes[i];if(t)this.setData({grantTypeIndex:i,grantForm:{...this.data.grantForm,type:t.value,confirmedRelationship:false}});},
  findGrantCandidate(){if(!this._hasScope()||this.data.busy||this.data.grantUnknown||!this.data.grantForm)return;this.setData({busy:true});this._api('/api/clinic/patients/'+this._patientId+'/access-candidates?contactId='+this.data.grantForm.contactId,'GET',null,rows=>{const candidates=rows.map(c=>({...c,label:'手机号尾号 '+c.phoneTail+(c.verificationSource==='FAKE'?' · 模拟核验':' · 当前已核验')}));const c=candidates[0],old=c&&this.data.grants.find(g=>g.viewerIdentityId===c.identityId);this.setData({busy:false,grantCandidates:candidates,grantCandidateIndex:0,grantForm:{...this.data.grantForm,viewerIdentityId:c?c.identityId:null,expectedVersion:old?old.version:null,confirmedRelationship:false},errorMessage:c?'':'尚无有效核验，请让本人或家属先在当前诊所入口授权手机号，再重新核对。'});});},
  chooseGrantCandidate(e){if(this.data.busy||this.data.grantUnknown)return;const i=Number(e.detail.value),c=this.data.grantCandidates[i];if(!c)return;const old=this.data.grants.find(g=>g.viewerIdentityId===c.identityId);this.setData({grantCandidateIndex:i,grantForm:{...this.data.grantForm,viewerIdentityId:c.identityId,expectedVersion:old?old.version:null,confirmedRelationship:false}});},
  onGrantReason(e){if(!this.data.busy&&!this.data.grantUnknown&&this.data.grantForm)this.setData({grantForm:{...this.data.grantForm,reason:e.detail.value}});},
  pickGrantReason(e){if(!this.data.busy&&!this.data.grantUnknown&&this.data.grantForm){const preset=String(e.currentTarget.dataset.reason||'').trim();if(preset)this.setData({grantForm:{...this.data.grantForm,reason:preset},errorMessage:''});}},
  onGrantConfirmed(e){if(!this.data.busy&&!this.data.grantUnknown&&this.data.grantForm)this.setData({grantForm:{...this.data.grantForm,confirmedRelationship:!!e.detail.value}});},
  startGrantRevoke(e){if(!this._hasScope()||this.data.busy)return;if(this._grantPending){this.loadDetail(this._grantPending.patientId);return;}const g=this.data.grants.find(x=>x.id===e.currentTarget.dataset.id);if(!g)return;this._generation++;this.setData({grantForm:{mode:'revoke',id:g.id,expectedVersion:g.version,reason:'',phoneTail:g.phoneTail},grantUnknown:false,errorMessage:''});},
  cancelGrant(){if(this.data.busy)return;this._generation++;this.setData({grantForm:null});},
  saveGrant(){if(!this._hasScope()||this.data.busy||!this.data.isOwner||!this.data.grantForm)return;if(!this._grantPending){const f=this.data.grantForm;if(!f.reason.trim()||f.mode==='grant'&&(!f.viewerIdentityId||!f.confirmedRelationship)){this.setData({errorMessage:'请核对访问者、关系、范围并填写确认依据。'});return;}const payload={operationId:Date.now().toString(36)+'_'+Math.random().toString(36).slice(2)+'_grant',reason:f.reason.trim()};let path='/api/clinic/patients/'+this._patientId+'/access-grants';if(f.mode==='revoke'){path='/api/clinic/access-grants/'+f.id+'/revoke';payload.expectedVersion=f.expectedVersion;}else{Object.assign(payload,{contactId:f.contactId,viewerIdentityId:f.viewerIdentityId,type:f.type,confirmedRelationship:true});if(f.expectedVersion)payload.expectedVersion=f.expectedVersion;}const p={patientId:this._patientId,path,payload,draft:f,candidates:this.data.grantCandidates};try{wx.setStorageSync(this._scope+'_grants',p);}catch(e){this.setData({errorMessage:'无法保留原提交，尚未发送。'});return;}this._grantPending=p;}const p=this._grantPending;if(p.patientId!==this._patientId){this.loadDetail(p.patientId);return;}this.setData({busy:true});this._api(p.path,'POST',p.payload,()=>{try{wx.removeStorageSync(this._scope+'_grants');}catch(e){this.setData({busy:false,grantUnknown:true,errorMessage:'结果已保存，待核对记录未能清除，请核对上次保存，避免重复记录。'});return;}this._grantPending=null;this.setData({busy:false,grantForm:null,grantUnknown:false,successMessage:'访问授权已保存。'});this.loadAccess();},r=>{const unknown=r.statusCode===0||r.statusCode>=500||r.statusCode===403;if(!unknown){try{wx.removeStorageSync(this._scope+'_grants');}catch(e){}this._grantPending=null;}this.setData({busy:false,grantUnknown:unknown,errorMessage:unknown?'访问授权结果尚未确认，请核对上次保存，避免重复记录。':r.data&&r.data.message||'未保存，请重新核对。'});});},
  startAccess() {
    if (!this._hasScope() || !this.data.isOwner || this.data.busy || !this.data.memberAccess) return;
    if (this._accessPending && this._accessPending.patientId !== this._patientId) { this.loadDetail(this._accessPending.patientId); return; }
    this.setData({ accessEditing: true, accessAction: this.data.memberAccess.status === 'ACTIVE' ? 'REVOKE' : 'RESTORE', accessReason: '', errorMessage: '' });
  },
  onAccessReason(e) { if (!this.data.busy && !this.data.accessUnknown) this.setData({ accessReason: e.detail.value, errorMessage: '' }); },
  cancelAccess() {
    this._generation++;
    this.setData({ busy: false, accessEditing: false, errorMessage: this._accessPending ? '保留上次提交，稍后可重新核对。' : '' });
  },
  saveAccess() {
    if(this._legacyBlocked){this.setData({errorMessage:'旧版本提交仍待核对，请先核对原提交。'});return;}
    if (!this._hasScope() || !this.data.isOwner || this.data.busy || !this.data.accessEditing) return;
    if (this._accessPending && this._accessPending.patientId !== this._patientId) { this.loadDetail(this._accessPending.patientId); return; }
    const reason = this.data.accessReason.trim();
    if (!reason || reason.length > 500) { this.setData({ errorMessage: '请填写 1–500 字的处理原因。' }); return; }
    const gen = this._generation, token = this._verifiedToken, patientId = this._patientId;
    const action = this._accessPending ? this._accessPending.payload.action : this.data.accessAction;
    this.setData({ busy: true });
    wx.showModal({ title: action === 'REVOKE' ? '停止本人访问？' : '恢复本人访问？',
      content: '仅调整客户本人入口，资料、奖励及工作人员身份仍保留。',
      success: result => {
        if (!this._owns(gen, token) || patientId !== this._patientId) return;
        if (!result.confirm) { this.setData({ busy: false }); return; }
        if (!this._accessPending) {
          const payload = { operationId: Date.now().toString(36) + '_' + Math.random().toString(36).slice(2), action, reason };
          const pending = { patientId, payload };
          try { wx.setStorageSync(this._scope + '_member_access', pending); }
          catch (e) { this.setData({ busy: false, errorMessage: '无法保留本次提交，尚未发送。请检查存储。' }); return; }
          this._accessPending = pending;
        }
        this._api('/api/clinic/patients/' + patientId + '/member-access', 'POST', this._accessPending.payload, access => {
          try { wx.removeStorageSync(this._scope + '_member_access'); } catch (e) { /* Same operation is safe to reconcile again. */ }
          this._accessPending = null;
          this.setData({ memberAccess: access, busy: false, accessEditing: false, accessReason: '', accessUnknown: false, errorMessage: '', successMessage: '本人访问状态已保存。' });
        }, res => {
          const unknown = res.statusCode === 0 || res.statusCode >= 500 || res.statusCode === 403;
          if (!unknown) { wx.removeStorageSync(this._scope + '_member_access'); this._accessPending = null; }
          this.setData({ busy: false, accessUnknown: unknown, errorMessage: unknown ? '处理结果尚未确认，请核对上次保存，避免重复记录。' : res.data && res.data.message || '未保存，请核对后重试。' });
        });
      },
      fail: () => { if (this._owns(gen, token)) this.setData({ busy: false, errorMessage: '确认未完成，尚未发送。' }); }
    });
  },
  startNew() {
    if (!this._hasScope()) return;
    if (this._pending) { this._restorePending(); return; }
    this._stopAi();
    this._generation++;
    this._patientId = null;
    this.setData({ view: 'form', mode: 'create', registrationDetails:false, contactLookupOpen:false, form: emptyForm(), unknown: false, busy: false, relationshipIndex:0, contactOptions:[{id:null,label:'新建联系人 / 暂不填写'}],contactIndex:0,contactQuery:'',
      referrerOptions: [{ id: null, label: '暂不登记推荐人' }], referrerIndex: 0, referrerQuery: '',
      errorMessage: '', successMessage: '', existingId: null });
  },
  editReferral() { this._edit('referral'); },
  editContact() { this._edit('contact'); },
  _edit(mode) {
    if (!this._hasScope()) return;
    if (this._pending) { this._restorePending(); return; }
    this._stopAi();
    this._generation++;
    const p = this.data.patient;
    const options = [{ id: null, label: '暂不登记推荐人' }];
    if (p.referrerId) options.push({ id: p.referrerId, label: p.referrerName + ' · 尾号 ' + p.referrerPhoneTail });
    this.setData({ view: 'form', mode, form: { ...emptyForm(), note: p.note || '', contactDate: p.contactDate || '', expectedContactVersion:p.contactVersion,
      referrerId: p.referrerId, referralDate: p.referralDate || '', historical: p.historical },
      referrerOptions: options, referrerIndex: options.length - 1, referrerQuery: '', unknown: false,
      errorMessage: '', successMessage: '', busy: false });
  },
  onField(e) {
    if (!this._hasScope() || this.data.busy || this.data.unknown) return;
    const key = e.currentTarget.dataset.field;
    if (!Object.prototype.hasOwnProperty.call(this.data.form, key)) return;
    const form = { ...this.data.form, [key]: e.detail.value };
    if (key === 'referralDate') form.dateSpecified = true;
    this.setData({ form, errorMessage: '', existingId: null });
  },
  onHistorical(e) { if (this._hasScope() && !this.data.busy && !this.data.unknown) this.setData({ form: { ...this.data.form, historical: !!e.detail.value } }); },
  onReferrerQuery(e) { this.setData({ referrerQuery: e.detail.value }); },
  findReferrer() {
    if (!this._hasScope() || this.data.busy || this.data.unknown) return;
    this._api('/api/clinic/patients?query=' + encodeURIComponent(this.data.referrerQuery.trim()), 'GET', null, data => {
      const options = [{ id: null, label: '暂不登记推荐人' }].concat(data.patients.filter(p => p.id !== this._patientId)
        .map(p => ({ id: p.id, label: p.name + ' · 尾号 ' + p.phone.slice(-4) })));
      const selected = this.data.form.referrerId;
      if (selected && !options.some(p => p.id === selected)) options.push(this.data.referrerOptions[this.data.referrerIndex]);
      this.setData({ referrerOptions: options, referrerIndex: Math.max(0, options.findIndex(p => p.id === selected)),
        errorMessage: data.hasMore ? '结果较多，请输入更完整的姓名或手机号。' : '' });
    }, res => this.setData({ errorMessage: res.data && res.data.message || '推荐人查找失败，请重试。' }));
  },
  chooseReferrer(e) {
    if (!this._hasScope() || this.data.busy || this.data.unknown) return;
    const index = Number(e.detail.value), option = this.data.referrerOptions[index];
    const form = { ...this.data.form, referrerId: option.id };
    if (option.id === null) Object.assign(form, { referralDate: '', dateSpecified: true });
    this.setData({ referrerIndex: index, form });
  },
  submit() {
    if (!this._hasScope() || this.data.busy) return;
    if(this._legacyBlocked){this.setData({errorMessage:'旧版本提交仍待核对，请保留记录，先核对原提交。'});return;}
    if (!this._pending) {
      const f = this.data.form, mode = this.data.mode;
      if (mode === 'create' && (!f.name.trim() || (f.phone.trim() && !/^[0-9]{6,20}$/.test(f.phone.trim())) || (!f.contactId && f.phone.trim() && !f.contactName.trim()))) {
        this.setData({ errorMessage: '请填写客户姓名；填写电话时也请填写联系人称呼。' }); return;
      }
      const payload = { operationId: Date.now().toString(36) + '_' + Math.random().toString(36).slice(2) + '_' + Math.random().toString(36).slice(2) };
      if (mode === 'create') {Object.assign(payload,{recordOnly:true,name:f.name.trim(),relationship:f.relationship});if(f.contactId)payload.contactId=f.contactId;else if(f.contactName.trim()||f.phone.trim())Object.assign(payload,{contactName:f.contactName.trim(),contactPhone:f.phone.trim()});}
      if (mode !== 'contact' && mode !== 'process') {
        Object.assign(payload, { referrerId: f.referrerId, historical: f.historical });
        if (f.dateSpecified || f.referralDate) payload.referralDate = f.referralDate || null;
        if (mode === 'referral') payload.reason = f.reason;
      }
      if (mode !== 'referral') Object.assign(payload, { note: f.note });
      if(mode==='create'||mode==='contact')payload.contactDate=f.contactDate||null;
      if(mode==='contact'||mode==='process')payload.expectedContactVersion=f.expectedContactVersion;
      if(mode==='process')Object.assign(payload,{expectedContactDate:f.expectedContactDate,confirmed:true});
      const path = '/api/clinic/patients' + (mode === 'create' ? '' : '/' + this._patientId + (mode === 'referral' ? '/referrer' : mode==='process'?'/contact-process':'/contact'));
      const pending = { path, method: mode === 'create'||mode==='process' ? 'POST' : 'PUT', payload, form: f,
        contactOptions:this.data.contactOptions,contactIndex:this.data.contactIndex,relationshipIndex:this.data.relationshipIndex,mode, patientId: this._patientId || null, options: this.data.referrerOptions, index: this.data.referrerIndex };
      try { wx.setStorageSync(this._scope, pending); }
      catch (e) { this.setData({ errorMessage: '未能保留这次提交，请检查设备存储后重试；尚未发送。' }); return; }
      this._pending = pending;
    }
    const pending = this._pending;
    this.setData({ busy: true, errorMessage: '', existingId: null });
    this._api(pending.path, pending.method, pending.payload, saved => {
      if(!this._clearPending()){this.setData({unknown:true,busy:false,errorMessage:'已保存，但本地待核对记录未清除，请核对上次保存，避免重复记录。'});return;}
      this.setData({ unknown: false, busy: false, successMessage: saved.reused ? '已打开已有资料，没有重复建档。' : '资料已保存。' });
      this.loadDetail(saved.id);
    }, res => {
      const unknown = res.statusCode === 0 || res.statusCode >= 500 || res.statusCode === 403;
      const retained=!unknown&&!this._clearPending();
      this.setData({ unknown:unknown||retained, busy: false, existingId: res.data && res.data.patientId || null,
        errorMessage: unknown ? '保存结果尚未确认。请核对上次结果，不要另建一份资料。' : res.data && res.data.message || '保存失败，请核对填写内容。' });
    });
  },
  _clearPending() { try { wx.removeStorageSync(this._scope); if(wx.getStorageSync(this._scope))return false; } catch (e) { return false; } this._pending = null;return true; },
  _restorePending() {
    if (!this._hasScope()) return;
    const p = this._pending;
    this._patientId = p.patientId;
    this.setData({ view: 'form', mode: p.mode, form: {...emptyForm(),...p.form}, contactOptions:p.contactOptions||[{id:null,label:'新建联系人 / 暂不填写'},...(p.form.contactId?[{id:p.form.contactId,label:'上次已选的联系人'}]:[])],contactIndex:p.contactIndex===undefined?(p.form.contactId?1:0):p.contactIndex,relationshipIndex:p.relationshipIndex===undefined?Math.max(0,relationships.findIndex(r=>r.value===p.form.relationship)):p.relationshipIndex,registrationDetails:true,referrerOptions: p.options, referrerIndex: p.index,
      unknown: true, busy: false, errorMessage: '上次保存结果尚未核对，请先核对结果。' });
  },
  _checkLegacy(done) {
    this._legacyBlocked=false;
    const s=this._legacyScope, safe=v=>/^[1-9][0-9]*$/.test(v)&&Number.isSafeInteger(Number(v));
    const warning='有旧版本提交尚未核对，原记录已保留；核对前不要重复登记。';
    let keys=[];try{keys=wx.getStorageInfoSync().keys||[];}catch(e){this._legacyBlocked=true;this.setData({legacyWarning:warning});done();return;}
    const legacy=keys.filter(k=>k.startsWith('loopbase_patient_pending_')&&!k.startsWith('loopbase_patient_pending_v11:'));
    if(!safe(s.actorId)||!safe(s.tenantId)){if(legacy.length){this._legacyBlocked=true;this.setData({legacyWarning:warning});}done();return;}
    const prefix='loopbase_patient_pending_'+s.actorId+'_'+s.tenantId;
    const candidates=legacy.filter(k=>k===prefix||k===prefix+'_member_access');
    const next=()=>{
      const key=candidates.shift();if(!key){done();return;}
      let p;try{p=wx.getStorageSync(key);}catch(e){p=null;}
      const access=key.endsWith('_member_access'),mode=access?'access':p&&p.mode;
      if(!p||!p.payload||!['create','referral','contact','access'].includes(mode)||(access&&s.role!=='OWNER')){this._legacyBlocked=true;this.setData({legacyWarning:warning});next();return;}
      const id=p.patientId==null?null:String(p.patientId);
      if(id!==null&&(!safe(id)||typeof p.patientId==='number'&&!Number.isSafeInteger(p.patientId))||typeof p.payload.referrerId==='number'&&!Number.isSafeInteger(p.payload.referrerId)){this._legacyBlocked=true;this.setData({legacyWarning:warning});next();return;}
      this._api('/api/clinic/patients/operation-recovery','POST',{mode,patientId:id,payload:p.payload},result=>{
        if(!result.matched){this._legacyBlocked=true;this.setData({legacyWarning:warning});next();return;}
        const target=this._scope+(access?'_member_access':'');
        const old=access?this._accessPending:this._pending;
        if(old&&old.payload.operationId!==p.payload.operationId){this._legacyBlocked=true;this.setData({legacyWarning:warning});next();return;}
        const restored=access?{patientId:result.patientId,payload:p.payload}:{mode,patientId:mode==='create'?null:result.patientId,payload:p.payload,
          path:'/api/clinic/patients'+(mode==='create'?'':'/'+result.patientId+(mode==='referral'?'/referrer':'/contact')),
          method:mode==='create'?'POST':'PUT',form:{...emptyForm(),...p.payload},options:[{id:p.payload.referrerId||null,label:p.payload.referrerId?'已登记推荐人 #'+p.payload.referrerId:'暂不登记推荐人'}],index:0};
        try{wx.setStorageSync(target,restored);if(JSON.stringify(wx.getStorageSync(target))!==JSON.stringify(restored))throw Error('storage');if(access)this._accessPending=restored;else this._pending=restored;wx.removeStorageSync(key);if(wx.getStorageSync(key))throw Error('storage');}
        catch(e){this._legacyBlocked=true;this.setData({legacyWarning:warning});}
        next();
      },()=>{this._legacyBlocked=true;this.setData({legacyWarning:warning});next();});
    };next();
  },
  checkLegacy(){if(this._hasScope()&&!this.data.busy)this.onShow();},
  reviewContact(){
    if(!this._hasScope()||this.data.busy||this._pending||!['contact','process'].includes(this.data.mode))return;
    this._api('/api/clinic/patients/'+this._patientId,'GET',null,current=>this.setData({contactReview:current}));
  },
  useCurrentContact(){
    if(!this._hasScope()||this.data.busy||!this.data.contactReview||this._pending)return;
    const current=this.data.contactReview,gen=++this._generation,token=this._verifiedToken;
    wx.showModal({title:'核对后重新填写',content:'当前约定：'+(current.contactDate||'未设置')+'。确认以当前记录重新填写？草稿备注会保留。',success:r=>{
      if(!this._owns(gen,token)||!r.confirm)return;
      if(this.data.mode==='process'&&!current.contactDate){this.setData({errorMessage:'当前已没有待处理约定，请返回查看记录。'});return;}
      this.setData({form:{...this.data.form,contactDate:current.contactDate||'',expectedContactVersion:current.contactVersion,expectedContactDate:current.contactDate||''},contactReview:null,errorMessage:''});
    }});
  },
  processContact(){
    if(!this._hasScope()||this.data.busy||!this.data.patient||!this.data.patient.contactDate)return;
    if(this._pending){this._restorePending();return;}
    const p=this.data.patient,gen=++this._generation,token=this._verifiedToken;
    wx.showModal({title:'处理这次联系约定',content:p.name+' · 原约定 '+p.contactDate+'。确认结束这次提醒？记录不会自动表示已联系。',success:r=>{
      if(!this._owns(gen,token)||!r.confirm)return;
      this.setData({view:'form',mode:'process',form:{...emptyForm(),expectedContactVersion:p.contactVersion,expectedContactDate:p.contactDate},unknown:false,errorMessage:''});
    }});
  },
  goBack() {
    if (!this._hasScope()) {
      this._invalidate(); wx.reLaunch({ url: '/pages/workbench/workbench' }); return;
    }
    if (this.data.busy) return;
    this._stopAi();
    this._generation++;
    if (this.data.view === 'list') {
      if (getCurrentPages().length > 1) wx.navigateBack();
      else wx.reLaunch({ url: '/pages/workbench/workbench' });
      return;
    }
    if (this.data.view === 'form' && this.data.mode !== 'create' && !this._pending) { this.loadDetail(this._patientId); return; }
    this.setData({ view: 'list', errorMessage: '', successMessage: '' }); this.loadList();
  },
  retry() {
    if (!this._hasScope()) this.onShow();
    else if (this._pending) this.submit();
    else if (this.data.view === 'detail') this.loadDetail(this._patientId);
    else this.onShow();
  }
});
