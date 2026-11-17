-- Dedicated random group invite codes with revocation and server-side rate limiting.
-- Replaces the insecure 8-char UUID prefix lookup on public.groups(id).

create extension if not exists pgcrypto;

-- 1. Separate revocable invite code columns on public.groups
alter table public.groups
    add column if not exists invite_code text,
    add column if not exists invite_code_updated_at timestamptz default now();

create unique index if not exists idx_groups_invite_code_upper
    on public.groups (upper(invite_code))
    where invite_code is not null;

-- 2. Cryptographically random 12-char unambiguous code (~60 bits of entropy, 32^12)
create or replace function public.generate_group_invite_code()
returns text
language plpgsql
volatile
set search_path = public, extensions
as $$
declare
    v_alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    v_bytes bytea := gen_random_bytes(12);
    v_code text := '';
    v_idx int;
    v_pos int;
begin
    for v_idx in 0..11 loop
        v_pos := (get_byte(v_bytes, v_idx) % length(v_alphabet)) + 1;
        v_code := v_code || substr(v_alphabet, v_pos, 1);
    end loop;
    return v_code;
end;
$$;

-- Backfill existing groups that do not have an invite_code yet
do $$
declare
    v_row record;
    v_candidate text;
begin
    for v_row in
        select id from public.groups where invite_code is null
    loop
        loop
            v_candidate := public.generate_group_invite_code();
            exit when not exists (
                select 1 from public.groups where upper(invite_code) = v_candidate
            );
        end loop;

        update public.groups
        set invite_code = v_candidate,
            invite_code_updated_at = now()
        where id = v_row.id;
    end loop;
end;
$$;

create or replace function public.set_default_group_invite_code()
returns trigger
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_candidate text;
begin
    if new.invite_code is null or btrim(new.invite_code) = '' then
        loop
            v_candidate := public.generate_group_invite_code();
            exit when not exists (
                select 1 from public.groups where upper(invite_code) = v_candidate
            );
        end loop;
        new.invite_code := v_candidate;
        new.invite_code_updated_at := coalesce(new.invite_code_updated_at, now());
    else
        new.invite_code := upper(btrim(new.invite_code));
    end if;
    return new;
end;
$$;

drop trigger if exists trg_groups_set_invite_code on public.groups;
create trigger trg_groups_set_invite_code
before insert on public.groups
for each row
execute function public.set_default_group_invite_code();

-- 3. Server-side rate limit tracking table (RLS enabled, no direct client access)
create table if not exists public.group_join_attempts (
    id bigserial primary key,
    user_id uuid not null,
    attempted_at timestamptz not null default now(),
    success boolean not null default false
);

create index if not exists idx_group_join_attempts_user_time
    on public.group_join_attempts (user_id, attempted_at desc);

alter table public.group_join_attempts enable row level security;

-- 4. Rate-limited RPC: join_group_by_code(p_code)
create or replace function public.join_group_by_code(p_code text)
returns json
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_user_id uuid := auth.uid();
    v_clean text := upper(regexp_replace(coalesce(p_code, ''), '[^0-9A-Za-z]', '', 'g'));
    v_failed_attempts int;
    v_group record;
    v_already_member boolean;
begin
    if v_user_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    -- Rate limit: max 5 failed attempts per 15 minutes per authenticated user
    select count(*)
    into v_failed_attempts
    from public.group_join_attempts
    where user_id = v_user_id
      and success = false
      and attempted_at > now() - interval '15 minutes';

    if v_failed_attempts >= 5 then
        raise exception 'Zbyt wiele nieudanych prób dołączenia. Spróbuj ponownie za 15 minut.';
    end if;

    if length(v_clean) < 8 then
        insert into public.group_join_attempts (user_id, success)
        values (v_user_id, false);
        return json_build_object(
            'status', 'invalid',
            'message', 'Kod zaproszenia musi mieć co najmniej 8 znaków.'
        );
    end if;

    select id, name
    into v_group
    from public.groups
    where invite_code is not null
      and upper(invite_code) = v_clean
    limit 1;

    if not found then
        insert into public.group_join_attempts (user_id, success)
        values (v_user_id, false);
        return json_build_object(
            'status', 'invalid',
            'message', 'Nieprawidłowy lub unieważniony kod zaproszenia.'
        );
    end if;

    insert into public.group_join_attempts (user_id, success)
    values (v_user_id, true);

    delete from public.group_join_attempts
    where user_id = v_user_id
      and attempted_at < now() - interval '24 hours';

    select exists (
        select 1
        from public.group_members
        where group_id = v_group.id
          and user_id = v_user_id
    ) into v_already_member;

    if v_already_member then
        return json_build_object(
            'status', 'already_member',
            'group_id', v_group.id,
            'group_name', v_group.name
        );
    end if;

    insert into public.group_members (group_id, user_id, role)
    values (v_group.id, v_user_id, 'member')
    on conflict (group_id, user_id) do nothing;

    return json_build_object(
        'status', 'joined',
        'group_id', v_group.id,
        'group_name', v_group.name
    );
