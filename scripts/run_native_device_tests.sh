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
  count=$(find app/build/native-screenshots -type f -name '*.png' | wc -l)
  if [[ "$result" == 0 && "$count" -lt 16 ]]; then
    echo "Native tests passed but expected 16 screen captures; found $count" >&2
    exit 1
  fi
  if [[ "$result" == 0 ]]; then
    python3 - <<'PYPNG'
from pathlib import Path
for path in Path('app/build/native-screenshots').rglob('*.png'):
    if path.is_file():
        with path.open('rb') as stream:
            assert stream.read(8) == b'\x89PNG\r\n\x1a\n', f'Invalid PNG capture: {path}'
PYPNG
  fi
elif [[ "$result" == 0 ]]; then
  echo 'Native tests passed but screen capture collection failed' >&2
  exit 1
fi
exit "$result"
