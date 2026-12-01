-- ==============================================================================
-- Account deletion requested from the app (Profile -> "Usuń konto").
-- Shared expenses and settlements stay, because removing them would change other
-- members' balances; the person behind them is anonymised instead:
-- - refused while the user owes or is owed anything in any group, or has a pending
--   settlement (pairwise debts in groups without simplification, net balance otherwise),
-- - groups the user created or was the last owner of pass to another member,
--   groups left without members are deleted,
-- - the user leaves every group, payment details, notifications and join attempts are deleted,
-- - public.users keeps an anonymous placeholder ("Usunięte konto", deleted_at set),
--   which other members still see in the history (supabase/members_and_search_rpc.sql),
-- - the auth account loses its e-mail, password and sessions and is banned.
-- The avatar file in Storage is removed by the app right after this call (Storage
-- refuses direct SQL deletes).
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- Then re-run supabase/members_and_search_rpc.sql (it uses public.users.deleted_at).
-- ==============================================================================

alter table public.users
  add column if not exists deleted_at timestamptz;

create or replace function public.delete_my_account()
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_uid uuid := auth.uid();
  v_group record;
  v_successor uuid;
  v_placeholder_email text;
begin
  if v_uid is null then
    raise exception 'Musisz być zalogowany';
  end if;

  if exists (
    select 1 from public.settlements s
    where s.status = 'pending' and (s.from_user_id = v_uid or s.to_user_id = v_uid)
  ) then
    raise exception 'Masz oczekujące spłaty. Poczekaj na ich zatwierdzenie lub odrzucenie przed usunięciem konta.';
  end if;

  -- Same rules as the app (ExpenseMappers.kt). Groups with simplify_debts compare the net
  -- balance (paid - shares + settled by me - settled to me). Other groups compare the debt
  -- with every other person: each share is owed to the payers in proportion to what they paid.
  -- A former member with a zero net balance never blocks simplification, so the net check
  -- is enough there; without simplification any open pair would be left unsettleable.
  if exists (
    with paid as (
      select ep.expense_id, ep.user_id, ep.amount
      from public.expense_payers ep
      union all
      select e.id, e.paid_by, e.amount
      from public.expenses e
      where not exists (select 1 from public.expense_payers ep where ep.expense_id = e.id)
    ),
    paid_total as (
      select expense_id, sum(amount) as total from paid group by expense_id having sum(amount) > 0
    ),
    -- (group, other person, amount): > 0 means the caller owes the other person
    pair_flows as (
      select e.group_id, p.user_id as other_id,
             es.share_amount * p.amount / pt.total as delta
      from public.expense_splits es
      join public.expenses e on e.id = es.expense_id
      join paid p on p.expense_id = es.expense_id
      join paid_total pt on pt.expense_id = es.expense_id
      where es.user_id = v_uid and p.user_id <> v_uid
      union all
      select e.group_id, es.user_id,
             -(es.share_amount * p.amount / pt.total)
      from public.expense_splits es
      join public.expenses e on e.id = es.expense_id
      join paid p on p.expense_id = es.expense_id
      join paid_total pt on pt.expense_id = es.expense_id
      where p.user_id = v_uid and es.user_id <> v_uid
      union all
      select s.group_id,
             case when s.from_user_id = v_uid then s.to_user_id else s.from_user_id end,
             case when s.from_user_id = v_uid then -s.amount else s.amount end
      from public.settlements s
      where s.status <> 'pending' and (s.from_user_id = v_uid or s.to_user_id = v_uid)
    )
    select 1
    from pair_flows f
    join public.groups g on g.id = f.group_id
    where not g.simplify_debts
    group by f.group_id, f.other_id
    having abs(sum(f.delta)) >= 0.005
    union all
    select 1
    from (
      select e.group_id, p.amount as delta
      from paid p join public.expenses e on e.id = p.expense_id
      where p.user_id = v_uid
      union all
      select e.group_id, -es.share_amount
      from public.expense_splits es join public.expenses e on e.id = es.expense_id
      where es.user_id = v_uid
      union all
      select s.group_id, case when s.from_user_id = v_uid then s.amount else -s.amount end
      from public.settlements s
      where s.status <> 'pending' and (s.from_user_id = v_uid or s.to_user_id = v_uid)
    ) net
    join public.groups g on g.id = net.group_id
    where g.simplify_debts
    group by net.group_id
    having abs(sum(net.delta)) >= 0.005
  ) then
    raise exception 'Masz nierozliczone salda w grupach. Rozlicz się ze wszystkimi przed usunięciem konta.';
  end if;

  -- Every group the user created or belongs to: delete it when nobody else is left,
  -- otherwise make sure it keeps a creator and at least one owner after the user leaves
  for v_group in
    select g.id, g.created_by
    from public.groups g
    where g.created_by = v_uid
       or exists (select 1 from public.group_members gm where gm.group_id = g.id and gm.user_id = v_uid)
    for update
  loop
    select gm.user_id into v_successor
    from public.group_members gm
    where gm.group_id = v_group.id and gm.user_id <> v_uid
    order by (lower(coalesce(gm.role, 'member')) = 'owner') desc,
             (lower(coalesce(gm.role, 'member')) = 'member') desc,
             gm.joined_at nulls last,
             gm.user_id
    limit 1;

    if v_successor is null then
      delete from public.groups where id = v_group.id;
      continue;
    end if;

    if v_group.created_by = v_uid then
      update public.groups set created_by = v_successor where id = v_group.id;
    end if;

    if not exists (
      select 1 from public.group_members gm
      where gm.group_id = v_group.id and gm.user_id <> v_uid
        and lower(coalesce(gm.role, 'member')) = 'owner'
    ) and (
      v_group.created_by = v_uid
      or exists (
        select 1 from public.group_members gm
        where gm.group_id = v_group.id and gm.user_id = v_uid
          and lower(coalesce(gm.role, 'member')) = 'owner'
      )
    ) then
      update public.group_members set role = 'owner'
      where group_id = v_group.id and user_id = v_successor;
    end if;
  end loop;

  delete from public.group_members where user_id = v_uid;
  delete from public.user_payment_details where user_id = v_uid;
  delete from public.notifications where recipient_id = v_uid;
  delete from public.group_join_attempts where user_id = v_uid;

  v_placeholder_email := 'deleted-' || v_uid::text || '@deleted.invalid';

  -- The full id keeps the placeholder username unique: nobody can take it in advance
  update public.users
  set username = 'usuniete-konto-' || v_uid::text,
      display_name = 'Usunięte konto',
      email = v_placeholder_email,
      avatar_url = null,
      deleted_at = now(),
      updated_at = now()
  where id = v_uid;

  update auth.users
  set email = v_placeholder_email,
      phone = null,
      email_change = '',
      phone_change = '',
      encrypted_password = '',
      raw_user_meta_data = jsonb_build_object('deleted', true),
      banned_until = 'infinity'::timestamptz,
      updated_at = now()
  where id = v_uid;

  delete from auth.identities where user_id = v_uid;
  delete from auth.sessions where user_id = v_uid;
  delete from auth.refresh_tokens where user_id = v_uid::text;
end;
$$;

revoke execute on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;

notify pgrst, 'reload schema';
