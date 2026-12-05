# BrewLog (Android)

A Material 3 Android app for tracking espresso and filter coffee dial-ins, inspired by [Home Cafe by Charlie](https://homecafebycharlie.com/) and **Substance Café**.

## Features
- **Espresso & Filter Modes:** Switch between Espresso (2-stage bloom/extract timer, customizable shot profiles) and Filter (guided 5-pour V60 schedule & timer).
- **Custom & Editable Profiles:** Add new espresso profiles or edit built-in ones directly from the profile bar.
- **Sensory & Dial-In Tracking:** Log grind, dose, yield/water, temperature, pressure/dripper, 4D sensory ratings, tasting notes, and optional TDS → EY%.
- **Past Brews (List & Timeline):** Search and filter brews, compare `vs prev:` dial-in deltas, fold days in Timeline view, and repeat any recipe in one tap.
- **Beans & Gear Shelf:** Prefilled with current Substance Café boutique coffees alongside your custom beans (with roast date picker & days since roast) plus equipment & water setup.
- **Barista Guide:** Taste-based adjustment compass and espresso/V60 quick reference cards.
- **Optional Google Sheets Sync:** Offline-first two-way sync to a 4-tab Dashboard workbook using `drive.file` scope.
- **Material 3 Themes:** Warm paper light mode and dark espresso/gold mode.

## Tech Stack
- Kotlin, Jetpack Compose, Material 3, Room (SQLite)
- WorkManager, Google Play Services Identity (`AuthorizationClient`), OkHttp, `kotlinx.serialization`
- AGP `8.5.2`, `compileSdk 35`, `minSdk 26`

## Google Sheets Sync Setup (for Device Builds)
BrewLog uses `AuthorizationClient` with `https://www.googleapis.com/auth/drive.file` (no client secrets in the APK):
1. Enable **Google Sheets API** in [Google Cloud Console](https://console.cloud.google.com/).
2. Configure OAuth Consent Screen with `.../auth/drive.file` and add your account as a test user.
3. Create an **Android OAuth 2.0 Client ID** for package `com.brewlog.app` with your keystore SHA-1 (`keytool -list -v -keystore app/debug.keystore -alias androiddebugkey -storepass android`).

## Updating Substance Roasted Coffees
Refresh `app/src/main/assets/substance_coffees.json` from [substancecafe.com/boutique](https://www.substancecafe.com/boutique/):
```bash
python3 scripts/update_substance_coffees.py
```

## Building
```bash
./gradlew testDebugUnitTest assembleDebug
```
APK output: `app/build/outputs/apk/debug/app-debug.apk`.
