-- Portable backup and restore of a couple's shared data.
-- Restored history is always marked, never attributed to a live account, so a
-- backup file cannot be used to forge entries that look like the real audit log.

alter table public.activity_log
  add column restored_key        text check (char_length(restored_key) between 1 and 100),
  add column original_actor_name text check (char_length(original_actor_name) <= 40);

create unique index activity_log_restored_key
  on public.activity_log (couple_id, restored_key);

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
               'user_id', m.user_id, 'display_name', p.display_name, 'slot', m.slot)
             order by m.slot)
      from public.couple_members m
      join public.profiles p on p.id = m.user_id
      where m.couple_id = public.my_couple_id()), '[]'::jsonb),
    'activity', coalesce((
      select jsonb_agg(to_jsonb(a) order by a.created_at desc, a.id desc)
      from (
        select l.id,
               coalesce(l.restored_key, l.couple_id::text || ':' || l.id) as key,
               l.actor_id,
               coalesce(p.display_name, l.original_actor_name) as actor_name,
               l.summary,
               l.created_at,
               l.restored_key is not null as restored
        from public.activity_log l
        left join public.profiles p on p.id = l.actor_id
        where l.couple_id = public.my_couple_id()
        order by l.created_at desc, l.id desc limit 50) a), '[]'::jsonb)
  )
$$;

-- Format "twoverse.backup" version 1, documented in docs/BACKUP.md.
create function public.export_backup() returns jsonb
language sql stable security invoker set search_path = ''
as $$
  select jsonb_build_object(
    'format', 'twoverse.backup',
    'version', 1,
    'exported_at', now(),
    'complete', true,
    'couple', jsonb_build_object('name', c.name),
    'members', coalesce((
      select jsonb_agg(jsonb_build_object('display_name', p.display_name, 'slot', m.slot)
             order by m.slot)
      from public.couple_members m
      join public.profiles p on p.id = m.user_id
      where m.couple_id = c.id), '[]'::jsonb),
    'activity', coalesce((
      select jsonb_agg(jsonb_build_object(
               'key', coalesce(l.restored_key, l.couple_id::text || ':' || l.id),
               'actor_name', coalesce(p.display_name, l.original_actor_name),
               'summary', l.summary,
               'created_at', l.created_at)
             order by l.created_at, l.id)
      from public.activity_log l
      left join public.profiles p on p.id = l.actor_id
      where l.couple_id = c.id), '[]'::jsonb)
  )
  from public.couple_spaces c
  where c.id = public.my_couple_id()
$$;

-- Merges a backup into the caller's world. Nothing is deleted, and running the
-- same file twice changes nothing. Returns the number of history entries added.
create function public.restore_backup(p_backup jsonb) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid     uuid := auth.uid();
  v_couple  uuid := public.my_couple_id();
  v_name    text;
  v_added   integer;
  v_renamed boolean;
begin
  if v_uid is null or v_couple is null then
    raise exception 'no_couple_space' using errcode = '42501';
  end if;
  if (p_backup ->> 'format') is distinct from 'twoverse.backup'
     or (p_backup ->> 'version') is distinct from '1'
     or jsonb_typeof(p_backup -> 'activity') is distinct from 'array'
     or jsonb_array_length(p_backup -> 'activity') > 100000 then
    raise exception 'invalid_backup' using errcode = '22023';
  end if;
  v_name := btrim(coalesce(p_backup #>> '{couple,name}', ''));
  if char_length(v_name) not between 1 and 60 then
    raise exception 'invalid_backup' using errcode = '22023';
  end if;
  if exists (
    select 1 from jsonb_array_elements(p_backup -> 'activity') e
    where coalesce(char_length(e ->> 'key'), 0) not between 1 and 100
       or coalesce(char_length(e ->> 'summary'), 0) not between 1 and 500
       or char_length(e ->> 'actor_name') > 40
       or (e ->> 'created_at') is null) then
    raise exception 'invalid_backup' using errcode = '22023';
  end if;

  perform 1 from public.couple_spaces where id = v_couple for update;

  insert into public.activity_log
    (couple_id, actor_id, action, summary, created_at, restored_key, original_actor_name)
  select v_couple, null, 'restored', e ->> 'summary',
         least((e ->> 'created_at')::timestamptz, now()),
         e ->> 'key', e ->> 'actor_name'
  from jsonb_array_elements(p_backup -> 'activity') e
  -- Skip entries that are still present as originals in this same world.
  where not exists (
    select 1 from public.activity_log l
    where l.couple_id = v_couple and l.restored_key is null
      and l.couple_id::text || ':' || l.id = e ->> 'key')
  on conflict (couple_id, restored_key) do nothing;
  get diagnostics v_added = row_count;

  update public.couple_spaces set name = v_name
  where id = v_couple and name is distinct from v_name;
  v_renamed := found;

  if v_added > 0 or v_renamed then
    insert into public.activity_log (couple_id, actor_id, action, summary)
    values (v_couple, v_uid, 'backup_restored', 'Restored a backup');
  end if;
  return v_added;
end
$$;

revoke execute on function public.export_backup(), public.restore_backup(jsonb)
  from public, anon, authenticated;
grant execute on function public.export_backup(), public.restore_backup(jsonb)
  to authenticated;
