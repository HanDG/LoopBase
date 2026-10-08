-- User-approved temporary local grant for the already-bound owner identity.
-- Fixture preparation, not bootstrap or a real administrator grant journey.
-- No synthetic admin_audit event is inserted. Revoke this grant after field testing.
\set ON_ERROR_STOP on
BEGIN;
SET LOCAL plpgsql.check_asserts = on;
SELECT pg_advisory_xact_lock(920501);
CREATE TEMP TABLE prior_admin_fixture_state (table_name text, fingerprint text) ON COMMIT DROP;
DO $$
DECLARE
    fixture_grant_id bigint;
    table_name text;
    before_hash text;
    after_hash text;
    excluded_rows text;
BEGIN
    ASSERT current_database() = 'loopbase', 'Expected dedicated local development database';
    PERFORM id FROM identity WHERE id=11 FOR UPDATE;
    ASSERT EXISTS (SELECT 1 FROM identity WHERE id=11 AND phone='13800009001' AND status='ACTIVE'),
        'Expected existing owner identity';
    ASSERT (SELECT count(*) FROM wechat_credential WHERE identity_id=11
        AND application='MINIAPP' AND status='ACTIVE') = 1, 'Expected existing active MINIAPP binding';
    ASSERT NOT EXISTS (SELECT 1 FROM wechat_credential WHERE identity_id=11
        AND application='MINIAPP' AND status='ACTIVE' AND (openid LIKE 'sim-%' OR openid LIKE 'dev-%')),
        'Owner must not use a known fake binding';
    ASSERT EXISTS (SELECT 1 FROM platform_admin_grant WHERE id=1
        AND grantee_identity_id=1 AND status='ACTIVE'), 'Expected existing fixture grantor';
    ASSERT NOT EXISTS (SELECT 1 FROM platform_admin_grant WHERE grantee_identity_id=11 AND status='ACTIVE'),
        'Temporary grant already exists: do not repeat preparation';
    ASSERT EXISTS (SELECT 1 FROM role WHERE identity_id=11 AND tenant_id=3
        AND role_type='OWNER' AND status='ACTIVE'), 'Original clinic owner must remain active';
    ASSERT EXISTS (SELECT 1 FROM role WHERE identity_id=11 AND tenant_id=4
        AND role_type='FRONTDESK' AND status='ACTIVE'), 'Second clinic role must remain active';

    FOREACH table_name IN ARRAY ARRAY['identity','wechat_credential','tenant','role','invitation',
        'platform_admin_grant','login_confirmation','session','admin_audit'] LOOP
        EXECUTE format('SELECT md5(coalesce(string_agg(row_to_json(t)::text, ''|'' ORDER BY id), '''')) FROM %I t', table_name)
            INTO before_hash;
        INSERT INTO prior_admin_fixture_state VALUES (table_name, before_hash);
    END LOOP;

    INSERT INTO platform_admin_grant (grantee_identity_id,grantor_kind,grantor_identity_id,status)
        VALUES (11,'NATURAL_IDENTITY',1,'ACTIVE') RETURNING id INTO fixture_grant_id;

    FOR table_name, before_hash IN SELECT p.table_name,p.fingerprint FROM prior_admin_fixture_state p LOOP
        excluded_rows := CASE table_name
            WHEN 'platform_admin_grant' THEN format(' WHERE id <> %s',fixture_grant_id)
            ELSE '' END;
        EXECUTE format('SELECT md5(coalesce(string_agg(row_to_json(t)::text, ''|'' ORDER BY id), '''')) FROM %I t%s',table_name,excluded_rows)
            INTO after_hash;
        ASSERT before_hash=after_hash, 'Existing rows changed: ' || table_name;
        RAISE NOTICE 'Existing % rows unchanged',table_name;
    END LOOP;
    RAISE NOTICE 'Temporary local admin fixture ready: grant_id=%, identity_id=11; revoke after field testing',fixture_grant_id;
END $$;
COMMIT;
