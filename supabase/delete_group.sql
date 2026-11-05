-- 1. Foreign key group_members -> groups with cascading delete (ON DELETE CASCADE).
--    Deleting a group automatically removes associated members.
alter table public.group_members
  drop constraint if exists group_members_group_id_fkey,
  add constraint group_members_group_id_fkey
    foreign key (group_id) references public.groups(id) on delete cascade;

-- 2. Security definer RPC function to safely delete a group by its owner/creator:
create or replace function public.delete_group(p_group_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  -- Permissions check: the user must be the group owner or creator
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

  -- Delete members (in case the foreign key lacked CASCADE) and the group itself
  delete from public.group_members where group_id = p_group_id;
  delete from public.groups where id = p_group_id;
end;
$$;

revoke execute on function public.delete_group(uuid) from public;
grant execute on function public.delete_group(uuid) to authenticated;
