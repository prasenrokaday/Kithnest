# Kithnest

A private diary for the people in your life. Save someone you met, with an avatar, birthday, height, where you met,
likes, notes, custom fields, important dates and tags, so you remember next time.

**Privacy by design**
- No account, no server, no internet permission. Nothing can leave the phone.
- Everything is stored in a SQLCipher database (AES-256). Its 32-byte key is random and is itself encrypted by a key in the
  Android Keystore, which can't be copied off the device.
- The app locks with fingerprint, face or the phone PIN every time it leaves the screen.
- Screenshots and the recent-apps preview are blocked, and Android cloud backup is switched off for the app's data.

Trade-off: if the phone is lost or the app is uninstalled, the data is gone. An encrypted export is planned.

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
- [ ] Import from phone contacts
- [ ] Birthday and date reminder notifications
- [ ] Photo avatars (stored encrypted)
- [ ] Encrypted backup file
- [ ] Pro upgrade (Google Play Billing)
- [ ] iPhone target
