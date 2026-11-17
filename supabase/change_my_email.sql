-- Removes the legacy unverified public.change_my_email(text) RPC so a stolen
-- access token cannot overwrite auth.users.email without password re-auth and
-- email confirmation. Email changes must go through Supabase Auth (PUT /auth/v1/user),
-- and this trigger keeps public.users.email in sync once the new email is confirmed.
-- Run in: Supabase Dashboard -> SQL Editor.

drop function if exists public.change_my_email(text);

create or replace function public.sync_public_user_email_from_auth()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    if new.email is distinct from old.email and new.email is not null then
        update public.users
        set email = lower(new.email),
            updated_at = now()
        where id = new.id;
    end if;
    return new;
end;
$$;

revoke all on function public.sync_public_user_email_from_auth() from public, anon, authenticated;

drop trigger if exists trg_auth_users_sync_email on auth.users;
create trigger trg_auth_users_sync_email
after update of email on auth.users
for each row
execute function public.sync_public_user_email_from_auth();

notify pgrst, 'reload schema';
