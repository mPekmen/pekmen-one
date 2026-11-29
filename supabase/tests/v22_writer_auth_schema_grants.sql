BEGIN;

DO $$
DECLARE
    writer name;
    fixture_user uuid := '10000000-0000-4000-8000-000000000001';
    resolved_user uuid;
BEGIN
    IF has_schema_privilege('anon', 'pekmen_private', 'USAGE')
        OR has_function_privilege('anon', 'pekmen_private.request_user_id()', 'EXECUTE') THEN
        RAISE EXCEPTION 'Anonymous callers can access the private request identity helper';
    END IF;

    FOREACH writer IN ARRAY ARRAY['pekmen_sync_writer'::name, 'pekmen_recovery_writer'::name] LOOP
        IF has_schema_privilege(writer, 'auth', 'USAGE')
            OR NOT has_function_privilege(writer, 'auth.uid()', 'EXECUTE')
            OR has_schema_privilege(writer, 'auth', 'CREATE')
            OR NOT has_schema_privilege(writer, 'pekmen_private', 'USAGE')
            OR has_schema_privilege(writer, 'pekmen_private', 'CREATE')
            OR NOT has_function_privilege(writer, 'pekmen_private.request_user_id()', 'EXECUTE')
            OR has_any_column_privilege(writer, 'auth.users', 'SELECT,INSERT,UPDATE,REFERENCES')
            OR has_table_privilege(writer, 'auth.users', 'DELETE,TRUNCATE,TRIGGER')
            OR pg_has_role(writer, 'authenticated', 'MEMBER')
            OR pg_has_role(writer, 'service_role', 'MEMBER')
            OR EXISTS (SELECT FROM pg_roles WHERE rolname = writer
                AND (rolcanlogin OR rolinherit OR rolbypassrls OR rolsuper OR rolcreaterole OR rolcreatedb)) THEN
            RAISE EXCEPTION 'Unexpected auth privileges for %', writer;
        END IF;

        EXECUTE format('SET LOCAL ROLE %I', writer);
        PERFORM set_config('request.jwt.claim.sub', '', true);
        PERFORM set_config('request.jwt.claims', jsonb_build_object('sub', fixture_user)::text, true);
        EXECUTE 'SELECT pekmen_private.request_user_id()' INTO resolved_user;
        IF resolved_user IS DISTINCT FROM fixture_user THEN
            RAISE EXCEPTION 'JSON request claims did not resolve the calling identity for %', writer;
        END IF;
        PERFORM set_config('request.jwt.claims', '', true);
        PERFORM set_config('request.jwt.claim.sub', fixture_user::text, true);
        EXECUTE 'SELECT pekmen_private.request_user_id()' INTO resolved_user;
        IF resolved_user IS DISTINCT FROM fixture_user THEN
            RAISE EXCEPTION 'Legacy request claims did not resolve the calling identity for %', writer;
        END IF;
        PERFORM set_config('request.jwt.claim.sub', '', true);
        EXECUTE 'SELECT pekmen_private.request_user_id()' INTO resolved_user;
        IF resolved_user IS NOT NULL THEN
            RAISE EXCEPTION 'A missing request identity resolved to a user for %', writer;
        END IF;
        RESET ROLE;
    END LOOP;
END
$$;

ROLLBACK;
