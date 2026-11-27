BEGIN;
INSERT INTO auth.users (id) VALUES ('90000000-0000-4000-8000-000000000009');
SET LOCAL ROLE authenticated;
SET LOCAL request.jwt.claim.sub = '90000000-0000-4000-8000-000000000009';
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM public.pekmen_write_account_recovery_v2(0, '{
      "display_name":"Synthetic initial","username":"fixture_race","purpose":"Study","categories":["STUDY"],
      "daily_goal_minutes":30,"weekly_goal_minutes":150,
      "preferred_profile_id":"01900000-0000-7000-8000-000000000001",
      "focus_preferences":{"theme":"SYSTEM","rolloverHour":4,"customMinutes":45,"autoStartBreaks":false,
      "autoStartNextFocus":false,"customBreakEnabled":false}}') WHERE revision = 2) THEN
        RAISE EXCEPTION 'Recovery concurrency fixture setup failed';
    END IF;
END;
$$;
COMMIT;
