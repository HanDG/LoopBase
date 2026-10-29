"""Read cloud execution evidence; only three unauthenticated public HTTPS GET requests are made."""
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import ssl
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'notes/wp7-1-evidence'
def load(name): return json.loads((OUT / name).read_text(encoding='utf-8-sig'))
def sha(data): return hashlib.sha256(data).hexdigest()

before = load('cloud-before-deployment.json')
after = load('cloud-after-deployment.json')
health = load('cloud-health.json')
summary = load('cloud-deployment-summary.json')
manifest = load('release-manifest.json')
sources = load('cloud-deployed-sources.json')
startup = load('cloud-startup.json')
upload = load('cloud-upload.json')
backup = load('cloud-backup.json')
route = load('cloud-route-applied.json')
preparation = load('cloud-route-preparation.json')
old = {row['name']: row for row in before['containers']}
new = {row['name']: row for row in after['containers']}
assert len(old) == len(before['containers']) == 26
assert len(new) == len(after['containers']) == 28
assert set(new) - set(old) == {'/loopbase-backend-1', '/loopbase-postgres-1'}
assert all(new[name] == row for name, row in old.items())
assert sum(name.startswith('/sap-') for name in old) == 8
assert all(new[name]['project'] == 'loopbase' and new[name]['status'] == 'running' for name in set(new) - set(old))
assert set(before['existingRoutes']) == {'/', '/shopcove', '/suiteshift', '/visionflow'}
assert all(after['httpsRoutes'][path] == status for path, status in before['existingRoutes'].items())
assert before['existingConfigSha256'] == preparation['existingConfigSha256'] == route['beforeSha256']
assert before['advancedConfigSha256'] == preparation['advancedConfigSha256']
assert before['newResourcesAbsent'] and before['nginxSyntaxPassed']
assert route['proxyId'] == route['onlyApprovedRecord'] == 2
assert route['persistent'] and route['syntaxAndReloadPassed'] and route['existingContainersUnchangedBeforeRoute']
assert route['domain'] == 'techspacex.tech' and route['subpath'] == '/loopbase/'
assert route['beforeSha256'] != route['afterSha256']
assert after['onlyLoopBaseRouteAdded'] and after['persistentAdvancedConfigVerified'] and after['tlsVerification']
assert startup['started'] and startup['onlyProject'] == 'loopbase' and startup['existingPostgresImageUnchanged']
assert '--pull never' in startup['startupCommand'] and not startup['frontendOrRouteOpened']
assert upload['uploaded'] and not upload['servicesStarted'] and not upload['sharedImagesRetagged']
assert upload['archiveBytes'] == 115961447 and len(upload['archiveSha256']) == 64
assert upload['imageTag'] == manifest['tag']
assert upload['imageId'] == manifest['imageId'] == summary['imageId']
assert summary['jarSha256'] == manifest['jarSha256'] == sha((ROOT / 'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar').read_bytes())
services = {row['name']: row for row in health['services']}
assert set(services) == set(new) - set(old)
for name, row in services.items():
    assert all(row[key] == new[name][key] for key in ['id', 'startedAt'])
assert services['/loopbase-backend-1']['imageId'] == summary['imageId']
assert services['/loopbase-postgres-1']['imageId'] == before['existingPostgresImage']
for name, digest in sources['files'].items():
    path = ROOT / ('scripts' if name == 'loopbase-backup.py' else 'deploy') / name
    assert sha(path.read_bytes()) == digest, name
