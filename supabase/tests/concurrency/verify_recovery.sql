BEGIN;
SET LOCAL ROLE authenticated;
SET LOCAL request.jwt.claim.sub = '90000000-0000-4000-8000-000000000009';
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM public.pekmen_account_recovery
        WHERE owner_user_id = auth.uid() AND revision = 3 AND daily_goal_minutes = 31
        AND display_name IN ('Synthetic competing writer 0', 'Synthetic competing writer 1')) THEN
        RAISE EXCEPTION 'Competing recovery writes did not converge to exactly one new revision';
    END IF;
END;
$$;
ROLLBACK;
