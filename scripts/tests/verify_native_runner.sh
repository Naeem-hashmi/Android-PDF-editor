#!/usr/bin/env bash
# Verify exit-status preservation and screenshot collection without an emulator.
set -euo pipefail
runner=$(cd "$(dirname "$0")/.." && pwd)/run_native_device_tests.sh
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
mkdir -p "$fixture/bin" "$fixture/source/visual"
printf 'sample screenshot' > "$fixture/source/visual/sample.png"
tar -cf "$fixture/screens.tar" -C "$fixture/source" visual
cat > "$fixture/bin/adb" <<'MOCK'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$FIXTURE/adb.log"
if [[ "$1" == exec-out ]]; then
  [[ "${CAPTURE_FAIL:-0}" == 0 ]] || exit 1
  cat "$FIXTURE/screens.tar"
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
[[ -f app/build/native-screenshots/visual/sample.png ]]
bash "$runner" tablet
rg -q 'shell cmd uimode night yes' adb.log
rg -q 'shell settings put system font_scale 1.3' adb.log
rm -rf app/build/native-screenshots
CAPTURE_FAIL=1 bash "$runner" phone
[[ ! -f app/build/native-screenshots/visual/sample.png ]]
echo 'Native runner regression checks passed'
