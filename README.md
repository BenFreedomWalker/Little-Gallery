# Little Gallery

A tiny, offline Android photo gallery.

- Browse photos available to the app on the device.
- Compact thumbnail grid; tap a photo to view it.
- Android framework APIs only: no AndroidX or third-party libraries.
- No network permission, accounts, analytics, Gradle, Android Studio, or NDK.

## Build

Requires Java 17+, Android SDK Platform 35, and Build Tools 35.0.0.
Set `ANDROID_HOME` to your SDK (normally `$HOME/android-sdk`) and run:

```bash
bash build.sh
```

Output: `build/LittleGallery.apk`.

The script directly invokes AAPT2, javac, D8, zipalign, and apksigner.

## Permissions

The app requests photo access using the platform permissions appropriate to the Android version. Android 14+ can grant access to selected photos only. Images stay on the device and are never uploaded.

## Install

```bash
adb install -r build/LittleGallery.apk
```

The generated keystore is a local development key. Keep `build/debug.keystore` if you want to install future builds as updates over this build. Do not use this key for a public release.
