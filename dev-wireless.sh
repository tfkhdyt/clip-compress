#!/usr/bin/env bash
# Watch app sources and redeploy to a connected Android phone on every change.
set -euo pipefail

APP_ID="dev.hidayat.clipcompress"
ACTIVITY="$APP_ID/.MainActivity"
USE_SCRCPY=1
SERIAL="${ANDROID_SERIAL:-}"

usage() {
  cat <<'EOF'
Usage: ./dev-wireless.sh [OPTIONS]

Watch project sources, rebuild, reinstall, and relaunch the app on a phone.

Options:
  -s SERIAL    Target adb serial (for example 192.168.1.50:41234)
  -n           Do not start scrcpy
  -h           Show this help

Run this after pairing and connecting the phone:
  adb pair <phone-ip>:<pairing-port>
  adb connect <phone-ip>:<debug-port>
  ./dev-wireless.sh
EOF
}

while getopts ":s:nh" opt; do
  case "$opt" in
    s) SERIAL="$OPTARG" ;;
    n) USE_SCRCPY=0 ;;
    h) usage; exit 0 ;;
    :) echo "Option -$OPTARG requires an argument." >&2; exit 1 ;;
    \?) echo "Unknown option: -$OPTARG" >&2; exit 1 ;;
  esac
done

if ! command -v adb >/dev/null 2>&1; then
  echo "adb not found in PATH." >&2
  exit 1
fi
if ! command -v inotifywait >/dev/null 2>&1; then
  echo "inotifywait not found. Install inotify-tools." >&2
  exit 1
fi

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

if [[ -z "$SERIAL" ]]; then
  mapfile -t devices < <(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }')
  if [[ ${#devices[@]} -eq 0 ]]; then
    echo "No authorized adb device found." >&2
    echo "Connect the phone first: adb connect <phone-ip>:<debug-port>" >&2
    exit 1
  fi
  if [[ ${#devices[@]} -gt 1 ]]; then
    echo "Multiple adb devices found. Pass -s SERIAL:" >&2
    printf '  %s\n' "${devices[@]}" >&2
    exit 1
  fi
  SERIAL="${devices[0]}"
fi

if [[ "$(adb -s "$SERIAL" get-state 2>/dev/null || true)" != "device" ]]; then
  echo "Device $SERIAL is not connected or not authorized." >&2
  echo "Run: adb connect <phone-ip>:<debug-port>" >&2
  exit 1
fi

export ANDROID_SERIAL="$SERIAL"
ADB=(adb -s "$SERIAL")

SCRCPY_PID=""
cleanup() {
  if [[ -n "$SCRCPY_PID" ]] && kill -0 "$SCRCPY_PID" 2>/dev/null; then
    kill "$SCRCPY_PID" 2>/dev/null || true
  fi
}
trap cleanup EXIT INT TERM

if (( USE_SCRCPY )); then
  if command -v scrcpy >/dev/null 2>&1; then
    scrcpy -s "$SERIAL" --window-title "Clip Compress live" >/tmp/clip-compress-scrcpy.log 2>&1 &
    SCRCPY_PID=$!
    echo "[dev] scrcpy started for $SERIAL"
  else
    echo "[dev] scrcpy not found, continuing without screen mirroring"
  fi
fi

wait_until_unlocked() {
  local announced=0
  while "${ADB[@]}" shell dumpsys window 2>/dev/null | grep -qE "mDreamingLockscreen=true|mShowingLockscreen=true"; do
    if (( !announced )); then
      echo "[dev] Unlock the phone so the APK install can continue..."
      announced=1
    fi
    sleep 2
  done
}

deploy() {
  local reason="${1:-initial launch}"
  echo "[dev] Deploying ($reason)..."
  wait_until_unlocked
  if ! ./gradlew installDebug --console=plain; then
    echo "[dev] Build failed. Fix the error, save a file, and try again." >&2
    return 0
  fi
  "${ADB[@]}" shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
  "${ADB[@]}" shell am start -n "$ACTIVITY" >/dev/null
  echo "[dev] Installed and launched at $(date +%H:%M:%S)"
}

deploy "initial launch"

WATCH_PATHS=()
for path in app/src/main app/build.gradle.kts build.gradle.kts settings.gradle.kts gradle.properties gradle/libs.versions.toml; do
  if [[ -e "$path" ]]; then
    WATCH_PATHS+=("$path")
  fi
done

echo "[dev] Watching ${WATCH_PATHS[*]}"
echo "[dev] Press Ctrl+C to stop."

while true; do
  inotifywait -r -q -e close_write,create,delete,move --format '' "${WATCH_PATHS[@]}" >/dev/null 2>&1 || true
  sleep 0.6
  deploy "source change"
  echo "[dev] Watching for changes..."
done
