-- Allows an authenticated user to change their own login & profile email
-- without triggering Supabase's built-in SMTP confirmation rate limit.
-- Updates both auth.users (and auth.identities) so login works immediately
-- with the new email, and public.users so profile/search displays stay in sync.
-- Run in: Supabase Dashboard -> SQL Editor.

create or replace function public.change_my_email(new_email text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_email text := lower(trim(new_email));
begin
    if v_uid is null then
        raise exception 'Not authenticated';
    end if;

    if v_email is null or v_email !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then
        raise exception 'invalid_email';
    end if;

    if exists (
        select 1 from auth.users
        where lower(email) = v_email and id <> v_uid
    ) or exists (
        select 1 from public.users
        where lower(email) = v_email and id <> v_uid
    ) then
        raise exception 'email_exists';
    end if;

    update auth.users
    set email = v_email,
        email_confirmed_at = coalesce(email_confirmed_at, now()),
        updated_at = now()
    where id = v_uid;

    if not found then
        raise exception 'User not found';
    end if;

    update auth.identities
    set identity_data = jsonb_set(identity_data, '{email}', to_jsonb(v_email), true),
        updated_at = now()
    where user_id = v_uid
      and provider = 'email';

    update public.users
    set email = v_email,
        updated_at = now()
    where id = v_uid;
end;
$$;

revoke all on function public.change_my_email(text) from public;
grant execute on function public.change_my_email(text) to authenticated;

notify pgrst, 'reload schema';
