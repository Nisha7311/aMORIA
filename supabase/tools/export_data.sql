-- Read only data backup. Paste into the Supabase SQL Editor, Run, then use the
-- result's Export / Download button and keep the file private.
-- Contains your messages, money records and email addresses. It does NOT contain
-- passwords, push tokens, invite codes or the files in Storage (use the in-app
-- backup for photos and other files).
select jsonb_build_object(
  'exported_at', now(),
  'accounts',            (select jsonb_agg(jsonb_build_object('id', u.id, 'email', u.email)) from auth.users u),
  'profiles',            (select jsonb_agg(t) from public.profiles t),
  'couple_spaces',       (select jsonb_agg(t) from public.couple_spaces t),
  'couple_members',      (select jsonb_agg(t) from public.couple_members t),
  'activity_log',        (select jsonb_agg(t) from public.activity_log t),
  'items',               (select jsonb_agg(t) from public.items t),
  'item_history',        (select jsonb_agg(t) from public.item_history t),
  'notifications',       (select jsonb_agg(t) from public.notifications t),
  'profile_changes',     (select jsonb_agg(t) from public.profile_changes t),
  'user_preferences',    (select jsonb_agg(t) from public.user_preferences t),
  'partner_names',       (select jsonb_agg(t) from public.partner_names t),
  'reminder_deliveries', (select jsonb_agg(t) from public.reminder_deliveries t),
  'files',               (select jsonb_agg(jsonb_build_object('name', o.name)) from storage.objects o where o.bucket_id = 'media')
) as backup;
