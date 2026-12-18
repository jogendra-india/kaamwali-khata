# Kaamwali Khata

A simple Android app to keep the khata of household helpers: maid, cook, driver, milk and paper vendors.
Mark who came today in one tap, and on payday see exactly what to pay, with a slip you can send on WhatsApp.

- English and Hindi (Devanagari), chosen on first open.
- Everything stays on the phone. No login, no server, no ads, no analytics.
- Built with Kotlin, Jetpack Compose and Room.

## Download the APK

Every push to `main` builds the app on GitHub Actions.

- **Latest release:** [Releases page](https://github.com/jogendra-india/kaamwali-khata/releases/latest). Open it on the phone and tap the `.apk` file.
- **Any build:** open the [Actions tab](https://github.com/jogendra-india/kaamwali-khata/actions), pick a run, and download the `kaamwali-khata-apk` artifact.

Android asks to allow installs from this source the first time.

## Signing

The workflow uses the same secret names as the Yaad app:

| Secret | What it holds |
|---|---|
| `KEYSTORE_BASE64` | the `.jks` keystore, base64-encoded |
| `KEYSTORE_PASSWORD` | the keystore password |
| `KEY_ALIAS` | the key alias |
| `KEY_PASSWORD` | the key password |

Secrets belong to one repository, so add these four under **Settings → Secrets and variables → Actions** in this repo.
With them, CI builds a release-signed APK. Without them, it builds a debug-signed APK.
Never commit a keystore or a password to this repo.

Changing from debug to release signing means uninstalling the debug build once, because Android refuses an update signed with a different key. Export a backup first (Settings → Backup and restore).

## Screens

| Spec | Screen |
|---|---|
| S1 | Language |
| S2 | Add or edit a helper (three required fields) |
| S3 | Today: one-tap Came / Didn't come / Half day, vendor quantity steppers |
| S5 | Person: month calendar, running total, advances and bonus |
| S8 | Pay salary: line-by-line maths, cash or UPI, celebration |
| S9 | Salary slip: Hindi or English, WhatsApp, share, copy |
| S10 | Month: everyone's total, paid and pending |
| S11 | Settings: language, reminder time, payday, lock, chime |
| S12 | Past helpers |
| S13 | Backup: export and import a JSON file |

## Project layout

- `payroll/` is a pure Kotlin module with the salary rules. It has no Android code, so its tests run fast.
- `app/` holds the Room database, repository, reminders (WorkManager) and Compose UI.
- `.github/workflows/build-apk.yml` runs the tests, builds the APK and publishes a release.

Build locally with `./gradlew :payroll:test :app:testDebugUnitTest assembleDebug` (JDK 17).

## Tests

- `payroll` (13 tests): the spec's worked examples E1 to E8, a full month with no taps (AC-6), a random-month check that the pay lines always add up (AC-13), carry-in and overpayment.
- `RepositoryTest` (10 tests, Robolectric, in-memory Room): absent and undo (AC-7), confirm-all (AC-11), partial payment and overpayment (AC-15), advance recovery, reopening a paid month (AC-16), helper left (AC-17), export then import with a checksum of every table (AC-21), and no delete after settlement.
- `AppSmokeTest`: opens the real app, adds a helper with three inputs (AC-2) and marks one absence (AC-7).

## Choices made while building

- Dependency wiring is by hand (`AppContainer`); no Hilt.
- The celebration petals are drawn on a Canvas instead of Lottie, to keep the APK small.
- Avatars are emoji, so there are no image assets.
- Reordering uses up and down arrows instead of drag.
- Asking to reopen a paid month is a banner in the sheet. The only dialogs are Delete, Import and Wipe (AC-27).
- Overpaying becomes a negative carry into next month.
- Half-litre packets are stored as litres, with a 0.5 step.
- Help is a short in-app note. There is no WhatsApp support link and no "rate the app" prompt yet.
- The monthly recap is a dialog with Next and Close.

## Not built yet

- Screenshot tests for both languages and themes (AC-28).
- Macrobenchmark for cold start and scrolling (AC-32), and crash reporting (AC-33).
- Automated accessibility checks (AC-23, AC-26) and the manual first-user study (AC-5).
- PDF slip, recap picture share, Play Store listing.
- Sync between two phones. This would need a backend (for example Firebase Auth and Firestore) and is planned for phase 2. The MVP needs no backend.

See [PRIVACY.md](PRIVACY.md) for what the app stores.
