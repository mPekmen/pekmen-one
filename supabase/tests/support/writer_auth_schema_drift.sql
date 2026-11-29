-- Confirm the hosted-style ACL is already present on the disposable database.
BEGIN;

DO $$
DECLARE
    writer name;
    rpc text;
BEGIN
    IF has_schema_privilege('pekmen_test_deployer', 'auth', 'USAGE WITH GRANT OPTION') THEN
        RAISE EXCEPTION 'The fixture migrator unexpectedly controls managed auth grants';
    END IF;
    FOREACH writer IN ARRAY ARRAY['pekmen_sync_writer'::name, 'pekmen_recovery_writer'::name] LOOP
        IF NOT has_function_privilege(writer, 'auth.uid()', 'EXECUTE')
            OR has_schema_privilege(writer, 'auth', 'USAGE') THEN
            RAISE EXCEPTION 'Failed to reproduce auth ACL drift for %', writer;
        END IF;

        EXECUTE format('SET LOCAL ROLE %I', writer);
        BEGIN
            EXECUTE 'SELECT auth.uid()';
            RAISE EXCEPTION 'auth.uid resolved without auth schema USAGE for %', writer;
        EXCEPTION WHEN insufficient_privilege THEN
            IF SQLERRM <> 'permission denied for schema auth' THEN
                RAISE;
            END IF;
        END;
        RESET ROLE;
    END LOOP;

    SET LOCAL ROLE authenticated;
    PERFORM set_config('request.jwt.claims', '{"sub":"10000000-0000-4000-8000-000000000001"}', true);
    IF (public.pekmen_sync_capabilities_v1() ->> 'recoveryWriteVersion')::integer IS DISTINCT FROM 2 THEN
        RAISE EXCEPTION 'Authenticated capabilities RPC is unavailable before the repair';
    END IF;
    FOREACH rpc IN ARRAY ARRAY[
        'SELECT public.pekmen_write_account_recovery_v2(0, ''{}''::jsonb)',
        'SELECT public.pekmen_sync_push_v1(''{}''::jsonb)'
    ] LOOP
        BEGIN
            EXECUTE rpc;
            RAISE EXCEPTION 'Expected the existing writer RPC to fail before the repair';
        EXCEPTION WHEN insufficient_privilege THEN
            IF SQLERRM <> 'permission denied for schema auth' THEN
                RAISE;
            END IF;
        END;
    END LOOP;
    RESET ROLE;
END
$$;

ROLLBACK;
