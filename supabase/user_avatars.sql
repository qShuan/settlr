-- ==============================================================================
-- User avatars: avatar_url column on public.users, update policy, and Storage
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ==============================================================================

-- 1. Add avatar_url column to public.users
alter table public.users
  add column if not exists avatar_url text;

-- 2. Grant table/column privileges required for PostgREST SELECT and avatar_url PATCH
--    (restrict UPDATE strictly to avatar_url so email/username cannot be bypassed via REST)
revoke update on table public.users from public, anon, authenticated;
grant select on table public.users to authenticated;
grant update (avatar_url) on table public.users to authenticated;

-- 3. Allow authenticated users to update only their own profile row
drop policy if exists "Users can update own profile" on public.users;
create policy "Users can update own profile"
on public.users
for update
to authenticated
using (auth.uid() = id)
with check (auth.uid() = id);

-- 4. Create public "avatars" storage bucket (2 MB limit, JPEG/PNG/WEBP)
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'avatars',
  'avatars',
  true,
  2097152,
  array['image/jpeg', 'image/png', 'image/webp']
)
on conflict (id) do update
set public = excluded.public,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

-- 5. Public read access for avatar objects
drop policy if exists "Public read access for avatars" on storage.objects;
create policy "Public read access for avatars"
on storage.objects
for select
to public
using (bucket_id = 'avatars');

-- 6. Authenticated users can upload, overwrite, or delete only inside <auth.uid()>/
drop policy if exists "Users can upload own avatar" on storage.objects;
create policy "Users can upload own avatar"
on storage.objects
for insert
to authenticated
with check (
  bucket_id = 'avatars'
  and (storage.foldername(name))[1] = auth.uid()::text
);

drop policy if exists "Users can update own avatar" on storage.objects;
create policy "Users can update own avatar"
on storage.objects
for update
to authenticated
using (
  bucket_id = 'avatars'
  and (storage.foldername(name))[1] = auth.uid()::text
);

drop policy if exists "Users can delete own avatar" on storage.objects;
create policy "Users can delete own avatar"
on storage.objects
for delete
to authenticated
using (
  bucket_id = 'avatars'
  and (storage.foldername(name))[1] = auth.uid()::text
);

