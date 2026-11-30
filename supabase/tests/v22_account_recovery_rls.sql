-- Run as the local test database owner. All rows and grant checks use synthetic identities.
BEGIN;

INSERT INTO auth.users (id) VALUES
    ('10000000-0000-4000-8000-000000000001'),
    ('20000000-0000-4000-8000-000000000002');

SELECT set_config('request.jwt.claims', '{"sub":"20000000-0000-4000-8000-000000000002"}', true);
INSERT INTO public.learning_subjects (
    id, title, color_hex, daily_goal_minutes, weekly_goal_minutes,
    owner_user_id, created_at_ms, client_updated_at_ms, server_updated_at_ms
) VALUES (
    '30000000-0000-4000-8000-000000000003', 'Synthetic owner B', 42, 20, 100, auth.uid(), 1, 1, 1
);
INSERT INTO public.learning_topics (
    id, subject_id, title, status, owner_user_id, created_at_ms, client_updated_at_ms, server_updated_at_ms
) VALUES (
    '40000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000003',
    'Synthetic topic B', 'TODO', auth.uid(), 1, 1, 1
);

SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claims', '{"sub":"10000000-0000-4000-8000-000000000001"}', true);
SELECT revision FROM public.pekmen_write_account_recovery_v2(0, '{
    "display_name":"Synthetic Alpha","username":"fixture_alpha","purpose":"Study","categories":["STUDY"],
    "daily_goal_minutes":30,"weekly_goal_minutes":150,"preferred_profile_id":"01900000-0000-7000-8000-000000000001",
    "focus_preferences":{"theme":"DARK","rolloverHour":5,"autoStartBreaks":true,
      "autoStartNextFocus":false,"customMinutes":65,"customBreakEnabled":true,"weekdayGoals":{"1":25}}
}');

SELECT set_config('request.jwt.claims', '{"sub":"20000000-0000-4000-8000-000000000002"}', true);
DO $$
BEGIN
    IF EXISTS (SELECT FROM public.pekmen_account_recovery) THEN
        RAISE EXCEPTION 'Other user could read the recovery row';
    END IF;
    BEGIN
        UPDATE public.pekmen_account_recovery SET display_name = 'Cross-account write';
        RAISE EXCEPTION 'Other user could update the recovery row';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        DELETE FROM public.pekmen_account_recovery;
        RAISE EXCEPTION 'Other user could delete the recovery row';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.pekmen_account_recovery (
            owner_user_id, display_name, username, purpose, categories, daily_goal_minutes,
            weekly_goal_minutes, preferred_profile_id
        ) VALUES (
            '10000000-0000-4000-8000-000000000001', 'Synthetic Beta', 'fixture_beta', 'Study',
            ARRAY['STUDY'], 30, 150, '30000000-0000-4000-8000-000000000003'
        );
        RAISE EXCEPTION 'Other user could impersonate the owner';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END;
$$;

SELECT set_config('request.jwt.claims', '{"sub":"10000000-0000-4000-8000-000000000001"}', true);
DO $$
DECLARE
    changed integer;
    payload jsonb := '{"display_name":"Synthetic Alpha","username":"fixture_alpha","purpose":"Study",
      "categories":["STUDY"],"daily_goal_minutes":45,"weekly_goal_minutes":150,
      "preferred_profile_id":"01900000-0000-7000-8000-000000000001",
      "focus_preferences":{"theme":"DARK","rolloverHour":5,"autoStartBreaks":true,
        "autoStartNextFocus":false,"customMinutes":65,"customBreakEnabled":true,"weekdayGoals":{"1":25}}}';
