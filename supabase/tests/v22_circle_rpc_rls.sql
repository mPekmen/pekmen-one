BEGIN;

-- Set up a private circle through its regular insert triggers on a disposable database.
SELECT set_config('request.jwt.claim.sub', '10000000-0000-4000-8000-000000000001', true);
INSERT INTO public.social_circles (id, name, invite_code, created_by_user_id, created_at_ms)
VALUES ('30000000-0000-4000-8000-000000000003', 'Synthetic circle', 'LOCALTEST123', auth.uid(), 1);
INSERT INTO public.social_circle_memberships (id, circle_id, user_id, display_name, role, joined_at_ms)
VALUES (
    '40000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000003',
    auth.uid(), 'Synthetic member', 'OWNER', 1
);

SET LOCAL ROLE authenticated;
DO $$
BEGIN
    IF public.is_active_circle_member('30000000-0000-4000-8000-000000000003', auth.uid()) IS DISTINCT FROM TRUE THEN
        RAISE EXCEPTION 'Owner cannot check own membership';
    END IF;
END;
$$;
SELECT set_config('request.jwt.claim.sub', '20000000-0000-4000-8000-000000000002', true);
DO $$
BEGIN
    IF public.is_active_circle_member(
        '30000000-0000-4000-8000-000000000003', '10000000-0000-4000-8000-000000000001'
    ) IS DISTINCT FROM FALSE THEN
        RAISE EXCEPTION 'RPC disclosed another account''s private membership';
    END IF;
END;
$$;
RESET ROLE;
SET LOCAL ROLE anon;
DO $$
BEGIN
    PERFORM public.is_active_circle_member(
        '30000000-0000-4000-8000-000000000003', '10000000-0000-4000-8000-000000000001'
    );
    RAISE EXCEPTION 'Anonymous role could call the membership RPC';
EXCEPTION WHEN insufficient_privilege THEN NULL;
END;
$$;

ROLLBACK;
