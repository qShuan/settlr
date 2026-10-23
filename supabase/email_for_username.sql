-- Logowanie po nazwie użytkownika: klient nie jest jeszcze zalogowany (rola anon),
-- a RLS na public.users go nie wpuszcza, więc e-mail zwraca ta funkcja.
-- Zwraca tylko e-mail dla jednego, dokładnie podanego username.
-- Uruchom w: Supabase Dashboard -> SQL Editor.
create or replace function public.email_for_username(p_username text)
returns text language sql stable security definer set search_path = '' as $$
  select u.email::text
  from public.users u
  where lower(u.username) = lower(p_username)
  limit 1;
$$;
revoke execute on function public.email_for_username(text) from public;
grant execute on function public.email_for_username(text) to anon, authenticated;
