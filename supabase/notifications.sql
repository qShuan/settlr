-- In-app & system notifications for debt reminders and group activity.
-- Run in: Supabase Dashboard -> SQL Editor -> New Query -> Run

create table if not exists public.notifications (
    id uuid primary key default gen_random_uuid(),
    recipient_id uuid not null references auth.users(id) on delete cascade,
    sender_id uuid references auth.users(id) on delete set null,
    group_id uuid references public.groups(id) on delete cascade,
    type text not null default 'reminder',
    title text not null,
    body text not null,
    is_read boolean not null default false,
    created_at timestamptz not null default now()
);

create index if not exists idx_notifications_recipient_created
    on public.notifications (recipient_id, is_read, created_at desc);

alter table public.notifications enable row level security;

revoke all on table public.notifications from public, anon, authenticated;
grant select, delete on table public.notifications to authenticated;
grant update (is_read) on table public.notifications to authenticated;

drop policy if exists "Users can view own notifications" on public.notifications;
create policy "Users can view own notifications"
on public.notifications
for select
to authenticated
using (auth.uid() = recipient_id);

drop policy if exists "Users can mark own notifications read" on public.notifications;
create policy "Users can mark own notifications read"
on public.notifications
for update
to authenticated
using (auth.uid() = recipient_id)
with check (auth.uid() = recipient_id);

drop policy if exists "Users can delete own notifications" on public.notifications;
create policy "Users can delete own notifications"
on public.notifications
for delete
to authenticated
using (auth.uid() = recipient_id);

