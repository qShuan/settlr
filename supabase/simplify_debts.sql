-- ==============================================================================
-- Simplify Debts setting per group (opt-in: default false for existing and new
-- groups so existing balances and ongoing settlements are not silently altered).
-- Also enforces an explicit owner-only UPDATE RLS policy on public.groups so
-- simplify_debts (and other group settings) cannot be changed by non-owners.
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 1. Add simplify_debts column with default false
alter table public.groups
  add column if not exists simplify_debts boolean not null default false;

-- Ensure default is false even if an earlier version of this script set default true
alter table public.groups
  alter column simplify_debts set default false;

-- 2. Security-definer helper checking if caller is group owner or creator
--    (avoids RLS recursion and matches UI canManageGroup / other owner RPCs).
create or replace function public.is_group_owner(p_group_id uuid)
returns boolean
language sql
security definer
set search_path = ''
stable
as $$
  select exists (
    select 1 from public.groups g
    where g.id = p_group_id
      and g.created_by = auth.uid()
  ) or exists (
    select 1 from public.group_members gm
    where gm.group_id = p_group_id
      and gm.user_id = auth.uid()
      and lower(coalesce(gm.role, 'member')) = 'owner'
  );
$$;

revoke execute on function public.is_group_owner(uuid) from public, anon;
grant execute on function public.is_group_owner(uuid) to authenticated;

-- 3. Explicit owner-only UPDATE policy on public.groups (replaces Dashboard-only policy)
alter table public.groups enable row level security;

drop policy if exists "groups_update" on public.groups;
drop policy if exists "Group owners can update group" on public.groups;
create policy "Group owners can update group"
on public.groups
for update
to authenticated
using (public.is_group_owner(id))
with check (public.is_group_owner(id));

-- 4. Let PostgREST pick up schema and policy changes immediately
notify pgrst, 'reload schema';
