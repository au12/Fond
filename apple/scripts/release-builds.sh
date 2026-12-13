#!/bin/sh
# Builds the iPhone and iPad app into the repository's top folder:
#   Fond-<version>-b<build>.ipa   unsigned (AltStore or Sideloadly sign it with your Apple ID)
#
# With APPLE_TEAM_ID and an App Store Connect API key (APPLE_API_KEY_ID, APPLE_API_ISSUER_ID,
# APPLE_API_KEY_P8 as base64), and UPLOAD_TESTFLIGHT=true, it is also signed and uploaded to
# TestFlight. See apple/README.md.
#
# Needs: VERSION, BUILD_NUMBER; run from anywhere after `xcodegen generate`.
set -eu
cd "$(dirname "$0")/.."
top="$(cd .. && pwd)"
tmp="${RUNNER_TEMP:-$(mktemp -d)}"
: "${VERSION:?VERSION is required}"
: "${BUILD_NUMBER:?BUILD_NUMBER is required}"
common="MARKETING_VERSION=$VERSION CURRENT_PROJECT_VERSION=$BUILD_NUMBER"

echo "== Unsigned .ipa"
# shellcheck disable=SC2086
xcodebuild archive -project Fond.xcodeproj -scheme Fond -destination generic/platform=iOS \
  -archivePath "$tmp/Fond.xcarchive" CODE_SIGNING_ALLOWED=NO $common -quiet
rm -rf "$tmp/ipa" && mkdir -p "$tmp/ipa/Payload"
cp -R "$tmp/Fond.xcarchive/Products/Applications/Fond.app" "$tmp/ipa/Payload/"
(cd "$tmp/ipa" && zip -qry "$top/Fond-$VERSION-b$BUILD_NUMBER.ipa" Payload)
ls -la "$top"/Fond-*.ipa

signed=false
if [ -n "${APPLE_TEAM_ID:-}" ] && [ -n "${APPLE_API_KEY_ID:-}" ] && [ -n "${APPLE_API_ISSUER_ID:-}" ] && [ -n "${APPLE_API_KEY_P8:-}" ] && [ "${UPLOAD_TESTFLIGHT:-false}" = true ]; then
  echo "== Signed, to TestFlight"
  key="$tmp/AuthKey_$APPLE_API_KEY_ID.p8"
  printf '%s' "$APPLE_API_KEY_P8" | base64 --decode > "$key"
  auth="-allowProvisioningUpdates -authenticationKeyPath $key -authenticationKeyID $APPLE_API_KEY_ID -authenticationKeyIssuerID $APPLE_API_ISSUER_ID"
  cat > "$tmp/export.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>method</key><string>app-store-connect</string>
  <key>destination</key><string>upload</string>
  <key>signingStyle</key><string>automatic</string>
  <key>teamID</key><string>$APPLE_TEAM_ID</string>
  <key>manageAppVersionAndBuildNumber</key><false/>
</dict>
</plist>
PLIST
  # A failed upload warns and doesn't block the release; a run started by hand uploads again.
  # shellcheck disable=SC2086
  if xcodebuild archive -project Fond.xcodeproj -scheme Fond -destination generic/platform=iOS \
       -archivePath "$tmp/Fond-signed.xcarchive" DEVELOPMENT_TEAM="$APPLE_TEAM_ID" CODE_SIGN_STYLE=Automatic $auth $common -quiet \
     && xcodebuild -exportArchive -archivePath "$tmp/Fond-signed.xcarchive" -exportOptionsPlist "$tmp/export.plist" -exportPath "$tmp/export" $auth; then
    signed=true
  else
    echo "::warning::The TestFlight upload failed. Is an iPhone or iPad registered with the team, and does the App Store Connect record exist? Start the workflow by hand to try again."
  fi
fi
[ -n "${GITHUB_OUTPUT:-}" ] && echo "signed=$signed" >> "$GITHUB_OUTPUT"
exit 0
