-- ==============================================================================
-- Updates public.handle_new_user() trigger so OAuth sign-ins (e.g. Google) that
-- send full_name/name instead of username never fail on the username unique index.
--
-- * E-mail sign-up (username typed by the user in raw_user_meta_data.username):
--   the username is used as-is; if it is already taken (case-insensitive, matching
--   idx_users_username_lower) the sign-up fails with 'username_exists', so the app
--   can show "Ta nazwa użytkownika jest już zajęta".
-- * OAuth sign-up (no username in metadata): a username is derived from the e-mail
--   local part and suffixed until it is free. The generated username is written back
--   to auth.users.raw_user_meta_data.username so the app shows the same name as
--   everyone else sees in public.users.
-- ==============================================================================

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    v_requested_username text;
    v_base_username text;
    v_username text;
    v_display_name text;
    v_attempt int := 0;
begin
    v_requested_username := nullif(btrim(new.raw_user_meta_data->>'username'), '');

    v_display_name := coalesce(
        nullif(btrim(new.raw_user_meta_data->>'display_name'), ''),
        nullif(btrim(new.raw_user_meta_data->>'full_name'), ''),
        nullif(btrim(new.raw_user_meta_data->>'name'), ''),
        v_requested_username,
        nullif(btrim(split_part(coalesce(new.email, ''), '@', 1)), ''),
        'Użytkownik'
    );

    if v_requested_username is not null then
        -- Username chosen by the user: never rename it silently.
        if exists (
            select 1 from public.users u
            where lower(u.username) = lower(v_requested_username)
        ) then
            raise exception 'username_exists' using errcode = 'unique_violation';
        end if;

        insert into public.users (id, email, username, display_name)
        values (new.id, lower(new.email), v_requested_username, v_display_name)
        on conflict (id) do nothing;

        return new;
    end if;

    -- OAuth sign-up: generate a free username (case-insensitive, like idx_users_username_lower).
    v_base_username := coalesce(
        nullif(btrim(split_part(coalesce(new.email, ''), '@', 1)), ''),
        'user'
    );
    v_username := v_base_username;

    loop
        begin
            insert into public.users (id, email, username, display_name)
            values (new.id, lower(new.email), v_username, v_display_name)
            on conflict (id) do nothing;
            exit;
        exception when unique_violation then
            v_attempt := v_attempt + 1;
            if v_attempt > 10 then
                raise;
            end if;
            v_username := v_base_username || '_' || case
                when v_attempt = 1 then left(replace(new.id::text, '-', ''), 6)
                else left(md5(new.id::text || clock_timestamp()::text || random()::text), 6 + v_attempt)
            end;
        end;
    end loop;

    -- Keep auth metadata in sync with public.users so the app shows the same username.
    update auth.users
    set raw_user_meta_data = coalesce(raw_user_meta_data, '{}'::jsonb)
            || jsonb_build_object('username', v_username, 'display_name', v_display_name)
    where id = new.id;

    return new;
end;
$$;

revoke all on function public.handle_new_user() from public, anon, authenticated;

-- Run handle_new_user() for every new auth account. Created only when no trigger on
-- auth.users calls it yet, so re-running this script on an existing project (where the
-- trigger may have been added in the Dashboard under another name) never adds a second
-- one, which would make every sign-up fail with 'username_exists'.
do $$
begin
    if not exists (
        select 1
        from pg_trigger t
        where t.tgrelid = 'auth.users'::regclass
          and t.tgfoid = 'public.handle_new_user()'::regprocedure
          and not t.tgisinternal
    ) then
        create trigger on_auth_user_created
        after insert on auth.users
        for each row
        execute function public.handle_new_user();
    end if;
end $$;
