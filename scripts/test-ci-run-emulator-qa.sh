#!/usr/bin/env bash
# Isolated fixture tests. The fake emulator and fake Gradle never connect to a device.
set -euo pipefail

script_root="$(cd "$(dirname "$0")" && pwd)"
sandbox="$(mktemp -d "${TMPDIR:-/tmp}/bobs-ci-runner-negative.XXXXXX")"
trap 'rm -rf "$sandbox"' EXIT
cp "$script_root/ci-run-emulator-qa.sh" "$sandbox/ci-run-emulator-qa.sh"
mkdir -p "$sandbox/bin" "$sandbox/scripts"
cp "$script_root/verify_android_qa_png.py" "$sandbox/scripts/verify_android_qa_png.py"
cat > "$sandbox/generate_fixtures.py" <<'MOCK_PNG'
import struct, sys, zlib
from pathlib import Path
directory=Path(sys.argv[1])
def chunk(kind,payload):
    return struct.pack('>I',len(payload))+kind+payload+struct.pack('>I',zlib.crc32(payload,zlib.crc32(kind))&0xffffffff)
def make(name,width,height,blank=False):
    rows=[]
    for y in range(height):
        if blank: row=bytes([44,44,44])*width
        else: row=b''.join(bytes([(x//20+y//20)%16*15, x%256, y%256]) for x in range(width))
        rows.append(b'\x00'+row)
    header=struct.pack('>IIBBBBB',width,height,8,2,0,0,0)
    data=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',header)+chunk(b'IDAT',zlib.compress(b''.join(rows),6))+chunk(b'IEND',b'')
    (directory/name).write_bytes(data)
make('good.png',1280,720)
make('blank.png',1280,720,True)
make('wrongsize.png',960,540)
(directory/'corrupt.png').write_bytes(b'not a PNG')
MOCK_PNG
python3 "$sandbox/generate_fixtures.py" "$sandbox"
export MOCK_IMAGE_SOURCE="$sandbox/good.png"
cat > "$sandbox/bin/adb" <<'MOCK_ADB'
#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' "$*" >> "$MOCK_ADB_LOG"
case "$*" in
  "shell wm size") printf 'Physical size: 1080x2400\n'; [[ -f "$MOCK_SIZE" ]] && printf 'Override size: %s\n' "$(cat "$MOCK_SIZE")"; exit 0;;
  "shell wm density") printf 'Physical density: 420\n'; [[ -f "$MOCK_DENSITY" ]] && printf 'Override density: %s\n' "$(cat "$MOCK_DENSITY")"; exit 0;;
  "shell wm size reset") rm -f "$MOCK_SIZE";;
  "shell wm density reset") rm -f "$MOCK_DENSITY";;
  "shell wm size "*) printf '%s' "$4" > "$MOCK_SIZE";;
  "shell wm density "*) printf '%s' "$4" > "$MOCK_DENSITY";;
  "shell getprop ro.build.version.sdk") echo "${MOCK_API_LEVEL:-37}";;
  "shell getprop ro.opengles.version") echo 196609;;
  "shell getprop ro.hardware") echo fake-emulator;;
  "shell dumpsys activity activities") echo 'FAKE TEST FIXTURE';;
  "logcat -d -v threadtime -s BobsBunnyDiorama:I") echo 'W1-1 hosted QA: fixture only';;
  "devices -l") printf 'List of devices attached\nFAKE-emulator\tdevice\n';;
  "pull /sdcard/Download/bobs_w1_1_visual_qa.png "*)
     if [[ "${MOCK_MISSING_CAPTURE:-0}" == "1" ]]; then exit 1; fi
     cp "$MOCK_IMAGE_SOURCE" "$3";;
  "shell rm -f /sdcard/Download/bobs_w1_1_visual_qa.png") :;;
  *) echo "Unexpected mock adb call: $*" >&2; exit 98;;
esac
MOCK_ADB
cat > "$sandbox/gradlew" <<'MOCK_GRADLE'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$MOCK_GRADLE_LOG"
exit "${MOCK_GRADLE_EXIT:-0}"
MOCK_GRADLE
chmod +x "$sandbox/bin/adb" "$sandbox/gradlew"
export MOCK_ADB_LOG="$sandbox/adb-calls.log" MOCK_GRADLE_LOG="$sandbox/gradle-calls.log"
export MOCK_SIZE="$sandbox/size" MOCK_DENSITY="$sandbox/density"
export PATH="$sandbox/bin:$PATH"
export BOBS_BUNNY_QA_VIEWPORT=1280x720

