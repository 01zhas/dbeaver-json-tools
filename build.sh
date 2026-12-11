#!/usr/bin/env bash
# Fast tier: compile core and run unit tests. No DBeaver needed.
# Needs lib/gson.jar (copy from DBeaver plugins/com.google.gson_*.jar) and JUnit 4 on JUNIT_DIR.
set -euo pipefail
cd "$(dirname "$0")"
JUNIT_DIR=${JUNIT_DIR:-/opt/gradle-8.14.3/lib}
CP="lib/gson.jar:$JUNIT_DIR/junit-4.13.2.jar:$(ls $JUNIT_DIR/hamcrest-core-*.jar | head -1)"
rm -rf out && mkdir -p out
javac -d out -cp "$CP" $(find src test -name '*.java')
java -cp "out:$CP" org.junit.runner.JUnitCore dev.jsontools.JsonToolsTest dev.jsontools.QueryTest
