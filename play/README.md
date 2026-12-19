# Play Store listing pack

Everything needed to fill in the Play Console listing for Kaamwali Khata. Nothing here has been submitted.

## Text

The listing text is in [`fastlane/metadata/android`](../fastlane/metadata/android), in the folder layout that `fastlane supply` reads. You can also copy and paste it into Play Console.

| Field | Limit | English | Hindi |
|---|---|---|---|
| App name | 30 | [title.txt](../fastlane/metadata/android/en-US/title.txt) | [title.txt](../fastlane/metadata/android/hi-IN/title.txt) |
| Short description | 80 | [short_description.txt](../fastlane/metadata/android/en-US/short_description.txt) | [short_description.txt](../fastlane/metadata/android/hi-IN/short_description.txt) |
| Full description | 4000 | [full_description.txt](../fastlane/metadata/android/en-US/full_description.txt) | [full_description.txt](../fastlane/metadata/android/hi-IN/full_description.txt) |

Default language: English (United States), en-US. Add Hindi, hi-IN, as a translation.

## Keywords

Play has no keyword field. It reads the title and descriptions, which already use these words:

maid salary, kaamwali, bai salary, maid attendance, household staff, cook salary, driver salary, milk hisaab, doodh hisaab, salary slip, advance, khata, hisaab kitaab, haazri, कामवाली, सैलरी, हाज़िरी, दूध का हिसाब, वेतन पर्ची

## Graphics

| Asset | Required size | File |
|---|---|---|
| App icon | 512 × 512 PNG, 32-bit | [graphics/icon-512.png](graphics/icon-512.png) |
| Feature graphic | 1024 × 500 PNG or JPEG, no transparency | [graphics/feature-graphic-1024x500.png](graphics/feature-graphic-1024x500.png) |
| Phone screenshots | 2 to 8, 16:9 or 9:16, each side 320 to 3840 px | [screenshots/](screenshots) |

Feature graphic spec: teal background (#0E7C7B), the app icon on the left, "Kaamwali Khata" in white Mukta Bold, "कामवाली खाता" in marigold (#F4A300), and the line "Haazri aur salary ka hisaab, ek tap mein." Keep important content away from the outer 15%, because Play can crop it. [`make_graphics.py`](graphics/make_graphics.py) redraws both images (Pillow with libraqm, run from the repo root: `python3 play/graphics/make_graphics.py app/src/main/res/font play/graphics`).

The listing screenshots are 1080 × 1920 (exactly 9:16) and were taken on an Android emulator (Pixel 2 profile) with fake sample helpers: Today, Person, Pay, Slip and Month. Upload the `en_*` images to the English listing and the `hi_*` images to the Hindi listing. The `ScreenshotTest` unit test still draws 1080 × 2160 shots for every GitHub release, but Play wants 9:16, so use the emulator ones for the listing. `pdf_slip_*.png` show the PDF slip and are not for the listing.

## Store settings

- **App or game:** App
- **Category:** Finance (Productivity also fits)
- **Free or paid:** Free
- **Ads:** No ads
- **Contact email:** your developer email (required by Play)
- **Privacy policy URL:** https://jogendra-india.github.io/jd-labs-apps/kaamwali-khata/privacy/

## App content answers

These match how the app works today. Check them again if the app changes.

- **Target audience:** 18 and over. Not designed for children.
- **Content rating questionnaire:** category Utility, Productivity, Communication or Other; answer No to violence, sexual content, language, controlled substances, gambling and user-generated content. Expected rating: Everyone / 3+.
- **Data safety:**
  - Does the app collect or share user data? **No.** Everything stays on the phone, and nothing is sent to the developer or any server.
  - Data is shared only when the user taps Send or Share and picks an app; Play doesn't count that as sharing by the developer.
  - Encryption in transit: not applicable (no network use).
  - Deletion: users can delete all data in Settings → Delete all data, or by uninstalling.
- **News app:** No. **Government app:** No. **Financial features:** No (the app records payments but doesn't move money). **Health:** No.
- **Permissions:** notifications (reminders), run at startup (to restore reminders after a reboot), biometric (optional lock).

## Before the first upload

1. Build and sign on the local machine, never on CI: `D:\Android\build-app.ps1 kaamwali -Release` makes the signed APK and the Play AAB in `D:\Android\out\`. The key stays outside git in `D:\Repos\kaamwali-signing\`, which also keeps the last versionCode. CI keeps building debug APKs and running the tests.
2. Enrol in Play App Signing with this same key (Key management → Change key → export with PEPK), so the Play build and the GitHub APK share one signature. Keep a backup of the signing folder.
3. New personal developer accounts must run a closed test with at least 12 testers for 14 days before going to production.
