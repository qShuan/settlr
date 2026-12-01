-- RPC: Wyszukiwanie użytkowników oraz zarządzanie członkami grupy z pominięciem blokad RLS
-- Uruchamiane z uprawnieniami definer, z weryfikacją auth.uid() oraz uprawnień w grupie.
-- Wymaga kolumny public.users.deleted_at z supabase/delete_my_account.sql (uruchom go najpierw).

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
    v_escaped text := replace(replace(replace(v_clean, '\', '\\'), '%', '\%'), '_', '\_');
    v_limit int := greatest(1, least(coalesce(p_limit, 10), 20));
begin
    if v_user_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    if length(v_clean) < 2 then
        return;
    end if;

    return query
    select
        u.id::text,
        u.username::text,
        -- Only return email on exact case-insensitive email match (or for caller's own row) to prevent PII harvesting
        case
            when u.id = v_user_id or lower(coalesce(u.email, '')) = lower(v_clean) then u.email::text
            else null::text
        end as email,
        u.display_name::text
    from public.users u
    where u.deleted_at is null
      and (
          u.username ilike ('%' || v_escaped || '%') escape '\'
          or u.display_name ilike ('%' || v_escaped || '%') escape '\'
          or lower(coalesce(u.email, '')) = lower(v_clean)
      )
    order by
        case
            when lower(coalesce(u.email, '')) = lower(v_clean) then 0
            when lower(coalesce(u.username, '')) = lower(v_clean) then 1
            when lower(coalesce(u.display_name, '')) = lower(v_clean) then 2
            else 3
        end,
        u.username asc nulls last
    limit v_limit;
end;
$$;

revoke all on function public.search_users(text, int) from public, anon;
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

    if v_role not in ('owner', 'member', 'viewer') then
        v_role := 'member';
    end if;

    -- Only group creator/owner or full member (not viewer) can add participants;
    -- only an owner can add someone directly with the 'owner' role.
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
                    and (
                        (v_role = 'owner' and lower(coalesce(gm.role, 'member')) = 'owner')
                        or (v_role <> 'owner' and lower(coalesce(gm.role, 'member')) in ('owner', 'member'))
                    )
              )
          )
    ) into v_is_allowed;

    if not v_is_allowed then
        raise exception 'Brak uprawnień (rola obserwatora nie pozwala dodawać uczestników).';
    end if;

    if not exists (select 1 from public.users u where u.id = p_user_id and u.deleted_at is null) then
        raise exception 'Ten użytkownik nie istnieje lub usunął konto.';
    end if;

    insert into public.group_members (group_id, user_id, role)
    values (p_group_id, p_user_id, v_role)
    on conflict (group_id, user_id) do nothing;
end;
$$;

revoke all on function public.add_group_member(uuid, uuid, text) from public, anon;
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

    if v_role not in ('owner', 'member', 'viewer') then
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

    -- Prevent demoting the original group creator
    if exists (
        select 1 from public.groups g
        where g.id = p_group_id
          and g.created_by = p_user_id
    ) and v_role <> 'owner' then
        raise exception 'Nie można odebrać roli właściciela twórcy grupy.';
    end if;

    update public.group_members
    set role = v_role
    where group_id = p_group_id
      and user_id = p_user_id;
end;
$$;

revoke all on function public.update_group_member_role(uuid, uuid, text) from public, anon;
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
    select
        u.id::text,
        u.username::text,
        -- Do not expose other users' email addresses via bulk ID lookup
        case
            when u.id = v_user_id then u.email::text
            else null::text
        end as email,
        u.display_name::text
    from public.users u
    where u.id::text = any(p_user_ids)
      and (
          u.id = v_user_id
          or exists (
              select 1
              from public.group_members gm_self
              join public.group_members gm_other on gm_self.group_id = gm_other.group_id
              where gm_self.user_id = v_user_id
                and gm_other.user_id = u.id
          )
          -- Former members (and deleted accounts) still appear in the history of the
          -- caller's groups, so their names must resolve there too
          or exists (
              select 1
              from public.group_members gm_self
              join public.expenses e on e.group_id = gm_self.group_id
              where gm_self.user_id = v_user_id
                and (
                    e.paid_by = u.id
                    or exists (select 1 from public.expense_splits es where es.expense_id = e.id and es.user_id = u.id)
                    or exists (select 1 from public.expense_payers ep where ep.expense_id = e.id and ep.user_id = u.id)
                )
          )
          or exists (
              select 1
              from public.group_members gm_self
              join public.settlements s on s.group_id = gm_self.group_id
              where gm_self.user_id = v_user_id
                and (s.from_user_id = u.id or s.to_user_id = u.id)
          )
      );
end;
$$;

revoke all on function public.get_users_by_ids(text[]) from public, anon;
grant execute on function public.get_users_by_ids(text[]) to authenticated;

notify pgrst, 'reload schema';
