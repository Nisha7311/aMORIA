-- TwoVerse Phase 1: profiles, couple spaces (max 2 members), invites, activity log.
-- Clients never write couple tables directly: every change goes through the
-- security-definer functions below, and Row Level Security limits all reads.

create table public.profiles (
  id           uuid primary key references auth.users (id) on delete cascade,
  display_name text not null check (char_length(display_name) between 1 and 40),
  created_at   timestamptz not null default now(),
  updated_at   timestamptz not null default now()
);

create table public.couple_spaces (
  id         uuid primary key default gen_random_uuid(),
  name       text not null check (char_length(name) between 1 and 60),
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now()
);

-- Two slots and one space per user are enforced by constraints, not only by code.
create table public.couple_members (
  couple_id uuid     not null references public.couple_spaces (id) on delete cascade,
  user_id   uuid     not null references public.profiles (id) on delete cascade,
  slot      smallint not null check (slot in (1, 2)),
  joined_at timestamptz not null default now(),
  primary key (couple_id, user_id),
  unique (couple_id, slot),
  unique (user_id)
);

create table public.couple_invites (
  code        text primary key,
  couple_id   uuid not null references public.couple_spaces (id) on delete cascade,
  created_by  uuid not null references public.profiles (id) on delete cascade,
  created_at  timestamptz not null default now(),
  expires_at  timestamptz not null,
  redeemed_by uuid references public.profiles (id) on delete set null,
  redeemed_at timestamptz,
  revoked_at  timestamptz
);

create table public.invite_attempts (
  id           bigint generated always as identity primary key,
  user_id      uuid not null references public.profiles (id) on delete cascade,
  attempted_at timestamptz not null default now()
);
create index invite_attempts_user_time on public.invite_attempts (user_id, attempted_at);

create table public.activity_log (
  id         bigint generated always as identity primary key,
  couple_id  uuid not null references public.couple_spaces (id) on delete cascade,
  actor_id   uuid references public.profiles (id) on delete set null,
  action     text not null,
  summary    text not null,
  created_at timestamptz not null default now()
);
create index activity_log_couple_time on public.activity_log (couple_id, id desc);

-- ---------------------------------------------------------------- helpers

create function public.my_couple_id() returns uuid
language sql stable security definer set search_path = ''
as $$
  select couple_id from public.couple_members where user_id = auth.uid()
$$;

create function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  insert into public.profiles (id, display_name)
  values (
    new.id,
    coalesce(
      nullif(left(btrim(new.raw_user_meta_data ->> 'display_name'), 40), ''),
      'Partner'
    )
  )
  on conflict (id) do nothing;
  return new;
end
$$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- ---------------------------------------------------------------- RPCs

create function public.create_couple_space(p_name text) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid    uuid := auth.uid();
  v_name   text := btrim(coalesce(p_name, ''));
  v_couple uuid;
begin
  if v_uid is null then
    raise exception 'not_authenticated' using errcode = '42501';
  end if;
  if char_length(v_name) not between 1 and 60 then
    raise exception 'invalid_name' using errcode = '22023';
  end if;

  -- Serialise this user's calls so a retried request cannot create a duplicate.
  perform 1 from public.profiles where id = v_uid for update;

  select couple_id into v_couple from public.couple_members where user_id = v_uid;
  if v_couple is not null then
    return v_couple;
  end if;

  insert into public.couple_spaces (name, created_by)
  values (v_name, v_uid) returning id into v_couple;
  insert into public.couple_members (couple_id, user_id, slot)
  values (v_couple, v_uid, 1);
  insert into public.activity_log (couple_id, actor_id, action, summary)
  values (v_couple, v_uid, 'space_created', 'Created the shared world');
  return v_couple;
end
$$;

create function public.create_invite() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid      uuid := auth.uid();
  v_couple   uuid;
  v_alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  v_bytes    bytea;
  v_code     text := '';
  v_expires  timestamptz := now() + interval '24 hours';
  i          int;
begin
  if v_uid is null then
    raise exception 'not_authenticated' using errcode = '42501';
  end if;
  select couple_id into v_couple from public.couple_members where user_id = v_uid;
  if v_couple is null then
    raise exception 'no_couple_space' using errcode = 'P0001';
  end if;
  perform 1 from public.couple_spaces where id = v_couple for update;
  if (select count(*) from public.couple_members where couple_id = v_couple) >= 2 then
    raise exception 'couple_full' using errcode = 'P0001';
  end if;

  update public.couple_invites set revoked_at = now()
  where couple_id = v_couple and redeemed_at is null and revoked_at is null;

  -- Random bytes from a v4 UUID, skipping the fixed version/variant bytes (6 and 8).
  v_bytes := uuid_send(gen_random_uuid());
  foreach i in array array[0, 1, 2, 3, 4, 5, 10, 11, 12, 13] loop
    v_code := v_code || substr(v_alphabet, (get_byte(v_bytes, i) % 32) + 1, 1);
  end loop;

  insert into public.couple_invites (code, couple_id, created_by, expires_at)
  values (v_code, v_couple, v_uid, v_expires);
  return jsonb_build_object('code', v_code, 'expires_at', v_expires);
end
$$;

-- Returns a status instead of raising, so that failed attempts stay recorded
-- (an exception would roll back the rate-limit row).
create function public.redeem_invite(p_code text) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid    uuid := auth.uid();
  v_code   text := upper(regexp_replace(coalesce(p_code, ''), '[^A-Za-z0-9]', '', 'g'));
  v_invite public.couple_invites%rowtype;
  v_own    uuid;
  v_slot   smallint;
