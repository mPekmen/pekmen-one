BEGIN;

-- Existing policies pass auth.uid(). Direct RPC calls must obey the same boundary.
CREATE OR REPLACE FUNCTION public.is_active_circle_member(p_circle_id uuid, p_user_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT p_user_id = auth.uid() AND EXISTS (
        SELECT 1
        FROM public.social_circle_memberships AS membership
        JOIN public.social_circles AS circle ON circle.id = membership.circle_id
        WHERE membership.circle_id = p_circle_id
          AND membership.user_id = auth.uid()
          AND membership.left_at_ms IS NULL
          AND circle.deleted_at_ms IS NULL
    );
$$;

REVOKE ALL ON FUNCTION public.is_active_circle_member(uuid, uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.is_active_circle_member(uuid, uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.pekmen_enforce_membership_and_purge() FROM PUBLIC, anon, authenticated;

COMMIT;
