-- ==============================================================================
-- Updates public.handle_new_user() trigger so OAuth sign-ins (e.g. Google) that
-- send full_name/name instead of username never fail on public.users_username_key.
-- ==============================================================================

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    v_base_username text;
    v_username text;
    v_display_name text;
    v_suffix text;
begin
    v_display_name := coalesce(
        nullif(btrim(new.raw_user_meta_data->>'display_name'), ''),
        nullif(btrim(new.raw_user_meta_data->>'full_name'), ''),
        nullif(btrim(new.raw_user_meta_data->>'name'), ''),
        nullif(btrim(new.raw_user_meta_data->>'username'), ''),
        nullif(btrim(split_part(coalesce(new.email, ''), '@', 1)), ''),
        'Użytkownik'
    );

    v_base_username := coalesce(
        nullif(btrim(new.raw_user_meta_data->>'username'), ''),
        nullif(btrim(split_part(coalesce(new.email, ''), '@', 1)), ''),
        'user'
    );

    v_username := v_base_username;
    if exists (select 1 from public.users u where u.username = v_username) then
        v_suffix := left(replace(new.id::text, '-', ''), 6);
        v_username := v_base_username || '_' || v_suffix;
    end if;

    insert into public.users (id, email, username, display_name)
    values (
        new.id,
        lower(new.email),
        v_username,
        v_display_name
    )
    on conflict (id) do nothing;

    return new;
end;
$$;
