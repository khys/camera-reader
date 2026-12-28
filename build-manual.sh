#!/bin/bash
# Manual build (aapt2 + javac + d8 via tools/build-manual.py) for
# environments where the Gradle daemon cannot run, then sign with
# the unified key. Version: versionCode 3 / versionName 1.2
# (keep in sync with app/build.gradle and tools/build-manual.py).
# SCAN_UNSIGNED=1 stops at build-manual/aligned.apk.
set -e
cd "$(dirname "$0")"
TC="${ANDROID_TOOLCHAIN:-$HOME/workspace/android-toolchain}"
export JAVA_HOME="${JAVA_HOME:-$TC/jdk}"
BT="$TC/sdk/build-tools/36.0.0"
PATH="$JAVA_HOME/bin:$BT:$PATH"

echo "[check] widget layouts use RemoteViews-safe classes only"
python3 - <<'PYEOF'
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

python3 tools/build-manual.py

if [ "${SCAN_UNSIGNED:-}" = "1" ]; then
  echo "unsigned build only: build-manual/aligned.apk"
  ls -la build-manual/aligned.apk
  exit 0
fi

# Sign with the centrally managed unified key. The key and its
# password never enter the repository; if they are missing, stop
# instead of silently using another key.
UNIFIED_KS="${MUSE_UNIFIED_KS:-$HOME/workspace/signing/muse-unified.keystore}"
UNIFIED_PW_FILE="${MUSE_UNIFIED_PW_FILE:-$HOME/workspace/signing/.keystore-password}"
if [ ! -f "$UNIFIED_KS" ] || [ ! -f "$UNIFIED_PW_FILE" ]; then
  echo "ERROR: unified signing key not found" >&2
  exit 1
fi
MUSE_KS_PASS="$(head -n 1 "$UNIFIED_PW_FILE")"
export MUSE_KS_PASS
"$BT/apksigner" sign --ks "$UNIFIED_KS" --ks-key-alias muse \
  --ks-pass env:MUSE_KS_PASS --key-pass env:MUSE_KS_PASS \
  --out Scan.apk build-manual/aligned.apk
unset MUSE_KS_PASS
"$BT/apksigner" verify --print-certs Scan.apk | head -3
"$BT/aapt2" dump badging Scan.apk | head -3
ls -la Scan.apk
