#!/usr/bin/env bash
# Verify exit-status preservation and screenshot collection without an emulator.
set -euo pipefail
runner=$(cd "$(dirname "$0")/.." && pwd)/run_native_device_tests.sh
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
mkdir -p "$fixture/bin" "$fixture/source/visual"
for index in {1..17}; do printf '\211PNG\r\n\032\nexample' > "$fixture/source/visual/$index.png"; done
cat > "$fixture/bin/adb" <<'MOCK'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$FIXTURE/adb.log"
if [[ "$1" == pull ]]; then
  [[ "${CAPTURE_FAIL:-0}" == 0 ]] || exit 1
  cp -R "$FIXTURE/source/visual" "$3/PagewellVisual"
fi
MOCK
cat > "$fixture/gradlew" <<'MOCK'
#!/usr/bin/env bash
[[ "$*" == connectedDebugAndroidTest ]] || exit 90
exit "${GRADLE_RESULT:-0}"
MOCK
chmod +x "$fixture/bin/adb" "$fixture/gradlew"
export FIXTURE="$fixture" PATH="$fixture/bin:$PATH"
cd "$fixture"
GRADLE_RESULT=42 bash "$runner" phone && exit 91 || status=$?
[[ "$status" == 42 ]]
[[ -f app/build/native-screenshots/PagewellVisual/1.png ]]
bash "$runner" tablet
grep -q 'shell cmd uimode night yes' adb.log
grep -q 'shell settings put system font_scale 1.3' adb.log
rm -rf app/build/native-screenshots
CAPTURE_FAIL=1 bash "$runner" phone && exit 92 || status=$?
[[ "$status" == 1 ]]
[[ ! -f app/build/native-screenshots/PagewellVisual/1.png ]]
rm "$FIXTURE/source/visual/16.png"
bash "$runner" phone && exit 93 || status=$?
[[ "$status" == 1 ]]
# Reproduce the Android command-parsing bug: a .png directory is not a capture.
mkdir "$FIXTURE/source/visual/16.png"
rm -rf app/build/native-screenshots
bash "$runner" phone && exit 94 || status=$?
[[ "$status" == 1 ]]
echo 'Native runner regression checks passed'
