BEGIN;

ALTER TABLE public.pekmen_account_recovery DROP CONSTRAINT pekmen_portable_focus_preferences;
ALTER TABLE public.pekmen_account_recovery ADD CONSTRAINT pekmen_portable_focus_preferences CHECK (
    focus_preferences IS NULL OR COALESCE(CASE WHEN jsonb_typeof(focus_preferences) = 'object' THEN
        (focus_preferences - ARRAY['theme', 'rolloverHour', 'autoStartBreaks', 'autoStartNextFocus',
            'customMinutes', 'customBreakEnabled', 'weekdayGoals', 'skillTopicIds']) = '{}'::jsonb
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

GRANT SELECT (owner_user_id, id) ON public.learning_topics TO pekmen_recovery_writer;

CREATE FUNCTION public.pekmen_validate_goal_and_skill_preferences()
RETURNS trigger
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    goals jsonb := NEW.focus_preferences -> 'weekdayGoals';
    skills jsonb := NEW.focus_preferences -> 'skillTopicIds';
BEGIN
    IF goals IS NOT NULL THEN
        IF jsonb_typeof(goals) <> 'object' THEN
            RAISE EXCEPTION 'Invalid weekday goals' USING ERRCODE = '22023';
        END IF;
        IF EXISTS (SELECT FROM jsonb_each(goals)
            WHERE key !~ '^[1-7]$' OR jsonb_typeof(value) <> 'number'
                OR CASE WHEN value::text ~ '^[0-9]{1,4}$' THEN value::text::integer > 1440 ELSE true END) THEN
            RAISE EXCEPTION 'Invalid weekday goal' USING ERRCODE = '22023';
        END IF;
    END IF;
    IF skills IS NOT NULL THEN
        IF jsonb_typeof(skills) <> 'array' OR jsonb_array_length(skills) > 100 THEN
            RAISE EXCEPTION 'Invalid skill list' USING ERRCODE = '22023';
        END IF;
        IF EXISTS (SELECT FROM jsonb_array_elements(skills) AS skill(value)
            WHERE NOT EXISTS (SELECT FROM public.learning_topics AS topic
                WHERE topic.owner_user_id = NEW.owner_user_id AND to_jsonb(topic.id) = skill.value)) THEN
            RAISE EXCEPTION 'Skill topic is unavailable' USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION public.pekmen_validate_goal_and_skill_preferences() FROM PUBLIC, anon, authenticated;
CREATE TRIGGER pekmen_validate_goal_and_skill_preferences
    BEFORE INSERT OR UPDATE OF focus_preferences ON public.pekmen_account_recovery
    FOR EACH ROW EXECUTE FUNCTION public.pekmen_validate_goal_and_skill_preferences();

CREATE OR REPLACE FUNCTION public.pekmen_sync_capabilities_v1()
RETURNS jsonb
LANGUAGE sql STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT jsonb_build_object('protocolVersion', 1, 'recoveryWriteVersion', 2, 'preferencesVersion', 2)
    WHERE auth.uid() IS NOT NULL;
$$;

COMMIT;
