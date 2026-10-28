"""Check Git-discovered task files only; configured credentials and real admin phone never leave memory."""
import re,subprocess
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');env=root/'loopbase-local.env'
values={l.split('=',1)[0].strip():l.split('=',1)[1].strip() for l in env.read_text(encoding='utf-8-sig').splitlines() if '=' in l and not l.lstrip().startswith('#')}
private=[values.get(k,'').encode() for k in ['loopbase.ai.api-key','loopbase.wechat.secret','loopbase.admin.bootstrap-phone']]
source=Path('/mnt/d/Project/sap-aura/sap-suite-delivery/scripts/deploy-to-aliyun.ps1').read_text(encoding='utf-8-sig')
private.append(re.search(r"deploy-to-aliyun\.ps1\s+-SshPassword\s+'([^']+)'",source).group(1).encode())
assert all(private)
subprocess.run(['git','check-ignore','-q','loopbase-local.env'],cwd=root,check=True)
assert not subprocess.check_output(['git','ls-files','--','loopbase-local.env'],cwd=root)
files=set()
for args in [['git','-c','core.autocrlf=true','-c','core.safecrlf=false','diff','--name-only','-z','300e7a3'],['git','ls-files','--others','--exclude-standard','-z']]:
 files.update(x.decode() for x in subprocess.check_output(args,cwd=root).split(b'\0') if x)
for name in files:
 p=root/name
 if p.is_file():assert all(secret not in p.read_bytes() for secret in private),'Private data found in '+name
print('PASS',len(files),'task files; SSH/WeChat/LLM credentials and full real admin phone absent. Ignored env untracked; no values/fingerprints exported.')
