#!/usr/bin/env bash
# Copyright (C) 2026 ComfySMS contributors. GPL-3.0-or-later (see LICENSE).
#
# Cut a signed ComfySMS release: bump the version, add the fastlane changelog, run the tests and the
# security gates, build and verify the signed release APK, then commit and tag. It NEVER pushes:
# it prints the git push / gh release commands for you to run.
#
# Usage: scripts/release.sh <versionName> [changelog.txt]
#   versionName    e.g. 4.3.7-comfy.2 (the tag becomes v<versionName>)
#   changelog.txt  optional release notes (plain ASCII, max 500 bytes). Default: commit subjects since the last tag.
#
# Signing: keystore.properties at the repo root (storeFile, storePassword, keyAlias, keyPassword) or the env vars
# COMFYSMS_KEYSTORE_FILE, COMFYSMS_KEYSTORE_PASSWORD, COMFYSMS_KEY_ALIAS, COMFYSMS_KEY_PASSWORD. See RELEASING.md.
# Set SKIP_OSV=1 to skip the OSV network scan (the committed security/osv-release.json is then used as is).
set -euo pipefail

die() { echo "release.sh: ERROR: $*" >&2; exit 1; }

[[ $# -ge 1 && $# -le 2 ]] || die "usage: scripts/release.sh <versionName> [changelog.txt]"
VERSION="$1"
NOTES_FILE="${2:-}"
[[ "$VERSION" =~ ^[0-9]+(\.[0-9]+)*([.-][0-9A-Za-z.]+)?$ ]] || die "invalid versionName '$VERSION' (e.g. 4.3.7-comfy.2)"
TAG="v$VERSION"

ROOT="$(git rev-parse --show-toplevel 2>/dev/null)" || die "not inside a git repository"
cd "$ROOT"
GRADLE_FILE="presentation/build.gradle"
CHANGELOG_DIR="fastlane/metadata/android/en-US/changelogs"

# --- preconditions --------------------------------------------------------------------------------------
BRANCH="$(git branch --show-current)"
[[ "$BRANCH" == "comfy-dev" ]] || die "branch is '$BRANCH'; releases are cut from comfy-dev"
[[ -z "$(git status --porcelain)" ]] || die "working tree is not clean; commit or stash first"
git rev-parse -q --verify "refs/tags/$TAG" >/dev/null && die "tag $TAG already exists"
if [[ -n "$NOTES_FILE" ]]; then [[ -f "$NOTES_FILE" ]] || die "changelog file not found: $NOTES_FILE"; fi

export JAVA_HOME="${JAVA_HOME_17:-/usr/lib/jvm/java-17-openjdk}"
[[ -x "$JAVA_HOME/bin/java" ]] || die "JDK 17 not found at $JAVA_HOME (set JAVA_HOME_17)"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
APKSIGNER="$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n1 || true)"
[[ -x "$APKSIGNER" ]] || die "apksigner not found under $ANDROID_HOME/build-tools"
AAPT2="$(dirname "$APKSIGNER")/aapt2"

if [[ ! -f keystore.properties && -z "${COMFYSMS_KEYSTORE_FILE:-}" ]]; then
  die "no signing key configured (keystore.properties or COMFYSMS_KEYSTORE_* env vars). See RELEASING.md."
fi

OLD_CODE="$(sed -nE 's/^[[:space:]]*versionCode[[:space:]]+([0-9]+).*/\1/p' "$GRADLE_FILE" | head -n1)"
OLD_NAME="$(sed -nE "s/^def appVersionName = '([^']+)'.*/\1/p" "$GRADLE_FILE")"
[[ -n "$OLD_CODE" && -n "$OLD_NAME" ]] || die "could not read versionCode/appVersionName from $GRADLE_FILE"
[[ "$OLD_NAME" != "$VERSION" ]] || die "versionName is already $VERSION"
NEW_CODE=$((OLD_CODE + 1))
CHANGELOG="$CHANGELOG_DIR/$NEW_CODE.txt"

# Roll back the bump if anything below fails (nothing is committed until the very end).
COMMITTED=0
rollback() {
  if [[ $COMMITTED -eq 0 ]]; then
    echo "release.sh: failed; restoring $GRADLE_FILE, security/osv-release.json and removing $CHANGELOG" >&2
    git checkout -- "$GRADLE_FILE" security/osv-release.json 2>/dev/null || true
    rm -f "$CHANGELOG"
  fi
}
trap rollback EXIT

