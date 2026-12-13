# Fond for Android

A native app (Kotlin, Jetpack Compose) for your Fond server. Package `com.au12.fond`, Android 8.0 and later. What it does is in [CHANGELOG.md](CHANGELOG.md); how it reads recipes is in [../mobile/README.md](../mobile/README.md).

## Install

Download the APK from the newest [android-v… release](https://github.com/au12/Fond/releases?q=android-v&expanded=true) and open it (Android asks once to allow installs from your browser). After that, the app checks for a newer released version once a day and shows an update button in Settings (and a small icon in the library) when there is one. The rolling [android-latest](https://github.com/au12/Fond/releases/tag/android-latest) prerelease has the newest build from `main`, for trying changes before they're released; the app never offers it.

## Releases

- Every push to `main` that touches `android/`, `mobile/` or the web app's recipe code (`web/src/lib`, `web/src/data`) runs `.github/workflows/android.yml`: the shared core's tests, the app's unit tests, a signed release APK, and the rolling prerelease `android-latest` with that APK (`Fond-<version>-b<build>.apk`; the release stays and its file is replaced). A new number in `android/VERSION` makes the release `android-v<version>`, which is what the app offers as an update. The exact list of web files the core is built from is in the workflow's path filter, and `mobile/core/test/paths.test.mjs` fails if an import is added without it.
- Changing the number in `android/VERSION` (with its section at the top of `CHANGELOG.md`) also makes a permanent release, `android-v<version>`, with those notes.
- The version code is `(major·10000 + minor·100 + patch)·1000 + build`, the build being the workflow's run number, so each build installs over the one before.
- In parallel, a job starts a server with the demo recipes, runs a tour through every screen on an emulator (`app/src/androidTest/.../TourTest.kt`), takes screenshots, and then a few thousand random taps; crashes or hangs fail it. The screenshots go to the `screenshots-android` branch, which the README uses.

## Signing

Without secrets, CI signs with the development key in `app/debug.keystore` (public, so anyone could sign an APK that updates yours; install only from this repository's releases). For a real key, once:

```sh
keytool -genkeypair -v -keystore fond-release.jks -alias fond -keyalg RSA -keysize 4096 -validity 36500
base64 -w0 fond-release.jks   # macOS: base64 -i fond-release.jks
```

and add these repository secrets (Settings → Secrets and variables → Actions): `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` (`fond`), `ANDROID_KEY_PASSWORD`. The same names as DogEar's, so the same key can be reused. Switching keys means uninstalling the development-key build once.

## Building it yourself

```sh
(cd ../mobile/core && npm ci && npm run build)   # the shared core, into app/src/main/assets
./gradlew testDebugUnitTest assembleDebug          # JDK 17+ and the Android SDK (platform 36)
```

`app/src/test/.../CoreTest.kt` runs the shared core in QuickJS on the JVM and checks the app's decoding of it.

## Not in the app yet

Teaching Fond an ingredient it can't weigh, choosing how a line counts in the baker's formula, the full formula sheet, printing, imports from other apps, users, and two-step setup are on the web (Settings → More settings on the web). The share target saves links and text; sharing a photo to import it isn't there yet.
