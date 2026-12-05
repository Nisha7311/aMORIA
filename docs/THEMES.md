# Theme Store (version 0.5.0)

## Update steps
1. Supabase **SQL Editor**: run `supabase/migrations/0006_personal_appearance.sql`.
   Without it each phone still keeps its own look; it just is not saved to the account.
2. Install `dist/Amoria-0.5.0-debug.apk` over the old app on both phones.
3. **More → Theme & appearance**.

## What is included
- 17 ready themes plus your own **Custom** theme. Search, categories, favourites,
  recently used, live preview, Apply, Undo, Reset to default.
- 10 fonts, separately for headings and body; Small, Medium, Large.
- Light, dark or the theme's own; colours for background, cards, buttons, accent,
  borders and text; card transparency; shapes; borders; icon style; scenery,
  painting or your own picture; animations on or off.
- Text colours that would be hard to read are adjusted automatically.

## Per person
Choices are keyed by account id: on the phone, and in `user_preferences`, which row
level security limits to its owner. The partner can neither read nor change them.
Your own background **picture** stays on the phone where you chose it.

## How it is built
`domain/Appearance.kt` (themes, rules), `ui/Theme.kt` (tokens), `ui/Sky.kt`
(scenery), `ui/Dialogs.kt`, `ui/ThemeStore.kt`, `data/AppearanceController.kt`.

## Not themed
Android's own screens (file and camera pickers, QR scanner, permission prompts,
short toast messages), emoji inside message text, and the app icon. Call screens
keep a dark veil with white lettering so they read over photos; accept and end
buttons stay green and red.

## Fonts
Nunito, Great Vibes, Inter, Patrick Hand, Cormorant Garamond, Jost, Courier Prime,
EB Garamond, Poppins and Quicksand, from the Google Fonts repository under the SIL
Open Font License. Licence texts: `app/src/main/assets/licenses`.

## Two-phone test
| # | Test | Result |
|---|---|---|
| 1 | Nisha applies Rose Pink; Ranjith applies Royal Blue; each sees only their own | |
| 2 | Visit every tab, chat, call screen, a form, a date picker | |
| 3 | Change font and size on one phone; the other is unchanged | |
| 4 | Close and reopen; sign out and in | |
| 5 | Reinstall and sign in: the look returns (needs SQL 0006) | |
| 6 | Make and save a custom theme | |
| 7 | Chat, money, plans and backup still work | |
