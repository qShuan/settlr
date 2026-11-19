-- ==============================================================================
-- Expense registration: category + weights columns, cascade deletes, read policies
-- and the create_expense RPC used by the app.
-- Requires public.is_member_of_group from supabase/join_group.sql.
-- IMPORTANT: always run supabase/advanced_split_rules.sql right after this file.
-- It replaces the 9-argument create_expense below with the current 11-argument one;
-- leaving both makes PostgREST fail with "Could not choose the best candidate function"
-- (fix: supabase/fix_create_expense_overloads.sql).
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 1. New columns
alter table public.expenses
  add column if not exists category text not null default 'Inne';

alter table public.expense_splits
  add column if not exists share_weight numeric;

-- 2. Deleting a group removes its expenses, deleting an expense removes its splits
--    (otherwise delete_group fails with FK error 23503 once a group has expenses).
alter table public.expenses
  drop constraint if exists expenses_group_id_fkey,
  add constraint expenses_group_id_fkey
    foreign key (group_id) references public.groups(id) on delete cascade;

alter table public.expense_splits
  drop constraint if exists expense_splits_expense_id_fkey,
  add constraint expense_splits_expense_id_fkey
    foreign key (expense_id) references public.expenses(id) on delete cascade;

-- 3. Read access for group members. Writes go only through create_expense below.
alter table public.expenses enable row level security;
alter table public.expense_splits enable row level security;

drop policy if exists "Group members can view expenses" on public.expenses;
create policy "Group members can view expenses"
on public.expenses
for select
to authenticated
using (public.is_member_of_group(group_id));

drop policy if exists "Group members can view expense splits" on public.expense_splits;
create policy "Group members can view expense splits"
on public.expense_splits
for select
to authenticated
using (
  exists (
    select 1 from public.expenses e
    where e.id = expense_splits.expense_id
      and public.is_member_of_group(e.group_id)
  )
);

-- 4. Creates an expense with its splits in a single transaction.
--    p_splits: [{"user_id": uuid, "share_amount": numeric, "share_percent": numeric?, "share_weight": numeric?}, ...]
create or replace function public.create_expense(
  p_group_id uuid,
  p_title text,
  p_amount numeric,
  p_currency text,
  p_paid_by uuid,
  p_split_method text,
  p_splits jsonb,
  p_description text default '',
  p_category text default 'Inne'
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

  if p_currency not in ('PLN', 'USD', 'EUR') then
    raise exception 'Nieobsługiwana waluta: %', p_currency;
  end if;

  if p_split_method not in ('equal', 'exact', 'percent', 'shares') then
    raise exception 'Nieznany sposób podziału: %', p_split_method;
  end if;

  if not exists (
    select 1 from public.group_members where group_id = p_group_id and user_id = p_paid_by
  ) and not exists (
    select 1 from public.groups where id = p_group_id and created_by = p_paid_by
  ) then
    raise exception 'Płacący musi być członkiem grupy';
  end if;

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
    where not exists (
      select 1 from public.group_members gm where gm.group_id = p_group_id and gm.user_id = s.user_id
    ) and not exists (
      select 1 from public.groups g where g.id = p_group_id and g.created_by = s.user_id
    )
  ) then
    raise exception 'Wszyscy uczestnicy podziału muszą być członkami grupy';
  end if;

  insert into public.expenses (group_id, paid_by, created_by, title, description, amount, currency, split_method, category)
  values (
    p_group_id, p_paid_by, v_user_id, trim(p_title), coalesce(trim(p_description), ''),
    p_amount, p_currency, p_split_method, coalesce(nullif(trim(p_category), ''), 'Inne')
  )
  returning id into v_expense_id;

  insert into public.expense_splits (expense_id, user_id, share_amount, share_percent, share_weight)
  select v_expense_id, s.user_id, s.share_amount, s.share_percent, s.share_weight
  from jsonb_to_recordset(p_splits) as s(user_id uuid, share_amount numeric, share_percent numeric, share_weight numeric);

  return v_expense_id;
end;
$$;

revoke execute on function public.create_expense(uuid, text, numeric, text, uuid, text, jsonb, text, text) from public, anon;
grant execute on function public.create_expense(uuid, text, numeric, text, uuid, text, jsonb, text, text) to authenticated;

-- 5. Let PostgREST pick up the new function and columns immediately
notify pgrst, 'reload schema';
