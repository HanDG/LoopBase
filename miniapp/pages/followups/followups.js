const config = require('../../config.js');
const request = require('../../utils/request.js');
const ui = require('../../utils/clinic-ui.js');
const contactAction = require('../../utils/contact-action.js');
const results = [
  {value:'NO_ANSWER',label:'未接通'}, {value:'RECONTACT',label:'约定再联系'},
  {value:'BOOKED',label:'已建立预约'}, {value:'COMMUNICATED',label:'已沟通，尚未定时间'},
  {value:'NEEDS_DENTIST',label:'需牙医处理'}, {value:'COMPLETED',label:'已完成其他事项'},
  {value:'DECLINED',label:'暂不继续 / 不希望联系'}
];
const periods = [{value:'ANY',label:'未指定时段'},{value:'MORNING',label:'上午'},{value:'AFTERNOON',label:'下午'},{value:'EVENING',label:'晚上'}];
const fresh = () => ({title:'',note:'',dueDate:'',dueTime:'',duePeriod:'ANY',contactId:null,result:'NO_ANSWER',nextDate:'',nextTime:'',nextPeriod:'ANY',close:false,bookingDate:'',bookingTime:'',appointmentId:null});
Page({
  data:{draftPanelOpen:false,optionsOpen:false,historyExpanded:false,state:'loading',view:'list',items:[],filter:'DUE',filters:[{value:'DUE',label:'今天及超期'},{value:'OPEN',label:'全部待办'},{value:'HISTORY',label:'已结束'}],filterIndex:0,form:fresh(),task:null,patient:null,query:'',patients:[],contacts:[{id:null,label:'暂不指定联系人'}],contactIndex:0,results,periods,resultIndex:0,periodIndex:0,nextPeriodIndex:0,appointments:[{id:null,label:'新建一笔预约'}],appointmentIndex:0,openingVersion:null,aiText:'',aiDraft:null,aiUnknown:false,busy:false,unknown:false,errorMessage:'',successMessage:'',nextCursor:null},
  _gen:0,_visible:false,_token:'',_scope:'',_pending:null,_aiPending:null,
  onLoad(o){this._initial=o||{};this._patientId=/^[1-9][0-9]{0,18}$/.test(this._initial.patientId||'')?this._initial.patientId:null;},
  onShow(){this._visible=true;this._token=wx.getStorageSync(config.storage.token);if(!this._token){wx.reLaunch({url:'/pages/index/index'});return;}this.setData({state:'loading',busy:false,errorMessage:'',items:[],patient:null,task:null});this._api('/api/clinic/briefing-context','GET',null,c=>{
    const scope='loopbase_followup_pending_v1:'+c.actorId+':'+c.tenantId+':'+c.role;
    if(!['OWNER','FRONTDESK'].includes(c.role)){this.setData({state:'error',errorMessage:'请从诊所工作台进入。'});return;}
    const same=this._scope===scope;this._scope=scope;
    try{this._pending=wx.getStorageSync(scope)||null;this._aiPending=wx.getStorageSync(scope+'_ai')||null;}catch(e){this.setData({state:'error',errorMessage:'无法读取待核对记录。'});return;}
    if(this._pending){this._restore();return;}if(this._aiPending){this._restoreAi();return;}
    if(same&&this._draft){this.setData({...this._draft,state:'ready',busy:false});return;}
    if(this._initial.id){const id=this._initial.id;this._initial.id='';this.detail(id);return;}
    if(this._initial.action==='new'){this._initial.action='';this.startNew();return;}this.loadList();
  });},
  onHide(){this._draft=this.data.view==='form'?{view:'form',form:this.data.form,task:this.data.task,patient:this.data.patient,mode:this.data.mode,contacts:this.data.contacts,contactIndex:this.data.contactIndex,resultIndex:this.data.resultIndex,periodIndex:this.data.periodIndex,nextPeriodIndex:this.data.nextPeriodIndex,appointments:this.data.appointments,appointmentIndex:this.data.appointmentIndex,openingVersion:this.data.openingVersion,aiText:this.data.aiText,aiDraft:this.data.aiDraft,draftPanelOpen:this.data.draftPanelOpen,optionsOpen:this.data.optionsOpen}:null;this._invalidate();},
  onUnload(){this._invalidate();},
  _invalidate(){this._visible=false;this._gen++;this._token='';},
  _owns(gen,token){return this._visible&&gen===this._gen&&token===this._token&&wx.getStorageSync(config.storage.token)===token;},
  _api(url,method,data,success,failure){const token=this._token,gen=++this._gen;if(!this._visible||!token||token!==wx.getStorageSync(config.storage.token))return;request({url,method,data,capturedToken:token,isCurrent:()=>this._owns(gen,token),success:r=>{if(this._owns(gen,token))success(r);},fail:r=>{if(!this._owns(gen,token)&&!(this._visible&&gen===this._gen&&r.statusCode===401&&!wx.getStorageSync(config.storage.token)))return;this.setData({busy:false});if(r.statusCode===401){this._invalidate();wx.reLaunch({url:'/pages/index/index'});return;}if(failure)failure(r);else this.setData({state:'error',errorMessage:r.data&&r.data.message||'读取失败，请重试。'});}});},
  loadList(e){const more=e&&e.currentTarget&&e.currentTarget.dataset.more==='1';this.setData({busy:true,view:'list'});const cursor=more?this.data.nextCursor:null;let path='/api/clinic/followups?filter='+this.data.filter+(this._patientId?'&patientId='+this._patientId:'')+(cursor?'&cursor='+encodeURIComponent(cursor):'');this._api(path,'GET',null,r=>this.setData({state:'ready',view:'list',busy:false,items:more?this.data.items.concat(r.items):r.items,nextCursor:r.nextCursor,errorMessage:''}));},
  chooseFilter(e){if(this.data.busy)return;const i=Number(e.detail.value);if(!this.data.filters[i])return;this.setData({filterIndex:i,filter:this.data.filters[i].value,nextCursor:null});this.loadList();},
  openTask(e){if(!this.data.busy)this.detail(e.currentTarget.dataset.id);},
  detail(id){if(!/^[1-9][0-9]{0,18}$/.test(id||''))return;this.setData({busy:true,state:'loading',task:null});this._api('/api/clinic/followups/'+id,'GET',null,t=>this.setData({state:'ready',view:'detail',task:ui.task(t),historyExpanded:false,busy:false,unknown:false,errorMessage:''}));},
  startNew(){if(this.data.busy)return;if(this._aiPending){this._restoreAi();return;}if(this._pending){this._restore();return;}this._gen++;this.setData({state:'ready',view:'form',mode:'create',task:null,patient:null,form:fresh(),resultIndex:0,periodIndex:0,nextPeriodIndex:0,contactIndex:0,contacts:[{id:null,label:'暂不指定联系人'}],unknown:false,aiText:'',aiDraft:null,aiUnknown:false,draftPanelOpen:false,optionsOpen:false,errorMessage:'',patients:[]});if(this._patientId)this.selectPatient(this._patientId);},
  toggleDraftPanel(){if(!this.data.busy&&!this.data.unknown&&!this.data.aiUnknown&&!this.data.aiDraft)this.setData({draftPanelOpen:!this.data.draftPanelOpen});},
  toggleOptions(){if(!this.data.busy&&!this.data.unknown)this.setData({optionsOpen:!this.data.optionsOpen});},
  toggleHistory(){if(!this.data.busy)this.setData({historyExpanded:!this.data.historyExpanded});},
  pickResult(e){this.chooseResult({detail:{value:String(e.currentTarget.dataset.index)}});},
  quickDate(e){
    if(this.data.busy||this.data.unknown||this.data.aiUnknown)return;
    const field=e.currentTarget.dataset.field,days=Number(e.currentTarget.dataset.days);
    if(!['dueDate','nextDate','bookingDate'].includes(field)||![0,1,7].includes(days))return;
    this.setData({form:{...this.data.form,[field]:ui.chinaDate(days)},errorMessage:''});
  },
  clearDate(e){
    if(this.data.busy||this.data.unknown||this.data.aiUnknown)return;
    const field=e.currentTarget.dataset.field;
    if(!['dueDate','nextDate','bookingDate'].includes(field))return;
    const patch=field==='dueDate'?{dueDate:'',duePeriod:'ANY',dueTime:''}:field==='nextDate'?{nextDate:'',nextPeriod:'ANY',nextTime:''}:{bookingDate:'',bookingTime:''};
    this.setData({form:{...this.data.form,...patch},...(field==='dueDate'?{periodIndex:0}:field==='nextDate'?{nextPeriodIndex:0}:{}),errorMessage:''});
  },
  clearTime(e){if(this.data.busy||this.data.unknown||this.data.aiUnknown)return;const field=e.currentTarget.dataset.field;if(['dueTime','nextTime'].includes(field))this.setData({form:{...this.data.form,[field]:''}});},
  contact(e){
    if(!this._visible||this.data.busy||this.data.view!=='detail'||!this.data.task)return;
    const task=this.data.task,gen=this._gen,token=this._token;
    contactAction(e.currentTarget.dataset.action,{phone:task.contactPhone,preference:task.contactPreference},()=>this._owns(gen,token)&&!this.data.busy&&this.data.view==='detail'&&this.data.task&&this.data.task.id===task.id);
  },
  onQuery(e){this.setData({query:e.detail.value});},
  findPatient(){if(this.data.busy||this.data.unknown)return;this._api('/api/clinic/patients?query='+encodeURIComponent(this.data.query.trim()),'GET',null,r=>this.setData({patients:r.patients}));},
  choosePatient(e){if(!this.data.busy&&!this.data.unknown)this.selectPatient(e.currentTarget.dataset.id);},
  selectPatient(id){this._api('/api/clinic/patients/'+id,'GET',null,p=>this.setData({patient:p,patients:[],contactIndex:0,form:{...this.data.form,contactId:null},contacts:[{id:null,label:'暂不指定联系人'}].concat((p.contacts||[]).map(c=>({...c,label:c.name+' · '+(c.phone||'未留电话')})))}));},
  onField(e){if(this.data.busy||this.data.unknown)return;const key=e.currentTarget.dataset.field;if(!Object.prototype.hasOwnProperty.call(this.data.form,key))return;const val=e.detail.value,form={...this.data.form,[key]:val},extra={};if(key==='dueTime'&&val){form.duePeriod='ANY';extra.periodIndex=0;}if(key==='nextTime'&&val){form.nextPeriod='ANY';extra.nextPeriodIndex=0;}this.setData({form,...extra,errorMessage:''});},
  chooseContact(e){if(this.data.busy||this.data.unknown)return;const i=Number(e.detail.value),c=this.data.contacts[i];if(c)this.setData({contactIndex:i,form:{...this.data.form,contactId:c.id}});},
  choosePeriod(e){if(this.data.busy||this.data.unknown)return;const i=Number(e.detail.value),p=periods[i],next=e.currentTarget.dataset.next==='1';if(!p)return;const patch={[next?'nextPeriod':'duePeriod']:p.value};if(p.value!=='ANY')patch[next?'nextTime':'dueTime']='';this.setData({[next?'nextPeriodIndex':'periodIndex']:i,form:{...this.data.form,...patch},errorMessage:''});},
  record(){if(this.data.busy||!this.data.task)return;if(this._pending){this._restore();return;}this._gen++;this.setData({view:'form',mode:'result',aiDraft:null,aiUnknown:false,draftPanelOpen:false,form:{...fresh(),result:''},resultIndex:-1,nextPeriodIndex:0,unknown:false,errorMessage:'',appointments:[{id:null,label:'新建一笔预约'}],appointmentIndex:0,openingVersion:null});},
  chooseResult(e){if(this.data.busy||this.data.unknown)return;const i=Number(e.detail.value),r=results[i];if(!r)return;this._gen++;this.setData({resultIndex:i,form:{...this.data.form,result:r.value,close:['COMPLETED','DECLINED'].includes(r.value),appointmentId:null},appointmentIndex:0,errorMessage:''});if(r.value==='BOOKED')this._loadBooking();},
  _loadBooking(){const pid=this.data.task.patientId;this.setData({busy:true});this._api('/api/clinic/appointments?filter=BOOKED&patientId='+pid,'GET',null,r=>{this.setData({appointments:[{id:null,label:'新建一笔预约'}].concat(r.items.map(a=>({...a,label:a.date+' '+a.time}))),errorMessage:r.nextCursor?'预约较多，可先从预约页核对。':''});this._api('/api/clinic/opening','GET',null,h=>this.setData({busy:false,openingVersion:h.version}),r=>this.setData({busy:false,openingVersion:null,errorMessage:r.data&&r.data.message||'开放时间读取失败。'}));},r=>this.setData({busy:false,errorMessage:r.data&&r.data.message||'客户预约读取失败，请重试。'}));},
  chooseAppointment(e){if(this.data.busy||this.data.unknown)return;const i=Number(e.detail.value),a=this.data.appointments[i];if(a)this.setData({appointmentIndex:i,form:{...this.data.form,appointmentId:a.id}});},
  onClose(e){if(this.data.busy||this.data.unknown)return;this.setData({form:{...this.data.form,close:!!e.detail.value}});},
  _restore(){const p=this._pending;this.setData({...p.draft,state:'ready',view:'form',busy:false,unknown:true,errorMessage:'上次保存结果尚未确认，请核对上次保存，避免重复记录。'});},
  submit(){if(this.data.busy||this.data.aiUnknown)return;if(!this._pending){const f=this.data.form;let body={operationId:Date.now().toString(36)+'_'+Math.random().toString(36).slice(2)+'_followup',note:f.note},path='/api/clinic/followups';
    if(this.data.mode==='result'&&!results.some(r=>r.value===f.result)){this.setData({errorMessage:'请选择这次联系的结果。'});return;}
    if(this.data.mode==='create'){if(!this.data.patient||!f.title.trim()){this.setData({errorMessage:'请选择客户并填写事项。'});return;}Object.assign(body,{patientId:this.data.patient.id,title:f.title.trim(),dueDate:f.dueDate||null,duePeriod:f.duePeriod,dueTime:f.dueTime||null,contactId:f.contactId});}
    else{const t=this.data.task;if(!t)return;const canSetNext=['NO_ANSWER','RECONTACT','COMMUNICATED','NEEDS_DENTIST'].includes(f.result);if(canSetNext&&!f.nextDate&&(f.nextTime||f.nextPeriod!=='ANY')){this.setData({errorMessage:'选择下次联系时段或时间时，请填写日期。'});return;}if(f.result==='RECONTACT'&&!f.nextDate){this.setData({errorMessage:'约定再联系时，请先选择下次联系日期。'});return;}path+='/'+t.id+'/actions';Object.assign(body,{expectedVersion:t.version,result:f.result,close:f.close});if(canSetNext&&f.nextDate)Object.assign(body,{nextDate:f.nextDate,nextPeriod:f.nextPeriod,nextTime:f.nextTime||null});if(f.result==='BOOKED'){if(f.appointmentId)body.appointmentId=f.appointmentId;else{if(!this.data.openingVersion){this.setData({errorMessage:'请先核对诊所开放时间，或关联已有预约。'});return;}if(!f.bookingDate||!f.bookingTime){this.setData({errorMessage:'请选择新预约的来诊日期和时间，或关联已有预约。'});return;}body.appointment={date:f.bookingDate,time:f.bookingTime,expectedOpeningVersion:this.data.openingVersion};}}}
    if(this.data.mode==='create'&&this.data.aiDraft){path='/api/clinic/followup-drafts/'+this.data.aiDraft.id+'/confirm';body={operationId:body.operationId,expectedSourceHash:this.data.aiDraft.sourceHash,confirmed:true,contactId:f.contactId,proposal:{title:f.title.trim(),note:f.note,dueDate:f.dueDate||null,duePeriod:f.duePeriod,dueTime:f.dueTime||null,warnings:this.data.aiDraft.proposal.warnings}};}
    const draft={aiDraft:this.data.aiDraft,mode:this.data.mode,form:f,task:this.data.task,patient:this.data.patient,contacts:this.data.contacts,contactIndex:this.data.contactIndex,resultIndex:this.data.resultIndex,periodIndex:this.data.periodIndex,nextPeriodIndex:this.data.nextPeriodIndex,appointments:this.data.appointments,appointmentIndex:this.data.appointmentIndex,openingVersion:this.data.openingVersion};const p={path,body,draft};try{wx.setStorageSync(this._scope,p);}catch(e){this.setData({errorMessage:'无法保留原提交，尚未发送。'});return;}this._pending=p;
  }
  const p=this._pending;this.setData({busy:true,errorMessage:''});this._api(p.path,'POST',p.body,r=>{try{wx.removeStorageSync(this._scope);}catch(e){this.setData({busy:false,unknown:true,errorMessage:'已保存，待核对记录未能清除，请核对上次保存，避免重复记录。'});return;}this._pending=null;this._draft=null;this.setData({successMessage:'回访记录已保存。',unknown:false,busy:false});this.detail(r.id);},r=>{const unknown=r.statusCode===0||r.statusCode>=500||r.statusCode===403;if(!unknown){try{wx.removeStorageSync(this._scope);}catch(e){}this._pending=null;}this.setData({busy:false,unknown,errorMessage:unknown?'结果尚未确认，请核对上次保存，避免重复记录。':r.data&&r.data.message||'未保存，请重新核对。'});});},
  onAiText(e){if(!this.data.busy&&!this.data.unknown&&!this.data.aiUnknown)this.setData({aiText:e.detail.value});},
  _restoreAi(){const p=this._aiPending;this.setData({state:'ready',view:'form',mode:'create',patient:p.patient,form:p.form,contacts:p.contacts||[{id:null,label:'暂不指定联系人'}],aiText:p.body.text,draftPanelOpen:true,aiUnknown:true,aiDraft:null,busy:false,errorMessage:'整理结果尚未确认，可以核对原整理或改为手工记录。'});},
  generateDraft(){if(this.data.busy||this.data.unknown||!this.data.patient)return;if(this._aiPending){this._sendDraft();return;}const raw=this.data.aiText.trim();if(!raw){this.setData({errorMessage:'请先填写需要整理的原话。'});return;}const patient=this.data.patient;this.setData({busy:true});this._api('/api/clinic/patients/'+patient.id+'/followup-drafts/context','GET',null,c=>{const pending={patient:{id:patient.id,name:patient.name},form:this.data.form,contacts:this.data.contacts,body:{operationId:Date.now().toString(36)+'_'+Math.random().toString(36).slice(2)+'_draft',expectedSourceHash:c.sourceHash,text:raw}};try{wx.setStorageSync(this._scope+'_ai',pending);}catch(e){this.setData({busy:false,errorMessage:'无法保留整理操作，尚未发送。'});return;}this._aiPending=pending;this._sendDraft();});},
  _sendDraft(){const p=this._aiPending;if(!p||!this.data.patient||p.patient.id!==this.data.patient.id)return;this.setData({busy:true});this._api('/api/clinic/patients/'+p.patient.id+'/followup-drafts','POST',p.body,r=>{
    if(['RUNNING','UNKNOWN'].includes(r.state)){this.setData({busy:false,aiUnknown:true,errorMessage:'整理结果尚未确认，请核对上次整理；也可以手工记录。'});return;}
    try{wx.removeStorageSync(this._scope+'_ai');}catch(e){this.setData({busy:false,aiUnknown:true,errorMessage:'整理结果已返回，本地记录未能清除，请核对上次整理。'});return;}this._aiPending=null;
    if(r.state==='READY'){const d=r.proposal;this.setData({busy:false,aiUnknown:false,aiDraft:r,draftPanelOpen:true,form:{...this.data.form,title:d.title,note:d.note,dueDate:d.dueDate||'',duePeriod:d.duePeriod,dueTime:d.dueTime||''},periodIndex:Math.max(0,periods.findIndex(x=>x.value===d.duePeriod)),errorMessage:'',successMessage:(r.engine==='LOCAL_RULES'?'本地草稿':'AI草稿')+'已整理，请核对后确认保存。'});}
    else if(r.state==='CONFIRMED'&&r.saved){this.setData({busy:false,aiUnknown:false});this.detail(r.saved.id);}
    else this.setData({busy:false,aiUnknown:false,aiDraft:null,errorMessage:r.reason==='PRIVACY'?'真实模型整理尚未开启，仍可手工记录。':r.reason==='BUDGET'?'整理额度暂不可用，仍可手工记录。':'整理暂不可用或依据已变化，请保留原话并手工核对。'});
  },r=>{const unknown=r.statusCode===0||r.statusCode>=500||r.statusCode===403;if(!unknown){try{wx.removeStorageSync(this._scope+'_ai');}catch(e){}this._aiPending=null;}this.setData({busy:false,aiUnknown:unknown,errorMessage:unknown?'整理结果待核对，请核对原操作或手工记录。':r.data&&r.data.message||'整理未完成。'});});},
  discardDraft(){if(this.data.busy||this.data.unknown)return;try{wx.removeStorageSync(this._scope+'_ai');}catch(e){this.setData({errorMessage:'无法清除整理状态，请先核对原整理。'});return;}this._aiPending=null;this.setData({aiDraft:null,aiUnknown:false,draftPanelOpen:false,errorMessage:'',successMessage:'已切换为手工填写，原有内容保留。'});},
  review(){if(this.data.busy||this.data.unknown||!this.data.task)return;const draft=this.data.form;this._api('/api/clinic/followups/'+this.data.task.id,'GET',null,current=>{const gen=this._gen,token=this._token;wx.showModal({title:'使用当前事项版本？',content:'当前状态：'+ui.task(current).stateText+'。本次填写内容会保留，请重新核对后保存。',success:r=>{if(this._owns(gen,token)&&r.confirm)this.setData({task:ui.task(current),form:draft,errorMessage:''});}});});},
  openPatient(){const id=this.data.task?this.data.task.patientId:this.data.patient&&this.data.patient.id;if(!id||this.data.busy)return;this._invalidate();wx.navigateTo({url:'/pages/patients/patients?id='+id});},
  back(){if(this.data.busy)return;this._gen++;if(this.data.view==='form'&&this.data.task){this.detail(this.data.task.id);return;}if(this.data.view!=='list'){this.loadList();return;}this._invalidate();wx.navigateBack({delta:1});},
  retry(){this.onShow();}
});
