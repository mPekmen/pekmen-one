BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'pekmen_recovery_writer') THEN
        CREATE ROLE pekmen_recovery_writer NOLOGIN NOINHERIT NOBYPASSRLS;
    ELSIF EXISTS (SELECT FROM pg_roles WHERE rolname = 'pekmen_recovery_writer'
        AND (rolcanlogin OR rolinherit OR rolbypassrls OR rolsuper OR rolcreaterole OR rolcreatedb)) THEN
        RAISE EXCEPTION 'Unexpected privileges on Pekmen recovery writer role';
    END IF;
END;
$$;
GRANT pekmen_recovery_writer TO CURRENT_USER;
GRANT USAGE ON SCHEMA public, auth TO pekmen_recovery_writer;
GRANT EXECUTE ON FUNCTION auth.uid() TO pekmen_recovery_writer;

REVOKE INSERT, UPDATE, DELETE, TRUNCATE ON public.pekmen_account_recovery FROM PUBLIC, anon, authenticated;
REVOKE SELECT ON public.pekmen_account_recovery FROM PUBLIC, anon;
REVOKE INSERT (owner_user_id, display_name, username, purpose, categories, daily_goal_minutes,
    weekly_goal_minutes, preferred_profile_id, first_lesson_id)
    ON public.pekmen_account_recovery FROM PUBLIC, anon, authenticated;
REVOKE UPDATE (display_name, username, purpose, categories, daily_goal_minutes,
    weekly_goal_minutes, preferred_profile_id, first_lesson_id, focus_preferences)
    ON public.pekmen_account_recovery FROM PUBLIC, anon, authenticated;

GRANT SELECT ON public.pekmen_account_recovery TO pekmen_recovery_writer;
GRANT INSERT (owner_user_id, display_name, username, purpose, categories, daily_goal_minutes,
    weekly_goal_minutes, preferred_profile_id, first_lesson_id)
    ON public.pekmen_account_recovery TO pekmen_recovery_writer;
GRANT UPDATE (display_name, username, purpose, categories, daily_goal_minutes,
    weekly_goal_minutes, preferred_profile_id, first_lesson_id, focus_preferences)
    ON public.pekmen_account_recovery TO pekmen_recovery_writer;
GRANT SELECT (owner_user_id, id) ON public.focus_profiles, public.learning_subjects TO pekmen_recovery_writer;

ALTER POLICY pekmen_account_recovery_select ON public.pekmen_account_recovery
    TO authenticated, pekmen_recovery_writer;
ALTER POLICY pekmen_account_recovery_insert ON public.pekmen_account_recovery TO pekmen_recovery_writer;
ALTER POLICY pekmen_account_recovery_update ON public.pekmen_account_recovery TO pekmen_recovery_writer;
DROP POLICY pekmen_account_recovery_delete ON public.pekmen_account_recovery;

