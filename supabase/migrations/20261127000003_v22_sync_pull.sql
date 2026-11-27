BEGIN;

ALTER TABLE public.learning_subjects
    ADD COLUMN daily_goal_minutes integer NOT NULL DEFAULT 0 CHECK (daily_goal_minutes BETWEEN 0 AND 1440);
ALTER TABLE public.learning_topics
    ADD COLUMN parent_topic_id uuid;

-- The wire contract uses camelCase. Callers cannot select arbitrary tables or columns.
CREATE FUNCTION public.pekmen_wire_fields_v1(fields jsonb)
RETURNS jsonb
LANGUAGE sql IMMUTABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT coalesce(
        jsonb_object_agg(
            split_part(key, '_', 1) ||
            replace(initcap(replace(substr(key, length(split_part(key, '_', 1)) + 1), '_', ' ')), ' ', ''),
            value
        ), '{}'::jsonb
    )
    FROM jsonb_each(fields);
$$;

CREATE FUNCTION public.pekmen_sync_pull_v1(request jsonb)
RETURNS jsonb
LANGUAGE plpgsql STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    caller uuid := auth.uid();
    table_name text := request ->> 'entityTable';
    after_time bigint := (request ->> 'afterServerUpdatedAtMs')::bigint;
    after_id uuid := coalesce(nullif(request ->> 'afterEntityId', '')::uuid, '00000000-0000-0000-0000-000000000000');
    page_limit integer := (request ->> 'limit')::integer;
    wire_kind text;
    visibility_filter text;
    allowed_fields text[];
    entry record;
    payload jsonb;
    items jsonb := '[]'::jsonb;
    count_in_page integer := 0;
    more boolean := FALSE;
    next_time bigint := after_time;
    next_id text := request ->> 'afterEntityId';
