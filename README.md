# Amoria 👑 — Two hearts. One kingdom.

A private Android app shared by exactly two partners: chat and calls, money, plans,
tasks, goals and memories, working offline and synchronised through Supabase.

**Version 0.6.0.** Builds and passes its automated tests; the new features still
need the two-phone test.

| Document | Contents |
|---|---|
| [docs/SOUNDS.md](docs/SOUNDS.md) | **0.7**: ringtones and notification sounds (not yet built) |
| [docs/REMINDERS.md](docs/REMINDERS.md) | **0.6**: reminders, recurring expenses, nicknames |
| [docs/THEMES.md](docs/THEMES.md) | **Theme Store**: update steps, what is themed, tests |
| [docs/CALL_AUDIT.md](docs/CALL_AUDIT.md) | **Calls not connecting: start here** |
| [docs/CALLS.md](docs/CALLS.md) | **Start here for 0.4**: calls, update steps, tests |
| [docs/DESIGN.md](docs/DESIGN.md) | The Amoria royal design and its artwork |
| [docs/UPGRADE_0.2.md](docs/UPGRADE_0.2.md) | Database update, install, notifications |
| [docs/COMPLETION_REPORT.md](docs/COMPLETION_REPORT.md) | Feature checklist, limits, external needs |
| [docs/TESTING.md](docs/TESTING.md) | Automated results and the two-phone checklist |
| [docs/SETUP.md](docs/SETUP.md) | First-time Supabase setup and building |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Structure, data model, security |
| [docs/BACKUP.md](docs/BACKUP.md) | Backup, restore, self-hosting |
| [docs/FREE_TIER.md](docs/FREE_TIER.md) | Cost rules and free-plan limits |

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :dbtest:test
```
