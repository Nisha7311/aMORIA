-- Read only. Paste into the Supabase SQL Editor and Run. Every row should say true.
select name, ok from (
  select 1 as n, '0004 call history kind' as name,
         exists (select 1 from pg_constraint where conname = 'items_kind_check' and pg_get_constraintdef(oid) like '%''call''%') as ok
  union all select 2, '0004 ringing signal',
         exists (select 1 from pg_constraint where conname = 'call_signals_type_check' and pg_get_constraintdef(oid) like '%ringing%')
  union all select 3, '0005 name protection', to_regclass('public.profile_changes') is not null
  union all select 4, '0006 private appearance', to_regclass('public.user_preferences') is not null
  union all select 5, '0007 nicknames and reminders',
         to_regclass('public.partner_names') is not null and to_regclass('public.reminder_deliveries') is not null
  union all select 6, 'row level security on every public table',
         not exists (select 1 from pg_class c join pg_namespace s on s.oid = c.relnamespace
                     where s.nspname = 'public' and c.relkind = 'r' and not c.relrowsecurity)
  union all select 7, 'private media bucket', exists (select 1 from storage.buckets where id = 'media' and not public)
  union all select 8, 'realtime publishes partner names',
         exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'partner_names')
  union all select 9, 'reminder scheduler job',
         (xpath('//c/text()', query_to_xml(
            case when to_regclass('cron.job') is null then 'select 0 as c'
                 else 'select count(*) as c from cron.job where jobname = ''amoria-reminders'' and active' end,
            false, true, '')))[1]::text::int > 0
  union all select 10, '0008 private sound choices',
         exists (select 1 from information_schema.columns where table_schema = 'public' and table_name = 'user_preferences' and column_name = 'sounds')
) checks order by n;
