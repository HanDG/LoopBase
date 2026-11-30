/* Fixture layout review from the actual WXML/WXSS. This is not a WeChat compiler or native-device test. */
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm'),assert=require('node:assert/strict');
const root=path.resolve(__dirname,'..'),ui=require('../miniapp/utils/clinic-ui.js');
const escape=x=>String(x??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
function parse(source){
  const top={children:[]},stack=[top];
  const tokens=source.match(/<!--[\s\S]*?-->|<\/?[\w:-]+(?:[^"'<>]|"[^"]*"|'[^']*')*\/?>|[^<]+/g)||[];
  assert.equal(tokens.join(''),source,'Unparsed template text');
  for(const token of tokens){
    if(token.startsWith('<!--'))continue;
    if(token.startsWith('</')){const name=token.match(/^<\/([\w:-]+)/)[1];assert.equal(stack.pop().tag,name,'Mismatched template tag');continue;}
    if(!token.startsWith('<')){stack.at(-1).children.push({text:token});continue;}
    const name=token.match(/^<([\w:-]+)/)[1],attrs={};
    const raw=token.slice(name.length+1).replace(/\/?>$/,'');
    for(const m of raw.matchAll(/([\w:-]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'))?/g))attrs[m[1]]=m[2]??m[3]??true;
    const node={tag:name,attrs,children:[]};stack.at(-1).children.push(node);if(!token.endsWith('/>'))stack.push(node);
  }
  assert.equal(stack.length,1,'Unclosed template tag');return top.children;
}
function evaluate(expr,data){try{return vm.runInNewContext(expr,data,{timeout:100});}catch{return undefined;}}
function value(raw,data){if(typeof raw!=='string')return raw;const m=raw.match(/^{{([\s\S]*)}}$/);return m?evaluate(m[1],data):raw.replace(/{{([\s\S]*?)}}/g,(_,x)=>String(evaluate(x,data)??''));}
function render(nodes,data){
  let html='',chain=null;
  for(const n of nodes){
    if(n.text!==undefined){html+=escape(value(n.text,data));continue;}
    const a=n.attrs;
    if('wx:if'in a){const yes=!!value(a['wx:if'],data);chain=yes;if(!yes)continue;}
    else if('wx:elif'in a){const yes=!chain&&!!value(a['wx:elif'],data);chain=chain||yes;if(!yes)continue;}
    else if('wx:else'in a){const yes=!chain;chain=true;if(!yes)continue;}
    else chain=null;
    if('wx:for'in a){const rows=value(a['wx:for'],data)||[];html+=Array.from(rows).map((item,index)=>render([{...n,attrs:Object.fromEntries(Object.entries(a).filter(([k])=>!['wx:for','wx:if','wx:elif','wx:else'].includes(k)))}],{...data,[a['wx:for-item']||'item']:item,[a['wx:for-index']||'index']:index})).join('');continue;}
    if(n.tag==='block'){html+=render(n.children,data);continue;}
    if(n.tag==='ai-summary'){html+='<div class="lb-hint">情况整理（点击后使用）</div>';continue;}
    const tag={view:'div',text:'span',picker:'div',switch:'input','checkbox-group':'div',checkbox:'input',label:'label'}[n.tag]||n.tag;
    let attrs='';for(const key of ['class','aria-label','placeholder','maxlength','value'])if(a[key]!==undefined)attrs+=' '+key+'="'+escape(value(a[key],data))+'"';
    if(value(a.disabled,data))attrs+=' disabled';
    if(n.tag==='switch'||n.tag==='checkbox')attrs+=' type="checkbox"'+(value(a.checked,data)?' checked':'');
    if(tag==='input'){html+='<input'+attrs+'>';continue;}
    html+='<'+tag+attrs+'>'+(tag==='textarea'?escape(value(a.value,data)):render(n.children,data))+'</'+tag+'>';
  }return html;
}
function css(file,seen=new Set()){
  file=path.resolve(file);if(seen.has(file))return '';seen.add(file);
  return fs.readFileSync(file,'utf8').replace(/@import\s+"([^"]+)";/g,(_,name)=>css(path.resolve(path.dirname(file),name),seen)).replace(/(-?[\d.]+)rpx/g,(_,n)=>`calc(100vw * ${n} / 750)`);
}
function definition(name){let result;global.Page=p=>{result=p;};const file=path.join(root,'miniapp/pages',name,name+'.js');delete require.cache[require.resolve(file)];require(file);return result;}
const contact={id:'9',name:'林女士',phone:'13900009111',relationship:'PARENT',primary:true,preference:'UNSPECIFIED',linkedCount:2};
const child={id:'11',name:'小林',phone:contact.phone,identityId:null,contacts:[contact],note:'妈妈说本周比较忙，下周再确认。',notePreview:'妈妈说本周比较忙，下周再确认。',contactDate:'',referrerId:null,createdRoleLabel:'老板',displayCreatedAt:'2026-11-30 09:20',registeredPhone:''};
const task=ui.task({id:'21',patientId:'11',patientName:'小林',title:'确认下次来诊时间',dueDate:'2026-11-30',duePeriod:'AFTERNOON',dueTime:'',state:'OPEN',version:'1',contactName:contact.name,contactPhone:contact.phone,history:[{id:'1',result:'NO_ANSWER',note:'上午未接通，稍后再问。',recordedAt:'2026-11-30T02:10:00Z',actorRole:'OWNER',after:{}}]});
const visit={next:{id:'31',date:'2026-12-03',time:'10:30',durationMinutes:'30'},overdueCount:'0',planPreviews:[{id:'1',title:'后续来诊安排',expectedDate:'2026-12-17'}]};
const subjects=[{grantId:'1',patientId:'11',label:'小林 · 家属代办'},{grantId:'2',patientId:'12',label:'小安 · 家属代办'}];
const cases=[
 ['today','workbench',{state:'ready',tenantName:'安心牙科诊所',roleType:'OWNER',isOwner:true,area:'today',todayLabel:'2026-11-30',exchangeCount:'1',briefingAllowed:true,briefing:{bookedAppointmentsCount:'2',bookedCustomerCount:'2',bookedAppointments:[{id:'31',time:'10:30',name:'小林',durationMinutes:'30'},{id:'32',time:'14:00',name:'王女士',durationMinutes:'30'}]},followupSummary:{dueCount:'2',patientCount:'2',overdueCount:'1',unscheduledCount:'0',items:[{id:'21',patientName:'小林',title:'确认下次来诊时间',dueDate:'2026-11-30',duePeriod:'AFTERNOON'}]}}],
 ['more-owner','workbench',{state:'ready',tenantName:'安心牙科诊所',roleType:'OWNER',isOwner:true,area:'more',todayLabel:'2026-11-30',exchangeCount:'1',briefingAllowed:true}],
 ['more-dentist','workbench',{state:'ready',tenantName:'安心牙科诊所',roleType:'FRONTDESK',isOwner:false,area:'more',todayLabel:'2026-11-30',briefingAllowed:false}],
 ['register','patients',{state:'ready',view:'form',mode:'create',isOwner:true,tenantName:'安心牙科诊所'}],
 ['customer','patients',{state:'ready',view:'detail',tab:'overview',isOwner:true,tenantName:'安心牙科诊所',patient:child}],
 ['followup-new','followups',{state:'ready',view:'form',mode:'create',patient:child,contacts:[{id:null,label:'暂不指定联系人'},{...contact,label:'林女士 · 13900009111'}]}],
 ['followup-result','followups',{state:'ready',view:'form',mode:'result',task,resultIndex:1,form:{...definition('followups').data.form,result:'RECONTACT',note:'妈妈说下周再问。',nextDate:'2026-12-07'}}],
 ['followup-detail','followups',{state:'ready',view:'detail',task}],
 ['family-appointments','appointments',{state:'ready',member:true,selectedPerson:{name:'小林',proxy:true},scope:{role:'MEMBER',patientId:'11',today:'2026-11-30'},date:'2026-11-30',opening:{configured:true,weekly:[],closedDates:[],durationMinutes:'30'},items:[]}],
 ['family-plans','visit-plans',{state:'ready',member:true,selectedPerson:{name:'小林',proxy:true},items:[]}],
 ['member-entry','member',{state:'entry',scene:'clinic-a',simulated:false,phoneAvailable:true,phoneButtons:[{attempt:'fixture'}]}],
 ['family-home','member-home',{state:'ready',me:{tenantName:'安心牙科诊所',name:'小林',proxy:true},subjects,subjectIndex:0,visitSummary:visit}],
 ['self-home','member-home',{state:'ready',me:{tenantName:'安心牙科诊所',name:'林女士',proxy:false},balance:'120',subjects:[{label:'林女士 · 本人'}],visitSummary:visit}]
];
const target=path.resolve(process.argv[2]||path.join(root,'backend/target/ui-preview'));fs.mkdirSync(target,{recursive:true});
const baseCss='*{box-sizing:border-box}body{margin:0;font-family:-apple-system,BlinkMacSystemFont,"Noto Sans CJK SC",sans-serif}button,input,textarea{font-family:inherit}button{display:block;width:100%;text-align:center}span{display:block}input[type=checkbox]{width:36px;height:24px;flex:none}';
const manifest=[];
for(const [id,name,overrides] of cases){
 const def=definition(name),data={...structuredClone(def.data),...overrides};
 const wxml=fs.readFileSync(path.join(root,'miniapp/pages',name,name+'.wxml'),'utf8'),tree=parse(wxml);
 const bindingWalk=nodes=>{for(const n of nodes){if(!n.tag)continue;for(const [key,method]of Object.entries(n.attrs))if(/^bind/.test(key))assert.equal(typeof def[method],'function',name+' missing event '+method);bindingWalk(n.children);}};bindingWalk(tree);
 const body=render(tree,data);if(id==='more-dentist'){assert.ok(!body.includes('员工管理'));assert.ok(!body.includes('积分查看权限'));}
 if(id==='family-plans'||id==='family-appointments'){assert.ok(body.includes('小林'));assert.ok(body.includes('当前就诊人'));}
 if(id==='family-home'){assert.ok(!body.includes('我的积分'));assert.ok(!body.includes('申请兑换'));}
 if(id==='register'){assert.ok(!body.includes('查找直接推荐人'));assert.ok(!body.includes('情况备注'));}
 if(id==='today'){assert.ok(!body.includes('员工管理'));assert.ok(!body.includes('简报查看权限'));}
 if(id==='followup-new'){assert.ok(!body.includes('这次情况的原话'));assert.ok(!body.includes('YYYY-MM-DD'));}
 const html='<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>布局检查 · '+id+'</title><style>'+baseCss+css(path.join(root,'miniapp/app.wxss'))+css(path.join(root,'miniapp/pages',name,name+'.wxss'))+'</style></head><body>'+body+'</body></html>';
 fs.writeFileSync(path.join(target,id+'.html'),html);manifest.push({id,page:name,file:id+'.html'});
}
fs.writeFileSync(path.join(target,'manifest.json'),JSON.stringify({fixtureOnly:true,notNativeWeChat:true,cases:manifest},null,2)+'\n');
console.log('PASS '+manifest.length+' template/binding and visible-region cases; previews: '+target);
