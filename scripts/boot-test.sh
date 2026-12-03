#!/usr/bin/env bash
# Boots a fresh Paper server with the plugin via run-paper, stops it cleanly, and fails if the
# plugin did not load, enable and disable cleanly, or if any class/linkage error appeared.
#
# Usage: scripts/boot-test.sh [minecraft-version]   (default: newest of testServerVersions)
# Env:   BOOT_TIMEOUT  seconds to wait for the server to finish starting (default 600)

set -uo pipefail
cd "$(dirname "$0")/.."

version="${1:-$(grep '^testServerVersions=' gradle.properties | cut -d= -f2 | tr ',' '\n' | tail -1 | tr -d ' \r')}"
timeout_s="${BOOT_TIMEOUT:-600}"
dir="build/boot-test/$version"
log="build/boot-test/$version.log"

rm -rf "$dir" && mkdir -p "$dir"
: > "$log"
echo "Boot test on Paper $version (log: $log)"

# The server JVM runs in the run directory; find it by its working directory (Linux only, e.g. CI).
kill_server() {
  local abs_dir p
  abs_dir="$(cd "$dir" && pwd -P)"
  if [[ "$(uname -s)" != Linux ]]; then
    echo "boot-test: can't find the server process on this OS; stop it yourself" >> "$log"
    return
  fi
  for p in /proc/[0-9]*; do
    [[ "$(readlink "$p/cwd" 2>/dev/null)" == "$abs_dir" ]] && kill -9 "${p#/proc/}" 2>/dev/null
  done
}

# Feed "stop" to the server console once it is up (or give up after the timeout),
# so the server also runs the plugin's onDisable.
{
  for ((i = 0; i < timeout_s; i += 2)); do
    grep -q 'Done (' "$log" && break
    # Gradle or the server exited on its own (crash, build failure).
    grep -qE 'BUILD (FAILED|SUCCESSFUL)' "$log" && break
    sleep 2
  done
  sleep 3
  echo stop 2>/dev/null # Gradle may have exited already
  # Paper 1.17 sometimes hangs after saving the worlds and never exits: kill the server, the log decides.
  for ((i = 0; i < 60; i += 2)); do
    grep -qE 'BUILD (FAILED|SUCCESSFUL)' "$log" && exit 0
    sleep 2
  done
  echo "boot-test: server did not exit within 60s after stop, killing it" >> "$log"
  kill_server
} |./gradlew runServer --console=plain -PmcVersion="$version" -PbootTestDir="$dir" >> "$log" 2>&1
gradle_status=${PIPESTATUS[1]}

# Gradle failed before the server started (compile error, dependency download, ...): not a plugin load problem.
if ! grep -q 'Done (' "$log" && grep -q 'BUILD FAILED' "$log"; then
  echo "FAIL: Gradle failed before the server started (exit $gradle_status); the plugin was not booted"
  echo "--- Gradle's error ---"
  sed -n '/^\* What went wrong:/,/^\* Try:/p' "$log" | grep -v '^\* Try:'
  echo "Boot test FAILED on Paper $version. Full log: $log"
  exit 1
fi

name="$(sed -n 's/^name:[[:space:]]*//p' build/resources/main/plugin.yml | tr -d "'\"\r")"
fail=0
check() { # description, grep -E pattern, expected (present|absent)
  if grep -qE "$2" "$log"; then found=present; else found=absent; fi
  if [[ "$found" != "$3" ]]; then
    echo "FAIL: $1"
    [[ "$found" == present ]] && grep -nE "$2" "$log" | head -5
    fail=1
  fi
}

check "server finished starting"            'Done \('                                         present
check "$name enabled"                       "\\[$name\\] Enabling $name"                      present
check "$name disabled"                      "\[$name\] Disabling $name"                    present
check "$name enabled without errors"        "Error occurred while enabling $name"             absent
check "$name disabled without errors"       "Error occurred while disabling $name"            absent
check "every plugin loaded"                 'Could not load (plugin|.*\.jar)|Unsupported API version' absent
check "no class or linkage errors"          'NoClassDefFoundError|ClassNotFoundException|NoSuchMethodError|NoSuchFieldError|IncompatibleClassChangeError|AbstractMethodError|UnsupportedClassVersionError' absent
check "no errors logged by $name"           "(ERROR|SEVERE)\\]: \\[$name\\]"                  absent

if ((fail)); then
  if ! grep -q 'Done (' "$log"; then
    echo "--- the server never finished starting; last lines of the log ---"
    tail -25 "$log"
  fi
  echo "Boot test FAILED on Paper $version. Full log: $log"
  exit 1
fi
echo "Boot test passed on Paper $version"
