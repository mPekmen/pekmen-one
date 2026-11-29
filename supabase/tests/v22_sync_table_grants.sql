BEGIN;

DO $$
DECLARE
    sync_table regclass;
    privilege_name text;
    unexpected_privileges text[] := ARRAY['INSERT', 'UPDATE', 'DELETE', 'TRUNCATE', 'REFERENCES', 'TRIGGER'];
BEGIN
    IF current_setting('server_version_num')::integer >= 170000 THEN
        unexpected_privileges := array_append(unexpected_privileges, 'MAINTAIN');
    END IF;
    FOREACH sync_table IN ARRAY ARRAY[
        'public.focus_profiles'::regclass, 'public.learning_subjects'::regclass,
        'public.learning_books'::regclass, 'public.learning_topics'::regclass,
        'public.planner_tasks'::regclass, 'public.focus_sessions'::regclass,
        'public.focus_session_segments'::regclass, 'public.sync_mutation_ledger'::regclass
    ] LOOP
        IF has_table_privilege('anon', sync_table, 'SELECT')
            OR NOT has_table_privilege('authenticated', sync_table, 'SELECT') THEN
            RAISE EXCEPTION 'Invalid sync read privileges on %', sync_table;
        END IF;
        FOREACH privilege_name IN ARRAY unexpected_privileges
        LOOP
            IF has_table_privilege('anon', sync_table, privilege_name)
                OR has_table_privilege('authenticated', sync_table, privilege_name) THEN
                RAISE EXCEPTION 'Unexpected sync table privilege % on %', privilege_name, sync_table;
            END IF;
        END LOOP;
    END LOOP;
END
$$;

ROLLBACK;
