#!/usr/bin/env bash
# Downloads JUnit 4 and Hamcrest (checksummed) into $JUNIT_DIR (default build/junit) for ./build.sh test; CI and fresh clones.
set -euo pipefail
dir=${JUNIT_DIR:-$(cd "$(dirname "$0")/.." && pwd)/build/junit}
mkdir -p "$dir"
get() { # path sha256
  local f="$dir/$(basename "$1")"
  [ -f "$f" ] || curl -fsSL --retry 8 --retry-all-errors "https://repo1.maven.org/maven2/$1" -o "$f"
  echo "$2  $f" | { sha256sum -c - 2>/dev/null || shasum -a 256 -c -; } >/dev/null
}
get junit/junit/4.13.2/junit-4.13.2.jar 8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3
get org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar 66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9
echo "$dir"
