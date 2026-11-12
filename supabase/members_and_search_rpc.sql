-- RPC: Wyszukiwanie użytkowników oraz zarządzanie członkami grupy z pominięciem blokad RLS
-- Uruchamiane z uprawnieniami definer, z weryfikacją auth.uid() oraz uprawnień w grupie.

-- 1. Wyszukiwanie użytkowników w public.users (naprawia pustą listę wyników przy włączonym RLS na users)
drop function if exists public.search_users(text, int);

create or replace function public.search_users(p_query text, p_limit int default 10)
returns table (
    id text,
    username text,
    email text,
    display_name text
)
language plpgsql
security definer
set search_path = public
as $$
declare
    v_user_id uuid := auth.uid();
    v_clean text := trim(coalesce(p_query, ''));
    v_limit int := greatest(1, least(coalesce(p_limit, 10), 50));
begin
    if v_user_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    if v_clean = '' then
        return;
    end if;

    return query
    select u.id::text, u.username::text, u.email::text, u.display_name::text
    from public.users u
    where u.username ilike ('%' || v_clean || '%')
       or u.email ilike ('%' || v_clean || '%')
       or u.display_name ilike ('%' || v_clean || '%')
    order by
        case
            when lower(coalesce(u.username, '')) = lower(v_clean) then 0
            when lower(coalesce(u.display_name, '')) = lower(v_clean) then 1
            else 2
        end,
        u.username asc nulls last
    limit v_limit;
end;
$$;

revoke all on function public.search_users(text, int) from public;
grant execute on function public.search_users(text, int) to authenticated;

-- 2. Dodawanie istniejącego użytkownika do grupy przez członka/właściciela grupy
create or replace function public.add_group_member(
    p_group_id uuid,
    p_user_id uuid,
    p_role text default 'member'
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    v_caller_id uuid := auth.uid();
    v_role text := lower(trim(coalesce(p_role, 'member')));
    v_is_allowed boolean;
begin
    if v_caller_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    if v_role not in ('member', 'viewer') then
        v_role := 'member';
    end if;

    select exists (
        select 1
        from public.groups g
        where g.id = p_group_id
          and (
              g.created_by = v_caller_id
              or exists (
                  select 1
                  from public.group_members gm
                  where gm.group_id = p_group_id
                    and gm.user_id = v_caller_id
              )
          )
    ) into v_is_allowed;

    if not v_is_allowed then
        raise exception 'Brak uprawnień do dodawania uczestników do tej grupy.';
    end if;

    insert into public.group_members (group_id, user_id, role)
    values (p_group_id, p_user_id, v_role)
    on conflict (group_id, user_id) do nothing;
end;
$$;

revoke all on function public.add_group_member(uuid, uuid, text) from public;
grant execute on function public.add_group_member(uuid, uuid, text) to authenticated;

-- 3. Zmiana roli uczestnika w grupie przez właściciela/administratora grupy
create or replace function public.update_group_member_role(
    p_group_id uuid,
    p_user_id uuid,
    p_role text
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    v_caller_id uuid := auth.uid();
    v_role text := lower(trim(coalesce(p_role, '')));
    v_is_owner boolean;
begin
    if v_caller_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    if v_role not in ('member', 'viewer') then
        raise exception 'Nieprawidłowa rola uczestnika.';
    end if;

    select exists (
        select 1
        from public.groups g
        where g.id = p_group_id
          and (
              g.created_by = v_caller_id
              or exists (
                  select 1
                  from public.group_members gm
                  where gm.group_id = p_group_id
                    and gm.user_id = v_caller_id
                    and gm.role = 'owner'
              )
          )
    ) into v_is_owner;

    if not v_is_owner then
        raise exception 'Tylko administrator grupy może zmieniać role uczestników.';
    end if;

    update public.group_members
    set role = v_role
    where group_id = p_group_id
      and user_id = p_user_id
      and role <> 'owner';
end;
$$;

revoke all on function public.update_group_member_role(uuid, uuid, text) from public;
grant execute on function public.update_group_member_role(uuid, uuid, text) to authenticated;



-- 4. Pobieranie profili użytkowników po liście ID (omija RLS na public.users)
drop function if exists public.get_users_by_ids(text[]);

create or replace function public.get_users_by_ids(p_user_ids text[])
returns table (
    id text,
    username text,
    email text,
    display_name text
)
language plpgsql
security definer
set search_path = public
as $$
declare
    v_user_id uuid := auth.uid();
begin
    if v_user_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    if p_user_ids is null or array_length(p_user_ids, 1) is null then
        return;
    end if;

    return query
    select u.id::text, u.username::text, u.email::text, u.display_name::text
    from public.users u
    where u.id::text = any(p_user_ids);
end;
$$;

revoke all on function public.get_users_by_ids(text[]) from public;
grant execute on function public.get_users_by_ids(text[]) to authenticated;