assert_restored() {
  if [[ -e "$MOCK_SIZE" || -e "$MOCK_DENSITY" ]]; then
    echo "FAIL: fixture emulator overrides were not restored" >&2
    exit 1
  fi
}
run_case() {
  local label="$1" expected="$2" actual
  shift 2
  : > "$MOCK_ADB_LOG"
  : > "$MOCK_GRADLE_LOG"
  rm -f "$MOCK_SIZE" "$MOCK_DENSITY"
  set +e
  (cd "$sandbox" && "$@" bash ci-run-emulator-qa.sh > "$sandbox/$label.log" 2>&1)
  actual=$?
  set -e
  if [[ "$actual" -ne "$expected" ]]; then
    echo "FAIL: $label got exit $actual expected $expected" >&2
    tail -30 "$sandbox/$label.log" >&2
    exit 1
  fi
  assert_restored
  grep -q 'shell wm size reset' "$MOCK_ADB_LOG" || { echo "FAIL: size restore not observed in $label" >&2; exit 1; }
  grep -q 'shell wm density reset' "$MOCK_ADB_LOG" || { echo "FAIL: density restore not observed in $label" >&2; exit 1; }
  echo "PASS $label (exit $actual, emulator display restored)"
}
run_case success 0 env MOCK_GRADLE_EXIT=0
grep -q 'API 37 emulator at 1280x720' "$sandbox/success.log" || { echo 'FAIL: actual API not printed' >&2; exit 1; }
run_case gradle_fail 37 env MOCK_GRADLE_EXIT=37
if grep -q 'Verified W1-1' "$sandbox/gradle_fail.log"; then echo 'FAIL: false success after Gradle failure' >&2; exit 1; fi
run_case missing_capture 1 env MOCK_MISSING_CAPTURE=1 MOCK_GRADLE_EXIT=0
if grep -q 'Verified W1-1' "$sandbox/missing_capture.log"; then echo 'FAIL: false success without screenshot' >&2; exit 1; fi
run_case invalid_api 1 env MOCK_API_LEVEL=unknown MOCK_GRADLE_EXIT=0
grep -q 'Invalid or missing emulator API level' "$sandbox/invalid_api.log" || { echo 'FAIL: malformed API not rejected' >&2; exit 1; }
run_case blank_pixels 1 env MOCK_IMAGE_SOURCE="$sandbox/blank.png" MOCK_GRADLE_EXIT=0
grep -q 'low-diversity' "$sandbox/blank_pixels.log" || { echo 'FAIL: blank screenshot not rejected' >&2; exit 1; }
run_case wrong_dimensions 1 env MOCK_IMAGE_SOURCE="$sandbox/wrongsize.png" MOCK_GRADLE_EXIT=0
grep -q 'Unexpected image size' "$sandbox/wrong_dimensions.log" || { echo 'FAIL: wrong screenshot dimensions not rejected' >&2; exit 1; }
run_case corrupt_png 1 env MOCK_IMAGE_SOURCE="$sandbox/corrupt.png" MOCK_GRADLE_EXIT=0
grep -q 'Not a PNG' "$sandbox/corrupt_png.log" || { echo 'FAIL: corrupt screenshot not rejected' >&2; exit 1; }

# Existing overrides must be restored to their prior values, never unconditionally reset.
printf '640x480' > "$MOCK_SIZE"
printf '180' > "$MOCK_DENSITY"
set +e
(cd "$sandbox" && env MOCK_GRADLE_EXIT=0 bash ci-run-emulator-qa.sh > "$sandbox/restore-overrides.log" 2>&1)
result=$?
set -e
[[ "$result" -eq 0 ]] || { echo "FAIL: overrides scenario exit $result" >&2; exit 1; }
[[ "$(cat "$MOCK_SIZE")" == '640x480' && "$(cat "$MOCK_DENSITY")" == '180' ]] || { echo 'FAIL: prior overrides not restored' >&2; exit 1; }
echo 'PASS preexisting_overrides (640x480, 180 restored)'
echo 'SUMMARY: 8/8 isolated fixture checks PASS; 0 real-device interactions.'