-- Send a single payment reminder notification to another group member
create or replace function public.send_payment_reminder(
    p_recipient_id uuid,
    p_group_id uuid default null,
    p_amount_text text default null
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
    v_sender_id uuid := auth.uid();
    v_shares_group boolean;
    v_recent_exists boolean;
    v_hourly_count int;
    v_sender_name text;
    v_group_name text;
    v_clean_amount text;
    v_amount_part text;
    v_body text;
    v_notification_id uuid;
begin
    if v_sender_id is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    if p_recipient_id is null or p_recipient_id = v_sender_id then
        raise exception 'Nieprawidłowy odbiorca przypomnienia.';
    end if;

    -- Serialize concurrent reminder calls per sender so rate-limit checks and inserts are atomic
    perform pg_advisory_xact_lock(hashtext(v_sender_id::text));

    -- Ensure sender (non-viewer) and recipient share the specified group or at least one common group
    if p_group_id is not null then
        select exists (
            select 1 from public.groups g
            where g.id = p_group_id
              and (
                  g.created_by = v_sender_id
                  or exists (
                      select 1 from public.group_members gm
                      where gm.group_id = g.id
                        and gm.user_id = v_sender_id
                        and coalesce(gm.role, 'member') <> 'viewer'
                  )
              )
              and (
                  g.created_by = p_recipient_id
                  or exists (select 1 from public.group_members gm where gm.group_id = g.id and gm.user_id = p_recipient_id)
              )
        ) into v_shares_group;
    else
        select exists (
            select 1 from public.groups g
            where (
                  g.created_by = v_sender_id
                  or exists (
                      select 1 from public.group_members gm
                      where gm.group_id = g.id
                        and gm.user_id = v_sender_id
                        and coalesce(gm.role, 'member') <> 'viewer'
                  )
              )
              and (
                  g.created_by = p_recipient_id
                  or exists (select 1 from public.group_members gm where gm.group_id = g.id and gm.user_id = p_recipient_id)
              )
        ) into v_shares_group;
    end if;

    if not v_shares_group then
        raise exception 'Możesz wysyłać przypomnienia tylko członkom wspólnej grupy.';
    end if;

    -- Rate limit: 1 reminder per sender -> recipient (and group) every 5 minutes
    select exists (
        select 1 from public.notifications n
        where n.sender_id = v_sender_id
          and n.recipient_id = p_recipient_id
          and n.type = 'reminder'
          and (p_group_id is null or n.group_id = p_group_id)
          and n.created_at > now() - interval '5 minutes'
    ) into v_recent_exists;

    if v_recent_exists then
        raise exception 'Przypomnienie do tej osoby zostało już niedawno wysłane. Spróbuj ponownie za chwilę.';
    end if;

    -- Anti-spam hourly cap per sender
    select count(*) into v_hourly_count
    from public.notifications n
    where n.sender_id = v_sender_id
      and n.type = 'reminder'
      and n.created_at > now() - interval '1 hour';

    if v_hourly_count >= 30 then
        raise exception 'Przekroczono godzinny limit wysyłania przypomnień. Spróbuj później.';
    end if;

    select coalesce(
        nullif(btrim(u.display_name), ''),
        nullif(btrim(u.username), ''),
        'Znajomy'
    )
    into v_sender_name
    from public.users u
    where u.id = v_sender_id;

    v_sender_name := coalesce(v_sender_name, 'Znajomy');

    if p_group_id is not null then
        select nullif(btrim(g.name), '')
        into v_group_name
        from public.groups g
        where g.id = p_group_id;
    end if;

    v_clean_amount := left(regexp_replace(btrim(coalesce(p_amount_text, '')), '[\r\n]+', ' ', 'g'), 40);
    v_amount_part := case
        when v_clean_amount <> '' then ' (' || v_clean_amount || ')'
        else ''
    end;

    v_body := case
        when v_group_name is not null
        then v_sender_name || ' przypomina o rozliczeniu' || v_amount_part || ' w grupie ' || v_group_name || '.'
        else v_sender_name || ' przypomina o rozliczeniu' || v_amount_part || '.'
    end;

    insert into public.notifications (recipient_id, sender_id, group_id, type, title, body)
    values (p_recipient_id, v_sender_id, p_group_id, 'reminder', 'Przypomnienie o rozliczeniu', v_body)
    returning id into v_notification_id;

    return v_notification_id;
end;
$$;

-- Send payment reminders to multiple debtors at once ("Przypomnij wszystkim")
-- Drop first because return type changed from int to uuid[]
drop function if exists public.send_bulk_payment_reminders(jsonb);

create or replace function public.send_bulk_payment_reminders(
    p_items jsonb
)
returns uuid[]
language plpgsql
security definer
set search_path = public
as $$
declare
    v_item record;
    v_sent_recipients uuid[] := array[]::uuid[];
begin
    if auth.uid() is null then
        raise exception 'Brak autoryzacji (użytkownik niezalogowany).';
    end if;

    if p_items is null or jsonb_typeof(p_items) <> 'array' then
        return v_sent_recipients;
    end if;

    if jsonb_array_length(p_items) > 50 then
        raise exception 'Maksymalna liczba odbiorców w jednym wywołaniu to 50.';
    end if;

    -- Hold per-sender advisory lock across the entire bulk transaction
    perform pg_advisory_xact_lock(hashtext(auth.uid()::text));

    for v_item in
        select distinct on (x.recipient_id, x.group_id)
            x.recipient_id,
            x.group_id,
            x.amount_text
        from jsonb_to_recordset(p_items) as x(
            recipient_id uuid,
            group_id uuid,
            amount_text text
        )
        order by x.recipient_id, x.group_id
    loop
        begin
            perform public.send_payment_reminder(
                v_item.recipient_id,
                v_item.group_id,
                v_item.amount_text
            );
            v_sent_recipients := array_append(v_sent_recipients, v_item.recipient_id);
        exception when others then
            -- Skip invalid/unauthorized/rate-limited individual item without failing the rest
            null;
        end;
    end loop;

    return v_sent_recipients;
end;
$$;

revoke all on function public.send_payment_reminder(uuid, uuid, text) from public, anon;
grant execute on function public.send_payment_reminder(uuid, uuid, text) to authenticated;

revoke all on function public.send_bulk_payment_reminders(jsonb) from public, anon;
grant execute on function public.send_bulk_payment_reminders(jsonb) to authenticated;

notify pgrst, 'reload schema';
