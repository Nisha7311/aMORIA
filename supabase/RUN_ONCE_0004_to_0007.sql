-- Paste this whole file into the Supabase SQL Editor and Run it ONCE.

-- ===== 0004_call_history.sql =====
-- Call history (a new kind of shared item) and a "ringing" status for callers.
-- Only widens two checks; no data is changed or removed. Safe to run twice.

alter table public.items drop constraint if exists items_kind_check;
alter table public.items add constraint items_kind_check check (kind in (
  'message','reaction','receipt','quick','txn','category','budget',
  'event','task','check','goal','progress','memory','sticker','call'));

alter table public.call_signals drop constraint if exists call_signals_type_check;
alter table public.call_signals add constraint call_signals_type_check
  check (type in ('offer','ringing','answer','end','decline','busy'));

-- ===== 0005_protect_display_names.sql =====
-- Display names: changed only by their owner, through one checked function, and
-- every change is recorded. Existing names, accounts and links are not touched.

create table public.profile_changes (
  id         bigint generated always as identity primary key,
  user_id    uuid not null references public.profiles (id) on delete cascade,
  -- Null when changed from the Supabase dashboard by the project owner.
  changed_by uuid references public.profiles (id) on delete set null,
  old_name   text not null,
  new_name   text not null,
  changed_at timestamptz not null default now()
);

alter table public.profile_changes enable row level security;
revoke all on public.profile_changes from anon, authenticated;
grant select on public.profile_changes to authenticated;
create policy profile_changes_read on public.profile_changes for select to authenticated
using (
  user_id = auth.uid()
  or exists (select 1 from public.couple_members m
             where m.user_id = profile_changes.user_id and m.couple_id = public.my_couple_id()));

create function public.record_name_change() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid;
begin
  new.updated_at := now();
  insert into public.profile_changes (user_id, changed_by, old_name, new_name)
  values (new.id, auth.uid(), old.display_name, new.display_name);
  -- The history entry also makes both phones refresh the name at once.
  select couple_id into v_couple from public.couple_members where user_id = new.id;
  if v_couple is not null then
    insert into public.activity_log (couple_id, actor_id, action, summary)
    values (v_couple, auth.uid(), 'name_changed',
      case when auth.uid() is null
        then 'A display name was corrected by the project owner'
        else 'Changed their display name' end);
  end if;
  return new;
end
$$;

create trigger profiles_name_change
  before update of display_name on public.profiles
  for each row when (old.display_name is distinct from new.display_name)
  execute function public.record_name_change();

-- Changes only the caller's own name, and only if it still is what the caller saw.
create function public.set_display_name(p_name text, p_current text) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid  uuid := auth.uid();
  v_name text := btrim(coalesce(p_name, ''));
begin
  if v_uid is null then
    raise exception 'not_authenticated' using errcode = '42501';
  end if;
  if char_length(v_name) not between 1 and 40 or v_name ~ '[[:cntrl:]]' then
    raise exception 'invalid_name' using errcode = '22023';
  end if;
  update public.profiles set display_name = v_name
  where id = v_uid and display_name = p_current;
  if not found then
    return 'stale';
  end if;
  return 'ok';
end
$$;

-- No more direct writes from apps, including older app versions.
revoke update (display_name) on public.profiles from authenticated;

revoke execute on function public.record_name_change(), public.set_display_name(text, text)
  from public, anon, authenticated;
grant execute on function public.set_display_name(text, text) to authenticated;

-- ===== 0006_personal_appearance.sql =====
-- Each account's own appearance choices. Not shared: the partner cannot read them.

create table public.user_preferences (
  user_id    uuid primary key default auth.uid() references public.profiles (id) on delete cascade,
  appearance jsonb not null check (
    jsonb_typeof(appearance) = 'object' and octet_length(appearance::text) <= 20000),
  updated_at timestamptz not null default now()
);

alter table public.user_preferences enable row level security;
revoke all on public.user_preferences from anon, authenticated;
grant select, insert, update on public.user_preferences to authenticated;

create policy user_preferences_own_read on public.user_preferences for select to authenticated
using (user_id = auth.uid());
create policy user_preferences_own_add on public.user_preferences for insert to authenticated
with check (user_id = auth.uid());
create policy user_preferences_own_change on public.user_preferences for update to authenticated
using (user_id = auth.uid()) with check (user_id = auth.uid());

