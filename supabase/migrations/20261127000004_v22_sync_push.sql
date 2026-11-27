BEGIN;

-- The ledger primary key already scopes retries by authenticated owner.
DROP INDEX public.idx_sync_mutation_ledger_mutation_id;

DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'pekmen_sync_writer') THEN
        CREATE ROLE pekmen_sync_writer NOLOGIN NOINHERIT NOBYPASSRLS;
    ELSIF EXISTS (SELECT FROM pg_roles WHERE rolname = 'pekmen_sync_writer'
        AND (rolcanlogin OR rolinherit OR rolbypassrls OR rolsuper OR rolcreaterole OR rolcreatedb)) THEN
        RAISE EXCEPTION 'Unexpected privileges on Pekmen sync writer role';
    END IF;
END;
$$;
GRANT pekmen_sync_writer TO CURRENT_USER;
GRANT USAGE ON SCHEMA public, auth TO pekmen_sync_writer;
GRANT EXECUTE ON FUNCTION auth.uid() TO pekmen_sync_writer;

CREATE OR REPLACE FUNCTION public.pekmen_enforce_owner_and_server_ts()
RETURNS trigger
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    caller uuid := auth.uid();
    latest bigint;
BEGIN
    IF caller IS NULL OR NEW.owner_user_id IS DISTINCT FROM caller THEN
        RAISE EXCEPTION 'Invalid owner' USING ERRCODE = '42501';
    END IF;
    IF TG_OP = 'UPDATE' AND (
        OLD.owner_user_id IS DISTINCT FROM caller OR (OLD.deleted_at_ms IS NOT NULL AND NEW.deleted_at_ms IS NULL)
    ) THEN
        RAISE EXCEPTION 'Invalid owner or tombstone' USING ERRCODE = '42501';
    END IF;
    PERFORM pg_advisory_xact_lock(hashtextextended(caller::text, 20261127));
    EXECUTE format('SELECT max(server_updated_at_ms) FROM %I.%I WHERE owner_user_id = $1', TG_TABLE_SCHEMA, TG_TABLE_NAME)
        INTO latest USING caller;
    NEW.server_updated_at_ms := greatest(public.pekmen_current_epoch_ms(), coalesce(latest, 0) + 1);
    RETURN NEW;
END;
$$;

CREATE FUNCTION public.pekmen_sync_push_v1(request jsonb)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    caller uuid := auth.uid();
    mutation jsonb;
    payload jsonb;
    metadata jsonb;
    normalized jsonb;
    column_name text;
    column_list text;
    update_list text;
    relation regclass;
    kind text;
    target text;
    row_id uuid;
    incoming_mutation_id uuid;
    operation text;
    base_version bigint;
    client_time bigint;
    deleted_at bigint;
    stored jsonb;
    replay public.sync_mutation_ledger;
    segment jsonb;
    segment_row public.focus_session_segments;
    duplicate boolean;
    applied boolean;
    winner jsonb;
    ref_key text;
    ref_table text;
    ref_id uuid;
    owned boolean;
    results jsonb := '[]'::jsonb;
