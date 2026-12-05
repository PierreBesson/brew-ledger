# BrewLog (Android)

A Material 3 Android app for tracking espresso and filter dial-ins, inspired by [Home Cafe by Charlie](https://homecafebycharlie.com/) and clarity-first modern coffee craft from **Substance Café (Joachim Morceau)**.

## Features
- **Live 2-Stage Shot Tracker:** Tap **Bloom → 1st Drop → Stop** to log pre-infusion and total shot time, live brew ratio (`1 : 2.00`), and flow rate (`g/s`), with adaptive Shot Styles (`Classic 9-Bar`, `Substance Bloom`, `Turbo Shot`, `Filter Concentrate`).
- **Effortless Dial-In Controls:** Auto-loads your Dialed-In recipe (or last shot) when switching beans, tactile steppers for Grind, Temp, Dose, and Yield, ratio presets up to `1:4`, Pressure/Flow profiles, and Puck Prep chips (`Bottom PF`, `Puck Screen`, `Frozen Dose`, `WDT`, `Blind Shaker`, `Hog`).
- **Substance Sensory Ritual & EY%:** Post-shot *Stir & Let Cool* reminder, 4D sensory ratings (Sweetness, Clarity, Acidity, Body), Dry Aroma & Cooled Sip notes, Drink/Milk Craft (`Fresh Whole`, `Freeze-Distilled`, `Oat`), and optional TDS% → Extraction Yield (`EY%`) calculation.
- **Past Brews Ledger:** Searchable, filterable history (`All`, `Dialed In ✓`, `Favorites ★`, per-bean) with automatic **`vs prev:` dial-in delta pills** and 1-tap **Repeat Recipe**.
- **Beans & Gear Shelf:** Track roast level (`Ultra-Light` to `Dark`), resting & frozen storage state (pauses aging while frozen), and dedicated **Water Chemistry** (`Water Recipe` & `TDS ppm`) + Equipment setup.
- **Barista Dial-In Guide:** Interactive *Adjust by Taste* compass and clarity-first espresso reference cards.
- **Optional Google Sheets Two-Way Auto-Sync:** Opt-in, offline-first WorkManager sync using least-privilege `drive.file` OAuth scope. Auto-creates a formatted 4-tab workbook (**Dashboard** with KPIs & charts, **Dial-In Explorer**, **Brew Log**, and **Beans Shelf**) and syncs edits bidirectionally when connectivity returns.
- **Material 3 Theme:** Warm 120gsm parchment paper light mode and black faux-leather / gold-foil dark mode with an in-app theme toggle.

## Tech Stack
- Kotlin, Jetpack Compose, Material 3
- Room (SQLite) local persistence
- AndroidX WorkManager, Google Play Services Identity (`AuthorizationClient`), OkHttp, `kotlinx.serialization`
- Android Gradle Plugin `8.5.2`, `compileSdk 35`, `minSdk 26`

## Google Sheets Sync Setup (for Device Builds)
BrewLog uses Google Play Services `AuthorizationClient` with the least-privilege `https://www.googleapis.com/auth/drive.file` scope — no OAuth client secrets are shipped in the APK. To enable live Google Sheets sync on a device:

1. In [Google Cloud Console](https://console.cloud.google.com/), create/select a project and enable the **Google Sheets API**.
2. Configure the **OAuth Consent Screen** with the non-sensitive `.../auth/drive.file` scope (and add your Google account as a test user while in Testing mode).
3. Create an **Android OAuth 2.0 Client ID** with package name `com.brewlog.app` and the SHA-1 fingerprint of your signing keystore (for debug builds: `keytool -list -v -keystore app/debug.keystore -alias androiddebugkey -storepass android`).

## Updating Substance Roasted Coffees
The app bundles the coffees currently listed on [substancecafe.com/boutique](https://www.substancecafe.com/boutique/) in `app/src/main/assets/substance_coffees.json` under the **"Substance roasted coffees"** section.

To refresh the catalog with the latest boutique releases:
```bash
python3 scripts/update_substance_coffees.py
```

## Building
```bash
./gradlew testDebugUnitTest assembleDebug
```
The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
