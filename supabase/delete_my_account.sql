-- ==============================================================================
-- Account deletion requested from the app (Profile -> "Usuń konto").
-- Shared expenses and settlements stay, because removing them would change other
-- members' balances; the person behind them is anonymised instead:
-- - refused while the user has a non-zero balance or a pending settlement,
-- - groups created by the user pass to another member (or are deleted when empty),
-- - the user leaves every group, payment details and notifications are deleted,
-- - public.users keeps an anonymous placeholder ("Usunięte konto"),
-- - the auth account loses its e-mail, password and sessions and is banned.
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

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

  -- Same formula as the app: paid - shares + settled by me - settled to me, per group
  if exists (
    select 1 from (
      select e.group_id, ep.amount as delta
      from public.expense_payers ep join public.expenses e on e.id = ep.expense_id
      where ep.user_id = v_uid
      union all
      select e.group_id, e.amount
      from public.expenses e
      where e.paid_by = v_uid
        and not exists (select 1 from public.expense_payers ep where ep.expense_id = e.id)
      union all
      select e.group_id, -es.share_amount
      from public.expense_splits es join public.expenses e on e.id = es.expense_id
      where es.user_id = v_uid
      union all
      select s.group_id, case when s.from_user_id = v_uid then s.amount else -s.amount end
      from public.settlements s
      where s.status <> 'pending' and (s.from_user_id = v_uid or s.to_user_id = v_uid)
    ) balances
    group by group_id
    having sum(delta) <> 0
  ) then
    raise exception 'Masz nierozliczone salda w grupach. Rozlicz się ze wszystkimi przed usunięciem konta.';
  end if;

  -- Groups created by the user: hand over to another member or delete when nobody is left
  for v_group in select g.id from public.groups g where g.created_by = v_uid for update loop
    select gm.user_id into v_successor
    from public.group_members gm
    where gm.group_id = v_group.id and gm.user_id <> v_uid
    order by (lower(coalesce(gm.role, 'member')) = 'owner') desc,
             (lower(coalesce(gm.role, 'member')) = 'member') desc,
             gm.user_id
    limit 1;

    if v_successor is null then
      delete from public.groups where id = v_group.id;
    else
      update public.groups set created_by = v_successor where id = v_group.id;
      update public.group_members set role = 'owner'
      where group_id = v_group.id and user_id = v_successor;
    end if;
  end loop;

  delete from public.group_members where user_id = v_uid;
  delete from public.user_payment_details where user_id = v_uid;
  delete from public.notifications where recipient_id = v_uid;

  v_placeholder_email := 'deleted-' || v_uid::text || '@deleted.invalid';

  update public.users
  set username = 'usuniete-konto-' || left(v_uid::text, 8),
      display_name = 'Usunięte konto',
      email = v_placeholder_email,
      avatar_url = null,
      updated_at = now()
  where id = v_uid;

  update auth.users
  set email = v_placeholder_email,
      phone = null,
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
