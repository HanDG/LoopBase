"""Check only this task's Git diff/untracked files; never print or fingerprint the credential."""
import subprocess,sys,re
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase')
env=root/'loopbase-local.env'
assert not env.is_symlink()
values={line.split('=',1)[0].strip():line.split('=',1)[1].strip() for line in env.read_text(encoding='utf-8-sig').splitlines() if '=' in line and not line.lstrip().startswith('#')}
secret=values.get('loopbase.ai.api-key','').encode()
assert secret,'Configured key is absent; do not claim a scan'
subprocess.run(['git','check-ignore','-q','loopbase-local.env'],check=True)
assert subprocess.check_output(['git','ls-files','--','loopbase-local.env'])==b''
names=set()
assert len(sys.argv)<=2
if len(sys.argv)==2:
 assert re.fullmatch(r'[0-9a-f]{7,40}',sys.argv[1])
 names.update(name.decode() for name in subprocess.check_output(['git','diff','--name-only','-z',sys.argv[1],'HEAD']).split(b'\0') if name)
# Match the Windows checkout's newline normalization without changing saved Git configuration.
for command in [['git','-c','core.autocrlf=true','-c','core.safecrlf=false','diff','--name-only','-z','HEAD'],['git','ls-files','--others','--exclude-standard','-z']]:
 names.update(name.decode() for name in subprocess.check_output(command).split(b'\0') if name)
for name in sorted(names):
 file=root/name
 if file.is_file() and secret in file.read_bytes():raise AssertionError('Configured credential found in task file: '+name)
print('PASS',len(names),'Git-discovered files checked; configured key absent, ignored env untracked. No credential value or derived identifier exported.')
