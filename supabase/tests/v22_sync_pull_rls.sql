BEGIN;

SELECT set_config('request.jwt.claim.sub', '10000000-0000-4000-8000-000000000001', true);
INSERT INTO public.learning_subjects (
    id, title, color_hex, daily_goal_minutes, weekly_goal_minutes,
    owner_user_id, created_at_ms, client_updated_at_ms, server_updated_at_ms, deleted_at_ms
) VALUES
    ('30000000-0000-4000-8000-000000000003', 'Synthetic first', 42, 30, 100, auth.uid(), 1, 1, 1, NULL),
    ('40000000-0000-4000-8000-000000000004', 'Synthetic tombstone', 43, 35, 150, auth.uid(), 1, 2, 1, 2);

INSERT INTO public.focus_sessions (
    id, profile_id, session_mode, status, current_phase, started_at_wall_ms, ended_at_wall_ms,
    effective_day_date, actual_focus_sec, actual_break_sec, owner_user_id,
    created_at_ms, client_updated_at_ms, server_updated_at_ms
) VALUES
    ('50000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000003',
     'STOPWATCH', 'RUNNING', 'FOCUS', 1, NULL, DATE '2026-11-27', 0, 0, auth.uid(), 1, 1, 1),
    ('60000000-0000-4000-8000-000000000006', '30000000-0000-4000-8000-000000000003',
     'STOPWATCH', 'COMPLETED', 'FOCUS', 1, 2001, DATE '2026-11-27', 2, 0, auth.uid(), 1, 1, 1);
INSERT INTO public.focus_session_segments (
    id, session_id, owner_user_id, segment_index, phase, started_at_wall_ms, started_at_elapsed_ms,
    boot_count, ended_at_wall_ms, duration_ms
) VALUES (
    '70000000-0000-4000-8000-000000000007', '60000000-0000-4000-8000-000000000006',
    auth.uid(), 0, 'FOCUS', 1, 1, 1, 2001, 2000
);

-- Exercise protection even when the deployment grants direct table access.
GRANT DELETE, UPDATE ON public.learning_subjects TO authenticated;
SET LOCAL ROLE authenticated;
DO $$
DECLARE
    request jsonb := '{"entityTable":"learning_subjects","afterServerUpdatedAtMs":0,"afterEntityId":"","limit":1}';
    page jsonb;
BEGIN
    page := public.pekmen_sync_pull_v1(request);
    IF page -> 'hasMore' IS DISTINCT FROM 'true'::jsonb
        OR page #>> '{records,0,payload,dailyGoalMinutes}' IS DISTINCT FROM '30'
        OR page #>> '{records,0,payload,sync,ownerUserId}' IS DISTINCT FROM auth.uid()::text THEN
        RAISE EXCEPTION 'Incorrect wire format or first page';
    END IF;
    page := public.pekmen_sync_pull_v1(request || jsonb_build_object(
        'afterServerUpdatedAtMs', page -> 'nextServerUpdatedAtMs', 'afterEntityId', page -> 'nextEntityId'
    ));
    IF page -> 'hasMore' IS DISTINCT FROM 'false'::jsonb
        OR page #>> '{records,0,payload,sync,deletedAtMs}' IS DISTINCT FROM '2' THEN
        RAISE EXCEPTION 'The cursor lost a tombstone';
    END IF;
    page := public.pekmen_sync_pull_v1(request || '{"entityTable":"focus_sessions","limit":10}'::jsonb);
    IF jsonb_array_length(page -> 'records') <> 1
        OR page #>> '{records,0,payload,status}' IS DISTINCT FROM 'COMPLETED'
        OR page #>> '{records,0,payload,segments,0,durationMs}' IS DISTINCT FROM '2000'
        OR (page #> '{records,0,payload}') ? 'calendarTitle' THEN
        RAISE EXCEPTION 'Incorrect focus history privacy or segment data';
    END IF;
    BEGIN
        PERFORM public.pekmen_sync_pull_v1(request || '{"entityTable":"auth.users"}'::jsonb);
        RAISE EXCEPTION 'RPC accepted a table outside the personal sync allowlist';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    BEGIN
        DELETE FROM public.learning_subjects WHERE deleted_at_ms IS NOT NULL;
        RAISE EXCEPTION 'An end-user could erase the tombstone';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        UPDATE public.learning_subjects SET id = '80000000-0000-4000-8000-000000000008'
        WHERE deleted_at_ms IS NOT NULL;
        RAISE EXCEPTION 'An end-user could move the tombstone to another identifier';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END;
$$;

SELECT set_config('request.jwt.claim.sub', '20000000-0000-4000-8000-000000000002', true);
DO $$
DECLARE page jsonb;
BEGIN
    page := public.pekmen_sync_pull_v1('{
        "entityTable":"focus_sessions","afterServerUpdatedAtMs":0,"afterEntityId":"","limit":100,
        "ownerUserId":"10000000-0000-4000-8000-000000000001"
    }'::jsonb);
    IF page -> 'records' IS DISTINCT FROM '[]'::jsonb THEN
        RAISE EXCEPTION 'RPC disclosed another account''s records';
    END IF;
END;
$$;

RESET ROLE;
SET LOCAL ROLE anon;
DO $$
BEGIN
    PERFORM public.pekmen_sync_pull_v1(
        '{"entityTable":"learning_subjects","afterServerUpdatedAtMs":0,"afterEntityId":"","limit":1}'::jsonb
    );
    RAISE EXCEPTION 'Anonymous role could call the sync pull RPC';
EXCEPTION WHEN insufficient_privilege THEN NULL;
END;
$$;

ROLLBACK;
