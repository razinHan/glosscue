#!/bin/bash
# Takes the throwaway signature off the Android app and puts on the real one. Only .github/workflows/release.yml has the key.
set -euo pipefail
if [ -z "${ANDROID_KEY:-}" ]; then
  echo "There is no signing key yet, so this release has no Android app."
  exit 0
fi
umask 077
key="$RUNNER_TEMP/key.p12"
trap 'rm -f "$key"' EXIT
printf %s "$ANDROID_KEY" | tr -d '[:space:]' | base64 -d > "$key"
apksigner=$(ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
mkdir -p dist
# The label inside the key file is still the first name of the app. It is not shown anywhere and can stay.
"$apksigner" sign --ks "$key" --ks-type PKCS12 --ks-key-alias glosscue --ks-pass env:ANDROID_KEY_PASSWORD --out "dist/hintmark-$TAG.apk" android/app/build/outputs/apk/release/app-release.apk
"$apksigner" verify --print-certs "dist/hintmark-$TAG.apk" | tee dist/signature.txt
if grep -qi "android debug" dist/signature.txt; then
  echo "This is still the throwaway signature." && exit 1
fi
gh release upload "$TAG" "dist/hintmark-$TAG.apk"
