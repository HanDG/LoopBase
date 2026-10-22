// Only the isolated WP5.1 fake service, never the development or first-flow service.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const base = 'http://127.0.0.1:18911';
const mode = process.argv[2];
assert.ok(['seed', 'snapshot', 'verify', 'dentist-write-check', 'prepare-d02'].includes(mode));
const fixturePath = path.join(__dirname, 'runtime-fixture.json');
const snapshotPath = path.join(__dirname, 'runtime-snapshot.json');
async function api(url, body, token, expected = 200, method = body === undefined ? 'GET' : 'POST') {
  const response = await fetch(base + url, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body), signal: AbortSignal.timeout(15000) });
  const data = await response.json();assert.equal(response.status, expected, method + ' ' + url + ': ' + (data.message || data.error || 'status mismatch'));return data;
}
async function login(who, phone, bind = false) {
  return api('/api/auth/miniapp/' + (bind ? 'bind' : 'session'), { code: 'dev:openid:' + who, ...(bind ? { phone } : {}) });
}
async function enter(who, phone, tenantId, role, bind = false) {
  const platform = await login(who, phone, bind);
  const selected = await api('/api/session/select-tenant', { tenantId }, platform.token);
  const me = await api('/api/me', undefined, selected.token);assert.equal(me.roleType, role);assert.equal(me.tenantName, 'Point 隔离验收诊所');return selected.token;
}
async function facts(token, fixture) {
  const result = { tenantId: fixture.tenantId, patients: {}, settings: await api('/api/clinic/point-settings?includeHistory=true', undefined, token) };
  for (const [name, p] of Object.entries(fixture.patients)) {
    result.patients[name] = { patient: await api('/api/clinic/patients/' + p.id, undefined, token),
      summary: await api('/api/clinic/patients/' + p.id + '/point', undefined, token),
      entries: await api('/api/clinic/patients/' + p.id + '/point-entries', undefined, token),
      rewards: await api('/api/clinic/patients/' + p.id + '/rewards', undefined, token) };
  }return result;
}
(async () => {
  if (mode === 'seed') {
    assert.equal(fs.existsSync(fixturePath), false, 'Seed only once on a fresh dedicated database');
    await api('/api/admin/bootstrap', {});
    const admin = await login('sim-admin', '13900009501', true);
    const { tenantId } = await api('/api/admin/tenants', { name: 'Point 隔离验收诊所', businessType: 'DENTAL', ownerPhone: '13900009502' }, admin.token, 201);
    const owner = await enter('sim-boss', '13900009502', tenantId, 'OWNER', true);
    await api('/api/tenant/staff/invite', { phone: '13900009503' }, owner);
    await enter('sim-frontdesk', '13900009503', tenantId, 'FRONTDESK', true);
    const patients = {};
    async function patient(key, name, phone, referrerId) {
      patients[key] = await api('/api/clinic/patients', { operationId: 'wp51_seed_' + key, name, phone, referrerId: referrerId || null }, owner);
      return patients[key].id;
    }
    const w = await patient('wang', '王五', '13900009601');
    const z = await patient('zhang', '张三', '13900009602', w);
    await patient('li', '李四', '13900009603', z);
    const correction = await patient('correctionZhang', '张三（调整演练）', '13900009604');
    const correctionSource = await patient('correctionLi', '李四（调整演练）', '13900009605', correction);
    const duplicate = await patient('duplicateReferrer', '胡八', '13900009606');
    await patient('duplicateSource', '赵九', '13900009607', duplicate);
    const original = await api('/api/clinic/rewards', { operationId: 'wp51_fixture_original_20', consumerPatientId: correctionSource,
      expectedDirectPatientId: correction, expectedIndirectPatientId: null, directPoints: '20', note: 'D02 独立初始原奖' }, owner);
    fs.writeFileSync(fixturePath, JSON.stringify({ tenantId, patients, correctionEntryId: original.entries[0].id }, null, 2));
    console.log('PASS seed: one isolated clinic, owner/dentist, seven synthetic patients; D01 starts at zero; D02 original 20 is separate; no tokens archived.');
    return;
  }
  const fixture = JSON.parse(fs.readFileSync(fixturePath, 'utf8'));
  if (mode === 'prepare-d02') {
    assert.equal(fixture.patients.calibrationZhang, undefined, 'Prepare a fresh D02 fixture only once');
    const owner = await enter('sim-boss', '13900009502', fixture.tenantId, 'OWNER');
    fixture.patients.calibrationZhang = fixture.patients.correctionZhang;
    fixture.patients.calibrationLi = fixture.patients.correctionLi;
    fixture.calibrationOriginalEntryId = fixture.correctionEntryId;
    fixture.patients.correctionZhang = await api('/api/clinic/patients', { operationId: 'wp51_d02_fresh_zhang', name: '张三（调整验收）', phone: '13900009608' }, owner);
    fixture.patients.correctionLi = await api('/api/clinic/patients', { operationId: 'wp51_d02_fresh_li', name: '李四（调整验收）', phone: '13900009609', referrerId: fixture.patients.correctionZhang.id }, owner);
    const original = await api('/api/clinic/rewards', { operationId: 'wp51_d02_fresh_original20', consumerPatientId: fixture.patients.correctionLi.id,
      expectedDirectPatientId: fixture.patients.correctionZhang.id, expectedIndirectPatientId: null, directPoints: '20', note: 'D02 独立验收原奖；另保留输入校准试验记录' }, owner);
    fixture.correctionEntryId = original.entries[0].id;
    fs.writeFileSync(fixturePath, JSON.stringify(fixture, null, 2));
    console.log('Prepared fresh D02 20-Point fixture through real HTTP; calibration patients and all prior entries remain unchanged.');return;
  }
  if (mode === 'dentist-write-check') {
    const dentist = await enter('sim-frontdesk', '13900009503', fixture.tenantId, 'FRONTDESK');
    await api('/api/clinic/patients/' + fixture.patients.zhang.id + '/point-adjustments',
      { operationId: 'wp51_forbidden_dentist', direction: 'ADD', points: '1', reason: '权限验证应拒绝' }, dentist, 403);
    await api('/api/clinic/point-settings', { operationId: 'wp51_forbidden_setting', allowDentistViewPoints: true }, dentist, 403, 'PUT');
    console.log('PASS isolated runtime: dentist forged adjustment and setting writes return 403; no UI write entry is required or introduced.');return;
  }
  const owner = await enter('sim-boss', '13900009502', fixture.tenantId, 'OWNER');
  if (mode === 'snapshot') {
    const snapshot = await facts(owner, fixture);
    assert.equal(snapshot.patients.zhang.summary.balance, '40');assert.equal(snapshot.patients.wang.summary.balance, '20');
    assert.equal(snapshot.patients.correctionZhang.summary.balance, '55');assert.equal(snapshot.patients.correctionZhang.entries.items.length, 3);
    assert.equal(snapshot.patients.li.rewards.items.length, 2);assert.equal(snapshot.patients.duplicateReferrer.summary.balance, '1');
    assert.equal(snapshot.settings.allowDentistViewPoints, false);
    fs.writeFileSync(snapshotPath, JSON.stringify(snapshot, null, 2));
    console.log('PASS snapshot: D01 40/20 and two independent reward items; D02 20-5+40=55 and three entries; D04 one Point; permission closed.');
  } else {
    assert.deepEqual(await facts(owner, fixture), JSON.parse(fs.readFileSync(snapshotPath, 'utf8')));
    const dentist = await enter('sim-frontdesk', '13900009503', fixture.tenantId, 'FRONTDESK');
    await api('/api/clinic/patients/' + fixture.patients.zhang.id + '/point', undefined, dentist, 403);
    await api('/api/clinic/patients/' + fixture.patients.zhang.id, undefined, dentist);
    console.log('PASS restart: fresh owner reads identical balances, entries, frozen sources, adjustment reasons and settings history; dentist retains patient access but Point is still denied.');
  }
})().catch(error => { console.error(error.message);process.exitCode = 1; });
