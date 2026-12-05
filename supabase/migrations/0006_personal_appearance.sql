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
