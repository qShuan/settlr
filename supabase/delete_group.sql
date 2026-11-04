-- 1. Klucz obcy group_members -> groups z kaskadowym usuwaniem (ON DELETE CASCADE).
--    usunięcie grupy automatycznie usuwa powiązanych członków
alter table public.group_members
  drop constraint if exists group_members_group_id_fkey,
  add constraint group_members_group_id_fkey
    foreign key (group_id) references public.groups(id) on delete cascade;

-- 2. Funkcja RPC security definer do bezpiecznego usuwania grupy przez właściciela / twórcę:
create or replace function public.delete_group(p_group_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  -- uprawnienia: użytkownik musi być właścicielem grupy lub jej twórcą
  if not exists (
    select 1 from public.group_members
    where group_id = p_group_id
      and user_id = auth.uid()
      and role = 'owner'
  ) and not exists (
    select 1 from public.groups
    where id = p_group_id
      and created_by = auth.uid()
  ) then
    raise exception 'Brak uprawnień do usunięcia grupy (musisz być jej właścicielem)';
  end if;

  -- Usuń członków (na wypadek, gdyby klucz nie miał CASCADE) oraz samą grupę
  delete from public.group_members where group_id = p_group_id;
  delete from public.groups where id = p_group_id;
end;
$$;

revoke execute on function public.delete_group(uuid) from public;
grant execute on function public.delete_group(uuid) to authenticated;
