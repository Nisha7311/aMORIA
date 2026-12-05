# Backup, restore and portability

## Version 0.2 archive

Backups are now a `.zip`: `backup.json` (format below: world and history),
`items.json` (messages, money, plans, tasks, goals, memories and the rest) and
`files/<id>` (media). Restoring adds missing records and never overwrites; read
receipts are skipped. Old `.json` backups can still be restored.

## In the app (More → Your data)

**Save a backup** writes a JSON file wherever you choose. Online, it holds the full
shared history. If the server is unreachable, or you are viewing the saved copy, it
holds what is on this phone and says `"complete": false`.

**Restore from backup** (needs a connection) merges a file into your current world:
adds missing history, marks it "restored from backup", and applies the world name.
Nothing is deleted and restoring a file twice adds nothing.

The file is **not encrypted**. Keep it somewhere private.

### Not included

Accounts, passwords, the partner link and invite codes. On a new server, both
register and pair first, then restore. Each new module must add its data to the
format as it is built.

## Format `twoverse.backup`, version 1

```json
{
  "format": "twoverse.backup",
  "version": 1,
  "exported_at": "2026-12-05T10:00:00+00:00",
  "complete": true,
  "couple": { "name": "Our World" },
  "members": [ { "display_name": "A", "slot": 1 } ],
  "activity": [
    { "key": "<couple id>:<n>", "actor_name": "A",
      "summary": "Created the shared world", "created_at": "2026-12-05T10:00:00+00:00" }
  ]
}
```

`key` identifies an entry across restores. `members` is informational.

## Full database dump (project owner)

With PostgreSQL client tools installed and the connection string from the dashboard:

```powershell
pg_dump "YOUR-CONNECTION-STRING" --schema=public --schema=auth --format=custom --file=twoverse.dump
```

This command and a restore from it have **not been tested**. Uploaded files in
Supabase Storage are not part of a database dump.

## Moving to a self-hosted backend

- **Self-hosted Supabase** (simplest): apply `supabase/migrations` in order, load
  your data, then change `SUPABASE_URL` and the key and rebuild. HTTPS is required.
- **Another server on PostgreSQL**: write one new class implementing
  `data/Backend.kt` and construct it in `TwoVerseApp`. A test fails the build if any
  other file imports Supabase. The server must also supply authentication, an
  `auth.users` table, `auth.uid()`, the `authenticated` role and change
  notifications. `dbtest/.../supabase_stub.sql` shows the database side.

Hosting your own server has its own costs: a machine, power or a provider.
