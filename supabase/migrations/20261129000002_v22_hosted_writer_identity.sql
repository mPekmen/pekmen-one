BEGIN;

SET LOCAL search_path = '';

-- Keep this schema outside the Data API allowlist. The request identity comes
-- from PostgREST's verified JWT context, supporting both request claim formats.
CREATE SCHEMA pekmen_private;
REVOKE ALL ON SCHEMA pekmen_private FROM PUBLIC, anon;
GRANT USAGE ON SCHEMA pekmen_private TO authenticated, service_role, pekmen_sync_writer, pekmen_recovery_writer;

CREATE FUNCTION pekmen_private.request_user_id()
RETURNS uuid
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT coalesce(
        nullif(pg_catalog.current_setting('request.jwt.claim.sub', true), ''),
        nullif(nullif(pg_catalog.current_setting('request.jwt.claims', true), '')::jsonb ->> 'sub', '')
    )::uuid;
$$;

REVOKE ALL ON FUNCTION pekmen_private.request_user_id() FROM PUBLIC, anon, authenticated, service_role;
GRANT EXECUTE ON FUNCTION pekmen_private.request_user_id()
    TO authenticated, service_role, pekmen_sync_writer, pekmen_recovery_writer;

-- Update only the established writer call graph. CREATE OR REPLACE keeps
-- the current function owners, grants, signatures and trigger OIDs in place.
DO $$
DECLARE
    target regprocedure;
    definition text;
    updated text;
BEGIN
    FOREACH target IN ARRAY ARRAY[
        'public.pekmen_sync_push_v1(jsonb)'::regprocedure,
        'public.pekmen_sync_push_checked_batch(jsonb)'::regprocedure,
        'public.pekmen_write_account_recovery_v1(bigint,jsonb)'::regprocedure,
        'public.pekmen_write_account_recovery_v2(bigint,jsonb)'::regprocedure,
        'public.pekmen_enforce_owner_and_server_ts()'::regprocedure,
        'public.pekmen_enforce_segment_owner()'::regprocedure,
        'public.pekmen_enforce_ledger_owner()'::regprocedure,
        'public.pekmen_protect_sync_identity_v1()'::regprocedure
    ] LOOP
        definition := pg_get_functiondef(target);
        updated := replace(definition, 'auth.uid()', 'pekmen_private.request_user_id()');
        IF updated = definition THEN
            RAISE EXCEPTION 'Expected identity dependency missing from %', target;
        END IF;
        EXECUTE updated;
    END LOOP;
END
$$;

-- Preserve the original policy predicates and roles, replacing only the
-- identity call. Writer reads also use these policies for linked-record checks.
DO $$
DECLARE
    policy record;
    updated_count integer := 0;
BEGIN
    FOR policy IN
        SELECT tablename, policyname, qual, with_check
        FROM pg_policies
        WHERE schemaname = 'public' AND (
            (
                tablename IN ('focus_profiles', 'learning_subjects', 'learning_books', 'learning_topics',
                    'planner_tasks', 'focus_sessions', 'focus_session_segments', 'sync_mutation_ledger')
                AND policyname IN (
                    tablename || '_owner_select', tablename || '_owner_insert',
                    tablename || '_owner_update', tablename || '_owner_delete'
                )
            ) OR (
                tablename = 'pekmen_account_recovery'
                AND policyname IN ('pekmen_account_recovery_select', 'pekmen_account_recovery_insert',
                    'pekmen_account_recovery_update')
            )
        )
    LOOP
        IF strpos(coalesce(policy.qual, '') || coalesce(policy.with_check, ''), 'auth.uid()') = 0 THEN
            RAISE EXCEPTION 'Expected identity dependency missing from %.%', policy.tablename, policy.policyname;
        END IF;
        EXECUTE format('ALTER POLICY %I ON public.%I%s%s',
            policy.policyname, policy.tablename,
            CASE WHEN policy.qual IS NOT NULL
                THEN format(' USING (%s)', replace(policy.qual, 'auth.uid()', 'pekmen_private.request_user_id()'))
                ELSE '' END,
            CASE WHEN policy.with_check IS NOT NULL
                THEN format(' WITH CHECK (%s)',
                    replace(policy.with_check, 'auth.uid()', 'pekmen_private.request_user_id()'))
                ELSE '' END
        );
        updated_count := updated_count + 1;
    END LOOP;
    IF updated_count <> 33 THEN
        RAISE EXCEPTION 'Expected 33 Pekmen writer policies, found %', updated_count;
    END IF;
END
$$;

COMMIT;
