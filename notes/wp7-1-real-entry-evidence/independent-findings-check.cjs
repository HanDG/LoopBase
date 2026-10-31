const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),os=require('node:os'),vm=require('node:vm');
const root=path.resolve(__dirname,'../..');
const cases={
  indexNavigationRecovery() {
    let app,definition,pages=[];const navigation=[],logins=[];
    global.App=p=>app=p;global.Page=p=>definition=p;global.getCurrentPages=()=>pages;
    global.wx={getStorageSync:()=>'',reLaunch:r=>navigation.push(r),showToast(){},login:r=>logins.push(r)};
    require('../../miniapp/app.js');require('../../miniapp/pages/index/index.js');
    const index={...definition,data:structuredClone(definition.data),setData(v){Object.assign(this.data,v);}};
    let shown=0;const onShow=index.onShow;index.onShow=function(){shown++;return onShow.call(this);};
    pages=[index]; index.onLoad({scene:'clinic-a'});const original=navigation[0];
    app.onShow({path:'pages/index/index',scene:1011,query:{scene:'clinic-b'}});const replacement=navigation[1];
    original.fail();replacement.fail();
    assert.equal(index.data.state,'failed','interrupted index needs a durable retry card');
    assert.ok(index.data.errorMessage);assert.equal(logins.length,0);
    assert.equal(shown,1,'restore the Page show lifecycle as well as its retry state');
    index.retry();assert.equal(navigation.at(-1).url,'/pages/member/member?scene=clinic-b','retry must retain the newest clinic');
    original.fail();assert.equal(index.data.state,'loading','old failure cannot overwrite the new retry');
  },
  canonicalOutputBoundary() {
    const fixture=fs.mkdtempSync(path.join(os.tmpdir(),'loopbase-entry-symlink-'));
    const source=path.join(fixture,'miniapp');fs.mkdirSync(source);
    fs.writeFileSync(path.join(source,'config.js'),'module.exports={storage:{token:"fixture"}};');
    fs.writeFileSync(path.join(source,'project.config.json'),JSON.stringify({setting:{urlCheck:false}}));
    const actual=path.join(root,'scripts/loopbase-miniapp-build.cjs'),mod={exports:{}};
    function load(name) {
      if(name==='node:child_process')return {execFileSync:(_cmd,args)=>args[0]==='rev-parse'?'f'.repeat(40):''};
      if(name==='./loopbase-release-check.cjs')return require('../../scripts/loopbase-release-check.cjs');
      if(name==='../miniapp/utils/entry-scene.js')return require('../../miniapp/utils/entry-scene.js');
      return require(name);
    }
    // Only Git metadata is stubbed; run the actual filesystem boundary/collector/writer in a disposable source tree.
    vm.runInNewContext(fs.readFileSync(actual,'utf8'),{require:load,module:mod,__dirname:path.join(fixture,'scripts'),Buffer,console});
    const build=mod.exports,alias=path.join(fixture,'aliased-source');fs.symlinkSync(source,alias,'dir');
    assert.throws(()=>build(path.join(alias,'candidate'),'wx0000000000000001',['clinic-a']),/outside the source/);
    assert.equal(fs.existsSync(path.join(source,'candidate')),false,'the source must remain untouched');
    const outside=path.join(fixture,'outside');fs.mkdirSync(outside);const outsideAlias=path.join(fixture,'aliased-outside');fs.symlinkSync(outside,outsideAlias,'dir');
    const result=build(path.join(outsideAlias,'candidate'),'wx0000000000000001',['clinic-a']);
    assert.ok(fs.existsSync(path.join(outside,'candidate/candidate-manifest.json')));
    assert.equal(result.accountVerified,false);assert.equal(result.uploaded,false);
  }
};
let failures=0;
for(const [name,run] of Object.entries(cases)) {
 try{run();console.log('PASS independent finding regression:',name);}catch(error){failures++;console.error('FAIL',name,error.message);}
}
process.exitCode=failures?1:0;
