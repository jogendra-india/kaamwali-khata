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

Release builds are signed on the developer's machine only. CI never holds the key, so the GitHub release APK is debug-signed and is meant for quick testing.

- Key: `kaamwali-release.p12` (alias `kaamwali`), kept outside git in a separate signing folder with its passwords and the last versionCode used. Never commit a keystore or a password.
- Build: `D:\Android\build-app.ps1 kaamwali -Release` runs the tests, then makes the signed APK and the Play AAB with the next versionCode.
- `app/build.gradle.kts` reads the key from `KHATA_KEYSTORE`, `KHATA_KEYSTORE_PASSWORD`, `KHATA_KEY_ALIAS` and `KHATA_KEY_PASSWORD`; without them a release build is unsigned.

A debug build cannot be updated by a release-signed one: uninstall once (export a backup first, Settings → Backup and restore).

## Screens

| Spec | Screen |
|---|---|
| S1 | Language |
| S2 | Add or edit a helper (three required fields) |
| S3 | Today: one-tap Came / Didn't come / Half day, vendor quantity steppers |
| S5 | Person: month calendar, running total, advances and bonus, pay changes over time |
| S8 | Pay salary: line-by-line maths, cash or UPI, a button that opens your UPI app with her UPI ID and the amount filled in, celebration |
| S9 | Salary slip: Hindi or English, as a WhatsApp message or a PDF, share, copy |
| S10 | Month: everyone's total, paid and pending |
| S11 | Settings: language, homes (add a second home such as the parents' house), reminder time, payday, lock, chime, crash report |
| S12 | Past helpers |
| S13 | Backup: export and import a JSON file; two phones, one khata (send the khata to the other phone and combine it there) |
| Widget | Home-screen widget: today's helpers and an Everyone came button |
| Recap | Monthly recap with a Share as picture button |

## Project layout

- `payroll/` is a pure Kotlin module with the salary rules. It has no Android code, so its tests run fast.
- `app/` holds the Room database, repository, reminders (WorkManager) and Compose UI.
- `.github/workflows/build-apk.yml` runs the tests, builds the APK and publishes a release.

Build locally with `./gradlew :payroll:test :app:testDebugUnitTest assembleDebug` (JDK 17).

## Tests

- `payroll` (13 tests): the spec's worked examples E1 to E8, a full month with no taps (AC-6), a random-month check that the pay lines always add up (AC-13), carry-in and overpayment.
- `RepositoryTest` (10 tests, Robolectric, in-memory Room): absent and undo (AC-7), confirm-all (AC-11), partial payment and overpayment (AC-15), advance recovery, reopening a paid month (AC-16), helper left (AC-17), export then import with a checksum of every table (AC-21), and no delete after settlement.
- `AppSmokeTest`: opens the real app, adds a helper with three inputs (AC-2), checks Save stays off until the form is complete (AC-4), checks milk starts at 1 litre (AC-3) and marks one absence (AC-7).
- `ScreenshotTest` (AC-28, AC-26, AC-23): draws 12 screens in English and Hindi, light and dark, at 360 dp, and again on a 320 dp phone with text at 1.3x. It fails if any text is cut off, a word breaks across lines, a button has no name for TalkBack, a zero amount shows a minus sign, or anything you tap other than a calendar day is under 56 dp. It also draws the PDF slip's page. Each release has the images and a tap-size report as `kaamwali-khata-screenshots.zip`.
- `ContrastTest` (AC-23): every text colour is at least 4.5:1 on every surface in both themes, and body text is at least 16 sp.
- `StringsTest`: every English string has a Hindi one with the same placeholders, Hindi has no stray English words, and no string has "()", escaped HTML, a doubled word or words about a lost streak (AC-1, AC-31).
- `TextsTest`: unit words ("1 litre", "19 litres", "3 packets"), day counts, reminder names past three, and month totals that never show an overpayment as due.
- `CrashLogTest`: the crash log records, counts, trims and clears.
- `UpiAndMigrationTest`: the UPI pay link, which UPI IDs are accepted, the UPI ID in the backup, and a version 1 database upgrading to version 2 with every helper kept.
- `FamilyMergeTest`: a new phone joins the khata from a file, changes travel both ways, the later change to the same day wins on both phones, deletes travel, and a month settled on both phones is paid once.
- `RepositoryTest` also checks a second home keeps its own helpers and that both homes go into one backup.

## PDF slip

On the slip screen, **Send as PDF** makes a one-page A5 slip in the chosen language, drawn with the Mukta font so Hindi shows correctly, and opens WhatsApp with it (or the share sheet when WhatsApp isn't installed). [Sample](play/screenshots/pdf_slip_hi.png).

## Crash reports

Crash reporting needs no account and no keys. When the app crashes, the error, app version and phone model are saved in a small file on the phone (the newest 64 KB). **Settings → Crash report** shows how many crashes were recorded and can share the file, so a user can send it on WhatsApp or email. It never holds helpers' names or money.

Firebase Crashlytics would collect crashes automatically, but it needs a Firebase project, a `google-services.json` file and a change to the privacy answers, because data would leave the phone. It isn't wired in. If you want it later: create a Firebase project, add the Android app `com.kaamwalikhata.app`, download `google-services.json`, and store it as a repo secret for CI to write before the build.

## Play Store

The listing pack is in [`play/`](play/README.md): title and descriptions in English and Hindi, keywords, icon, feature graphic, screenshots, store settings and the Data safety answers. Nothing has been submitted.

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

- Live sync between phones, phone login and automatic cloud backup. These need a server and an account (for example Firebase Auth and Firestore). For now two phones share the khata by sending a file (Backup, Two phones, one khata).
- The Parivaar paid plan and referrals. They need Google Play billing and a Play Console listing.
- Marathi, Telugu, Tamil, Bengali and Kannada. The spec asks for a native speaker to check each one first.
- A custom pay cycle (for example the 15th to the 14th). Every month is still the calendar month.
- An app for the helper herself.
- Calendar days are 56 dp tall but about 46 dp wide on a 360 dp phone, because seven fit across.
- Macrobenchmark for cold start and scrolling (AC-32), the crash-free rate from a closed test (AC-33) and the first-user study (AC-5). These need real phones and people.

See [PRIVACY.md](PRIVACY.md) for what the app stores.
