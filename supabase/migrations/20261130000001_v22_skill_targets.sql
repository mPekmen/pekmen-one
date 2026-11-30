BEGIN;

ALTER TABLE public.pekmen_account_recovery DROP CONSTRAINT pekmen_portable_focus_preferences;
ALTER TABLE public.pekmen_account_recovery ADD CONSTRAINT pekmen_portable_focus_preferences CHECK (
    focus_preferences IS NULL OR COALESCE(CASE WHEN jsonb_typeof(focus_preferences) = 'object' THEN
        (focus_preferences - ARRAY['theme', 'rolloverHour', 'autoStartBreaks', 'autoStartNextFocus',
            'customMinutes', 'customBreakEnabled', 'weekdayGoals', 'skillTopicIds', 'skillTargets']) = '{}'::jsonb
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

-- Older clients submit full preference objects without skillTargets.
CREATE FUNCTION public.pekmen_validate_skill_targets()
RETURNS trigger LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
DECLARE
    targets jsonb := NEW.focus_preferences -> 'skillTargets';
    skills jsonb := NEW.focus_preferences -> 'skillTopicIds';
    entry record;
    item record;
BEGIN
    IF targets IS NULL THEN
        IF TG_OP = 'UPDATE' AND NEW.focus_preferences IS NOT NULL AND OLD.focus_preferences ? 'skillTargets' THEN
            SELECT coalesce(jsonb_object_agg(key, value), '{}'::jsonb) INTO targets
            FROM jsonb_each(OLD.focus_preferences -> 'skillTargets') WHERE skills ? key;
            NEW.focus_preferences := jsonb_set(NEW.focus_preferences, '{skillTargets}', targets);
        END IF;
        RETURN NEW;
    END IF;
    IF jsonb_typeof(targets) <> 'object' THEN
        RAISE EXCEPTION 'Invalid skill targets' USING ERRCODE = '22023';
    END IF;
    FOR entry IN SELECT * FROM jsonb_each(targets) LOOP
        IF NOT coalesce(skills ? entry.key, false) OR jsonb_typeof(entry.value) <> 'array' THEN
            RAISE EXCEPTION 'Invalid skill target' USING ERRCODE = '22023';
        END IF;
        IF jsonb_array_length(entry.value) <> 3 OR entry.value = '[null,null,null]'::jsonb THEN
            RAISE EXCEPTION 'Invalid skill target fields' USING ERRCODE = '22023';
        END IF;
        FOR item IN SELECT * FROM jsonb_array_elements(entry.value) WITH ORDINALITY LOOP
            IF item.value <> 'null'::jsonb AND (CASE
                WHEN jsonb_typeof(item.value) = 'number' AND item.value::text ~ '^[1-9][0-9]{0,4}$'
                THEN item.value::text::integer > (ARRAY[1440,10080,5])[item.ordinality]
                ELSE true END) THEN
                RAISE EXCEPTION 'Invalid skill target value' USING ERRCODE = '22023';
            END IF;
        END LOOP;
    END LOOP;
    RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION public.pekmen_validate_skill_targets() FROM PUBLIC, anon, authenticated;
CREATE TRIGGER pekmen_validate_skill_targets BEFORE INSERT OR UPDATE OF focus_preferences
    ON public.pekmen_account_recovery FOR EACH ROW EXECUTE FUNCTION public.pekmen_validate_skill_targets();

CREATE OR REPLACE FUNCTION public.pekmen_write_account_recovery_v2(expected_revision bigint, payload jsonb)
RETURNS SETOF public.pekmen_account_recovery
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    caller uuid := pekmen_private.request_user_id();
    incoming public.pekmen_account_recovery;
    written public.pekmen_account_recovery;
BEGIN
    IF caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF expected_revision IS NULL OR expected_revision < 0
        OR jsonb_typeof(payload) IS DISTINCT FROM 'object'
        OR octet_length(payload::text) > 16384
        OR octet_length((payload #- '{focus_preferences,skillTargets}')::text) > 8192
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

CREATE OR REPLACE FUNCTION public.pekmen_sync_capabilities_v1()
RETURNS jsonb LANGUAGE sql STABLE SECURITY INVOKER SET search_path = '' AS $$
    SELECT jsonb_build_object('protocolVersion', 1, 'recoveryWriteVersion', 2,
        'preferencesVersion', 2, 'skillTargetsVersion', 1) WHERE auth.uid() IS NOT NULL;
$$;

COMMIT;
