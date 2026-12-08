#!/usr/bin/env bash
# Run as one command: emulator-runner executes script input lines independently.
set -euo pipefail
case "${1:-phone}" in
  tablet)
    adb shell cmd uimode night yes
    adb shell settings put system font_scale 1.3
    ;;
  phone) ;;
  *) echo 'Expected phone or tablet' >&2; exit 2 ;;
esac
result=0
./gradlew connectedDebugAndroidTest || result=$?
mkdir -p app/build/native-screenshots
capture_tar=$(mktemp)
trap 'rm -f "$capture_tar"' EXIT
if adb exec-out run-as com.naeemhashmi.pdfeditor tar -cf - -C files visual > "$capture_tar"; then
  tar -xf "$capture_tar" -C app/build/native-screenshots || true
fi
exit "$result"
