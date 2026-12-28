#!/bin/bash
# JVM tests for pure logic (ReportSender payload/JSON handling,
# Scan JAN-code detection, CameraLauncher target choice). Compiles against android.jar and the
# ML Kit barcode classes from the local Maven repository; runs on
# the JVM.
set -e
cd "$(dirname "$0")/.."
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
