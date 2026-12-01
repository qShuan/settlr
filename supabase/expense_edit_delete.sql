-- ==============================================================================
-- Editing and deleting expenses.
-- Allowed for the member who added the expense and for group owners.
-- update_expense reuses create_expense for every validation rule: it creates a
-- validated copy, moves the copy's splits/payers onto the original row, updates
-- the original columns and drops the copy, all in one transaction. The expense
-- keeps its id, created_by and created_at; the group and currency never change.
-- Requires supabase/advanced_split_rules.sql (create_expense with p_expense_date) and
-- public.is_group_owner from supabase/simplify_debts.sql.
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 0. Edits are timestamped (no-op when the column already exists)
alter table public.expenses
  add column if not exists updated_at timestamptz not null default now();

-- 1. Permission helper: the caller owns the expense's group, or added the expense and is not
--    a viewer (an author switched to viewer can no longer change the group's expenses)
create or replace function public.can_manage_expense(p_expense_id uuid)
returns boolean language sql security definer set search_path = '' stable as $$
  select exists (
    select 1 from public.expenses e
    where e.id = p_expense_id
      and public.is_member_of_group(e.group_id)
      and (
        public.is_group_owner(e.group_id)
        or (
          e.created_by = auth.uid()
          and not exists (
            select 1 from public.group_members gm
            where gm.group_id = e.group_id
              and gm.user_id = auth.uid()
              and lower(coalesce(gm.role, 'member')) = 'viewer'
          )
        )
      )
  );
$$;
revoke execute on function public.can_manage_expense(uuid) from public, anon;
grant execute on function public.can_manage_expense(uuid) to authenticated;

-- 2. Delete (splits and payers go with it via on delete cascade)
create or replace function public.delete_expense(p_expense_id uuid)
returns boolean language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then
    raise exception 'Musisz być zalogowany';
  end if;

  perform 1 from public.expenses where id = p_expense_id for update;
  if not found then
    raise exception 'Wydatek nie istnieje';
  end if;

  if not public.can_manage_expense(p_expense_id) then
    raise exception 'Wydatek może usunąć tylko osoba, która go dodała, lub właściciel grupy';
  end if;

  delete from public.expenses where id = p_expense_id;
  return true;
end;
$$;
revoke execute on function public.delete_expense(uuid) from public, anon;
grant execute on function public.delete_expense(uuid) to authenticated;

-- 3. Update (same arguments as create_expense, minus group and currency).
--    p_expense_date null keeps the stored date. The version without it is dropped.
drop function if exists public.update_expense(uuid, text, numeric, uuid, text, jsonb, text, text, jsonb, jsonb);
create or replace function public.update_expense(
  p_expense_id uuid,
  p_title text,
  p_amount numeric,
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
  v_original public.expenses;
  v_copy public.expenses;
  v_copy_id uuid;
begin
  if auth.uid() is null then
    raise exception 'Musisz być zalogowany';
  end if;

  select * into v_original from public.expenses where id = p_expense_id for update;
  if not found then
    raise exception 'Wydatek nie istnieje';
  end if;

  if not public.can_manage_expense(p_expense_id) then
    raise exception 'Wydatek może edytować tylko osoba, która go dodała, lub właściciel grupy';
  end if;

  -- Validates everything exactly like a new expense in the same group and currency
  v_copy_id := public.create_expense(
    v_original.group_id, p_title, p_amount, v_original.currency, p_paid_by,
    p_split_method, p_splits, p_description, p_category, p_payers, p_items,
    coalesce(p_expense_date, v_original.expense_date)
  );
  select * into v_copy from public.expenses where id = v_copy_id;

  delete from public.expense_splits where expense_id = p_expense_id;
  delete from public.expense_payers where expense_id = p_expense_id;
  update public.expense_splits set expense_id = p_expense_id where expense_id = v_copy_id;
  update public.expense_payers set expense_id = p_expense_id where expense_id = v_copy_id;

  update public.expenses
  set title = v_copy.title,
      description = v_copy.description,
      amount = v_copy.amount,
      paid_by = v_copy.paid_by,
      split_method = v_copy.split_method,
      category = v_copy.category,
      items = v_copy.items,
      expense_date = v_copy.expense_date,
      updated_at = now()
  where id = p_expense_id;

  delete from public.expenses where id = v_copy_id;
  return p_expense_id;
end;
$$;
revoke execute on function public.update_expense(uuid, text, numeric, uuid, text, jsonb, text, text, jsonb, jsonb, date) from public, anon;
grant execute on function public.update_expense(uuid, text, numeric, uuid, text, jsonb, text, text, jsonb, jsonb, date) to authenticated;

-- 4. Let PostgREST pick up the new functions immediately
notify pgrst, 'reload schema';
