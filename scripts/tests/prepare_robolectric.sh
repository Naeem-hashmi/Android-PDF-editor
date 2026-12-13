#!/usr/bin/env bash
# Android 13–16 runtimes for Robolectric 4.16. Verify every jar before testing.
set -euo pipefail
dest=${1:?Supply a directory for the test runtimes}
mkdir -p "$dest"
while read -r digest version; do
    name="android-all-instrumented-$version.jar"
    path="org/robolectric/android-all-instrumented/$version/$name"
    file="$dest/$name"
    validate() { printf '%s  %s\n' "$digest" "$1" | sha256sum --check --status; }
    if [[ -f "$file" ]] && validate "$file"; then continue; fi
    echo "Preparing $name"
    for source in https://repo.maven.apache.org/maven2 https://maven-central.storage-download.googleapis.com/maven2 https://repo1.maven.org/maven2; do
        if curl --fail --silent --show-error --location --connect-timeout 10 --max-time 150 "$source/$path" -o "$file.part" && validate "$file.part"; then
            mv "$file.part" "$file"
            break
        fi
    done
    validate "$file" || { echo "Missing or invalid $name" >&2; exit 1; }
done <<'RUNTIMES'
1c3fd182c03d47626686ca3b39c4ec5bdb0898b1056f4eb8f96f32c6209a5c04 13-robolectric-9030017-i7
3fdac2d463f431c6b8d83b9d0ca739e795de75fffedee648c6761bd4bd864701 14-robolectric-10818077-i7
06c4c8602d6db7486266a982bc55834ed6dfebd62a0b88daca204139ecf142cb 15-robolectric-13954326-i7
16f1f751643d1d3d5592008846bbdfc1e57cff15e6ec303d26584de3b6ac25ec 16-robolectric-13921718-i7
RUNTIMES
