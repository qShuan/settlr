-- ==============================================================================
-- Lets the debtor withdraw their own pending settlement (wrong amount, recorded by mistake).
-- Same definition as reject_settlement in supabase/settlements.sql, for existing databases.
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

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

revoke execute on function public.reject_settlement(uuid) from public, anon;
grant execute on function public.reject_settlement(uuid) to authenticated;

notify pgrst, 'reload schema';