assert len(sources['files']) == 4
assert health['runtimeModes'] == {'SPRING_PROFILES_ACTIVE': 'deployment', 'LOOPBASE_WECHAT_MODE': 'real', 'LOOPBASE_NOTIFICATIONS_MODE': 'disabled', 'LOOPBASE_NOTIFICATIONS_SCHEDULED': 'false', 'LOOPBASE_AI_MODE': 'disabled'}
assert health['healthApiStatus'] == 401 and health['healthError'] == 'unauthorized' and health['privateLoginPageStatus'] == 200
assert health['flywayVersion'] == summary['flywayVersion'] == '12'
assert health['businessTables'] == summary['businessTables'] == 34
assert health['privateBackendBinding'] == {'8090/tcp': [{'HostIp': '172.17.0.1', 'HostPort': '18090'}]}
assert not health['postgresPublicPorts'] and health['onlyOwnNetwork']
assert health['backendUser'] == '10001:10001' and health['readOnlyRootfs']
assert health['runtimeEnvMode'] == '0600' and not health['llmKeyTransferred']
assert health['bootstrapExecutedOnce'] and health['activePlatformAdminGrants'] == 1 and health['customerRecordsCreated'] == 0
assert backup['database'] == 'loopbase' and backup['containerId'] == services['/loopbase-postgres-1']['id']
assert Path(backup['backup']).parent == Path('/var/backups/loopbase')
assert backup['bytes'] == summary['targetBackupBytes'] == 155991
assert backup['directoryMode'] == '0700' and backup['fileAndManifestMode'] == '0600'
assert not backup['scheduledBackupConfigured'] and not backup['offsiteCopyConfigured']
assert all(not summary[key] for key in ['customerFixturesImported', 'scheduledBackupConfigured', 'offsiteCopyConfigured', 'realOwnerEntryAccepted', 'realMemberPhoneAuthorizationAccepted', 'realOaDeliveryAccepted', 'realDeviceAccepted', 'clinicTemplatesOpeningApproved', 'trialStarted', 'completeWp71Accepted'])

context = ssl.create_default_context()
assert context.check_hostname and context.verify_mode == ssl.CERT_REQUIRED
public = []
for path, expected in [('/loopbase/login.html', 200), ('/loopbase/api/me', 401), ('/loopbase/api.js', 200)]:
    url = 'https://techspacex.tech' + path
    request = urllib.request.Request(url, method='GET', headers={'User-Agent': 'LoopBase-independent-readonly-review'})
    try:
        response = urllib.request.urlopen(request, timeout=25, context=context)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        body = response.read()
        assert response.status == expected and response.geturl() == url
        row = {'url': url, 'method': 'GET', 'status': response.status, 'tlsVerified': True, 'bytes': len(body), 'sha256': sha(body)}
    if path.endswith('/api.js'):
        assert body == (ROOT / 'backend/src/main/resources/static/api.js').read_bytes()
        assert sha(body) == after['sharedApiSha256']
        row['matchesReviewedSource'] = True
    elif path.endswith('/login.html'):
        assert body == (ROOT / 'backend/src/main/resources/static/login.html').read_bytes()
        row['matchesReviewedSource'] = True
    else:
        assert 'unauthorized' in json.dumps(json.loads(body))
        row['error'] = 'unauthorized'
    public.append(row)

result = {
    'reviewedEvidenceCommit': '84c821c0888021dbf2a3ec3b65bb6bd1da521446',
    'verifiedAtUtc': datetime.now(timezone.utc).isoformat(),
    'existingContainersExactlyUnchanged': 26, 'sapContainersExactlyUnchanged': 8,
    'newLoopBaseContainersOnly': 2, 'existingRouteStatusesUnchanged': 4,
    'deployedSourceHashesMatchCurrentReviewedFiles': 4, 'jarAndImageIdentityMatchEvidence': True,
    'privateBindingAndDisabledRuntimeEvidenceConsistent': True,
    'oneBootstrapAndZeroCustomerRecordsEvidenceConsistent': True,
    'restrictedManualBackupEvidenceConsistent': True,
    'authorSshChecksReviewedNotIndependentlyRerun': True,
    'independentPublicGetRequests': public,
    'sshRequests': 0, 'postsOrLoginsOrAuthRequests': 0, 'cloudMutations': 0,
    'completeWp71OrTrialOrProductionAccepted': False,
}
(OUT / 'independent-cloud-check.json').write_text(json.dumps(result, indent=2))
print(json.dumps(result, indent=2))
