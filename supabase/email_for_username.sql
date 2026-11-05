-- Login by username: client is not authenticated yet (anon role),
-- and RLS on public.users denies access, so this function resolves the email.
-- Returns only the email for a single, exact matching username.
-- Run in: Supabase Dashboard -> SQL Editor.
create or replace function public.email_for_username(p_username text)
returns text language sql stable security definer set search_path = '' as $$
  select u.email::text
  from public.users u
  where lower(u.username) = lower(p_username)
  limit 1;
$$;
revoke execute on function public.email_for_username(text) from public;
grant execute on function public.email_for_username(text) to anon, authenticated;
