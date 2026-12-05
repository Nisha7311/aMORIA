# Setup and deployment

## 1. Create the Supabase project

1. At supabase.com create an account and a new project.
2. Open **SQL Editor** and run each file in `supabase/migrations` once, in number
   order: `0001`, `0002`, then `0003_shared_content.sql`.
   Stay on the Free plan and add no payment method (see [FREE_TIER.md](FREE_TIER.md)).
3. Open **Authentication → Sign In / Providers** and keep **Email** enabled.
   - With **Confirm email** on, each partner taps the emailed link, then signs in
     inside the app. The page the link opens may not load; the app has no
     confirmation deep link yet.
   - Turning it off makes first-time setup simpler but accepts unverified addresses.
4. Copy the **Project URL** and the **anon / publishable key** from the project's
   API settings. Never put the `service_role` / secret key in the app.
5. After both partners have registered, turn off new sign-ups so nobody else can
   create an account in your project.

Dashboard labels change from time to time; look for the nearest equivalent.

## 2. Configure the app

Copy `local.properties.example` to `local.properties` and fill in:

```
SUPABASE_URL=https://YOUR-PROJECT.supabase.co
SUPABASE_ANON_KEY=your-public-key
```

Environment variables with the same names also work.

## 3. Build

Open the folder in Android Studio and press Run, or:

```powershell
.\gradlew.bat :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

An APK built **without** the two settings only shows a "no server settings" screen.
`dist/TwoVerse-0.1.0-debug-unconfigured.apk` is such a build.

## 4. Install on both phones

Copy the same APK to both phones, open it and allow installation from that source.
Android 8.0 or later is required. QR scanning uses Google Play services; without
them, type the code.

## 5. Link

1. Both partners create an account.
2. Partner A: **Create world → Show invite code**.
3. Partner B: **Scan QR code**, or type the code and press **Join**.

## Backups

Do not rely on automatic backups on the Free plan. See [BACKUP.md](BACKUP.md).

## Notifications and calls

See [UPGRADE_0.2.md](UPGRADE_0.2.md).

## Not set up yet

- Release signing. The current APK is a debug build.
