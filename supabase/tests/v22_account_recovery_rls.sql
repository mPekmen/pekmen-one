-- Run as the local test database owner. All rows and grant checks use synthetic identities.
BEGIN;

INSERT INTO auth.users (id) VALUES
    ('10000000-0000-4000-8000-000000000001'),
    ('20000000-0000-4000-8000-000000000002');

SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', '10000000-0000-4000-8000-000000000001', true);
INSERT INTO public.pekmen_account_recovery (
    owner_user_id, display_name, username, purpose, categories, daily_goal_minutes,
    weekly_goal_minutes, preferred_profile_id
) VALUES (
    auth.uid(), 'Synthetic Alpha', 'fixture_alpha', 'Study', ARRAY['STUDY'],
    30, 150, '30000000-0000-4000-8000-000000000003'
);

SELECT set_config('request.jwt.claim.sub', '20000000-0000-4000-8000-000000000002', true);
DO $$
DECLARE changed integer;
BEGIN
    IF EXISTS (SELECT FROM public.pekmen_account_recovery) THEN
        RAISE EXCEPTION 'Other user could read the recovery row';
    END IF;
    UPDATE public.pekmen_account_recovery SET display_name = 'Cross-account write';
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 0 THEN RAISE EXCEPTION 'Other user could update the recovery row'; END IF;
    DELETE FROM public.pekmen_account_recovery;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 0 THEN RAISE EXCEPTION 'Other user could delete the recovery row'; END IF;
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

SELECT set_config('request.jwt.claim.sub', '10000000-0000-4000-8000-000000000001', true);
DO $$
DECLARE
    changed integer;
    payload jsonb := '{"display_name":"Synthetic Alpha","username":"fixture_alpha","purpose":"Study",
      "categories":["STUDY"],"daily_goal_minutes":45,"weekly_goal_minutes":150,
      "preferred_profile_id":"30000000-0000-4000-8000-000000000003"}';
BEGIN
    SELECT count(*) INTO changed FROM public.pekmen_write_account_recovery_v1(1, payload);
    IF changed <> 1 THEN RAISE EXCEPTION 'Owner could not write the recovery snapshot'; END IF;
    SELECT count(*) INTO changed FROM public.pekmen_write_account_recovery_v1(1, payload);
    IF changed <> 0 THEN RAISE EXCEPTION 'Stale revision could overwrite the recovery row'; END IF;
    IF NOT EXISTS (
        SELECT FROM public.pekmen_account_recovery WHERE daily_goal_minutes = 45 AND revision = 2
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
        PERFORM public.pekmen_write_account_recovery_v1(2, payload ||
            '{"owner_user_id":"20000000-0000-4000-8000-000000000002"}'::jsonb);
        RAISE EXCEPTION 'RPC accepted an owner override';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    payload := payload || '{"focus_preferences":{"theme":"DARK","rolloverHour":5,"autoStartBreaks":true,
        "autoStartNextFocus":false,"customMinutes":65,"customBreakEnabled":true}}'::jsonb;
    payload := jsonb_set(payload, '{preferred_profile_id}', '"01900000-0000-7000-8000-000000000001"');
    IF NOT EXISTS (
        SELECT FROM public.pekmen_write_account_recovery_v2(2, payload)
        WHERE revision = 4 AND focus_preferences ->> 'theme' = 'DARK'
    ) THEN RAISE EXCEPTION 'Portable preferences did not round trip'; END IF;
    BEGIN
        PERFORM public.pekmen_write_account_recovery_v2(
            4, jsonb_set(payload, '{focus_preferences,calendarId}', '123')
        );
        RAISE EXCEPTION 'Device-specific data was accepted';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    DELETE FROM public.pekmen_account_recovery;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN RAISE EXCEPTION 'Owner delete did not remove the recovery row'; END IF;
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
