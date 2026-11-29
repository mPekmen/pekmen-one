-- Stand-in for Supabase Auth on a fresh, disposable PostgreSQL cluster.
-- PostgREST, JWT verification, and the live Auth service are outside this fixture.
CREATE ROLE anon NOLOGIN;
CREATE ROLE authenticated NOLOGIN;
CREATE ROLE service_role NOLOGIN BYPASSRLS;
CREATE ROLE supabase_admin NOLOGIN;
CREATE ROLE supabase_auth_admin NOLOGIN;
CREATE ROLE pekmen_test_deployer NOLOGIN CREATEROLE BYPASSRLS;
CREATE SCHEMA auth;
REVOKE ALL ON SCHEMA auth FROM PUBLIC;
CREATE TABLE auth.users (id uuid PRIMARY KEY);

CREATE FUNCTION auth.uid() RETURNS uuid
LANGUAGE sql STABLE SET search_path = pg_catalog
AS $$
    SELECT coalesce(
        nullif(current_setting('request.jwt.claim.sub', true), ''),
        nullif(current_setting('request.jwt.claims', true), '')::jsonb ->> 'sub'
    )::uuid;
$$;

GRANT USAGE ON SCHEMA auth TO anon, authenticated, service_role, supabase_auth_admin, pekmen_test_deployer;
GRANT REFERENCES (id) ON auth.users TO pekmen_test_deployer;
ALTER FUNCTION auth.uid() OWNER TO supabase_auth_admin;
ALTER TABLE auth.users OWNER TO supabase_auth_admin;
ALTER SCHEMA auth OWNER TO supabase_admin;

-- The application migrator can deploy app objects and use auth.uid(), but
-- has no grant option for the managed auth schema and is not a superuser.
ALTER SCHEMA public OWNER TO pekmen_test_deployer;
DO $$
BEGIN
    EXECUTE format('GRANT CREATE ON DATABASE %I TO pekmen_test_deployer', current_database());
END
$$;
