BEGIN;

ALTER TABLE public.pekmen_account_recovery ADD COLUMN focus_preferences jsonb;
ALTER TABLE public.pekmen_account_recovery ADD CONSTRAINT pekmen_portable_focus_preferences CHECK (
    focus_preferences IS NULL OR COALESCE(CASE WHEN jsonb_typeof(focus_preferences) = 'object' THEN
        (focus_preferences - ARRAY[
            'theme', 'rolloverHour', 'autoStartBreaks', 'autoStartNextFocus', 'customMinutes', 'customBreakEnabled'
        ]) = '{}'::jsonb
        AND focus_preferences ->> 'theme' IN ('SYSTEM', 'LIGHT', 'DARK')
        AND jsonb_typeof(focus_preferences -> 'rolloverHour') = 'number'
        AND (focus_preferences ->> 'rolloverHour') ~ '^[0-9]{1,2}$'
        AND (focus_preferences ->> 'rolloverHour')::integer BETWEEN 0 AND 12
        AND jsonb_typeof(focus_preferences -> 'customMinutes') = 'number'
        AND (focus_preferences ->> 'customMinutes') ~ '^[0-9]{1,3}$'
        AND (focus_preferences ->> 'customMinutes')::integer BETWEEN 1 AND 480
        AND jsonb_typeof(focus_preferences -> 'autoStartBreaks') = 'boolean'
        AND jsonb_typeof(focus_preferences -> 'autoStartNextFocus') = 'boolean'
        AND jsonb_typeof(focus_preferences -> 'customBreakEnabled') = 'boolean'
    ELSE false END, false)
);

CREATE FUNCTION public.pekmen_write_account_recovery_v2(expected_revision bigint, payload jsonb)
RETURNS SETOF public.pekmen_account_recovery
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    caller uuid := auth.uid();
    written public.pekmen_account_recovery;
BEGIN
    IF caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF jsonb_typeof(payload -> 'focus_preferences') IS DISTINCT FROM 'object' THEN
        RAISE EXCEPTION 'Missing portable preferences' USING ERRCODE = '22023';
    END IF;
    SELECT * INTO written FROM public.pekmen_write_account_recovery_v1(
        expected_revision, payload - 'focus_preferences'
    );
    IF NOT FOUND THEN RETURN; END IF;
    IF written.preferred_profile_id NOT IN (
        '01900000-0000-7000-8000-000000000001', '01900000-0000-7000-8000-000000000002',
        '01900000-0000-7000-8000-000000000003', '01900000-0000-7000-8000-000000000004'
    ) AND NOT EXISTS (
        SELECT FROM public.focus_profiles WHERE owner_user_id = caller AND id = written.preferred_profile_id
    ) THEN
        RAISE EXCEPTION 'Preferred profile is unavailable' USING ERRCODE = '42501';
    END IF;
    IF written.first_lesson_id IS NOT NULL AND NOT EXISTS (
        SELECT FROM public.learning_subjects WHERE owner_user_id = caller AND id = written.first_lesson_id
    ) THEN
        RAISE EXCEPTION 'First lesson is unavailable' USING ERRCODE = '42501';
    END IF;
    RETURN QUERY UPDATE public.pekmen_account_recovery AS recovery
    SET focus_preferences = payload -> 'focus_preferences'
    WHERE recovery.owner_user_id = caller AND recovery.revision = written.revision
    RETURNING recovery.*;
END;
$$;

GRANT UPDATE (focus_preferences) ON public.pekmen_account_recovery TO authenticated;
REVOKE ALL ON FUNCTION public.pekmen_write_account_recovery_v2(bigint, jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pekmen_write_account_recovery_v2(bigint, jsonb) TO authenticated;

COMMIT;
