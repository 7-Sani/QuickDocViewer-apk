# QuickDocViewer

QuickDocViewer is a small, offline-first Android document viewer written in Kotlin with platform Views. It has no ads, tracking, storage permissions, network permission, or third-party document libraries.

## Features

- Opens PDF, DOCX, DOC, XLSX, XLS, CSV, and TXT files.
- Uses the Storage Access Framework, so the app does not request broad storage access.
- Shows PDF pages with background rendering and pinch-to-zoom.
- Parses DOCX and XLSX ZIP/XML content with the Android SDK and displays it in a WebView.
- Reads CSV and TXT files locally with bounded previews.
- Best-effort readable text extraction for legacy DOC and XLS files.
- Includes recent files using local SharedPreferences.
- Provides in-document search for text, DOCX, CSV, and spreadsheet previews where supported.
- Includes Share and Open with another app actions.
- Supports Android light and dark system themes.
- Handles oversized, corrupt, unsupported, and password-protected files with a friendly fallback.
- Release builds enable R8 and resource shrinking and produce a single universal pure-Kotlin/DEX APK with no native libraries.

## Project structure

```text
QuickDocViewer/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/quickdocviewer/
│       │   ├── MainActivity.kt
│       │   ├── ViewerActivity.kt
│       │   ├── data/
│       │   ├── parser/
│       │   ├── ui/
│       │   └── util/
│       └── res/values/
├── sample-files/
├── .github/workflows/build-apk.yml
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
└── settings.gradle.kts
```

## Build in Android Studio

1. Open the `QuickDocViewer` folder in Android Studio.
2. Allow Android Studio to sync Gradle and install Android SDK 35 if prompted.
3. Select the `app` configuration.
4. Choose a connected Android 8.0+ device or emulator.
5. Run the app.

## Build from the command line

From the `QuickDocViewer` folder:

```bash
./gradlew assembleRelease
```

The release APK is written under `app/build/outputs/apk/release/`. A debug build can be created with:

```bash
./gradlew assembleDebug
```

The GitHub Actions workflow installs Gradle 8.7 directly and runs `gradle testDebugUnitTest assembleDebug`, so it does not depend on `gradle-wrapper.jar`. The checked-in `gradlew` and `gradlew.bat` launchers are also available for local use and download Gradle 8.7 when a system Gradle installation is not available.

## Install on an Android phone

1. Build `assembleDebug` or `assembleRelease`.
2. On the phone, enable Developer options and USB debugging.
3. Connect the phone with USB and accept the debugging prompt.
4. Install the APK with Android Studio, or copy the APK to the phone and open it from Files.
5. If Android blocks a copied APK, allow installation from that file manager when prompted.

The app supports Android API 26 and newer. It does not request internet access, so parsing and viewing happen on the device.

## Sample files

The `sample-files/` folder contains one small PDF, DOCX, XLSX, CSV, and TXT document. Use Android Studio's Device File Explorer or copy them to a test device, then open them through the app's file picker.

## Known limitations

- Browser-style Android platform WebView output is used for DOCX and XLSX previews to keep the APK small.
- Complex Word fields, advanced styles, charts, formulas, macros, external links, and unsupported embedded formats are intentionally simplified.
- Legacy DOC and XLS parsing is best effort. A compatible office app is offered when readable extraction is not possible.
- Spreadsheet previews cap the initial display at 250 rows and 40 columns to keep large files responsive.
- PDF rendering depends on the Android platform `PdfRenderer`; encrypted PDFs cannot be opened without a password.
- No release APK is included when the build machine does not have Java, the Android SDK, or Gradle installed. GitHub Actions builds the debug APK remotely and fails if it is 20 MB or larger.