-- ===== 0007_reminders_bills_nicknames.sql =====
-- Shared partner nicknames, recurring bills, scheduled love/care reminders and the
-- server scheduler that sends them. Needs 0001-0006. Adds only; nothing is removed.

alter table public.items drop constraint if exists items_kind_check;
alter table public.items add constraint items_kind_check check (kind in (
  'message','reaction','receipt','quick','txn','category','budget',
  'event','task','check','goal','progress','memory','sticker','call',
  'recurring','cycle','nudge','nudgelog'));

-- ================================================================ nicknames

-- A couple-level name for one member. The account's own name is never touched.
create table public.partner_names (
  couple_id  uuid not null references public.couple_spaces (id) on delete cascade,
  user_id    uuid not null references public.profiles (id) on delete cascade,
  nickname   text not null check (char_length(nickname) between 1 and 40),
  updated_by uuid references public.profiles (id) on delete set null,
  updated_at timestamptz not null default now(),
  primary key (couple_id, user_id)
);
alter table public.partner_names enable row level security;
revoke all on public.partner_names from anon, authenticated;
grant select on public.partner_names to authenticated;
create policy partner_names_read on public.partner_names for select to authenticated
using (couple_id = public.my_couple_id());

create function public.shown_name(p_couple uuid, p_user uuid) returns text
language sql stable security definer set search_path = ''
as $$
  select coalesce(
    (select nickname from public.partner_names where couple_id = p_couple and user_id = p_user),
    (select display_name from public.profiles where id = p_user))
$$;

-- Names the caller's partner. [p_expected] is the nickname the caller saw, so two
-- people editing at once cannot silently overwrite each other. Empty removes it.
create function public.set_partner_nickname(p_nickname text, p_expected text) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid     uuid := auth.uid();
  v_couple  uuid := public.my_couple_id();
  v_partner uuid;
  v_current text;
  v_name    text := btrim(coalesce(p_nickname, ''));
begin
  if v_uid is null or v_couple is null then
    raise exception 'no_couple_space' using errcode = '42501';
  end if;
  if char_length(v_name) > 40 or v_name ~ '[[:cntrl:]]' then
    raise exception 'invalid_name' using errcode = '22023';
  end if;
  perform 1 from public.couple_spaces where id = v_couple for update;
  select user_id into v_partner from public.couple_members
  where couple_id = v_couple and user_id <> v_uid;
  if v_partner is null then
    raise exception 'no_partner' using errcode = 'P0001';
  end if;
  select nickname into v_current from public.partner_names
  where couple_id = v_couple and user_id = v_partner;
  if coalesce(v_current, '') <> coalesce(p_expected, '') then
    return 'stale';
  end if;
  if coalesce(v_current, '') = v_name then
    return 'ok';
  end if;
  if v_name = '' then
    delete from public.partner_names where couple_id = v_couple and user_id = v_partner;
  else
    insert into public.partner_names (couple_id, user_id, nickname, updated_by)
    values (v_couple, v_partner, v_name, v_uid)
    on conflict (couple_id, user_id)
    do update set nickname = excluded.nickname, updated_by = excluded.updated_by, updated_at = now();
  end if;
  insert into public.activity_log (couple_id, actor_id, action, summary)
  values (v_couple, v_uid, 'nickname_changed',
    case when v_name = '' then 'Removed a partner nickname' else 'Set a partner nickname: ' || v_name end);
  return 'ok';
end
$$;

-- display_name is what every screen shows; account_name stays the account's own.
create or replace function public.get_snapshot() returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select jsonb_build_object(
    'user_id', auth.uid(),
    'couple', (
      select jsonb_build_object('id', c.id, 'name', c.name)
      from public.couple_spaces c where c.id = public.my_couple_id()),
    'members', coalesce((
      select jsonb_agg(jsonb_build_object(
               'user_id', m.user_id, 'display_name', coalesce(n.nickname, p.display_name),
               'account_name', p.display_name, 'nickname', coalesce(n.nickname, ''), 'slot', m.slot)
             order by m.slot)
      from public.couple_members m
      join public.profiles p on p.id = m.user_id
      left join public.partner_names n on n.couple_id = m.couple_id and n.user_id = m.user_id
      where m.couple_id = public.my_couple_id()), '[]'::jsonb),
    'activity', coalesce((
      select jsonb_agg(to_jsonb(a) order by a.created_at desc, a.id desc)
      from (
        select l.id,
               coalesce(l.restored_key, l.couple_id::text || ':' || l.id) as key,
               l.actor_id,
               coalesce(n.nickname, p.display_name, l.original_actor_name) as actor_name,
               l.summary,
               l.created_at,
               l.restored_key is not null as restored
        from public.activity_log l
        left join public.profiles p on p.id = l.actor_id
        left join public.partner_names n on n.couple_id = l.couple_id and n.user_id = l.actor_id
        where l.couple_id = public.my_couple_id()
        order by l.created_at desc, l.id desc limit 50) a), '[]'::jsonb)
  )
