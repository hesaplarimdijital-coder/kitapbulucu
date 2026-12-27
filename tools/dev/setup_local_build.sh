#!/usr/bin/env bash
# Sets up a local Android build for this project in a workspace that can reach dl.google.com:
# the SDK command-line tools, the platform and the build tools the app compiles with.
# With it the app builds and all unit tests (the Robolectric screenshot tests included) run
# locally in a few minutes, and the screenshots match the CI's pixel for pixel.
#
#   tools/dev/setup_local_build.sh [--central-mirror] [sdk-dir]
#   ANDROID_HOME=<sdk-dir> ./gradlew :app:testDebugUnitTest
#   python3 tools/ci/screenshot_report.py app/build/outputs/screenshots app/src/test/screenshots /tmp/diff
#
# --central-mirror  also writes a Gradle init script (outside the repository) that reads Maven
#                   Central through Google's mirror; use it when repo.maven.apache.org answers
#                   HTTP 429 (a shared egress address is rate limited there).
#
# Safe to run again: what is already installed is left alone. Nothing here is needed by the CI.
set -euo pipefail

MIRROR=false
if [ "${1:-}" = "--central-mirror" ]; then MIRROR=true; shift; fi
SDK="${1:-${ANDROID_HOME:-$HOME/android-sdk}}"

# What app/build.gradle.kts compiles with (compileSdk 37) and AGP's build tools.
TOOLS_ZIP="commandlinetools-linux-17093898_latest.zip"
PLATFORM="platforms;android-37.0"
BUILD_TOOLS="build-tools;37.0.0"

command -v java >/dev/null || { echo "A JDK (17 or newer) is needed." >&2; exit 1; }

if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  tmp="$(mktemp -d)"
  echo "Downloading the SDK command-line tools…"
  curl -fsS -o "$tmp/tools.zip" "https://dl.google.com/android/repository/$TOOLS_ZIP"
  mkdir -p "$SDK/cmdline-tools"
  unzip -q "$tmp/tools.zip" -d "$tmp"
  rm -rf "$SDK/cmdline-tools/latest"
  mv "$tmp/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm -rf "$tmp"
fi

sdkmanager="$SDK/cmdline-tools/latest/bin/sdkmanager"
yes | "$sdkmanager" --licenses >/dev/null 2>&1 || true
missing=()
[ -d "$SDK/platforms/${PLATFORM#platforms;}" ] || missing+=("$PLATFORM")
[ -d "$SDK/build-tools/${BUILD_TOOLS#build-tools;}" ] || missing+=("$BUILD_TOOLS")
if [ ${#missing[@]} -gt 0 ]; then
  echo "Installing ${missing[*]}…"
  "$sdkmanager" "${missing[@]}" >/dev/null
fi

if $MIRROR; then
  init="${GRADLE_USER_HOME:-$HOME/.gradle}/init.d/central-mirror.init.gradle.kts"
  mkdir -p "$(dirname "$init")"
  cat > "$init" <<'KTS'
// Written by tools/dev/setup_local_build.sh; local to this workspace, not part of any repository.
// Maven Central through Google's mirror: the shared egress address gets HTTP 429 from repo.maven.apache.org.
val centralMirror = "https://maven-central.storage-download.googleapis.com/maven2/"
beforeSettings {
    pluginManagement.repositories { maven(centralMirror) { name = "CentralMirror" } }
    dependencyResolutionManagement.repositories { maven(centralMirror) { name = "CentralMirror" } }
}
// Robolectric downloads its Android runtime jars itself at test time; send that to the mirror too.
allprojects {
    tasks.withType<Test>().configureEach {
        systemProperty("robolectric.dependency.repo.url", centralMirror.trimEnd('/'))
        systemProperty("robolectric.dependency.repo.id", "central-mirror")
    }
}
KTS
  echo "Maven Central mirror: $init"
fi

echo "Ready. Build with: ANDROID_HOME=$SDK ./gradlew :app:testDebugUnitTest"