begin
  if v_uid is null then
    raise exception 'not_authenticated' using errcode = '42501';
  end if;
  perform 1 from public.profiles where id = v_uid for update;

  if (select count(*) from public.invite_attempts
      where user_id = v_uid and attempted_at > now() - interval '15 minutes') >= 10 then
    return 'rate_limited';
  end if;

  select * into v_invite from public.couple_invites where code = v_code for update;
  select couple_id into v_own from public.couple_members where user_id = v_uid;

  -- A retried request after a successful join must succeed again.
  if v_invite.redeemed_by = v_uid and v_own = v_invite.couple_id then
    return 'joined';
  end if;

  if v_invite.code is null or v_invite.redeemed_at is not null
     or v_invite.revoked_at is not null or v_invite.expires_at <= now() then
    insert into public.invite_attempts (user_id) values (v_uid);
    return 'invalid';
  end if;

  if v_own = v_invite.couple_id then
    return 'own_code';
  end if;

  perform 1 from public.couple_spaces where id = v_invite.couple_id for update;

  if v_own is not null then
    perform 1 from public.couple_spaces where id = v_own for update;
    if (select count(*) from public.couple_members where couple_id = v_own) > 1 then
      return 'already_paired';
    end if;
  end if;

  select s into v_slot
  from unnest(array[1, 2]::smallint[]) as s
  where not exists (
    select 1 from public.couple_members m
    where m.couple_id = v_invite.couple_id and m.slot = s)
  order by s limit 1;
  if v_slot is null then
    return 'couple_full';
  end if;

  -- The caller was alone in their own space: remove it before joining.
  if v_own is not null then
    delete from public.couple_spaces where id = v_own;
  end if;

  insert into public.couple_members (couple_id, user_id, slot)
  values (v_invite.couple_id, v_uid, v_slot);
  update public.couple_invites set redeemed_by = v_uid, redeemed_at = now()
  where code = v_code;
  insert into public.activity_log (couple_id, actor_id, action, summary)
  values (v_invite.couple_id, v_uid, 'partner_joined', 'Joined the shared world');
  return 'joined';
end
$$;

create function public.rename_couple_space(p_name text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid    uuid := auth.uid();
  v_name   text := btrim(coalesce(p_name, ''));
  v_couple uuid := public.my_couple_id();
begin
  if v_uid is null or v_couple is null then
    raise exception 'no_couple_space' using errcode = '42501';
  end if;
  if char_length(v_name) not between 1 and 60 then
    raise exception 'invalid_name' using errcode = '22023';
  end if;
  update public.couple_spaces set name = v_name
  where id = v_couple and name is distinct from v_name;
  if found then
    insert into public.activity_log (couple_id, actor_id, action, summary)
    values (v_couple, v_uid, 'space_renamed', 'Renamed the world to ' || v_name);
  end if;
end
$$;

-- Everything the app needs for its home screen, in one consistent read.
-- Runs as the caller, so Row Level Security applies.
create function public.get_snapshot() returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select jsonb_build_object(
    'user_id', auth.uid(),
    'couple', (
      select jsonb_build_object('id', c.id, 'name', c.name)
      from public.couple_spaces c where c.id = public.my_couple_id()),
    'members', coalesce((
      select jsonb_agg(jsonb_build_object(
               'user_id', m.user_id, 'display_name', p.display_name, 'slot', m.slot)
             order by m.slot)
      from public.couple_members m
      join public.profiles p on p.id = m.user_id
      where m.couple_id = public.my_couple_id()), '[]'::jsonb),
    'activity', coalesce((
      select jsonb_agg(to_jsonb(a) order by a.id desc)
      from (
        select l.id, l.actor_id, p.display_name as actor_name, l.summary, l.created_at
        from public.activity_log l
        left join public.profiles p on p.id = l.actor_id
        where l.couple_id = public.my_couple_id()
        order by l.id desc limit 50) a), '[]'::jsonb)
  )
$$;

-- ---------------------------------------------------------------- security

alter table public.profiles        enable row level security;
alter table public.couple_spaces   enable row level security;
alter table public.couple_members  enable row level security;
alter table public.couple_invites  enable row level security;
alter table public.invite_attempts enable row level security;
alter table public.activity_log    enable row level security;

revoke all on public.profiles, public.couple_spaces, public.couple_members,
  public.couple_invites, public.invite_attempts, public.activity_log
  from anon, authenticated;

grant select on public.profiles, public.couple_spaces, public.couple_members,
  public.activity_log to authenticated;
grant update (display_name) on public.profiles to authenticated;

create policy profiles_read on public.profiles for select to authenticated
using (
  id = auth.uid()
  or exists (select 1 from public.couple_members m
             where m.user_id = profiles.id and m.couple_id = public.my_couple_id()));

create policy profiles_update_own on public.profiles for update to authenticated
using (id = auth.uid()) with check (id = auth.uid());

create policy couple_spaces_read on public.couple_spaces for select to authenticated
using (id = public.my_couple_id());

create policy couple_members_read on public.couple_members for select to authenticated
using (couple_id = public.my_couple_id());

create policy activity_read on public.activity_log for select to authenticated
using (couple_id = public.my_couple_id());

-- couple_invites and invite_attempts deliberately have no policies or grants.

revoke execute on function
  public.my_couple_id(), public.handle_new_user(), public.create_couple_space(text),
  public.create_invite(), public.redeem_invite(text),
  public.rename_couple_space(text), public.get_snapshot()
  from public, anon, authenticated;

grant execute on function
  public.my_couple_id(), public.create_couple_space(text), public.create_invite(),
  public.redeem_invite(text), public.rename_couple_space(text), public.get_snapshot()
  to authenticated;

-- ---------------------------------------------------------------- realtime

do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    alter publication supabase_realtime add table
      public.activity_log, public.couple_members, public.couple_spaces, public.profiles;
  end if;
end
$$;
