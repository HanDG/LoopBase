const assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const source=fs.readFileSync('miniapp/pages/visit-plans/visit-plans.wxml','utf8');
function expression(scope,form=false){
 const pattern=form?/<text wx:if="{{!templates}}" class="preview">{{([\s\S]*?)}}<\/text>/:/<text class="section-title">当前：{{detail.current.title}}<\/text><text>{{([\s\S]*?)}}<\/text>/;
 const match=source.match(pattern);assert.ok(match,'current step time expression reachable');return vm.runInNewContext(match[1],scope);
}
const detail={currentStepId:'2',current:{expectedDate:'2026-11-01'},bookedAppointment:{stepId:'2',date:'2026-10-31',time:'13:00'}};
assert.equal(expression({detail}),'已预约 2026-10-31 13:00');
assert.equal(expression({templates:false,detail,item:{id:'2',previewDate:'2026-11-01'}},true),'已预约 2026-10-31 13:00');
detail.bookedAppointment.stepId='1';assert.equal(expression({detail}),'预计 2026-11-01，尚未预约');
detail.bookedAppointment=null;assert.equal(expression({detail}),'预计 2026-11-01，尚未预约');
assert.equal(expression({templates:false,detail,item:{actualCompletedDate:'2026-10-25'}},true),'实际完成 2026-10-25');
console.log('PASS actual WXML current-step and adjustment-preview labels prioritize matching booking; old-step booking does not label new step booked.');
