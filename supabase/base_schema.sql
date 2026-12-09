-- ==============================================================================
-- Base schema: the core tables (users, groups, group_members, expenses,
-- expense_splits) and the Row Level Security policies that the other scripts in
-- this folder do not create.
-- Run this FIRST on a fresh Supabase project, then the remaining scripts in the
-- order listed in README.md (Backend setup). Every later script only adds to
-- these tables (columns, constraints, policies, functions, triggers).
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 1. Public profile of every auth account. Rows are created by the
--    public.handle_new_user() trigger (supabase/google_oauth_user_trigger.sql).
create table if not exists public.users (
  id uuid primary key references auth.users(id) on delete cascade,
  email character varying not null unique,
  username character varying not null unique,
  display_name character varying not null,
  avatar_url text,
  deleted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- Usernames are unique regardless of letter case (used by handle_new_user and
-- update_my_account_profile)
create unique index if not exists idx_users_username_lower
  on public.users (lower(username))
  where username is not null;

-- 2. Groups. invite_code is filled in by a trigger from supabase/join_group_by_code.sql
create table if not exists public.groups (
  id uuid primary key default gen_random_uuid(),
  name character varying not null,
  description character varying not null default '',
  currency character varying not null default 'PLN',
  created_by uuid not null default auth.uid() references public.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  invite_code text,
  invite_code_updated_at timestamptz default now(),
  simplify_debts boolean not null default false
);

-- 3. Group membership. role is 'owner', 'member' or 'viewer'.
--    The creator is added as 'owner' by a trigger from supabase/join_group.sql.
create table if not exists public.group_members (
  group_id uuid not null references public.groups(id) on delete cascade,
  user_id uuid not null references public.users(id) on delete cascade,
  role character varying not null default 'member',
  joined_at timestamptz default now(),
  primary key (group_id, user_id)
);

create index if not exists idx_group_members_user_id on public.group_members (user_id);

-- 4. Expenses. Written only through the create_expense / update_expense RPCs.
create table if not exists public.expenses (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups(id) on delete cascade,
  paid_by uuid not null references public.users(id),
  created_by uuid not null references public.users(id),
  title character varying not null,
  description character varying not null default '',
  amount numeric not null,
  currency character varying not null,
  split_method character varying not null,
  category text not null default 'Inne',
  items jsonb,
  expense_date date not null default current_date,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_expenses_group_id on public.expenses (group_id);

-- 5. Each participant's part of an expense
create table if not exists public.expense_splits (
  expense_id uuid not null references public.expenses(id) on delete cascade,
  user_id uuid not null references public.users(id),
  share_amount numeric not null,
  share_percent numeric,
  share_weight numeric,
  share_adjustment numeric,
  primary key (expense_id, user_id)
);

create index if not exists idx_expense_splits_user_id on public.expense_splits (user_id);

-- 6. Row Level Security. Policies for expenses, expense_splits and group_members
--    are created by supabase/expenses.sql and supabase/join_group.sql.
alter table public.users enable row level security;
alter table public.groups enable row level security;
alter table public.group_members enable row level security;
alter table public.expenses enable row level security;
alter table public.expense_splits enable row level security;

-- Anonymous (not logged in) clients get no direct access to these tables
revoke all on public.users, public.groups, public.group_members,
  public.expenses, public.expense_splits from anon;

-- Users: a user sees their own profile and the profiles of people they share a group with.
-- Names of former members are resolved by the get_users_by_ids RPC instead.
drop policy if exists "Users can view own and fellow member profiles" on public.users;
create policy "Users can view own and fellow member profiles"
on public.users
for select
to authenticated
using (
  id = auth.uid()
  or exists (
    select 1
    from public.group_members gm_self
    join public.group_members gm_other on gm_other.group_id = gm_self.group_id
    where gm_self.user_id = auth.uid()
      and gm_other.user_id = users.id
  )
);

-- Groups: visible to the creator and to members
drop policy if exists "Group members can view groups" on public.groups;
create policy "Group members can view groups"
on public.groups
for select
to authenticated
using (
  created_by = auth.uid()
  or exists (
    select 1 from public.group_members gm
    where gm.group_id = groups.id
      and gm.user_id = auth.uid()
  )
);

-- Groups: anyone logged in can create a group, always as its creator
drop policy if exists "Users can create groups" on public.groups;
create policy "Users can create groups"
on public.groups
for insert
to authenticated
with check (created_by = auth.uid());

-- Groups: only the creator or an owner can delete a group (the app normally uses
-- the delete_group RPC from supabase/delete_group.sql). The UPDATE policy is in
-- supabase/simplify_debts.sql.
drop policy if exists "Group owners can delete groups" on public.groups;
create policy "Group owners can delete groups"
on public.groups
for delete
to authenticated
using (
  created_by = auth.uid()
  or exists (
    select 1 from public.group_members gm
    where gm.group_id = groups.id
      and gm.user_id = auth.uid()
      and lower(coalesce(gm.role, 'member')) = 'owner'
  )
);

-- 7. Let PostgREST pick up the new tables immediately
notify pgrst, 'reload schema';