BEGIN
    IF caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;
    IF jsonb_typeof(request -> 'mutations') IS DISTINCT FROM 'array' OR pg_column_size(request) > 2097152 THEN
        RAISE EXCEPTION 'Invalid sync batch' USING ERRCODE = '22023';
    END IF;
    IF jsonb_array_length(request -> 'mutations') NOT BETWEEN 1 AND 20 THEN
        RAISE EXCEPTION 'Invalid sync batch size' USING ERRCODE = '22023';
    END IF;
    PERFORM pg_advisory_xact_lock(hashtextextended(caller::text, 20261127));

    FOR mutation IN SELECT value FROM jsonb_array_elements(request -> 'mutations') LOOP
        target := mutation ->> 'entityTable';
        kind := CASE target
            WHEN 'focus_profiles' THEN 'focus_profile'
            WHEN 'learning_subjects' THEN 'learning_subject'
            WHEN 'learning_books' THEN 'learning_book'
            WHEN 'learning_topics' THEN 'learning_topic'
            WHEN 'planner_tasks' THEN 'planner_task'
            WHEN 'focus_sessions' THEN 'focus_session'
        END;
        payload := mutation -> 'payload';
        metadata := payload -> 'sync';
        row_id := (mutation ->> 'entityId')::uuid;
        incoming_mutation_id := (mutation ->> 'mutationId')::uuid;
        operation := mutation ->> 'opType';
        base_version := (mutation ->> 'baseVersion')::bigint;
        client_time := (mutation ->> 'clientUpdatedAtMs')::bigint;
        deleted_at := (metadata ->> 'deletedAtMs')::bigint;
        IF kind IS NULL OR row_id IS NULL OR incoming_mutation_id IS NULL OR operation IS NULL
            OR operation NOT IN ('UPSERT', 'DELETE') OR (operation = 'DELETE') <> (deleted_at IS NOT NULL)
            OR base_version IS NULL OR base_version < 0 OR client_time IS NULL OR client_time < 0
            OR payload ->> 'kind' IS DISTINCT FROM kind OR (payload ->> 'id')::uuid IS DISTINCT FROM row_id
            OR (metadata ->> 'ownerUserId')::uuid IS DISTINCT FROM caller
            OR (metadata ->> 'clientUpdatedAtMs')::bigint IS DISTINCT FROM client_time THEN
            RAISE EXCEPTION 'Invalid mutation or owner' USING ERRCODE = '42501';
        END IF;
        IF kind = 'focus_profile' AND payload ->> 'builtInSlug' IS DISTINCT FROM 'CUSTOM' THEN
            RAISE EXCEPTION 'Only custom profiles can synchronize' USING ERRCODE = '22023';
        END IF;
        IF kind = 'focus_session' AND (
            coalesce(payload ->> 'status', '') NOT IN ('COMPLETED', 'ABANDONED')
            OR payload ->> 'endedAtWallMs' IS NULL
            OR jsonb_typeof(payload -> 'segments') IS DISTINCT FROM 'array'
            OR jsonb_array_length(payload -> 'segments') > 500
        ) THEN
            RAISE EXCEPTION 'Only bounded, terminal sessions can synchronize' USING ERRCODE = '22023';
        END IF;

        relation := to_regclass(format('public.%I', target));
        SELECT * INTO replay FROM public.sync_mutation_ledger AS ledger
        WHERE ledger.owner_user_id = caller AND ledger.mutation_id = incoming_mutation_id;
        duplicate := FOUND;
        IF duplicate AND (replay.entity_id <> row_id OR replay.entity_table <> target OR replay.op_type <> operation) THEN
            RAISE EXCEPTION 'Mutation identifier is already assigned' USING ERRCODE = '22023';
        END IF;
        EXECUTE format('SELECT to_jsonb(t) FROM %s AS t WHERE owner_user_id = $1 AND id = $2 FOR UPDATE', relation)
            INTO stored USING caller, row_id;
        applied := false;
        -- A matching server version wins; a stale concurrent edit yields to the
        -- accepted server version. Deletion wins over edits regardless of clock.
        IF NOT duplicate AND (
            stored IS NULL OR
            (stored ->> 'deleted_at_ms' IS NULL AND deleted_at IS NOT NULL) OR
            (stored ->> 'deleted_at_ms' IS NULL AND base_version = (stored ->> 'version')::bigint)
        ) THEN
            applied := true;
            normalized := jsonb_build_object(
                'id', row_id, 'owner_user_id', caller,
                'created_at_ms', coalesce((stored ->> 'created_at_ms')::bigint, (metadata ->> 'createdAtMs')::bigint),
                'client_updated_at_ms', client_time, 'server_updated_at_ms', 0,
                'deleted_at_ms', deleted_at, 'version', coalesce((stored ->> 'version')::bigint, 0) + 1
            );
            FOR column_name IN
                SELECT attname::text FROM pg_attribute
                WHERE attrelid = relation AND attnum > 0 AND NOT attisdropped
                    AND NOT (normalized ? attname::text)
            LOOP
                normalized := normalized || jsonb_build_object(
                    column_name, payload -> (
                        split_part(column_name, '_', 1) || replace(initcap(replace(
                            substr(column_name, length(split_part(column_name, '_', 1)) + 1), '_', ' '
                        )), ' ', '')
                    )
                );
            END LOOP;

            FOR ref_key, ref_table IN VALUES
                ('profile_id', 'focus_profiles'), ('subject_id', 'learning_subjects'),
                ('book_id', 'learning_books'), ('topic_id', 'learning_topics'),
                ('parent_topic_id', 'learning_topics'), ('task_id', 'planner_tasks')
            LOOP
                ref_id := (normalized ->> ref_key)::uuid;
                IF ref_id IS NULL OR (ref_key = 'profile_id' AND ref_id IN (
                    '01900000-0000-7000-8000-000000000001', '01900000-0000-7000-8000-000000000002',
                    '01900000-0000-7000-8000-000000000003', '01900000-0000-7000-8000-000000000004'
                )) THEN CONTINUE; END IF;
                EXECUTE format('SELECT EXISTS (SELECT 1 FROM public.%I WHERE owner_user_id = $1 AND id = $2)', ref_table)
                    INTO owned USING caller, ref_id;
                IF NOT owned THEN
                    RAISE EXCEPTION 'Linked record is unavailable' USING ERRCODE = '42501';
                END IF;
            END LOOP;

            IF stored IS NULL THEN
                EXECUTE format(
                    'INSERT INTO %s AS t SELECT r.* FROM jsonb_populate_record(NULL::%s, $1) r RETURNING to_jsonb(t)',
                    relation, relation
                ) INTO stored USING normalized;
            ELSE
                SELECT string_agg(format('%I', key), ', ' ORDER BY key),
                       string_agg(format('r.%I', key), ', ' ORDER BY key)
                    INTO column_list, update_list
                FROM jsonb_object_keys(normalized - ARRAY['id', 'owner_user_id', 'created_at_ms']) AS keys(key);
                EXECUTE format(
                    'UPDATE %s AS t SET (%s) = (SELECT %s FROM jsonb_populate_record(NULL::%s, $1) r)
                     WHERE owner_user_id = $2 AND id = $3 RETURNING to_jsonb(t)',
                    relation, column_list, update_list, relation
                ) INTO stored USING normalized, caller, row_id;
            END IF;

            IF kind = 'focus_session' THEN
                DELETE FROM public.focus_session_segments WHERE owner_user_id = caller AND session_id = row_id;
                FOR segment IN SELECT value FROM jsonb_array_elements(payload -> 'segments') LOOP
                    IF (segment ->> 'sessionId')::uuid IS DISTINCT FROM row_id OR segment ->> 'endedAtWallMs' IS NULL THEN
                        RAISE EXCEPTION 'Invalid focus segment' USING ERRCODE = '22023';
                    END IF;
                    SELECT jsonb_object_agg(lower(regexp_replace(key, '([A-Z])', '_\1', 'g')), value)
                    INTO normalized FROM jsonb_each(segment);
                    segment_row := jsonb_populate_record(NULL::public.focus_session_segments,
                        normalized || jsonb_build_object('owner_user_id', caller, 'session_id', row_id));
                    INSERT INTO public.focus_session_segments SELECT (segment_row).*;
                END LOOP;
            END IF;
        END IF;

        winner := NULL;
        IF NOT applied THEN
            IF stored IS NULL THEN
                RAISE EXCEPTION 'Missing previously synchronized record' USING ERRCODE = '22023';
            END IF;
            winner := public.pekmen_wire_fields_v1(stored - ARRAY[
                'owner_user_id', 'created_at_ms', 'client_updated_at_ms', 'server_updated_at_ms', 'deleted_at_ms', 'version',
                'calendar_event_id', 'calendar_begin_wall_ms', 'calendar_title'
            ]) || jsonb_build_object('kind', kind, 'sync', jsonb_build_object(
                'ownerUserId', caller, 'createdAtMs', stored -> 'created_at_ms',
                'clientUpdatedAtMs', stored -> 'client_updated_at_ms', 'serverUpdatedAtMs', stored -> 'server_updated_at_ms',
                'deletedAtMs', stored -> 'deleted_at_ms', 'version', stored -> 'version'
            ));
            IF kind = 'focus_session' THEN
                winner := winner || jsonb_build_object('segments', (
                    SELECT coalesce(jsonb_agg(public.pekmen_wire_fields_v1(to_jsonb(s) - 'owner_user_id')
                        ORDER BY s.segment_index), '[]'::jsonb)
                    FROM public.focus_session_segments s WHERE s.owner_user_id = caller AND s.session_id = row_id
                ));
            END IF;
        END IF;
        IF NOT duplicate THEN
            INSERT INTO public.sync_mutation_ledger (
                owner_user_id, mutation_id, entity_table, entity_id, op_type,
                client_updated_at_ms, server_updated_at_ms, base_version, applied
            ) VALUES (
                caller, incoming_mutation_id, target, row_id, operation, client_time,
                (stored ->> 'server_updated_at_ms')::bigint, base_version, applied
            );
        END IF;
        results := results || jsonb_build_array(jsonb_build_object(
            'mutationId', incoming_mutation_id, 'entityTable', target, 'entityId', row_id, 'accepted', true,
            'deduplicated', duplicate, 'resolvedVersion', (stored ->> 'version')::bigint,
            'serverUpdatedAtMs', (stored ->> 'server_updated_at_ms')::bigint, 'winningPayload', winner
        ));
    END LOOP;
    RETURN jsonb_build_object('results', results);
