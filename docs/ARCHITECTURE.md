# Architecture

```
Compose screens ─ AppViewModel ─┬─ Backend (interface) ── SupabaseBackend ── Supabase
                                └─ SnapshotCache ──────── Room
```

| Path | Role |
|---|---|
| `app/.../ui` | Theme, screens, `AppViewModel` |
| `app/.../domain` | Input rules and invite code parsing |
| `app/.../data` | Models, `Backend`, Supabase and Room implementations |
| `supabase/migrations` | Schema, functions, security policies |
| `dbtest` | Runs the migrations on a throwaway PostgreSQL and attacks them |

## Data model

- `profiles`: one per auth user, created by trigger.
- `couple_spaces`: the shared world.
- `couple_members`: slot 1 or 2, unique per space and per user, so a third member
  or a second world is impossible at the database level.
- `couple_invites`: 10-character code, 24 hours, single use; a new code revokes the old.
- `invite_attempts`: 10 wrong codes per 15 minutes per user.
- `activity_log`: who did what, and when.

## Security

- Row Level Security on every table; reads are limited to the caller's own space.
- Clients have no insert or delete rights. Changes go through
  `create_couple_space`, `create_invite`, `redeem_invite` and `rename_couple_space`.
  The one direct write allowed is a user's own `display_name`.
- Invite tables cannot be read by clients at all.
- Android backup and device transfer are disabled. Signing out (after a warning)
  removes that account's local copy. Nothing else deletes it: if the session is
  rejected or lost, the app offers the saved copy read-only. Anyone who can unlock
  the phone can open that copy.
- A server that no longer returns your world does not overwrite the phone's copy.
- The session token and the Room cache are in app-private storage but are not
  additionally encrypted.
- When someone alone in a world joins their partner's, the empty world and its
  history are permanently deleted. Later phases that let a solo user add content
  must replace this with a merge or a soft delete.

## Synchronisation

- `get_snapshot()` returns the world, members and last 50 history entries in one read.
  The phone merges them, so older entries it already has are kept.
- Supabase is the only data backend. Firebase will carry push delivery only (Phase 3).
  Portability and backups: [BACKUP.md](BACKUP.md).
- Realtime changes, reconnection and returning to the app each trigger a refetch.
- The last snapshot is cached in Room for offline reading.
- Writes require a connection. Creating a world and joining are safe to retry.

An offline write queue (client-generated IDs, WorkManager, per-record versions for
conflict resolution) is **not implemented**. It belongs in Phase 2, before chat and
money introduce records that can be created offline.

## Version 0.2: shared content

This section supersedes the statements above about the missing offline queue.

- All modules store records in one table, `items` (kind + JSON), keyed by couple and id.
- Phone: every change is written to a Room queue first, shown immediately, then sent
  by `push_items`. Operation ids make retries harmless. Patches merge by field.
- `pull_items` fetches by revision; writers of one world are serialised so none is skipped.
- Messages: only the sender can edit or delete; the partner can pin.
- Files: private `media` bucket under the couple id; copies stay on the phone.
- Notifications are created by the database. Phones fetch them, and the optional
  Edge Function pushes them through FCM.
- Calls: WebRTC; offer and answer travel through `call_signals`; media is direct or relayed.
- While the app is closed, WorkManager syncs about every 15 minutes.
