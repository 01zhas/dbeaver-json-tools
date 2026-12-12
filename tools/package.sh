#!/usr/bin/env bash
# Packs out/ + out-plugin/ (after `bash build.sh plugin`) into a bundle jar. Version: 0.1.0.<timestamp>.
set -euo pipefail
cd "$(dirname "$0")/.."
V=0.1.0.$(date -u +%Y%m%d%H%M)
rm -rf build/jar && mkdir -p build/jar/META-INF
cp -r out/dev out-plugin/dev build/jar/ 2>/dev/null || cp -r out-plugin/dev build/jar/
find build/jar -name '*Test*.class' -delete
cp plugin/plugin.xml build/jar/
sed "s/0.1.0.qualifier/$V/" plugin/META-INF/MANIFEST.MF > build/jar/META-INF/MANIFEST.MF
(cd build/jar && jar cfm ../dev.jsontools.dbeaver_$V.jar META-INF/MANIFEST.MF dev plugin.xml)
echo "build/dev.jsontools.dbeaver_$V.jar"
