#!/usr/bin/env bash
# Manual PathokBondhu build (no Gradle daemon). Usage: ./build-manual.sh <versionName> <versionCode>
# aapt2 link MUST get --min-sdk-version/--target-sdk-version and the manifest
# carries <uses-sdk>; without them Android 14+ refuses install.
set -euo pipefail
VER="${1:?versionName e.g. 1.0}"; CODE="${2:?versionCode e.g. 1}"
ROOT="$HOME/workspace/book-app"
export PATH="$HOME/workspace/jdk17/bin:$PATH"
BT="$HOME/workspace/android-sdk/build-tools/34.0.0"
AJAR="$HOME/workspace/android-sdk/platforms/android-34/android.jar"
BUILD="$ROOT/.build/build${CODE}"
OUT="$HOME/workspace/your_files/PathokBondhu-${VER}.apk"
rm -rf "$BUILD"; mkdir -p "$BUILD/classes" "$BUILD/dex" "$BUILD/gen" "$(dirname "$OUT")"

# Single source of truth for version
cat > "$ROOT/app/src/main/java/com/krishna/pathokbondhu/Version.java" <<EOF
package com.krishna.pathokbondhu;

/** Single source of truth for the app version (build-manual.sh regenerates). */
public final class Version {
    public static final String NAME = "${VER}";
    public static final int CODE = ${CODE};
    private Version() {}
}
EOF

sed "s|<manifest |<manifest package=\"com.krishna.pathokbondhu\" android:versionCode=\"${CODE}\" android:versionName=\"${VER}\" |" \
  "$ROOT/app/src/main/AndroidManifest.xml" > "$BUILD/AndroidManifest.xml"
grep -q 'uses-sdk' "$BUILD/AndroidManifest.xml" || { echo "FATAL: uses-sdk missing"; exit 1; }

"$BT/aapt2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD/res.zip"
"$BT/aapt2" link -o "$BUILD/unsigned.apk" -I "$AJAR" \
  --manifest "$BUILD/AndroidManifest.xml" \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code "$CODE" --version-name "$VER" \
  --java "$BUILD/gen" "$BUILD/res.zip"

find "$ROOT/app/src/main/java" -name '*.java' > "$BUILD/sources.txt"
echo "$BUILD/gen/com/krishna/pathokbondhu/R.java" >> "$BUILD/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -cp "$AJAR" \
  -d "$BUILD/classes" @"$BUILD/sources.txt"

"$BT/d8" --lib "$AJAR" --min-api 24 --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')
(cd "$BUILD/dex" && zip -q "$BUILD/unsigned.apk" classes*.dex)
"$BT/zipalign" -p -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

PASS=$(cat "$ROOT/signing/pass.txt")
"$BT/apksigner" sign --ks "$ROOT/signing/pathokbondhu.keystore" \
  --ks-pass "pass:$PASS" --key-pass "pass:$PASS" --ks-key-alias pathokbondhu \
  --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true \
  --v4-signing-enabled false --out "$OUT" "$BUILD/aligned.apk"

echo "=== badging ==="
"$BT/aapt2" dump badging "$OUT" | sed -n '1,10p'
"$BT/aapt2" dump badging "$OUT" | grep -q "^sdkVersion:'24'" || { echo "FATAL sdkVersion"; exit 1; }
"$BT/aapt2" dump badging "$OUT" | grep -q "^targetSdkVersion:'34'" || { echo "FATAL targetSdk"; exit 1; }
"$BT/aapt2" dump permissions "$OUT"
"$BT/apksigner" verify --verbose "$OUT" | grep -E 'Verifies|scheme'
ls -l "$OUT"; sha256sum "$OUT"
