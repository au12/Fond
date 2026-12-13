#!/bin/sh
# Builds the iPhone and iPad app into the repository's top folder:
#   Fond-<version>.ipa           for a release (RELEASE=true)
#   Fond-<version>-b<build>.ipa  for the rolling testing build
# Both are unsigned: AltStore or Sideloadly sign them with your Apple ID.
#
# With UPLOAD_TESTFLIGHT=true, APPLE_TEAM_ID and an App Store Connect API key with the Admin role
# (APPLE_API_KEY_ID, APPLE_API_ISSUER_ID, APPLE_API_KEY_P8: the .p8 file base64'd or pasted as-is),
# it is also signed and uploaded to TestFlight. Xcode's automatic signing needs at least one device
# registered with the team for that; if the upload fails the release goes ahead without it, with a
# warning. See apple/README.md.
#
# Needs: VERSION, BUILD_NUMBER; run from anywhere after `xcodegen generate`.
set -eu
cd "$(dirname "$0")/.."
top="$(cd .. && pwd)"
tmp="${RUNNER_TEMP:-$(mktemp -d)}"
: "${VERSION:?VERSION is required}"
: "${BUILD_NUMBER:?BUILD_NUMBER is required}"
common="MARKETING_VERSION=$VERSION CURRENT_PROJECT_VERSION=$BUILD_NUMBER"
if [ "${RELEASE:-false}" = true ]; then name="Fond-$VERSION.ipa"; else name="Fond-$VERSION-b$BUILD_NUMBER.ipa"; fi

echo "== Unsigned .ipa ($name)"
# shellcheck disable=SC2086
xcodebuild archive -project Fond.xcodeproj -scheme Fond -destination generic/platform=iOS \
  -archivePath "$tmp/Fond.xcarchive" CODE_SIGNING_ALLOWED=NO $common -quiet
rm -rf "$tmp/ipa" && mkdir -p "$tmp/ipa/Payload"
cp -R "$tmp/Fond.xcarchive/Products/Applications/Fond.app" "$tmp/ipa/Payload/"
rm -f "$top/$name"
(cd "$tmp/ipa" && zip -qry "$top/$name" Payload)

testflight=no
if [ "${UPLOAD_TESTFLIGHT:-false}" = true ]; then
  if [ -z "${APPLE_TEAM_ID:-}" ] || [ -z "${APPLE_API_KEY_ID:-}" ] || [ -z "${APPLE_API_ISSUER_ID:-}" ] || [ -z "${APPLE_API_KEY_P8:-}" ]; then
    testflight=missing
    echo "::warning::Not sent to TestFlight: the secrets APPLE_TEAM_ID, APPLE_API_KEY_ID, APPLE_API_ISSUER_ID and APPLE_API_KEY_P8 aren't all set (see apple/README.md)."
  else
    echo "== Signed, to TestFlight"
    key="$tmp/AuthKey_$APPLE_API_KEY_ID.p8"
    if printf '%s' "$APPLE_API_KEY_P8" | grep -q "BEGIN PRIVATE KEY"; then printf '%s\n' "$APPLE_API_KEY_P8" > "$key"
    else printf '%s' "$APPLE_API_KEY_P8" | base64 --decode > "$key"; fi
    grep -q "BEGIN PRIVATE KEY" "$key" || { echo "::error::APPLE_API_KEY_P8 isn't an App Store Connect key (the .p8 file, base64'd or pasted as-is)"; exit 1; }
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
       && xcodebuild -exportArchive -archivePath "$tmp/Fond-signed.xcarchive" -exportOptionsPlist "$tmp/export.plist" \
         -exportPath "$tmp/export" $auth; then
      testflight=yes
    else
      testflight=failed
      echo "::warning::Fond $VERSION (build $BUILD_NUMBER) didn't go to TestFlight; the error is above. \"No devices\" means the team needs an iPhone or iPad registered at developer.apple.com → Devices; \"Cloud signing permission error\" means the API key needs the Admin role. The release goes ahead without it. Once it's fixed, start the workflow by hand to upload this version."
    fi
  fi
fi

[ -n "${GITHUB_OUTPUT:-}" ] && echo "testflight=$testflight" >> "$GITHUB_OUTPUT"
echo "TestFlight: $testflight"
ls -la "$top"/Fond-*.ipa
exit 0
