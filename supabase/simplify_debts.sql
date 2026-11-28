-- ==============================================================================
-- Simplify Debts setting per group (enabled by default).
-- Adds a boolean flag on public.groups so all members of a group share the same
-- debt-simplification mode (minimal transfers vs direct pairwise balances).
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

alter table public.groups
  add column if not exists simplify_debts boolean not null default true;

notify pgrst, 'reload schema';
