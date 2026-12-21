#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME}"
: "${FACILITY_SIGN_KEY:?Set FACILITY_SIGN_KEY to your private keystore path}"
: "${FACILITY_SIGN_PASSWORD:?Set FACILITY_SIGN_PASSWORD}"
BT="${ANDROID_HOME}/build-tools/35.0.0"
JAR="${ANDROID_HOME}/platforms/android-35/android.jar"
mkdir -p build/classes build/dex
"$BT/aapt2" compile --dir app/src/main/res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest app/src/main/AndroidManifest.xml -A app/src/main/assets -o build/unsigned.apk build/res.zip
javac --release 8 -encoding UTF-8 -cp "$JAR" -d build/classes app/src/main/java/kr/facilitypro/manager/MainActivity.java
"$BT/d8" --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
python3 - <<'PY'
import zipfile
with zipfile.ZipFile('build/unsigned.apk','a',compression=zipfile.ZIP_DEFLATED) as z:z.write('build/dex/classes.dex','classes.dex')
PY
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
"$BT/apksigner" sign --ks "$FACILITY_SIGN_KEY" --ks-key-alias facilitypro --ks-pass env:FACILITY_SIGN_PASSWORD --key-pass env:FACILITY_SIGN_PASSWORD --out build/FacilityPro.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/FacilityPro.apk
