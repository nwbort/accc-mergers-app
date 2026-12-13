#!/usr/bin/env bash
# Boot an emulator, install the APK, open the app and check it stays up.
#
# Robolectric runs the debug build on the JVM; this is the release APK, after
# R8, on real Android. Leaves a screenshot and the logcat in the output dir.
#
# Usage: smoke-test.sh <system image> <apk> <output dir> [package]
#   e.g. smoke-test.sh "system-images;android-37.0;google_apis;x86_64" app.apk out/ fyi.mergers.app.dev
set -euo pipefail
image="$1"
apk="$2"
out="$3"
# The application id: fyi.mergers.app.dev for the sideloaded dev copy.
pkg="${4:-fyi.mergers.app}"
# The activity's class keeps the code's own package, whatever the id.
activity=fyi.mergers.app.MainActivity
mkdir -p "$out"

sdk="${ANDROID_HOME:?}"
export PATH="$sdk/platform-tools:$sdk/emulator:$PATH"
# avdmanager and the emulator disagree on where AVDs live by default; pin it.
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"

# Whatever goes wrong, show the emulator's own account of it.
trap 'status=$?; if [ $status -ne 0 ]; then echo "--- emulator.log (tail)"; tail -60 "$out/emulator.log" 2>/dev/null || true; fi' EXIT

echo "Installing $image"
# `yes` dies of SIGPIPE once sdkmanager stops reading, which pipefail would
# otherwise count as the install failing (and it would say "Broken pipe").
{ yes 2>/dev/null || true; } | "$sdk/cmdline-tools/latest/bin/sdkmanager" --install "$image" emulator platform-tools > "$out/sdkmanager.log"
echo no | "$sdk/cmdline-tools/latest/bin/avdmanager" create avd --force -n smoke -k "$image" > "$out/avdmanager.log"
# The API 37 image's default data partition is too small to install into
# ("Requested internal only, but not enough space"); give it room.
echo "disk.dataPartition.size=6G" >> "$ANDROID_AVD_HOME/smoke.avd/config.ini"
echo "AVDs: $(emulator -list-avds | tr '\n' ' ')"

echo "Starting the emulator"
# The API 37 image is slow to boot on the runner's software GPU; the AVD's
# default 2 GB and 2 cores made it slower still. Runners have 4 cores, 16 GB.
emulator -avd smoke -memory 4096 -cores 4 -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics -gpu swiftshader_indirect \
  -camera-back none -camera-front none > "$out/emulator.log" 2>&1 &
emu=$!

# Every wait is bounded: an emulator that never comes up should fail the job
# in minutes, not hang it.
boot_minutes="${BOOT_MINUTES:-10}"
deadline=$((SECONDS + boot_minutes * 60))
until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
  if ! kill -0 "$emu" 2>/dev/null; then
    echo "::error::The emulator exited before it finished booting"
    exit 1
  fi
  if [ $SECONDS -ge $deadline ]; then
    echo "::error::The emulator didn't finish booting within ${boot_minutes} minutes"
    exit 1
  fi
  sleep 5
done
adb shell input keyevent 82 || true   # wake and unlock
echo "Booted Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r')), page size $(adb shell getconf PAGE_SIZE | tr -d '\r')"

# boot_completed comes before the first boot has settled: the system server
# can still restart ("Broken pipe", "Can't find service: package", "Activity
# class does not exist"). Wait until the package manager has answered three
# times running, ten seconds apart, then retry each step until it sticks.
steady=0
until [ $steady -ge 3 ]; do
  if adb shell pm path android >/dev/null 2>&1; then steady=$((steady + 1)); else steady=0; fi
  if [ $SECONDS -ge $deadline ]; then
    echo "::error::The system never settled after boot"
    exit 1
  fi
  sleep 10
done

retry() {  # retry <what> <command...>: up to 6 tries, 15 s apart
  local what="$1"; shift
  for attempt in 1 2 3 4 5 6; do
    if "$@"; then return 0; fi
    echo "$what: attempt $attempt failed; retrying"
    sleep 15
  done
  echo "::error::$what kept failing"
  # Whatever took the system down: the crash buffer, then any system_server death.
  echo "--- crash buffer"; adb logcat -d -b crash | tail -150 || true
  adb logcat -d > "$out/logcat.txt" 2>/dev/null || true
  echo "--- system process"; grep -B2 -A40 "FATAL EXCEPTION IN SYSTEM PROCESS\|\*\*\* FATAL EXCEPTION" "$out/logcat.txt" | head -120 || true
  exit 1
}

installed() { timeout 120 adb install -r "$apk" && adb shell pm path "$pkg" | grep -q package:; }
retry "Install" installed

launched() {
  local result
  result="$(timeout 60 adb shell am start -W -n "$pkg/$activity" 2>&1)"
  echo "$result"
  ! grep -qE "^Error|Exception" <<<"$result"
}
adb logcat -c
retry "Launch" launched
sleep 20
adb exec-out screencap -p > "$out/launch.png"
adb logcat -d > "$out/logcat.txt"

pid="$(adb shell pidof "$pkg" | tr -d '\r' || true)"
if grep -q "FATAL EXCEPTION" "$out/logcat.txt" || [ -z "$pid" ]; then
  echo "::error::The app crashed or exited on launch"
  grep -B2 -A60 "FATAL EXCEPTION" "$out/logcat.txt" || grep -iE "$pkg|AndroidRuntime" "$out/logcat.txt" | tail -80
  exit 1
fi
echo "Running as pid $pid after 20 s"
