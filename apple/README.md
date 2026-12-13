# Fond for iPhone and iPad

A native app (Swift, SwiftUI) for your Fond server, with a Share extension so Safari's share sheet can save a recipe. Bundle ID `com.au12.fond` (the extension is `com.au12.fond.share`), iOS 17 and later. It keeps the traditional iOS look on iOS 26 (no Liquid Glass, via `UIDesignRequiresCompatibility`). It has Fond's version (the `VERSION` file at the top of the repository) and comes with each Fond release; what changed is in [../CHANGELOG.md](../CHANGELOG.md); how it reads recipes is in [../mobile/README.md](../mobile/README.md).

## TestFlight: what's needed once

CI signs each release (and each run started by hand) and uploads it to TestFlight as soon as these exist:

1. **The App Store Connect record.** [App Store Connect](https://appstoreconnect.apple.com) → Apps → + → New App: iOS, name "Fond" (if the name is taken, something like "Fond Recipes"; the home-screen name stays "Fond"), bundle ID `com.au12.fond` (register it first under Certificates, Identifiers & Profiles → Identifiers if it isn't offered), SKU `fond`. CI registers the Share extension's `com.au12.fond.share` itself.
2. **The secrets**, the same four names DogEar uses (github.com/au12/Fond → Settings → Secrets and variables → Actions): `APPLE_TEAM_ID`, `APPLE_API_KEY_ID`, `APPLE_API_ISSUER_ID`, `APPLE_API_KEY_P8` (the `.p8` file, base64'd or pasted as-is). The key must have the **Admin** role: Xcode's cloud signing won't make an App Store distribution certificate for any other ("Cloud signing permission error"). One team key works for every app, so DogEar's can be reused.
3. **A registered device.** Apple won't sign the first build until at least one iPhone or iPad is registered with the team (Certificates, Identifiers & Profiles → Devices). Until then the upload fails with a warning and the release still goes out with the unsigned `.ipa`.
4. **Testers.** In TestFlight, add yourself and the household to an internal group; each release then arrives in the TestFlight app on its own, once Apple has processed it (usually 5–30 minutes).

The build number is the workflow's run number, so it always goes up. A failed upload warns in the run and in the release notes, and doesn't stop the release; fix the cause and start the workflow by hand (Actions → Build and publish → Run workflow) to upload the same version.

## Releases

- Every push to `main` that touches `apple/`, `mobile/` or the web app files the shared core is bundled from runs the iPhone jobs in `.github/workflows/docker.yml`: an unsigned `.ipa` put on the rolling prerelease `ios-latest` (the release stays and its file is replaced), and on a simulator the shared core's tests in JavaScriptCore (`Tests/`) and a tour through every screen (`UITests/`) with screenshots, published to the `screenshots-ios` branch for the README.
- A new number in the top-level `VERSION` (with its section in `CHANGELOG.md`) makes the Fond release `v<version>` with `Fond-<version>.ipa` attached, and sends that build to TestFlight. CI passes the version to Xcode, so `MARKETING_VERSION` in `project.yml` stays `0.0.0`.
- Commits headed `iPhone:`, `iPad:` or `iOS:` that change only the shared core skip the Android jobs (and `Android:` skips these); `[full ci]` in a commit message runs everything.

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
