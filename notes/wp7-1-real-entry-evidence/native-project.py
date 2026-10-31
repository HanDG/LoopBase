"""WSL only: copy the existing local DevTools project with explicit FAKE; never upload."""
import hashlib,json,shutil,tempfile,subprocess,ipaddress
from pathlib import Path
root=Path(__file__).resolve().parents[2]
parent=Path('/mnt/c/Users/HanDianGuang/AppData/Local/Temp')
target=Path(tempfile.mkdtemp(prefix='loopbase-entry-local-',dir=parent))
shutil.copytree(root/'miniapp',target/'miniapp',ignore=shutil.ignore_patterns('project.private.config.json'))
local_ip=next(ip for ip in subprocess.check_output(['hostname','-I'],text=True).split() if ipaddress.ip_address(ip).version==4 and ipaddress.ip_address(ip).is_private)
config={'baseUrl':'http://'+local_ip+':18981','fakeIdentity':True,'fakeMemberAuthorization':True,
 'simIdentities':['entry-owner','entry-dentist'],
 'memberFixtures':[{'label':'人工客户甲','loginCode':'entry-a-login','phoneAuthorizationCode':'entry-a-phone','reloginCode':'dev:openid:entry-member-a'},
                   {'label':'人工客户乙','loginCode':'entry-b-login','phoneAuthorizationCode':'entry-b-phone','reloginCode':'dev:openid:entry-member-b'}],
 'storage':{'token':'loopbase_entry_local_token','simIdentity':'loopbase_entry_local_identity'}}
(target/'miniapp/config.js').write_text('module.exports = '+json.dumps(config,ensure_ascii=False,indent=2)+';\n')
project=json.loads((root/'project.config.json').read_text())
project.update(projectname='LoopBase-entry-local-only')
project['setting']['urlCheck']=False
conditions={'miniprogram':{'list':[
 {'name':'工作人员','pathName':'pages/index/index','query':'loggedOut=1'},
 {'name':'客户甲入口','pathName':'pages/index/index','query':'scene=clinic-a'},
 {'name':'客户乙入口','pathName':'pages/member/member','query':'scene=clinic-b'},
 {'name':'无效入口','pathName':'pages/index/index','query':'scene=%25invalid'}]}}
project['condition']=conditions
(target/'project.config.json').write_text(json.dumps(project,ensure_ascii=False,indent=2))
(target/'project.private.config.json').write_text(json.dumps({'projectname':project['projectname'],'condition':conditions},ensure_ascii=False,indent=2))
files=[{'path':str(p.relative_to(root/'miniapp')),'sha256':hashlib.sha256(p.read_bytes()).hexdigest()} for p in sorted((root/'miniapp').rglob('*')) if p.is_file() and p.name!='project.private.config.json']
record={'project':str(target),'windowsProject':str(target).replace('/mnt/c/','C:/'),
 'sourceFiles':files,'artificialOnly':True,'fakeIdentity':True,'fakeMemberAuthorization':True,
 'existingLocalProjectAppidOnly':True,'legalDomainCheck':False,'notARealReleaseCandidate':True,'uploaded':False}
(root/'notes/wp7-1-real-entry-evidence/native-project.json').write_text(json.dumps(record,ensure_ascii=False,indent=2))
print('PASS isolated FAKE project created; existing project identifier for local compilation only, no account changed:',record['windowsProject'])
