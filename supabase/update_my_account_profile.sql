-- Atomically updates the authenticated user's username/display_name across both
-- auth.users metadata and public.users, enforcing case-insensitive uniqueness on
-- username so login via email_for_username never diverges.
-- Email changes are intentionally NOT handled here and must go through
-- Supabase Auth (PUT /auth/v1/user) with current-password re-authentication and
-- email verification.
-- Run in: Supabase Dashboard -> SQL Editor.

drop function if exists public.update_my_account_profile(text, text);

-- Prevent race conditions on concurrent case-insensitive username changes
create unique index if not exists idx_users_username_lower
    on public.users (lower(username))
    where username is not null;

create or replace function public.update_my_account_profile(
    p_new_username text
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_username text := nullif(trim(p_new_username), '');
begin
    if v_uid is null then
        raise exception 'Not authenticated';
    end if;

    if v_username is null then
        raise exception 'invalid_username';
    end if;

    if exists (
        select 1 from public.users
        where lower(username) = lower(v_username) and id <> v_uid
    ) then
        raise exception 'username_exists';
    end if;

    update auth.users
    set raw_user_meta_data = coalesce(raw_user_meta_data, '{}'::jsonb)
            || jsonb_build_object('username', v_username, 'display_name', v_username),
        updated_at = now()
    where id = v_uid;

    if not found then
        raise exception 'User not found';
    end if;

    update public.users
    set username = v_username,
        display_name = v_username,
        updated_at = now()
    where id = v_uid;

    if not found then
        raise exception 'User profile not found';
    end if;
exception
    when unique_violation then
        raise exception 'username_exists';
end;
$$;

revoke all on function public.update_my_account_profile(text) from public;
grant execute on function public.update_my_account_profile(text) to authenticated;

notify pgrst, 'reload schema';
