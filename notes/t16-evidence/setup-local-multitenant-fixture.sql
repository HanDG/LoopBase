-- Local development fixture only, not administrator opening/invitation evidence.
\set ON_ERROR_STOP on
BEGIN;
SET LOCAL plpgsql.check_asserts = on;
CREATE TEMP TABLE prior_fixture_state (table_name text, fingerprint text) ON COMMIT DROP;
DO $$
DECLARE
    new_tenant_id bigint;
    table_name text;
    before_hash text;
    after_hash text;
    excluded_rows text;
BEGIN
    ASSERT current_database() = 'loopbase', 'Expected dedicated local development database';
    PERFORM id FROM identity WHERE id IN (11, 12) ORDER BY id FOR UPDATE;
    ASSERT EXISTS (SELECT 1 FROM identity WHERE id=11 AND phone='13800009001' AND status='ACTIVE'),
        'Expected existing owner identity';
    ASSERT EXISTS (SELECT 1 FROM identity WHERE id=12 AND phone='13800009002' AND status='ACTIVE'),
        'Expected existing second WeChat identity';
    ASSERT (SELECT count(*) FROM wechat_credential WHERE identity_id IN (11,12)
        AND application='MINIAPP' AND status='ACTIVE') = 2, 'Both WeChat bindings must remain active';
    ASSERT EXISTS (SELECT 1 FROM tenant WHERE id=3 AND name='T16 本地测试诊所' AND status='ACTIVE'),
        'Expected original test clinic';
    ASSERT EXISTS (SELECT 1 FROM role WHERE tenant_id=3 AND identity_id=11
        AND role_type='OWNER' AND status='ACTIVE'), 'Original owner must remain active';
    ASSERT EXISTS (SELECT 1 FROM role WHERE tenant_id=3 AND identity_id=12
        AND role_type='FRONTDESK' AND status='DISABLED'), 'Original frontdesk must remain revoked';
    ASSERT NOT EXISTS (SELECT 1 FROM role WHERE tenant_id=3 AND identity_id=12 AND status='ACTIVE'),
        'Second identity must not regain access to original clinic';
    ASSERT EXISTS (SELECT 1 FROM invitation WHERE id=4 AND tenant_id=3
        AND phone='13800009002' AND status='CONSUMED'), 'Original invitation must remain consumed';
    ASSERT NOT EXISTS (SELECT 1 FROM invitation WHERE tenant_id=3
        AND phone='13800009002' AND status='PENDING'), 'Do not restore the original invitation';
    ASSERT NOT EXISTS (SELECT 1 FROM platform_admin_grant WHERE grantee_identity_id IN (11,12)
        AND status='ACTIVE'), 'Test identities must remain ordinary identities';
    ASSERT NOT EXISTS (SELECT 1 FROM tenant WHERE name='T16 本地测试诊所 B'),
        'Fixture already exists: stop instead of creating a duplicate';

    FOREACH table_name IN ARRAY ARRAY['identity','wechat_credential','tenant','role','invitation',
        'platform_admin_grant','login_confirmation','session','admin_audit'] LOOP
        EXECUTE format('SELECT md5(coalesce(string_agg(row_to_json(t)::text, ''|'' ORDER BY id), '''')) FROM %I t', table_name)
            INTO before_hash;
        INSERT INTO prior_fixture_state VALUES (table_name, before_hash);
    END LOOP;

    INSERT INTO tenant (name, business_type, status)
        VALUES ('T16 本地测试诊所 B', '诊所', 'ACTIVE') RETURNING id INTO new_tenant_id;
    INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES
        (12, new_tenant_id, 'OWNER', 'ACTIVE'),
        (11, new_tenant_id, 'FRONTDESK', 'ACTIVE');
    ASSERT (SELECT count(*) FROM role WHERE tenant_id=new_tenant_id AND status='ACTIVE') = 2,
        'Expected exactly two active fixture roles';

    FOR table_name, before_hash IN SELECT p.table_name, p.fingerprint FROM prior_fixture_state p LOOP
        excluded_rows := CASE table_name
            WHEN 'tenant' THEN format(' WHERE id <> %s', new_tenant_id)
            WHEN 'role' THEN format(' WHERE tenant_id <> %s', new_tenant_id)
            ELSE '' END;
        EXECUTE format('SELECT md5(coalesce(string_agg(row_to_json(t)::text, ''|'' ORDER BY id), '''')) FROM %I t%s', table_name, excluded_rows)
            INTO after_hash;
        ASSERT before_hash = after_hash, 'Existing rows changed: ' || table_name;
        RAISE NOTICE 'Existing % rows unchanged', table_name;
    END LOOP;
    RAISE NOTICE 'Local multitenant fixture ready: tenant_id=%, owner_identity=12, frontdesk_identity=11', new_tenant_id;
END $$;
COMMIT;
