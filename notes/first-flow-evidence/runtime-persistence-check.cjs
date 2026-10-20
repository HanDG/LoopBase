// Dedicated fake-WeChat fixture on port 18910; never run against the development service.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const base = 'http://127.0.0.1:18910';
const snapshotPath = '/tmp/loopbase-first-flow-snapshot.json';
const mode = process.argv[2];
assert.ok(['seed', 'verify'].includes(mode), 'Use seed once on the empty isolated DB, then verify after a service restart');
async function api(path, body, token, expected = 200, method = body === undefined ? 'GET' : 'POST') {
  const response = await fetch(base + path, { method, headers: {
    'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {})
  }, body: body === undefined ? undefined : JSON.stringify(body), signal: AbortSignal.timeout(10000) });
  const result = await response.json();
  assert.equal(response.status, expected, method + ' ' + path + ': ' + (result.message || result.error || 'unexpected status'));
  return result;
}
async function login(identity, phone) {
  return api('/api/auth/miniapp/' + (mode === 'seed' ? 'bind' : 'session'),
    { code: 'dev:openid:' + identity, ...(mode === 'seed' ? { phone } : {}) });
}
async function enter(identity, phone, tenantId, role) {
  const platform = await login(identity, phone);
  const tenant = await api('/api/session/select-tenant', { tenantId }, platform.token);
  const me = await api('/api/me', undefined, tenant.token);
  assert.equal(me.roleType, role);
  assert.equal(me.tenantName, '首流隔离验收诊所');
  return tenant.token;
}
async function snapshot(token, tenantId) {
  const found = await api('/api/clinic/patients?query=1390000910', undefined, token);
  assert.equal(found.patients.length, 3);
  assert.equal(found.hasMore, false);
  const records = [];
  for (const patient of found.patients) records.push({
    patient: await api('/api/clinic/patients/' + patient.id, undefined, token),
    history: await api('/api/clinic/patients/' + patient.id + '/history', undefined, token)
  });
  return { tenantId, records };
}
(async () => {
  if (mode === 'seed') {
    await api('/api/admin/bootstrap', {});
    const admin = await login('sim-admin', '13900009001');
    assert.equal(admin.kind, 'PLATFORM_ADMIN');
    const { tenantId } = await api('/api/admin/tenants', {
      name: '首流隔离验收诊所', businessType: 'DENTAL', ownerPhone: '13900009002'
    }, admin.token, 201);
    const owner = await enter('sim-boss', '13900009002', tenantId, 'OWNER');
    const zhang = await api('/api/clinic/patients', {
      operationId: 'runtime_create_zhang', name: '张三', phone: '13900009101'
    }, owner);
    const li = await api('/api/clinic/patients', {
      operationId: 'runtime_create_li', name: '李四', phone: '13900009102',
      referrerId: zhang.id, historical: true, note: '接待时说由张三介绍。'
    }, owner);
    assert.equal(li.referralDate, null, 'Unknown historical referral date must remain unknown');
    const reused = await api('/api/clinic/patients', {
      operationId: 'runtime_reuse_li', name: '李四', phone: '13900009102'
    }, owner);
    assert.equal(reused.id, li.id); assert.equal(reused.reused, true);
    const conflict = await api('/api/clinic/patients', {
      operationId: 'runtime_conflict_li', name: '同号另一姓名', phone: '13900009102'
    }, owner, 409);
    assert.equal(conflict.patientId, li.id);
    await api('/api/clinic/patients/' + li.id + '/contact', {
      operationId: 'runtime_contact_li', note: '约好周末再联系，先保留原推荐关系。', contactDate: '2026-10-24'
    }, owner, 200, 'PUT');
    await api('/api/tenant/staff/invite', { phone: '13900009003' }, owner);
    const dentist = await enter('sim-frontdesk', '13900009003', tenantId, 'FRONTDESK');
    const wang = await api('/api/clinic/patients', {
      operationId: 'runtime_create_wang', name: '王五', phone: '13900009103', referrerId: li.id,
      historical: true, referralDate: '2026-10-19', note: '另一名牙医接待登记。'
    }, dentist);
    await api('/api/clinic/patients/' + wang.id + '/referrer', {
      operationId: 'runtime_correct_wang', referrerId: zhang.id, reason: '核对本人说明后更正推荐人。'
    }, dentist, 200, 'PUT');
    const saved = await snapshot(dentist, tenantId);
    const changed = saved.records.find(r => r.patient.id === wang.id);
    assert.equal(changed.patient.referrerId, zhang.id);
    assert.equal(changed.patient.referralDate, '2026-10-19');
    assert.equal(changed.history.length, 2);
    assert.ok(changed.history.every(h => h.actorRole === 'FRONTDESK'));
    const updated = saved.records.find(r => r.patient.id === li.id);
    assert.equal(updated.history.length, 2); assert.equal(updated.patient.referrerId, zhang.id);
    fs.writeFileSync(snapshotPath, JSON.stringify(saved, null, 2)); // Synthetic facts only; no tokens.
    console.log('PASS: packaged service on isolated DB: owner and dentist registration, reuse, name conflict, notes, referral correction and audit readback.');
  } else {
    const before = JSON.parse(fs.readFileSync(snapshotPath, 'utf8'));
    for (const [identity, phone, role] of [['sim-boss', '13900009002', 'OWNER'], ['sim-frontdesk', '13900009003', 'FRONTDESK']]) {
      const token = await enter(identity, phone, before.tenantId, role);
      assert.deepEqual(await snapshot(token, before.tenantId), before);
      console.log('PASS: after service restart and fresh login, ' + role + ' reads identical persisted patients, referrals, notes, dates, original forms and audit history.');
    }
  }
})().catch(error => { console.error(error.message); process.exitCode = 1; });
