# Little Gallery

A tiny, offline Android photo gallery.

- Lazy asynchronous thumbnail loading with a small in-memory cache.
- Browse photos or albums.
- Open photos full-screen.
- Select multiple photos and share them with Android's share sheet.
- Delete selected photos through Android's system confirmation (Android 11+).
- Android framework APIs only: no AndroidX or third-party libraries.
- No network permission, accounts, analytics, Gradle, Android Studio, or NDK.

## Build

Requires Java 17+, Android SDK Platform 35, and Build Tools 35.0.0.
Set `ANDROID_HOME` to your SDK (normally `$HOME/android-sdk`) and run:

```bash
bash build.sh
```

Output: `build/LittleGallery.apk`.

## Permissions

The app requests photo access using platform permissions appropriate to the Android version. Android 14+ can grant access to selected photos only. Images stay on the device and are never uploaded.

## Install

```bash
adb install -r build/LittleGallery.apk
```

Keep `build/debug.keystore` to install future builds as updates.