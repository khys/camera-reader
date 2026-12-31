#!/bin/bash
# JVM tests for pure logic (ReportSender payload/JSON handling,
# Scan JAN-code detection, CameraLauncher target choice). Compiles against android.jar and the
# ML Kit barcode classes from the local Maven repository; runs on
# the JVM.
set -e
cd "$(dirname "$0")/.."
# 機械的ガード（影・insets・プレビュー存在・版数同期・マニフェスト）
bash tests/check-flat-buttons.sh
bash tests/check-compose-insets.sh
bash tests/check-screen-previews.sh
# 版数同期: README 見出し・app/build.gradle・マニフェスト注記が一致
V_GRADLE="$(grep -o 'versionName "[^"]*"' app/build.gradle | cut -d'"' -f2)"
V_README="$(grep -o '^# スキャン (v[^)]*)' README.md | sed 's/.*(v//;s/)//')"
V_MANIFEST="$(grep -o 'versionName [0-9.]*' app/src/main/AndroidManifest.xml | head -1 | cut -d' ' -f2)"
if [ "$V_GRADLE" != "$V_README" ] || [ "$V_GRADLE" != "$V_MANIFEST" ]; then
  echo "VERSION MISMATCH: gradle=$V_GRADLE README=$V_README manifest=$V_MANIFEST" >&2
  exit 1
fi
echo "version stamps in sync: $V_GRADLE"
# マニフェストのコンポーネントは完全修飾であること
if grep -E 'android:name="\.' app/src/main/AndroidManifest.xml; then
  echo "RELATIVE COMPONENT NAME IN MANIFEST" >&2
  exit 1
fi
echo "manifest components fully qualified"
TC="${ANDROID_TOOLCHAIN:-$HOME/workspace/android-toolchain}"
if [ -z "$JAVA_HOME" ] && [ -x "$TC/jdk/bin/javac" ]; then
  export JAVA_HOME="$TC/jdk"
fi
if [ -n "$JAVA_HOME" ]; then
  PATH="$JAVA_HOME/bin:$PATH"
fi
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$TC/sdk}}"
AJAR="$SDK/platforms/android-36/android.jar"
SRC=app/src/main/java/io/github/khys/camerareader
OUT=tests/build; rm -rf "$OUT"; mkdir -p "$OUT"
javac -encoding UTF-8 -cp "$AJAR" -d "$OUT" \
  "$SRC/ReportSender.java" \
  tests/ReportSenderTest.java
java -cp "$OUT:$AJAR" io.github.khys.camerareader.ReportSenderTest
javac -encoding UTF-8 -cp "$AJAR" -d "$OUT" \
  "$SRC/CameraLauncher.java" "$SRC/ReportLog.java" "$SRC/History.java" \
  tests/CameraLauncherTest.java
java -cp "$OUT:$AJAR" io.github.khys.camerareader.CameraLauncherTest
BARCODE_AAR="$TC/local-maven/com/google/mlkit/barcode-scanning-common/17.0.0/barcode-scanning-common-17.0.0.aar"
if [ ! -f "$BARCODE_AAR" ]; then
  # CI has no prefetched local Maven repository; fetch the same
  # artifact from Google Maven.
  curl -fsSL -o "$OUT/barcode-scanning-common.aar" \
    "https://dl.google.com/dl/android/maven2/com/google/mlkit/barcode-scanning-common/17.0.0/barcode-scanning-common-17.0.0.aar"
  BARCODE_AAR="$PWD/$OUT/barcode-scanning-common.aar"
fi
(cd "$OUT" && unzip -o -q "$BARCODE_AAR" classes.jar)
javac -encoding UTF-8 -cp "$AJAR:$OUT/classes.jar" -d "$OUT" \
  "$SRC/Scan.java" \
  tests/ScanTest.java
java -cp "$OUT:$AJAR:$OUT/classes.jar" \
  io.github.khys.camerareader.ScanTest
