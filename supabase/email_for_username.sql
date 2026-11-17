-- Drops public.email_for_username(text) to prevent unauthenticated / authenticated
-- email enumeration (chaining search_users usernames with email_for_username).
-- Login now requires the user's email address directly.
-- Run in: Supabase Dashboard -> SQL Editor.

drop function if exists public.email_for_username(text);

notify pgrst, 'reload schema';
