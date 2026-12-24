#!/usr/bin/env bash
# The download buttons of the website name the version twice: in the release's folder and in the file.
# Fails if any version in site/ differs from versionName in app/build.gradle.kts.
set -euo pipefail
cd "$(dirname "$0")/../.."
version=$(sed -n 's/^ *versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
[ -n "$version" ] || { echo "No versionName in app/build.gradle.kts"; exit 1; }
status=0
for page in site/index.html site/ru/index.html; do
  for link in "releases/download/v$version/Suflyor-$version-online.apk" "releases/download/v$version/Suflyor-$version-offline.apk" "\"softwareVersion\": \"$version\""; do
    grep -qF "$link" "$page" || { echo "$page: no $link"; status=1; }
  done
  stale=$(grep -oE 'releases/download/v[0-9.]+/|Suflyor-[0-9.]+-(online|offline)|(Version|Версия) [0-9]+\.[0-9]+' "$page" | grep -vF "$version" || true)
  [ -z "$stale" ] || { echo "$page, expected $version:"; echo "$stale"; status=1; }
done
exit $status
