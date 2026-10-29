"""Authorized fixed host only; credential is read in memory, passed on an inherited pipe, never printed."""
import os,re,shlex,subprocess
from pathlib import Path
HOST='47.96.130.225'
def _auth():
    source=Path('/mnt/d/Project/sap-aura/sap-suite-delivery/scripts/deploy-to-aliyun.ps1').read_text(encoding='utf-8-sig')
    assert re.search(r"^\$RemoteHost\s*=\s*'([^']+)'",source,re.M).group(1)==HOST
    password=re.search(r"deploy-to-aliyun\.ps1\s+-SshPassword\s+'([^']+)'",source).group(1)
    known=Path.home()/'.ssh/known_hosts'
    assert known.is_file() and subprocess.run(['ssh-keygen','-F',HOST,'-f',str(known)],stdout=subprocess.DEVNULL).returncode==0,'Trusted host entry required'
    return password,known

def ssh(command,data=None,timeout=60):
    password,known=_auth()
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

def private_admin_tunnel(container_address):
    """Temporary SSH-only setup path, no public host port or proxy route."""
    import ipaddress
    assert ipaddress.ip_address(container_address).is_private and container_address.startswith('172.')
    bind='127.0.0.1'
    password,known=_auth()
    read,write=os.pipe()
    try:
        os.write(write,(password+'\n').encode());os.close(write);write=-1
        args=['sshpass','-d',str(read),'ssh','-T','-N','-o','StrictHostKeyChecking=yes',
              '-o','UserKnownHostsFile='+str(known),'-o','ExitOnForwardFailure=yes',
              '-o','ConnectTimeout=15','-o','ServerAliveInterval=30','-o','ServerAliveCountMax=3',
              '-o','PreferredAuthentications=password','-L',bind+':18930:'+container_address+':8090','root@'+HOST]
        process=subprocess.Popen(args,stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,
                                 stderr=subprocess.DEVNULL,pass_fds=(read,),start_new_session=True)
    finally:
        os.close(read)
        if write!=-1:os.close(write)
    return process,'http://'+bind+':18930/login.html'
