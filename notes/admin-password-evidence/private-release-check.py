"""Non-mutating check of the exact remote Python and firewall acceptance patterns."""
import ast,re
from pathlib import Path
tree=ast.parse(Path('notes/admin-password-evidence/prepare-private-release.py').read_text())
assignment=next(node for node in tree.body if isinstance(node,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='setup' for t in node.targets))
value=assignment.value
while isinstance(value,ast.Call):value=value.func.value
template=ast.literal_eval(value)
# Exercise the actual substitution chain: a bare TAG placeholder corrupted Docker's STAGE name.
setup=eval(compile(ast.Expression(assignment.value),'<release-payload>','eval'),{},
           {'tag':'admin-login-test','archive_hash':'a'*64,'image':'sha256:'+'b'*64,'backup':{'containerId':'c'*64}})
payload=setup.split("python3 - <<'PY'\n",1)[1].rsplit('\nPY',1)[0]
remote=ast.parse(payload)
assert '\x01' not in payload
scope={}
for node in remote.body:
    if isinstance(node,ast.Assign) and any(isinstance(t,ast.Name) and t.id in ['bridge','allowed'] for t in node.targets):
        exec(compile(ast.Module(body=[node],type_ignores=[]),'<firewall-pattern>','exec'),{},scope)
valid=['-A FORWARD -j DOCKER-USER','-A FORWARD -j DOCKER-ISOLATION-STAGE-1',
       '-A FORWARD -o br-012345abcdef -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT',
       '-A FORWARD -o br-012345abcdef -j DOCKER',
       '-A FORWARD -i br-012345abcdef ! -o br-012345abcdef -j ACCEPT',
       '-A FORWARD -i docker0 -o docker0 -j ACCEPT']
for rule in valid:assert any(re.fullmatch(pattern,rule) for pattern in scope['allowed']),rule
for rule in ['-A FORWARD -j ACCEPT','-A FORWARD -i eth0 -j ACCEPT','-A FORWARD -d 172.20.0.0/16 -j ACCEPT',
             '-A FORWARD -i docker0 -o br-012345abcdef -j ACCEPT']:
    assert not any(re.fullmatch(pattern,rule) for pattern in scope['allowed']),rule
assert "'--publish'" not in payload
assert "env['SPRING_DATASOURCE_URL']=='jdbc:postgresql://postgres:5432/loopbase'" in payload
print('PASS remote payload syntax, 6 expected firewall rules, 4 bypass rejections, no port publication and fixed data source.')
