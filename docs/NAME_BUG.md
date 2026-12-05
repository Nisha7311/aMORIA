# Display name changed unexpectedly (investigation, version 0.4.2)

## Who can change a name

Reviewed on 2026-12-05. The only writers of `profiles.display_name` are:

1. Sign-up, which stores the name typed there.
2. **Save name** in the app, which updated only the signed-in account's row.
3. The Supabase dashboard (anyone with access to it).

Database rules allowed an account to update only its own row; a test on a local
PostgreSQL showed an attempt on the partner's row changing nothing. No name is
hardcoded in the app or SQL. So the partner's account could not have written it.
Which of the three paths did is **not established**; the audit query below helps.
Version 0.4.1 and earlier kept no record of name changes.

## 1. Audit (read only)

```sql
select p.id, u.email, m.slot, p.display_name as name_now,
       u.raw_user_meta_data ->> 'display_name' as name_at_signup, u.last_sign_in_at
from public.profiles p
join auth.users u on u.id = p.id
left join public.couple_members m on m.user_id = p.id
order by m.slot;

-- Devices signed in to each account. Contains IP addresses: do not share.
select user_id, created_at, updated_at, user_agent, ip
from auth.sessions order by user_id, created_at;
```

Under **Logs**, the API gateway log may still show a `PATCH` on `/rest/v1/profiles`;
the free plan keeps logs only briefly.

## 2. Repair one account

Check the `id` and email in the audit result first.

```sql
update public.profiles set display_name = 'CORRECT NAME'
where id = 'THE-ID-YOU-VERIFIED'
returning id, display_name;

-- Notification texts already created carry the old name.
update public.notifications set title = 'CORRECT NAME'
where sender = 'THE-ID-YOU-VERIFIED';
```

If an unknown device is signed in to that account, change its password in the app
(0.4.2 signs other devices out), then clear its push registrations:

```sql
delete from public.device_tokens where user_id = 'THE-ID-YOU-VERIFIED';
```

## 3. Protection added

Run `supabase/migrations/0005_protect_display_names.sql`, then install 0.4.2.

- Apps can no longer write the column directly; names change only through
  `set_display_name`, for the caller's own account, and only if unchanged since shown.
- Every change is recorded in `profile_changes` (who, old, new, when) and noted in
  the shared history, which also refreshes the partner's phone.
- The app asks for confirmation and the current password for name and password changes.
- Older app versions can no longer save names.

The password check is made by the app. Someone who has a signed-in phone's session
token could still call the function directly; the change would be recorded.

## 4. Two-phone verification

| # | Check | Result |
|---|---|---|
| 1 | Both phones show both names correctly on Home, Chat, More and the call screen | |
| 2 | A changes A's name; B's phone updates; B's name is unchanged | |
| 3 | Wrong password refuses the change | |
| 4 | History shows the change | |
