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
