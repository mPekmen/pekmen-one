BEGIN;

-- Normalize permissions even when public tables inherited Supabase's older default grants.
-- Pull uses SECURITY INVOKER and still needs authenticated, owner-filtered reads.
-- Mutations continue through the dedicated sync writer and versioned push RPC.
REVOKE ALL PRIVILEGES ON TABLE
    public.focus_profiles, public.learning_subjects, public.learning_books,
    public.learning_topics, public.planner_tasks, public.focus_sessions,
    public.focus_session_segments, public.sync_mutation_ledger
    FROM PUBLIC, anon, authenticated;

GRANT SELECT ON TABLE
    public.focus_profiles, public.learning_subjects, public.learning_books,
    public.learning_topics, public.planner_tasks, public.focus_sessions,
    public.focus_session_segments, public.sync_mutation_ledger
    TO authenticated;

COMMIT;