end;
$$;

-- 5. Owner-only RPC: regenerate_group_invite_code(p_group_id)
create or replace function public.regenerate_group_invite_code(p_group_id uuid)
returns json
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_user_id uuid := auth.uid();
    v_is_owner boolean;
    v_new_code text;
begin
    if v_user_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    select exists (
        select 1 from public.groups g
        where g.id = p_group_id
          and (
              g.created_by = v_user_id
              or exists (
                  select 1 from public.group_members gm
                  where gm.group_id = g.id
                    and gm.user_id = v_user_id
                    and gm.role = 'owner'
              )
          )
    ) into v_is_owner;

    if not v_is_owner then
        raise exception 'Tylko właściciel grupy może zmienić kod zaproszenia.';
    end if;

    loop
        v_new_code := public.generate_group_invite_code();
        exit when not exists (
            select 1 from public.groups where upper(invite_code) = v_new_code
        );
    end loop;

    update public.groups
    set invite_code = v_new_code,
        invite_code_updated_at = now()
    where id = p_group_id;

    return json_build_object(
        'group_id', p_group_id,
        'invite_code', v_new_code
    );
end;
$$;

-- 6. Owner-only RPC: revoke_group_invite_code(p_group_id)
create or replace function public.revoke_group_invite_code(p_group_id uuid)
returns json
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_user_id uuid := auth.uid();
    v_is_owner boolean;
begin
    if v_user_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    select exists (
        select 1 from public.groups g
        where g.id = p_group_id
          and (
              g.created_by = v_user_id
              or exists (
                  select 1 from public.group_members gm
                  where gm.group_id = g.id
                    and gm.user_id = v_user_id
                    and gm.role = 'owner'
              )
          )
    ) into v_is_owner;

    if not v_is_owner then
        raise exception 'Tylko właściciel grupy może unieważnić kod zaproszenia.';
    end if;

    update public.groups
    set invite_code = null,
        invite_code_updated_at = now()
    where id = p_group_id;

    return json_build_object(
        'group_id', p_group_id,
        'invite_code', null
    );
end;
$$;

revoke all on function public.generate_group_invite_code() from public, anon, authenticated;
revoke all on function public.set_default_group_invite_code() from public, anon, authenticated;

revoke all on function public.join_group_by_code(text) from public, anon;
grant execute on function public.join_group_by_code(text) to authenticated;

revoke all on function public.regenerate_group_invite_code(uuid) from public, anon;
grant execute on function public.regenerate_group_invite_code(uuid) to authenticated;

revoke all on function public.revoke_group_invite_code(uuid) from public, anon;
grant execute on function public.revoke_group_invite_code(uuid) to authenticated;

-- 7. Remove legacy UUID-based join path and direct group_members INSERT policy
drop function if exists public.join_group(uuid);
drop policy if exists "Users can join groups" on public.group_members;

create or replace function public.add_group_creator_as_owner()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    if new.created_by is not null then
        insert into public.group_members (group_id, user_id, role, joined_at)
        values (new.id, new.created_by, 'owner', now())
        on conflict (group_id, user_id) do nothing;
    end if;
    return new;
end;
$$;

revoke all on function public.add_group_creator_as_owner() from public, anon, authenticated;

drop trigger if exists trg_groups_add_creator_as_owner on public.groups;
create trigger trg_groups_add_creator_as_owner
after insert on public.groups
for each row
execute function public.add_group_creator_as_owner();

notify pgrst, 'reload schema';
