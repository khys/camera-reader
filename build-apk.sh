#!/bin/bash
# Build the signed release APK (Scan.apk) with Gradle.
# Signing key and password come from files outside the repository;
# their values are never printed. Without them the build stops
# instead of silently using a different key (a different key would
# break overwrite installs).
set -e
cd "$(dirname "$0")"
TC="${ANDROID_TOOLCHAIN:-$HOME/workspace/android-toolchain}"
export JAVA_HOME="${JAVA_HOME:-$TC/jdk}"
export ANDROID_HOME="${ANDROID_HOME:-$TC/sdk}"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$TC/gradle-home}"

echo "[check] widget layouts use RemoteViews-safe classes only"
python3 - <<'PYEOF'
# RemoteViews inflates only a fixed set of classes in the launcher;
# anything else shows 「ウィジェットを読み込めません」 on device
# while building fine. Fail the build instead.
import re, sys, glob
allowed = {"FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout",
           "ImageView", "ImageButton", "TextView", "Button", "TextClock",
           "Chronometer", "AnalogClock", "ProgressBar", "ListView",
           "GridView", "StackView", "ViewFlipper", "AdapterViewFlipper"}
bad = []
for path in glob.glob("app/src/main/res/layout/widget_*.xml"):
    xml = re.sub(r"<!--.*?-->", "", open(path).read(), flags=re.S)
    for tag in re.findall(r"<([A-Za-z][A-Za-z0-9_.]*)", xml):
        if tag not in allowed:
            bad.append("%s: <%s>" % (path, tag))
if bad:
    print("ERROR: RemoteViews-unsafe widget layout classes:", bad,
          file=sys.stderr)
    sys.exit(1)
print("widget layouts ok")
PYEOF

UNIFIED_KS="${MUSE_UNIFIED_KS:-$HOME/workspace/signing/muse-unified.keystore}"
UNIFIED_PW_FILE="${MUSE_UNIFIED_PW_FILE:-$HOME/workspace/signing/.keystore-password}"
if [ ! -f "$UNIFIED_KS" ] || [ ! -f "$UNIFIED_PW_FILE" ]; then
  echo "ERROR: unified signing key not found" >&2
  exit 1
fi
export KEYSTORE_PATH="$UNIFIED_KS"
KEYSTORE_PASSWORD="$(head -n 1 "$UNIFIED_PW_FILE")"
export KEYSTORE_PASSWORD
export KEY_ALIAS="${KEY_ALIAS:-muse}"

# Single process: forking a daemon dies under memory pressure here.
# (org.gradle.jvmargs would force a fork, so it is not set.)
export GRADLE_OPTS="${GRADLE_OPTS:--Xmx1536m}"
"$TC/gradle-8.11.1/bin/gradle" --offline --no-daemon --console=plain \
  -I "$TC/local-maven.init.gradle" \
  :app:assembleRelease
unset KEYSTORE_PASSWORD

cp app/build/outputs/apk/release/app-release.apk Scan.apk
"$TC/sdk/build-tools/36.0.0/apksigner" verify --print-certs Scan.apk | head -3
"$TC/sdk/build-tools/36.0.0/aapt2" dump badging Scan.apk | head -3
ls -la Scan.apk