BEGIN
    SELECT count(*) INTO changed FROM public.pekmen_write_account_recovery_v2(2, payload);
    IF changed <> 1 THEN RAISE EXCEPTION 'Owner could not write the recovery snapshot'; END IF;
    SELECT count(*) INTO changed FROM public.pekmen_write_account_recovery_v2(2, payload);
    IF changed <> 0 THEN RAISE EXCEPTION 'Stale revision could overwrite the recovery row'; END IF;
    IF NOT EXISTS (
        SELECT FROM public.pekmen_account_recovery WHERE daily_goal_minutes = 45 AND revision = 3
    ) THEN
        RAISE EXCEPTION 'Owner update did not advance the revision';
    END IF;
    BEGIN
        UPDATE public.pekmen_account_recovery SET revision = 999;
        RAISE EXCEPTION 'Android client could forge a revision';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        UPDATE public.pekmen_account_recovery SET owner_user_id = '20000000-0000-4000-8000-000000000002';
        RAISE EXCEPTION 'Android client could reassign ownership';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v2(3, payload ||
            '{"owner_user_id":"20000000-0000-4000-8000-000000000002"}'::jsonb);
        RAISE EXCEPTION 'RPC accepted an owner override';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    IF NOT EXISTS (
        SELECT FROM public.pekmen_account_recovery WHERE revision = 3 AND focus_preferences ->> 'theme' = 'DARK'
    ) THEN RAISE EXCEPTION 'Portable preferences did not round trip'; END IF;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v2(
            3, jsonb_set(payload, '{focus_preferences,calendarId}', '123')
        );
        RAISE EXCEPTION 'Device-specific data was accepted';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v1(3, payload);
        RAISE EXCEPTION 'Legacy RPC remained exposed';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        UPDATE public.pekmen_account_recovery SET display_name = 'Own write bypass' WHERE owner_user_id = auth.uid();
        RAISE EXCEPTION 'Owner bypassed the RPC';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        DELETE FROM public.pekmen_account_recovery WHERE owner_user_id = auth.uid();
        RAISE EXCEPTION 'Owner reset the revision by deleting its row';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v2(3, payload || jsonb_build_object('purpose', repeat('a', 9000)));
        RAISE EXCEPTION 'Oversized recovery payload was accepted';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v2(
            3, payload || '{"first_lesson_id":"30000000-0000-4000-8000-000000000003"}'::jsonb
        );
        RAISE EXCEPTION 'Recovery accepted a lesson belonging to another account';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v2(3, jsonb_set(
            payload, '{focus_preferences,skillTopicIds}', '["40000000-0000-4000-8000-000000000004"]'
        ));
        RAISE EXCEPTION 'Recovery accepted a skill topic belonging to another account';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v2(
            3, jsonb_set(payload, '{focus_preferences,weekdayGoals}', '{"8":1000}')
        );
        RAISE EXCEPTION 'Invalid weekday was accepted';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    IF has_column_privilege(current_user, 'public.pekmen_account_recovery', 'display_name', 'INSERT')
       OR has_column_privilege(current_user, 'public.pekmen_account_recovery', 'focus_preferences', 'UPDATE') THEN
        RAISE EXCEPTION 'Column grants bypass the recovery RPC';
    END IF;
END;
$$;

-- The synthetic owner B has one topic. Exercise the current and legacy writer paths.
SELECT set_config('request.jwt.claims', '{"sub":"20000000-0000-4000-8000-000000000002"}', true);
DO $$
DECLARE
    topic text := '40000000-0000-4000-8000-000000000004';
    payload jsonb := '{"display_name":"Synthetic Beta","username":"fixture_beta","purpose":"Study",
        "categories":["STUDY"],"daily_goal_minutes":30,"weekly_goal_minutes":150,
        "preferred_profile_id":"01900000-0000-7000-8000-000000000001",
        "focus_preferences":{"theme":"SYSTEM","rolloverHour":4,"autoStartBreaks":false,
        "autoStartNextFocus":false,"customMinutes":45,"customBreakEnabled":false}}';
    snapshot public.pekmen_account_recovery;
BEGIN
    payload := jsonb_set(payload, '{focus_preferences,skillTopicIds}', jsonb_build_array(topic));
    SELECT * INTO STRICT snapshot FROM public.pekmen_write_account_recovery_v2(0,
        jsonb_set(payload, '{focus_preferences,skillTargets}', jsonb_build_object(topic, '[15,60,null]'::jsonb)));
    SELECT * INTO STRICT snapshot FROM public.pekmen_write_account_recovery_v2(snapshot.revision, payload);
    IF snapshot.focus_preferences -> 'skillTargets' -> topic IS DISTINCT FROM '[15,60,null]'::jsonb THEN
        RAISE EXCEPTION 'Legacy settings write erased the target';
    END IF;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v2(snapshot.revision,
            jsonb_set(payload, '{focus_preferences,skillTargets}', jsonb_build_object(topic, '[15,60,6]'::jsonb)));
        RAISE EXCEPTION 'Out-of-range rating accepted';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    SELECT * INTO STRICT snapshot FROM public.pekmen_write_account_recovery_v2(snapshot.revision,
        jsonb_set(payload, '{focus_preferences,skillTargets}', '{}'::jsonb));
    IF snapshot.focus_preferences -> 'skillTargets' IS DISTINCT FROM '{}'::jsonb THEN
        RAISE EXCEPTION 'Explicit target reset failed';
    END IF;
END;
$$;
RESET ROLE;
SET LOCAL ROLE anon;
DO $$
BEGIN
    PERFORM 1 FROM public.pekmen_account_recovery;
    RAISE EXCEPTION 'Anonymous role could query recovery data';
EXCEPTION WHEN insufficient_privilege THEN NULL;
END;
$$;
ROLLBACK;
