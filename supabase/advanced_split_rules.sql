-- ==============================================================================
-- Advanced split rules: several payers, equal split with corrections, itemized
-- receipts and a default split per group. Run AFTER supabase/expenses.sql.
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 0. Helper: is the user a member (or the creator) of the group?
create or replace function public.is_user_in_group(p_group_id uuid, p_user_id uuid)
returns boolean language sql security definer set search_path = '' stable as $$
  select exists (
    select 1 from public.group_members where group_id = p_group_id and user_id = p_user_id
  ) or exists (
    select 1 from public.groups where id = p_group_id and created_by = p_user_id
  );
$$;
revoke execute on function public.is_user_in_group(uuid, uuid) from public, anon;
grant execute on function public.is_user_in_group(uuid, uuid) to authenticated;

-- 1. Several payers per expense (expenses.paid_by stays the main payer)
create table if not exists public.expense_payers (
  expense_id uuid not null references public.expenses(id) on delete cascade,
  user_id uuid not null,
  amount numeric not null check (amount > 0),
  primary key (expense_id, user_id)
);

alter table public.expense_payers enable row level security;

drop policy if exists "Group members can view expense payers" on public.expense_payers;
create policy "Group members can view expense payers"
on public.expense_payers
for select
to authenticated
using (
  exists (
    select 1 from public.expenses e
    where e.id = expense_payers.expense_id
      and public.is_member_of_group(e.group_id)
  )
);

-- 2. Receipt items of itemized expenses and per-person corrections
alter table public.expenses
  add column if not exists items jsonb;

alter table public.expense_splits
  add column if not exists share_adjustment numeric;

-- Day the expense happened (can be earlier than created_at, e.g. added after a trip).
-- Existing rows get the day they were added.
alter table public.expenses
  add column if not exists expense_date date;
update public.expenses set expense_date = created_at::date where expense_date is null;
alter table public.expenses
  alter column expense_date set default current_date,
  alter column expense_date set not null;

-- 3. Default split per group
create table if not exists public.group_split_rules (
  group_id uuid primary key references public.groups(id) on delete cascade,
  split_method text not null check (split_method in ('equal', 'percent', 'shares')),
  shares jsonb not null default '{}'::jsonb check (jsonb_typeof(shares) = 'object'),
  updated_by uuid default auth.uid(),
  updated_at timestamptz not null default now()
);

alter table public.group_split_rules enable row level security;

drop policy if exists "Group members can view split rules" on public.group_split_rules;
create policy "Group members can view split rules"
on public.group_split_rules for select to authenticated
using (public.is_member_of_group(group_id));

drop policy if exists "Group members can create split rules" on public.group_split_rules;
create policy "Group members can create split rules"
on public.group_split_rules for insert to authenticated
with check (public.is_member_of_group(group_id));

drop policy if exists "Group members can update split rules" on public.group_split_rules;
create policy "Group members can update split rules"
on public.group_split_rules for update to authenticated
using (public.is_member_of_group(group_id))
with check (public.is_member_of_group(group_id));

-- 4. create_expense with payers, items and the expense date. Older signatures are dropped so
--    PostgREST does not see two overloads.
drop function if exists public.create_expense(uuid, text, numeric, text, uuid, text, jsonb, text, text);
drop function if exists public.create_expense(uuid, text, numeric, text, uuid, text, jsonb, text, text, jsonb, jsonb);

create or replace function public.create_expense(
  p_group_id uuid,
  p_title text,
  p_amount numeric,
  p_currency text,
  p_paid_by uuid,
  p_split_method text,
  p_splits jsonb,
  p_description text default '',
  p_category text default 'Inne',
  p_payers jsonb default null,
  p_items jsonb default null,
  p_expense_date date default null
)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  v_user_id uuid := auth.uid();
  v_expense_id uuid;
  v_count int;
  v_distinct int;
  v_sum numeric;
