const fs=require('node:fs');
const assert=require('node:assert/strict');
const pages=JSON.parse(fs.readFileSync('miniapp/app.json','utf8')).pages;
assert(!pages.includes('pages/login-confirm/login-confirm'));
for(const page of ['index','tenants','workbench']) {
  assert(!fs.readFileSync(`miniapp/pages/${page}/${page}.wxml`,'utf8').includes('goLoginConfirm'));
  assert(!fs.readFileSync(`miniapp/pages/${page}/${page}.js`,'utf8').includes('/pages/login-confirm/login-confirm'));
}
for(const page of ['member','appointments','visit-plans','workbench','patients','points']) assert(pages.includes(`pages/${page}/${page}`));
console.log('PASS miniapp admin route, 3 entry/handler removals, 6 retained clinic/member routes.');
