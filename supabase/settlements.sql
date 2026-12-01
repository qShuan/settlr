-- ==============================================================================
-- Settlements schema, RLS policies, and RPC functions.
-- Two-sided debt settlement between group members:
-- - The debtor records a payment (cash, transfer, BLIK) -> always 'pending'
-- - Only the recipient (creditor) can approve ('settled') or reject (delete) it
-- - Rows that are already 'settled' cannot be changed or deleted by clients
-- The app writes only through the RPC functions below; the RLS policies are a
-- second line of defense for direct REST calls on rest/v1/settlements.
-- Requires public.is_member_of_group (join_group.sql) and
-- public.is_user_in_group (advanced_split_rules.sql).
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 1. Table structure: create table if not already present
create table if not exists public.settlements (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups(id) on delete cascade,
  from_user_id uuid not null references public.users(id) on delete cascade,
  to_user_id uuid not null references public.users(id) on delete cascade,
  amount numeric not null check (amount > 0 and round(amount, 2) = amount),
  currency character varying not null default 'PLN',
  status character varying not null default 'pending',
  note character varying not null default '',
  created_at timestamptz not null default now(),
  settled_at timestamptz,
  check (from_user_id <> to_user_id)
);

-- Ensure status column exists if the table already existed without it
alter table public.settlements
  add column if not exists status character varying not null default 'pending';

-- New rows are pending unless the recipient approves them
alter table public.settlements
  alter column status set default 'pending';

-- Allowed status values (fails if existing rows contain other values: fix them first)
do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'settlements_status_check'
      and conrelid = 'public.settlements'::regclass
  ) then
    alter table public.settlements
      add constraint settlements_status_check
      check (status in ('pending', 'settled'));
  end if;
end $$;

-- Ensure cascade delete foreign keys
alter table public.settlements
  drop constraint if exists settlements_group_id_fkey,
  add constraint settlements_group_id_fkey
    foreign key (group_id) references public.groups(id) on delete cascade;

alter table public.settlements
  drop constraint if exists settlements_from_user_id_fkey,
  add constraint settlements_from_user_id_fkey
    foreign key (from_user_id) references public.users(id) on delete cascade;

alter table public.settlements
  drop constraint if exists settlements_to_user_id_fkey,
  add constraint settlements_to_user_id_fkey
    foreign key (to_user_id) references public.users(id) on delete cascade;

-- 2. Indexes for fast filtering
create index if not exists idx_settlements_group_id on public.settlements(group_id);
create index if not exists idx_settlements_users on public.settlements(from_user_id, to_user_id);
create index if not exists idx_settlements_status on public.settlements(status);

-- 3. Privileges: anonymous users get nothing, authenticated users may update only
--    the approval columns (amount, users, group, currency cannot be changed).
revoke all on public.settlements from anon;
revoke update on public.settlements from authenticated;
grant select, insert, delete on public.settlements to authenticated;
grant update (status, settled_at) on public.settlements to authenticated;

-- 4. Row Level Security policies
alter table public.settlements enable row level security;

-- Older policies created by hand in the Dashboard. Permissive policies are OR-ed,
-- so leaving them would bypass the restrictions defined below.
drop policy if exists "settlements_select" on public.settlements;
drop policy if exists "settlements_insert" on public.settlements;
drop policy if exists "settlements_update" on public.settlements;
drop policy if exists "settlements_delete" on public.settlements;

-- SELECT: Group members can view all settlements within groups they belong to
drop policy if exists "Group members can view settlements" on public.settlements;
create policy "Group members can view settlements"
on public.settlements
for select
to authenticated
using (
  public.is_member_of_group(group_id)
);