BEGIN
    IF caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    wire_kind := CASE table_name
        WHEN 'focus_profiles' THEN 'focus_profile'
        WHEN 'learning_subjects' THEN 'learning_subject'
        WHEN 'learning_books' THEN 'learning_book'
        WHEN 'learning_topics' THEN 'learning_topic'
        WHEN 'planner_tasks' THEN 'planner_task'
        WHEN 'focus_sessions' THEN 'focus_session'
    END;
    IF wire_kind IS NULL OR after_time IS NULL OR after_time < 0 OR page_limit IS NULL OR page_limit NOT BETWEEN 1 AND 100 THEN
        RAISE EXCEPTION 'Invalid sync cursor or entity' USING ERRCODE = '22023';
    END IF;
    visibility_filter := CASE table_name
        WHEN 'focus_profiles' THEN 't.built_in_slug = ''CUSTOM'''
        WHEN 'focus_sessions' THEN
            't.status IN (''COMPLETED'', ''ABANDONED'') AND t.ended_at_wall_ms IS NOT NULL AND NOT EXISTS (
                SELECT 1 FROM public.focus_session_segments AS segment
                WHERE segment.owner_user_id = $1 AND segment.session_id = t.id AND segment.ended_at_wall_ms IS NULL
            )'
        ELSE 'TRUE'
    END;
    allowed_fields := CASE table_name
        WHEN 'focus_profiles' THEN ARRAY[
            'id', 'built_in_slug', 'custom_name', 'color_hex', 'icon_key', 'default_mode',
            'work_minutes', 'short_break_minutes', 'long_break_minutes', 'cycles_before_long_break',
            'dnd_enabled', 'sort_order', 'is_archived'
        ]
        WHEN 'learning_subjects' THEN ARRAY[
            'id', 'title', 'color_hex', 'weekly_goal_minutes', 'daily_goal_minutes', 'sort_order', 'is_archived'
        ]
        WHEN 'learning_books' THEN ARRAY[
            'id', 'subject_id', 'title', 'author', 'total_pages', 'current_page', 'total_chapters',
            'completed_chapters', 'is_completed'
        ]
        WHEN 'learning_topics' THEN ARRAY[
            'id', 'subject_id', 'book_id', 'parent_topic_id', 'title', 'status', 'sort_order'
        ]
        WHEN 'planner_tasks' THEN ARRAY[
            'id', 'title', 'notes', 'subject_id', 'due_at_wall_ms', 'reminder_at_wall_ms',
            'recurrence_rule', 'status', 'completed_at_wall_ms', 'priority'
        ]
        ELSE ARRAY[
            'id', 'profile_id', 'subject_id', 'book_id', 'topic_id', 'task_id', 'book_start_page',
            'book_end_page', 'session_mode', 'status', 'current_phase', 'awaiting_next_phase',
            'completed_focus_cycles', 'started_at_wall_ms', 'ended_at_wall_ms', 'effective_day_date',
            'planned_focus_sec', 'actual_focus_sec', 'actual_break_sec', 'pause_count', 'is_manual_entry',
            'was_manually_adjusted', 'interrupted_by_reboot', 'focus_rating', 'reflection_note'
        ]
    END;

    FOR entry IN EXECUTE format(
        'SELECT t.id, t.server_updated_at_ms, to_jsonb(t) AS row_data
         FROM public.%I AS t
         WHERE t.owner_user_id = $1 AND (t.server_updated_at_ms, t.id) > ($2, $3) AND (%s)
         ORDER BY t.server_updated_at_ms, t.id LIMIT $4',
        table_name, visibility_filter
    ) USING caller, after_time, after_id, page_limit + 1 LOOP
        IF count_in_page = page_limit THEN
            more := TRUE;
            EXIT;
        END IF;
        payload := public.pekmen_wire_fields_v1((
            SELECT jsonb_object_agg(field.key, field.value)
            FROM jsonb_each(entry.row_data) AS field
            WHERE field.key = ANY(allowed_fields)
        )) || jsonb_build_object(
            'kind', wire_kind,
            'sync', public.pekmen_wire_fields_v1(jsonb_build_object(
                'owner_user_id', caller,
                'created_at_ms', entry.row_data -> 'created_at_ms',
                'client_updated_at_ms', entry.row_data -> 'client_updated_at_ms',
                'server_updated_at_ms', entry.server_updated_at_ms,
                'deleted_at_ms', entry.row_data -> 'deleted_at_ms',
                'version', entry.row_data -> 'version'
            ))
        );
        IF table_name = 'focus_sessions' THEN
            payload := payload || jsonb_build_object(
                'segments', (
                    SELECT coalesce(jsonb_agg(
                        public.pekmen_wire_fields_v1(to_jsonb(segment) - 'owner_user_id')
                        ORDER BY segment.segment_index
                    ), '[]'::jsonb)
                    FROM public.focus_session_segments AS segment
                    WHERE segment.owner_user_id = caller AND segment.session_id = entry.id
                )
            );
        END IF;
        items := items || jsonb_build_array(jsonb_build_object(
            'entityTable', table_name,
            'entityId', entry.id,
            'serverUpdatedAtMs', entry.server_updated_at_ms,
            'mutationId', coalesce((
                SELECT ledger.mutation_id FROM public.sync_mutation_ledger AS ledger
                WHERE ledger.owner_user_id = caller AND ledger.entity_table = table_name
                    AND ledger.entity_id = entry.id AND ledger.server_updated_at_ms = entry.server_updated_at_ms
                ORDER BY ledger.mutation_id DESC LIMIT 1
            ), entry.id),
            'payload', payload
        ));
        count_in_page := count_in_page + 1;
        next_time := entry.server_updated_at_ms;
        next_id := entry.id::text;
    END LOOP;
    RETURN jsonb_build_object(
        'records', items, 'nextServerUpdatedAtMs', next_time,
        'nextEntityId', coalesce(next_id, ''), 'hasMore', more
    );
END;
$$;

REVOKE ALL ON FUNCTION public.pekmen_wire_fields_v1(jsonb) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.pekmen_sync_pull_v1(jsonb) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.pekmen_wire_fields_v1(jsonb), public.pekmen_sync_pull_v1(jsonb) TO authenticated;
GRANT SELECT ON public.focus_profiles, public.learning_subjects, public.learning_books,
    public.learning_topics, public.planner_tasks, public.focus_sessions, public.focus_session_segments,
    public.sync_mutation_ledger TO authenticated;

-- Keep business-level deletion in the delta stream. A privileged account-erasure
-- workflow may still delete the entire account's data without an end-user JWT.
CREATE FUNCTION public.pekmen_protect_sync_identity_v1()
RETURNS trigger
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF auth.uid() IS NOT NULL THEN
            RAISE EXCEPTION 'Synchronized records must be tombstoned' USING ERRCODE = '42501';
        END IF;
        RETURN OLD;
    END IF;
    IF NEW.id IS DISTINCT FROM OLD.id THEN
        RAISE EXCEPTION 'Synchronized record identity is immutable' USING ERRCODE = '42501';
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.pekmen_protect_sync_identity_v1() FROM PUBLIC, anon, authenticated;
DO $$
DECLARE table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'focus_profiles', 'learning_subjects', 'learning_books', 'learning_topics', 'planner_tasks', 'focus_sessions'
    ] LOOP
        EXECUTE format(
            'CREATE TRIGGER pekmen_protect_sync_identity BEFORE DELETE OR UPDATE OF id ON public.%I
             FOR EACH ROW EXECUTE FUNCTION public.pekmen_protect_sync_identity_v1()', table_name
        );
    END LOOP;
END;
$$;

COMMIT;