$$;

create or replace function public.notify_partner(
  p_couple uuid, p_sender uuid, p_type text, p_body text, p_target text, p_item uuid)
returns void
language plpgsql security definer set search_path = ''
as $$
begin
  insert into public.notifications (couple_id, recipient, sender, type, title, body, target, item_id)
  select p_couple, m.user_id, p_sender, p_type,
         coalesce(public.shown_name(p_couple, p_sender), 'Your partner'),
         left(p_body, 200), p_target, p_item
  from public.couple_members m
  where m.couple_id = p_couple and m.user_id <> p_sender;
end
$$;

-- ================================================================ rules on records

create function public.guard_shared_item() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  -- A reminder belongs to the person who scheduled it.
  if old.kind = 'nudge' and auth.uid() is not null and old.created_by is distinct from auth.uid() then
    raise exception 'not_owner';
  end if;
  -- One payment per bill and cycle: a second "Paid" keeps the first payment's details.
  if old.kind = 'txn' and old.data ? 'paidAt' and not old.deleted and not new.deleted
     and new.data ->> 'paidAt' is distinct from old.data ->> 'paidAt' then
    new.data := new.data || jsonb_build_object(
      'paidAt', old.data -> 'paidAt', 'paidBy', old.data -> 'paidBy',
      'date', old.data -> 'date', 'amount', old.data -> 'amount');
  end if;
  return new;
end
$$;
create trigger items_guard before update on public.items
  for each row execute function public.guard_shared_item();

-- ================================================================ scheduler

create table public.reminder_deliveries (
  couple_id   uuid not null references public.couple_spaces (id) on delete cascade,
  item_id     uuid not null,
  recipient   uuid not null references public.profiles (id) on delete cascade,
  attempt     text not null,
  notified_at timestamptz not null default now(),
  primary key (couple_id, item_id, recipient, attempt)
);
alter table public.reminder_deliveries enable row level security;
revoke all on public.reminder_deliveries from anon, authenticated;
grant select on public.reminder_deliveries to authenticated;
create policy reminder_deliveries_read on public.reminder_deliveries for select to authenticated
using (couple_id = public.my_couple_id());

