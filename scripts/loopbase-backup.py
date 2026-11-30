#!/usr/bin/env python3
"""Explicit LoopBase-only dump/new-database restore; never drops or overwrites a database."""
import argparse,datetime,hashlib,json,re,subprocess,sys,uuid
from pathlib import Path

def run(args,**kwargs):
    return subprocess.run(args,check=True,**kwargs)
def sql(container,query):
    return subprocess.check_output(['docker','exec',container,'psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','postgres','-qAtc',query],universal_newlines=True).strip()
def location(value):
    p=Path(value)
    if not p.is_absolute() or p!=p.resolve() or any(x.is_symlink() for x in [p,*p.parents]):raise ValueError('Absolute non-symlink backup path required')
    allowed=str(p).startswith('/tmp/loopbase-wp71-') or p==Path('/var/backups/loopbase') or Path('/var/backups/loopbase') in p.parents
    if not allowed:raise ValueError('Backup location outside approved LoopBase area')
    return p
def main():
    a=argparse.ArgumentParser();a.add_argument('action',choices=['backup','restore']);a.add_argument('--container',default='loopbase-pg');a.add_argument('--database',required=True);a.add_argument('--directory');a.add_argument('--backup')
    a.add_argument('--expected-source-container-id');a.add_argument('--expected-target-container-id');x=a.parse_args()
    if not re.fullmatch(r'loopbase(?:_[a-z0-9_]+)?',x.database):raise ValueError('Invalid LoopBase database')
    metadata='{"id":"{{.Id}}","project":"{{index .Config.Labels "com.docker.compose.project"}}"}'
    info=json.loads(subprocess.check_output(['docker','inspect','--format',metadata,x.container],universal_newlines=True))
    if info['project']!='loopbase':raise ValueError('Not a LoopBase container')
    container=info['id']
    if x.action=='backup':
        folder=location(x.directory or '');folder.mkdir(parents=True,exist_ok=True,mode=0o700)
        file=folder/('backup-'+datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')+'-'+uuid.uuid4().hex[:8]+'.dump')
        with file.open('xb') as out:
            file.chmod(0o600)
            run(['docker','exec',container,'pg_dump','-U','loopbase','-d',x.database,'-Fc'],stdout=out,stderr=subprocess.DEVNULL)
        if not file.stat().st_size:raise ValueError('Empty backup')
        manifest={'manifestVersion':2,'createdAt':datetime.datetime.now(datetime.timezone.utc).isoformat(),'database':x.database,'containerId':container,'sha256':hashlib.sha256(file.read_bytes()).hexdigest(),'bytes':file.stat().st_size,
            'toolVersion':subprocess.check_output(['docker','exec',container,'pg_dump','--version'],universal_newlines=True).strip()}
        file.with_suffix('.json').write_text(json.dumps(manifest,indent=2));file.with_suffix('.json').chmod(0o600)
        print(json.dumps({'backup':str(file),**manifest}));return
    if not re.fullmatch(r'loopbase_(?:wp71_)?restore_[a-z0-9_]+',x.database):raise ValueError('Restore requires a new isolated target name')
    file=location(x.backup or '');manifest=json.loads(file.with_suffix('.json').read_text())
    if x.expected_source_container_id and x.expected_source_container_id!=manifest['containerId']:raise ValueError('Unexpected backup source')
    if x.expected_target_container_id and x.expected_target_container_id!=container:raise ValueError('Unexpected target server')
    if manifest['containerId']!=container and (not x.expected_source_container_id or not x.expected_target_container_id):raise ValueError('New target requires both exact source and target container IDs')
    if file.stat().st_size!=manifest['bytes'] or hashlib.sha256(file.read_bytes()).hexdigest()!=manifest['sha256']:raise ValueError('Backup integrity check failed')
    if manifest['database']==x.database or sql(container,"SELECT datname FROM pg_database WHERE datname='"+x.database+"'"):raise ValueError('Existing/source target refused')
    run(['docker','exec',container,'createdb','-U','loopbase','-O','loopbase',x.database],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    # A failed restore leaves its new target quarantined for inspection, never destroys a source or an existing DB.
    with file.open('rb') as data:run(['docker','exec','-i',container,'pg_restore','--exit-on-error','--no-owner','--no-acl','-U','loopbase','-d',x.database],stdin=data,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    print(json.dumps({'restoredDatabase':x.database,'sourceContainerId':manifest['containerId'],'targetContainerId':container,'sha256':manifest['sha256'],'outbound':'KEEP DISABLED; not application-ready'}))
if __name__=='__main__':
    try:main()
    except (ValueError,OSError,subprocess.SubprocessError,KeyError) as error:
        print('Backup/restore refused or failed: '+type(error).__name__,file=sys.stderr);sys.exit(1)
