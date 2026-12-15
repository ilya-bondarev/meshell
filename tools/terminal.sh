# Compile the companion separately: do not put the host DEX, permissions or credentials in this APK.
compile_terminal() (
    dest=$1
    manifest=$2
    provider=$3
    mkdir -p "$dest/lib/arm64-v8a" "$dest/assets"
    rm -rf "$dest/classes" "$dest/dex"; mkdir -p "$dest/classes" "$dest/dex"
    cp "$BUILD/meshelld" "$dest/lib/arm64-v8a/libmeshell.so"
    cp "$SOURCE/device/mkshrc" "$dest/assets/"
    javac --release 8 -Xlint:-options -encoding UTF-8 -cp "$ANDROID_JAR" -d "$dest/classes" \
        "$SOURCE/src/com/mesystem/shell/environment/ShellPaths.java" "$provider"
    jar cf "$dest/classes.jar" -C "$dest/classes" .
    java -Xmx256m -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api "$MIN_API" --lib "$ANDROID_JAR" --output "$dest/dex" "$dest/classes.jar"
    "$AAPT2" link -o "$dest/unsigned.apk" -I "$ANDROID_JAR" --manifest "$manifest"
    jar uf "$dest/unsigned.apk" -C "$dest/dex" classes.dex -C "$dest" lib -C "$dest" assets
    "$ZIPALIGN" -f -p 4 "$dest/unsigned.apk" "$dest/aligned.apk"
)
