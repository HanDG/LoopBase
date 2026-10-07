-- Local test fixture only; this does not exercise the administrator opening flow.
\set ON_ERROR_STOP on
BEGIN;
SET LOCAL plpgsql.check_asserts = on;
DO $$
DECLARE
    owner_id bigint;
    test_tenant_id bigint;
BEGIN
    SELECT id INTO owner_id FROM identity
    WHERE phone = '13800009001' AND status = 'ACTIVE' FOR UPDATE;
    ASSERT owner_id = 11, 'Expected the verified local WeChat test identity';
    ASSERT EXISTS (SELECT 1 FROM wechat_credential
        WHERE identity_id = owner_id AND application = 'MINIAPP' AND status = 'ACTIVE'),
        'Test identity must already have a bound WeChat credential';
    ASSERT NOT EXISTS (SELECT 1 FROM tenant WHERE name = 'T16 本地测试诊所'),
        'Fixture already exists: stop instead of creating a duplicate';
    ASSERT NOT EXISTS (SELECT 1 FROM platform_admin_grant
        WHERE grantee_identity_id = owner_id AND status = 'ACTIVE'),
        'Test owner must remain an ordinary identity';

    INSERT INTO tenant (name, business_type, status)
    VALUES ('T16 本地测试诊所', '诊所', 'ACTIVE') RETURNING id INTO test_tenant_id;
    INSERT INTO role (identity_id, tenant_id, role_type, status)
    VALUES (owner_id, test_tenant_id, 'OWNER', 'ACTIVE');

    ASSERT (SELECT count(*) FROM role WHERE identity_id = owner_id
        AND tenant_id = test_tenant_id AND role_type = 'OWNER' AND status = 'ACTIVE') = 1,
        'Expected exactly one active owner role';
    RAISE NOTICE 'Local fixture ready: tenant_id=%, identity_id=%', test_tenant_id, owner_id;
END $$;
COMMIT;
