#!/usr/bin/env bash
# Downloads JUnit 4 and Hamcrest (checksummed) into $JUNIT_DIR (default build/junit) for ./build.sh test; CI and fresh clones.
set -euo pipefail
dir=${JUNIT_DIR:-$(cd "$(dirname "$0")/.." && pwd)/build/junit}
mkdir -p "$dir"
MIRRORS="https://maven-central.storage-download.googleapis.com/maven2 https://repo1.maven.org/maven2 https://repo.maven.apache.org/maven2"
get() { # path sha256 ; Maven Central answers 429 to busy runner IPs, so try mirrors in turn
  local f="$dir/$(basename "$1")" m
  if [ ! -f "$f" ]; then
    for m in $MIRRORS; do curl -fsSL --retry 3 --retry-all-errors "$m/$1" -o "$f" && break || rm -f "$f"; done
  fi
  echo "$2  $f" | { sha256sum -c - 2>/dev/null || shasum -a 256 -c -; } >/dev/null
}
get junit/junit/4.13.2/junit-4.13.2.jar 8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3
get org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar 66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9
echo "$dir"
