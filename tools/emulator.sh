#!/usr/bin/env bash
# Runs something against a fresh, headless Android emulator and shuts the emulator down afterwards.
#
#   tools/emulator.sh check        the release build must start, and the instrumented tests must pass
#                                  (build first: assembleDebug assembleDebugAndroidTest assembleRelease)
#   tools/emulator.sh run CMD...   runs CMD with ANDROID_SERIAL set to the emulator and adb on the PATH
#
# The emulator starts from a read-only image: every run begins with a clean phone and leaves nothing behind.
# It has a port of its own and is the only device this script talks to. Other emulators and phones, which may
# hold somebody's real diary, are never touched.
#
# Settings, as environment variables:
#   KALORI_AVD      the virtual device to start (default kalori_ci)
#   KALORI_PORT     its console port, an even number from 5554 to 5682 (default 5580)
#   EMULATOR_ARGS   more emulator options, for example: -camera-back imagefile:/path/to/barcode.jpg
set -euo pipefail

usage() { sed -n '2,/^set /{/^set /d;s/^# \{0,1\}//;p}' "$0"; exit 2; }
mode="${1:-}"
[ "$mode" = check ] || [ "$mode" = run ] || usage
shift
[ "$mode" = check ] || [ $# -gt 0 ] || usage

export JAVA_HOME="${JAVA_HOME:-$HOME/.jdks/temurin-21}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$ANDROID_HOME/platform-tools:$JAVA_HOME/bin:$PATH"
avd="${KALORI_AVD:-kalori_ci}"
port="${KALORI_PORT:-5580}"
export ANDROID_SERIAL="emulator-$port"
app=com.kalorisparare.app
root="$(cd "$(dirname "$0")/.." && pwd)"

# adb keeps one background server for everything on this computer. If none is running, it is started as a service of
# its own, so that it does not end together with a job that runs under a time or memory limit.
if ! (exec 3<>/dev/tcp/127.0.0.1/5037) 2>/dev/null; then
    systemd-run --user --quiet --collect -p Type=forking -- "$ANDROID_HOME/platform-tools/adb" start-server 2>/dev/null ||
        adb start-server
fi

# Left over from a run that was cut off. Nothing else uses this port.
if adb emu kill >/dev/null 2>&1; then sleep 3; fi

log="$(mktemp -t kalori-emulator.XXXXXX)"
# shellcheck disable=SC2086
"$ANDROID_HOME/emulator/emulator" -avd "$avd" -read-only -port "$port" -no-window -no-audio -no-boot-anim \
    -no-snapshot -gpu software -memory 2048 -cores 4 ${EMULATOR_ARGS:-} >"$log" 2>&1 &
emulator=$!

stop() {
    adb emu kill >/dev/null 2>&1 || true
    for _ in $(seq 20); do kill -0 "$emulator" 2>/dev/null || break; sleep 1; done
    kill -9 "$emulator" 2>/dev/null || true
    rm -f "$log"
}
trap stop EXIT

give_up() { echo "emulator.sh: $1" >&2; tail -20 "$log" >&2; exit 1; }
for _ in $(seq 180); do
    kill -0 "$emulator" 2>/dev/null || give_up "the emulator stopped while starting"
    [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
    sleep 1
done
[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] || give_up "the emulator did not start within 3 minutes"
for _ in $(seq 60); do adb shell pm path android >/dev/null 2>&1 && break; sleep 1; done
# The emulator switches on its device overlay a few seconds after boot. That restarts every open activity, and a
# screen test that has just put its content on the screen loses it. So wait until the overlay is on.
overlays() { adb shell cmd overlay list --user current 2>/dev/null | tr -d '\r' || true; }
if grep -q 'com\.android\.internal\.emulation\.' <<<"$(overlays)"; then
    for _ in $(seq 60); do
        grep -q '^\[x\] com\.android\.internal\.emulation\.' <<<"$(overlays)" && break
        sleep 0.5
    done
fi
# Animations make scripted taps and screenshots land at the wrong moment.
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb shell settings put global "$scale" 0
done

if [ "$mode" = run ]; then
    "$@"
    exit
fi

cd "$root"
apks=app/build/outputs/apk

# 1. The release build, which is shrunk and optimized and so can break where the debug build works.
release="$apks/release/app-release.apk"
if [ ! -f "$release" ] && [ -f "$apks/release/app-release-unsigned.apk" ]; then
    # Signed with the debug key for this test only, when the build has no release key.
    release="$(mktemp -t kalori-release.XXXXXX.apk)"
    tool="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)/apksigner"
    "$tool" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "$release" \
        "$apks/release/app-release-unsigned.apk"
fi
if [ -f "$release" ]; then
    adb install -r "$release" >/dev/null
    adb logcat -c
    adb shell monkey -p "$app" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
    sleep 8
    if [ -z "$(adb shell pidof "$app" | tr -d '\r')" ] || adb logcat -d -b crash | grep -q "$app"; then
        echo "emulator.sh: the release build does not stay up after starting:" >&2
        adb logcat -d -b crash | tail -30 >&2
        exit 1
    fi
    echo "Release build: starts and stays up."
    adb uninstall "$app" >/dev/null
else
    echo "Release build: none found, not tested."
fi

# 2. The instrumented tests.
adb install -r "$apks/debug/app-debug.apk" >/dev/null
adb install -r "$apks/androidTest/debug/app-debug-androidTest.apk" >/dev/null
runner="$(adb shell pm list instrumentation | tr -d '\r' | sed -n "s/^instrumentation:\(.*\) (target=$app)$/\1/p" | head -1)"
[ -n "$runner" ] || { echo "emulator.sh: no instrumented tests are installed for $app" >&2; exit 1; }
result="$(adb shell am instrument -w "$runner" | tr -d '\r')"
printf '%s\n' "$result"
grep -q '^OK (' <<<"$result" && ! grep -qE 'FAILURES!!!|INSTRUMENTATION_|Process crashed' <<<"$result"
