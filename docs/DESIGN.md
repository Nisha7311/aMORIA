# Amoria royal design (version 0.3.0)

- App name is **Amoria**. The package id is unchanged, so data and sign-in stay.
- Design system: `ui/Theme.kt` (sky, themes, particles), `ui/Royal.kt` (glass panels,
  buttons, navigation, charts, coins, celebration).
- Tabs: Home, Chat, Money, Quick Add, Plans, More. The bar hides only while the
  keyboard is open or during a call.
- Profile pictures are stored with stickers, marked `avatarOf`; no database change.
  Trips add `budget`, memories add `special` and `trip`, goals add `icon` inside
  the existing record data. **No new SQL is needed.**

## Artwork

`res/drawable-nodpi/art_*.png` were cut from the owner's reference image. They are
small (66 to 310 pixels wide), so they look soft on a phone. Replace each with a
larger picture of the same name and shape for a crisper result:
`art_couple` (310x125), `art_castle` (98x60), `art_corner` (66x90),
`art_trip` (238x73), `art_book` (162x54). Use only art you have the right to use.
Coins, ornaments and effects are drawn by code. Icons are the phone's emoji.

## Differences from the reference

Not reproduced: flower borders down both sides, custom 3D icons, avatars painted
as people, and the exact script font (the phone's cursive font is used).

## Screen images

`docs/screenshots/` were rendered on a PC from the real screens with made-up test
data. A phone's status bar, fonts and emoji will differ. Forms, dialogs, the call
screen and animations are not shown.
