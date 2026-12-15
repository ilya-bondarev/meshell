#!/bin/sh
set -eu
umask 077
SOURCE=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
. "$SOURCE/tools/toolchain.sh"
. "$SOURCE/tools/compile.sh"
. "$SOURCE/tools/terminal.sh"
. "$SOURCE/tools/voice.sh"
KEY=${1:---unsigned}
if [ "$KEY" != --unsigned ]; then
    test -f "$KEY"
    test -n "${MESHELL_KEY_PASSWORD:-}"
fi
sign_apk() {
    java -Xmx256m -jar "$SIGNER_JAR" sign --ks "$KEY" --ks-key-alias "${MESHELL_KEY_ALIAS:-meshell}" \
        --ks-pass env:MESHELL_KEY_PASSWORD --out "$2" "$1"
    java -Xmx256m -jar "$SIGNER_JAR" verify --verbose "$2"
}
printf 'Native broker\n'
"$CC" --target="$TARGET" -std=c11 -Oz -flto -Wall -Wextra -Werror -fPIE -pie -fstack-protector-strong \
    -D_FORTIFY_SOURCE=2 -ffunction-sections -fdata-sections \
    -Wl,--gc-sections,-z,relro,-z,now,-z,noexecstack,-z,max-page-size=16384 \
    "$SOURCE/native/meshelld.c" -o "$BUILD/meshelld"
"$STRIP" --strip-unneeded "$BUILD/meshelld"
compile_voice
compile_terminal "$BUILD/terminal" "$SOURCE/terminal/AndroidManifest.xml" "$SOURCE/terminal/TerminalProvider.java"
printf 'Resources, Java and DEX\n'
compile_app "$BUILD/app"
java "$SOURCE/tools/RepositoryCheck.java" "$SOURCE"
rm -rf "$BUILD/assets-root"
mkdir -p "$BUILD/assets-root/assets"
cp "$BUILD/meshelld" "$SOURCE/device/start.sh" "$SOURCE/device/mkshrc" "$BUILD/assets-root/assets/"
if [ "$KEY" = --unsigned ]; then
    cp "$BUILD/terminal/aligned.apk" "$BUILD/terminal/Terminal.apk"
else
    sign_apk "$BUILD/terminal/aligned.apk" "$BUILD/terminal/Terminal.apk"
fi
cp "$BUILD/terminal/Terminal.apk" "$BUILD/assets-root/assets/Terminal.apk"
cp -R "$SOURCE/assets/." "$BUILD/assets-root/assets/"
cp "$BUILD/app/resources.apk" "$BUILD/unsigned.apk"
jar uf "$BUILD/unsigned.apk" -C "$BUILD/app/dex" classes.dex -C "$BUILD/assets-root" assets -C "$BUILD" lib/arm64-v8a/libdictate.so
"$ZIPALIGN" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"
if [ "$KEY" = --unsigned ]; then
    printf 'UNSIGNED_APK %s\n' "$BUILD/aligned.apk"
    exit 0
fi
sign_apk "$BUILD/aligned.apk" "$BUILD/MeShell.next.apk"
if [ -f "$BUILD/MeShell.apk" ]; then mv -f "$BUILD/MeShell.apk" "$BUILD/MeShell.previous.apk"; fi
mv -f "$BUILD/MeShell.next.apk" "$BUILD/MeShell.apk"
sha256sum "$BUILD/MeShell.apk"
printf 'BUILD_OK %s\n' "$BUILD/MeShell.apk"
