# Cost policy and free-tier limits

## Rules for this project

- Supabase Free plan only. Add no payment method, so nothing can be upgraded or billed.
- Firebase is used only for Cloud Messaging delivery (Phase 3), on the no-cost plan.
- No paid APIs, subscriptions, advertisements or required recurring costs.
- Install by sharing the APK; a Play Store listing would need a paid developer account.

**"Free for life" cannot be guaranteed by this code.** Supabase and Google set and
can change their terms. Backups and the replaceable backend are the protection.

## Supabase Free limits

Gathered by web search on 2026-12-05 from summaries and third-party articles, not
read directly from the official page. Check https://supabase.com/pricing.

| Item | Reported limit | Effect on TwoVerse |
|---|---|---|
| Database | 500 MB | Plenty for text records |
| File storage | 1 GB | **The tightest limit**: photos, video and voice will fill it |
| Egress | 5 GB | Media downloads must be cached on the phone |
| Inactivity | Project pauses after 7 days idle | Reopen it from the dashboard |
| Active projects | 2 | One is needed |
| Automatic backups | Reported as not included | Make your own; see BACKUP.md |
| Edge Function calls | 500,000 a month (single source) | Used for push in Phase 3 |

## Design rules for later phases

- Compress images and cap video and attachment sizes before upload.
- Keep the original on the phone until the upload is confirmed.
- When a quota is hit, keep local records queued; never delete them to make room.
- No paid media APIs. GIFs come from the phone's own files or keyboard.
- Calls: WebRTC with signalling over Supabase and a free public STUN server. Some
  networks need a TURN relay, which this policy does not pay for, so some calls
  will fail to connect.
- 3D art: free assets whose licence permits this use, or your own.
