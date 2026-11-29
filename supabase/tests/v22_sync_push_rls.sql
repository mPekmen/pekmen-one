BEGIN;
SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claims', '{"sub":"10000000-0000-4000-8000-000000000001"}', true);

DO $$
DECLARE
    row_id text := '30000000-0000-4000-8000-000000000003';
    mutation jsonb := '{
        "mutationId":"40000000-0000-4000-8000-000000000004",
        "entityTable":"learning_subjects","entityId":"30000000-0000-4000-8000-000000000003",
        "opType":"UPSERT","baseVersion":0,"clientUpdatedAtMs":100,
        "payload":{"kind":"learning_subject","id":"30000000-0000-4000-8000-000000000003",
            "title":"Synthetic lesson","colorHex":42,"weeklyGoalMinutes":120,"dailyGoalMinutes":25,
            "sortOrder":0,"isArchived":false,
            "sync":{"ownerUserId":"10000000-0000-4000-8000-000000000001",
                "createdAtMs":100,"clientUpdatedAtMs":100,"version":1}}}';
    response jsonb;
    original jsonb := mutation;
    session_mutation jsonb := '{
      "mutationId":"80000000-0000-4000-8000-000000000008","entityTable":"focus_sessions",
      "entityId":"81000000-0000-4000-8000-000000000008","opType":"UPSERT","baseVersion":0,"clientUpdatedAtMs":1100,
      "payload":{"id":"81000000-0000-4000-8000-000000000008","kind":"focus_session",
        "profileId":"01900000-0000-7000-8000-000000000001","sessionMode":"STOPWATCH",
        "status":"COMPLETED","currentPhase":"FOCUS","completedFocusCycles":0,
        "startedAtWallMs":100,"endedAtWallMs":1100,"effectiveDayDate":"2026-11-27",
        "actualFocusSec":1,"actualBreakSec":0,"pauseCount":0,"isManualEntry":false,
        "wasManuallyAdjusted":false,"interruptedByReboot":false,"calendarTitle":"Synthetic private title",
        "sync":{"ownerUserId":"10000000-0000-4000-8000-000000000001","createdAtMs":100,"clientUpdatedAtMs":1100},
        "segments":[{"id":"82000000-0000-4000-8000-000000000008","sessionId":"81000000-0000-4000-8000-000000000008",
          "segmentIndex":0,"phase":"FOCUS","startedAtWallMs":100,"startedAtElapsedMs":100,
          "bootCount":1,"lastCheckpointedDurationMs":0,"endedAtWallMs":1100,"durationMs":1000}]}}';
BEGIN
    BEGIN
        PERFORM public.pekmen_sync_push_checked_batch(jsonb_build_object('mutations', jsonb_build_array(mutation)));
        RAISE EXCEPTION 'Client can bypass batch validation';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_sync_push_v1(jsonb_build_object('mutations', (
            SELECT jsonb_agg(mutation) FROM generate_series(1, 21)
        )));
        RAISE EXCEPTION 'Too many mutations were accepted';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(
            jsonb_set(mutation, '{payload,title}', to_jsonb(repeat('a', 132000)))
        )));
        RAISE EXCEPTION 'Oversized mutation was accepted';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    BEGIN
        PERFORM public.pekmen_sync_push_v1('{"mutations":[false]}'::jsonb);
        RAISE EXCEPTION 'Malformed mutation was accepted';
    EXCEPTION WHEN invalid_parameter_value THEN NULL;
    END;
    response := public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(mutation)));
    IF response #>> '{results,0,resolvedVersion}' IS DISTINCT FROM '1' THEN
        RAISE EXCEPTION 'First push was not acknowledged';
    END IF;
    response := public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(mutation)));
    IF response #>> '{results,0,deduplicated}' IS DISTINCT FROM 'true' THEN
        RAISE EXCEPTION 'Repeated mutation did not deduplicate';
    END IF;
    mutation := jsonb_set(mutation, '{mutationId}', '"50000000-0000-4000-8000-000000000005"');
    mutation := jsonb_set(mutation, '{payload,title}', '"Synthetic stale edit"');
    response := public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(mutation)));
    IF response #>> '{results,0,winningPayload,title}' IS DISTINCT FROM 'Synthetic lesson' THEN
        RAISE EXCEPTION 'A stale revision replaced the accepted server version';
    END IF;
    mutation := jsonb_set(mutation, '{mutationId}', '"60000000-0000-4000-8000-000000000006"');
    mutation := jsonb_set(mutation, '{opType}', '"DELETE"');
    mutation := jsonb_set(mutation, '{payload,sync,deletedAtMs}', '100');
    response := public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(mutation)));
    IF response #>> '{results,0,resolvedVersion}' IS DISTINCT FROM '2' THEN
        RAISE EXCEPTION 'Tombstone did not win';
    END IF;
    mutation := jsonb_set(original, '{mutationId}', '"70000000-0000-4000-8000-000000000007"');
    mutation := jsonb_set(mutation, '{baseVersion}', '2');
    response := public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(mutation)));
    IF response #>> '{results,0,winningPayload,sync,deletedAtMs}' IS DISTINCT FROM '100' THEN
        RAISE EXCEPTION 'A deleted row was resurrected';
    END IF;
    BEGIN
        UPDATE public.learning_subjects SET title = 'Direct write' WHERE id = row_id::uuid;
        RAISE EXCEPTION 'Client could bypass the RPC';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    PERFORM public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(session_mutation)));
    response := public.pekmen_sync_pull_v1(
        '{"entityTable":"focus_sessions","afterServerUpdatedAtMs":0,"afterEntityId":"","limit":10}');
    IF response #>> '{records,0,payload,segments,0,durationMs}' IS DISTINCT FROM '1000'
        OR response #>> '{records,0,payload,calendarTitle}' IS NOT NULL THEN
        RAISE EXCEPTION 'Focus session did not round trip privately';
    END IF;
    PERFORM set_config('request.jwt.claims', '{"sub":"20000000-0000-4000-8000-000000000002"}', true);
    IF EXISTS (SELECT FROM public.learning_subjects WHERE id = row_id::uuid) THEN
        RAISE EXCEPTION 'Second account could read the first account record';
    END IF;
    BEGIN
        PERFORM public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(original)));
        RAISE EXCEPTION 'Second account could push as the first account';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    session_mutation := jsonb_set(session_mutation, '{payload,sync,ownerUserId}',
        '"20000000-0000-4000-8000-000000000002"');
    session_mutation := jsonb_set(session_mutation, '{payload,subjectId}', to_jsonb(row_id));
    BEGIN
        PERFORM public.pekmen_sync_push_v1(jsonb_build_object('mutations', jsonb_build_array(session_mutation)));
        RAISE EXCEPTION 'Second account could reference the first account subject';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
END;
$$;

RESET ROLE;
SET LOCAL ROLE anon;
DO $$
BEGIN
    PERFORM public.pekmen_sync_push_v1('{"mutations":[]}');
    RAISE EXCEPTION 'Anonymous role could call the write RPC';
EXCEPTION WHEN insufficient_privilege THEN NULL;
END;
$$;

ROLLBACK;