begin
  if v_user_id is null then
    raise exception 'Musisz być zalogowany, aby dodać wydatek';
  end if;

  if not public.is_member_of_group(p_group_id) then
    raise exception 'Nie jesteś członkiem tej grupy';
  end if;

  if exists (
    select 1 from public.group_members gm
    where gm.group_id = p_group_id
      and gm.user_id = v_user_id
      and lower(coalesce(gm.role, 'member')) = 'viewer'
  ) and not exists (
    select 1 from public.groups g
    where g.id = p_group_id and g.created_by = v_user_id
  ) then
    raise exception 'Rola obserwatora nie pozwala na dodawanie wydatków';
  end if;

  if coalesce(trim(p_title), '') = '' then
    raise exception 'Nazwa wydatku jest wymagana';
  end if;
  if char_length(trim(p_title)) > 100 then
    raise exception 'Nazwa wydatku może mieć maksymalnie 100 znaków';
  end if;

  if p_amount is null or p_amount <= 0 or round(p_amount, 2) <> p_amount then
    raise exception 'Kwota musi być większa od zera i mieć najwyżej 2 miejsca po przecinku';
  end if;

  -- One day of slack: the user's "today" can be ahead of the server's (UTC)
  if p_expense_date is not null and p_expense_date > current_date + 1 then
    raise exception 'Data wydatku nie może być z przyszłości';
  end if;

  if p_currency not in ('PLN', 'USD', 'EUR') then
    raise exception 'Nieobsługiwana waluta: %', p_currency;
  end if;

  if p_split_method not in ('equal', 'exact', 'percent', 'shares', 'adjustment', 'itemized') then
    raise exception 'Nieznany sposób podziału: %', p_split_method;
  end if;

  if not public.is_user_in_group(p_group_id, p_paid_by) then
    raise exception 'Płacący musi być członkiem grupy';
  end if;

  -- Splits: unique members, non-negative cents, summing to the amount
  if p_splits is null or jsonb_typeof(p_splits) <> 'array' or jsonb_array_length(p_splits) = 0 then
    raise exception 'Podział wydatku jest pusty';
  end if;

  select count(*), count(distinct s.user_id), sum(s.share_amount)
    into v_count, v_distinct, v_sum
  from jsonb_to_recordset(p_splits) as s(user_id uuid, share_amount numeric);

  if v_count <> v_distinct then
    raise exception 'Ta sama osoba występuje w podziale więcej niż raz';
  end if;

  if exists (
    select 1 from jsonb_to_recordset(p_splits) as s(user_id uuid, share_amount numeric)
    where s.user_id is null or s.share_amount is null or s.share_amount < 0
       or round(s.share_amount, 2) <> s.share_amount
  ) then
    raise exception 'Nieprawidłowa kwota w podziale wydatku';
  end if;

  if v_sum <> p_amount then
    raise exception 'Suma podziału (%) różni się od kwoty wydatku (%)', v_sum, p_amount;
  end if;

  if exists (
    select 1 from jsonb_to_recordset(p_splits) as s(user_id uuid)
    where not public.is_user_in_group(p_group_id, s.user_id)
  ) then
    raise exception 'Wszyscy uczestnicy podziału muszą być członkami grupy';
  end if;

  -- Payers (optional): unique members, positive cents, summing to the amount, including p_paid_by
  if p_payers is not null then
    if jsonb_typeof(p_payers) <> 'array' or jsonb_array_length(p_payers) = 0 then
      raise exception 'Lista płacących jest pusta';
    end if;

    select count(*), count(distinct p.user_id), sum(p.amount)
      into v_count, v_distinct, v_sum
    from jsonb_to_recordset(p_payers) as p(user_id uuid, amount numeric);

    if v_count <> v_distinct then
      raise exception 'Ta sama osoba występuje na liście płacących więcej niż raz';
    end if;

    if exists (
      select 1 from jsonb_to_recordset(p_payers) as p(user_id uuid, amount numeric)
      where p.user_id is null or p.amount is null or p.amount <= 0 or round(p.amount, 2) <> p.amount
         or not public.is_user_in_group(p_group_id, p.user_id)
    ) then
      raise exception 'Nieprawidłowa wpłata na liście płacących';
    end if;

    if v_sum <> p_amount then
      raise exception 'Suma wpłat (%) różni się od kwoty wydatku (%)', v_sum, p_amount;
    end if;

    if not exists (
      select 1 from jsonb_to_recordset(p_payers) as p(user_id uuid) where p.user_id = p_paid_by
    ) then
      raise exception 'Główny płacący musi być na liście płacących';
    end if;
  end if;

  -- Items (itemized split only): positive amounts summing to the amount, each with members
  if p_split_method = 'itemized' then
    if p_items is null or jsonb_typeof(p_items) <> 'array' or jsonb_array_length(p_items) = 0 then
      raise exception 'Podział na pozycje wymaga co najmniej jednej pozycji';
    end if;

    if exists (
      select 1 from jsonb_to_recordset(p_items) as i(amount numeric, user_ids jsonb)
      where i.amount is null or i.amount <= 0 or round(i.amount, 2) <> i.amount
         or i.user_ids is null or jsonb_typeof(i.user_ids) <> 'array' or jsonb_array_length(i.user_ids) = 0
    ) then
      raise exception 'Każda pozycja musi mieć kwotę i przypisane osoby';
    end if;

    select sum(i.amount) into v_sum from jsonb_to_recordset(p_items) as i(amount numeric);
    if v_sum <> p_amount then
      raise exception 'Suma pozycji (%) różni się od kwoty wydatku (%)', v_sum, p_amount;
    end if;
  elsif p_items is not null then
    raise exception 'Pozycje są dozwolone tylko przy podziale na pozycje';
  end if;

  insert into public.expenses (group_id, paid_by, created_by, title, description, amount, currency, split_method, category, items, expense_date)
  values (
    p_group_id, p_paid_by, v_user_id, trim(p_title), coalesce(trim(p_description), ''),
    p_amount, p_currency, p_split_method, coalesce(nullif(trim(p_category), ''), 'Inne'), p_items,
    coalesce(p_expense_date, current_date)
  )
  returning id into v_expense_id;

  insert into public.expense_splits (expense_id, user_id, share_amount, share_percent, share_weight, share_adjustment)
  select v_expense_id, s.user_id, s.share_amount, s.share_percent, s.share_weight, s.share_adjustment
  from jsonb_to_recordset(p_splits)
    as s(user_id uuid, share_amount numeric, share_percent numeric, share_weight numeric, share_adjustment numeric);

  if p_payers is not null then
    insert into public.expense_payers (expense_id, user_id, amount)
    select v_expense_id, p.user_id, p.amount
    from jsonb_to_recordset(p_payers) as p(user_id uuid, amount numeric);
  end if;

  return v_expense_id;
end;
$$;

revoke execute on function public.create_expense(uuid, text, numeric, text, uuid, text, jsonb, text, text, jsonb, jsonb, date) from public, anon;
grant execute on function public.create_expense(uuid, text, numeric, text, uuid, text, jsonb, text, text, jsonb, jsonb, date) to authenticated;

-- 5. Let PostgREST pick up the new tables, columns and function immediately
notify pgrst, 'reload schema';
