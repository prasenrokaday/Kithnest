# Kithnest

A private diary for the people in your life. Save someone you met, with an avatar, birthday, height, where you met,
likes, notes, custom fields, important dates and tags, so you remember next time.

**Privacy by design**
- No account, no server, no internet permission. Nothing can leave the phone.
- Everything is stored in a SQLCipher database (AES-256). Its 32-byte key is random and is itself encrypted by a key in the
  Android Keystore, which can't be copied off the device.
- The app locks with fingerprint, face or the phone PIN every time it leaves the screen.
- Screenshots and the recent-apps preview are blocked, and Android cloud backup is switched off for the app's data.

Trade-off: if the phone is lost or the app is uninstalled, the data is gone unless you saved a backup file.

Note: the database layout changed while the app is unreleased. If you installed an earlier build, uninstall it first.

## Tech
Kotlin Multiplatform + Compose Multiplatform (Android now, iPhone later from the same code), SQLDelight + SQLCipher.

```
composeApp/   shared code: screens (commonMain/ui), data (commonMain/data), database schema (commonMain/sqldelight)
              androidMain: encrypted database + Keystore key
androidApp/   the Android app: MainActivity, app lock, manifest
```

## Run it
1. Open this folder in Android Studio (Otter 2025.2.3 or newer) and let Gradle sync.
2. Plug in your Android phone with USB debugging on, choose the `androidApp` run configuration, press Run.

If Gradle sync reports a version problem, update the number in `gradle/libs.versions.toml`.

## Roadmap
- [x] People list, search, tag filter, quick add
- [x] Person card: default fields, custom fields, important dates, "times we met" log
- [x] Upcoming birthdays and dates
- [x] Encrypted storage, app lock
- [x] Import from phone contacts (you tick who to copy in)
- [x] Daily reminders for birthdays and dates, plus "keep in touch" nudges (names hidden on the lock screen)
- [x] Photo avatars (stored inside the encrypted database)
- [x] Gift ideas, family and friend links, "Before you meet" summary
- [x] Voice notes turned into text by the phone's on-device recogniser (Android 12+)
- [x] Password-protected backup file to move phones (Settings › Backup)
- [x] Optional Kithnest PIN with a decoy PIN that opens a separate, empty diary
- [x] 3D avatar maker: body, skin tone, hairstyle and colour, outfit, hood, shoulder pads, beard; drag to turn, pinch to zoom; saved look becomes the profile picture
- [ ] Pro upgrade (Google Play Billing)
- [ ] iPhone target

## 3D avatar models
The 3D parts in `androidApp/src/main/assets/avatar/` come from Quaternius's free
[Universal Base Characters](https://quaternius.com/packs/universalbasecharacters.html) and
[Modular Character Outfits - Fantasy](https://quaternius.com/packs/modularcharacteroutfitsfantasy.html) packs (CC0, public domain).
They were cut into separate parts, fitted to two body types and shrunk (about 10 MB in total) by `tools/build_avatar.py`.
Rendering uses Google's Filament engine on the phone.
