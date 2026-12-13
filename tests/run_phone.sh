#!/bin/sh
set -eu
SOURCE=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
. "$SOURCE/tools/toolchain.sh"
. "$SOURCE/tools/compile.sh"
TEST=$BUILD/tests
# Build mode consumes the exact jar, resources and DEX just produced by build.sh.
# Standalone runs always compile from source. CI prepares the combined fixture for adb.
FULL=0; FRESH=0; LANGUAGE=en
for option in "$@"; do
    case "$option" in
        --build) FRESH=1 ;;
        --full) FULL=1 ;;
        en|ru) LANGUAGE=$option ;;
        *) echo "usage: run_phone.sh [en|ru] [--full]" >&2; exit 2 ;;
    esac
done
if [ "$PHONE" -eq 0 ]; then FULL=1; fi
mkdir -p "$TEST"
java "$SOURCE/tools/RepositoryCheck.java" "$SOURCE"
if [ "$PHONE" -eq 1 ]; then
    "$CC" --target="$TARGET" -std=c11 -Wall -Wextra -Werror "$SOURCE/tests/handshake_test.c" -o "$TEST/handshake-test"
else
    clang -std=c11 -Wall -Wextra -Werror "$SOURCE/tests/handshake_test.c" -o "$TEST/handshake-test"
fi
"$TEST/handshake-test"
sh "$SOURCE/tests/file_write_test.sh"
sh "$SOURCE/tests/relaunch_test.sh"
APP=$TEST/app
if [ "$FRESH" -eq 1 ]; then
    APP=$BUILD/app
    if [ "$FULL" -eq 1 ]; then
        mkdir -p "$TEST/app"
        cp "$APP/resources.zip" "$APP/resources.apk" "$TEST/app/"
    fi
elif [ "$FULL" -eq 1 ]; then
    compile_java "$APP"
else
    compile_app "$APP"
fi
rm -rf "$TEST/classes" "$TEST/dex"
mkdir -p "$TEST/classes" "$TEST/dex"
if [ "$FULL" -eq 1 ]; then
    find "$SOURCE/tests" -name '*.java' | sed 's/.*/"&"/' > "$TEST/tests.args"
else
    for file in FeatureTests LanguageTests ModuleTests; do
        printf '"%s/tests/com/mesystem/shell/%s.java"\n' "$SOURCE" "$file"
    done > "$TEST/tests.args"
fi
javac --release 8 -parameters -Xlint:-options -encoding UTF-8 -cp "$ANDROID_JAR:$APP/classes.jar" -d "$TEST/classes" @"$TEST/tests.args"
jar cf "$TEST/tests.jar" -C "$TEST/classes" .
if [ "$FULL" -eq 1 ]; then
    set -- "$APP/classes.jar"
    MAIN=IntegrationTests; DEX=$TEST/dex/classes.dex
else
    set -- --classpath "$APP/classes.jar"
    MAIN=FeatureTests; DEX=$APP/dex/classes.dex:$TEST/dex/classes.dex
fi
java -Xmx512m -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api "$MIN_API" --lib "$ANDROID_JAR" --output "$TEST/dex" "$@" "$TEST/tests.jar"
if [ "$PHONE" -eq 1 ]; then
    RUN=$(mktemp -d "$TEST/run.XXXXXXXX")
    trap 'rm -rf "$RUN"' EXIT
    CLASSPATH="$DEX" app_process /system/bin "com.mesystem.shell.$MAIN" "$RUN" "$APP/resources.apk" "$LANGUAGE"
else
    java -cp "$APP/classes.jar:$TEST/tests.jar" com.mesystem.shell.DomainTests
    printf 'Android integration tests compiled; execution requires a device.\n'
fi