REVOKE ALL ON FUNCTION public.pekmen_write_account_recovery_v1(bigint, jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pekmen_write_account_recovery_v1(bigint, jsonb) TO pekmen_recovery_writer;

CREATE OR REPLACE FUNCTION public.pekmen_write_account_recovery_v2(expected_revision bigint, payload jsonb)
RETURNS SETOF public.pekmen_account_recovery
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    caller uuid := auth.uid();
    incoming public.pekmen_account_recovery;
    written public.pekmen_account_recovery;
BEGIN
    IF caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF expected_revision IS NULL OR expected_revision < 0
        OR jsonb_typeof(payload) IS DISTINCT FROM 'object'
        OR octet_length(payload::text) > 8192
        OR jsonb_typeof(payload -> 'focus_preferences') IS DISTINCT FROM 'object'
        OR payload - ARRAY['display_name', 'username', 'purpose', 'categories', 'daily_goal_minutes',
            'weekly_goal_minutes', 'preferred_profile_id', 'first_lesson_id', 'focus_preferences'] <> '{}'::jsonb THEN
        RAISE EXCEPTION 'Invalid recovery request' USING ERRCODE = '22023';
    END IF;
    IF jsonb_typeof(payload -> 'categories') IS DISTINCT FROM 'array' THEN
        RAISE EXCEPTION 'Invalid recovery categories' USING ERRCODE = '22023';
    END IF;
    IF EXISTS (SELECT FROM jsonb_array_elements(payload -> 'categories') AS category(value)
        WHERE jsonb_typeof(value) <> 'string' OR char_length(value #>> '{}') NOT BETWEEN 1 AND 80) THEN
        RAISE EXCEPTION 'Invalid recovery category' USING ERRCODE = '22023';
    END IF;
    incoming := jsonb_populate_record(NULL::public.pekmen_account_recovery, payload);
    IF incoming.preferred_profile_id IS NULL OR (incoming.preferred_profile_id NOT IN (
        '01900000-0000-7000-8000-000000000001', '01900000-0000-7000-8000-000000000002',
        '01900000-0000-7000-8000-000000000003', '01900000-0000-7000-8000-000000000004'
    ) AND NOT EXISTS (
        SELECT FROM public.focus_profiles WHERE owner_user_id = caller AND id = incoming.preferred_profile_id
    )) THEN
        RAISE EXCEPTION 'Preferred profile is unavailable' USING ERRCODE = '42501';
    END IF;
    IF incoming.first_lesson_id IS NOT NULL AND NOT EXISTS (
        SELECT FROM public.learning_subjects WHERE owner_user_id = caller AND id = incoming.first_lesson_id
    ) THEN
        RAISE EXCEPTION 'First lesson is unavailable' USING ERRCODE = '42501';
    END IF;
    SELECT * INTO written FROM public.pekmen_write_account_recovery_v1(
        expected_revision, payload - 'focus_preferences'
    );
    IF NOT FOUND THEN RETURN; END IF;
    RETURN QUERY UPDATE public.pekmen_account_recovery AS recovery
    SET focus_preferences = incoming.focus_preferences
    WHERE recovery.owner_user_id = caller AND recovery.revision = written.revision
    RETURNING recovery.*;
END;
$$;

GRANT CREATE ON SCHEMA public TO pekmen_recovery_writer;
ALTER FUNCTION public.pekmen_write_account_recovery_v2(bigint, jsonb) OWNER TO pekmen_recovery_writer;
REVOKE CREATE ON SCHEMA public FROM pekmen_recovery_writer;
REVOKE ALL ON FUNCTION public.pekmen_write_account_recovery_v2(bigint, jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pekmen_write_account_recovery_v2(bigint, jsonb) TO authenticated;

CREATE FUNCTION public.pekmen_sync_capabilities_v1()
RETURNS jsonb
LANGUAGE sql STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT jsonb_build_object('protocolVersion', 1, 'recoveryWriteVersion', 2)
    WHERE auth.uid() IS NOT NULL;
$$;
REVOKE ALL ON FUNCTION public.pekmen_sync_capabilities_v1() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pekmen_sync_capabilities_v1() TO authenticated;

-- The normalized entity tables remain protected by RLS even under the write RPC.
-- Bound decompressed JSON before entering the existing transactional implementation.
ALTER FUNCTION public.pekmen_sync_push_v1(jsonb) RENAME TO pekmen_sync_push_checked_batch;
REVOKE ALL ON FUNCTION public.pekmen_sync_push_checked_batch(jsonb) FROM PUBLIC, anon, authenticated;

CREATE FUNCTION public.pekmen_sync_push_v1(request jsonb)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    entry jsonb;
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF jsonb_typeof(request) IS DISTINCT FROM 'object' OR octet_length(request::text) > 1048576
        OR request - 'mutations' <> '{}'::jsonb
        OR jsonb_typeof(request -> 'mutations') IS DISTINCT FROM 'array' THEN
        RAISE EXCEPTION 'Invalid sync request' USING ERRCODE = '22023';
    END IF;
    IF jsonb_array_length(request -> 'mutations') NOT BETWEEN 1 AND 20 THEN
        RAISE EXCEPTION 'Invalid sync batch size' USING ERRCODE = '22023';
    END IF;
    FOR entry IN SELECT value FROM jsonb_array_elements(request -> 'mutations') LOOP
        IF jsonb_typeof(entry) IS DISTINCT FROM 'object' OR octet_length(entry::text) > 131072
            OR jsonb_typeof(entry -> 'payload') IS DISTINCT FROM 'object'
            OR jsonb_typeof(entry #> '{payload,sync}') IS DISTINCT FROM 'object' THEN
            RAISE EXCEPTION 'Invalid sync mutation' USING ERRCODE = '22023';
        END IF;
    END LOOP;
    RETURN public.pekmen_sync_push_checked_batch(request);
END;
$$;

GRANT CREATE ON SCHEMA public TO pekmen_sync_writer;
ALTER FUNCTION public.pekmen_sync_push_v1(jsonb) OWNER TO pekmen_sync_writer;
REVOKE CREATE ON SCHEMA public FROM pekmen_sync_writer;
REVOKE ALL ON FUNCTION public.pekmen_sync_push_v1(jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pekmen_sync_push_v1(jsonb) TO authenticated;

ALTER FUNCTION public.pekmen_enforce_membership_and_purge() SET search_path = '';
ALTER FUNCTION public.join_circle_by_invite_code(text, text, uuid) SET search_path = '';
REVOKE ALL ON FUNCTION public.join_circle_by_invite_code(text, text, uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.join_circle_by_invite_code(text, text, uuid) TO authenticated;

COMMIT;
