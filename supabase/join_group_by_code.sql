-- RPC: Dołączanie do grupy za pomocą krótkiego 8-znakowego kodu (lub pełnego UUID)
-- Uruchamiane z uprawnieniami definer (omija RLS na `groups` przed dołączeniem),
-- weryfikuje `auth.uid()` oraz szuka grupy po prefiksie UUID.

create or replace function public.join_group_by_code(p_code text)
returns json
language plpgsql
security definer
set search_path = public
as $$
declare
    v_user_id uuid := auth.uid();
    v_clean text := lower(regexp_replace(coalesce(p_code, ''), '[^0-9a-fA-F]', '', 'g'));
    v_group record;
    v_already_member boolean;
begin
    if v_user_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    if length(v_clean) < 8 then
        raise exception 'Kod zaproszenia musi mieć co najmniej 8 znaków.';
    end if;

    select id, name
    into v_group
    from public.groups
    where replace(id::text, '-', '') like v_clean || '%'
    limit 1;

    if not found then
        raise exception 'Nie znaleziono grupy dla podanego kodu.';
    end if;

    select exists (
        select 1
        from public.group_members
        where group_id = v_group.id
          and user_id = v_user_id
    ) into v_already_member;

    if v_already_member then
        return json_build_object(
            'status', 'already_member',
            'group_id', v_group.id,
            'group_name', v_group.name
        );
    end if;

    insert into public.group_members (group_id, user_id, role)
    values (v_group.id, v_user_id, 'member')
    on conflict (group_id, user_id) do nothing;

    return json_build_object(
        'status', 'joined',
        'group_id', v_group.id,
        'group_name', v_group.name
    );
end;
$$;

revoke all on function public.join_group_by_code(text) from public;
grant execute on function public.join_group_by_code(text) to authenticated;

