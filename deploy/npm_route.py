"""Apply only the approved NPM record, with durable management data and guarded rollback."""
import argparse,hashlib,json,os,sqlite3,subprocess
from pathlib import Path
from nginx_route import route,BLOCK

def digest(value):return hashlib.sha256(value.encode()).hexdigest()

def replace_file(path,value):
    stat=path.stat();temporary=path.with_name(path.name+'.loopbase-tmp')
    with temporary.open('x',encoding='utf-8') as stream:stream.write(value)
    try:
        os.chmod(str(temporary),stat.st_mode & 0o777)
        os.chown(str(temporary),stat.st_uid,stat.st_gid)
        os.replace(str(temporary),str(path))
    finally:
        if temporary.exists():temporary.unlink()

def apply(data,backup,file_hash,advanced_hash,nginx):
    config=data/'nginx/proxy_host/2.conf';original=config.read_text(encoding='utf-8')
    if digest(original)!=file_hash:raise ValueError('Rendered configuration changed; re-review required')
    changed=route(original)
    if changed==original:raise ValueError('Route already present; inspect instead of applying again')
    connection=sqlite3.connect(str(data/'database.sqlite'),timeout=10)
    file_changed=False;committed=False
    try:
        connection.execute('BEGIN IMMEDIATE')
        row=connection.execute('SELECT domain_names,advanced_config,is_deleted FROM proxy_host WHERE id=2').fetchone()
        if not row or json.loads(row[0])!=['techspacex.tech'] or row[2]:raise ValueError('Unexpected NPM record')
        advanced=row[1] or ''
        if digest(advanced)!=advanced_hash or '/loopbase' in advanced:raise ValueError('Management configuration changed; re-review required')
        if backup.exists():raise ValueError('Backup destination already exists')
        backup.mkdir(mode=0o700)
        for name,content in [('2.conf',original),('advanced-config.json',json.dumps({'id':2,'advanced_config':advanced}))]:
            target=backup/name
            with target.open('x',encoding='utf-8') as stream:stream.write(content)
            os.chmod(str(target),0o600)
        updated=advanced+BLOCK
        connection.execute('UPDATE proxy_host SET advanced_config=? WHERE id=2',(updated,))
        replace_file(config,changed);file_changed=True
        nginx('test')
        connection.commit();committed=True
        nginx('reload')
        if config.read_text(encoding='utf-8')!=changed:raise ValueError('Rendered file changed during application')
        if connection.execute('SELECT advanced_config FROM proxy_host WHERE id=2').fetchone()[0]!=updated:raise ValueError('Management configuration changed during application')
        return {'proxyId':2,'persistent':True,'beforeSha256':file_hash,'afterSha256':digest(changed),'syntaxAndReloadPassed':True}
    except Exception:
        if not committed:
            connection.rollback()
            if file_changed:
                if config.read_text(encoding='utf-8')!=changed:
                    raise RuntimeError('Concurrent configuration change; manual reconciliation required')
                replace_file(config,original)
        else:
            # Roll back only our exact values; never overwrite a concurrent administrator edit.
            connection.execute('BEGIN IMMEDIATE')
            current=connection.execute('SELECT advanced_config FROM proxy_host WHERE id=2').fetchone()[0]
            if current!=updated or config.read_text(encoding='utf-8')!=changed:
                connection.rollback();raise RuntimeError('Concurrent configuration change; manual reconciliation required')
            connection.execute('UPDATE proxy_host SET advanced_config=? WHERE id=2',(advanced,))
            replace_file(config,original);connection.commit()
        if file_changed:nginx('test');nginx('reload')
        raise
    finally:connection.close()

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--expected-file-sha256',required=True)
    parser.add_argument('--expected-advanced-sha256',required=True)
    args=parser.parse_args()
    for value in (args.expected_file_sha256,args.expected_advanced_sha256):
        if len(value)!=64 or any(c not in '0123456789abcdef' for c in value):parser.error('Expected SHA256')
    def nginx(action):
        command=['docker','exec','nginx-app','nginx']+(['-t'] if action=='test' else ['-s','reload'])
        result=subprocess.run(command,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
        if result.returncode:raise RuntimeError('NPM '+action+' failed; private diagnostics required')
    result=apply(Path('/clouddream/nginx-proxy-manage/data'),Path('/opt/loopbase/proxy-backup'),args.expected_file_sha256,args.expected_advanced_sha256,nginx)
    print(json.dumps(result))

if __name__=='__main__':main()