-- The same id the app derives from the same text (Java's name-based UUID).
create function public.stable_id(p_name text) returns uuid
language sql immutable set search_path = ''
as $$
  select encode(set_byte(set_byte(d, 6, (get_byte(d, 6) & 15) | 48), 8, (get_byte(d, 8) & 63) | 128), 'hex')::uuid
  from (select decode(md5(p_name), 'hex') as d) x
$$;

create function public.safe_zone(p_zone text) returns text
language sql stable set search_path = ''
as $$
  select coalesce((select name from pg_catalog.pg_timezone_names where name = p_zone limit 1), 'UTC')
$$;

create function public.safe_time(p_time text) returns time
language sql immutable set search_path = ''
as $$
  select case when p_time ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$' then p_time::time else time '09:00' end
$$;

create function public.nudge_occurs(p jsonb, p_day date) returns boolean
language plpgsql immutable set search_path = ''
as $$
declare
  v_start date;
  v_gap   int;
begin
  v_start := (p ->> 'date')::date;
  if p_day < v_start then return false; end if;
  v_gap := p_day - v_start;
  return case p ->> 'repeat'
    when 'daily' then true
    when 'weekdays' then extract(isodow from p_day) <= 5
    when 'weekends' then extract(isodow from p_day) >= 6
    when 'weekly' then v_gap % 7 = 0
    when 'days' then extract(isodow from p_day)::int::text = any (string_to_array(coalesce(p ->> 'days', ''), ','))
    when 'interval' then v_gap % greatest(coalesce((p ->> 'every')::int, 1), 1) = 0
    else v_gap = 0
  end;
exception when others then
  return false;
end
$$;

-- The due date of a bill's cycle containing [p_day]; null if its date is not set.
create function public.bill_due(p jsonb, p_day date) returns date
language plpgsql immutable set search_path = ''
as $$
declare
  v_day   int := nullif(p ->> 'day', '')::int;
  v_month date;
begin
  if v_day is null or v_day < 1 then return null; end if;
  if p ->> 'freq' = 'weekly' then
    if v_day > 7 then return null; end if;
    return date_trunc('week', p_day)::date + (v_day - 1);
  end if;
  if p ->> 'freq' = 'yearly' then
    v_month := make_date(extract(year from p_day)::int, greatest(least(coalesce((p ->> 'month')::int, 1), 12), 1), 1);
  else
    v_month := date_trunc('month', p_day)::date;
  end if;
  return v_month + (least(v_day, extract(day from (v_month + interval '1 month - 1 day'))::int) - 1);
exception when others then
  return null;
end
$$;

create function public.bill_cycle(p jsonb, p_day date) returns text
language sql immutable set search_path = ''
as $$
  select case p ->> 'freq'
    when 'weekly' then to_char(p_day, 'IYYY"-W"IW')
    when 'yearly' then to_char(p_day, 'YYYY')
    else to_char(p_day, 'YYYY-MM') end
$$;

create function public.money_label(p jsonb) returns text
language sql immutable set search_path = ''
as $$
  select case when p ->> 'amount' ~ '^[0-9]{1,15}$'
    then '₹' || to_char((p ->> 'amount')::bigint / 100.0, 'FM999,999,999,990.00') else '' end
$$;

-- Queues one notification per recipient and attempt; repeating it does nothing.
create function public.deliver(
  p_couple uuid, p_item uuid, p_recipient uuid, p_sender uuid, p_attempt text,
  p_title text, p_body text, p_target text, p_now timestamptz) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_new integer;
begin
  insert into public.reminder_deliveries (couple_id, item_id, recipient, attempt, notified_at)
  values (p_couple, p_item, p_recipient, p_attempt, p_now)
  on conflict do nothing;
  get diagnostics v_new = row_count;
  if v_new = 1 then
    insert into public.notifications (couple_id, recipient, sender, type, title, body, target, item_id)
    values (p_couple, p_recipient, p_sender, 'reminder', left(p_title, 80), left(p_body, 200), p_target, p_item);
  end if;
  return v_new;
end
$$;

-- Run every minute by pg_cron. Anything that became due in the last 12 hours and
-- was not yet delivered is sent, so a short outage delays rather than loses it.
create function public.run_due_reminders(p_now timestamptz) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  r       record;
  v_zone  text;
  v_local timestamp;
  v_day   date;
  v_due   timestamptz;
  v_log   public.items%rowtype;
  v_slot  int;
  v_user  uuid;
  v_cycle text;
  v_date  date;
  v_state jsonb;
  v_sent  integer := 0;
begin
  -- Love, care and fun reminders.
  for r in select * from public.items where kind = 'nudge' and not deleted
           and coalesce(data ->> 'enabled', 'true') = 'true' loop
    begin
      v_zone := public.safe_zone(r.data ->> 'tz');
      v_local := p_now at time zone v_zone;
      for v_day in select (v_local::date - o) from generate_series(0, 1) o loop
        continue when not public.nudge_occurs(r.data, v_day);
        for v_slot, v_user in
          select m.slot, m.user_id from public.couple_members m
          where m.couple_id = r.couple_id
            and (coalesce(r.data ->> 'to', '0') = '0' or r.data ->> 'to' = m.slot::text) loop
          select * into v_log from public.items
          where couple_id = r.couple_id
            and id = public.stable_id('nudgelog:' || r.id || ':' || v_day || ':' || v_slot) and not deleted;
          continue when v_log.data ->> 'done' = 'true';
          v_due := coalesce(
            to_timestamp(nullif(v_log.data ->> 'snoozeUntil', '0')::bigint / 1000.0),
            (v_day + public.safe_time(r.data ->> 'time')) at time zone v_zone);
          continue when v_due > p_now or v_due <= p_now - interval '12 hours';
          -- Nothing from before the reminder was created.
          continue when v_due < r.created_at - interval '2 minutes';
          v_sent := v_sent + public.deliver(
            r.couple_id, r.id, v_user, r.created_by,
            v_day || ':' || coalesce(v_log.data ->> 'snoozes', '0'),
            coalesce(public.shown_name(r.couple_id, r.created_by), 'Amoria'),
            btrim(coalesce(r.data ->> 'emoji', '💌') || ' ' || coalesce(r.data ->> 'message', '')),
            'nudge|' || r.id || '|' || v_day || '|' || v_slot || '|' || coalesce(v_log.data ->> 'snoozes', '0'),
            p_now);
        end loop;
      end loop;
    exception when others then
      raise warning 'reminder % skipped: %', r.id, sqlerrm;
    end;
  end loop;

  -- Recurring bills: on the due date, or on the date they were snoozed to.
  for r in select * from public.items where kind = 'recurring' and not deleted
           and coalesce(data ->> 'enabled', 'true') = 'true' loop
    begin
      v_zone := public.safe_zone(r.data ->> 'tz');
      v_local := p_now at time zone v_zone;
      for v_date, v_cycle in
        -- Cycles falling due today or yesterday...
        select d, public.bill_cycle(r.data, d)
        from (select public.bill_due(r.data, v_local::date - o) as d from generate_series(0, 1) o) x
        where d in (v_local::date, v_local::date - 1)
          and d >= coalesce((r.data ->> 'start')::date, d)
          and not exists (
            select 1 from public.items c where c.couple_id = r.couple_id and not c.deleted
              and c.id = public.stable_id('cycle:' || r.id || ':' || public.bill_cycle(r.data, d))
              and coalesce(c.data ->> 'snoozedTo', '') <> '')
        union
        -- ...and any cycle snoozed to today or yesterday.
        select (c.data ->> 'snoozedTo')::date, c.data ->> 'cycle'
        from public.items c
        where c.couple_id = r.couple_id and c.kind = 'cycle' and not c.deleted
          and c.data ->> 'recurring' = r.id::text
          and coalesce(c.data ->> 'snoozedTo', '') <> ''
          and (c.data ->> 'snoozedTo')::date in (v_local::date, v_local::date - 1)
      loop
        continue when exists (
          select 1 from public.items t where t.couple_id = r.couple_id and not t.deleted
            and t.id = public.stable_id('payment:' || r.id || ':' || v_cycle));
        v_due := (v_date + public.safe_time(r.data ->> 'time')) at time zone v_zone;
        continue when v_due > p_now or v_due <= p_now - interval '12 hours';
        continue when v_due < r.updated_at - interval '2 minutes' and v_due < r.created_at - interval '2 minutes';
        for v_user in select m.user_id from public.couple_members m where m.couple_id = r.couple_id loop
          v_sent := v_sent + public.deliver(
            r.couple_id, r.id, v_user, null, v_cycle || ':' || v_date,
            'Payment Reminder',
            coalesce(r.data ->> 'name', 'A payment') || ' – ' || public.money_label(r.data) || ' is due. Have you completed this payment?',
            'pay|' || r.id || '|' || v_cycle || '|' || v_date, p_now);
        end loop;
      end loop;
    exception when others then
      raise warning 'bill % skipped: %', r.id, sqlerrm;
    end;
  end loop;
  return v_sent;
end
$$;

revoke execute on function
  public.shown_name(uuid, uuid), public.set_partner_nickname(text, text), public.guard_shared_item(),
  public.stable_id(text), public.safe_zone(text), public.safe_time(text), public.nudge_occurs(jsonb, date),
  public.bill_due(jsonb, date), public.bill_cycle(jsonb, date), public.money_label(jsonb),
  public.deliver(uuid, uuid, uuid, uuid, text, text, text, text, timestamptz),
  public.run_due_reminders(timestamptz)
  from public, anon, authenticated;
grant execute on function public.set_partner_nickname(text, text) to authenticated;

do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    alter publication supabase_realtime add table public.partner_names;
  end if;
  -- Supabase provides pg_cron. A local test database may not.
  if exists (select 1 from pg_available_extensions where name = 'pg_cron') then
    create extension if not exists pg_cron;
    perform cron.schedule('amoria-reminders', '* * * * *', 'select public.run_due_reminders(now())');
  end if;
end
$$;
