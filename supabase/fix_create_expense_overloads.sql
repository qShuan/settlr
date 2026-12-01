-- ==============================================================================
-- Fix for "Could not choose the best candidate function between ..." on
-- rpc/create_expense. The app omits null fields (p_payers, p_items) when a single
-- person paid, so PostgREST sees every create_expense overload whose remaining
-- arguments have defaults as a candidate. Only the current 12-argument version
-- (supabase/advanced_split_rules.sql) may exist.
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- Afterwards run supabase/advanced_split_rules.sql if the current version is missing.
-- Do not run an older copy of supabase/expenses.sql afterwards.
-- ==============================================================================

-- 1. Diagnostics: list every create_expense overload currently in the database
select p.oid::regprocedure as signature
from pg_proc p
join pg_namespace n on n.oid = p.pronamespace
where n.nspname = 'public' and p.proname = 'create_expense';

-- 2. Drop every overload except the current one
do $$
declare
  v_fn regprocedure;
begin
  for v_fn in
    select p.oid::regprocedure
    from pg_proc p
    join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public'
      and p.proname = 'create_expense'
      and p.oid <> coalesce(to_regprocedure(
        'public.create_expense(uuid, text, numeric, text, uuid, text, jsonb, text, text, jsonb, jsonb, date)'
      )::oid, 0::oid)
  loop
    raise notice 'Dropping %', v_fn;
    execute format('drop function %s', v_fn);
  end loop;
end $$;

-- 3. Let PostgREST forget the dropped overloads
notify pgrst, 'reload schema';
