# Upgrading to 0.2.0

## 1. Required: update the database

In the Supabase **SQL Editor**, run `supabase/migrations/0003_shared_content.sql`
once. It only adds things. It also creates the private `media` storage bucket.

## 2. Required: install the new APK on both phones

Install `dist/TwoVerse-0.2.0-debug.apk` **over** the old app. Do not uninstall
first. It is signed with the same key, so accounts and linking stay.

## 3. Optional: instant notifications (free Firebase plan)

1. At console.firebase.google.com create a project (Analytics not needed).
2. Add an **Android app** with package name `com.twoverse.app`.
3. Download `google-services.json` and copy four values into `local.properties`:

   | local.properties | in google-services.json |
   |---|---|
   | `FIREBASE_APP_ID` | `client[0].client_info.mobilesdk_app_id` |
   | `FIREBASE_API_KEY` | `client[0].api_key[0].current_key` |
   | `FIREBASE_PROJECT_ID` | `project_info.project_id` |
   | `FIREBASE_SENDER_ID` | `project_info.project_number` |

4. Rebuild the APK and install it on both phones.
5. In Firebase: **Project settings → Service accounts → Generate new private key**.
   This file is a **secret**. Do not share it or put it in the app.
6. In Supabase: **Edge Functions → Deploy a new function**, name it `notify`, paste
   `supabase/functions/notify/index.ts`, and turn **Verify JWT** off.
7. Add two function secrets: `FCM_SERVICE_ACCOUNT` (the whole JSON from step 5) and
   `WEBHOOK_SECRET` (a long random text you make up).
8. In Supabase: **Database → Webhooks → Create**: table `public.notifications`,
   event **Insert**, type **Supabase Edge Function** `notify`, and add the HTTP
   header `x-webhook-secret` with the same random text.

## 4. Optional: call relay

If calls stay on "Connecting…" (common between some mobile networks), set
`TURN_URL`, `TURN_USERNAME` and `TURN_PASSWORD` in `local.properties` and rebuild.
The values end up inside the APK. A free relay tier or your own server is needed;
this project does not pay for one.

## Phone settings

Allow notifications. If alerts arrive late, exclude TwoVerse from battery saving.
