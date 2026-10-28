const read = require('../../utils/member-read.js');
const request = require('../../utils/request.js');
const id = v => typeof v === 'string' && /^[1-9][0-9]{0,18}$/.test(v);
Page({
  ...read,
  data:{state:'loading',busy:false,errorMessage:'',tab:'statistics',me:null,detail:null,items:[],hasMore:false,
    start:'',end:'',level:'direct',root:'',rootName:'',cursor:null,section:'contacts',page:0,
    settingDraft:false,settings:null,history:[],historyPage:0,historyHasMore:false,showEnded:false,unknown:false,successMessage:'',aiScope:'',aiRevision:0},
  stop(){const ai=this.selectComponent&&this.selectComponent('#aiSummary');if(ai)ai.invalidate();read.stop.call(this);},
  onLoad(o){this.init(o);this._member=false;this._settings=o.settings==='1';this._section=o.section||'';},
  clear(){this._verifiedToken='';this.setData({state:'loading',busy:false,errorMessage:'',me:null,detail:null,items:[],hasMore:false,settings:null,history:[],unknown:false,successMessage:'',aiScope:''});},
  requireScope(){
    if(this._verifiedToken&&this._ctx&&this._ctx.token===this._verifiedToken&&this.owns(this._ctx))return true;
    this.stop();this.clear();this.setData({state:'expired',errorMessage:'身份已变化，请重新核对。原提交仍保留。'});return false;
  },
  begin(clear=true){
    const token=this._verifiedToken;
    if(!clear&&!this.requireScope())return null;
    const ctx=read.begin.call(this,clear);
    if(!clear&&ctx&&ctx.token!==token){this.stop();this.clear();this.setData({state:'expired',errorMessage:'身份已变化，请重新核对。原提交仍保留。'});return null;}
    return ctx;
  },
  onPageScroll(e){this._scroll=e.scrollTop;},
  onHide(){this._resume={scope:this._scope,tab:this.data.tab,root:this.data.root,rootName:this.data.rootName,start:this.data.start,end:this.data.end,level:this.data.level,section:this.data.section,scroll:this._scroll||0};read.onHide.call(this);},
  onShow(){this._visible=true;this.reload(true);},
  reload(restore=false){
    const ctx=this.begin();if(!ctx)return;this._pending=null;this._scope='';this._keepSettingDraft=false;this.setData({settingDraft:false});
    this.get(ctx,'/api/clinic/briefing-context',scope=>{
      if(!id(scope.actorId)||!id(scope.tenantId)||!['OWNER','FRONTDESK'].includes(scope.role)){this.setData({state:'error',busy:false,errorMessage:'无法核对当前身份。'});return;}
      this._verifiedToken=ctx.token;
      this.setData({aiScope:scope.actorId+':'+scope.tenantId+':'+scope.role});
      this._scope='briefing-setting-pending:'+scope.actorId+':'+scope.tenantId+':'+scope.role;
      this.setData({me:scope,cursor:null,page:0,root:'',rootName:'',tab:this._settings?'settings':this._section==='points'?'overview':this._section?'facts':'statistics',section:this._section||'contacts'});
      this._restoreScroll=0;if(restore===true&&this._resume&&this._resume.scope===this._scope){const r=this._resume;this.setData({tab:r.tab,root:r.root,rootName:r.rootName,start:r.start,end:r.end,level:r.level,section:r.section});this._restoreScroll=r.scroll;}
      try{this._pending=scope.role==='OWNER'?wx.getStorageSync(this._scope)||null:null;}catch(e){this._verifiedToken='';this.setData({state:'error',busy:false,errorMessage:'无法读取本地待核对提交。'});return;}
      if(this._pending){this.setData({tab:'settings',settingDraft:this._pending.allowDentistViewBriefing,unknown:true});this._settings=true;}
      if(!scope.allowBriefing&&this.data.tab!=='settings'){this.setData({state:'ready',busy:false,errorMessage:'老板尚未开放简报查看。'});return;}
      this.load(ctx);
    });
  },
  load(ctx){
    if(!this.owns(ctx))return;this.setData({busy:true,errorMessage:'',detail:null,items:[],hasMore:false});
    const tab=this.data.tab;
    if(tab==='settings'){
      if(this.data.me.role!=='OWNER'){this.setData({state:'error',busy:false,errorMessage:'只有老板可以设置。'});return;}
      this.get(ctx,'/api/clinic/briefing-settings',s=>{
        this.setData({settings:s,settingDraft:this._pending?this._pending.allowDentistViewBriefing:this._keepSettingDraft?this.data.settingDraft:s.allowDentistViewBriefing,state:'ready',busy:false,unknown:!!this._pending});
        this.get(ctx,'/api/clinic/briefing-settings/history',h=>this.setData({history:h.items,historyPage:0,historyHasMore:h.hasMore,errorMessage:this._pending?'上次提交结果尚未核对，请核对原提交。':''}));
      });return;
    }
    let url;
    if(tab==='overview')url='/api/clinic/briefing';
    else if(tab==='facts')url='/api/clinic/briefing?section='+this.data.section+'&page='+this.data.page;
    else{
      url='/api/clinic/referral-statistics'+(this.data.root?'/'+this.data.root+'/sources':'')+'?level='+this.data.level;
      if(this.data.start||this.data.end)url+='&start='+encodeURIComponent(this.data.start)+'&end='+encodeURIComponent(this.data.end);
      if(this.data.cursor)url+='&cursor='+encodeURIComponent(this.data.cursor);
    }
    this.get(ctx,url,value=>{
      const items=tab==='facts'?value[this.data.section]:value.items;
      this.setData({state:'ready',busy:false,detail:value,items:items||[],hasMore:tab==='facts'?value[this.data.section+'HasMore']:value.itemsHasMore,nextCursor:value.nextCursor||null,aiRevision:ctx.seq});
      if(this._restoreScroll&&this.owns(ctx)){wx.pageScrollTo({scrollTop:this._restoreScroll,duration:0});this._restoreScroll=0;}
    });
  },
  refresh(){if(!this._visible)return;const ctx=this.begin(false);if(!ctx)return;this.setData({cursor:null,page:0});this.load(ctx);},
  changeTab(e){if(!this._visible||this.data.busy||!this.requireScope())return;const tab=e.currentTarget.dataset.tab;if(!['overview','statistics','facts','settings'].includes(tab))return;this.setData({tab,root:'',rootName:'',cursor:null,page:0,section:'contacts'});const ctx=this.begin(false);if(ctx)this.load(ctx);},
  onField(e){if(this.data.busy||!this.requireScope())return;const key=e.currentTarget.dataset.field;if(['start','end'].includes(key))this.setData({[key]:e.detail.value});},
  changeLevel(e){if(this.data.busy||!this.requireScope())return;const level=e.currentTarget.dataset.level;if(!['direct','indirect'].includes(level))return;this.setData({level});this.refresh();},
  changeSection(e){if(this.data.busy||!this.requireScope())return;const section=e.currentTarget.dataset.section;if(!['contacts','appointments','changes','requests','attention'].includes(section))return;this.setData({section});this.refresh();},
  next(){if(!this.data.hasMore||this.data.busy)return;const ctx=this.begin(false);if(!ctx)return;this.setData(this.data.tab==='facts'?{page:this.data.page+1}:{cursor:this.data.nextCursor});this.load(ctx);},
  sources(e){if(this.data.busy||!id(String(e.currentTarget.dataset.id))||!this.requireScope())return;this._prior={start:this.data.start,end:this.data.end,level:this.data.level,cursor:this.data.cursor};this.setData({root:String(e.currentTarget.dataset.id),rootName:e.currentTarget.dataset.name||'',cursor:null});const ctx=this.begin(false);if(ctx)this.load(ctx);},
  openPatient(e){if(!this.requireScope())return;const target=String(e.currentTarget.dataset.patient||e.currentTarget.dataset.id||'');if(id(target)&&this.data.state==='ready')this.move('/pages/patients/patients?id='+target);},
  openAppointment(e){if(!this.requireScope())return;const target=String(e.currentTarget.dataset.id||'');if(id(target)&&this.data.state==='ready')this.move('/pages/appointments/appointments?id='+target);},
  openRequest(e){if(!this.requireScope()||!this.data.me.allowPoints)return;const target=String(e.currentTarget.dataset.id||'');if(id(target)&&this.data.state==='ready')this.move('/pages/exchanges/exchanges?requestId='+target);},
  pointSettings(){if(this.requireScope()&&this.data.me&&this.data.me.role==='OWNER')this.move('/pages/points/points?settings=1');},
  onSetting(e){if(!this.data.busy&&!this.data.unknown&&this.requireScope())this.setData({settingDraft:!!e.detail.value});},
  toggleEnded(){if(this._visible&&!this.data.busy)this.setData({showEnded:!this.data.showEnded});},
  moreHistory(){if(this.data.busy||!this.data.historyHasMore)return;const ctx=this.begin(false);if(!ctx)return;const page=this.data.historyPage+1;this.get(ctx,'/api/clinic/briefing-settings/history?page='+page,h=>this.setData({history:this.data.history.concat(h.items),historyPage:page,historyHasMore:h.hasMore,busy:false}));},
  submit(){
    if(!this._visible||this.data.state!=='ready'||this.data.busy||!this.data.me||this.data.me.role!=='OWNER')return;
    if(!this.requireScope())return;
    if(this._pending){this.send();return;}
    if(!this.data.settings)return;
    const ctx=this._ctx;
    wx.showModal({title:'保存简报查看权限',content:this.data.settingDraft?'允许另一名牙医查看事实简报。Point仍按独立权限。':'关闭另一名牙医的简报查看。原客户与预约操作仍可使用。',success:r=>{
      if(!this.owns(ctx)||!r.confirm||this.data.state!=='ready'||!this.data.me||this.data.me.role!=='OWNER')return;
      const body={operationId:Date.now().toString(36)+'_'+Math.random().toString(36).slice(2)+'_'+Math.random().toString(36).slice(2),expectedVersion:this.data.settings.version,allowDentistViewBriefing:this.data.settingDraft};
      try{wx.setStorageSync(this._scope,body);if(JSON.stringify(wx.getStorageSync(this._scope))!==JSON.stringify(body))throw Error('storage');}catch(e){this.setData({errorMessage:'无法保留这次提交，尚未发送。'});return;}
      this._pending=body;this.send();
    }});
  },
  send(){
    const ctx=this.begin(false);if(!ctx)return;this.setData({busy:true,errorMessage:''});
    request({url:'/api/clinic/briefing-settings',method:'PUT',data:this._pending,capturedToken:ctx.token,isCurrent:()=>this.owns(ctx),success:s=>{
      if(!this.owns(ctx))return;
      try{wx.removeStorageSync(this._scope);if(wx.getStorageSync(this._scope))throw Error('storage');}catch(e){this.setData({busy:false,unknown:true,errorMessage:'已保存，本地记录尚未清除，请核对原提交。'});return;}
      this._pending=null;this.setData({unknown:false,successMessage:'简报权限已保存。',settings:s});this.load(ctx);
    },fail:r=>{
      if(r.statusCode===401&&this._visible&&this._ctx===ctx&&ctx.seq===this._seq&&!wx.getStorageSync(require('../../config.js').storage.token))ctx.token='';
      if(!this.owns(ctx))return;
      if([401,403].includes(r.statusCode)){this.clear();this.setData({state:'expired',errorMessage:'访问已变化，请重新进入。'});return;}
      const unknown=!r.statusCode||r.statusCode>=500;
      if(!unknown){this._keepSettingDraft=true;try{wx.removeStorageSync(this._scope);if(wx.getStorageSync(this._scope))throw Error('storage');this._pending=null;}catch(e){this.setData({busy:false,unknown:true,errorMessage:'本地提交仍待核对。'});return;}}
      this.setData({busy:false,unknown,errorMessage:unknown?'保存结果尚未确认，请核对原提交。':r.data&&r.data.message||'保存失败，草稿已保留。'});
    }});
  },
  cancel(){this.stop();this.setData({busy:false,errorMessage:this._pending?'原提交保留，可重新进入核对。':''});this.back();},
  back(){if(this.data.root){this.setData({...this._prior,root:'',rootName:''});const ctx=this.begin(false);if(ctx)this.load(ctx);return;}if(getCurrentPages().length>1)this.move(null,'navigateBack');else this.move('/pages/workbench/workbench','reLaunch');}
});
