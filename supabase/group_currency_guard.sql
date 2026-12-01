-- ==============================================================================
-- Group currency guard. Balances add amounts without converting currencies, so:
-- - every expense must be in the currency of its group,
-- - a group's currency cannot change once it has expenses or settlements.
-- Enforced with triggers so every path (RPC or direct REST) is covered.
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 1. Expenses: currency must match the group's
create or replace function public.enforce_expense_group_currency()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
  v_group_currency text;
begin
  -- for share: a concurrent change of the group's currency waits for this expense
  -- and then sees it, so the two can never disagree
  select g.currency into v_group_currency from public.groups g where g.id = new.group_id for share;
  if v_group_currency is not null
     and upper(trim(new.currency)) is distinct from upper(trim(v_group_currency)) then
    raise exception 'Waluta wydatku (%) różni się od waluty grupy (%)', new.currency, v_group_currency;
  end if;
  return new;
end;
$$;

revoke all on function public.enforce_expense_group_currency() from public, anon, authenticated;

drop trigger if exists expenses_group_currency on public.expenses;
create trigger expenses_group_currency
before insert or update of currency, group_id on public.expenses
for each row execute function public.enforce_expense_group_currency();

-- 2. Groups: currency is locked once money was recorded in it
create or replace function public.prevent_group_currency_change()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if upper(trim(new.currency)) is distinct from upper(trim(old.currency)) and (
    exists (select 1 from public.expenses e where e.group_id = old.id)
    or exists (select 1 from public.settlements s where s.group_id = old.id)
  ) then
    raise exception 'Nie można zmienić waluty grupy, która ma już wydatki lub rozliczenia';
  end if;
  return new;
end;
$$;

revoke all on function public.prevent_group_currency_change() from public, anon, authenticated;

drop trigger if exists groups_currency_lock on public.groups;
create trigger groups_currency_lock
before update of currency on public.groups
for each row execute function public.prevent_group_currency_change();
