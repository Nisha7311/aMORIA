-- Each account's own sound choices, beside its appearance. Not shared: the partner
-- cannot read them (the row rules from 0006 apply). Safe to run twice.
-- Imported audio files are never uploaded; they stay on the phone that imported them.

-- A row may now be created by either kind of choice.
alter table public.user_preferences alter column appearance set default '{}'::jsonb;

alter table public.user_preferences add column if not exists sounds jsonb check (
  sounds is null or (jsonb_typeof(sounds) = 'object' and octet_length(sounds::text) <= 10000));
