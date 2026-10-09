const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');

const html = fs.readFileSync(path.resolve(__dirname, '../../miniapp/pages/workbench/business-flow.prototype.html'), 'utf8');
const scripts = [...html.matchAll(/<script[^>]*>([\s\S]*?)<\/script>/g)].map(match => match[1]);
scripts.forEach(script => new Function(script));
const ui = scripts[1].slice(0, scripts[1].indexOf('const walkthroughs='));
const demo = new Function(scripts[0] + ui + `;return {
  show(r,v,p='p1',recordTarget=p){role=r;view=v;person=p;target=recordTarget;return renderScreen();},
  tab(scope,value){uiTabs[scope]=value;},
  organize(value){organizeMode=value;},
  add(a,actor='owner',self='p1'){state=Flow.apply(state,a,actor,self).state;},
  record(){return JSON.stringify(state);}
};`)();

const before = demo.record();
demo.show('owner', 'profile');
for (const tab of ['overview', 'visits', 'referral', 'points']) {
  demo.tab('profile', tab);
  demo.show('owner', 'profile');
}
assert.equal(demo.record(), before, 'Switching sections must not change business records');
const doctor = demo.show('doctor', 'profile');
assert.ok(!doctor.includes('id="profile-tab-points"'), 'Point tab must remain hidden without permission');
assert.ok(!doctor.includes('剩余 100 Point'), 'Overview must obey the same Point permission');
const patient = demo.show('patient', 'points');
assert.ok(!patient.includes('李四'), 'Patient Point view must not expose the source patient');
assert.ok(!patient.includes('13800000002'), 'Patient Point view must not expose another phone');
assert.equal(demo.record(), before);
assert.ok(demo.show('owner','home').includes('查看关注依据'));
demo.organize('pending');
assert.ok(demo.show('owner','home').includes('已保存，稍后整理'));
assert.ok(!demo.show('owner','home').includes('查看关注依据'));
assert.ok(demo.show('owner','profile').includes('已保存原话'));
demo.organize('unavailable');
assert.ok(demo.show('owner','home').includes('以下为已登记记录'));
assert.equal(demo.record(),before,'Organization simulation must not mutate saved facts');
assert.ok(!demo.show('doctor','brief-source').includes('张三'));
assert.ok(!demo.show('patient','brief-source').includes('张三'));
assert.ok(!demo.show('patient','redeem-review').includes('核对本次兑现记录'));
demo.organize('ready');
demo.add({type:'book',patient:'p3',date:'2026-10-09',time:'15:00'});
assert.ok(demo.show('owner','home').includes('1 位患者、2 笔预约'));
demo.add({type:'request',patient:'p1',points:60},'patient');
const requestId=JSON.parse(demo.record()).requests[0].id,readBefore=demo.record();
assert.ok(demo.show('owner','home').includes('data-request-id="'+requestId+'"'));
assert.ok(demo.show('owner','home').includes('data-target="'+requestId+'"'));
demo.tab('messages','all');
assert.ok(demo.show('owner','messages').includes('data-request-id="'+requestId+'"'));
demo.show('owner','requests');demo.show('owner','request','p1',requestId);demo.show('owner','messages');
assert.equal(demo.record(),readBefore,'Reading any request entry must not mutate records');
demo.add({type:'redeem',patient:'p1',request:requestId,points:30,confirmed:true});
assert.ok(demo.show('owner','home').includes('尚待 30 Point'));
demo.add({type:'request.cancel',request:requestId,consent:true});
assert.ok(!demo.show('owner','home').includes('data-request-id="'+requestId+'"'));
const endedBefore=demo.record();assert.ok(demo.show('owner','request','p1',requestId).includes('已结束'));
assert.equal(demo.record(),endedBefore);
demo.add({type:'patient.add',name:'有来源患者',phone:'13800000007',ref:'p1',refDate:'2026-09-01',note:'接待登记依据',recordedAt:'2026-10-09 10:01:02（演示时间）'},'doctor');
const newId=JSON.parse(demo.record()).patients.at(-1).id;
demo.tab('profile','overview');const auditPage=demo.show('owner','profile',newId);
assert.ok(auditPage.includes('另一名牙医'));assert.ok(auditPage.includes('10:01:02'));assert.ok(auditPage.includes('2026-09-01'));
assert.ok(auditPage.includes('接待登记依据'));
assert.ok(!demo.show('patient','home',newId).includes('接待登记依据'));
console.log('PASS: G2/G4 same-source read-only entries and audit privacy, script syntax, section switching preserves records, doctor permissions, patient privacy.');
