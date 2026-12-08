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
if adb pull /sdcard/Download/PagewellVisual app/build/native-screenshots; then
  count=$(find app/build/native-screenshots -name '*.png' | wc -l)
  if [[ "$result" == 0 && "$count" -lt 8 ]]; then
    echo "Native tests passed but expected 8 screen captures; found $count" >&2
    exit 1
  fi
elif [[ "$result" == 0 ]]; then
  echo 'Native tests passed but screen capture collection failed' >&2
  exit 1
fi
exit "$result"
