# Build a standalone ARM64 stdin/stdout filter, not a library loaded into the app.
compile_voice() (
    cd "$BUILD"; mkdir -p voice lib/arm64-v8a; cd voice
    fetch() {
        name=${1##*/}
        if ! printf '%s  %s\n' "$2" "$name" | sha256sum -c - >/dev/null 2>&1; then
            curl -fsSL --proto '=https' --max-filesize "$3" --retry 2 --max-time 180 -o "$name.part" "https://raw.githubusercontent.com/$1"
            printf '%s  %s.part\n' "$2" "$name" | sha256sum -c -
            mv -f "$name.part" "$name"
        fi
    }
    fetch TelegramMessenger/Telegram-Android/4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7/TMessagesProj/jni/prebuild/lib/arm64-v8a/libtgrust.a \
        966e1993648cf6e495d627dd51d27e11d9c6f831586a4a023dd9f0f9a63b0448 12998780
    fetch dkaraush/tinyasr/70dc7786290e6481693242ab9f296b6e446576e1/include/tinyasr.h \
        3f493a3c15662c53fbd803475f20c8f14b0f90dc8016dd15bab0ccdc0162f4ef 10160
    out=../lib/arm64-v8a/libdictate.so
    set --
    if [ "$PHONE" -eq 1 ]; then set -- -fno-termux-rpath; fi
    "$CC" --target="$TARGET" "$@" -std=c11 -Oz -Wall -Wextra -Werror -fPIE -pie -fstack-protector-strong \
        -D_FORTIFY_SOURCE=2 -Wl,--gc-sections,-z,relro,-z,now,-z,noexecstack,-z,max-page-size=16384 \
        -I. "$SOURCE/native/dictate.c" libtgrust.a -lm -ldl -o "$out"
    "$STRIP" --strip-unneeded "$out"
)
