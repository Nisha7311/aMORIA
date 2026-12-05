-- Shared content for every module, notifications, call signalling and media storage.
-- Additive only: nothing from 0001 or 0002 is dropped or rewritten.

create sequence public.item_rev;

-- One synchronised table for all modules. The key includes the couple, so a
-- backup can be restored into another world with the same item ids.
create table public.items (
  couple_id  uuid not null references public.couple_spaces (id) on delete cascade,
  id         uuid not null,
  kind       text not null check (kind in (
    'message','reaction','receipt','quick','txn','category','budget',
    'event','task','check','goal','progress','memory','sticker')),
  data       jsonb not null check (jsonb_typeof(data) = 'object' and octet_length(data::text) <= 40000),
  deleted    boolean not null default false,
  restored   boolean not null default false,
  rev        bigint not null,
  created_rev bigint not null default 0, -- set on insert; unchanged by edits
  created_by uuid references public.profiles (id) on delete set null,
  updated_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key (couple_id, id)
);
create index items_couple_rev on public.items (couple_id, rev);

create function public.set_created_rev() returns trigger language plpgsql set search_path = ''
as $$ begin new.created_rev := new.rev; return new; end $$;
create trigger items_created_rev before insert on public.items
  for each row execute function public.set_created_rev();
revoke execute on function public.set_created_rev() from public, anon, authenticated;

-- Makes retried uploads harmless.
create table public.applied_ops (
  couple_id uuid not null references public.couple_spaces (id) on delete cascade,
  op_id     uuid not null,
  primary key (couple_id, op_id)
);

-- Every change keeps its author and previous values.
create table public.item_history (
  id         bigint generated always as identity primary key,
  couple_id  uuid not null references public.couple_spaces (id) on delete cascade,
  item_id    uuid not null,
  changed_by uuid references public.profiles (id) on delete set null,
  previous   jsonb not null,
  changed_at timestamptz not null default now()
);

create table public.notifications (
  id         bigint generated always as identity primary key,
  couple_id  uuid not null references public.couple_spaces (id) on delete cascade,
  recipient  uuid not null references public.profiles (id) on delete cascade,
  sender     uuid references public.profiles (id) on delete set null,
  type       text not null,
  title      text not null,
  body       text not null,
  target     text not null,
  item_id    uuid,
  created_at timestamptz not null default now(),
  pushed_at  timestamptz
);
create index notifications_recipient on public.notifications (recipient, id);

create table public.device_tokens (
  token      text primary key check (char_length(token) between 10 and 4096),
  user_id    uuid not null references public.profiles (id) on delete cascade,
  updated_at timestamptz not null default now()
);

create table public.call_signals (
  id         bigint generated always as identity primary key,
  couple_id  uuid not null references public.couple_spaces (id) on delete cascade,
  call_id    uuid not null,
  sender     uuid not null references public.profiles (id) on delete cascade,
  type       text not null check (type in ('offer','answer','end','decline','busy')),
  payload    jsonb not null default '{}'::jsonb check (octet_length(payload::text) <= 60000),
  created_at timestamptz not null default now()
);
create index call_signals_couple on public.call_signals (couple_id, id);

alter table public.profiles add column last_seen_at timestamptz;

-- ---------------------------------------------------------------- helpers

create function public.notify_partner(
  p_couple uuid, p_sender uuid, p_type text, p_body text, p_target text, p_item uuid)
returns void
language plpgsql security definer set search_path = ''
as $$
begin
  insert into public.notifications (couple_id, recipient, sender, type, title, body, target, item_id)
  select p_couple, m.user_id, p_sender, p_type,
         coalesce((select display_name from public.profiles where id = p_sender), 'Your partner'),
         left(p_body, 200), p_target, p_item
  from public.couple_members m
  where m.couple_id = p_couple and m.user_id <> p_sender;
end
$$;

create function public.money_text(p jsonb) returns text
language sql immutable set search_path = ''
as $$
  select case when p ->> 'amount' ~ '^[0-9]{1,15}$'
    then to_char((p ->> 'amount')::bigint / 100.0, 'FM999999999999990.00') else '' end
$$;

-- ---------------------------------------------------------------- sync RPCs