-- INSERT: Only the debtor (from_user_id = auth.uid()) can record a payment, only as
-- 'pending', only to a fellow group member, with a positive amount and in the group's
-- currency (balances add settlement amounts without converting currencies).
drop policy if exists "Debtor can create settlement" on public.settlements;
create policy "Debtor can create settlement"
on public.settlements
for insert
to authenticated
with check (
  from_user_id = auth.uid()
  and from_user_id <> to_user_id
  and public.is_member_of_group(group_id)
  and public.is_user_in_group(group_id, to_user_id)
  and amount > 0
  and round(amount, 2) = amount
  and status = 'pending'
  and settled_at is null
  and exists (
    select 1 from public.groups g
    where g.id = group_id
      and upper(g.currency) = upper(settlements.currency)
  )
);

-- UPDATE: Only the recipient (to_user_id = auth.uid()) can approve a pending settlement,
-- setting status = 'settled' and recording settled_at.
drop policy if exists "Recipient can approve pending settlement" on public.settlements;
create policy "Recipient can approve pending settlement"
on public.settlements
for update
to authenticated
using (
  to_user_id = auth.uid()
  and status = 'pending'
)
with check (
  to_user_id = auth.uid()
  and status = 'settled'
  and settled_at is not null
);

-- DELETE: Only the recipient can reject (delete) a pending settlement.
drop policy if exists "Recipient or debtor can reject pending settlement" on public.settlements;
drop policy if exists "Recipient can reject pending settlement" on public.settlements;
create policy "Recipient can reject pending settlement"
on public.settlements
for delete
to authenticated
using (
  to_user_id = auth.uid()
  and status = 'pending'
);

-- 5. RPC Functions for safe and explicit settlement operations

-- The earlier version accepted p_is_settled, which let the debtor skip approval.
drop function if exists public.record_settlement(uuid, uuid, numeric, text, text, boolean);

-- Record settlement RPC: the debtor (auth.uid()) records a payment, always 'pending'.
-- Unlike create_expense, the 'viewer' role is deliberately allowed here: a member who was
-- switched to viewer can still have debts from earlier expenses and must be able to pay them.
-- The payment only changes balances once the recipient approves it.
create or replace function public.record_settlement(
  p_group_id uuid,
  p_to_user_id uuid,
  p_amount numeric,
  p_currency text default 'PLN',
  p_note text default null
)
returns public.settlements
language plpgsql
security definer
set search_path = public
as $$
declare
  v_user_id uuid := auth.uid();
  v_group_currency text;
  v_row public.settlements;
begin
  if v_user_id is null then
    raise exception 'Użytkownik nie jest uwierzytelniony';
  end if;

  if p_to_user_id is null or v_user_id = p_to_user_id then
    raise exception 'Nie można rozliczyć długu ze samym sobą';
  end if;

  if p_amount is null or p_amount <= 0 or round(p_amount, 2) <> p_amount then
    raise exception 'Nieprawidłowa kwota rozliczenia: %', p_amount;
  end if;

  if not public.is_user_in_group(p_group_id, v_user_id) then
    raise exception 'Nie jesteś członkiem tej grupy';
  end if;

  if not public.is_user_in_group(p_group_id, p_to_user_id) then
    raise exception 'Odbiorca nie jest członkiem tej grupy';
  end if;

  -- A settlement is always in the currency of its group
  select g.currency into v_group_currency from public.groups g where g.id = p_group_id;
  if p_currency is not null and upper(trim(p_currency)) <> upper(v_group_currency) then
    raise exception 'Waluta rozliczenia (%) różni się od waluty grupy (%)', p_currency, v_group_currency;
  end if;

  insert into public.settlements (
    group_id, from_user_id, to_user_id, amount, currency, status, note, settled_at
  )
  values (
    p_group_id, v_user_id, p_to_user_id, p_amount, v_group_currency, 'pending',
    coalesce(trim(p_note), ''), null
  )
  returning * into v_row;

  return v_row;
end;
$$;

-- Record settlements RPC: one payment split across several groups, all-or-nothing.
-- p_items: [{"group_id": uuid, "amount": numeric}, ...]. The whole call runs in one
-- transaction, so any invalid item rolls back every row created before it.
create or replace function public.record_settlements(
  p_to_user_id uuid,
  p_items jsonb,
  p_note text default null
)
returns setof public.settlements
language plpgsql
security definer
set search_path = public
as $$
declare
  v_item record;
