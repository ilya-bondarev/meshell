#!/bin/sh
# Disposable offline UI fixture. Never installs or opens the user's MeShell APK.
set -eu
SOURCE=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
. "$SOURCE/tools/toolchain.sh"
OUT=$BUILD/tests/formula
mkdir -p "$OUT"
"$AAPT2" link -o "$OUT/resources.apk" -I "$ANDROID_JAR" --manifest "$SOURCE/tests/formula/AndroidManifest.xml" "$BUILD/tests/app/resources.zip"
jar uf "$OUT/resources.apk" -C "$BUILD/tests/dex" classes.dex -C "$SOURCE" assets
if [ ! -f "$OUT/debug.jks" ]; then
    keytool -genkeypair -keystore "$OUT/debug.jks" -storepass android -keypass android -alias test -dname CN=MeShellOfflineTests -keyalg RSA -keysize 2048 -validity 3650 >/dev/null 2>&1
fi
"$ZIPALIGN" -f -p 4 "$OUT/resources.apk" "$OUT/aligned.apk"
java -jar "$SIGNER_JAR" sign --ks "$OUT/debug.jks" --ks-pass pass:android --out "$OUT/tests.apk" "$OUT/aligned.apk"
if [ "$PHONE" -eq 1 ]; then
    trap 'pm uninstall com.mesystem.shell.formulatests >/dev/null 2>&1 || true' EXIT
    pm install -r "$OUT/tests.apk"
    am instrument -w com.mesystem.shell.formulatests/com.mesystem.shell.FormulaRenderTests > "$OUT/result.txt"
else
    trap 'adb uninstall com.mesystem.shell.formulatests >/dev/null 2>&1 || true' EXIT
    adb install -r "$OUT/tests.apk"
    adb shell am instrument -w com.mesystem.shell.formulatests/com.mesystem.shell.FormulaRenderTests > "$OUT/result.txt"
fi
cat "$OUT/result.txt"
grep -q 'FORMULA_RENDER_TESTS_OK' "$OUT/result.txt"
