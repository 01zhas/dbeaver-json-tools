#!/usr/bin/env bash
# ./build.sh [test]     unit tests of the core (lib/gson.jar, JUnit 4), no DBeaver needed
# ./build.sh compile    compile core + panel against DBEAVER_DIR (unpacked DBeaver) into build/classes
# ./build.sh package    p2 repository in build/p2 and build/json-tools-<version>.zip (DBEAVER_DIR; QUALIFIER optional)
set -euo pipefail
cd "$(dirname "$0")"
JUNIT_DIR=${JUNIT_DIR:-/opt/gradle-8.14.3/lib}
case "${1:-test}" in
  test)
    CP="lib/gson.jar:$JUNIT_DIR/junit-4.13.2.jar:$(ls $JUNIT_DIR/hamcrest-core-*.jar | head -1)"
    rm -rf out && mkdir -p out
    javac -d out -cp "$CP" $(find src test -name '*.java' -not -path '*/ui/*')
    java -cp "out:$CP" org.junit.runner.JUnitCore dev.jsontools.JsonToolsTest dev.jsontools.QueryTest dev.jsontools.IssueReportTest ;;
  compile|package)
    : "${DBEAVER_DIR:?set DBEAVER_DIR to an unpacked DBeaver}"
    rm -rf build/classes && mkdir -p build/classes
    javac --release 21 -nowarn -proc:none -cp "$DBEAVER_DIR/plugins/*" -d build/classes $(find src -name '*.java')
    [ "$1" = compile ] && exit 0
    Q=${QUALIFIER:-$(date -u +%Y%m%d%H%M)}
    VER=$(sed -n 's/^Bundle-Version: \(.*\)\.qualifier/\1/p' plugin/META-INF/MANIFEST.MF)
    rm -rf build/p2src build/p2 build/b build/f; mkdir -p build/p2src/plugins build/p2src/features build/p2 build/b build/f
    cp -R build/classes/. build/b/; cp -R plugin/plugin.xml plugin/icons build/b/; cp LICENSE build/b/LICENSE.txt
    sed "s/\.qualifier/.$Q/" plugin/META-INF/MANIFEST.MF > build/manifest.mf
    jar --create --file "build/p2src/plugins/dev.jsontools.dbeaver_$VER.$Q.jar" --manifest build/manifest.mf -C build/b .
    sed "s/\.qualifier/.$Q/" feature/feature.xml > build/f/feature.xml
    jar --create --file "build/p2src/features/dev.jsontools.feature_$VER.$Q.jar" -C build/f feature.xml
    L=$(ls "$DBEAVER_DIR"/plugins/org.eclipse.equinox.launcher_*.jar | head -1)
    java -jar "$L" -nosplash -data "$PWD/build/ws" -application org.eclipse.equinox.p2.publisher.FeaturesAndBundlesPublisher \
      -metadataRepository "file:$PWD/build/p2" -artifactRepository "file:$PWD/build/p2" -source "$PWD/build/p2src" \
      -compress -publishArtifacts >build/publisher.log 2>&1 || { tail -30 build/publisher.log; exit 1; }
    (cd build/p2 && zip -qr "../json-tools-$VER.$Q.zip" .); ls build/*.zip ;;
  *) echo "unknown target"; exit 2 ;;
esac
