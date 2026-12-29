# ALI PDF Scanner

**ALI PDF Scanner** is a fast, private native Android document scanner and PDF reader built with Kotlin, Jetpack Compose, and Material 3. It supports both **English** and **Bengali** languages and works cleanly offline for reading, scanning, converting, merging, and splitting PDF documents.

---

## Features

### PDF Reader
- Smooth page rendering with **vertical** and **horizontal** reading modes
- Pinch-to-zoom and double-tap zoom with crisp high-resolution re-rendering
- **Night mode** reading toggle and automatic resume from last read page
- **Password-protected PDF** support (temp-file backed via PdfBox-Android; passwords stay in memory only and temporary decrypted files are deleted on close and on every app start)

### Library & Navigation
- Clean cobalt-blue and white Material 3 design with **Light**, **Dark**, and **System** theme support
- 3-tab bottom navigation bar: **Home**, **Tools**, and **Favorites**
- Home quick-action shortcuts: **ID Card**, **Image to Text**, **Scan Photo**, and **Import Files**
- Capsule filter switcher: **All Files**, **Recent**, and **Scanned**
- Search, sort (name, date, size), favorite, rename, delete (`DocumentsContract`), share (`FileProvider`), and `ACTION_VIEW` support for opening external PDFs

### Scanning & PDF Tools
- **Camera Scan to PDF**: Multi-page scanning using Google ML Kit Document Scanner when the Play Services dynamic module is ready, with automatic instant fallback to a built-in **CameraX Scanner** (back/front camera fallback, safe flash toggle, crop trim, rotation, enhancement filters, page reordering, and zero-permission Gallery import)
- **ID Card Scan**: Capture or import both sides of an ID card and export them onto a single printable A4 PDF (stacked or side-by-side)
- **Image to Text (OCR)**: On-device text extraction powered by ML Kit Text Recognition *(offline model supports English/Latin script only; Bengali script recognition is not included)*
- **Import Images to PDF**: Zero-permission Android Photo Picker (`PickMultipleVisualMedia`) with page size (`A4`, `Letter`, `Fit`), quality presets, rotation, and ordering
- **Merge PDF**: Combine two or more PDFs in custom order, including password-protected files
- **Split PDF**: Extract pages into one PDF, split by comma-separated ranges, or export every page individually

### Onboarding, Connectivity & Localization
- **New User Feature Tour**: 5 swipeable welcome slides written in simple English with **Skip**, **Next**, and **Get Started** buttons, plus **Replay App Tour** in **Settings**
- **Offline Internet Prompt**: Monitors real network status using `ConnectivityManager` and shows a dismissible reminder to turn on Wi-Fi or mobile data when offline—all offline PDF tools remain usable
- **Per-App Language**: Instant English and Bengali switching via `AppCompatDelegate`

---

## Tech Stack

- **Language & UI**: Kotlin `2.4.21`, Jetpack Compose (`BOM 2026.06.01`), Material 3, edge-to-edge layout
- **SDK Targets**: `minSdk = 24`, `targetSdk = 36`, `compileSdk = 37`
- **Architecture**: MVVM with `ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`, and manual `AppContainer` dependency injection
- **Storage**: Room `2.7.0` (schema v2 with non-destructive `MIGRATION_1_2`) and DataStore Preferences `1.1.7`
- **PDF Engine**: `pdfbox-android 2.0.27.0` (temp-file mode) + Android `PdfRenderer`
- **Scanning & OCR**:
  - `play-services-mlkit-document-scanner 16.0.0` (checked with Play Services `ModuleInstall` before launch)
  - CameraX `1.5.0` (`core`, `camera2`, `lifecycle`, `view`)
  - `com.google.mlkit:text-recognition 16.0.1`
- **Ads & Consent**: Google Mobile Ads SDK `25.6.0` (official **test** IDs) + User Messaging Platform (UMP) `4.0.0`
- **Testing**: JUnit `4.13.2`, Coroutines Test `1.10.2`, Robolectric `4.16.1`

---

## Privacy, Security & Policy Notes

- **Zero broad media permissions**: Image selection uses Android's zero-permission Photo Picker; PDF picking uses SAF (`OpenDocument` / `OpenMultipleDocuments`).
- **Camera permission**: Requested at runtime only when the built-in CameraX scanner is opened.
- **Temporary file cleanup**: Decrypted PDF scratch files and temporary scan images are deleted when closing screens and purged on every app launch.
- **Encrypted PDFs**: Thumbnails are never generated or cached for password-protected PDFs.
- **Backup exclusions**: `saved_pdfs`, `thumbnails`, and the local database are excluded from Android auto-backup.
- **Ads placement**: Banner ads appear on the **Home** tab only, with interstitials shown at most every 3rd PDF close (never inside the reader or any tool). UMP consent runs before ad initialization and checks `canRequestAds()` even if the consent update fails.

---

## Build & Test

- **Application ID**: `com.aistudio.alipdf.xkrtmv`
- **Debug Build**:
  ```bash
  ./gradlew :app:assembleDebug
  ```
- **Unit & Robolectric Tests**:
  ```bash
  ./gradlew :app:testDebugUnitTest --no-daemon
  ```

---

## Pre-Release Checklist

- Replace the official Google AdMob **test App ID** (`AndroidManifest.xml`) and **test Ad Unit IDs** with your production AdMob IDs before publishing to Google Play.
- Test camera capture, flash, Photo Picker, password-protected PDFs, merge/split, and internet connectivity prompts on a physical Android device.
- Keep **English** (`values/strings.xml`) and **Bengali** (`values-bn/strings.xml`) string keys synchronized when adding new UI text.
- Note that offline OCR currently recognizes **English/Latin** text only.