-- Each op: {op_id, id, kind, patch, deleted?}. Patches merge field by field, so
-- both partners can change different fields of one record without losing either.
create function public.push_items(p_ops jsonb) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid     uuid := auth.uid();
  v_couple  uuid := public.my_couple_id();
  v_slot    int;
  v_op      jsonb;
  v_op_id   uuid;
  v_id      uuid;
  v_kind    text;
  v_patch   jsonb;
  v_deleted boolean;
  v_old     public.items%rowtype;
  v_data    jsonb;
  v_results jsonb := '[]'::jsonb;
  v_error   text;
  v_new     boolean;
begin
  if v_uid is null or v_couple is null then
    raise exception 'no_couple_space' using errcode = '42501';
  end if;
  if jsonb_typeof(p_ops) is distinct from 'array' or jsonb_array_length(p_ops) > 100 then
    raise exception 'invalid_ops' using errcode = '22023';
  end if;
  -- Serialises writers of one world, so revision numbers commit in order.
  perform 1 from public.couple_spaces where id = v_couple for update;
  select slot into v_slot from public.couple_members where user_id = v_uid;

  for v_op in select value from jsonb_array_elements(p_ops) loop
    v_error := null;
    begin
      v_op_id   := (v_op ->> 'op_id')::uuid;
      v_id      := (v_op ->> 'id')::uuid;
      v_kind    := v_op ->> 'kind';
      v_patch   := coalesce(v_op -> 'patch', '{}'::jsonb);
      v_deleted := (v_op ->> 'deleted')::boolean;
      if v_op_id is null or v_id is null or jsonb_typeof(v_patch) <> 'object' then
        raise exception 'invalid_op';
      end if;

      if not exists (select 1 from public.applied_ops where couple_id = v_couple and op_id = v_op_id) then
        select * into v_old from public.items where couple_id = v_couple and id = v_id;
        v_new := not found;
        if v_new then
          v_data := v_patch;
          insert into public.items (couple_id, id, kind, data, deleted, rev, created_by, updated_by)
          values (v_couple, v_id, v_kind, v_data, coalesce(v_deleted, false),
                  nextval('public.item_rev'), v_uid, v_uid);
        else
          if v_old.kind <> v_kind then raise exception 'kind_mismatch'; end if;
          if v_old.kind in ('reaction','receipt') and v_old.created_by is distinct from v_uid then
            raise exception 'not_owner';
          end if;
          if v_old.kind = 'message' and v_old.created_by is distinct from v_uid
             and (v_deleted is not null or (v_patch - 'pinned') <> '{}'::jsonb) then
            raise exception 'not_owner';
          end if;
          v_data := v_old.data || v_patch;
          if v_old.kind <> 'receipt' then
            insert into public.item_history (couple_id, item_id, changed_by, previous)
            values (v_couple, v_id, v_uid, jsonb_build_object('data', v_old.data, 'deleted', v_old.deleted));
          end if;
          update public.items
          set data = v_data, deleted = coalesce(v_deleted, deleted),
              rev = nextval('public.item_rev'), updated_by = v_uid, updated_at = now()
          where couple_id = v_couple and id = v_id;
        end if;
        insert into public.applied_ops values (v_couple, v_op_id);

        if coalesce(v_deleted, false) = false then
          if v_kind = 'message' and v_new then
            perform public.notify_partner(v_couple, v_uid,
              case v_data ->> 'style' when 'love' then 'love' when 'reminder' then 'reminder'
                   when 'urgent' then 'reminder' else 'message' end,
              coalesce(nullif(v_data ->> 'text', ''), '📎 ' || coalesce(v_data #>> '{file,name}', 'Attachment')),
              'chat', v_id);
          elsif v_kind = 'message' and v_patch -> 'pinned' = 'true'::jsonb then
            perform public.notify_partner(v_couple, v_uid, 'pinned',
              'Pinned: ' || coalesce(nullif(v_data ->> 'text', ''), 'an attachment'), 'chat', v_id);
          elsif v_kind = 'txn' and v_new and v_data ->> 'type' = 'expense' then
            perform public.notify_partner(v_couple, v_uid, 'expense',
              'Expense added: ' || coalesce(v_data ->> 'category', '') || ' ' || public.money_text(v_data),
              'money', v_id);
          elsif v_kind = 'task' and (v_new or v_patch ? 'assignee')
                and coalesce(v_data ->> 'assignee', '0') <> v_slot::text then
            perform public.notify_partner(v_couple, v_uid,
              case when v_data -> 'reminder' = 'true'::jsonb then 'reminder' else 'task' end,
              coalesce(v_data ->> 'title', 'New task'), 'tasks', v_id);
          elsif v_kind = 'task' and v_patch -> 'done' = 'true'::jsonb then
            perform public.notify_partner(v_couple, v_uid, 'task',
              'Completed: ' || coalesce(v_data ->> 'title', 'a task'), 'tasks', v_id);
          elsif v_kind = 'event' and v_new then
            perform public.notify_partner(v_couple, v_uid, 'event',
              coalesce(v_data ->> 'title', 'New event') || ' · ' || coalesce(v_data ->> 'date', ''), 'plans', v_id);
          elsif v_kind = 'memory' and v_new then
            perform public.notify_partner(v_couple, v_uid, 'memory',
              'New memory: ' || coalesce(v_data ->> 'title', ''), 'memories', v_id);
          elsif v_kind = 'goal' and v_new then
            perform public.notify_partner(v_couple, v_uid, 'goal',
              'New goal: ' || coalesce(v_data ->> 'title', ''), 'goals', v_id);
          elsif v_kind = 'progress' and v_new then
            perform public.notify_partner(v_couple, v_uid, 'goal',
              'Goal progress: ' || coalesce(v_data ->> 'title', ''), 'goals', v_id);
          end if;
        end if;
      end if;
    exception when others then
      -- One bad record must not block the rest of the queue.
      v_error := sqlerrm;
    end;
    v_results := v_results || jsonb_build_object('op_id', v_op ->> 'op_id', 'error', v_error);
  end loop;
  return v_results;
end
$$;

create function public.pull_items(p_since bigint) returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select jsonb_build_object(
    'items', coalesce((
      select jsonb_agg(to_jsonb(x) order by x.rev) from (
        select i.id, i.kind, i.data, i.deleted, i.restored, i.rev, i.created_rev, i.created_at,
               coalesce((select m.slot from public.couple_members m
                         where m.couple_id = i.couple_id and m.user_id = i.created_by), 0) as slot
        from public.items i
        where i.couple_id = public.my_couple_id() and i.rev > p_since
        order by i.rev limit 500) x), '[]'::jsonb),
    'partner_seen', (
      select p.last_seen_at from public.couple_members m
      join public.profiles p on p.id = m.user_id
      where m.couple_id = public.my_couple_id() and m.user_id <> auth.uid()))
$$;

create function public.touch_presence() returns void
language sql security definer set search_path = ''
as $$ update public.profiles set last_seen_at = now() where id = auth.uid() $$;

create function public.pull_notifications(p_after bigint) returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select coalesce(jsonb_agg(to_jsonb(x) order by x.id), '[]'::jsonb) from (
    select id, type, title, body, target, created_at from public.notifications
    where recipient = auth.uid() and id > p_after and created_at > now() - interval '3 days'
      and (type <> 'call' or created_at > now() - interval '60 seconds')
    order by id desc limit 50) x
$$;

create function public.register_device(p_token text) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated' using errcode = '42501'; end if;
  insert into public.device_tokens (token, user_id) values (p_token, auth.uid())
  on conflict (token) do update set user_id = excluded.user_id, updated_at = now();
end
$$;

create function public.unregister_device(p_token text) returns void
language sql security definer set search_path = ''
as $$ delete from public.device_tokens where token = p_token and user_id = auth.uid() $$;

create function public.send_signal(p_call uuid, p_type text, p_payload jsonb) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid    uuid := auth.uid();
  v_couple uuid := public.my_couple_id();
begin
  if v_uid is null or v_couple is null then
    raise exception 'no_couple_space' using errcode = '42501';
  end if;
  delete from public.call_signals where couple_id = v_couple and created_at < now() - interval '1 day';
  insert into public.call_signals (couple_id, call_id, sender, type, payload)
  values (v_couple, p_call, v_uid, p_type, coalesce(p_payload, '{}'::jsonb));
  if p_type = 'offer' then
    perform public.notify_partner(v_couple, v_uid, 'call',
      case when p_payload -> 'video' = 'true'::jsonb then 'Incoming video call' else 'Incoming audio call' end,
      'call', p_call);
  end if;
end
$$;

-- Recent signals from the partner only.
create function public.pull_signals(p_after bigint) returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select coalesce(jsonb_agg(to_jsonb(x) order by x.id), '[]'::jsonb) from (
    select id, call_id, type, payload,
           extract(epoch from now() - created_at)::int as age
    from public.call_signals
    where couple_id = public.my_couple_id() and sender <> auth.uid()
      and id > p_after and created_at > now() - interval '2 minutes'
    order by id limit 50) x
$$;

-- Restores items from a backup. Existing records are never overwritten.
create function public.restore_items(p_items jsonb) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid    uuid := auth.uid();
  v_couple uuid := public.my_couple_id();
  v_added  integer;
begin
  if v_uid is null or v_couple is null then
    raise exception 'no_couple_space' using errcode = '42501';
  end if;
  if jsonb_typeof(p_items) is distinct from 'array' or jsonb_array_length(p_items) > 500 then
    raise exception 'invalid_backup' using errcode = '22023';
  end if;
  perform 1 from public.couple_spaces where id = v_couple for update;
  insert into public.items (couple_id, id, kind, data, deleted, restored, rev, created_by, updated_by, created_at)
  select v_couple, (e ->> 'id')::uuid, e ->> 'kind', e -> 'data',
         coalesce((e ->> 'deleted')::boolean, false), true, nextval('public.item_rev'),
         (select m.user_id from public.couple_members m
          where m.couple_id = v_couple and m.slot = (e ->> 'slot')::int),
         v_uid, least(coalesce((e ->> 'created_at')::timestamptz, now()), now())
  from jsonb_array_elements(p_items) e
  on conflict (couple_id, id) do nothing;
  get diagnostics v_added = row_count;
  return v_added;
end
$$;

-- ---------------------------------------------------------------- security

alter table public.items         enable row level security;
alter table public.applied_ops   enable row level security;
alter table public.item_history  enable row level security;
alter table public.notifications enable row level security;
alter table public.device_tokens enable row level security;
alter table public.call_signals  enable row level security;

revoke all on public.items, public.applied_ops, public.item_history, public.notifications,
  public.device_tokens, public.call_signals from anon, authenticated;
revoke all on sequence public.item_rev from anon, authenticated;
grant select on public.items, public.item_history, public.notifications, public.call_signals
  to authenticated;

create policy items_read on public.items for select to authenticated
using (couple_id = public.my_couple_id());
create policy item_history_read on public.item_history for select to authenticated
using (couple_id = public.my_couple_id());
create policy notifications_read on public.notifications for select to authenticated
using (recipient = auth.uid() and couple_id = public.my_couple_id());
create policy call_signals_read on public.call_signals for select to authenticated
using (couple_id = public.my_couple_id());

-- Used only by the "notify" Edge Function.
grant select, update on public.notifications to service_role;
grant select, delete on public.device_tokens to service_role;

revoke execute on function
  public.notify_partner(uuid, uuid, text, text, text, uuid), public.money_text(jsonb),
  public.push_items(jsonb), public.pull_items(bigint), public.touch_presence(),
  public.pull_notifications(bigint), public.register_device(text), public.unregister_device(text),
  public.send_signal(uuid, text, jsonb), public.pull_signals(bigint), public.restore_items(jsonb)
  from public, anon, authenticated;
grant execute on function
  public.push_items(jsonb), public.pull_items(bigint), public.touch_presence(),
  public.pull_notifications(bigint), public.register_device(text), public.unregister_device(text),
  public.send_signal(uuid, text, jsonb), public.pull_signals(bigint), public.restore_items(jsonb)
  to authenticated;

-- ---------------------------------------------------------------- media storage

insert into storage.buckets (id, name, public, file_size_limit)
values ('media', 'media', false, 26214400)
on conflict (id) do nothing;

-- Files live under "<couple id>/<file id>". There is no delete policy on purpose.
create policy twoverse_media_read on storage.objects for select to authenticated
using (bucket_id = 'media' and (storage.foldername(name))[1] = public.my_couple_id()::text);
create policy twoverse_media_add on storage.objects for insert to authenticated
with check (bucket_id = 'media' and (storage.foldername(name))[1] = public.my_couple_id()::text);
create policy twoverse_media_replace on storage.objects for update to authenticated
using (bucket_id = 'media' and (storage.foldername(name))[1] = public.my_couple_id()::text)
with check (bucket_id = 'media' and (storage.foldername(name))[1] = public.my_couple_id()::text);

do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    alter publication supabase_realtime add table
      public.items, public.notifications, public.call_signals;
  end if;
end
$$;
