-- ==============================================================================
-- Script fixing group joining, member visibility, and member removal
-- Run the following code in Supabase: Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 1. Helper function checking if user belongs to group
--    (security definer prevents infinite RLS recursion):
create or replace function public.is_member_of_group(p_group_id uuid)
returns boolean language sql security definer set search_path = 'public' stable as $$
  select exists (
    select 1 from public.group_members
    where group_id = p_group_id and user_id = auth.uid()
  ) or exists (
    select 1 from public.groups
    where id = p_group_id and created_by = auth.uid()
  );
$$;

-- 2. SELECT policy for group_members table:
--    Allows group members to view all other participants in that group
drop policy if exists "Group members can view all members" on public.group_members;
create policy "Group members can view all members"
on public.group_members
for select
to authenticated
using (
  public.is_member_of_group(group_id)
);

-- 3. INSERT policy for group_members table:
--    Allows any authenticated user to add themselves to a group (role 'member')
drop policy if exists "Users can join groups" on public.group_members;
create policy "Users can join groups"
on public.group_members
for insert
to authenticated
with check (
  auth.uid() = user_id
);

-- 4. Security definer RPC function to safely join a group via QR code or link:
create or replace function public.join_group(p_group_id uuid)
returns json language plpgsql security definer set search_path = 'public' as $$
declare
  v_user_id uuid;
  v_group record;
begin
  -- Retrieve authenticated user ID
  v_user_id := auth.uid();
  if v_user_id is null then
    raise exception 'Musisz być zalogowany, aby dołączyć do grupy';
  end if;

  -- Check if group exists
  select * into v_group from public.groups where id = p_group_id;
  if not found then
    raise exception 'Grupa nie istnieje lub została usunięta';
  end if;

  -- If user is already a member, return success (idempotent)
  if exists (
    select 1 from public.group_members
    where group_id = p_group_id and user_id = v_user_id
  ) then
    return json_build_object(
      'status', 'already_member',
      'group_id', p_group_id,
      'group_name', v_group.name
    );
  end if;

  -- Add user as regular group member
  insert into public.group_members (group_id, user_id, role, joined_at)
  values (p_group_id, v_user_id, 'member', now());

  return json_build_object(
    'status', 'joined',
    'group_id', p_group_id,
    'group_name', v_group.name
  );
end;
$$;

revoke execute on function public.join_group(uuid) from public;
grant execute on function public.join_group(uuid) to authenticated;

-- 5. DELETE policy for group_members table:
--    Allows a user to leave a group (auth.uid() = user_id)
--    AND allows group owner/creator to remove another member
drop policy if exists "Users can leave or owners can remove members" on public.group_members;
create policy "Users can leave or owners can remove members"
on public.group_members
for delete
to authenticated
using (
  auth.uid() = user_id
  or
  exists (
    select 1 from public.group_members gm
    where gm.group_id = public.group_members.group_id
      and gm.user_id = auth.uid()
      and gm.role = 'owner'
  )
  or
  exists (
    select 1 from public.groups g
    where g.id = public.group_members.group_id
      and g.created_by = auth.uid()
  )
);

-- 6. Security definer RPC function to safely remove / kick a member by group owner:
create or replace function public.remove_group_member(p_group_id uuid, p_user_id uuid)
returns json language plpgsql security definer set search_path = 'public' as $$
begin
  -- Check permissions: caller must be owner in group_members or creator in groups
  if not exists (
    select 1 from public.group_members
    where group_id = p_group_id and user_id = auth.uid() and role = 'owner'
  ) and not exists (
    select 1 from public.groups
    where id = p_group_id and created_by = auth.uid()
  ) then
    raise exception 'Tylko administrator grupy może usuwać członków';
  end if;

  -- Owner cannot remove themselves via this function (use leave group instead)
  if p_user_id = auth.uid() then
    raise exception 'Administrator nie może usunąć samego siebie z listy członków (użyj opuszczenia grupy)';
  end if;

  delete from public.group_members
  where group_id = p_group_id and user_id = p_user_id;

  return json_build_object(
    'status', 'removed',
    'group_id', p_group_id,
    'user_id', p_user_id
  );
end;
$$;

revoke execute on function public.remove_group_member(uuid, uuid) from public;
grant execute on function public.remove_group_member(uuid, uuid) to authenticated;
