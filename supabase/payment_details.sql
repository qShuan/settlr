-- ==============================================================================
-- Payment details (BLIK phone number and IBAN) shown to people who settle a debt.
-- Each user stores their own details; other users can read them only through
-- get_payment_details, and only when they share at least one group.
-- No other scripts required (shared groups are checked directly on group_members and groups).
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 1. Table: one row per user, empty string = not set
create table if not exists public.user_payment_details (
  user_id uuid primary key references public.users(id) on delete cascade,
  phone_number text not null default '',
  iban text not null default '',
  updated_at timestamptz not null default now()
);

-- 2. RLS: direct REST access only to the caller's own row (reads); writes go through the RPC
alter table public.user_payment_details enable row level security;

revoke all on public.user_payment_details from anon;
revoke insert, update, delete on public.user_payment_details from authenticated;
grant select on public.user_payment_details to authenticated;

drop policy if exists "Users can view own payment details" on public.user_payment_details;
create policy "Users can view own payment details"
on public.user_payment_details
for select
to authenticated
using (user_id = auth.uid());

-- 3. Saves the caller's phone number and IBAN (empty string clears a value)
create or replace function public.save_my_payment_details(
  p_phone_number text,
  p_iban text
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_user_id uuid := auth.uid();
  v_phone text := coalesce(trim(p_phone_number), '');
  v_iban text := upper(regexp_replace(coalesce(p_iban, ''), '\s', '', 'g'));
begin
  if v_user_id is null then
    raise exception 'Użytkownik nie jest uwierzytelniony';
  end if;

  if v_phone <> '' and v_phone !~ '^\+?[0-9 ]{7,20}$' then
    raise exception 'Nieprawidłowy numer telefonu';
  end if;

  if v_iban <> '' and v_iban !~ '^[A-Z]{2}[0-9]{2}[A-Z0-9]{10,30}$' then
    raise exception 'Nieprawidłowy numer konta (IBAN)';
  end if;

  insert into public.user_payment_details (user_id, phone_number, iban, updated_at)
  values (v_user_id, v_phone, v_iban, now())
  on conflict (user_id) do update
    set phone_number = excluded.phone_number,
        iban = excluded.iban,
        updated_at = excluded.updated_at;
end;
$$;

-- 4. Returns the payment details of p_user_id to the user themselves or to anyone
--    sharing a group with them; returns no rows otherwise (or when nothing is set).
create or replace function public.get_payment_details(
  p_user_id uuid
)
returns table (phone_number text, iban text)
language plpgsql
security definer
stable
set search_path = ''
as $$
declare
  v_user_id uuid := auth.uid();
begin
  if v_user_id is null then
    raise exception 'Użytkownik nie jest uwierzytelniony';
  end if;

  -- Shared group = both users are members or creators of it (same rule as is_user_in_group),
  -- checked only over the caller's own groups instead of every group in the database.
  if v_user_id <> p_user_id and not exists (
    with my_groups as (
      select gm.group_id from public.group_members gm where gm.user_id = v_user_id
      union
      select g.id from public.groups g where g.created_by = v_user_id
    )
    select 1 from my_groups m
    where exists (
      select 1 from public.group_members gm
      where gm.group_id = m.group_id and gm.user_id = p_user_id
    ) or exists (
      select 1 from public.groups g
      where g.id = m.group_id and g.created_by = p_user_id
    )
  ) then
    return;
  end if;

  return query
    select d.phone_number, d.iban
    from public.user_payment_details d
    where d.user_id = p_user_id;
end;
$$;

revoke execute on function public.save_my_payment_details(text, text) from public, anon;
grant execute on function public.save_my_payment_details(text, text) to authenticated;

revoke execute on function public.get_payment_details(uuid) from public, anon;
grant execute on function public.get_payment_details(uuid) to authenticated;

-- 5. Let PostgREST pick up the new table and functions immediately
notify pgrst, 'reload schema';
