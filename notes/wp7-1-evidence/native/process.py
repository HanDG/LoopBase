"""Restart/crash ONLY the process whose verified command belongs to this fixture."""
import os,signal,subprocess,sys,time
from pathlib import Path
assert len(sys.argv)==3 and sys.argv[1] in {'server','proxy'} and sys.argv[2] in {'restart','crash','scheduled','start'}
owned=Path('/tmp/loopbase-wp71-native-20261029');kind,action=sys.argv[1:]
pid=int((owned/(kind+'.pid')).read_text())
if sys.argv[2]=='start':
    assert not Path('/proc',str(pid)).exists() or Path('/proc',str(pid),'stat').read_text().split()[2]=='Z'
command=Path('/proc',str(pid),'cmdline').read_bytes().replace(b'\0',b' ').decode() if action!='start' else ''
expected=str(owned/'application.jar') if kind=='server' else '/notes/wp7-1-evidence/native/fault-proxy.py'
assert action=='start' or expected in command
if action!='start':os.kill(pid,signal.SIGKILL if action=='crash' else signal.SIGTERM)
for _ in range(100):
    if not Path('/proc',str(pid)).exists():break
    try:
        if Path('/proc',str(pid),'stat').read_text().split()[2]=='Z':break
    except FileNotFoundError:break
    time.sleep(.1)
else:raise AssertionError('Owned process did not stop')
if action=='crash':print('Stopped owned',kind,pid,'at explicit recovery boundary');sys.exit()
args=['python3','/mnt/d/Project/LoopBase/notes/wp7-1-evidence/native/fault-proxy.py'] if kind=='proxy' else [
 'java','-Dloader.main=com.loopbase.evidence.Wp71Native','-Dloader.path='+str(owned/'fixture'),'-cp',str(owned/'application.jar'),
 'org.springframework.boot.loader.launch.PropertiesLauncher','--spring.config.additional-location=file:'+str(owned/'application.properties'),
 '--spring.config.import=optional:file:/tmp/loopbase-wp71-empty.properties','--loopbase.notifications.scheduled='+str(action in {'scheduled','start'}).lower()]
with (owned/(kind+'-restart.log')).open('a') as log:p=subprocess.Popen(args,stdout=log,stderr=log,start_new_session=True)
(owned/(kind+'.pid')).write_text(str(p.pid));print('Started owned',kind,p.pid,'scheduled',action in {'scheduled','start'})
