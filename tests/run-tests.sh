#!/bin/bash
# JVM tests for pure logic (ReportSender payload/JSON handling).
# Compiles against android.jar; runs on the JVM.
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