# --- bump ---------------------------------------------------------------------------------------------
echo "==> $OLD_NAME ($OLD_CODE) -> $VERSION ($NEW_CODE)"
sed -i -E "s/^def appVersionName = '[^']+'/def appVersionName = '$VERSION'/" "$GRADLE_FILE"
sed -i -E "0,/^([[:space:]]*versionCode[[:space:]]+)[0-9]+/s//\1$NEW_CODE/" "$GRADLE_FILE"

mkdir -p "$CHANGELOG_DIR"
if [[ -n "$NOTES_FILE" ]]; then
  cat "$NOTES_FILE" > "$CHANGELOG.tmp"
else
  LAST_TAG="$(git describe --tags --abbrev=0 2>/dev/null || true)"
  { echo "ComfySMS $VERSION"
    git log -n 12 --no-merges --format='- %s' ${LAST_TAG:+"$LAST_TAG"..}HEAD
  } > "$CHANGELOG.tmp"
fi
# fastlane changelog rules: plain ASCII, no HTML, max 500 bytes.
LC_ALL=C tr -cd '\11\12\15\40-\176' < "$CHANGELOG.tmp" | sed 's/[<>]//g' | head -c 500 > "$CHANGELOG"
rm -f "$CHANGELOG.tmp"
[[ -s "$CHANGELOG" ]] || die "changelog is empty"
echo "==> changelog $CHANGELOG ($(wc -c < "$CHANGELOG") bytes)"

# --- gates --------------------------------------------------------------------------------------------
echo "==> unit tests"
./gradlew testDebugUnitTest

echo "==> signed release build"
./gradlew :presentation:assembleRelease
OUT_DIR=presentation/build/outputs/apk/release
mapfile -t APKS < <(ls "$OUT_DIR"/ComfySMS-v"$VERSION"-*release*.apk 2>/dev/null | grep -v unsigned || true)
[[ ${#APKS[@]} -gt 0 ]] || die "no signed release APK in $OUT_DIR (is the key configured correctly?)"
LIMIT=$((30 * 1024 * 1024))  # IzzyOnDroid per-APK limit

for APK in "${APKS[@]}"; do
  echo "==> apksigner verify $APK"
  "$APKSIGNER" verify --verbose --print-certs "$APK"
  if [[ -x "$AAPT2" ]] && "$AAPT2" dump badging "$APK" | grep -qE "application-debuggable|testOnly"; then
    die "$APK is debuggable or testOnly"
  fi
  BYTES="$(stat -c %s "$APK")"
  [[ "$BYTES" -le "$LIMIT" ]] || die "$APK is $BYTES bytes, over the 30 MB IzzyOnDroid limit"
done

SEC_DIR=""
for d in scripts/security tools/security; do [[ -f "$d/run_checks.py" ]] && { SEC_DIR="$d"; break; }; done
if [[ -n "$SEC_DIR" && -f "$SEC_DIR/osv_scan.py" && "${SKIP_OSV:-0}" != "1" ]]; then
  echo "==> OSV gate ($SEC_DIR/osv_scan.py)"
  python3 -I "$SEC_DIR/osv_scan.py"
fi
if [[ -n "$SEC_DIR" ]]; then
  echo "==> security checks ($SEC_DIR/run_checks.py)"
  python3 -I "$SEC_DIR/run_checks.py"
else
  echo "release.sh: WARNING: no run_checks.py found; security checks skipped" >&2
fi

# --- commit + tag -------------------------------------------------------------------------------------
git add "$GRADLE_FILE" "$CHANGELOG"
git add security/osv-release.json 2>/dev/null || true
git commit -m "release: $TAG"
git tag -a "$TAG" -m "ComfySMS $VERSION"
COMMITTED=1
trap - EXIT

echo
echo "Release $TAG is committed and tagged locally. APKs:"
for APK in "${APKS[@]}"; do echo "  $APK ($(du -h "$APK" | cut -f1))"; done
echo "Nothing was pushed. To publish, run:"
echo
echo "  git push origin comfy-dev"
echo "  git push origin $TAG"
printf '  gh release create %s' "$TAG"
for APK in "${APKS[@]}"; do printf ' %q' "$APK"; done
printf ' --repo fr3e1/comfysms --title %q --notes-file %q\n' "ComfySMS $VERSION" "$CHANGELOG"