begin
  if p_items is null or jsonb_typeof(p_items) <> 'array' or jsonb_array_length(p_items) = 0 then
    raise exception 'Lista rozliczeń jest pusta';
  end if;

  if exists (
    select 1 from jsonb_to_recordset(p_items) as i(group_id uuid, amount numeric)
    where i.group_id is null
  ) then
    raise exception 'Każde rozliczenie musi wskazywać grupę';
  end if;

  if (select count(*) from jsonb_to_recordset(p_items) as i(group_id uuid))
     <> (select count(distinct i.group_id) from jsonb_to_recordset(p_items) as i(group_id uuid)) then
    raise exception 'Ta sama grupa występuje w rozliczeniu więcej niż raz';
  end if;

  for v_item in
    select i.group_id, i.amount from jsonb_to_recordset(p_items) as i(group_id uuid, amount numeric)
  loop
    -- record_settlement validates membership and amount; currency comes from the group
    return next public.record_settlement(v_item.group_id, p_to_user_id, v_item.amount, null, p_note);
  end loop;
end;
$$;

-- Approve settlement RPC: recipient confirms receipt of a pending payment
create or replace function public.approve_settlement(
  p_settlement_id uuid
)
returns public.settlements
language plpgsql
security definer
set search_path = public
as $$
declare
  v_user_id uuid := auth.uid();
  v_row public.settlements;
begin
  if v_user_id is null then
    raise exception 'Użytkownik nie jest uwierzytelniony';
  end if;

  select * into v_row from public.settlements where id = p_settlement_id for update;
  if not found then
    raise exception 'Rozliczenie nie istnieje';
  end if;

  if v_row.to_user_id <> v_user_id then
    raise exception 'Tylko odbiorca może zatwierdzić to rozliczenie';
  end if;

  if v_row.status <> 'pending' then
    raise exception 'To rozliczenie zostało już przetworzone';
  end if;

  update public.settlements
  set status = 'settled',
      settled_at = now()
  where id = p_settlement_id
  returning * into v_row;

  return v_row;
end;
$$;

-- Reject settlement RPC: deletes a pending settlement. The recipient rejects it; the debtor
-- who recorded it can withdraw it (e.g. a wrong amount) instead of waiting for a rejection.
create or replace function public.reject_settlement(
  p_settlement_id uuid
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_user_id uuid := auth.uid();
  v_row public.settlements;
begin
  if v_user_id is null then
    raise exception 'Użytkownik nie jest uwierzytelniony';
  end if;

  select * into v_row from public.settlements where id = p_settlement_id for update;
  if not found then
    raise exception 'Rozliczenie nie istnieje';
  end if;

  if v_user_id <> v_row.to_user_id and v_user_id <> v_row.from_user_id then
    raise exception 'Tylko odbiorca może odrzucić, a nadawca wycofać to rozliczenie';
  end if;

  if v_row.status <> 'pending' then
    raise exception 'Można odrzucić lub wycofać tylko oczekujące rozliczenie';
  end if;

  delete from public.settlements where id = p_settlement_id;
  return true;
end;
$$;

revoke execute on function public.record_settlement(uuid, uuid, numeric, text, text) from public, anon;
grant execute on function public.record_settlement(uuid, uuid, numeric, text, text) to authenticated;

revoke execute on function public.record_settlements(uuid, jsonb, text) from public, anon;
grant execute on function public.record_settlements(uuid, jsonb, text) to authenticated;

revoke execute on function public.approve_settlement(uuid) from public, anon;
grant execute on function public.approve_settlement(uuid) to authenticated;

revoke execute on function public.reject_settlement(uuid) from public, anon;
grant execute on function public.reject_settlement(uuid) to authenticated;

-- 6. Let PostgREST pick up schema and function changes immediately
notify pgrst, 'reload schema';
