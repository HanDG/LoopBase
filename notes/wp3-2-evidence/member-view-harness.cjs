const assert=require('node:assert/strict');
const config=require('../../miniapp/config.js');
module.exports=function(route){
 const requests=[],navigation=[],storage=new Map([[config.storage.token,'member-A']]);let definition,depth=2;
 global.Page=p=>definition=p;global.getCurrentPages=()=>Array(depth).fill({});
 global.wx={getStorageSync:k=>storage.get(k)||'',setStorageSync:(k,v)=>storage.set(k,v),removeStorageSync:k=>storage.delete(k),request:r=>requests.push(r),
  navigateTo:r=>{navigation.push(r);depth++;},redirectTo:r=>navigation.push(r),reLaunch:r=>{navigation.push(r);depth=1;},navigateBack:r=>{navigation.push({back:true,...r});depth--;},pageScrollTo:r=>navigation.push({scroll:r.scrollTop}),showToast(){}};
 if(process.env.MEMBER_READ_UNSAFE==='1')require('../../miniapp/utils/member-read.js').owns=()=>true;
 require('../../miniapp/pages/'+route+'/'+route+'.js');
 const page=(options={scene:'clinic-a'})=>{const p=Object.assign({},definition,{data:structuredClone(definition.data),setData(v){Object.assign(this.data,v);}});p.onLoad(options);p.onShow();return p;};
 const reply=(body,status=200,r=requests.at(-1))=>r.success({statusCode:status,data:body});
 const me={patientId:1,name:'本人A',phoneTail:'6001',tenantName:'甲诊所',roleType:'MEMBER',verificationSource:'FAKE'};
 return {assert,config,requests,navigation,storage,page,reply,me,depth:v=>depth=v};
};
