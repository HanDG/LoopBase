const h=require('./member-view-harness.cjs')('member-home');
const {assert,config,requests,navigation,storage,page,reply,me}=h;
const p=page();assert.equal(p.data.balance,null);assert.ok(requests.at(-1).url.endsWith('/api/member/me'));
reply(me);reply({balance:'9007199254740993',asOf:'server-time'});
assert.equal(p.data.balance,'9007199254740993');p.openPoints();p.openPoints();assert.equal(navigation.length,1);assert.equal(navigation[0].url,'/pages/member-points/member-points?scene=clinic-a');
for(const stage of ['me','summary'])for(const boundary of ['refresh','hide','unload','logout','entry'])for(const status of [200,401,500]) {
 storage.set(config.storage.token,'member-A');const q=page();if(stage==='summary')reply(me);
 const old=requests.at(-1);
 if(boundary==='refresh')q.reload();else if(boundary==='hide'){q.onHide();q.onShow();}else if(boundary==='unload')q.onUnload();else if(boundary==='logout')q.logout();else q.goEntry();
 storage.set(config.storage.token,'member-A');const before=structuredClone(q.data),count=requests.length,nav=navigation.length;
 reply(stage==='me'?me:{balance:'wrong-old-balance'},status,old);
 assert.equal(storage.get(config.storage.token),'member-A',stage+'/'+boundary+'/'+status);
 assert.deepEqual(q.data,before);assert.equal(requests.length,count);assert.equal(navigation.length,nav);
}
storage.set(config.storage.token,'member-A');const fail=page();reply(me);reply({message:'暂不可用'},500);
assert.equal(fail.data.balance,null);assert.equal(fail.data.state,'error');fail.reload();assert.ok(requests.at(-1).url.endsWith('/api/member/me'));
reply(me);reply({balance:'0',asOf:'now'});assert.equal(fail.data.balance,'0');
fail.reload();reply({},401);assert.equal(fail.data.me,null);assert.equal(fail.data.balance,null);assert.equal(fail.data.state,'expired');
assert.ok(requests.every(r=>r.method==='GET'||r.url.endsWith('/api/session/logout')));
const missing=page({});assert.equal(missing.data.state,'expired');missing.goEntry();assert.equal(navigation.at(-1).url,'/pages/member/member');
storage.set(config.storage.token,'member-A');const hidden=page();hidden.onHide();const navBefore=navigation.length;hidden.goEntry();hidden.logout();assert.equal(navigation.length,navBefore);assert.equal(storage.get(config.storage.token),'member-A');
console.log('PASS home: exact balance, failed reads never show zero, current 401 clears data, 30 same-token in-flight boundaries, direct entry and read-only recovery.');
