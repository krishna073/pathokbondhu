#!/usr/bin/env bash
# Robolectric render/logic tests using cached jars from goldledger-bd setup.
# Usage: ./run-tests.sh [screen] [lang] [theme] [out.png]
set -euo pipefail
ROOT="$HOME/workspace/book-app"
export PATH="$HOME/workspace/jdk17/bin:$PATH"
AJAR="$HOME/workspace/android-sdk/platforms/android-34/android.jar"
M2="$HOME/workspace/hilltrack-app/.robo-cache/m2"
DEPS="$HOME/workspace/hilltrack-app/.robo-cache/deps-android"
AAR="$HOME/workspace/hilltrack-app/.robo-cache/aarclasses"
CP=$(find "$M2" -name '*.jar' | tr '\n' ':')
CP="$CP$(find "$AAR" -name 'classes.jar' | tr '\n' ':')"
mkdir -p "$ROOT/.build/test-classes"
javac -encoding UTF-8 -cp "$AJAR:$ROOT/.build/build16/classes:$CP" \
  -d "$ROOT/.build/test-classes" \
  "$ROOT/app/src/test/java/com/krishna/pathokbondhu/RenderTest.java"
java -Drobolectric.offline=true -Drobolectric.dependency.dir="$DEPS" \
  -Drender.screen="${1:-home}" -Drender.lang="${2:-bn}" -Drender.theme="${3:-0}" \
  -Drender.out="${4:-$ROOT/test-render-home-bn.png}" \
  -cp "$ROOT/.build/test-classes:$ROOT/.build/build16/classes:$AJAR:$CP" \
  org.junit.runner.JUnitCore com.krishna.pathokbondhu.RenderTest
