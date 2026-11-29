-- Read-only checks for an operator after applying 20261129000002.
BEGIN READ ONLY;
SET LOCAL search_path = '';

-- Hosted writers can use the private helper while auth_schema_usage stays false.
SELECT rolname AS writer,
    has_schema_privilege(rolname, 'auth', 'USAGE') AS auth_schema_usage,
    has_schema_privilege(rolname, 'pekmen_private', 'USAGE') AS helper_schema_usage,
    has_function_privilege(rolname, 'pekmen_private.request_user_id()', 'EXECUTE') AS helper_execute,
    has_schema_privilege(rolname, 'pekmen_private', 'CREATE') AS helper_schema_create,
    rolcanlogin AS can_login,
    rolinherit AS inherits_roles,
    rolbypassrls AS bypass_rls,
    rolsuper OR rolcreaterole OR rolcreatedb AS admin_privileges,
    pg_has_role(rolname, 'authenticated', 'MEMBER') OR pg_has_role(rolname, 'service_role', 'MEMBER')
        AS broad_api_role_membership
FROM pg_roles
WHERE rolname IN ('pekmen_sync_writer', 'pekmen_recovery_writer')
ORDER BY rolname;

-- Expect a stable invoker helper and definer RPCs under their existing limited writers.
SELECT proc.oid::regprocedure AS function_name, pg_get_userbyid(proc.proowner) AS owner,
    proc.prosecdef AS security_definer, proc.provolatile AS volatility, proc.proconfig AS configuration
FROM pg_proc AS proc
WHERE proc.oid IN (
    'pekmen_private.request_user_id()'::regprocedure,
    'public.pekmen_sync_push_v1(jsonb)'::regprocedure,
    'public.pekmen_write_account_recovery_v2(bigint,jsonb)'::regprocedure
)
ORDER BY proc.oid::regprocedure::text;

-- Expect 33 migrated policies, zero direct auth.uid calls, and RLS forced on the nine tables.
WITH scoped_tables AS (
    SELECT oid, relname, relrowsecurity, relforcerowsecurity
    FROM pg_class
    WHERE relnamespace = 'public'::regnamespace AND relname IN (
        'focus_profiles', 'learning_subjects', 'learning_books', 'learning_topics', 'planner_tasks',
        'focus_sessions', 'focus_session_segments', 'sync_mutation_ledger', 'pekmen_account_recovery'
    )
)
SELECT count(*) FILTER (WHERE strpos(predicate, 'pekmen_private.request_user_id()') > 0) AS migrated_policies,
    count(*) FILTER (WHERE strpos(predicate, 'auth.uid()') > 0) AS remaining_direct_auth_policies,
    (SELECT count(*) FROM scoped_tables WHERE relrowsecurity AND relforcerowsecurity) AS forced_rls_tables
FROM (
    SELECT coalesce(pg_get_expr(polqual, polrelid), '') || coalesce(pg_get_expr(polwithcheck, polrelid), '')
        AS predicate
    FROM pg_policy
    JOIN scoped_tables ON scoped_tables.oid = polrelid
) AS policy_expressions;

COMMIT;
