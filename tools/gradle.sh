#!/usr/bin/env bash
# Gradle for scripted runs: uses this computer's JDK and Android SDK, and leaves no background process behind.
#
#   tools/gradle.sh assembleDebug testDebugUnitTest lintDebug
#
# Gradle and the Kotlin compiler normally stay in memory after a build to make the next one faster. A run that is
# given a time or memory limit from outside takes such leftovers down with it, mid-build if another run has started
# to use them, so here everything happens in one process that ends with the build.
set -euo pipefail
export JAVA_HOME="${JAVA_HOME:-$HOME/.jdks/temurin-21}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
root="$(cd "$(dirname "$0")/.." && pwd)"
exec "$root/gradlew" -p "$root" --no-daemon -Pkotlin.compiler.execution.strategy=in-process --console=plain "$@"
