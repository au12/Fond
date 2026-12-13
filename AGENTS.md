# Fond: notes for agents

Fond is a self-hosted recipe keeper: a Go server with SQLite (`cmd/`, `internal/`), a Svelte 5 web app (`web/`), and native phone apps (`apple/`, `android/`). It must stay fast, uncluttered and obvious: Adam's wife uses it every day, so fewer taps and no glitches beat new features. The README says what it does; this file says how to work on it.

## Releases

- **One version for everything.** `VERSION` at the top is the server's and both apps' version; there are no separate app versions. A release is that number changed, with its section at the top of `CHANGELOG.md` (`## vX.Y.Z — YYYY-MM-DD`), in one commit on `main`.
- **One workflow, `docker.yml`.** The first push whose version has no tag publishes the versioned image, creates the tag and the release `v<version>` with `Fond-<version>.apk` and `Fond-<version>.ipa` attached (the release fails if either is missing), takes the notes from the changelog section, and sends the iPhone build to TestFlight. Every push to `main` publishes `:latest`.
- **Between releases** a push runs only what it changed (path filters, plus commit headings `Android:` / `iPhone:` / `iPad:` / `iOS:` for shared-core changes; `[full ci]` runs everything), and each app built goes on its rolling prerelease `android-latest` / `ios-latest`. Those releases are kept and their files replaced in place, never deleted. They're always `--latest=false`.
- **TestFlight** gets releases and runs started by hand. A failed upload warns (in the run and the release notes) and doesn't block the release; a run started by hand re-uploads the current version. The API key needs the Admin role.
- **The Android updater** offers the newest non-prerelease `v…` release that has an `.apk`, compared by version number; testing builds are never offered.
- **Redoing a release:** a chat can't delete tags. Adam runs `gh release delete vX.Y.Z --cleanup-tag --yes -R au12/Fond`, then the next push or a run started by hand releases that version again.
- **Path filters are exact.** The `common` filter in `docker.yml` lists each `web/` file the core bundles; `mobile/core/test/paths.test.mjs` fails when a new import isn't listed.

## Phone apps: settled decisions

- **One source of truth for recipe maths.** The apps never reimplement ingredient parsing, conversions, weights, baker's percentages, step timers or shopping totals. They call `mobile/core` (the web app's own `web/src/lib`, bundled) through `FondCore.call(name, json)`: JavaScriptCore on iOS, QuickJS (Zipline) on Android. Code in `web/src/lib` that the core imports must stay free of Svelte state and browser APIs (see `weighing.ts`, `foodIcons.ts`). Changing those files rebuilds and re-releases both apps.
- **Native screens, Fond's look.** Fond's palette and type (Vollkorn, Figtree) on both platforms. iOS keeps the traditional look on iOS 26: `UIDesignRequiresCompatibility` is on, bars are opaque, no glassy materials. Adam dislikes Liquid Glass; don't add it.
- **Sign-in:** `POST /api/auth/login` (and `/api/auth/code`) with `"app": "<device>"` returns a token, stored in the Keychain (shared with the Share extension through `$(AppIdentifierPrefix)com.au12.fond.shared`) or Android's private storage. `POST /api/auth/logout` with the bearer token deletes it.
- **Recipes round-trip as raw JSON.** Both apps keep the server's recipe object and change only edited fields, so `extra` (roles, fixes, salt, starter) and anything newer survive a save from an older app.
- **Bundle IDs:** `com.au12.fond` on both platforms; the iOS extension is `com.au12.fond.share`. Permanent once the App Store record exists.
- **Per-device state:** cooking progress (ticks, scale) is kept on the device for a day, like the web app's localStorage. Timers are local notifications (iOS) and exact alarms (Android).
- **Offline:** the library, cookbooks, opened recipes, the shopping list and the plan are cached as JSON and shown at once; changes need the network.

## Testing

- `go test ./...`, `cd web && npm test`, `cd mobile/core && npm test`.
- Android: `./gradlew testDebugUnitTest` (runs the core in QuickJS on the JVM). CI also runs `TourTest` on an emulator against `mobile/scripts/demo-server.sh`, plus a monkey run.
- iPhone: CI runs `Tests/` (the core in JavaScriptCore) and `UITests/TourTests.swift` on a simulator against the demo server. Nothing on iOS can be compiled outside macOS, so check the iPhone jobs in the `Build and publish` workflow after changing Swift.
- Screenshots: the tours publish to the `screenshots-android` and `screenshots-ios` branches; the README links them.

## Open questions (Adam's call)

- Whether to bring the web-only screens to the apps: teaching Fond an ingredient (ResolveSheet), roles in the baker's formula, the full formula sheet, printing.
- A Play Store listing, which would change the update path (the in-app updater only suits sideloading).