END;
$$;

REVOKE ALL ON FUNCTION public.pekmen_sync_push_v1(jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pekmen_sync_push_v1(jsonb) TO authenticated;
REVOKE INSERT, UPDATE, DELETE, TRUNCATE ON public.focus_profiles, public.learning_subjects, public.learning_books,
    public.learning_topics, public.planner_tasks, public.focus_sessions, public.focus_session_segments,
    public.sync_mutation_ledger FROM PUBLIC, anon, authenticated;
REVOKE EXECUTE ON FUNCTION public.claim_sync_mutation(uuid, text, uuid, text, bigint, bigint)
    FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.focus_profiles, public.learning_subjects, public.learning_books,
    public.learning_topics, public.planner_tasks, public.focus_sessions TO pekmen_sync_writer;
GRANT SELECT, INSERT, DELETE ON public.focus_session_segments TO pekmen_sync_writer;
GRANT SELECT, INSERT ON public.sync_mutation_ledger TO pekmen_sync_writer;
GRANT EXECUTE ON FUNCTION public.pekmen_wire_fields_v1(jsonb) TO pekmen_sync_writer;
GRANT CREATE ON SCHEMA public TO pekmen_sync_writer;
ALTER FUNCTION public.pekmen_sync_push_v1(jsonb) OWNER TO pekmen_sync_writer;
REVOKE CREATE ON SCHEMA public FROM pekmen_sync_writer;

COMMIT;
