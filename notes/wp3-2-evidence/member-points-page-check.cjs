const h=require('./member-view-harness.cjs')('member-points');
const {assert,config,requests,navigation,storage,page,reply,me}=h;
const entry=(id,delta='20')=>({id,kind:'REWARD',label:'推荐奖励',delta,balanceBefore:'0',balanceAfter:delta,recordedAt:'server-time',originalEntryId:null});
const rows=(items,more=false,cursor=null)=>({items,hasMore:more,nextBeforeId:cursor});
const p=page();reply(me);reply(rows([entry('9007199254740993')],true,'9007199254740993'));
assert.equal(p.data.items[0].signedDelta,'+20');p.more();const pending=requests.at(-1),count=requests.length;p.more();assert.equal(requests.length,count);
assert.equal(p.display({...entry('1'),recordedAt:'2026-10-23 18:46:21.401791+08'}).displayTime,'2026-10-23 18:46');
pending.fail({errMsg:'response lost'});assert.equal(p.data.items.length,1);p.retry();assert.ok(requests.at(-1).url.endsWith('beforeId=9007199254740993'));
reply(rows([entry('2','-3')]));assert.equal(p.data.items.length,2);assert.equal(p.data.items[1].signedDelta,'-3');
p.onPageScroll({scrollTop:100});p.onHide();assert.equal(p.data.hasMore,false);assert.equal(p.data.nextBeforeId,null);p.onShow();assert.equal(p.data.items.length,0);reply(me);reply(rows([entry('9007199254740993')],true,'9007199254740993'));reply(rows([entry('2','-3')]));
assert.equal(p.data.items.length,2);assert.equal(navigation.at(-1).scroll,100);
p.switchTab({currentTarget:{dataset:{tab:'ALL'}}});reply(me);reply(rows([]));assert.equal(p.data.tab,'ALL');assert.equal(p.data.items.length,0);assert.equal(p.data.state,'ready');
for(const stage of ['me','list','more','detail'])for(const boundary of ['refresh','hide','tab','logout','home'])for(const status of [200,401,500]) {
 storage.set(config.storage.token,'member-A');const q=page(stage==='detail'?{scene:'clinic-a',entryId:'7'}:undefined);
 if(stage!=='me')reply(me);
 if(stage==='more'){reply(rows([entry('8')],true,'8'));q.more();}
 const old=requests.at(-1);
 if(boundary==='refresh')q.reload();else if(boundary==='hide'){q.onHide();q.onShow();}else if(boundary==='tab')q.switchTab({currentTarget:{dataset:{tab:'ALL'}}});else if(boundary==='logout')q.logout();else q.goHome();
 storage.set(config.storage.token,'member-A');const before=structuredClone(q.data),count=requests.length,nav=navigation.length;
 reply(stage==='me'?me:stage==='detail'?entry('7'):rows([entry('stale')]),status,old);
 assert.deepEqual(q.data,before,stage+'/'+boundary+'/'+status);assert.equal(storage.get(config.storage.token),'member-A');assert.equal(requests.length,count);assert.equal(navigation.length,nav);
}
storage.set(config.storage.token,'member-A');const detail=page({scene:'clinic-a',entryId:'9007199254740993'});reply(me);
assert.ok(requests.at(-1).url.endsWith('/9007199254740993'));reply({...entry('9007199254740993','-3'),kind:'DEDUCT',originalEntryId:'1'});detail.openOriginal();
assert.equal(navigation.at(-1).url,'/pages/member-points/member-points?scene=clinic-a&entryId=1');
detail.onHide();detail.onShow();reply(me);reply({...entry('9007199254740993','-3'),kind:'DEDUCT',originalEntryId:'1'});
h.depth(1);detail.back();assert.equal(navigation.at(-1).url,'/pages/member-home/member-home?scene=clinic-a');
const direct=page({entryId:'2'});reply(me);reply({},404);assert.equal(direct.data.state,'error');direct.back();assert.equal(navigation.at(-1).url,'/pages/member-home/member-home');
storage.set(config.storage.token,'member-A');const changed=page();reply(me);reply(rows([entry('8')],true,'8'));storage.set(config.storage.token,'member-B');changed.more();
assert.equal(changed.data.items.length,0);assert.ok(requests.at(-1).url.endsWith('/api/member/me'));
storage.set(config.storage.token,'member-A');const staleCursor=page();reply(me);reply(rows([entry('7')],true,'7'));
staleCursor.onHide();assert.equal(staleCursor.data.hasMore,false,'hidden views must clear their cursor capability');assert.equal(staleCursor.data.nextBeforeId,null);
const homeReturn=page();reply(me);reply(rows([]));h.depth(3);homeReturn.goHome();assert.equal(getCurrentPages().length,1,'home return must collapse the old list/detail stack');
console.log('PASS points: exact IDs, tabs, cursor retry, duplicate clicks, restored list/scroll, 60 same-token boundaries, source-aware detail/original/back and identity cache clearing.');
