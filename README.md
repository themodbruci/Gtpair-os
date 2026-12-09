# GPTAIR OS

A minimalist native Android launcher (Kotlin). Live clock + date, searchable auto-detecting app drawer,
customizable shortcut dock, smooth animations, quick access to Android settings.

- Package: `com.gptair.os` | minSdk 26 (Android 8.0) | targetSdk 34 | AGP 8.5.2 | Gradle 8.7 | Kotlin 1.9.24 | JDK 17

## Build the APK from your phone (GitHub Actions)

1. In Chrome, sign in at github.com and create a new repository (e.g. `gptair-os`).
2. Get these project files into the repository root (the folder containing `settings.gradle.kts`,
   `app/` and `.github/`). See the options in the chat reply (Codespaces or manual file creation).
3. Open the repo -> **Actions** tab. The "Build GPTAIR OS APK" workflow runs on every push to `main`.
   You can also start it with **Run workflow**. If asked, tap "I understand my workflows, enable them".
4. Wait ~4-8 minutes for a green check. Tap the run.
5. Scroll to **Artifacts** and tap **GPTAIR-OS-app-debug**. It downloads a ZIP containing `app-debug.apk`.
6. Open the ZIP in your Files app and extract it (Files by Google can do this).

## Install

1. Tap `app-debug.apk`. If Android blocks it, tap **Settings** and allow "Install unknown apps" for the app
   you are opening it from (Chrome / Files), then go back and tap Install.
2. If Play Protect warns about an unrecognised app, choose **Install anyway** (debug-signed, not from the Play Store).
3. Press Home. Choose **GPTAIR OS** and **Always**.
   Or: Settings -> Apps -> Default apps -> Home app -> GPTAIR OS.
4. To go back to your old launcher, use the same Home app setting.

## Using it

- Swipe up (or tap "swipe up") for the app drawer. Type to filter. Press Go on the keyboard to open the first result.
- Swipe down on the handle bar (or press Back) to close the drawer.
- Long-press an app in the drawer: add to shortcuts, App info, Uninstall.
- Home shortcuts (up to 5): tap `+` to add, long-press a shortcut to remove it.
- Long-press empty home space: add shortcut, wallpaper, Android settings, default home app.
- The gear in the top right opens Android Settings.
