# Fond for iPhone and iPad

A native app (Swift, SwiftUI) for your Fond server, with a Share extension so Safari's share sheet can save a recipe. Bundle ID `com.au12.fond` (the extension is `com.au12.fond.share`), iOS 17 and later. It keeps the traditional iOS look on iOS 26 (no Liquid Glass, via `UIDesignRequiresCompatibility`). What it does is in [CHANGELOG.md](CHANGELOG.md); how it reads recipes is in [../mobile/README.md](../mobile/README.md).

## TestFlight: what's needed once

CI builds and uploads every push that touches the app, as soon as these exist:

1. **The App Store Connect record.** [App Store Connect](https://appstoreconnect.apple.com) → Apps → + → New App: iOS, name "Fond" (if the name is taken, something like "Fond Recipes"; the home-screen name stays "Fond"), bundle ID `com.au12.fond` (register it first under Certificates, Identifiers & Profiles → Identifiers if it isn't offered), SKU `fond`.
2. **The secrets**, the same four DogEar uses (Fond repository → Settings → Secrets and variables → Actions): `APPLE_TEAM_ID`, `APPLE_API_KEY_ID`, `APPLE_API_ISSUER_ID`, `APPLE_API_KEY_P8` (the `.p8` key, base64). The API key needs the App Manager role so CI can register the extension's identifier and make the profiles.
3. **A registered device.** Apple won't sign the first build until at least one iPhone or iPad is registered with the team (Certificates, Identifiers & Profiles → Devices). Until then the upload fails with a warning and the release still goes out unsigned.
4. **Testers.** In TestFlight, add yourself (and your wife) to an internal group; each released version then arrives in the TestFlight app on its own.

The build number is the workflow's run number, so it always goes up. Without the secrets, CI still builds an unsigned `.ipa` (on the `ios-latest` release) for AltStore or Sideloadly.

## Releases

- Every push to `main` that touches `apple/`, `mobile/` or the web app's recipe code (`web/src/lib`, `web/src/data`) runs `.github/workflows/ios.yml`: the shared core's tests, the app built, and the rolling prerelease `ios-latest` with the unsigned `.ipa` (the release stays and its file is replaced).
- A new number in `apple/VERSION` makes the release `ios-v<version>` and, when the secrets are set, sends that build to TestFlight. To send a build between releases, start the workflow by hand (Actions → iPhone app → Run workflow). A failed upload warns and doesn't stop the release.
- Changing the number in `apple/VERSION` (with its section at the top of `CHANGELOG.md`) also makes a permanent release, `ios-v<version>`. Change `MARKETING_VERSION` in `project.yml` to match; CI passes the VERSION file's number either way.
- In parallel, a job starts a server with the demo recipes and runs the app on an iPhone simulator: the shared core's tests in JavaScriptCore (`Tests/`) and a tour through every screen (`UITests/`) with screenshots, published to the `screenshots-ios` branch for the README.

## Building it yourself

```sh
(cd ../mobile/core && npm ci && npm run build)   # the shared core, into Resources/core.js
brew install xcodegen && xcodegen generate         # Fond.xcodeproj (not kept in git)
open Fond.xcodeproj
```

Pick your team under Signing for both targets (Fond and FondShare). The app and the extension share the server address and sign-in through a keychain group (`<team>.com.au12.fond.shared`); a build without signing keeps it to the app, so the share sheet asks you to sign in.

## Settings → Debug log

Switch it on to note errors in a file, and send the file from the same screen if something goes wrong.

## Not in the app yet

Teaching Fond an ingredient it can't weigh, choosing how a line counts in the baker's formula, the full formula sheet, printing, imports from other apps, users and two-step setup are on the web (Settings → More settings on the web). After saving from the share sheet, opening the recipe means switching to the app (iOS doesn't let a share extension open its app).
