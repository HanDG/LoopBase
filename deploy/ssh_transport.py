"""Authorized fixed host only; credential is read in memory, passed on an inherited pipe, never printed."""
import os,re,shlex,subprocess
from pathlib import Path
HOST='47.96.130.225'
def ssh(command,data=None,timeout=60):
    source=Path('/mnt/d/Project/sap-aura/sap-suite-delivery/scripts/deploy-to-aliyun.ps1').read_text(encoding='utf-8-sig')
    assert re.search(r"^\$RemoteHost\s*=\s*'([^']+)'",source,re.M).group(1)==HOST
    password=re.search(r"deploy-to-aliyun\.ps1\s+-SshPassword\s+'([^']+)'",source).group(1)
    known=Path.home()/'.ssh/known_hosts'
    assert known.is_file() and subprocess.run(['ssh-keygen','-F',HOST,'-f',str(known)],stdout=subprocess.DEVNULL).returncode==0,'Trusted host entry required'
    read,write=os.pipe()
    try:
        os.write(write,(password+'\n').encode());os.close(write);write=-1
        args=['sshpass','-d',str(read),'ssh','-T','-o','StrictHostKeyChecking=yes','-o','UserKnownHostsFile='+str(known),'-o','ConnectTimeout=15','-o','PreferredAuthentications=password','root@'+HOST]
        # Script text and binary upload are separate input modes; no secret-bearing command interpolation.
        args+=['bash -s'] if data is None else ['bash -Eeuo pipefail -c '+shlex.quote(command)]
        r=subprocess.run(args,input=command.encode() if data is None else data,capture_output=True,pass_fds=(read,),timeout=timeout)
    finally:
        os.close(read)
        if write!=-1:os.close(write)
    assert password.encode() not in r.stdout and password.encode() not in r.stderr
    return r
