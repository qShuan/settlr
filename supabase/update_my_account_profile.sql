-- Atomically updates the authenticated user's username/display_name and/or email
-- across both auth.users (login + metadata + identities) and public.users
-- within a single transaction, enforcing case-insensitive uniqueness on both
-- email and username so login via email_for_username never diverges.
-- Run in: Supabase Dashboard -> SQL Editor.

create or replace function public.update_my_account_profile(
    p_new_username text default null,
    p_new_email text default null
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_username text := nullif(trim(p_new_username), '');
    v_email text := nullif(lower(trim(p_new_email)), '');
begin
    if v_uid is null then
        raise exception 'Not authenticated';
    end if;

    if p_new_username is not null and v_username is null then
        raise exception 'invalid_username';
    end if;

    if v_username is not null then
        if exists (
            select 1 from public.users
            where lower(username) = lower(v_username) and id <> v_uid
        ) then
            raise exception 'username_exists';
        end if;
    end if;

    if p_new_email is not null then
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
    end if;

    if v_email is not null then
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
    end if;

    if v_username is not null then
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
    end if;
end;
$$;

revoke all on function public.update_my_account_profile(text, text) from public;
grant execute on function public.update_my_account_profile(text, text) to authenticated;

notify pgrst, 'reload schema';
