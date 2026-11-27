BEGIN;

-- Completed setup only. Device permissions, calendar data, and draft values never belong here.
CREATE TABLE public.pekmen_account_recovery (
    owner_user_id uuid PRIMARY KEY REFERENCES auth.users (id) ON DELETE CASCADE,
    display_name text NOT NULL CHECK (char_length(btrim(display_name)) BETWEEN 1 AND 80),
    username text NOT NULL CHECK (username ~ '^[a-z0-9_]{3,24}$'),
    purpose text NOT NULL CHECK (char_length(btrim(purpose)) BETWEEN 1 AND 200),
    categories text[] NOT NULL CHECK (cardinality(categories) BETWEEN 1 AND 32),
    daily_goal_minutes integer NOT NULL CHECK (daily_goal_minutes BETWEEN 1 AND 1440),
    weekly_goal_minutes integer NOT NULL CHECK (weekly_goal_minutes BETWEEN daily_goal_minutes AND 10080),
    preferred_profile_id uuid NOT NULL,
    first_lesson_id uuid,
    revision bigint NOT NULL DEFAULT 1 CHECK (revision > 0)
);

ALTER TABLE public.pekmen_account_recovery ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pekmen_account_recovery FORCE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.pekmen_account_recovery FROM PUBLIC, anon, authenticated;
GRANT SELECT, DELETE ON TABLE public.pekmen_account_recovery TO authenticated;
GRANT INSERT (
    owner_user_id, display_name, username, purpose, categories,
    daily_goal_minutes, weekly_goal_minutes, preferred_profile_id, first_lesson_id
) ON TABLE public.pekmen_account_recovery TO authenticated;
GRANT UPDATE (
    display_name, username, purpose, categories,
    daily_goal_minutes, weekly_goal_minutes, preferred_profile_id, first_lesson_id
) ON TABLE public.pekmen_account_recovery TO authenticated;

CREATE POLICY pekmen_account_recovery_select ON public.pekmen_account_recovery
    FOR SELECT TO authenticated USING (owner_user_id = (SELECT auth.uid()));
CREATE POLICY pekmen_account_recovery_insert ON public.pekmen_account_recovery
    FOR INSERT TO authenticated WITH CHECK (owner_user_id = (SELECT auth.uid()));
CREATE POLICY pekmen_account_recovery_update ON public.pekmen_account_recovery
    FOR UPDATE TO authenticated USING (owner_user_id = (SELECT auth.uid()))
    WITH CHECK (owner_user_id = (SELECT auth.uid()));
CREATE POLICY pekmen_account_recovery_delete ON public.pekmen_account_recovery
    FOR DELETE TO authenticated USING (owner_user_id = (SELECT auth.uid()));

CREATE FUNCTION public.pekmen_increment_recovery_revision()
RETURNS trigger
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
BEGIN
    IF NEW IS DISTINCT FROM OLD THEN
        NEW.revision := OLD.revision + 1;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.pekmen_increment_recovery_revision() FROM PUBLIC, anon, authenticated;
CREATE TRIGGER pekmen_account_recovery_revision
    BEFORE UPDATE ON public.pekmen_account_recovery
    FOR EACH ROW EXECUTE FUNCTION public.pekmen_increment_recovery_revision();

CREATE FUNCTION public.pekmen_write_account_recovery_v1(expected_revision bigint, payload jsonb)
RETURNS SETOF public.pekmen_account_recovery
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    caller uuid := auth.uid();
    incoming public.pekmen_account_recovery;
BEGIN
    IF caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF expected_revision IS NULL OR expected_revision < 0 OR jsonb_typeof(payload) IS DISTINCT FROM 'object'
        OR payload ?| ARRAY['owner_user_id', 'revision'] THEN
        RAISE EXCEPTION 'Invalid recovery write' USING ERRCODE = '22023';
    END IF;
    incoming := jsonb_populate_record(NULL::public.pekmen_account_recovery, payload);
    IF expected_revision = 0 THEN
        RETURN QUERY INSERT INTO public.pekmen_account_recovery (
            owner_user_id, display_name, username, purpose, categories, daily_goal_minutes,
            weekly_goal_minutes, preferred_profile_id, first_lesson_id
        ) VALUES (
            caller, incoming.display_name, incoming.username, incoming.purpose, incoming.categories,
            incoming.daily_goal_minutes, incoming.weekly_goal_minutes, incoming.preferred_profile_id,
            incoming.first_lesson_id
        ) ON CONFLICT (owner_user_id) DO NOTHING
        RETURNING *;
    ELSE
        RETURN QUERY UPDATE public.pekmen_account_recovery AS recovery
        SET display_name = incoming.display_name,
            username = incoming.username,
            purpose = incoming.purpose,
            categories = incoming.categories,
            daily_goal_minutes = incoming.daily_goal_minutes,
            weekly_goal_minutes = incoming.weekly_goal_minutes,
            preferred_profile_id = incoming.preferred_profile_id,
            first_lesson_id = incoming.first_lesson_id
        WHERE recovery.owner_user_id = caller AND recovery.revision = expected_revision
        RETURNING recovery.*;
    END IF;
END;
$$;

REVOKE ALL ON FUNCTION public.pekmen_write_account_recovery_v1(bigint, jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pekmen_write_account_recovery_v1(bigint, jsonb) TO authenticated;

COMMIT;
